package com.furgo.launcher.core.state.settings

import com.furgo.launcher.core.state.settings.RegistrationResult.REGISTERED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags: REQ-CORE-050, REQ-CORE-051. */
class SettingsRegistryTest {
    private val feature = SettingOwner.Feature("display")
    private val plugin = SettingOwner.Plugin("com.example.weather")

    private fun entry(
        id: String,
        title: String,
        path: List<String> = listOf("display"),
        explanation: String = "Changes how $title behaves.",
        synonyms: List<String> = emptyList(),
        owner: SettingOwner = feature,
    ) = SettingEntry(SettingId(id), path, title, explanation, synonyms, owner)

    private fun sample(): SettingsRegistry {
        val r = SettingsRegistry()
        listOf(
            entry("brightness", "Brightness", synonyms = listOf("dim", "backlight")),
            entry("brightness.night", "Brightness at night", path = listOf("display", "night")),
            entry("theme", "Day/night theme", explanation = "Chooses light or dark colours.", synonyms = listOf("dark mode")),
            entry("cafe", "Café mode", path = listOf("apps"), explanation = "Hides the clutter."),
            entry("units", "Speed units", path = listOf("vehicle"), explanation = "Shows kilometres or miles per hour."),
            entry(
                "weather.city", "Weather city", path = listOf("plugins", "weather"),
                explanation = "City shown on the forecast tile.", synonyms = listOf("forecast place"),
                owner = plugin,
            ),
        ).forEach { assertEquals(REGISTERED, r.register(it)) }
        return r
    }

    @Test
    fun entryCarriesIdPathTitleExplanationSynonymsAndOwner() {
        val e = sample().find(SettingId("brightness"))!!
        assertEquals(listOf("display"), e.sectionPath)
        assertEquals("Brightness", e.title)
        assertTrue(e.explanation.isNotBlank())
        assertEquals(listOf("dim", "backlight"), e.synonyms)
        assertEquals(feature, e.owner)
        assertEquals(plugin, sample().find(SettingId("weather.city"))!!.owner)
    }

    @Test
    fun walkOfRegistryFindsNoEntryDeeperThanTwoLevelsOrWithoutExplanation() {
        for (e in sample().all()) {
            assertTrue(e.id.id, e.sectionPath.size in 1..SettingsRegistry.MAX_DEPTH)
            assertTrue(e.id.id, e.explanation.isNotBlank())
        }
    }

