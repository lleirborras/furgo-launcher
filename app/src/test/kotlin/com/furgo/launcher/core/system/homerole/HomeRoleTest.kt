package com.furgo.launcher.core.system.homerole

import com.furgo.launcher.core.driving.state.DrivingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRoleTest {
    // REQ-SYS-010
    @Test fun noticeShowsWhenParkedAndNotDefault() {
        assertTrue(shouldShowHomeNotice(DefaultHomeStatus.NOT_DEFAULT, DrivingState.PARKED))
    }

    // REQ-SYS-010
    @Test fun noNoticeWhenMovingStoppedOrUnknownDriving() {
        for (d in listOf(DrivingState.MOVING, DrivingState.STOPPED, DrivingState.UNKNOWN)) {
            assertFalse("$d", shouldShowHomeNotice(DefaultHomeStatus.NOT_DEFAULT, d))
        }
    }

    // REQ-SYS-010
    @Test fun noNoticeWhenDefaultOrStatusUnknown() {
        for (d in DrivingState.values()) {
            assertFalse(shouldShowHomeNotice(DefaultHomeStatus.DEFAULT, d))
            assertFalse(shouldShowHomeNotice(DefaultHomeStatus.UNKNOWN, d))
        }
    }

    // REQ-SYS-011
    @Test fun api29AndAboveUsesRoleRequest() {
        for (api in listOf(29, 30, 34, 1000, Int.MAX_VALUE)) {
            for (r in listOf(true, false)) assertEquals(FixRoute.ROLE_REQUEST, fixRouteFor(api, r, true))
        }
    }

    // REQ-SYS-011
    @Test fun api26To28UsesSettingsWhenItResolvesElseInstructions() {
        for (api in 26..28) {
            assertEquals(FixRoute.SYSTEM_SETTINGS, fixRouteFor(api, true, true))
            assertEquals(FixRoute.INSTRUCTIONS, fixRouteFor(api, false, true))
        }
    }

    // REQ-SYS-011
    @Test fun outOfRangeLowApiGivesInstructionsWithoutCrash() {
        for (api in listOf(25, 0, -1, Int.MIN_VALUE)) {
            assertEquals(FixRoute.INSTRUCTIONS, fixRouteFor(api, true, true))
            assertEquals(FixRoute.INSTRUCTIONS, fixRouteFor(api, false, true))
        }
    }

    // REQ-SYS-010, REQ-SYS-011
    @Test fun defaultHomeKeepsRouteButShowsNoNotice() {
        assertEquals(
            HomeRoleDecision(false, FixRoute.ROLE_REQUEST),
            evaluateHomeRole(DefaultHomeStatus.DEFAULT, 29, DrivingState.PARKED, true, true),
        )
    }

    // REQ-SYS-010, REQ-SYS-011
    @Test fun decisionCombinesNoticeAndRoute() {
        assertEquals(
            HomeRoleDecision(true, FixRoute.ROLE_REQUEST),
            evaluateHomeRole(DefaultHomeStatus.NOT_DEFAULT, 29, DrivingState.PARKED, false, true),
        )
        assertEquals(
            HomeRoleDecision(false, FixRoute.SYSTEM_SETTINGS),
            evaluateHomeRole(DefaultHomeStatus.NOT_DEFAULT, 27, DrivingState.MOVING, true, true),
        )
        assertEquals(
            HomeRoleDecision(false, FixRoute.INSTRUCTIONS),
            evaluateHomeRole(DefaultHomeStatus.UNKNOWN, 26, DrivingState.PARKED, false, true),
        )
    }

    // REQ-SYS-011
    @Test fun unavailableRoleFallsBackToTheApi26To28Route() {
        for (api in listOf(29, 34, Int.MAX_VALUE)) {
            assertEquals(FixRoute.SYSTEM_SETTINGS, fixRouteFor(api, true, roleAvailable = false))
            assertEquals(FixRoute.INSTRUCTIONS, fixRouteFor(api, false, roleAvailable = false))
        }
        for (api in listOf(25, 0, Int.MIN_VALUE)) {
            assertEquals(FixRoute.INSTRUCTIONS, fixRouteFor(api, true, roleAvailable = false))
        }
        assertEquals(FixRoute.SYSTEM_SETTINGS, fixRouteFor(27, true, false))
        assertEquals(FixRoute.ROLE_REQUEST, fixRouteFor(29, false, roleAvailable = true))
    }

    // REQ-SYS-011
    @Test fun decisionUsesRoleAvailability() {
        assertEquals(
            HomeRoleDecision(true, FixRoute.SYSTEM_SETTINGS),
            evaluateHomeRole(DefaultHomeStatus.NOT_DEFAULT, 30, DrivingState.PARKED, true, roleAvailable = false),
        )
    }
}
