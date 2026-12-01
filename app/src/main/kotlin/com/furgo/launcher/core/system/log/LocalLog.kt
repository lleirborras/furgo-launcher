package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.system.start.StartClassification
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile

/** Proposal (field use may change it): about 64 KiB of log. */
const val LOCAL_LOG_MAX_BYTES_PROPOSAL: Int = 64 * 1024

/** Proposal: entries kept; the oldest go first. */
const val LOCAL_LOG_MAX_ENTRIES_PROPOSAL: Int = 500

/** Proposal: characters kept per entry message. */
const val LOCAL_LOG_MAX_ENTRY_CHARS_PROPOSAL: Int = 400

/**
 * Caps of the log. [maxBytes] bounds the file; [maxEntries] and [maxEntryChars] bound the rest. A line
 * is the message plus at most [LINE_OVERHEAD] bytes, so one entry always fits.
 */
data class LocalLogConfig(
    val maxBytes: Int = LOCAL_LOG_MAX_BYTES_PROPOSAL,
    val maxEntries: Int = LOCAL_LOG_MAX_ENTRIES_PROPOSAL,
    val maxEntryChars: Int = LOCAL_LOG_MAX_ENTRY_CHARS_PROPOSAL,
) {
    init {
        require(maxEntries >= 1) { "maxEntries must be at least 1" }
        require(maxEntryChars >= 1) { "maxEntryChars must be at least 1" }
        require(maxBytes >= maxEntryChars + LINE_OVERHEAD) { "maxBytes cannot hold one entry" }
    }

    companion object {
        /** Wall stamp (20), two tabs, longest type name (17) and the newline, rounded up. */
        const val LINE_OVERHEAD: Int = 48
    }
}

/**
 * Local diagnostics log (REQ-SYS-052). Kept in [file], bounded in bytes, entries and entry length;
 * the oldest entries go first. Leaves the unit only through [export] to a stream the caller chose
 * (REQ-SYS-222). The module has no network code and no Android code.
 *
 * Privacy (REQ-SYS-221): the recorders take typed values only. A crash entry holds the exception class
 * and stack frames only when they belong to the launcher or the platform; the exception message and
 * the names of other apps' classes are never read. No VIN, location, account, phone number or other
 * app's package name can be passed in. Loading a file drops any line that is not printable ASCII.
 *
 * Logging never throws on a file error: the entry stays in memory and the next record rewrites the
 * file. All methods are safe to call from any thread.
 */
