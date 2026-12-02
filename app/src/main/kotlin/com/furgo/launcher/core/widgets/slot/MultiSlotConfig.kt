package com.furgo.launcher.core.widgets.slot

/**
 * One member of a multi-state slot (REQ-PLUG-030). A plugin supplies only the id; the launcher sets
 * [isGuidance] and [allowedWhileRestricted]. Ids are ASCII, so look-alike ids are possible: the UI shows
 * launcher-owned labels, never the id.
 */
data class SlotMemberSpec(
    val id: String,
    /**
     * Guidance sources are the only members whose start and end may switch the slot while restricted
     * (REQ-PLUG-031). Set by the launcher, never from plugin input.
     */
    val isGuidance: Boolean = false,
    /** False: the member is never shown while the UI is restricted. Set by the launcher, never from plugin input. */
    val allowedWhileRestricted: Boolean = false,
)

/** What a member's source reports now. A member never reported is [ABSENT]: not shown. */
data class MemberSignal(
    val active: Boolean,
    val stale: Boolean = false,
    val empty: Boolean = false,
) {
    val usable: Boolean get() = !stale && !empty

    companion object {
        val ABSENT = MemberSignal(active = false, stale = true, empty = true)
    }
}

sealed interface SlotConfigResult {
    data class Valid(val config: MultiSlotConfig) : SlotConfigResult

    data class Invalid(val reason: String) : SlotConfigResult
}

/**
 * A validated member list with its priority order. Build it with [parse]; the plugin-supplied list is
 * bounded by [MAX_MEMBERS] and [MAX_ID_LENGTH] before anything else reads it. Ids are limited to
 * `[a-z0-9._-]`, so control, format, bidi and look-alike characters never reach a log or a screen.
 * A guidance member must be allowed while restricted: otherwise it could never act there.
 */
class MultiSlotConfig private constructor(
    val members: List<SlotMemberSpec>,
    /** Member ids, highest priority first. Members the user did not rank follow in member order. */
    val priority: List<String>,
) {
    companion object {
        const val MIN_MEMBERS = 2
        const val MAX_MEMBERS = 8
        const val MAX_ID_LENGTH = 64

        /** [priority] null or empty means member order. Unknown, repeated or over-long input is rejected, not trimmed. */
        fun parse(members: List<SlotMemberSpec>, priority: List<String>? = null): SlotConfigResult {
            if (members.size < MIN_MEMBERS) return SlotConfigResult.Invalid("too few members")
            if (members.size > MAX_MEMBERS) return SlotConfigResult.Invalid("too many members")
            val ids = HashSet<String>()
            for (m in members) {
                if (m.id.isEmpty()) return SlotConfigResult.Invalid("empty id")
                if (m.id.length > MAX_ID_LENGTH) return SlotConfigResult.Invalid("id too long")
                if (!m.id.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' || it == '-' }) {
                    return SlotConfigResult.Invalid("id has a character outside [a-z0-9._-]")
                }
                if (m.isGuidance && !m.allowedWhileRestricted) {
                    return SlotConfigResult.Invalid("guidance member can never act while restricted")
                }
                if (!ids.add(m.id)) return SlotConfigResult.Invalid("duplicate id")
            }
            val ranked = priority.orEmpty()
            if (ranked.size > members.size) return SlotConfigResult.Invalid("priority longer than members")
            val seen = HashSet<String>()
            for (id in ranked) {
                if (id !in ids) return SlotConfigResult.Invalid("priority names an unknown member")
                if (!seen.add(id)) return SlotConfigResult.Invalid("priority repeats a member")
            }
            val full = ranked + members.map { it.id }.filter { it !in seen }
            return SlotConfigResult.Valid(MultiSlotConfig(members.toList(), full))
        }
    }
}

/**
 * Dwell and hold times. Defaults are the proposals of architecture.md section 15 (10 s, 60 s), pending
 * the designer and a drive test; production values are out of this slice.
 */
data class MultiSlotTiming(
    /** Minimum time the visible member stays visible before an automatic switch. */
    val dwellMillis: Long = 10_000L,
    /** Automatic mode stays off for this long after a manual cycle. */
    val holdMillis: Long = 60_000L,
) {
    init {
        require(dwellMillis in 1L..MAX_MILLIS) { "dwell" }
        require(holdMillis in 0L..MAX_MILLIS) { "hold" }
    }

    companion object {
        const val MAX_MILLIS = 600_000L
    }
}
