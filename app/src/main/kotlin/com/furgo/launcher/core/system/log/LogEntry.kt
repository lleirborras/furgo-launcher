package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.system.start.StartClassification

/** What a log entry reports (REQ-SYS-052). */
enum class LogEntryType {
    CRASH,
    FREEZE,
    START_PATH,
    AUTOSTART_REFUSAL,
    STATE_FALLBACK,
}

/** Why the autostart chain did not run. A closed set, so no free text reaches the log. */
enum class AutostartRefusalReason(val logName: String) {
    START_PATH_NOT_ELIGIBLE("start_path_not_eligible"),
    SAFE_MODE("safe_mode"),
    USER_DISABLED("user_disabled"),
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

/** Typed message builders. Nothing here takes free text from the vehicle, the user, an account or another app. */
internal object LogMessages {
    private const val MAX_FRAMES = 8
    private val SAFE_STATE_NAME = Regex("[a-z0-9_-]{1,32}")
    private val SAFE_TOKEN = Regex("[A-Za-z0-9_$.<>]{1,120}")
    private val OWN_OR_PLATFORM_PREFIXES = listOf(
        "com.furgo.launcher.", "java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.",
    )

    fun crash(error: Throwable, attributed: Boolean): String {
        val frames = error.stackTrace
            .filter { allowed(it.className) && SAFE_TOKEN.matches(it.methodName) }
            .take(MAX_FRAMES)
            .joinToString(" ") { "${it.className}.${it.methodName}:${it.lineNumber.coerceAtLeast(0)}" }
        return "type=${typeName(error)} attributed=$attributed frames=${frames.ifEmpty { "none" }}"
    }

    fun freeze(stalledMillis: Long): String = "stalledMs=${stalledMillis.coerceAtLeast(0)}"

    fun startPath(classification: StartClassification): String = classification.toLogLine()

    fun autostartRefusal(reason: AutostartRefusalReason): String = "reason=${reason.logName}"

    fun stateFallback(stateName: String, source: StateFallbackSource): String =
        "file=${if (SAFE_STATE_NAME.matches(stateName)) stateName else "unknown"} used=${source.logName}"

    /** The class name only when it is the launcher's or the platform's; another app's class name is a package name. */
    private fun typeName(error: Throwable): String = typeName(error.javaClass.name)

    fun typeName(className: String): String = if (allowed(className)) className else "other"

    private fun allowed(className: String): Boolean =
        SAFE_TOKEN.matches(className) && OWN_OR_PLATFORM_PREFIXES.any { className.startsWith(it) }
}
