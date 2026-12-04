package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.common.ProbeField
import com.furgo.launcher.core.common.UnitProbeFixture
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.state.features.FeatureCapabilities
import com.furgo.launcher.core.state.features.FeatureDeclaration
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import com.furgo.launcher.core.state.features.PermissionFix
import com.furgo.launcher.core.state.features.launcherDeclaration
import com.furgo.launcher.core.system.unitcheck.Reading
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport
import com.furgo.launcher.core.system.unitcheck.UnitStateValues
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CORE-046, REQ-CORE-034. */
class UnitSummaryTest {
    private val notificationId = FeaturePermissions.NOTIFICATION_ACCESS.id
    private val media = launcherDeclaration(
        "media.now_playing",
        permissions = listOf(FeaturePermissions.NOTIFICATION_ACCESS),
        reason = "Shows your music.",
    )
    private val notifications = launcherDeclaration(
        "notifications",
        permissions = listOf(FeaturePermissions.NOTIFICATION_ACCESS),
        reason = "Shows notifications.",
    )
    private val widgets = launcherDeclaration("widgets", capabilities = listOf(FeatureCapabilities.APP_WIDGETS), reason = "Widgets.")
    private val split = launcherDeclaration("split", capabilities = listOf(FeatureCapabilities.MULTI_WINDOW), reason = "Two apps.")
    private val pluginFeature = FeatureDeclaration(
        id = "plugin.secret-vin-1234",
        reason = "Plugin free text SECRET.",
        source = FeatureSource.PLUGIN,
    )
    private val registry = FeatureRegistry.of(listOf(media, notifications, widgets, split, pluginFeature))

    private fun report(
        fixture: UnitProbeFixture = UnitProbeFixture(),
        notification: Boolean? = true,
        multiWindow: Boolean? = true,
    ) = UnitCapabilityReport.from(
        fixture.values(),
        UnitStateValues(notification, true, multiWindow, true, null, null),
    )

    private fun stateOf(s: UnitSummary, id: String) = s.features.single { it.featureId == id }.state

    private val blocked = UnitFeatureState.Unavailable(UnitReasonId.NOTIFICATION_ACCESS_BLOCKED)
    private val blockUnknown = UnitFeatureState.Unavailable(UnitReasonId.NOTIFICATION_ACCESS_UNKNOWN)

