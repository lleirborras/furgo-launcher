package com.furgo.launcher.core.system.log

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.system.privacy.LocationRedactor
import com.furgo.launcher.core.system.start.StartClassification
import com.furgo.launcher.core.system.unitcheck.UnitCheckExport
import java.io.ByteArrayOutputStream
import java.io.File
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
        require(maxEntryChars >= MIN_ENTRY_CHARS) { "maxEntryChars must be at least $MIN_ENTRY_CHARS" }
        require(maxEntryChars <= UnitCheckExport.SCAN_CHARS) { "maxEntryChars cannot exceed the redaction window" }
        require(maxBytes >= maxEntryChars + LINE_OVERHEAD) { "maxBytes cannot hold one entry" }
    }

    companion object {
        /** Wall stamp (20), two tabs, longest type name (17) and the newline, rounded up. */
        const val LINE_OVERHEAD: Int = 48

        /** A crash entry with its type and one frame must fit whole; a cut message would fail the load check. */
        const val MIN_ENTRY_CHARS: Int = 200
    }
}

/**
 * Local diagnostics log (REQ-SYS-052). Kept in [file], bounded in bytes, entries and entry length;
 * the oldest entries go first. Leaves the unit only through [export] to a stream the caller chose
 * (REQ-SYS-222); [export] also runs the REQ-SYS-223 pass over each message (identifiers and coordinates, the same
 * pass as the unit check export, best effort). Messages come from LogMessages with a strict grammar, so this is
 * defence in depth. Lines of the non-crash types that match the grammar pass unchanged; crash lines and any
 * line that does not match go through the pass, and package names stay there because crash frames carry launcher
 * and platform class names. The module has no network code and no Android code.
 *
 * Privacy (REQ-SYS-221): the recorders take typed values only. A crash entry holds the exception class
 * and stack frames only when they belong to the launcher or the platform; the exception message and
 * the names of other apps' classes are never read. No VIN, location, account, phone number or other
 * app's package name can be passed in. Loading a file drops any line that is not printable ASCII.
 *
 * Logging never throws on a file error: the entry stays in memory and the next record rewrites the
 * file. All methods are safe to call from any thread, except that construction (it reads the file) and
 * recording (it writes and syncs) are file I/O: call them off the main thread.
 *
 * [file] must be under the app's private `filesDir` or `noBackupFilesDir` with a dedicated name such as
 * `diagnostics.log`, never on external storage. The log also uses `<name>.tmp` beside it, so the name must
 * not clash with an ADR-0011 state file or its `.tmp`. Once at a cap, a trim drops about a quarter of the
 * entries, so most records append and the full synced rewrite happens rarely (flash wear).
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

    /** Full rewrites done so far; tests read it to check the wear bound. */
    internal var rewriteCount = 0
        private set

    init {
        synchronized(lock) { load() }
    }

    /** Skipped when called again on the same thread from inside this call, so a failing logger cannot recurse. */
    fun recordCrash(error: Throwable, attributed: Boolean) {
        if (recording.get() == true) return
        recording.set(true)
        try {
            add(LogEntryType.CRASH, LogMessages.crash(error, attributed, config.maxEntryChars))
        } finally {
            recording.set(false)
        }
    }

    /** A main-thread stall of [stalledMillis] over the threshold, from [FreezeWatchdog]. */
    fun recordFreeze(stalledMillis: Long) = add(LogEntryType.FREEZE, LogMessages.freeze(stalledMillis))

    fun recordStartPath(classification: StartClassification) =
        add(LogEntryType.START_PATH, LogMessages.startPath(classification))

    /** [position] is the entry's place in the autostart list (0 to 4); it is never a package name. A value outside that range is left out. */
    fun recordAutostartRefusal(reason: AutostartRefusalReason, position: Int? = null) =
        add(LogEntryType.AUTOSTART_REFUSAL, LogMessages.autostartRefusal(reason, position))

    fun recordStateFallback(file: StateFileType, source: StateFallbackSource) =
        add(LogEntryType.STATE_FALLBACK, LogMessages.stateFallback(file, source))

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
        for (entry in snapshot) {
            body.append(entry.wallMillis).append('\t').append(entry.type.name).append('\t')
                .append(exportMessage(entry.type, entry.message)).append('\n')
        }
        out.write(body.toString().toByteArray(Charsets.US_ASCII))
        out.flush()
        return snapshot.size
    }

    /**
     * The REQ-SYS-223 pass for one message. A message that matches the log grammar of a non-crash type holds
     * only numbers, enums and allow-listed names, so it stays as is (a long millisecond counter is not a
     * phone number). Crash messages and anything that does not match go through the shared pass; package
     * names stay there because crash frames hold launcher and platform class names.
     */
    internal fun exportMessage(type: LogEntryType, message: String): String {
        if (type != LogEntryType.CRASH && LogMessages.matches(type, message)) return message
        val cleaned = UnitCheckExport.redactFreeText(message, allowPackageNames = true, maxChars = config.maxEntryChars)
        return LocationRedactor.dottedTwoDecimalsForm(cleaned)
    }

    /**
     * A crash message is redacted before [sanitize] turns non-ASCII into '?', which would hide a marked identifier.
     * If that pass changes the message, the redacted text would fail the log grammar and be dropped on the next
     * load, so a grammar-valid degraded line (`type=other`, no frames) is stored instead.
     */
    internal fun add(type: LogEntryType, message: String) {
        val text = if (type == LogEntryType.CRASH) {
            val redacted = UnitCheckExport.redactFreeText(message, allowPackageNames = true, maxChars = config.maxEntryChars)
            if (redacted == message) message else degradedCrash(message)
        } else {
            message
        }
        val entry = LogEntry(clock.wallMillis(), type, sanitize(text))
        synchronized(lock) {
            entries.addLast(entry)
            bytes += line(entry).length
            val trimmed = trim()
            if (trimmed || needsRewrite) rewrite() else append(entry)
        }
    }

    private fun degradedCrash(message: String): String {
        val attributed = ATTRIBUTED.find(message)?.groupValues?.get(1) ?: "false"
        return "type=other attributed=$attributed frames=none"
    }

    /** Over a cap, drops oldest entries down to three quarters of both caps; the newest entry always stays. */
    private fun trim(): Boolean {
        if (entries.size <= config.maxEntries && bytes <= config.maxBytes) return false
        val targetEntries = maxOf(1, (config.maxEntries.toLong() * 3 / 4).toInt())
        val targetBytes = (config.maxBytes.toLong() * 3 / 4).toInt()
        while (entries.size > 1 && (entries.size > targetEntries || bytes > targetBytes)) {
            bytes -= line(entries.removeFirst()).length
        }
        return true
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
        rewriteCount++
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
            if (index == lines.lastIndex) {
                // No newline after the last segment: a write was cut short, and a cut number still parses.
                if (raw.isNotEmpty()) malformed = true
                break
            }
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
        val limit = config.maxBytes
        val buffer = ByteArrayOutputStream()
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            tailCut = length > limit
            if (tailCut) raf.seek(length - limit)
            val chunk = ByteArray(8192)
            var remaining = limit
            while (remaining > 0) {
                val n = raf.read(chunk, 0, minOf(chunk.size, remaining))
                if (n < 0) break
                buffer.write(chunk, 0, n)
                remaining -= n
            }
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
        if (!LogMessages.matches(type, message)) return null
        return LogEntry(wall, type, message)
    }

    private fun line(entry: LogEntry): String = "${entry.wallMillis}\t${entry.type.name}\t${entry.message}\n"

    private val recording = ThreadLocal<Boolean>()

    companion object {
        const val EXPORT_HEADER = "furgo launcher local log v1"
        private val ATTRIBUTED = Regex("attributed=(true|false)")
    }
}
