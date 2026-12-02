package com.furgo.launcher.core.state.settings

import com.furgo.launcher.core.common.SearchText

/** The answer of [SettingsRegistry.register] for first-party callers. */
enum class RegistrationResult {
    REGISTERED,
    DUPLICATE_ID,
    DUPLICATE_TITLE,
    RESERVED_TITLE,
    REGISTRY_FULL,
    OWNER_FULL,
    BAD_SECTION_PATH,
    TOO_DEEP,
    BAD_TITLE,
    NO_EXPLANATION,
    BAD_SYNONYMS,
    WRONG_SECTION_FOR_OWNER,
}

/** The only answers a plugin gets, so a plugin learns nothing about other entries. */
enum class PluginRegistrationResult { REGISTERED, REJECTED }

/** Section ids the registry itself knows. */
object SettingSections {
    /** Every plugin setting lives under this section (REQ-CORE-051). Launcher features cannot use it. */
    const val PLUGINS = "plugins"
}

/**
 * Where every domain registers its settings (REQ-CORE-050, REQ-CORE-051). Settings screens read it;
 * values are stored elsewhere.
 *
 * Two entry points:
 * - [register] is for launcher features. Their entries live in the feature namespace.
 * - [registerPlugin] is for plugins. The caller passes the owner id it verified; the registry builds the
 *   id, the section (exactly `["plugins"]`) and the owner, and returns only a generic answer.
 *
 * Plugin entries live in their own namespace, so a plugin can never take a feature id, and
 * [find] never returns a plugin entry. A plugin title that folds equal to a feature title (registered
 * now or later, or one of [reservedCoreTitles]) is rejected when it is registered; a feature title
 * registered after a plugin title wins ties in search. Budgets: [MAX_FEATURE_ENTRIES] for features and
 * [MAX_PLUGIN_ENTRIES] for plugins together, [MAX_ENTRIES_PER_PLUGIN] for each plugin, so plugins cannot
 * make a feature registration fail.
 *
 * Accepted entries: new id, folded title unique in its namespace, a single category id as section path
 * (one level: the root lists categories, each opens one screen, REQ-UX-130), titles of at most
 * [SettingsRegistry.MAX_QUERY_WORDS] words, text without control, format or separator characters, and a
 * letter or digit in title, explanation and synonyms. Title, explanation and synonyms have at most [MAX_MARKS_PER_BASE]
 * combining marks on one base character. Plugin text may use only U+0020 and U+3000 as spaces. Titles of plugin entries may mix, inside one word, only the CJK scripts (Han, Hiragana, Katakana,
 * Hangul, Bopomofo) and at most one other script. A word wholly in a
 * look-alike script is not detected. Content never throws.
 *
 * The composition root must pass [reservedCoreTitles] (the titles that first-party features will register),
 * or a plugin can take a title before the feature registers it.
 *
 * Thread-safe.
 */
class SettingsRegistry(reservedCoreTitles: Set<String> = emptySet()) {
    private class Stored(
        val entry: SettingEntry,
        val titlePhrase: String,
        val titleWords: List<String>,
        val synonymWords: List<List<String>>,
        val explanationWords: List<String>,
    ) {
        val isPlugin get() = entry.owner is SettingOwner.Plugin
    }

    private val lock = Any()
    private val entries = LinkedHashMap<String, Stored>()
    private val featureTitles = HashSet<String>()
    private val pluginTitles = HashSet<String>()
    private val reserved = reservedCoreTitles.map { foldedTitle(it) }.filter { it.isNotEmpty() }.toSet()

    /** Registers a launcher feature's setting. The owner must be a [SettingOwner.Feature]. */
    fun register(entry: SettingEntry): RegistrationResult {
        val copy = entry.copy(sectionPath = entry.sectionPath.toList(), synonyms = entry.synonyms.toList())
        return synchronized(lock) {
            if (copy.owner !is SettingOwner.Feature) return@synchronized RegistrationResult.WRONG_SECTION_FOR_OWNER
            val path = copy.sectionPath
            if (path.isEmpty() || path.any { !isValidSettingsId(it) }) return@synchronized RegistrationResult.BAD_SECTION_PATH
            if (path.size > MAX_DEPTH) return@synchronized RegistrationResult.TOO_DEEP
            if (path.first() == SettingSections.PLUGINS) return@synchronized RegistrationResult.WRONG_SECTION_FOR_OWNER
            store(copy, copy.id.id, featureTitles, MAX_FEATURE_ENTRIES, perOwner = Int.MAX_VALUE)
        }
    }

    /**
     * Registers a plugin's setting. [ownerId] must come from the caller's verified identity.
     * Never throws for plugin-derived content.
     */
    fun registerPlugin(ownerId: String, setting: PluginSetting): PluginRegistrationResult =
        if (registerPluginDetailed(ownerId, setting) == RegistrationResult.REGISTERED) {
            PluginRegistrationResult.REGISTERED
        } else {
            PluginRegistrationResult.REJECTED
        }