class LocalLog(
    private val file: File,
    private val clock: Clock,
    val config: LocalLogConfig = LocalLogConfig(),
) {
    private val lock = Any()
    private val entries = ArrayDeque<LogEntry>()
    private var bytes = 0
    private var needsRewrite = false
    private var tailCut = false

    init {
        synchronized(lock) { load() }
    }

    fun recordCrash(error: Throwable, attributed: Boolean) =
        add(LogEntryType.CRASH, LogMessages.crash(error, attributed))

    /** A main-thread stall of [stalledMillis] over the threshold, from [FreezeWatchdog]. */
    fun recordFreeze(stalledMillis: Long) = add(LogEntryType.FREEZE, LogMessages.freeze(stalledMillis))

    fun recordStartPath(classification: StartClassification) =
        add(LogEntryType.START_PATH, LogMessages.startPath(classification))

    fun recordAutostartRefusal(reason: AutostartRefusalReason) =
        add(LogEntryType.AUTOSTART_REFUSAL, LogMessages.autostartRefusal(reason))

    /** [stateName] is a short lower-case name such as "layout"; anything else is logged as "unknown". */
    fun recordStateFallback(stateName: String, source: StateFallbackSource) =
        add(LogEntryType.STATE_FALLBACK, LogMessages.stateFallback(stateName, source))

    /** The entries, oldest first. */
    fun entries(): List<LogEntry> = synchronized(lock) { entries.toList() }

    /**
     * Writes a header and every entry, oldest first, as ASCII to [out], then flushes. Does not close
     * [out]. Returns the number of entries written. Call it only from a user action (REQ-SYS-222).
     * An [IOException] from [out] reaches the caller.
     */
    fun export(out: OutputStream): Int {
        val snapshot = entries()
        val body = StringBuilder(EXPORT_HEADER).append('\n').append("entries=").append(snapshot.size).append('\n')
        for (entry in snapshot) body.append(line(entry))
        out.write(body.toString().toByteArray(Charsets.US_ASCII))
        out.flush()
        return snapshot.size
    }

    private fun add(type: LogEntryType, message: String) {
        val entry = LogEntry(clock.wallMillis(), type, sanitize(message))
        synchronized(lock) {
            entries.addLast(entry)
            bytes += line(entry).length
            val trimmed = trim()
            if (trimmed || needsRewrite) rewrite() else append(entry)
        }
    }

    private fun trim(): Boolean {
        var dropped = false
        while (entries.size > config.maxEntries || bytes > config.maxBytes) {
            bytes -= line(entries.removeFirst()).length
            dropped = true
        }
        return dropped
    }

    private fun sanitize(message: String): String {
        val out = StringBuilder(minOf(message.length, config.maxEntryChars))
        for (c in message) {
            if (out.length >= config.maxEntryChars) break
            out.append(if (c in ' '..'~') c else '?')
        }
        return out.toString()
    }

    private fun append(entry: LogEntry) {
        try {
            FileOutputStream(file, true).use { it.write(line(entry).toByteArray(Charsets.US_ASCII)) }
        } catch (e: IOException) {
            needsRewrite = true
        } catch (e: SecurityException) {
            needsRewrite = true
        }
    }

    private fun rewrite() {
        val temp = File(file.path + ".tmp")
        try {
            FileOutputStream(temp).use { stream ->
                for (entry in entries) stream.write(line(entry).toByteArray(Charsets.US_ASCII))
                stream.fd.sync()
            }
            if (!temp.renameTo(file)) {
                file.delete()
                if (!temp.renameTo(file)) throw IOException("rename failed")
            }
            needsRewrite = false
        } catch (e: IOException) {
            needsRewrite = true
        } catch (e: SecurityException) {
            needsRewrite = true
        }
    }

    private fun load() {
        val text = try {
            readTail()
        } catch (e: IOException) {
            return
        } catch (e: SecurityException) {
            return
        } ?: return
        var malformed = false
        val lines = text.split('\n')
        for ((index, raw) in lines.withIndex()) {
            if (index == lines.lastIndex && raw.isEmpty()) break
            val entry = parse(raw)
            if (entry == null) {
                malformed = true
                continue
            }
            entries.addLast(entry)
            bytes += line(entry).length
        }
        val trimmed = trim()
        if (malformed || trimmed || tailCut) rewrite()
    }

    /** Reads at most the last [LocalLogConfig.maxBytes] bytes, so a huge or hostile file costs a bounded read. */
    private fun readTail(): String? {
        if (!file.isFile) return null
        val length = file.length()
        val limit = config.maxBytes.toLong()
        val buffer = ByteArrayOutputStream()
        if (length > limit) {
            tailCut = true
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(length - limit)
                val chunk = ByteArray(8192)
                while (true) {
                    val n = raf.read(chunk)
                    if (n < 0) break
                    buffer.write(chunk, 0, n)
                }
            }
        } else {
            FileInputStream(file).use { it.copyTo(buffer) }
        }
        var text = buffer.toString(Charsets.US_ASCII.name())
        if (tailCut) {
            val firstBreak = text.indexOf('\n')
            text = if (firstBreak < 0) "" else text.substring(firstBreak + 1)
        }
        return text
    }

    private fun parse(raw: String): LogEntry? {
        val parts = raw.split('\t', limit = 3)
        if (parts.size != 3) return null
        val wall = parts[0].toLongOrNull() ?: return null
        val type = LogEntryType.entries.firstOrNull { it.name == parts[1] } ?: return null
        val message = parts[2]
        if (message.length > config.maxEntryChars || message.any { it !in ' '..'~' }) return null
        return LogEntry(wall, type, message)
    }

    private fun line(entry: LogEntry): String = "${entry.wallMillis}\t${entry.type.name}\t${entry.message}\n"

    companion object {
        const val EXPORT_HEADER = "furgo launcher local log v1"
    }
}
