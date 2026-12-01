package com.furgo.launcher.core.common

import java.io.IOException

/** Whole-file store addressed by relative path. */
interface FileSystem {
    /** Returns the file content, or null when the file does not exist. */
    fun read(path: String): ByteArray?

    /** Replaces the content in place. A crash mid-write can leave a partial file. */
    @Throws(IOException::class)
    fun write(path: String, bytes: ByteArray)

    /** Writes a temporary file and renames it over [path]. A crash leaves the old content. */
    @Throws(IOException::class)
    fun writeAtomic(path: String, bytes: ByteArray)

    fun delete(path: String): Boolean

    fun exists(path: String): Boolean
}
