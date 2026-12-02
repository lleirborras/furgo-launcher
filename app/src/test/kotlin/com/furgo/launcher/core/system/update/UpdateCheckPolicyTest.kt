package com.furgo.launcher.core.system.update

import com.furgo.launcher.core.common.FakeClock
import com.furgo.launcher.core.common.u
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.system.start.StartPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckPolicyTest {
    private val day = UpdateCheckConfig.DAY_MILLIS
    private val now = 1_000 * day
    private val clock = FakeClock(wallMillis = now)
    private val config = UpdateCheckConfig()
    private val policy = UpdateCheckPolicy(clock, config)

    private fun request(
        enabled: Boolean = true,
        checked: Boolean = false,
        driving: DrivingState = DrivingState.PARKED,
        network: UpdateNetwork = UpdateNetwork.UNMETERED,
        record: UpdateCheckRecord = UpdateCheckRecord.NONE,
        path: StartPath = StartPath.BOOT,
    ) = UpdateCheckRequest(enabled, path, checked, driving, network, record)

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
        for (path in StartPath.values()) {
            assertEquals(UpdateCheckReason.DISABLED, reason(request(enabled = false, path = path)))
        }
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
    @Test fun hugeForwardJumpFailsClosed() {
        val rec = UpdateCheckRecord.NONE.afterSuccess(now - config.maxPlausibleGapMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = rec)))
        clock.advanceMillis(1)
        assertEquals(UpdateCheckReason.CLOCK_JUMPED_FORWARD, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun hugeForwardJumpOnFailureStampFailsClosed() {
        val rec = UpdateCheckRecord.NONE.afterFailure(1L)
        assertEquals(UpdateCheckReason.CLOCK_JUMPED_FORWARD, reason(request(record = rec)))
    }

    // REQ-SYS-210
    @Test fun nonPositiveWallClockFailsClosedWithNoRecord() {
        clock.jumpWallMillis(-now)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request()))
        clock.jumpWallMillis(-5)
        assertEquals(UpdateCheckReason.CLOCK_WENT_BACKWARDS, reason(request()))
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
    @Test fun invalidStoredRecordsBecomeConservative() {
        val bad = listOf(
            Triple(-5L, null, 0),
            Triple(0L, null, 0),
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
    }

    // REQ-SYS-210
    @Test fun invalidStoredRecordRecoversAfterOneInterval() {
        val l = UpdateCheckRecord.fromStored(-1, null, 0, now)
        clock.advanceMillis(config.minIntervalMillis)
        assertEquals(UpdateCheckReason.ALLOWED, reason(request(record = l.record)))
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