    @Test
    fun entryThreeLevelsDeepIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.TOO_DEEP, r.register(entry("a", "A", path = listOf("x", "y", "z"))))
        assertEquals(REGISTERED, r.register(entry("b", "B", path = listOf("x", "y"))))
        assertTrue(r.all().none { it.id.id == "a" })
    }

    @Test
    fun entryWithEmptyOrMalformedPathIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("a", "A", path = emptyList())))
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("b", "B", path = listOf("Display"))))
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("c", "C", path = listOf("a", ""))))
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun entryWithoutExplanationIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("a", "A", explanation = "")))
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("b", "B", explanation = "  \t ")))
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("c", "C", explanation = "one\ntwo")))
        assertEquals(
            RegistrationResult.NO_EXPLANATION,
            r.register(entry("d", "D", explanation = "x".repeat(SettingsRegistry.MAX_EXPLANATION_LENGTH + 1))),
        )
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun badTitleAndSynonymsAreRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("a", " ")))
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("b", "...")))
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("c", "x".repeat(SettingsRegistry.MAX_TITLE_LENGTH + 1))))
        assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("d", "D", synonyms = listOf(""))))
        assertEquals(
            RegistrationResult.BAD_SYNONYMS,
            r.register(entry("e", "E", synonyms = List(SettingsRegistry.MAX_SYNONYMS + 1) { "s$it" })),
        )
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun malformedIdsThrowAtConstruction() {
        assertThrows(IllegalArgumentException::class.java) { SettingId("") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("Has Space") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("UPPER") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("a/b") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("a".repeat(65)) }
        SettingId("a".repeat(64))
        assertThrows(IllegalArgumentException::class.java) { SettingOwner.Plugin("Bad Id") }
        assertThrows(IllegalArgumentException::class.java) { SettingOwner.Feature("") }
    }

    @Test
    fun duplicateIdIsRejectedAndFirstEntryKept() {
        val r = SettingsRegistry()
        assertEquals(REGISTERED, r.register(entry("a", "First")))
        assertEquals(RegistrationResult.DUPLICATE_ID, r.register(entry("a", "Second")))
        assertEquals(RegistrationResult.DUPLICATE_ID, r.register(entry("a", "First")))
        assertEquals(listOf("First"), r.all().map { it.title })
    }

    @Test
    fun duplicateTitleAfterFoldingIsRejected() {
        val r = SettingsRegistry()
        assertEquals(REGISTERED, r.register(entry("a", "Café mode")))
        assertEquals(RegistrationResult.DUPLICATE_TITLE, r.register(entry("b", "CAFE  Mode!")))
        assertEquals(1, r.all().size)
    }

    @Test
    fun registryIsCapped() {
        val r = SettingsRegistry()
        for (i in 0 until SettingsRegistry.MAX_ENTRIES) assertEquals(REGISTERED, r.register(entry("s$i", "Title $i")))
        assertEquals(RegistrationResult.REGISTRY_FULL, r.register(entry("extra", "Extra title")))
        assertEquals(SettingsRegistry.MAX_ENTRIES, r.all().size)
    }

    @Test
    fun pluginEntriesMustSitUnderPluginsSectionAndFeaturesMustNot() {
        val r = SettingsRegistry()
        assertEquals(
            RegistrationResult.WRONG_SECTION_FOR_OWNER,
            r.register(entry("a", "A", path = listOf("display"), owner = plugin)),
        )
        assertEquals(
            RegistrationResult.WRONG_SECTION_FOR_OWNER,
            r.register(entry("b", "B", path = listOf("plugins", "x"), owner = feature)),
        )
        assertEquals(REGISTERED, r.register(entry("c", "C", path = listOf("plugins"), owner = plugin)))
        assertEquals(listOf("c"), r.pluginEntries().map { it.id.id })
    }

    @Test
    fun searchingEveryTitleReturnsThatEntryFirst() {
        val r = sample()
        for (e in r.all()) {
            assertEquals(e.title, e.id, r.search(e.title).firstOrNull()?.id)
            assertEquals(e.title, e.id, r.search(e.title.uppercase()).firstOrNull()?.id)
        }
    }

    @Test
    fun titlePrefixOfAnotherTitleStillReturnsTheExactTitleFirst() {
        val r = sample()
        assertEquals(listOf("brightness", "brightness.night"), r.search("brightness").map { it.id.id })
        assertEquals("brightness.night", r.search("Brightness at night").first().id.id)
    }

    @Test
    fun searchingASynonymReturnsTheEntry() {
        val r = sample()
        assertEquals("brightness", r.search("backlight").first().id.id)
        assertEquals("theme", r.search("Dark Mode").first().id.id)
        assertEquals("weather.city", r.search("forecast place").first().id.id)
    }

    @Test
    fun searchReadsTheExplanation() {
        val r = sample()
        assertEquals(listOf("units"), r.search("miles").map { it.id.id })
        assertEquals(listOf("theme"), r.search("light dark").map { it.id.id })
    }

    @Test
    fun searchIgnoresCaseAndDiacriticsInBothDirections() {
        val r = sample()
        assertEquals("cafe", r.search("CAFE").first().id.id)
        assertEquals("cafe", r.search("café").first().id.id)
        assertEquals("cafe", r.search("Café").first().id.id)
        assertEquals("cafe", r.search("CAFÉ MODE").first().id.id)
    }

    @Test
    fun titleMatchesRankBeforeSynonymAndExplanationMatches() {
        val r = SettingsRegistry()
        r.register(entry("expl", "Alpha", explanation = "Related to volume."))
        r.register(entry("syn", "Beta", synonyms = listOf("volume level")))
        r.register(entry("title", "Master volume"))
        assertEquals(listOf("title", "syn", "expl"), r.search("volume").map { it.id.id })
    }

    @Test
    fun blankOrNoMatchQueryReturnsNothing() {
        val r = sample()
        assertTrue(r.search("").isEmpty())
        assertTrue(r.search("   ").isEmpty())
        assertTrue(r.search("!!!").isEmpty())
        assertTrue(r.search("zzzzqq").isEmpty())
    }

    @Test
    fun everyQueryWordMustMatch() {
        val r = sample()
        assertTrue(r.search("brightness zzzz").isEmpty())
    }

    @Test
    fun hugeQueryIsBounded() {
        val r = sample()
        r.search("brightness ".repeat(10_000))
    }

    @Test
    fun pluginSettingIsFoundByTitleAndSitsInPluginsSection() {
        val r = sample()
        val found = r.search("Weather city").first()
        assertEquals("weather.city", found.id.id)
        assertEquals("plugins", found.sectionPath.first())
        assertNotNull(r.pluginEntries().firstOrNull { it.id.id == "weather.city" })
        assertTrue(r.pluginEntries().all { it.sectionPath.first() == SettingSections.PLUGINS })
        assertNull(r.find(SettingId("missing")))
    }

    @Test
    fun laterRegistrationBecomesSearchable() {
        val r = sample()
        assertTrue(r.search("Tyre pressure").isEmpty())
        assertEquals(REGISTERED, r.register(entry("tyres", "Tyre pressure", path = listOf("vehicle"))))
        assertEquals("tyres", r.search("tyre pressure").first().id.id)
    }

    @Test
    fun searchOver2048EntriesIsFast() {
        val r = SettingsRegistry()
        for (i in 0 until SettingsRegistry.MAX_ENTRIES) r.register(entry("s$i", "Setting number $i"))
        val start = System.nanoTime()
        r.search("setting number 77")
        assertTrue((System.nanoTime() - start) / 1_000_000 < 500)
    }
}
