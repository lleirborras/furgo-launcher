package com.furgo.launcher.core.common

import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSeamsFileSystemDurabilityTest {
    private val old = ByteArray(16) { 1 }
    private val new = ByteArray(16) { (it + 100).toByte() }

    private fun strictWithOld(): InMemoryFileSystem {
        val fs = InMemoryFileSystem(strictDurability = true)
        fs.write(path = "f", bytes = old)
        fs.sync(path = "f")
        fs.syncDirectory()
        return fs
    }

    private fun store(fs: FileSystem, syncFile: Boolean = true, syncDir: Boolean = true) {
        fs.write(path = "f.tmp", bytes = new)
        if (syncFile) fs.sync(path = "f.tmp")
        if (fs.exists("f")) fs.rename(from = "f", to = "f.bak")
        fs.rename(from = "f.tmp", to = "f")
        if (syncDir) fs.syncDirectory()
    }

    @Test
    fun completeSequenceSurvivesPowerCut() {
        val fs = strictWithOld()
        store(fs)
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(new, fs.read(path = "f"))
        assertArrayEquals(old, fs.read(path = "f.bak"))
        assertFalse(fs.exists(path = "f.tmp"))
    }

    @Test
    fun storeThatSkipsFileSyncLeavesEmptyPrimaryAfterPowerCut() {
        val fs = strictWithOld()
        store(fs, syncFile = false)
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(ByteArray(0), fs.read(path = "f"))
    }

    @Test
    fun storeThatSkipsDirectorySyncRevertsRenamesAfterPowerCut() {
        val fs = strictWithOld()
        store(fs, syncDir = false)
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(old, fs.read(path = "f"))
        assertFalse(fs.exists(path = "f.bak"))
        assertFalse(fs.exists(path = "f.tmp"))
    }

    @Test
    fun unsyncedInPlaceWriteDoesNotRecoverTheSyncedContent() {
        val fs = strictWithOld()
        fs.write(path = "f", bytes = new)
        assertArrayEquals(new, fs.read(path = "f"))
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(ByteArray(0), fs.read(path = "f"))
    }

    @Test
    fun inPlaceWriteThenSyncSurvivesPowerCut() {
        val fs = strictWithOld()
        fs.write(path = "f", bytes = new)
        fs.sync(path = "f")
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(new, fs.read(path = "f"))
    }

    @Test
    fun cutWriteLeavesTornPrefixAfterPowerCutWhenNameIsDurable() {
        val fs = strictWithOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = 3)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(new.copyOf(3), fs.read(path = "f"))
    }

    @Test
    fun strictDeadAfterCutDropsUnsyncedStateAtOnce() {
        val fs = strictWithOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = 3, deadAfterCut = true)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
        fs.reboot()
        assertArrayEquals(new.copyOf(3), fs.read(path = "f"))

        // Unsynced state of other files goes at once: f was rewritten in place and not synced, g has no durable name.
        val other = strictWithOld()
        other.write(path = "f", bytes = new)
        other.cutWriteAt(writeIndex = other.nextWriteIndex, offset = 3, deadAfterCut = true)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { other.write(path = "g", bytes = new) }
        other.reboot()
        assertArrayEquals(ByteArray(0), other.read(path = "f"))
        assertNull(other.read(path = "g"))
    }

    @Test
    fun cutWriteAtTheFullSizeKeepsTheWholeUnsyncedContentThroughAPowerCut() {
        val fs = strictWithOld()
        fs.cutWriteAt(writeIndex = fs.nextWriteIndex, offset = new.size)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = new) }
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(new, fs.read(path = "f"))
    }

    @Test
    fun directoryStaysAfterItsFileIsDeletedAndSyncedAcrossAPowerCut() {
        val fs = InMemoryFileSystem(strictDurability = true)
        fs.write(path = "d/x", bytes = old)
        fs.sync(path = "d/x")
        fs.syncDirectory()
        assertTrue(fs.delete(path = "d/x"))
        fs.syncDirectory()
        fs.powerCut()
        fs.reboot()
        assertTrue(fs.exists(path = "d"))
        assertThrows(IOException::class.java) { fs.write(path = "d", bytes = new) }
    }

    @Test
    fun deleteIsDurableOnlyAfterDirectorySync() {
        val fs = strictWithOld()
        assertTrue(fs.delete(path = "f"))
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(old, fs.read(path = "f"))
        assertTrue(fs.delete(path = "f"))
        fs.syncDirectory()
        fs.powerCut()
        fs.reboot()
        assertNull(fs.read(path = "f"))
    }

    @Test
    fun powerCutLeavesTheFileSystemDeadUntilReboot() {
        val fs = strictWithOld()
        fs.powerCut()
        assertThrows(IOException::class.java) { fs.read(path = "f") }
        assertThrows(IOException::class.java) { fs.exists(path = "f") }
        fs.reboot()
        assertTrue(fs.exists(path = "f"))
    }

    @Test
    fun defaultModeIsDurableAtOnce() {
        val fs = InMemoryFileSystem()
        fs.write(path = "f", bytes = old)
        fs.write(path = "g", bytes = new)
        fs.rename(from = "g", to = "h")
        fs.powerCut()
        fs.reboot()
        assertArrayEquals(old, fs.read(path = "f"))
        assertArrayEquals(new, fs.read(path = "h"))
        assertFalse(fs.exists(path = "g"))
    }

    @Test
    fun crashBeforeEachOpOfTheSequenceNeverLosesBothCopies() {
        val opsInSequence = 4
        for (op in 0 until opsInSequence) {
            val fs = strictWithOld()
            fs.crashBeforeOp(fs.nextOpIndex + op)
            val e = assertThrows(InMemoryFileSystem.CrashException::class.java) { store(fs) }
            assertEquals(fs.nextOpIndex - 1, e.opIndex)
            assertThrows(IOException::class.java) { fs.read(path = "f") }
            fs.reboot()
            assertArrayEquals("op $op", old, fs.read(path = "f"))
        }
    }

    @Test
    fun crashDoesNotApplyTheCrashedSync() {
        val fs = strictWithOld()
        fs.write(path = "g", bytes = new)
        fs.syncDirectory()
        val index = fs.nextOpIndex
        fs.crashBeforeOp(index)
        assertThrows(InMemoryFileSystem.CrashException::class.java) { fs.sync(path = "g") }
        fs.reboot()
        assertArrayEquals(ByteArray(0), fs.read(path = "g"))
        assertEquals(index + 1, fs.nextOpIndex)
    }

    @Test
    fun defaultModeCrashBeforeSecondRenameLeavesBackupAndNoPrimary() {
        val fs = InMemoryFileSystem()
        fs.write(path = "f", bytes = old)
        fs.crashBeforeOp(fs.nextOpIndex + 2)
        assertThrows(InMemoryFileSystem.CrashException::class.java) { store(fs) }
        fs.reboot()
        assertFalse(fs.exists(path = "f"))
        assertArrayEquals(old, fs.read(path = "f.bak"))
        assertArrayEquals(new, fs.read(path = "f.tmp"))
    }

    @Test
    fun defaultModeCrashBeforeRenameDoesNotMoveTheFile() {
        val fs = InMemoryFileSystem()
        fs.write(path = "f", bytes = old)
        fs.crashBeforeOp(fs.nextOpIndex)
        assertThrows(InMemoryFileSystem.CrashException::class.java) { fs.rename(from = "f", to = "g") }
        fs.reboot()
        assertArrayEquals(old, fs.read(path = "f"))
        assertFalse(fs.exists(path = "g"))
    }

    @Test
    fun crashBeforeDirectorySyncRevertsBothRenames() {
        val fs = strictWithOld()
        fs.crashBeforeOp(fs.nextOpIndex + 3)
        assertThrows(InMemoryFileSystem.CrashException::class.java) { store(fs) }
        fs.reboot()
        assertArrayEquals(old, fs.read(path = "f"))
        assertFalse(fs.exists(path = "f.bak"))
    }

    @Test
    fun crashBeforeOpIndexIsRejectedWhenNegative() {
        assertThrows(IllegalArgumentException::class.java) { InMemoryFileSystem().crashBeforeOp(opIndex = -1) }
    }

    @Test
    fun nestedPathsCreateParentsOnDemand() {
        val fs = InMemoryFileSystem()
        fs.write(path = "a/b/c.json", bytes = old)
        fs.rename(from = "a/b/c.json", to = "x/y/z.json")
        assertArrayEquals(old, fs.read(path = "x/y/z.json"))
        assertFalse(fs.exists(path = "a/b/c.json"))
    }

    @Test
    fun fileAndDirectoryNameClashesFailWithIoException() {
        val fs = InMemoryFileSystem()
        fs.write(path = "a", bytes = old)
        fs.write(path = "d/x", bytes = old)
        assertThrows(IOException::class.java) { fs.write(path = "a/b", bytes = new) }
        assertThrows(IOException::class.java) { fs.write(path = "d", bytes = new) }
        assertThrows(IOException::class.java) { fs.rename(from = "a", to = "d") }
        assertThrows(IOException::class.java) { fs.rename(from = "d/x", to = "a/y") }
        assertThrows(IOException::class.java) { fs.read(path = "d") }
        assertThrows(IOException::class.java) { fs.delete(path = "d") }
        assertArrayEquals(old, fs.read(path = "a"))
        assertArrayEquals(old, fs.read(path = "d/x"))
    }

    @Test
    fun fileAsParentFailsReadDeleteAndExists() {
        val fs = InMemoryFileSystem()
        fs.write(path = "a", bytes = old)
        assertThrows(IOException::class.java) { fs.read(path = "a/b") }
        assertThrows(IOException::class.java) { fs.delete(path = "a/b") }
        assertThrows(IOException::class.java) { fs.exists(path = "a/b") }
    }

    @Test
    fun existsIsTrueForADirectory() {
        val fs = InMemoryFileSystem()
        fs.write(path = "d/x", bytes = old)
        assertTrue(fs.exists(path = "d"))
        assertFalse(fs.exists(path = "e"))
    }

    @Test
    fun emptyParentDirectoryStaysAfterItsFileIsDeleted() {
        val fs = InMemoryFileSystem()
        fs.write(path = "d/x", bytes = old)
        assertTrue(fs.delete(path = "d/x"))
        assertTrue(fs.exists(path = "d"))
        assertThrows(IOException::class.java) { fs.write(path = "d", bytes = new) }
        assertThrows(IOException::class.java) { fs.read(path = "d") }
    }

    @Test
    fun directoryCreationIsDurableOnlyAfterDirectorySync() {
        val fs = InMemoryFileSystem(strictDurability = true)
        fs.write(path = "d/x", bytes = old)
        fs.powerCut()
        fs.reboot()
        assertFalse(fs.exists(path = "d"))
        fs.write(path = "d/x", bytes = old)
        fs.sync(path = "d/x")
        fs.syncDirectory()
        fs.powerCut()
        fs.reboot()
        assertTrue(fs.exists(path = "d"))
        assertArrayEquals(old, fs.read(path = "d/x"))
    }

    @Test
    fun segmentLengthAndDepthAreCapped() {
        val fs = InMemoryFileSystem()
        fs.write(path = "a".repeat(FileSystem.MAX_SEGMENT_LENGTH), bytes = old)
        assertThrows(IllegalArgumentException::class.java) {
            fs.write(path = "a".repeat(FileSystem.MAX_SEGMENT_LENGTH + 1), bytes = old)
        }
        val deepest = List(FileSystem.MAX_DEPTH) { "d" }.joinToString("/")
        fs.write(path = deepest, bytes = old)
        assertThrows(IllegalArgumentException::class.java) { fs.write(path = "$deepest/d", bytes = old) }
        assertThrows(IllegalArgumentException::class.java) { fs.exists(path = "$deepest/d") }
    }

    @Test
    fun existsFailsWhenDead() {
        val fs = InMemoryFileSystem()
        fs.cutWriteAt(writeIndex = 0, offset = 0, deadAfterCut = true)
        assertThrows(InMemoryFileSystem.WriteCutException::class.java) { fs.write(path = "f", bytes = old) }
        assertThrows(IOException::class.java) { fs.exists(path = "f") }
    }
}
