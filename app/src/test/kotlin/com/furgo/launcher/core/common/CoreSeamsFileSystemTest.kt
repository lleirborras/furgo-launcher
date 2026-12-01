package com.furgo.launcher.core.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSeamsFileSystemTest {
    private val old = ByteArray(64) { 1 }
    private val new = ByteArray(64) { (it + 100).toByte() }

    private fun withOld() = InMemoryFileSystem().also { it.write("f", old) }

    @Test
    fun writeReadDeleteRoundTrip() {
        val fs = InMemoryFileSystem()
        assertNull(fs.read("f"))
        assertFalse(fs.exists("f"))
        fs.write("f", new)
        assertArrayEquals(new, fs.read("f"))
        assertTrue(fs.exists("f"))
        assertTrue(fs.delete("f"))
        assertFalse(fs.delete("f"))
        assertNull(fs.read("f"))
    }

    @Test
    fun readReturnsCopy() {
        val fs = withOld()
        fs.read("f")!![0] = 99
        assertArrayEquals(old, fs.read("f"))
    }

    @Test
    fun inPlaceWriteCutAtEveryOffsetLeavesExactPrefix() {
        for (offset in 0..new.size) {
            val fs = withOld()
            fs.cutNextWriteAt(offset)
            val e = assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write("f", new) }
            assertEquals(offset, e.offset)
            assertArrayEquals("offset $offset", new.copyOf(offset), fs.read("f"))
        }
    }

    @Test
    fun atomicWriteCutAtEveryOffsetKeepsOldContent() {
        for (offset in 0..new.size) {
            val fs = withOld()
            fs.cutNextWriteAt(offset)
            assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.writeAtomic("f", new) }
            assertArrayEquals("offset $offset", old, fs.read("f"))
        }
    }

    @Test
    fun atomicWriteCutOnNewFileLeavesNothing() {
        val fs = InMemoryFileSystem()
        fs.cutNextWriteAt(10)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.writeAtomic("f", new) }
        assertFalse(fs.exists("f"))
    }

    @Test
    fun cutFiresOnceThenWritesSucceed() {
        val fs = withOld()
        fs.cutNextWriteAt(3)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write("f", new) }
        fs.write("f", new)
        assertArrayEquals(new, fs.read("f"))
    }

    @Test
    fun cutBeyondWriteSizeIsRejected() {
        val fs = withOld()
        fs.cutNextWriteAt(65)
        assertThrows(IllegalArgumentException::class.java) { fs.write("f", new) }
    }
}
