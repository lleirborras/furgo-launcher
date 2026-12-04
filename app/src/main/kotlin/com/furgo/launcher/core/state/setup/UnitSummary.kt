package com.furgo.launcher.core.state.setup

import com.furgo.launcher.core.state.features.FeatureCapabilities
import com.furgo.launcher.core.state.features.FeaturePermissions
import com.furgo.launcher.core.state.features.FeatureDeclaration
import com.furgo.launcher.core.state.features.FeatureRegistry
import com.furgo.launcher.core.state.features.FeatureSource
import com.furgo.launcher.core.state.features.FeatureStatus
import com.furgo.launcher.core.state.features.FeatureStatusInputs
import com.furgo.launcher.core.state.features.FeatureStatusResolver
import com.furgo.launcher.core.state.features.LAST_LOW_RAM_BLOCKED_API
import com.furgo.launcher.core.state.features.PermissionFix
import com.furgo.launcher.core.state.features.hasForbiddenCharacter
import com.furgo.launcher.core.state.features.UnsupportedReason
import com.furgo.launcher.core.system.unitcheck.Reading
import com.furgo.launcher.core.system.unitcheck.UnitCapabilityReport

/**
 * Why a feature is unavailable. [id] is stable; [stringName] is the Android string resource that holds the plain
 * words, so core holds no display text.
 */
enum class UnitReasonId(val id: String) {
    NOTIFICATION_ACCESS_BLOCKED("notification.access.blocked"),

    /** The API level or low-RAM flag was not answered, so a block cannot be ruled out. */
    NOTIFICATION_ACCESS_UNKNOWN("notification.access.unknown"),
    APP_WIDGETS_MISSING("app.widgets.missing"),
    APP_WIDGETS_UNKNOWN("app.widgets.unknown"),
    MULTI_WINDOW_MISSING("multi.window.missing"),
    MULTI_WINDOW_UNKNOWN("multi.window.unknown"),
    CAPABILITY_MISSING("capability.missing"),
    CAPABILITY_UNKNOWN("capability.unknown"),
    ;

    val stringName: String get() = "unit_reason_" + id.replace('.', '_')
}

sealed interface UnitFeatureState {
    data object Working : UnitFeatureState

    /**
     * The unit allows it, but a grant is missing or could not be read. [fix] is the route the resolver chose;
     * T-068 puts the feature name into the sentence.
     */
    data class NeedsPermission(val permissionId: String, val fix: PermissionFix) : UnitFeatureState

    data class Unavailable(val reason: UnitReasonId) : UnitFeatureState
}

/**
 * How the UI names a row. Closed type: a plugin string can never take the place of a launcher label.
 */
sealed interface FeatureLabel {
    /** A launcher-owned Android string resource name, for [FeatureSource.LAUNCHER] rows only. */
    data class Launcher(val stringName: String) : FeatureLabel

    /**
     * Text chosen by a plugin, for [FeatureSource.PLUGIN] rows only. [featureId] is the plugin's own id, kept for
     * attribution: the UI must show the plugin's name next to any PLUGIN row, so the text cannot pass as launcher
     * status. The constructor is internal; by convention only [UnitSummary.of] builds rows, after [accepts] passed.
     * The UI MUST show the plugin's name next to the text (T-068 needs a UI acceptance test for it): the checks in
     * [accepts] are defence in depth only, not a guarantee that the text cannot imitate launcher wording.
     */
    class Plugin internal constructor(val text: String, val featureId: String) : FeatureLabel {
        override fun equals(other: Any?) = other is Plugin && other.text == text && other.featureId == featureId

        override fun hashCode() = 31 * text.hashCode() + featureId.hashCode()

        override fun toString() = "Plugin(featureId=$featureId)"

