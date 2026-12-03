package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CoreSeamsClockTest {
    @Test
    fun advanceMovesBothClocksTogether() {
        val clock = FakeClock(monotonicNanos = 5L, wallMillis = 1_000L)
        clock.advanceMillis(millis = 250)
        assertEquals(5L + 250_000_000L, clock.monotonicNanos())
        assertEquals(1_250L, clock.wallMillis())
    }

    @Test
    fun clockDoesNotMoveWithoutAdvance() {
        val clock: Clock = FakeClock(monotonicNanos = 7L, wallMillis = 9L)
        assertEquals(7L, clock.monotonicNanos())
        assertEquals(9L, clock.wallMillis())
    }

    @Test
    fun wallJumpLeavesMonotonicAlone() {
        val clock = FakeClock(monotonicNanos = 100L, wallMillis = 1_000L)
        clock.jumpWallMillis(delta = -500)
        assertEquals(100L, clock.monotonicNanos())
        assertEquals(500L, clock.wallMillis())
    }

    @Test
    fun monotonicCannotGoBack() {
        assertThrows(IllegalArgumentException::class.java) { FakeClock().advanceMillis(millis = -1) }
    }

    @Test
    fun advanceOverflowThrowsInsteadOfWrapping() {
        assertThrows(ArithmeticException::class.java) { FakeClock().advanceMillis(millis = Long.MAX_VALUE / 1_000) }
        assertThrows(ArithmeticException::class.java) {
            FakeClock(monotonicNanos = Long.MAX_VALUE).advanceMillis(millis = 1)
        }
        assertThrows(ArithmeticException::class.java) {
            FakeClock(wallMillis = Long.MAX_VALUE).advanceMillis(millis = 1)
        }
    }

    @Test
    fun advanceNanosCarriesSubMillisecondRestIntoWall() {
        val clock = FakeClock(monotonicNanos = 10L, wallMillis = 1_000L)
        clock.advanceNanos(nanos = 600_000L)
        assertEquals(600_010L, clock.monotonicNanos())
        assertEquals(1_000L, clock.wallMillis())
        clock.advanceNanos(nanos = 600_000L)
        assertEquals(1_200_010L, clock.monotonicNanos())
        assertEquals(1_001L, clock.wallMillis())
        clock.advanceNanos(nanos = 2_000_000L)
        assertEquals(1_003L, clock.wallMillis())
    }

    @Test
    fun advanceNanosRejectsBackwardsAndOverflowWithoutChange() {
        assertThrows(IllegalArgumentException::class.java) { FakeClock().advanceNanos(nanos = -1) }
        val clock = FakeClock(monotonicNanos = Long.MAX_VALUE - 1, wallMillis = 5L)
        assertThrows(ArithmeticException::class.java) { clock.advanceNanos(nanos = 2) }
        assertEquals(Long.MAX_VALUE - 1, clock.monotonicNanos())
        assertEquals(5L, clock.wallMillis())
    }

    @Test
    fun failedAdvanceMillisChangesNothing() {
        val clock = FakeClock(monotonicNanos = 1L, wallMillis = Long.MAX_VALUE)
        assertThrows(ArithmeticException::class.java) { clock.advanceMillis(millis = 1) }
        assertEquals(1L, clock.monotonicNanos())
        assertEquals(Long.MAX_VALUE, clock.wallMillis())
    }

    @Test
    fun concurrentAdvancesLoseNoUpdates() {
        val clock = FakeClock()
        val threads = (0 until 8).map {
            Thread {
                repeat(1_000) {
                    clock.advanceMillis(millis = 1)
                    clock.advanceNanos(nanos = 1_000_000L)
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(16_000L, clock.wallMillis())
        assertEquals(16_000_000_000L, clock.monotonicNanos())
    }

    @Test
    fun rebootResetsMonotonicAndKeepsWall() {
        val clock = FakeClock(monotonicNanos = 9_000_000_000L, wallMillis = 5_000L)
        clock.reboot()
        assertEquals(0L, clock.monotonicNanos())
        assertEquals(5_000L, clock.wallMillis())
        clock.reboot(monotonicNanos = 42L)
        assertEquals(42L, clock.monotonicNanos())
        assertEquals(5_000L, clock.wallMillis())
    }
}
