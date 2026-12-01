package com.furgo.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CoreSeamsClockTest {
    @Test
    fun advanceMovesBothClocksTogether() {
        val clock = FakeClock(monotonicNanos = 5L, wallMillis = 1_000L)
        clock.advanceMillis(250)
        assertEquals(5L + 250_000_000L, clock.monotonicNanos())
        assertEquals(1_250L, clock.wallMillis())
    }

    @Test
    fun clockDoesNotMoveWithoutAdvance() {
        val clock: Clock = FakeClock(7L, 9L)
        assertEquals(7L, clock.monotonicNanos())
        assertEquals(9L, clock.wallMillis())
    }

    @Test
    fun wallJumpLeavesMonotonicAlone() {
        val clock = FakeClock(monotonicNanos = 100L, wallMillis = 1_000L)
        clock.jumpWallMillis(-500)
        assertEquals(100L, clock.monotonicNanos())
        assertEquals(500L, clock.wallMillis())
    }

    @Test
    fun monotonicCannotGoBack() {
        assertThrows(IllegalArgumentException::class.java) { FakeClock().advanceMillis(-1) }
    }
}