        internal companion object {
            const val MAX_TEXT_LENGTH = 40

            /** Characters that render as nothing; a text made of them looks blank. */
            private val FILLERS = setOf('\u2800', '\u3164', '\u115F', '\u1160', '\uFFA0')

            /** Longest run of combining marks after one base; Burmese and Tibetan stacks reach 5, stream-safe text 30. */
            const val MAX_MARK_RUN = 8

            private fun isMark(cp: Int) = Character.getType(cp).toByte().let {
                it == Character.NON_SPACING_MARK || it == Character.ENCLOSING_MARK || it == Character.COMBINING_SPACING_MARK
            }

            /**
             * Code points that render as nothing yet are marks, not format characters, so the format check misses
             * them: combining grapheme joiner, Khmer inherent vowels, Khitan small script filler (U+16FE4), variation selectors and
             * Mongolian free variation selectors. Also the near-blank U+1D159 and U+FFFC, which only matter for comparison.
             * Every other default-ignorable code point is a format character or one of [FILLERS], already rejected.
             */
            private fun isInvisibleMark(cp: Int) =
                cp == 0x034F || cp == 0x17B4 || cp == 0x17B5 || cp == 0x16FE4 || cp == 0x1D159 || cp == 0xFFFC || cp in 0xFE00..0xFE0F || cp in 0x180B..0x180F || cp in 0xE0100..0xE01EF

            /**
             * The text with [isInvisibleMark] code points and space separators other than U+0020 removed, then NFKC and
             * lower case, for comparison only; the label keeps them. Spaces go first because NFKC would turn U+00A0,
             * U+2009, U+200A, U+205F and U+3000 into a plain space and a near-identical label would pass.
             * Every protected comparand is space-free (launcher ids [a-z0-9._-], feature_ names, unit_reason_ names), so
             * dropping these spaces never hides a real match; keep it so (UnitSummaryTest checks it).
             */
            private fun comparisonKey(t: String): String = buildString {
                var i = 0
                while (i < t.length) {
                    val cp = t.codePointAt(i)
                    val spaceSeparator = cp != 0x20 && Character.getType(cp).toByte() == Character.SPACE_SEPARATOR
                    if (!isInvisibleMark(cp) && !spaceSeparator) appendCodePoint(cp)
                    i += Character.charCount(cp)
                }
            }.let { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFKC).lowercase(java.util.Locale.ROOT) }

            /**
             * True when the text has a letter or digit, no mark stands without a base (start of text or after
             * whitespace), and no mark run exceeds [MAX_MARK_RUN], so marks cannot make text look blank or stacked.
             * Walks by code point.
             */
            private fun hasBaseText(t: String): Boolean {
                var run = 0
                var prevSpace = true
                var visible = false
                var i = 0
                while (i < t.length) {
                    val cp = t.codePointAt(i)
                    if (isMark(cp)) {
                        if (prevSpace || ++run > MAX_MARK_RUN) return false
                    } else {
                        run = 0
                        if (Character.isLetterOrDigit(cp)) visible = true
                    }
                    prevSpace = Character.isWhitespace(cp) || Character.isSpaceChar(cp)
                    i += Character.charCount(cp)
                }
                return visible
            }

            /**
             * Rejects blank, over-long text, text with control, format, line or paragraph separator, private use or unassigned
             * code points (same rule as feature reasons, by code point) or invisible filler characters, text with no letter or digit or with combining marks that lack a base or stack past [MAX_MARK_RUN], and text that equals the raw id, a launcher
             * feature id, a launcher label name or a launcher-owned string name, so it cannot imitate launcher wording. The comparison is on a key: invisible marks (variation
             * selectors, U+034F, U+16FE4 and others) and space separators other than U+0020 removed, then NFKC normalised and case folded
             * (lower case, root locale), so full-width, compatibility and upper-case forms of a launcher name match too.
             */
            fun accepts(text: String, featureId: String, launcherIds: Set<String>, launcherLabelNames: Set<String>): Boolean {
                val t = text.trim()
                if (t.isEmpty() || t.length > MAX_TEXT_LENGTH || hasForbiddenCharacter(t) || t.any { it in FILLERS } || !hasBaseText(t)) return false
                val key = comparisonKey(t)
                val idKey = comparisonKey(featureId)
                return key != idKey &&
                    key !in launcherIds &&
                    key !in launcherLabelNames &&
                    UnitReasonId.entries.none { it.stringName == key }
            }
        }
    }
}