    internal fun registerPluginDetailed(ownerId: String, setting: PluginSetting): RegistrationResult {
        val owner = SettingOwner.Plugin.ofOrNull(ownerId) ?: return RegistrationResult.WRONG_SECTION_FOR_OWNER
        if (setting.localId.contains('.')) return RegistrationResult.BAD_SECTION_PATH
        val id = SettingId.ofOrNull("$ownerId.${setting.localId}") ?: return RegistrationResult.BAD_SECTION_PATH
        val entry = SettingEntry(
            id, listOf(SettingSections.PLUGINS), setting.title, setting.explanation, setting.synonyms.toList(), owner,
        )
        return synchronized(lock) {
            if (!plainSpacesOnly(entry.title) || !hasNoLookalikeMix(entry.title)) return@synchronized RegistrationResult.BAD_TITLE
            if (!plainSpacesOnly(entry.explanation)) return@synchronized RegistrationResult.NO_EXPLANATION
            if (!entry.synonyms.all { plainSpacesOnly(it) }) return@synchronized RegistrationResult.BAD_SYNONYMS
            store(entry, "plugin:" + id.id, pluginTitles, MAX_PLUGIN_ENTRIES, MAX_ENTRIES_PER_PLUGIN)
        }
    }

    /**
     * Removes every entry of [owner] and releases their ids and titles, so the owner can register again
     * (an uninstall, then a reinstall). Returns how many entries went.
     */
    fun removeOwner(owner: SettingOwner): Int = synchronized(lock) {
        val doomed = entries.entries.filter { it.value.entry.owner == owner }
        for ((key, stored) in doomed) {
            entries.remove(key)
            (if (stored.isPlugin) pluginTitles else featureTitles).remove(stored.titlePhrase)
        }
        doomed.size
    }

    /** Every entry, in registration order. */
    fun all(): List<SettingEntry> = synchronized(lock) { entries.values.map { it.entry } }

    /** The feature entry with [id], never a plugin entry. */
    fun find(id: SettingId): SettingEntry? = synchronized(lock) { entries[id.id]?.entry }

    /**
     * The plugin entry of [ownerId] with the built id `ownerId.localId`. Null for a [localId] with a dot
     * or when the stored owner is not [ownerId]. A plugin [SettingId] string can equal a feature id, so UI
     * code must route by owner and id together, never by the id string alone.
     */
    fun findPlugin(ownerId: String, localId: String): SettingEntry? {
        if (localId.contains('.')) return null
        return synchronized(lock) { entries["plugin:$ownerId.$localId"]?.entry }?.takeIf { it.owner.id == ownerId }
    }

    /** The entries owned by plugins, all under [SettingSections.PLUGINS]. */
    fun pluginEntries(): List<SettingEntry> = all().filter { it.owner is SettingOwner.Plugin }

    /**
     * Entries that match [query], best first (REQ-CORE-051). Case-, diacritic- and width-insensitive. Every
     * query word must start a word of the title, a synonym or the explanation. Order: title equal to the
     * query, title starts with it, all words in the title, a synonym equal to it, all words in title and
     * synonyms, then anywhere. Within one rank a feature entry comes before a plugin entry, then
     * registration order. A blank query, or one of more than [MAX_QUERY_WORDS] words, returns nothing.
     */
    fun search(query: String): List<SettingEntry> {
        val queryWords = SearchText.words(query)
        if (queryWords.isEmpty() || queryWords.size > MAX_QUERY_WORDS) return emptyList()
        val phrase = queryWords.joinToString(" ")
        val snapshot = synchronized(lock) { entries.values.toList() }
        val scored = ArrayList<Pair<Stored, Int>>()
        for (stored in snapshot) {
            val tier = tierOf(stored, queryWords, phrase) ?: continue
            scored.add(stored to tier)
        }
        return scored
            .sortedWith(compareBy<Pair<Stored, Int>>({ it.second }, { if (it.first.isPlugin) 1 else 0 }))
            .map { it.first.entry }
    }

    private fun tierOf(s: Stored, queryWords: List<String>, phrase: String): Int? = when {
        s.titlePhrase == phrase -> 0
        s.titlePhrase.startsWith(phrase) -> 1
        covered(queryWords, s.titleWords) -> 2
        s.synonymWords.any { it.joinToString(" ") == phrase } -> 3
        covered(queryWords, s.titleWords + s.synonymWords.flatten()) -> 4
        covered(queryWords, s.titleWords + s.synonymWords.flatten() + s.explanationWords) -> 5
        else -> null
    }

    private fun covered(queryWords: List<String>, words: List<String>): Boolean =
        queryWords.all { q -> words.any { it.startsWith(q) } }

