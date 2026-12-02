package com.furgo.launcher.core.state.settings

import com.furgo.launcher.core.common.u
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

    private fun pluginSetting(
        local: String,
        title: String,
        explanation: String = "Changes how $title behaves.",
        synonyms: List<String> = emptyList(),
    ) = PluginSetting(local, title, explanation, synonyms)

    private fun sample(): SettingsRegistry {
        val r = SettingsRegistry()
        listOf(
            entry("brightness", "Brightness", synonyms = listOf("dim", "backlight")),
            entry("brightness.night", "Brightness at night"),
            entry("theme", "Day/night theme", explanation = "Chooses light or dark colours.", synonyms = listOf("dark mode")),
            entry("cafe", "Caf${u(0xE9)} mode", path = listOf("apps"), explanation = "Hides the clutter."),
            entry("units", "Speed units", path = listOf("vehicle"), explanation = "Shows kilometres or miles per hour."),
        ).forEach { assertEquals(REGISTERED, r.register(it)) }
        assertEquals(
            PluginRegistrationResult.REGISTERED,
            r.registerPlugin(
                "com.example.weather",
                pluginSetting(
                    "city", "Weather city", "City shown on the forecast tile.", listOf("forecast place"),
                ),
            ),
        )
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
        assertEquals(plugin, sample().findPlugin("com.example.weather", "city")!!.owner)
    }

    @Test
    fun walkOfRegistryFindsNoEntryDeeperThanOneLevelOrWithoutExplanation() {
        for (e in sample().all()) {
            assertEquals(e.id.id, 1, e.sectionPath.size)
            assertTrue(e.id.id, e.explanation.isNotBlank())
        }
    }

    @Test
    fun entryTwoOrThreeLevelsDeepIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.TOO_DEEP, r.register(entry("a", "A", path = listOf("x", "y"))))
        assertEquals(RegistrationResult.TOO_DEEP, r.register(entry("b", "B", path = listOf("x", "y", "z"))))
        assertEquals(REGISTERED, r.register(entry("c", "C", path = listOf("x"))))
        assertEquals(listOf("c"), r.all().map { it.id.id })
    }

    @Test
    fun entryWithEmptyOrMalformedPathIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("a", "A", path = emptyList())))
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("b", "B", path = listOf("Display"))))
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.register(entry("c", "C", path = listOf(""))))
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun entryWithoutExplanationIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("a", "A", explanation = "")))
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("b", "B", explanation = "  \t ")))
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("c", "C", explanation = "one\ntwo")))
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("e", "E", explanation = "...")))
        assertEquals(
            RegistrationResult.NO_EXPLANATION,
            r.register(entry("d", "D", explanation = "x".repeat(SettingsRegistry.MAX_EXPLANATION_LENGTH + 1))),
        )
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun controlFormatAndSeparatorCharactersAreRejectedInEveryText() {
        val bad = listOf("\u0007", "${u(0x200B)}", "${u(0x202E)}", "${u(0xAD)}", "${u(0x2028)}", "${u(0x2029)}", "\u0085", "\r")
        for ((i, ch) in bad.withIndex()) {
            val r = SettingsRegistry()
            assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("a$i", "Ti${ch}tle")))
            assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("b$i", "B", explanation = "Ex${ch}plain")))
            assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("c$i", "C", synonyms = listOf("sy${ch}n"))))
            assertTrue(r.all().isEmpty())
        }
    }

    @Test
    fun badTitleAndSynonymsAreRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("a", " ")))
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("b", "...")))
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("c", "x".repeat(SettingsRegistry.MAX_TITLE_LENGTH + 1))))
        assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("d", "D", synonyms = listOf(""))))
        assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("f", "F", synonyms = listOf("--"))))
        assertEquals(
            RegistrationResult.BAD_SYNONYMS,
            r.register(entry("e", "E", synonyms = List(SettingsRegistry.MAX_SYNONYMS + 1) { "s$it" })),
        )
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun synonymLengthAndWordCapsHold() {
        val r = SettingsRegistry()
        assertEquals(
            RegistrationResult.BAD_SYNONYMS,
            r.register(entry("a", "A", synonyms = listOf("x".repeat(SettingsRegistry.MAX_SYNONYM_LENGTH + 1)))),
        )
        assertEquals(
            REGISTERED,
            r.register(entry("b", "B", synonyms = listOf("x".repeat(SettingsRegistry.MAX_SYNONYM_LENGTH)))),
        )
        assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("c", "C", synonyms = listOf("a b c d e f g h i"))))
        assertEquals(REGISTERED, r.register(entry("d", "D", synonyms = listOf("a b c d e f g h"))))
    }

    @Test
    fun titleOfNineWordsIsRejectedAndItsEightWordPrefixIsFoundFirst() {
        val r = SettingsRegistry()
        val eight = "one two three four five six seven eight"
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("nine", "$eight nine")))
        assertEquals(REGISTERED, r.register(entry("eight", eight)))
        assertEquals(listOf("eight"), r.search(eight).map { it.id.id })
        assertEquals("eight", r.search(eight).first().id.id)
    }

    @Test
    fun queryOfMoreThanEightWordsReturnsNothing() {
        val r = SettingsRegistry()
        r.register(entry("eight", "one two three four five six seven eight"))
        assertTrue(r.search("one two three four five six seven eight nine").isEmpty())
    }

    @Test
    fun malformedIdsThrowAtConstructionAndOrNullFactoriesReturnNull() {
        assertThrows(IllegalArgumentException::class.java) { SettingId("") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("Has Space") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("UPPER") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("a/b") }
        assertThrows(IllegalArgumentException::class.java) { SettingId("a".repeat(65)) }
        SettingId("a".repeat(64))
        assertThrows(IllegalArgumentException::class.java) { SettingOwner.Plugin("Bad Id") }
        assertThrows(IllegalArgumentException::class.java) { SettingOwner.Feature("") }
        assertNull(SettingId.ofOrNull("Bad Id"))
        assertNull(SettingOwner.Plugin.ofOrNull("a".repeat(65)))
        assertNull(SettingOwner.Feature.ofOrNull(""))
        assertEquals(SettingOwner.Plugin("com.example.app"), SettingOwner.Plugin.fromPackageName("com.example.app"))
        assertNull(SettingOwner.Plugin.fromPackageName("com.Example.App"))
        assertNull(SettingOwner.Plugin.fromPackageName("com." + "a".repeat(70)))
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
        assertEquals(REGISTERED, r.register(entry("a", "Caf${u(0xE9)} mode")))
        assertEquals(RegistrationResult.DUPLICATE_TITLE, r.register(entry("b", "CAFE  Mode!")))
        assertEquals(RegistrationResult.DUPLICATE_TITLE, r.register(entry("c", "${u(0xFF23)}afe mode")))
        assertEquals(1, r.all().size)
    }

    @Test
    fun featureBudgetIsCappedAndPluginsCannotUseIt() {
        val r = SettingsRegistry()
        for (i in 0 until SettingsRegistry.MAX_FEATURE_ENTRIES) assertEquals(REGISTERED, r.register(entry("s$i", "Title $i")))
        assertEquals(RegistrationResult.REGISTRY_FULL, r.register(entry("extra", "Extra title")))
        assertEquals(SettingsRegistry.MAX_FEATURE_ENTRIES, r.all().size)
    }

    @Test
    fun pluginsCannotFillTheRegistryAgainstFeatures() {
        val r = SettingsRegistry()
        for (p in 0 until SettingsRegistry.MAX_PLUGIN_ENTRIES / SettingsRegistry.MAX_ENTRIES_PER_PLUGIN) {
            for (i in 0 until SettingsRegistry.MAX_ENTRIES_PER_PLUGIN) {
                assertEquals(
                    RegistrationResult.REGISTERED,
                    r.registerPluginDetailed("p$p", pluginSetting("s$i", "Plugin $p setting $i")),
                )
            }
        }
        assertEquals(
            RegistrationResult.REGISTRY_FULL,
            r.registerPluginDetailed("late", pluginSetting("one", "Late plugin setting")),
        )
        assertEquals(REGISTERED, r.register(entry("first.party", "First party setting")))
    }

    @Test
    fun onePluginIsCappedAtItsOwnBudget() {
        val r = SettingsRegistry()
        for (i in 0 until SettingsRegistry.MAX_ENTRIES_PER_PLUGIN) {
            assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("s$i", "Setting $i")))
        }
        assertEquals(RegistrationResult.OWNER_FULL, r.registerPluginDetailed("p", pluginSetting("more", "One more")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("q", pluginSetting("more", "One more")))
    }

    @Test
    fun pluginEntriesAreForcedUnderPluginsSectionAndOwner() {
        val r = SettingsRegistry()
        assertEquals(PluginRegistrationResult.REGISTERED, r.registerPlugin("vendor.app", pluginSetting("opt", "Option")))
        val e = r.findPlugin("vendor.app", "opt")!!
        assertEquals(listOf("plugins"), e.sectionPath)
        assertEquals(SettingOwner.Plugin("vendor.app"), e.owner)
        assertEquals("vendor.app.opt", e.id.id)
        assertEquals(listOf(e), r.pluginEntries())
    }

    @Test
    fun featureEntryApiRejectsPluginOwnerAndPluginsSection() {
        val r = SettingsRegistry()
        assertEquals(
            RegistrationResult.WRONG_SECTION_FOR_OWNER,
            r.register(entry("a", "A", path = listOf("plugins"), owner = plugin)),
        )
        assertEquals(
            RegistrationResult.WRONG_SECTION_FOR_OWNER,
            r.register(entry("b", "B", path = listOf("display"), owner = plugin)),
        )
        assertEquals(
            RegistrationResult.WRONG_SECTION_FOR_OWNER,
            r.register(entry("c", "C", path = listOf("plugins"), owner = feature)),
        )
        assertTrue(r.all().isEmpty())
    }

    @Test
    fun pluginCannotImpersonateAnotherPluginOrChooseItsOwnerId() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("a", pluginSetting("x", "Alpha")))
        assertEquals(RegistrationResult.BAD_SECTION_PATH, r.registerPluginDetailed("a", pluginSetting("b.x", "Beta")))
        assertEquals(RegistrationResult.WRONG_SECTION_FOR_OWNER, r.registerPluginDetailed("Bad Owner", pluginSetting("x", "Gamma")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("a.b", pluginSetting("x", "Delta")))
        assertEquals(listOf("a.x", "a.b.x"), r.all().map { it.id.id })
        assertEquals("Alpha", r.findPlugin("a", "x")!!.title)
        assertEquals("Delta", r.findPlugin("a.b", "x")!!.title)
    }

    @Test
    fun pluginGetsOneGenericRejection() {
        val r = SettingsRegistry()
        assertEquals(PluginRegistrationResult.REGISTERED, r.registerPlugin("p", pluginSetting("x", "Same")))
        assertEquals(PluginRegistrationResult.REJECTED, r.registerPlugin("p", pluginSetting("x", "Other")))
        assertEquals(PluginRegistrationResult.REJECTED, r.registerPlugin("p", pluginSetting("y", "Same")))
        assertEquals(PluginRegistrationResult.REJECTED, r.registerPlugin("p", pluginSetting("z", "Z", explanation = "")))
    }

    @Test
    fun pluginCannotTakeACoreIdWhateverTheOrder() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("display", pluginSetting("brightness", "Plugin one")))
        assertEquals(REGISTERED, r.register(entry("display.brightness", "Core brightness")))
        assertEquals("Core brightness", r.find(SettingId("display.brightness"))!!.title)
        assertEquals("Plugin one", r.findPlugin("display", "brightness")!!.title)
        assertNull(r.find(SettingId("display.nothing")))

        val r2 = SettingsRegistry()
        assertEquals(REGISTERED, r2.register(entry("display.brightness", "Core brightness")))
        assertEquals(RegistrationResult.REGISTERED, r2.registerPluginDetailed("display", pluginSetting("brightness", "Plugin one")))
        assertEquals("Core brightness", r2.find(SettingId("display.brightness"))!!.title)
    }

    @Test
    fun pluginTitleEqualToACoreTitleIsRejectedEvenWhenTheCoreEntryComesLater() {
        val r = SettingsRegistry(reservedCoreTitles = setOf("Brightness"))
        assertEquals(RegistrationResult.RESERVED_TITLE, r.registerPluginDetailed("p", pluginSetting("a", "BRIGHTNESS")))
        assertEquals(RegistrationResult.RESERVED_TITLE, r.registerPluginDetailed("p", pluginSetting("b", "Brightness!")))
        assertEquals(REGISTERED, r.register(entry("brightness", "Brightness")))
        assertEquals(RegistrationResult.RESERVED_TITLE, r.registerPluginDetailed("p", pluginSetting("c", "brightness")))
        assertEquals(listOf("brightness"), r.search("brightness").map { it.id.id })
    }

    @Test
    fun coreTitleRegisteredAfterAPluginTitleStillWinsTheTie() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("a", "Volume")))
        assertEquals(REGISTERED, r.register(entry("volume", "Volume")))
        val found = r.search("volume")
        assertEquals(2, found.size)
        assertEquals(feature, found[0].owner)
        assertEquals(SettingOwner.Plugin("p"), found[1].owner)
    }

    @Test
    fun pluginTitleMixingLookalikeScriptsInOneWordIsRejected() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("a", "B${u(0x430)}ckup")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("b", "Alph${u(0x3B1)}")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("c", "A${u(0x531)}b")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("e", u(0xA4D0) + "luetooth")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("f", u(0x1401) + "bc")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("g", u(0x2C80) + "bc")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("h", u(0x2D30) + "bc")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("i", u(0x16A0) + "bc")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("j", u(0xA4D0, 0xA4D1))))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("k", u(0x1401, 0x1402))))
        assertEquals(
            RegistrationResult.REGISTERED,
            r.registerPluginDetailed("p", pluginSetting("d", u(0x420, 0x435, 0x436, 0x438, 0x43C) + " 2 backup")),
        )
    }

    @Test
    fun pluginTextWithOddSpacesIsRejectedAndPlainSpacesAreAccepted() {
        val r = SettingsRegistry()
        for ((i, sp) in listOf(0x200A, 0x2009, 0x202F, 0xA0).withIndex()) {
            val space = u(sp)
            assertEquals(
                RegistrationResult.BAD_TITLE,
                r.registerPluginDetailed("p", pluginSetting("t$i", u(0xA4D0) + space + "luetooth")),
            )
            assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("u$i", "Blue${space}tooth")))
            assertEquals(
                RegistrationResult.NO_EXPLANATION,
                r.registerPluginDetailed("p", pluginSetting("e$i", "Title $i", explanation = "Some${space}text")),
            )
            assertEquals(
                RegistrationResult.BAD_SYNONYMS,
                r.registerPluginDetailed("p", pluginSetting("s$i", "Syn $i", synonyms = listOf("a${space}b"))),
            )
        }
        assertTrue(r.pluginEntries().isEmpty())
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("ok1", "Blue tooth")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("ok2", "Blue" + u(0x3000) + "tooth x")))
    }

    @Test
    fun hangulFillersInPluginTextAreRejectedAndCannotDodgeTheReservedTitle() {
        val r = SettingsRegistry(reservedCoreTitles = setOf("Bluetooth"))
        for ((i, cp) in listOf(0x115F, 0x1160, 0x3164, 0xFFA0, 0x180B, 0x17B4, 0x34F, 0xFE0F, 0xE0100).withIndex()) {
            val filler = u(cp)
            assertEquals(
                RegistrationResult.BAD_TITLE,
                r.registerPluginDetailed("p", pluginSetting("t$i", "Blue" + filler + "tooth")),
            )
            assertEquals(
                RegistrationResult.NO_EXPLANATION,
                r.registerPluginDetailed("p", pluginSetting("e$i", "Title $i", explanation = "Some" + filler + "text")),
            )
            assertEquals(
                RegistrationResult.BAD_SYNONYMS,
                r.registerPluginDetailed("p", pluginSetting("s$i", "Syn $i", synonyms = listOf("a" + filler + "b"))),
            )
        }
        assertEquals(RegistrationResult.RESERVED_TITLE, r.registerPluginDetailed("p", pluginSetting("plain", "Bluetooth")))
        assertTrue(r.pluginEntries().isEmpty())
    }

    @Test
    fun fillersInFeatureTextDoNotHideTheTitleFromSearch() {
        val r = SettingsRegistry()
        assertEquals(REGISTERED, r.register(entry("bt", "Blue" + u(0x1160) + "tooth")))
        assertEquals(RegistrationResult.DUPLICATE_TITLE, r.register(entry("bt2", "Bluetooth")))
        assertEquals("bt", r.search("bluetooth").first().id.id)
        assertEquals("bt", r.search("Blue" + u(0x3164) + "tooth").first().id.id)
    }

    @Test
    fun koreanPluginTitleStillRegistersAndIsFound() {
        val r = SettingsRegistry()
        val title = u(0xD55C, 0xAD6D, 0xC5B4)
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("ko", title)))
        assertEquals("p.ko", r.search(title).first().id.id)
        assertEquals("p.ko", r.search(u(0x1112, 0x1161, 0x11AB, 0x1100, 0x116E, 0x11A8, 0x110B, 0x1165)).first().id.id)
    }

    @Test
    fun featureTextMayUseOtherSpaces() {
        assertEquals(REGISTERED, SettingsRegistry().register(entry("a", "Blue" + u(0xA0) + "tooth")))
    }

    @Test
    fun pluginTitlesMixingCjkScriptsWithLatinAreAccepted() {
        val r = SettingsRegistry()
        val titles = listOf(
            u(0x5929, 0x6C17, 0x306E, 0x8A2D, 0x5B9A),
            u(0x8868, 0x793A, 0x30E2, 0x30FC, 0x30C9),
            u(0x8868, 0x793A, 0x30E2, 0x30FC, 0x30C9) + "x",
            "GPS" + u(0x8BBE, 0x7F6E),
            "USB" + u(0x8A2D, 0x5B9A),
            "Wi" + u(0xD55C, 0xAD6D, 0xC5B4),
            u(0x3105, 0x3106) + "ab" + u(0x4E2D),
        )
        for ((i, t) in titles.withIndex()) {
            assertEquals(t, RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("s$i", t)))
        }
    }

    @Test
    fun searchingAFullCjkTitleFindsIt() {
        val r = SettingsRegistry()
        val title = u(0x8868, 0x793A, 0x30E2, 0x30FC, 0x30C9)
        r.registerPlugin("p", pluginSetting("a", title))
        assertEquals("p.a", r.search(title).first().id.id)
    }

    @Test
    fun titleWithTooManyCombiningMarksOnOneBaseIsRejected() {
        val r = SettingsRegistry()
        val marks3 = u(0x301, 0x302, 0x303)
        assertEquals(REGISTERED, r.register(entry("a", "Cafe$marks3 one")))
        assertEquals(RegistrationResult.BAD_TITLE, r.register(entry("b", "Cafe$marks3${u(0x304)} two")))
        assertEquals(RegistrationResult.BAD_TITLE, r.registerPluginDetailed("p", pluginSetting("c", "Zalgo" + u(0x301).repeat(50))))
    }

    @Test
    fun combiningMarkCapAlsoAppliesToExplanationAndSynonyms() {
        val r = SettingsRegistry()
        val many = "e" + u(0x301).repeat(4)
        assertEquals(RegistrationResult.NO_EXPLANATION, r.register(entry("a", "A", explanation = "Text $many")))
        assertEquals(RegistrationResult.BAD_SYNONYMS, r.register(entry("b", "B", synonyms = listOf(many))))
        assertEquals(REGISTERED, r.register(entry("c", "C", synonyms = listOf("e" + u(0x301).repeat(3)))))
    }

    @Test
    fun findPluginChecksTheDotAndTheOwner() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("com.foo", pluginSetting("bar", "Bar")))
        assertNotNull(r.findPlugin("com.foo", "bar"))
        assertNull(r.findPlugin("com", "foo.bar"))
        assertNull(r.findPlugin("com.foo", "bar.baz"))
        assertNull(r.findPlugin("other", "bar"))
    }

    @Test
    fun registryBuiltWithReservedTitlesBlocksPluginsBeforeFeaturesRegister() {
        val featureTitles = listOf("Brightness", "Day/night theme", "Speed units")
        val r = SettingsRegistry(reservedCoreTitles = featureTitles.toSet())
        for ((i, t) in featureTitles.withIndex()) {
            assertEquals(t, RegistrationResult.RESERVED_TITLE, r.registerPluginDetailed("p", pluginSetting("s$i", t.uppercase())))
        }
        assertTrue(r.pluginEntries().isEmpty())
        featureTitles.forEachIndexed { i, t -> assertEquals(REGISTERED, r.register(entry("f$i", t))) }
        assertEquals(featureTitles.size, r.all().size)
    }

    @Test
    fun removeOwnerReleasesIdsAndTitlesSoTheOwnerCanRegisterAgain() {
        val r = SettingsRegistry()
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("a", "Alpha")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("b", "Beta")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("q", pluginSetting("a", "Gamma")))
        assertEquals(REGISTERED, r.register(entry("core", "Core")))
        assertEquals(2, r.removeOwner(SettingOwner.Plugin("p")))
        assertEquals(listOf("q.a", "core").sorted(), r.all().map { it.id.id }.sorted())
        assertTrue(r.search("alpha").isEmpty())
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("a", "Alpha")))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("p", pluginSetting("b", "Beta")))
        assertEquals(1, r.removeOwner(feature))
        assertEquals(REGISTERED, r.register(entry("core", "Core")))
        assertEquals(0, r.removeOwner(SettingOwner.Plugin("nobody")))
    }

    @Test
    fun removeOwnerDoesNotTouchAFeatureWithTheSameId() {
        val r = SettingsRegistry()
        assertEquals(REGISTERED, r.register(entry("x", "Core x", owner = SettingOwner.Feature("same"))))
        assertEquals(RegistrationResult.REGISTERED, r.registerPluginDetailed("same", pluginSetting("y", "Plugin y")))
        assertEquals(1, r.removeOwner(SettingOwner.Plugin("same")))
        assertEquals(listOf("x"), r.all().map { it.id.id })
    }

    @Test
    fun storedEntryIsACopyOfWhatTheCallerPassed() {
        val r = SettingsRegistry()
        val path = mutableListOf("display")
        val syns = mutableListOf("dim")
        assertEquals(REGISTERED, r.register(entry("a", "A", path = path, synonyms = syns)))
        path[0] = "plugins"
        syns.add("hacked")
        val stored = r.find(SettingId("a"))!!
        assertEquals(listOf("display"), stored.sectionPath)
        assertEquals(listOf("dim"), stored.synonyms)
        assertTrue(r.search("hacked").isEmpty())
    }

    @Test
    fun searchingEveryTitleReturnsThatEntryFirstIncludingLongTitlesAndPrefixes() {
        val r = sample()
        r.register(entry("long", "one two three four five six seven eight"))
        r.register(entry("long.prefix", "one two three four five six seven"))
        r.register(entry("long.short", "one two"))
        r.registerPlugin("p", pluginSetting("a", "Brightness at night plus"))
        for (e in r.all().filter { it.owner is SettingOwner.Feature }) {
            assertEquals(e.title, e.id, r.search(e.title).firstOrNull()?.id)
            assertEquals(e.title, e.id, r.search(e.title.uppercase()).firstOrNull()?.id)
        }
        for (e in r.pluginEntries()) {
            assertEquals(e.title, e.id, r.search(e.title).firstOrNull()?.id)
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
        assertEquals("com.example.weather.city", r.search("forecast place").first().id.id)
    }

    @Test
    fun searchReadsTheExplanation() {
        val r = sample()
        assertEquals(listOf("units"), r.search("miles").map { it.id.id })
        assertEquals(listOf("theme"), r.search("light dark").map { it.id.id })
    }

    @Test
    fun searchIgnoresCaseDiacriticsAndWidthInBothDirections() {
        val r = sample()
        assertEquals("cafe", r.search("CAFE").first().id.id)
        assertEquals("cafe", r.search("caf${u(0xE9)}").first().id.id)
        assertEquals("cafe", r.search("Cafe${u(0x301)}").first().id.id)
        assertEquals("cafe", r.search("CAF${u(0xC9)} MODE").first().id.id)
        assertEquals("cafe", r.search("${u(0xFF43)}${u(0xFF41)}${u(0xFF46)}${u(0xFF45)}").first().id.id)
        assertEquals("cafe", r.search("ca${u(0xAD)}fe").first().id.id)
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
        assertTrue(sample().search("brightness zzzz").isEmpty())
    }

    @Test
    fun hugeQueryIsBoundedAndReturnsNothing() {
        val r = sample()
        assertEquals(emptyList<SettingEntry>(), r.search("brightness ".repeat(10_000)))
        assertEquals(emptyList<SettingEntry>(), r.search("x".repeat(100_000)))
    }

    @Test
    fun pluginSettingIsFoundByTitleAndSitsInPluginsSection() {
        val r = sample()
        val found = r.search("Weather city").first()
        assertEquals("com.example.weather.city", found.id.id)
        assertEquals(listOf("plugins"), found.sectionPath)
        assertNotNull(r.pluginEntries().firstOrNull { it.id.id == "com.example.weather.city" })
        assertTrue(r.pluginEntries().all { it.sectionPath == listOf(SettingSections.PLUGINS) })
        assertNull(r.find(SettingId("missing")))
        assertNull(r.find(SettingId("com.example.weather.city")))
    }

    @Test
    fun laterRegistrationBecomesSearchable() {
        val r = sample()
        assertTrue(r.search("Tyre pressure").isEmpty())
        assertEquals(REGISTERED, r.register(entry("tyres", "Tyre pressure", path = listOf("vehicle"))))
        assertEquals("tyres", r.search("tyre pressure").first().id.id)
    }

    @Test
    fun searchOverAFullFeatureRegistryFindsTheExactEntry() {
        val r = SettingsRegistry()
        for (i in 0 until SettingsRegistry.MAX_FEATURE_ENTRIES) r.register(entry("s$i", "Setting number $i"))
        val found = r.search("setting number 77")
        assertEquals("s77", found.first().id.id)
        assertEquals(1, found.count { it.title == "Setting number 77" })
    }
}