    @Test
    fun lowRamApi29ListsEveryNotificationFeatureAsBlocked() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(29).lowRam(true)), registry, true)
        assertEquals(blocked, stateOf(s, media.id))
        assertEquals(blocked, stateOf(s, notifications.id))
    }

    @Test
    fun lowRamBlockHoldsEvenWhenGrantFlagSaysGranted() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(29).lowRam(true), notification = true), registry, true)
        assertEquals(blocked, stateOf(s, media.id))
    }

    @Test
    fun api33ReportDoesNotBlockNotificationFeatures() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), registry, true)
        assertEquals(UnitFeatureState.Working, stateOf(s, media.id))
        assertEquals(UnitFeatureState.Working, stateOf(s, notifications.id))
        assertTrue(s.features.none { it.state == blocked })
    }

    @Test
    fun unknownLowRamWithGrantedFlagNeverReadsAsWorking() {
        val fixture = UnitProbeFixture().apiLevel(29).unavailable(ProbeField.LOW_RAM_FLAG)
        val s = UnitSummary.of(report(fixture, notification = true), registry, true)
        assertEquals(blockUnknown, stateOf(s, media.id))
        assertEquals(blockUnknown, stateOf(s, notifications.id))
    }

    @Test
    fun unknownApiLevelWithGrantedFlagNeverReadsAsWorking() {
        val fixture = UnitProbeFixture().lowRam(true).unavailable(ProbeField.API_LEVEL)
        val s = UnitSummary.of(report(fixture, notification = true), registry, true)
        assertEquals(blockUnknown, stateOf(s, media.id))
        val both = UnitProbeFixture().unavailable(ProbeField.API_LEVEL, ProbeField.LOW_RAM_FLAG)
        assertEquals(blockUnknown, stateOf(UnitSummary.of(report(both), registry, true), media.id))
    }

    // REQ-CORE-046
    @Test
    fun knownNotLowRamRulesOutTheBlockEvenWhenApiLevelIsUnknown() {
        val fixture = UnitProbeFixture().lowRam(false).unavailable(ProbeField.API_LEVEL)
        val s = UnitSummary.of(report(fixture, notification = true), registry, true)
        assertEquals(UnitFeatureState.Working, stateOf(s, media.id))
        assertEquals(UnitFeatureState.Working, stateOf(s, notifications.id))
    }

    // REQ-CORE-046
    @Test
    fun knownApiAbove29RulesOutTheBlockEvenWhenLowRamIsUnknown() {
        val fixture = UnitProbeFixture().apiLevel(30).unavailable(ProbeField.LOW_RAM_FLAG)
        val s = UnitSummary.of(report(fixture, notification = true), registry, true)
        assertEquals(UnitFeatureState.Working, stateOf(s, media.id))
        val at29 = UnitProbeFixture().apiLevel(29).unavailable(ProbeField.LOW_RAM_FLAG)
        assertEquals(blockUnknown, stateOf(UnitSummary.of(report(at29, notification = true), registry, true), media.id))
    }

    // REQ-CORE-046
    @Test
    fun maxItemsCoversTheRegistryLimit() {
        assertTrue(UnitSummary.MAX_ITEMS >= FeatureRegistry.MAX_FEATURES)
    }

    // REQ-CORE-046
    @Test
    fun needsPermissionCarriesTheResolverFixRoute() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false), notification = false), registry, true)
        val state = stateOf(s, media.id) as UnitFeatureState.NeedsPermission
        assertEquals(PermissionFix.OPEN_SYSTEM_SCREEN, state.fix)
    }

    // REQ-CORE-046
    @Test
    fun locationFeatureNeedsPermissionWithRuntimePromptFix() {
        val loc = launcherDeclaration("nav.map", permissions = listOf(FeaturePermissions.LOCATION), reason = "Shows the map.")
        val reg = FeatureRegistry.of(listOf(loc))
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), reg, true)
        assertEquals(UnitFeatureState.NeedsPermission("location", PermissionFix.REQUEST_PERMISSION), stateOf(s, loc.id))
    }

    private fun pluginLabel(text: String?, id: String = pluginFeature.id): FeatureLabel? {
        val s = UnitSummary.of(
            report(UnitProbeFixture().apiLevel(33).lowRam(false)),
            registry,
            true,
            FeatureLabeler { if (it == id) text else null },
        )
        return s.features.single { it.source == FeatureSource.PLUGIN }.label
    }

    // REQ-CORE-046
    @Test
    fun launcherRowsGetALauncherLabelAndPluginRowsNoneByDefault() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), registry, true)
        assertEquals(null, s.features.single { it.source == FeatureSource.PLUGIN }.label)
        assertEquals(FeatureLabel.Launcher("feature_media_pnow__playing"), s.features.single { it.featureId == media.id }.label)
    }

    // REQ-CORE-046
    @Test
    fun acceptedPluginTextBecomesAPluginLabelWithAttribution() {
        val label = pluginLabel("Trip Notes") as FeatureLabel.Plugin
        assertEquals("Trip Notes", label.text)
        assertEquals(pluginFeature.id, label.featureId)
    }

    // REQ-CORE-046
    @Test
    fun pluginTextThatCopiesRawIdLauncherIdOrReasonStringGivesNoLabel() {
        assertEquals(null, pluginLabel(pluginFeature.id))
        assertEquals(null, pluginLabel(pluginFeature.id.uppercase()))
        assertEquals(null, pluginLabel(media.id))
        assertEquals(null, pluginLabel(UnitReasonId.NOTIFICATION_ACCESS_BLOCKED.stringName))
        assertEquals(null, pluginLabel("x".repeat(FeatureLabel.Plugin.MAX_TEXT_LENGTH + 1)))
        assertEquals(null, pluginLabel("   "))
        assertEquals(null, pluginLabel("Line\nbreak"))
    }

    // REQ-CORE-046
    @Test
    fun pluginTextWithFormatSeparatorOrFillerCharactersGivesNoLabel() {
        assertEquals(null, pluginLabel("Trip" + u(0x202E) + "Notes"))
        assertEquals(null, pluginLabel(media.id + u(0x200B)))
        assertEquals(null, pluginLabel("a" + u(0x2028) + "b"))
        assertEquals(null, pluginLabel("a" + u(0x00AD) + "b"))
        assertEquals(null, pluginLabel("a" + u(0xFEFF)))
        assertEquals(null, pluginLabel(u(0x2800, 0x3164, 0x115F, 0x1160, 0xFFA0)))
        assertEquals(null, pluginLabel(media.id + u(0xE0020)))
        assertEquals(null, pluginLabel("Trip" + u(0xE0041)))
        assertEquals(null, pluginLabel("a" + u(0x1D173) + "b"))
        assertEquals(null, pluginLabel("a" + u(0xE000)))
        assertEquals(null, pluginLabel("a" + "\uD800" + "b"))
    }

    // REQ-CORE-046
    @Test
    fun pluginTextOfCombiningMarksOrWithoutALetterGivesNoLabel() {
        assertEquals(null, pluginLabel(u(0x0300, 0x0301)))
        assertEquals(null, pluginLabel("a " + u(0x0301)))
        assertEquals(null, pluginLabel("a" + u(0x0300).repeat(FeatureLabel.Plugin.MAX_MARK_RUN + 1)))
        assertEquals("a" + u(0x0300).repeat(FeatureLabel.Plugin.MAX_MARK_RUN), (pluginLabel("a" + u(0x0300).repeat(FeatureLabel.Plugin.MAX_MARK_RUN)) as FeatureLabel.Plugin).text)
        assertEquals(null, pluginLabel("a" + u(0x1D167).repeat(19)))
        assertEquals(null, pluginLabel(u(0x1D167) + "a"))
        assertEquals(null, pluginLabel("a" + u(0xE0100).repeat(19)))
        assertEquals(null, pluginLabel("...."))
        val decomposed = "Cafe" + u(0x0301)
        assertEquals(decomposed, (pluginLabel(decomposed) as FeatureLabel.Plugin).text)
    }

    // REQ-CORE-046
    @Test
    fun legitimateTextInMarkHeavyAndSupplementaryScriptsIsAccepted() {
        val burmese = u(0x1019, 0x103C, 0x102D, 0x102F, 0x1037)
        val tibetan = u(0x0F40, 0x0FB1, 0x0F72, 0x0F7A, 0x0F7C, 0x0F83)
        val cjk = u(0x97F3, 0x697D)
        val extB = u(0x20000, 0x20001)
        val adlam = u(0x1E900, 0x1E901)
        val thai = u(0x0E19, 0x0E49, 0x0E33, 0x0E40, 0x0E1E, 0x0E25, 0x0E07)
        val devanagari = u(0x0939, 0x093F, 0x0928, 0x094D, 0x0926, 0x0940)
        val arabic = u(0x0628, 0x0651, 0x064E, 0x064B)
        for (t in listOf(thai, devanagari, arabic, burmese, tibetan, cjk, extB, adlam, u(0x2764, 0xFE0F) + " Music", "1" + u(0xFE0F, 0x20E3), "A" + u(0x1D167))) {
            assertEquals(t, (pluginLabel(t) as FeatureLabel.Plugin).text)
        }
    }

    // REQ-CORE-046
    @Test
    fun invisibleMarksDoNotDefeatTheLauncherNameChecks() {
        assertEquals(null, pluginLabel(media.id.take(3) + u(0x034F) + media.id.drop(3)))
        assertEquals(null, pluginLabel(media.id + u(0xFE0F)))
        assertEquals(null, pluginLabel(media.id.take(3) + u(0x180B) + media.id.drop(3)))
        assertEquals(null, pluginLabel(pluginFeature.id + u(0xE0100)))
        assertEquals(null, pluginLabel("feature_media_pnow__pl" + u(0x034F) + "aying"))
    }

    // REQ-CORE-046
    @Test
    fun everyInvisibleMarkIsIgnoredWhenComparingNames() {
        val invisible = listOf(0x034F, 0x17B4, 0x17B5, 0x180B, 0x180C, 0x180D, 0x180F, 0x16FE4, 0x1D159, 0xFFFC, 0xFE00, 0xFE0F, 0xE0100, 0xE01EF)
        for (cp in invisible) {
            assertEquals("U+" + cp.toString(16), null, pluginLabel(media.id + u(cp)))
            assertEquals("U+" + cp.toString(16), null, pluginLabel(media.id.take(2) + u(cp) + media.id.drop(2)))
        }
        assertEquals(null, pluginLabel(u(0xFF4D, 0xFF45, 0xFF44, 0xFF49, 0xFF41, 0xFF0E) + media.id.substringAfter('.')))
    }

    // REQ-CORE-046
    @Test
    fun idPatternRejectsIdsWithSpaces() {
        assertTrue(FeatureRegistry.ID_PATTERN.matches("media.player"))
        for (id in listOf("media player", " media", "media ", "media\u00A0player", "media\u3000player", "media\tplayer")) {
            assertFalse(id, FeatureRegistry.ID_PATTERN.matches(id))
        }
    }

    // REQ-CORE-046
    @Test
    fun spaceSeparatorsInsideALauncherIdDoNotDefeatTheNameChecks() {
        val protectedNames = registry.features.filter { it.source == FeatureSource.LAUNCHER }.flatMap {
            listOf(it.id, "feature_" + UnitSummary.launcherStringSuffix(it.id))
        } + UnitReasonId.entries.map { it.stringName }
        for (name in protectedNames) assertTrue(name, name.none { c -> c == ' ' || Character.isSpaceChar(c) || Character.isWhitespace(c) })
        for (cp in listOf(0x200A, 0x2009, 0x00A0, 0x205F, 0x3000)) {
            assertEquals("U+" + cp.toString(16), null, pluginLabel(media.id.take(5) + u(cp) + media.id.drop(5)))
            assertEquals("U+" + cp.toString(16), null, pluginLabel(media.id + u(cp)))
        }
        assertEquals(FeatureLabel.Plugin("Media player", pluginFeature.id), pluginLabel("Media player"))
    }

    // REQ-CORE-046
    @Test
    fun labelerThatThrowsAnErrorGivesNoLabelButOutOfMemoryPropagates() {
        for (t in listOf<Throwable>(NoClassDefFoundError("x"), AbstractMethodError("x"), AssertionError("x"), NotImplementedError(), InterruptedException(), StackOverflowError())) {
            val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), registry, true, FeatureLabeler { throw t })
            assertEquals(null, s.features.single { it.source == FeatureSource.PLUGIN }.label)
        }
        assertTrue(Thread.interrupted())
        var propagated = false
        try {
            UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false)), registry, true, FeatureLabeler { throw OutOfMemoryError() })
        } catch (e: OutOfMemoryError) {
            propagated = true
        }
        assertTrue(propagated)
    }

    // REQ-CORE-046
    @Test
    fun labelerThatThrowsGivesNoLabelAndKeepsTheSummary() {
        val s = UnitSummary.of(
            report(UnitProbeFixture().apiLevel(33).lowRam(false)),
            registry,
            true,
            FeatureLabeler { error("boom") },
        )
        assertEquals(null, s.features.single { it.source == FeatureSource.PLUGIN }.label)
    }

    // REQ-CORE-046
    @Test
    fun pluginTextEqualToALauncherLabelNameGivesNoLabel() {
        assertEquals(null, pluginLabel("feature_media_pnow__playing"))
    }

    // REQ-CORE-046
    @Test
    fun launcherLabelNamesAreUniqueAcrossTheRegistry() {
        val a = launcherDeclaration("a.b", reason = "One.")
        val b = launcherDeclaration("a_b", reason = "Two.")
        val c = launcherDeclaration("a-b", reason = "Three.")
        val s = UnitSummary.of(report(), FeatureRegistry.of(listOf(a, b, c)), true)
        val names = s.features.map { (it.label as FeatureLabel.Launcher).stringName }
        assertEquals(3, names.toSet().size)
    }

    @Test
    fun unknownLowRamDoesNotHideAMissingGrant() {
        val fixture = UnitProbeFixture().unavailable(ProbeField.LOW_RAM_FLAG)
        val s = UnitSummary.of(report(fixture, notification = false), registry, true)
        assertEquals(UnitFeatureState.NeedsPermission(notificationId, PermissionFix.OPEN_SYSTEM_SCREEN), stateOf(s, media.id))
    }

    @Test
    fun api33LowRamIsNotBlockedAndNotGrantedNeedsPermission() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(true), notification = false), registry, true)
        assertEquals(UnitFeatureState.NeedsPermission(notificationId, PermissionFix.OPEN_SYSTEM_SCREEN), stateOf(s, media.id))
    }

    @Test
    fun unknownGrantNeverReadsAsWorking() {
        val s = UnitSummary.of(report(UnitProbeFixture().apiLevel(33).lowRam(false), notification = null), registry, true)
        assertEquals(UnitFeatureState.NeedsPermission(notificationId, PermissionFix.OPEN_SYSTEM_SCREEN), stateOf(s, media.id))
    }

    @Test
    fun unknownCapabilityIsUnavailableNotWorking() {
        val fixture = UnitProbeFixture().unavailable(ProbeField.FEATURES)
        val s = UnitSummary.of(report(fixture, multiWindow = null), registry, true)
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.APP_WIDGETS_UNKNOWN), stateOf(s, widgets.id))
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.MULTI_WINDOW_UNKNOWN), stateOf(s, split.id))
    }

    @Test
    fun missingCapabilityNamesItsReason() {
        val s = UnitSummary.of(report(UnitProbeFixture().lowRam(false), multiWindow = false), registry, true)
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.APP_WIDGETS_MISSING), stateOf(s, widgets.id))
        assertEquals(UnitFeatureState.Unavailable(UnitReasonId.MULTI_WINDOW_MISSING), stateOf(s, split.id))
    }

    @Test
    fun shortcutsAreRecordedAndUnknownStaysUnknown() {
        assertEquals(Reading.Known(true), UnitSummary.of(report(), registry, true).shortcutsAvailable)
        assertEquals(Reading.Known(false), UnitSummary.of(report(), registry, false).shortcutsAvailable)
        assertEquals(Reading.Unknown, UnitSummary.of(report(), registry, null).shortcutsAvailable)
    }

    @Test
    fun everyReasonIdHasANonBlankPlainLanguageString() {
        val file = File(requireNotNull(System.getProperty("coreguard.moduleDir")), "src/main/res/values/strings.xml")
        val pattern = Regex("<string name=\"([a-z0-9_]+)\"[^>]*>([^<]*)</string>")
        val strings = pattern.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
        for (reason in UnitReasonId.entries) {
            val text = strings[reason.stringName]
            assertTrue(reason.stringName, text != null && text.isNotBlank())
        }
        assertEquals(UnitReasonId.entries.size, UnitReasonId.entries.map { it.id }.toSet().size)
    }

    @Test
    fun summaryIsDeterministicBoundedAndHoldsNoFreeText() {
        val r = report(UnitProbeFixture().apiLevel(29).lowRam(true))
        val a = UnitSummary.of(r, registry, true)
        assertEquals(a, UnitSummary.of(r, registry, true))
        assertTrue(a.features.size <= UnitSummary.MAX_ITEMS)
        assertEquals(registry.features.map { it.id }, a.features.map { it.featureId })
        assertTrue(a.features.any { it.source == FeatureSource.PLUGIN })
        assertFalse(a.toString().contains("Shows your music"))
        assertFalse(a.toString().contains("SECRET"))
        assertEquals(4, a.unavailable.size)
    }
}