    /** Caller holds [lock]. */
    private fun store(
        entry: SettingEntry,
        key: String,
        namespaceTitles: HashSet<String>,
        namespaceCap: Int,
        perOwner: Int,
    ): RegistrationResult {
        val titleWords = SearchText.words(entry.title)
        if (!isLine(entry.title, MAX_TITLE_LENGTH) || !marksWithinCap(entry.title) || titleWords.isEmpty() || titleWords.size > MAX_QUERY_WORDS) {
            return RegistrationResult.BAD_TITLE
        }
        val explanationWords = SearchText.words(entry.explanation)
        if (!isLine(entry.explanation, MAX_EXPLANATION_LENGTH) || !marksWithinCap(entry.explanation) || explanationWords.isEmpty()) {
            return RegistrationResult.NO_EXPLANATION
        }
        if (entry.synonyms.size > MAX_SYNONYMS) return RegistrationResult.BAD_SYNONYMS
        val synonymWords = entry.synonyms.map { syn ->
            val w = SearchText.words(syn)
            if (!isLine(syn, MAX_SYNONYM_LENGTH) || !marksWithinCap(syn) || w.isEmpty() || w.size > MAX_QUERY_WORDS) {
                return RegistrationResult.BAD_SYNONYMS
            }
            w
        }
        if (key in entries) return RegistrationResult.DUPLICATE_ID
        val phrase = titleWords.joinToString(" ")
        if (entry.owner is SettingOwner.Plugin && (phrase in featureTitles || phrase in reserved)) {
            return RegistrationResult.RESERVED_TITLE
        }
        if (phrase in namespaceTitles) return RegistrationResult.DUPLICATE_TITLE
        val inNamespace = entries.values.count { it.isPlugin == (entry.owner is SettingOwner.Plugin) }
        if (inNamespace >= namespaceCap) return RegistrationResult.REGISTRY_FULL
        if (entries.values.count { it.entry.owner == entry.owner } >= perOwner) return RegistrationResult.OWNER_FULL
        entries[key] = Stored(entry, phrase, titleWords, synonymWords, explanationWords)
        namespaceTitles.add(phrase)
        return RegistrationResult.REGISTERED
    }

    private fun foldedTitle(title: String): String = SearchText.words(title).joinToString(" ")

    private fun isLine(text: String, max: Int): Boolean {
        if (text.isBlank() || text.length > max) return false
        var hasLetterOrDigit = false
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when (Character.getType(cp).toByte()) {
                Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                Character.UNASSIGNED, Character.PRIVATE_USE, Character.SURROGATE -> return false
            }
            if (Character.isLetterOrDigit(cp)) hasLetterOrDigit = true
            i += Character.charCount(cp)
        }
        return hasLetterOrDigit
    }

    /**
     * False when one word has letters from two or more scripts outside Han, Hiragana, Katakana, Hangul and
     * Bopomofo (Common and Inherited ignored). So Latin mixes only with those CJK scripts.
     */
    private fun hasNoLookalikeMix(title: String): Boolean = SearchText.words(title).all { word ->
        val scripts = HashSet<Character.UnicodeScript>()
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            if (Character.isLetter(cp)) {
                val script = Character.UnicodeScript.of(cp)
                if (script != Character.UnicodeScript.COMMON && script != Character.UnicodeScript.INHERITED && script !in CJK_SCRIPTS) {
                    scripts.add(script)
                }
            }
            i += Character.charCount(cp)
        }
        scripts.size <= 1
    }

    /**
     * False when [text] has a space separator other than U+0020 or U+3000 (it could split a spoofed word),
     * or an invisible filler of [SearchText.isInvisibleFiller] (it could hide inside one).
     */
    private fun plainSpacesOnly(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (SearchText.isInvisibleFiller(cp)) return false
            if (Character.getType(cp).toByte() == Character.SPACE_SEPARATOR && cp != 0x20 && cp != 0x3000) return false
            i += Character.charCount(cp)
        }
        return true
    }

    /** False when a base character carries more than [MAX_MARKS_PER_BASE] combining marks in a row. */
    private fun marksWithinCap(text: String): Boolean {
        var run = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val type = Character.getType(cp).toByte()
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                run++
                if (run > MAX_MARKS_PER_BASE) return false
            } else {
                run = 0
            }
            i += Character.charCount(cp)
        }
        return true
    }

    companion object {
        /** Levels below the settings root: the category id only (REQ-CORE-050, REQ-UX-130). */
        const val MAX_DEPTH = 1
        const val MAX_FEATURE_ENTRIES = 1024
        const val MAX_PLUGIN_ENTRIES = 1024
        const val MAX_ENTRIES_PER_PLUGIN = 64
        const val MAX_ENTRIES = MAX_FEATURE_ENTRIES + MAX_PLUGIN_ENTRIES
        const val MAX_TITLE_LENGTH = 80
        const val MAX_EXPLANATION_LENGTH = 200
        const val MAX_SYNONYMS = 16
        const val MAX_SYNONYM_LENGTH = 64
        const val MAX_QUERY_WORDS = 8
        const val MAX_MARKS_PER_BASE = 3
        private val CJK_SCRIPTS = setOf(
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL, Character.UnicodeScript.BOPOMOFO,
        )
    }
}
