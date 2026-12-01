package com.furgo.launcher.core.state.settings

import com.furgo.launcher.core.common.SearchText

/** The answer of [SettingsRegistry.register]. */
enum class RegistrationResult {
    REGISTERED,
    DUPLICATE_ID,
    DUPLICATE_TITLE,
    REGISTRY_FULL,
    BAD_SECTION_PATH,
    TOO_DEEP,
    BAD_TITLE,
    NO_EXPLANATION,
    BAD_SYNONYMS,
    WRONG_SECTION_FOR_OWNER,
}

/** Section ids the registry itself knows. */
object SettingSections {
    /** Every plugin setting lives under this root section (REQ-CORE-051). Launcher features cannot use it. */
    const val PLUGINS = "plugins"
}

/**
 * Where every domain registers its settings (REQ-CORE-050, REQ-CORE-051). Settings screens read it;
 * values are stored elsewhere.
 *
 * An entry is accepted only when: its id is new and its folded title is new (so searching a title
 * returns that entry first); its section path has one or two valid ids; title and explanation are
 * non-blank single lines within their caps; synonyms are within their caps; plugin entries sit under
 * [SettingSections.PLUGINS] and feature entries do not. Registration never throws for entry content.
 *
 * Thread-safe.
 */
class SettingsRegistry {
    private val lock = Any()
    private val entries = LinkedHashMap<SettingId, SettingEntry>()
    private val titles = HashSet<String>()

    fun register(entry: SettingEntry): RegistrationResult = synchronized(lock) {
        val problem = validate(entry)
        if (problem != null) return problem
        if (entry.id in entries) return RegistrationResult.DUPLICATE_ID
        val folded = foldedTitle(entry.title)
        if (folded in titles) return RegistrationResult.DUPLICATE_TITLE
        if (entries.size >= MAX_ENTRIES) return RegistrationResult.REGISTRY_FULL
        entries[entry.id] = entry
        titles.add(folded)
        RegistrationResult.REGISTERED
    }

    /** Every entry, in registration order. */
    fun all(): List<SettingEntry> = synchronized(lock) { entries.values.toList() }

    fun find(id: SettingId): SettingEntry? = synchronized(lock) { entries[id] }

    /** The entries owned by plugins, all under [SettingSections.PLUGINS]. */
    fun pluginEntries(): List<SettingEntry> = all().filter { it.owner is SettingOwner.Plugin }

    /**
     * Entries that match [query], best first (REQ-CORE-051). Case- and diacritic-insensitive. Every query
     * word must start a word of the title, a synonym or the explanation. Order: title equal to the query,
     * title starts with it, all words in the title, a synonym equal to it, all words in title and
     * synonyms, then anywhere. Ties keep registration order. A blank query returns nothing.
     */
    fun search(query: String): List<SettingEntry> {
        val queryWords = SearchText.words(query).take(MAX_QUERY_WORDS)
        if (queryWords.isEmpty()) return emptyList()
        val phrase = queryWords.joinToString(" ")
        val scored = ArrayList<Pair<Int, SettingEntry>>()
        for (entry in all()) {
            val tier = tierOf(entry, queryWords, phrase) ?: continue
            scored.add(tier to entry)
        }
        return scored.sortedBy { it.first }.map { it.second }
    }

    private fun tierOf(entry: SettingEntry, queryWords: List<String>, phrase: String): Int? {
        val title = SearchText.words(entry.title)
        val titlePhrase = title.joinToString(" ")
        val synonyms = entry.synonyms.map { SearchText.words(it) }
        val synonymWords = synonyms.flatten()
        return when {
            titlePhrase == phrase -> 0
            titlePhrase.startsWith(phrase) -> 1
            covered(queryWords, title) -> 2
            synonyms.any { it.joinToString(" ") == phrase } -> 3
            covered(queryWords, title + synonymWords) -> 4
            covered(queryWords, title + synonymWords + SearchText.words(entry.explanation)) -> 5
            else -> null
        }
    }

    private fun covered(queryWords: List<String>, words: List<String>): Boolean =
        queryWords.all { q -> words.any { it.startsWith(q) } }

    private fun validate(entry: SettingEntry): RegistrationResult? {
        val path = entry.sectionPath
        if (path.isEmpty() || path.any { !isValidSettingsId(it) }) return RegistrationResult.BAD_SECTION_PATH
        if (path.size > MAX_DEPTH) return RegistrationResult.TOO_DEEP
        val inPlugins = path.first() == SettingSections.PLUGINS
        if ((entry.owner is SettingOwner.Plugin) != inPlugins) return RegistrationResult.WRONG_SECTION_FOR_OWNER
        if (!isLine(entry.title, MAX_TITLE_LENGTH) || foldedTitle(entry.title).isEmpty()) return RegistrationResult.BAD_TITLE
        if (!isLine(entry.explanation, MAX_EXPLANATION_LENGTH)) return RegistrationResult.NO_EXPLANATION
        if (entry.synonyms.size > MAX_SYNONYMS || entry.synonyms.any { !isLine(it, MAX_SYNONYM_LENGTH) }) {
            return RegistrationResult.BAD_SYNONYMS
        }
        return null
    }

    private fun foldedTitle(title: String): String = SearchText.words(title).joinToString(" ")

    private fun isLine(text: String, max: Int): Boolean =
        text.isNotBlank() && text.length <= max && text.none { it == '\n' || it == '\r' || it == ' ' || it == ' ' }

    companion object {
        /** Levels below the settings root (REQ-CORE-050). */
        const val MAX_DEPTH = 2
        const val MAX_ENTRIES = 2048
        const val MAX_TITLE_LENGTH = 80
        const val MAX_EXPLANATION_LENGTH = 200
        const val MAX_SYNONYMS = 16
        const val MAX_SYNONYM_LENGTH = 64
        const val MAX_QUERY_WORDS = 8
    }
}