/**
 * One feature row. Ids only; no text from the report or from a declaration reaches it except an accepted
 * [FeatureLabel.Plugin]. Only [UnitSummary.of] builds rows, so a label cannot be set on a PLUGIN row by hand.
 *
 * Label contract: the UI shows a feature by [label] only and never by [featureId]. A LAUNCHER row has a
 * [FeatureLabel.Launcher]. A PLUGIN row has a [FeatureLabel.Plugin] when the [FeatureLabeler] gave an accepted
 * text, otherwise null, and the UI shows a generic launcher string. The UI shows the plugin's name next to any
 * PLUGIN row.
 */
class UnitFeatureItem internal constructor(
    val featureId: String,
    val source: FeatureSource,
    val state: UnitFeatureState,
    val label: FeatureLabel?,
) {
    override fun equals(other: Any?) = other is UnitFeatureItem && other.featureId == featureId &&
        other.source == source && other.state == state && other.label == label

    override fun hashCode() = listOf(featureId, source, state, label).hashCode()

    override fun toString() = "UnitFeatureItem(featureId=$featureId, source=$source, state=$state, label=$label)"
}

/** Gives the display text of a plugin-declared feature, or null when none is known. The text is checked by [UnitSummary.of]. */
fun interface FeatureLabeler {
    fun labelFor(featureId: String): String?

    companion object {
        val NONE = FeatureLabeler { null }
    }
}

/**
 * Result of the unit step (REQ-CORE-046). Holds enums, booleans and ids only.
 * The report has no location grant yet, so features needing location read as NeedsPermission (safe).
 */
