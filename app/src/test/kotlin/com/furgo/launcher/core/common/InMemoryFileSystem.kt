package com.furgo.launcher.core.common

import java.io.IOException

/**
 * In-memory [FileSystem]. [cutNextWriteAt] arms one failure: the next write or writeAtomic
 * throws [WriteCutException] after `offset` bytes (0..size).
 * - write: the file then holds exactly the first `offset` bytes of the new content (old content is gone).
 * - writeAtomic: the file keeps its old content (or stays absent) for every offset.
 */
class InMemoryFileSystem : FileSystem {
    private val files = mutableMapOf<String, ByteArray>()
    private var cutAt: Int? = null

    class WriteCutException(val offset: Int) : IOException("write cut at byte $offset")

    fun cutNextWriteAt(offset: Int) {
        require(offset >= 0) { "offset must be >= 0" }
        cutAt = offset
    }

    override fun read(path: String): ByteArray? = files[path]?.copyOf()

    override fun write(path: String, bytes: ByteArray) {
        val cut = takeCut(bytes.size)
        if (cut == null) {
            files[path] = bytes.copyOf()
        } else {
            files[path] = bytes.copyOf(cut)
            throw WriteCutException(cut)
        }
    }

    override fun writeAtomic(path: String, bytes: ByteArray) {
        val cut = takeCut(bytes.size)
        if (cut != null) throw WriteCutException(cut)
        files[path] = bytes.copyOf()
    }

    override fun delete(path: String): Boolean = files.remove(path) != null

    override fun exists(path: String): Boolean = path in files

    private fun takeCut(size: Int): Int? {
        val armed = cutAt ?: return null
        cutAt = null
        require(armed <= size) { "cut offset $armed beyond write size $size" }
        return armed
    }
}
