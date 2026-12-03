package com.furgo.launcher.core.common

import java.io.FileNotFoundException
import java.io.IOException

/**
 * In-memory [FileSystem]. All methods are synchronized.
 *
 * Durability: with `strictDurability = false` (default) every successful call is durable at once (sync is
 * checked but loses nothing). With `strictDurability = true` the fake models power loss:
 * - file content is durable only after [sync] of that file;
 * - a file name (create, rename, delete) is durable only after [syncDirectory], which flushes every
 *   directory at once (more lenient than a real per-directory sync);
 * - [powerCut] drops everything not durable. A file whose name is durable but whose content never synced
 *   comes back with the last synced content, or empty when it never synced.
 *
 * Directories: parents are created on demand and exist only while a file lies under them. A path that
 * needs a file as a directory, or names a directory, fails with [IOException]. Segments are at most
 * [MAX_SEGMENT_LENGTH] characters, paths at most [MAX_DEPTH] segments.
 *
 * Fault injection:
 * - [cutWriteAt]: the write with the given index (0-based count of write calls) lands only its first `offset`
 *   bytes (0..size) over the target, then throws [WriteCutException]. Rename never tears.
 * - `deadAfterCut = true`: every later call throws [IOException] until [reboot].
 * - [crashBeforeOp]: the rename, sync or syncDirectory call with the given index throws [CrashException]
 *   before it changes anything, then the fake behaves as after [powerCut].
 * - [failReads]: read of that path throws [IOException].
 */
class InMemoryFileSystem(private val strictDurability: Boolean = false) : FileSystem {
    private class Inode(var data: ByteArray, var durableData: ByteArray?)

    private var names = mutableMapOf<String, Inode>()
    private var durableNames = mutableMapOf<String, Inode>()
    private val cuts = mutableMapOf<Int, Pair<Int, Boolean>>()
    private val crashes = mutableSetOf<Int>()
    private val failingReads = mutableSetOf<String>()
    private var writeCount = 0
    private var opCount = 0
    private var dead = false

    class WriteCutException(val offset: Int) : IOException("write cut at byte $offset")

    class CrashException(val opIndex: Int) : IOException("crash before op $opIndex")

    /** Index the next write call will get. */
    @get:Synchronized
    val nextWriteIndex: Int get() = writeCount

    /** Index the next rename, sync or syncDirectory call will get. */
    @get:Synchronized
    val nextOpIndex: Int get() = opCount

    @Synchronized
    fun cutWriteAt(writeIndex: Int, offset: Int, deadAfterCut: Boolean = false) {
        require(writeIndex >= 0 && offset >= 0) { "writeIndex and offset must be >= 0" }
        cuts[writeIndex] = offset to deadAfterCut
    }

    @Synchronized
    fun crashBeforeOp(opIndex: Int) {
        require(opIndex >= 0) { "opIndex must be >= 0" }
        crashes += opIndex
    }

    @Synchronized
    fun failReads(path: String, enabled: Boolean = true) {
        check(path)
        if (enabled) failingReads += path else failingReads -= path
    }

    /** Power loss now: drops what is not durable (see class doc) and fails every call until [reboot]. */
    @Synchronized
    fun powerCut() {
        revert()
        dead = true
    }

    /** Ends the dead state left by a cut or crash. Files stay as the cut left them. */
    @Synchronized
    fun reboot() {
        dead = false
    }

    @Synchronized
    override fun read(path: String): ByteArray? {
        alive()
        check(path)
        if (path in failingReads) throw IOException("read fault on $path")
        if (isDirectory(path)) throw IOException("is a directory: $path")
        return names[path]?.data?.copyOf()
    }

    @Synchronized
    override fun write(path: String, bytes: ByteArray) {
        alive()
        check(path)
        checkNoClash(path)
        val cut = cuts.remove(writeCount++)
        val written = if (cut == null) bytes.copyOf() else {
            require(cut.first <= bytes.size) { "cut offset ${cut.first} beyond write size ${bytes.size}" }
            bytes.copyOf(cut.first)
        }
        val inode = names[path]
        if (inode == null) names[path] = Inode(written, null) else inode.data = written
        settle()
        if (cut != null) {
            dead = cut.second
            throw WriteCutException(cut.first)
        }
    }

    @Synchronized
    override fun sync(path: String) {
        alive()
        check(path)
        beginOp()
        val inode = names[path] ?: throw FileNotFoundException(path)
        inode.durableData = inode.data.copyOf()
    }

    @Synchronized
    override fun syncDirectory() {
        alive()
        beginOp()
        durableNames = names.toMutableMap()
    }

    @Synchronized
    override fun rename(from: String, to: String) {
        alive()
        check(from)
        check(to)
        beginOp()
        val inode = names[from] ?: throw FileNotFoundException(from)
        if (from != to) {
            checkNoClash(to)
            names.remove(from)
            names[to] = inode
        }
        settle()
    }

    @Synchronized
    override fun delete(path: String): Boolean {
        alive()
        check(path)
        if (isDirectory(path)) throw IOException("is a directory: $path")
        val existed = names.remove(path) != null
        settle()
        return existed
    }

    @Synchronized
    override fun exists(path: String): Boolean {
        alive()
        check(path)
        return path in names
    }

    private fun alive() {
        if (dead) throw IOException("file system dead after cut; call reboot()")
    }

    /** Counts a rename, sync or syncDirectory call; crashes when armed. */
    private fun beginOp() {
        val index = opCount++
        if (crashes.remove(index)) {
            revert()
            dead = true
            throw CrashException(index)
        }
    }

    private fun revert() {
        if (!strictDurability) return
        names = durableNames.toMutableMap()
        for (inode in names.values) inode.data = inode.durableData?.copyOf() ?: ByteArray(0)
    }

    /** In the default mode every change is durable at once. */
    private fun settle() {
        if (strictDurability) return
        for (inode in names.values) inode.durableData = inode.data.copyOf()
        durableNames = names.toMutableMap()
    }

    private fun isDirectory(path: String): Boolean = names.keys.any { it.startsWith("$path/") }

    private fun checkNoClash(path: String) {
        if (isDirectory(path)) throw IOException("is a directory: $path")
        var i = path.indexOf('/')
        while (i >= 0) {
            val parent = path.substring(0, i)
            if (parent in names) throw IOException("not a directory: $parent")
            i = path.indexOf('/', i + 1)
        }
    }

    private fun check(path: String) {
        val segments = path.split('/')
        val ok = path.isNotEmpty() && segments.size <= MAX_DEPTH &&
            segments.all { it.length <= MAX_SEGMENT_LENGTH && it.matches(SEGMENT) && it != "." && it != ".." }
        require(ok) { "invalid path: ${path.take(MAX_SEGMENT_LENGTH).replace('\u0000', '?')}" }
    }

    companion object {
        const val MAX_SEGMENT_LENGTH = 200
        const val MAX_DEPTH = 8
        private val SEGMENT = Regex("[A-Za-z0-9._-]+")
    }
}