data class UnitSummary(
    val features: List<UnitFeatureItem>,
    val shortcutsAvailable: Reading<Boolean>,
) {
    val unavailable: List<UnitFeatureItem> get() = features.filter { it.state is UnitFeatureState.Unavailable }

    companion object {
        /** Bounds the rows; equals the registry limit so rows are never cut silently. */
        const val MAX_ITEMS = FeatureRegistry.MAX_FEATURES

        /**
         * Lists every registered feature with its state on this unit, using [FeatureStatusResolver].
         * [shortcutsAvailable] null means the caller could not tell.
         * A feature that needs notification access never reads as Working while the API level or low-RAM flag is
         * unknown: the resolver cannot rule out the low-RAM block then, so the row is
         * Unavailable(NOTIFICATION_ACCESS_UNKNOWN). A known value that already rules the block out (low-RAM
         * Known(false), or API level Known above 29) keeps the resolver's answer.
         * [labeler] names plugin features; its text is checked, see [FeatureLabel.Plugin].
         */
        fun of(
            report: UnitCapabilityReport,
            registry: FeatureRegistry,
            shortcutsAvailable: Boolean?,
            labeler: FeatureLabeler = FeatureLabeler.NONE,
        ): UnitSummary {
            val notificationId = FeaturePermissions.NOTIFICATION_ACCESS.id
            val inputs = FeatureStatusInputs(
                apiLevel = report.apiLevel,
                lowRam = report.lowRam,
                capabilities = mapOf(
                    FeatureCapabilities.APP_WIDGETS.id to report.appWidgetFeature,
                    FeatureCapabilities.MULTI_WINDOW.id to report.multiWindowUsable,
                ),
                granted = mapOf(
                    notificationId to report.notificationAccess,
                    FeaturePermissions.OVERLAY.id to report.overlayPermission,
                ),
                enabled = registry.features.map { it.id }.toSet(),
            )
            val launcherIds = registry.features.filter { it.source == FeatureSource.LAUNCHER }.map { it.id }.toSet()
            val api = (report.apiLevel as? Reading.Known)?.value
            val lowRam = (report.lowRam as? Reading.Known)?.value
            val ruledOut = lowRam == false || (api != null && api > LAST_LOW_RAM_BLOCKED_API)
            val blockUnknown = !ruledOut && (api == null || lowRam == null)
            val items = FeatureStatusResolver(registry).resolve(inputs).take(MAX_ITEMS).map {
                var state = state(it.status)
                if (state == UnitFeatureState.Working && blockUnknown &&
                    it.feature.permissions.any { p -> p.id == notificationId }
                ) {
                    state = UnitFeatureState.Unavailable(UnitReasonId.NOTIFICATION_ACCESS_UNKNOWN)
                }
                UnitFeatureItem(it.feature.id, it.feature.source, state, labelOf(it.feature, launcherIds, labeler))
            }
            return UnitSummary(items, shortcutsAvailable?.let { Reading.Known(it) } ?: Reading.Unknown)
        }

        /** Injective: '.' becomes "_p", '-' becomes "_m", '_' becomes "__", so two ids never share a string name. */
        internal fun launcherStringSuffix(id: String): String = buildString {
            for (c in id) {
                when (c) {
                    '.' -> append("_p")
                    '-' -> append("_m")
                    '_' -> append("__")
                    else -> append(c)
                }
            }
        }

        /**
         * A labeler that throws gives no label; it must not break the unit summary. Catches every Throwable (Exception,
         * LinkageError, AssertionError, NotImplementedError) except a VirtualMachineError other than StackOverflowError,
         * which propagates (OutOfMemoryError). An InterruptedException sets the interrupt flag again.
         * Homoglyphs (a Cyrillic look-alike of a launcher word) are not detected: T-068 must show the plugin name
         * next to the label.
         */
        private fun safeLabel(labeler: FeatureLabeler, featureId: String): String? =
            try {
                labeler.labelFor(featureId)
            } catch (e: Throwable) {
                if (e is InterruptedException) Thread.currentThread().interrupt()
                if (e is VirtualMachineError && e !is StackOverflowError) throw e
                null
            }

        private fun labelOf(feature: FeatureDeclaration, launcherIds: Set<String>, labeler: FeatureLabeler): FeatureLabel? =
            if (feature.source == FeatureSource.LAUNCHER) {
                FeatureLabel.Launcher("feature_" + launcherStringSuffix(feature.id))
            } else {
                safeLabel(labeler, feature.id)?.takeIf { FeatureLabel.Plugin.accepts(it, feature.id, launcherIds, launcherIds.map { id -> "feature_" + launcherStringSuffix(id) }.toSet()) }
                    ?.let { FeatureLabel.Plugin(it.trim(), feature.id) }
            }

        private fun state(status: FeatureStatus): UnitFeatureState = when (status) {
            FeatureStatus.Working -> UnitFeatureState.Working
            is FeatureStatus.NeedsPermission -> UnitFeatureState.NeedsPermission(status.permission.id, status.fix)
            is FeatureStatus.Unsupported -> UnitFeatureState.Unavailable(reason(status))
        }

        private fun reason(status: FeatureStatus.Unsupported): UnitReasonId {
            val missing = status.reason == UnsupportedReason.CAPABILITY_MISSING
            return when {
                status.reason == UnsupportedReason.LOW_RAM_NOTIFICATION_ACCESS -> UnitReasonId.NOTIFICATION_ACCESS_BLOCKED
                status.capability == FeatureCapabilities.APP_WIDGETS ->
                    if (missing) UnitReasonId.APP_WIDGETS_MISSING else UnitReasonId.APP_WIDGETS_UNKNOWN
                status.capability == FeatureCapabilities.MULTI_WINDOW ->
                    if (missing) UnitReasonId.MULTI_WINDOW_MISSING else UnitReasonId.MULTI_WINDOW_UNKNOWN
                else -> if (missing) UnitReasonId.CAPABILITY_MISSING else UnitReasonId.CAPABILITY_UNKNOWN
            }
        }
    }
}
