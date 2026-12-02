package com.furgo.launcher.core.system.update

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.driving.state.DrivingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckPolicyTest {
    private val day = UpdateCheckConfig.DAY_MILLIS
    private val now = UpdateCheckRecord.WALL_CLOCK_FLOOR_MILLIS + 1_000 * day
    private val clock = FakeClock(wallMillis = now)
    private val config = UpdateCheckConfig()
    private val policy = UpdateCheckPolicy(clock, config)

    private fun request(
        enabled: Boolean = true,
        checked: Boolean = false,
        driving: DrivingState = DrivingState.PARKED,
        network: UpdateNetwork = UpdateNetwork.UNMETERED,
        record: UpdateCheckRecord = UpdateCheckRecord.NONE,
    ) = UpdateCheckRequest(enabled, checked, driving, network, record)

    private fun reason(r: UpdateCheckRequest) = policy.decide(r).reason

    private fun assertRejected(block: () -> Any) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected rejection")
    }

    // REQ-SYS-210
    @Test fun allowedWhenEverythingHolds() {
        val d = policy.decide(request())
        assertTrue(d.allowed)
        assertEquals(UpdateCheckReason.ALLOWED, d.reason)
    }

    // REQ-SYS-210
    @Test fun disabledNeverChecksInAnyState() {
        assertEquals(UpdateCheckReason.DISABLED, reason(request(enabled = false)))
        assertEquals(
            UpdateCheckReason.DISABLED,
            reason(request(enabled = false, driving = DrivingState.MOVING, network = UpdateNetwork.METERED)),
        )
    }

    // REQ-SYS-210
    @Test fun atMostOnePerStartPath() {
        assertEquals(UpdateCheckReason.ALREADY_CHECKED_THIS_START, reason(request(checked = true)))
    }

    // REQ-SYS-210
    @Test fun onlyParkedAllows() {
        for (s in DrivingState.values()) {
            val expected = if (s == DrivingState.PARKED) UpdateCheckReason.ALLOWED else UpdateCheckReason.NOT_PARKED
            assertEquals(s.name, expected, reason(request(driving = s)))
        }
    }

    // REQ-SYS-210, REQ-SYS-220
    @Test fun onlyUnmeteredNetworkAllows() {
        assertEquals(UpdateCheckReason.NETWORK_METERED, reason(request(network = UpdateNetwork.METERED)))
        assertEquals(UpdateCheckReason.NETWORK_UNAVAILABLE, reason(request(network = UpdateNetwork.NONE)))
        assertEquals(UpdateCheckReason.NETWORK_UNAVAILABLE, reason(request(network = UpdateNetwork.UNKNOWN)))
    }

    // REQ-SYS-210
    @Test fun minimumIntervalSinceLastSuccess() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now - config.minIntervalMillis + 1)
        assertEquals(UpdateCheckReason.TOO_SOON, reason(request(record = rec)))
        clock.advanceMillis(1)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun backoffGrowsAndIsBounded() {
        assertEquals(0L, config.backoffMillis(0))
        assertEquals(config.backoffBaseMillis, config.backoffMillis(1))
        assertEquals(config.backoffBaseMillis * 2, config.backoffMillis(2))
        assertEquals(config.backoffBaseMillis * 4, config.backoffMillis(3))
        assertEquals(config.backoffCapMillis, config.backoffMillis(UpdateCheckRecord.MAX_FAILURES))
        assertEquals(config.backoffCapMillis, config.backoffMillis(Int.MAX_VALUE))
    }

    // REQ-SYS-210
    @Test fun withinBackoffAfterFailureThenAllowed() {
        val rec = UpdateCheckRecord.NONE.afterFailure(now - config.backoffBaseMillis + 1)
        assertEquals(UpdateCheckReason.BACKING_OFF, reason(request(record = rec)))
        clock.advanceMillis(1)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun secondFailureWaitsLonger() {
        val rec = UpdateCheckRecord.NONE.afterFailure(now - 1).afterFailure(now)
        assertEquals(2, rec.consecutiveFailures)
        clock.advanceMillis(config.backoffBaseMillis)
        assertEquals(UpdateCheckReason.BACKING_OFF, reason(request(record = rec)))
        clock.advanceMillis(config.backoffBaseMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun successClearsFailures() {
        val rec = UpdateCheckRecord.NONE.afterFailure(now).afterSuccess(now)
        assertEquals(0, rec.consecutiveFailures)
        assertNull(rec.lastFailureWallMillis)
    }

    // REQ-SYS-210
    @Test fun failureCountIsCapped() {
        var rec = UpdateCheckRecord.NONE
        repeat(100) { rec = rec.afterFailure(now) }
        assertEquals(UpdateCheckRecord.MAX_FAILURES, rec.consecutiveFailures)
    }

    // REQ-SYS-210
    @Test fun clockBehindSuccessStampFailsClosed() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now + 1)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun clockBehindFailureStampFailsClosed() {
        val rec = UpdateCheckRecord.NONE.afterFailure(now + 1)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun wallClockJumpedBackAfterRecordingFailsClosed() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now - 2 * day)
        clock.jumpWallMillis(-3 * day)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun rebootDoesNotChangeTheDecision() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now - 1)
        clock.reboot()
        assertEquals(UpdateCheckReason.TOO_SOON, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun validStoredRecordLoads() {
        val l = UpdateCheckRecord.fromStored(now - 5, now - 3, 2, now)
        assertTrue(l.valid)
        assertEquals(UpdateCheckRecord(now - 5, now - 3, 2), l.record)
        assertTrue(UpdateCheckRecord.fromStored(null, null, null, now).valid)
    }

    // REQ-SYS-210
    @Test fun staleOldStampIsIgnoredAndRecovers() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now - config.maxPlausibleGapMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = rec)))
        // The backoff (20 days) outlasts the plausible gap (10 days): only the stale rule allows this.
        val wide = UpdateCheckConfig(
            minIntervalMillis = day,
            backoffBaseMillis = 20 * day,
            backoffCapMillis = 30 * day,
            maxPlausibleGapMillis = 10 * day,
        )
        val p = UpdateCheckPolicy(clock, wide)
        val inside = UpdateCheckRecord.NONE.afterFailure(now - wide.maxPlausibleGapMillis)
        assertEquals(UpdateCheckReason.BACKING_OFF, p.decide(request(record = inside)).reason)
        val outside = UpdateCheckRecord.NONE.afterFailure(now - wide.maxPlausibleGapMillis - 1)
        assertEquals(UpdateCheckReason.ALLOWED, p.decide(request(record = outside)).reason)
    }

    // REQ-SYS-210
    @Test fun checksOffForFourteenMonthsThenRecovers() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now)
        clock.advanceMillis(430 * day)
        val d = policy.decide(request(record = rec))
        assertTrue(d.allowed)
        assertEquals(clock.wallMillis(), rec.afterSuccess(clock.wallMillis()).lastSuccessWallMillis)
    }

    // REQ-SYS-210
    @Test fun epochClockDecidesNothingThenCorrectedClockRecovers() {
        val rtcLess = FakeClock(wallMillis = 5L)
        val p = UpdateCheckPolicy(rtcLess, config)
        assertEquals(UpdateCheckReason.CLOCK_NOT_SET, p.decide(request()).reason)
        rtcLess.jumpWallMillis(UpdateCheckRecord.WALL_CLOCK_FLOOR_MILLIS - 6)
        assertEquals(UpdateCheckReason.CLOCK_NOT_SET, p.decide(request()).reason)
        rtcLess.jumpWallMillis(1)
        assertEquals(UpdateCheckReason.ALLOWED, p.decide(request()).reason)
    }

    // REQ-SYS-210
    @Test fun noStampIsWrittenWithImplausibleClock() {
        val rec = UpdateCheckRecord(now - 5, now - 3, 2)
        assertEquals(rec, rec.afterSuccess(0L))
        assertEquals(rec, rec.afterFailure(-5L))
        assertEquals(rec, rec.afterAttemptStarted(1_000L))
        assertEquals(UpdateCheckRecord.NONE, UpdateCheckRecord.conservative(0L))
        assertEquals(UpdateCheckRecord.NONE, UpdateCheckRecord.conservative(-1L))
    }

    // REQ-SYS-210
    @Test fun futureStampBeyondToleranceIsStaleWithinToleranceBlocks() {
        val far = UpdateCheckRecord(Long.MAX_VALUE, null, 0)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = far)))
        val twoDays = UpdateCheckRecord(now + 2 * day, null, 0)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = twoDays)))
        val oneDay = UpdateCheckRecord(now + day, null, 0)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = oneDay)))
        val oneDayFailure = UpdateCheckRecord(null, now + day, 1)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = oneDayFailure)))
    }

    // REQ-SYS-210
    @Test fun storedStampsFarAheadAreRejected() {
        for (stamp in listOf(Long.MAX_VALUE, now + 2 * day)) {
            val l = UpdateCheckRecord.fromStored(stamp, null, 0, now)
            assertFalse("$stamp", l.valid)
            assertEquals(UpdateCheckRecord.conservative(now), l.record)
            val f = UpdateCheckRecord.fromStored(null, stamp, 1, now)
            assertFalse("$stamp", f.valid)
        }
        assertTrue(UpdateCheckRecord.fromStored(now + day, null, 0, now).valid)
    }

    // REQ-SYS-210
    @Test fun unsyncedClockKeepsTheStoredRecord() {
        val stored = UpdateCheckRecord(now - 5, now - 3, 2)
        val l = UpdateCheckRecord.fromStored(stored.lastSuccessWallMillis, stored.lastFailureWallMillis, 2, 5L)
        assertTrue(l.valid)
        assertEquals(stored, l.record)
        val far = UpdateCheckRecord.fromStored(Long.MAX_VALUE, null, 0, 5L)
        assertTrue(far.valid)
        // Structure is still checked.
        assertFalse(UpdateCheckRecord.fromStored(null, null, 3, 5L).valid)
        assertFalse(UpdateCheckRecord.fromStored(-1L, null, 0, 5L).valid)
    }

    // REQ-SYS-210
    @Test fun firmwareDateClockBehindStampDoesNotBlockOrThrow() {
        val floor = UpdateCheckRecord.WALL_CLOCK_FLOOR_MILLIS
        val firmware = UpdateCheckPolicy(FakeClock(wallMillis = floor + 10), config)
        val stored = UpdateCheckRecord(now, now, 3)
        assertEquals(UpdateCheckReason.ALLOWED, firmware.decide(request(record = stored)).reason)
        val loaded = UpdateCheckRecord.fromStored(now, now, 3, floor + 10)
        assertFalse(loaded.valid)
        assertEquals(UpdateCheckRecord.conservative(floor + 10), loaded.record)
        assertEquals(UpdateCheckRecord.Loaded(stored, true), UpdateCheckRecord.fromStored(now, now, 3, floor - 1))
    }

    // REQ-SYS-210
    @Test fun invalidStoredRecordsBecomeConservativeAndRecover() {
        val floor = UpdateCheckRecord.WALL_CLOCK_FLOOR_MILLIS
        val bad = listOf(
            Triple(-5L, null, 0),
            Triple(0L, null, 0),
            Triple(floor - 1, null, 0),
            Triple(null, -1L, 1),
            Triple(null, null, -1),
            Triple(null, null, UpdateCheckRecord.MAX_FAILURES + 1),
            Triple(null, null, 3),
            Triple(null, now - 1, 0),
            Triple(null, now - 1, Int.MAX_VALUE),
        )
        for ((s, f, n) in bad) {
            val l = UpdateCheckRecord.fromStored(s, f, n, now)
            assertFalse("$s $f $n", l.valid)
            assertEquals(now, l.record.lastSuccessWallMillis)
            assertEquals(UpdateCheckReason.TOO_SOON, reason(request(record = l.record)))
        }
        val l = UpdateCheckRecord.fromStored(-1, null, 0, now)
        clock.advanceMillis(config.minIntervalMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = l.record)))
    }

    // REQ-SYS-210
    @Test fun invalidStoredRecordWithBadClockStaysEmpty() {
        val l = UpdateCheckRecord.fromStored(-1, null, 0, 0L)
        assertFalse(l.valid)
        assertEquals(UpdateCheckRecord.NONE, l.record)
    }

    // REQ-SYS-210
    @Test fun attemptStampBlocksTheNextDecision() {
        val first = UpdateCheckRecord.NONE.afterAttemptStarted(now)
        assertEquals(UpdateCheckReason.BACKING_OFF, reason(request(record = first)))
        val later = UpdateCheckRecord.NONE.afterSuccess(now - day).afterAttemptStarted(now)
        clock.advanceMillis(config.backoffBaseMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = later)))
        val recent = UpdateCheckRecord.NONE.afterSuccess(now).afterAttemptStarted(now)
        assertEquals(UpdateCheckReason.TOO_SOON, reason(request(record = recent)))
        assertEquals(0, recent.afterSuccess(now).consecutiveFailures)
    }

    // REQ-SYS-210
    @Test fun adjacentRulesInPrecedenceOrder() {
        val tooSoon = UpdateCheckRecord.NONE.afterSuccess(now).afterFailure(now)
        val behind = UpdateCheckRecord.NONE.afterSuccess(now + day)
        assertEquals(
            UpdateCheckReason.DISABLED,
            reason(request(enabled = false, checked = true)),
        )
        assertEquals(
            UpdateCheckReason.ALREADY_CHECKED_THIS_START,
            reason(request(checked = true, driving = DrivingState.MOVING)),
        )
        assertEquals(
            UpdateCheckReason.NOT_PARKED,
            reason(request(driving = DrivingState.UNKNOWN, network = UpdateNetwork.METERED)),
        )
        assertEquals(
            UpdateCheckReason.NETWORK_METERED,
            reason(request(network = UpdateNetwork.METERED, record = behind)),
        )
        val unset = UpdateCheckPolicy(FakeClock(wallMillis = 5L), config)
        assertEquals(
            UpdateCheckReason.NETWORK_METERED,
            unset.decide(request(network = UpdateNetwork.METERED)).reason,
        )
        assertEquals(UpdateCheckReason.CLOCK_NOT_SET, unset.decide(request(record = behind)).reason)
        val floor = UpdateCheckRecord.WALL_CLOCK_FLOOR_MILLIS
        val atFloor = UpdateCheckRecord(floor, null, 0)
        val below = UpdateCheckPolicy(FakeClock(wallMillis = floor - 1), config)
        assertEquals(UpdateCheckReason.CLOCK_NOT_SET, below.decide(request(record = atFloor)).reason)
        val at = UpdateCheckPolicy(FakeClock(wallMillis = floor), config)
        assertEquals(UpdateCheckReason.TOO_SOON, at.decide(request(record = atFloor)).reason)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request(record = behind.afterFailure(now))))
        assertEquals(UpdateCheckReason.TOO_SOON, reason(request(record = tooSoon)))
    }

    // REQ-SYS-210
    @Test fun leadingZerosAndDigitBoundary() {
        assertEquals(VersionComparison.EQUAL, compareVersions("01.2", "1.02"))
        assertEquals(VersionComparison.EQUAL, compareVersions("999999999", "999999999.0"))
        assertEquals(VersionComparison.NEWER, compareVersions("999999998", "999999999"))
        assertEquals(VersionComparison.MALFORMED, compareVersions("1", "1000000000"))
        assertEquals(VersionComparison.MALFORMED, compareVersions("1", "1".repeat(100_000)))
        assertEquals(VersionComparison.MALFORMED, compareVersions("1", ".".repeat(61)))
    }

    // REQ-SYS-210
    @Test fun configRejectsBadValues() {
        assertRejected { UpdateCheckConfig(minIntervalMillis = -1) }
        assertRejected { UpdateCheckConfig(backoffBaseMillis = 0) }
        assertRejected { UpdateCheckConfig(backoffBaseMillis = 10, backoffCapMillis = 5) }
        assertRejected { UpdateCheckConfig(maxPlausibleGapMillis = 0) }
        assertRejected { UpdateCheckConfig(minIntervalMillis = day, maxPlausibleGapMillis = day - 1) }
    }

    // REQ-SYS-210
    @Test fun recordRejectsInconsistentConstruction() {
        assertRejected { UpdateCheckRecord(null, null, 1) }
        assertRejected { UpdateCheckRecord(null, 5L, 0) }
    }

    // REQ-SYS-210
    @Test fun versionComparison() {
        assertEquals(VersionComparison.EQUAL, compareVersions("1.2.3", "1.2.3"))
        assertEquals(VersionComparison.EQUAL, compareVersions("1.2", "1.2.0"))
        assertEquals(VersionComparison.NEWER, compareVersions("1.2.3", "1.10.0"))
        assertEquals(VersionComparison.NEWER, compareVersions("1.2", "1.2.1"))
        assertEquals(VersionComparison.OLDER, compareVersions("2.0", "1.9.9"))
        assertEquals(VersionComparison.OLDER, compareVersions("1.2.1", "1.2"))
    }

    // REQ-SYS-210
    @Test fun malformedVersionsDoNotThrow() {
        val bad = listOf(
            "", ".", "1.", ".1", "1..2", "a.b", "1.2-beta", "v1.2", " 1.2", "1.2 ", "-1",
            "1.2.3.4.5.6.7", "1234567890", "1" + u(0x0663), u(0xFF11) + ".0", "1" + u(0x200B) + ".0",
        )
        for (b in bad) {
            assertEquals(b, VersionComparison.MALFORMED, compareVersions("1.0", b))
            assertEquals(b, VersionComparison.MALFORMED, compareVersions(b, "1.0"))
        }
    }
}
