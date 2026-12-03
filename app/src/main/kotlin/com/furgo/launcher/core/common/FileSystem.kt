package com.furgo.launcher.core.common

import java.io.IOException

/**
 * Whole-file store under one app-private directory (production: `filesDir`).
 *
 * Path contract: relative, `/`-separated, every segment matches `[A-Za-z0-9._-]+` and is not `.` or `..`.
 * No empty segment, no leading `/`, no NUL. A segment has at most [MAX_SEGMENT_LENGTH] characters and a path
 * at most [MAX_DEPTH] segments. Anything else throws [IllegalArgumentException]. The ADR-0011 sequence adds
 * `.tmp` or `.bak` (4 characters) to a name, so a base name over `MAX_SEGMENT_LENGTH - 4` characters fails
 * mid-sequence: callers keep base names that short.
 * Parent directories are created on demand and stay when their files go. A path that has a file as a parent
 * directory, or that names a directory where a file is needed (write, read, delete, rename target), fails with
 * [IOException]. [exists] is true for a directory too.
 * Absolute system paths (for example sysfs reads) are not part of this seam; they get their own seam.
 *
 * ADR-0011 atomic write sequence, built by the caller from these primitives:
 * 1. `write("<name>.tmp", bytes)`
 * 2. `sync("<name>.tmp")`
 * 3. `rename("<name>", "<name>.bak")` (skip when `<name>` does not exist)
 * 4. `rename("<name>.tmp", "<name>")`
 * 5. `syncDirectory()`
 *
 * `syncDirectory()` makes the entries of every directory under the root durable.
 */
interface FileSystem {
    companion object {
        const val MAX_SEGMENT_LENGTH = 200
        const val MAX_DEPTH = 8
    }

    /** Returns the file content, or null when the file is absent. A file that exists but cannot be read throws. */
    @Throws(IOException::class)
    fun read(path: String): ByteArray?

    /** Creates or replaces the file, in place. A crash mid-write can leave a partial file. Copies [bytes]. */
    @Throws(IOException::class)
    fun write(path: String, bytes: ByteArray)

    /** Flushes the file content to storage. Throws when the file is absent. */
    @Throws(IOException::class)
    fun sync(path: String)

    /** Flushes the directory entries of every directory under the root, so a rename survives power loss. */
    @Throws(IOException::class)
    fun syncDirectory()

    /** Atomic: [to] holds the old or the new content, never a mix. Replaces [to]. Throws when [from] is absent. */
    @Throws(IOException::class)
    fun rename(from: String, to: String)

    /** Returns true when the file existed. */
    @Throws(IOException::class)
    fun delete(path: String): Boolean

    @Throws(IOException::class)
    fun exists(path: String): Boolean
}
