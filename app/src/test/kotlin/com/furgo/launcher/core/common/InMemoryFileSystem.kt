package com.furgo.launcher.core.common

import java.io.FileNotFoundException
import java.io.IOException

/**
 * In-memory [FileSystem]. Every successful call is durable at once (sync is checked but loses nothing).
 * All methods are synchronized.
 *
 * Fault injection:
 * - [cutWriteAt]: the write with the given index (0-based count of write calls) lands only its first `offset`
 *   bytes (0..size) over the target, then throws [WriteCutException]. Rename never tears.
 * - `deadAfterCut = true`: every later call throws [IOException] until [reboot].
 * - [failReads]: read of that path throws [IOException].
 */
class InMemoryFileSystem : FileSystem {
    private val files = mutableMapOf<String, ByteArray>()
    private val cuts = mutableMapOf<Int, Pair<Int, Boolean>>()
    private val failingReads = mutableSetOf<String>()
    private var writeCount = 0
    private var dead = false

    class WriteCutException(val offset: Int) : IOException("write cut at byte $offset")

    /** Index the next write call will get. */
    @get:Synchronized
    val nextWriteIndex: Int get() = writeCount

    @Synchronized
    fun cutWriteAt(writeIndex: Int, offset: Int, deadAfterCut: Boolean = false) {
        require(writeIndex >= 0 && offset >= 0) { "writeIndex and offset must be >= 0" }
        cuts[writeIndex] = offset to deadAfterCut
    }

    @Synchronized
    fun failReads(path: String, enabled: Boolean = true) {
        check(path)
        if (enabled) failingReads += path else failingReads -= path
    }

    /** Ends the dead state left by a cut. Files stay as the cut left them. */
    @Synchronized
    fun reboot() {
        dead = false
    }

    @Synchronized
    override fun read(path: String): ByteArray? {
        alive()
        check(path)
        if (path in failingReads) throw IOException("read fault on $path")
        return files[path]?.copyOf()
    }

    @Synchronized
    override fun write(path: String, bytes: ByteArray) {
        alive()
        check(path)
        val cut = cuts.remove(writeCount++)
        if (cut == null) {
            files[path] = bytes.copyOf()
            return
        }
        val (offset, deadAfterCut) = cut
        require(offset <= bytes.size) { "cut offset $offset beyond write size ${bytes.size}" }
        files[path] = bytes.copyOf(offset)
        dead = deadAfterCut
        throw WriteCutException(offset)
    }

    @Synchronized
    override fun sync(path: String) {
        alive()
        check(path)
        if (path !in files) throw FileNotFoundException(path)
    }

    @Synchronized
    override fun syncDirectory() {
        alive()
    }

    @Synchronized
    override fun rename(from: String, to: String) {
        alive()
        check(from)
        check(to)
        files[to] = files.remove(from) ?: throw FileNotFoundException(from)
    }

    @Synchronized
    override fun delete(path: String): Boolean {
        alive()
        check(path)
        return files.remove(path) != null
    }

    @Synchronized
    override fun exists(path: String): Boolean {
        check(path)
        return path in files
    }

    private fun alive() {
        if (dead) throw IOException("file system dead after cut; call reboot()")
    }

    private fun check(path: String) {
        val ok = path.isNotEmpty() && path.split('/').all { it.matches(SEGMENT) && it != "." && it != ".." }
        require(ok) { "invalid path: ${path.replace('\u0000', '?')}" }
    }

    private companion object {
        val SEGMENT = Regex("[A-Za-z0-9._-]+")
    }
}
