package com.furgo.launcher.core.system.homerole

import com.furgo.launcher.core.driving.state.DrivingState

/** Whether this launcher is the current default home app. [UNKNOWN] when the platform cannot tell (REQ-SYS-010). */
enum class DefaultHomeStatus { DEFAULT, NOT_DEFAULT, UNKNOWN }

/** The fix the notice action starts (REQ-SYS-011). */
enum class FixRoute { ROLE_REQUEST, SYSTEM_SETTINGS, INSTRUCTIONS }

/** First API level with the system home-role request. */
const val HOME_ROLE_MIN_API: Int = 29

/** First API level the launcher supports; below it only written instructions are safe. */
private const val MIN_SUPPORTED_API: Int = 26

/**
 * Fix route for the reported API level (REQ-SYS-011). API 26 to 28 is a proposal until spike D-SYS-03
 * reports; only this table changes then. Levels below 26, zero or negative get instructions, never a crash.
 * [roleAvailable] is `RoleManager.isRoleAvailable` for the home role. At API 29 or above a false value
 * (a spoofed or odd level, a build without the role) takes the 26 to 28 route instead of the role request.
 */
fun fixRouteFor(apiLevel: Int, settingsActivityResolves: Boolean, roleAvailable: Boolean = true): FixRoute = when {
    apiLevel >= HOME_ROLE_MIN_API && roleAvailable -> FixRoute.ROLE_REQUEST
    apiLevel >= MIN_SUPPORTED_API ->
        if (settingsActivityResolves) FixRoute.SYSTEM_SETTINGS else FixRoute.INSTRUCTIONS
    else -> FixRoute.INSTRUCTIONS
}

/**
 * The notice shows only when the status is known to be not-default and the driving state is Parked.
 * Moving, Stopped and Unknown show none. Unknown never shows the notice, regardless of UnknownPolicy;
 * this fails closed on purpose and deliberately ignores the setting.
 */
fun shouldShowHomeNotice(status: DefaultHomeStatus, driving: DrivingState): Boolean =
    status == DefaultHomeStatus.NOT_DEFAULT && driving == DrivingState.PARKED

/**
 * Result for the settings row and the home notice. [route] is set even when no notice shows.
 * The decision is a snapshot: the caller must re-check the driving policy at tap time before starting the route.
 */
data class HomeRoleDecision(val showNotice: Boolean, val route: FixRoute)

fun evaluateHomeRole(
    status: DefaultHomeStatus,
    apiLevel: Int,
    driving: DrivingState,
    settingsActivityResolves: Boolean,
    roleAvailable: Boolean = true,
): HomeRoleDecision = HomeRoleDecision(
    showNotice = shouldShowHomeNotice(status, driving),
    route = fixRouteFor(apiLevel, settingsActivityResolves, roleAvailable),
)
