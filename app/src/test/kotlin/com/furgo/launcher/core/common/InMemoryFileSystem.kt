package com.furgo.launcher.core.common

import java.io.FileNotFoundException
import java.io.IOException

/**
 * In-memory [FileSystem]. All methods are synchronized.
 *
 * Durability: with `strictDurability = false` (default) every successful call is durable at once (sync is
 * checked but loses nothing). With `strictDurability = true` the fake models power loss:
 * - file content is durable only after [sync] of that file;
 * - a file name or directory (create, rename, delete) is durable only after [syncDirectory], which flushes
 *   every directory at once (more lenient than a real per-directory sync);
 * - [powerCut] drops everything not durable. A file written since its last sync (even in place over synced
 *   content, as a real truncate and rewrite can) whose name is durable comes back empty, or with the torn
 *   prefix a [cutWriteAt] left. Only a synced, unwritten file keeps its content.
 *
 * Directories: parents are created on demand and stay when their files go (a later write to that name
 * fails). A path with a file as a parent, or naming a directory where a file is needed, fails with
 * [IOException]; [exists] is true for a directory. Segment and depth caps are [FileSystem.MAX_SEGMENT_LENGTH]
 * and [FileSystem.MAX_DEPTH].
 *
 * Fault injection:
 * - [cutWriteAt]: the write with the given index (0-based count of write calls) lands only its first `offset`
 *   bytes (0..size) over the target, then throws [WriteCutException]. Rename never tears. An offset equal to the full
 *   size lands every byte, still unsynced and still reported as a cut, so a power cut keeps the whole content (unlike a
 *   normal unsynced write, which comes back empty).
 * - `deadAfterCut = true`: every later call throws [IOException] until [reboot].
 * - [crashBeforeOp]: the rename, sync or syncDirectory call with the given index throws [CrashException]
 *   before it changes anything, then the fake behaves as after [powerCut].
 * - [failReads]: read of that path throws [IOException].
 */
class InMemoryFileSystem(private val strictDurability: Boolean = false) : FileSystem {
    private class Inode(var data: ByteArray, var durableData: ByteArray?) {
        var dirty = true
        var torn: ByteArray? = null
    }

    private var names = mutableMapOf<String, Inode>()
    private var durableNames = mutableMapOf<String, Inode>()
    private var dirs = mutableSetOf<String>()
    private var durableDirs = mutableSetOf<String>()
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
        checkParents(path)
        if (path in failingReads) throw IOException("read fault on $path")
        if (path in dirs) throw IOException("is a directory: $path")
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
        val inode = names[path] ?: Inode(written, null).also { names[path] = it }
        inode.data = written
        inode.dirty = true
        inode.torn = if (cut != null) written else null
        makeParents(path)
        settle()
        if (cut != null) {
            if (cut.second) {
                revert()
                dead = true
            }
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
        inode.dirty = false
        inode.torn = null
    }

    @Synchronized
    override fun syncDirectory() {
        alive()
        beginOp()
        durableNames = names.toMutableMap()
        durableDirs = dirs.toMutableSet()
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
            makeParents(to)
        }
        settle()
    }

    @Synchronized
    override fun delete(path: String): Boolean {
        alive()
        check(path)
        checkParents(path)
        if (path in dirs) throw IOException("is a directory: $path")
        val existed = names.remove(path) != null
        settle()
        return existed
    }

    @Synchronized
    override fun exists(path: String): Boolean {
        alive()
        check(path)
        checkParents(path)
        return path in names || path in dirs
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
        dirs = durableDirs.toMutableSet()
        for (inode in names.values) {
            inode.data = if (inode.dirty) inode.torn?.copyOf() ?: ByteArray(0) else inode.durableData!!.copyOf()
            inode.durableData = inode.data.copyOf()
            inode.dirty = false
            inode.torn = null
        }
    }

    /** In the default mode every change is durable at once. */
    private fun settle() {
        if (strictDurability) return
        for (inode in names.values) {
            inode.durableData = inode.data.copyOf()
            inode.dirty = false
            inode.torn = null
        }
        durableNames = names.toMutableMap()
        durableDirs = dirs.toMutableSet()
    }

    private fun parentsOf(path: String): List<String> =
        path.indices.filter { path[it] == '/' }.map { path.substring(0, it) }

    private fun checkParents(path: String) {
        for (parent in parentsOf(path)) if (parent in names) throw IOException("not a directory: $parent")
    }

    private fun makeParents(path: String) {
        dirs += parentsOf(path)
    }

    private fun checkNoClash(path: String) {
        if (path in dirs) throw IOException("is a directory: $path")
        checkParents(path)
    }

    private fun check(path: String) {
        val segments = path.split('/')
        val ok = path.isNotEmpty() && segments.size <= FileSystem.MAX_DEPTH &&
            segments.all { it.length <= FileSystem.MAX_SEGMENT_LENGTH && it.matches(SEGMENT) && it != "." && it != ".." }
        require(ok) { "invalid path: ${path.take(FileSystem.MAX_SEGMENT_LENGTH).replace('\u0000', '?')}" }
    }

    companion object {
        private val SEGMENT = Regex("[A-Za-z0-9._-]+")
    }
}
