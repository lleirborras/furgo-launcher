package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.system.start.StartClassification
import com.furgo.launcher.core.system.start.StartPath

/** What a log entry reports (REQ-SYS-052). */
enum class LogEntryType {
    CRASH,
    FREEZE,
    START_PATH,
    AUTOSTART_REFUSAL,
    STATE_FALLBACK,
}

/** Why the autostart chain did not start. A closed set, so no free text reaches the log. */
enum class AutostartRefusalReason(val logName: String) {
    /** REQ-SYS-020: the start path is not a boot or a wake. */
    START_PATH_NOT_ELIGIBLE("start_path_not_eligible"),

    /** REQ-SYS-050: safe mode suspends the autostart chain. */
    SAFE_MODE("safe_mode"),

    /** REQ-SYS-021: the platform refused to start one entry; pass its list position. */
    PLATFORM_REFUSED("platform_refused"),
}

/** The ADR-0011 state files a fallback can concern. Closed set; the log never takes a file name from a caller. */
enum class StateFileType(val logName: String) {
    LAYOUT("layout"),
    SETTINGS("settings"),
    WIDGETS("widgets"),
    PLUGIN_GRANTS("plugin-grants"),
    MEDIA_LAST("media-last"),
    AUTOSTART("autostart"),
    RECOVERY("recovery"),
}

/** Which copy of a state file was used instead of the current one (ADR-0011 load order). */
enum class StateFallbackSource(val logName: String) {
    COMPLETE_TEMP_FILE("tmp"),
    LAST_GOOD_BACKUP("bak"),
    DEFAULTS("defaults"),
}

/**
 * One log line. [message] is printable ASCII, single line, at most the configured entry length. Build
 * entries through [LocalLog]'s typed recorders; they pass only numbers, enums and allow-listed names.
 */
data class LogEntry(val wallMillis: Long, val type: LogEntryType, val message: String)

/** Typed message builders and the grammar of what they produce. Nothing here takes free text from the vehicle, the user, an account or another app. */
internal object LogMessages {
    const val MAX_FRAMES = 8
    const val MAX_POSITION = 4
    private const val TOKEN = "[A-Za-z0-9_$.<>]"
    private val SAFE_TOKEN = Regex("$TOKEN{1,120}")
    private val LONG_TOKEN = Regex("$TOKEN{1,241}")
    private val OWN_OR_PLATFORM_PREFIXES = listOf(
        "com.furgo.launcher.", "java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.",
    )

    private fun alt(names: List<String>) = names.joinToString("|") { Regex.escape(it) }

    private val GRAMMAR: Map<LogEntryType, Regex> = mapOf(
        LogEntryType.CRASH to Regex(
            "type=$TOKEN{1,120} attributed=(true|false) frames=(none|$TOKEN{1,241}:[0-9]{1,10}( $TOKEN{1,241}:[0-9]{1,10}){0,${MAX_FRAMES - 1}})",
        ),
        LogEntryType.FREEZE to Regex("stalledMs=[0-9]{1,19}"),
        LogEntryType.START_PATH to Regex(
            "start path=(${alt(StartPath.entries.map { it.logName })}) fresh=(true|false) boot=(true|false) " +
                "gapMs=([0-9]{1,19}|unknown) thresholdMs=[0-9]{1,19}",
        ),
        LogEntryType.AUTOSTART_REFUSAL to Regex(
            "reason=(${alt(AutostartRefusalReason.entries.map { it.logName })})( position=[0-$MAX_POSITION])?",
        ),
        LogEntryType.STATE_FALLBACK to Regex(
            "file=(${alt(StateFileType.entries.map { it.logName })}) used=(${alt(StateFallbackSource.entries.map { it.logName })})",
        ),
    )

    /** True when [message] is exactly what the recorder of [type] can produce; used to drop foreign lines on load. */
    fun matches(type: LogEntryType, message: String): Boolean {
        if (!GRAMMAR.getValue(type).matches(message)) return false
        if (type != LogEntryType.CRASH) return true
        val typeToken = message.substringAfter("type=").substringBefore(' ')
        if (typeToken != "other" && !allowed(typeToken)) return false
        val frames = message.substringAfter("frames=")
        return frames == "none" || frames.split(' ').all { allowed(it) }
    }

    /** Frames are added while the message stays within [maxChars], so a cut never tears a frame. */
    fun crash(error: Throwable, attributed: Boolean, maxChars: Int): String {
        val head = "type=${typeName(error.javaClass.name)} attributed=$attributed frames="
        val out = StringBuilder(head)
        var count = 0
        for (element in error.stackTrace) {
            if (count == MAX_FRAMES) break
            if (!SAFE_TOKEN.matches(element.className) || !allowed(element.className) || !SAFE_TOKEN.matches(element.methodName)) continue
            val frame = "${element.className}.${element.methodName}:${element.lineNumber.coerceAtLeast(0)}"
            val extra = frame.length + if (count > 0) 1 else 0
            if (out.length + extra > maxChars) break
            if (count > 0) out.append(' ')
            out.append(frame)
            count++
        }
        if (count == 0) out.append("none")
        return out.toString()
    }

    fun freeze(stalledMillis: Long): String = "stalledMs=${stalledMillis.coerceAtLeast(0)}"

    fun startPath(classification: StartClassification): String = classification.toLogLine()

    /** [position] is the entry's place in the autostart list, 0..[MAX_POSITION]; anything else is left out. */
    fun autostartRefusal(reason: AutostartRefusalReason, position: Int?): String {
        val suffix = if (position != null && position in 0..MAX_POSITION) " position=$position" else ""
        return "reason=${reason.logName}$suffix"
    }

    fun stateFallback(file: StateFileType, source: StateFallbackSource): String =
        "file=${file.logName} used=${source.logName}"

    /** The class name only when it is the launcher's or the platform's; another app's class name is a package name. */
    fun typeName(className: String): String =
        if (SAFE_TOKEN.matches(className) && allowed(className)) className else "other"

    private fun allowed(className: String): Boolean =
        LONG_TOKEN.matches(className.substringBefore(':')) && OWN_OR_PLATFORM_PREFIXES.any { className.startsWith(it) }
}
