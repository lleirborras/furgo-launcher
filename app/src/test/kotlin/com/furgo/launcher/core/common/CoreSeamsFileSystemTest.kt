package com.furgo.launcher.core.common

import java.io.IOException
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

    private fun withOld() = InMemoryFileSystem().also { it.write(path = "f", bytes = old) }

    /** The ADR-0011 sequence, as the state store will build it. */
    private fun store(fs: FileSystem, name: String, bytes: ByteArray) {
        fs.write(path = "$name.tmp", bytes = bytes)
        fs.sync(path = "$name.tmp")
        if (fs.exists(name)) fs.rename(from = name, to = "$name.bak")
        fs.rename(from = "$name.tmp", to = name)
        fs.syncDirectory()
    }

    @Test
    fun writeReadDeleteRoundTrip() {
        val fs = InMemoryFileSystem()
        assertNull(fs.read(path = "f"))
        assertFalse(fs.exists(path = "f"))
        fs.write(path = "f", bytes = new)
        assertArrayEquals(new, fs.read(path = "f"))
        assertTrue(fs.exists(path = "f"))
        assertTrue(fs.delete(path = "f"))
        assertFalse(fs.delete(path = "f"))
        assertNull(fs.read(path = "f"))
    }

    @Test
    fun readReturnsCopy() {
        val fs = withOld()
        fs.read(path = "f")!![0] = 99
        assertArrayEquals(old, fs.read(path = "f"))
    }

    @Test
    fun writeCopiesCallerArray() {
        val fs = InMemoryFileSystem()
        val src = new.copyOf()
        fs.write(path = "f", bytes = src)
        src[0] = 0
        assertArrayEquals(new, fs.read(path = "f"))
    }

    @Test
    fun cutPartialWriteCopiesCallerArray() {
        val fs = InMemoryFileSystem()
        for ((index, offset) in listOf(10, new.size).withIndex()) {
            val src = new.copyOf()
            fs.cutWriteAt(writeIndex = index, offset = offset)
            assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f$index", bytes = src) }
            src[0] = 0
            assertArrayEquals(new.copyOf(offset), fs.read(path = "f$index"))
        }
    }

    @Test
    fun inPlaceWriteCutAtEveryOffsetLeavesExactPrefix() {
        for (offset in 0..new.size) {
            val fs = withOld()
            fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = offset)
            val e = assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
            assertEquals(offset, e.offset)
            assertArrayEquals("offset $offset", new.copyOf(offset), fs.read(path = "f"))
        }
    }

    @Test
    fun tmpWriteCutAtEveryByteKeepsPrimaryAndLeavesPartialTmp() {
        for (offset in 0..new.size) {
            val fs = withOld()
            fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = offset)
            assertThrows(InMemoryFileSystem.WriteCutException::class.java) { store(fs, "f", new) }
            assertArrayEquals("primary, offset $offset", old, fs.read(path = "f"))
            assertArrayEquals("tmp, offset $offset", new.copyOf(offset), fs.read(path = "f.tmp"))
            assertFalse(fs.exists(path = "f.bak"))
        }
    }

    @Test
    fun completedSequenceLeavesNewPrimaryAndOldBackup() {
        val fs = withOld()
        store(fs, "f", new)
        assertArrayEquals(new, fs.read(path = "f"))
        assertArrayEquals(old, fs.read(path = "f.bak"))
        assertFalse(fs.exists(path = "f.tmp"))
    }

    @Test
    fun primaryMissingWithCompleteTmpIsReachable() {
        val fs = withOld()
        fs.write(path = "f.tmp", bytes = new)
        fs.sync(path = "f.tmp")
        fs.rename(from = "f", to = "f.bak")
        assertFalse(fs.exists(path = "f"))
        assertArrayEquals(new, fs.read(path = "f.tmp"))
        assertArrayEquals(old, fs.read(path = "f.bak"))
    }

    @Test
    fun renameReplacesTargetAndRemovesSource() {
        val fs = withOld()
        fs.write(path = "g", bytes = new)
        fs.rename(from = "g", to = "f")
        assertArrayEquals(new, fs.read(path = "f"))
        assertFalse(fs.exists(path = "g"))
    }

    @Test
    fun renameOfMissingSourceThrows() {
        val fs = withOld()
        assertThrows(IOException::class.java) { fs.rename(from = "nope", to = "f") }
        assertArrayEquals(old, fs.read(path = "f"))
    }

    @Test
    fun syncOfMissingFileThrows() {
        assertThrows(IOException::class.java) { InMemoryFileSystem().sync(path = "nope") }
    }

    @Test
    fun cutTargetsTheIndexedWriteOnly() {
        val fs = InMemoryFileSystem()
        fs.cutWriteAt(writeIndex = 2, offset = 5)
        fs.write(path = "a", bytes = new)
        fs.write(path = "b", bytes = new)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "c", bytes = new) }
        fs.write(path = "d", bytes = new)
        assertArrayEquals(new, fs.read(path = "b"))
        assertArrayEquals(new.copyOf(5), fs.read(path = "c"))
        assertArrayEquals(new, fs.read(path = "d"))
    }

    @Test
    fun deadAfterCutFailsEverythingUntilReboot() {
        val fs = withOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = 3, deadAfterCut = true)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
        assertThrows(IOException::class.java) { fs.read(path = "f") }
        assertThrows(IOException::class.java) { fs.write(path = "g", bytes = new) }
        assertThrows(IOException::class.java) { fs.rename(from = "f", to = "g") }
        assertThrows(IOException::class.java) { fs.delete(path = "f") }
        assertThrows(IOException::class.java) { fs.sync(path = "f") }
        assertThrows(IOException::class.java) { fs.syncDirectory() }
        fs.reboot()
        assertArrayEquals(new.copyOf(3), fs.read(path = "f"))
    }

    @Test
    fun cutWithoutDeadModeKeepsWorking() {
        val fs = withOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = 3)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
        fs.write(path = "f", bytes = new)
        assertArrayEquals(new, fs.read(path = "f"))
    }

    @Test
    fun cutBeyondWriteSizeIsRejected() {
        val fs = withOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = 65)
        assertThrows(IllegalArgumentException::class.java) { fs.write(path = "f", bytes = new) }
    }

    @Test
    fun readFaultThrowsButAbsentIsNull() {
        val fs = withOld()
        fs.failReads(path = "f")
        assertThrows(IOException::class.java) { fs.read(path = "f") }
        assertNull(fs.read(path = "other"))
        fs.failReads(path = "f", enabled = false)
        assertArrayEquals(old, fs.read(path = "f"))
    }

    @Test
    fun badPathsAreRejectedByEveryOperation() {
        val fs = withOld()
        val bad = listOf("", "/abs", "a//b", "a/", "./a", "a/../b", "..", ".", "a b", "a\u0000b", "é", "a\\b")
        for (p in bad) {
            assertThrows("read '$p'", IllegalArgumentException::class.java) { fs.read(path = p) }
            assertThrows("write '$p'", IllegalArgumentException::class.java) { fs.write(path = p, bytes = old) }
            assertThrows("sync '$p'", IllegalArgumentException::class.java) { fs.sync(path = p) }
            assertThrows("delete '$p'", IllegalArgumentException::class.java) { fs.delete(path = p) }
            assertThrows("exists '$p'", IllegalArgumentException::class.java) { fs.exists(path = p) }
            assertThrows("rename from '$p'", IllegalArgumentException::class.java) { fs.rename(from = p, to = "f") }
            assertThrows("rename to '$p'", IllegalArgumentException::class.java) { fs.rename(from = "f", to = p) }
        }
    }

    @Test
    fun nestedRelativePathsAreAccepted() {
        val fs = InMemoryFileSystem()
        fs.write(path = "dir/a-b_c.1.json", bytes = old)
        assertArrayEquals(old, fs.read(path = "dir/a-b_c.1.json"))
    }

    @Test
    fun concurrentWritesDoNotCorruptTheMap() {
        val fs = InMemoryFileSystem()
        val threads = (0 until 8).map { t ->
            Thread { repeat(500) { i -> fs.write(path = "t$t-${i % 10}", bytes = old) } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(8 * 500, fs.nextWriteIndex)
        for (t in 0 until 8) for (i in 0 until 10) assertTrue(fs.exists(path = "t$t-$i"))
    }
}
