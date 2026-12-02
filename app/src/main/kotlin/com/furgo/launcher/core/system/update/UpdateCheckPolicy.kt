package com.furgo.launcher.core.system.update

import com.furgo.launcher.core.common.Clock
import com.furgo.launcher.core.driving.state.DrivingState
import com.furgo.launcher.core.system.start.StartPath

/** Link kind as the platform layer reports it. Anything not known to be unmetered blocks a check. */
enum class UpdateNetwork { UNMETERED, METERED, NONE, UNKNOWN }

/** Why a check may or may not run now (REQ-SYS-210). The UI maps each value to a plain sentence. */
enum class UpdateCheckReason {
    ALLOWED,
    DISABLED,
    ALREADY_CHECKED_THIS_START,
    NOT_PARKED,
    NETWORK_METERED,
    NETWORK_UNAVAILABLE,
    CLOCK_WENT_BACKWARDS,
    CLOCK_JUMPED_FORWARD,
    TOO_SOON,
    BACKING_OFF,
}

data class UpdateCheckDecision(val reason: UpdateCheckReason) {
    val allowed: Boolean get() = reason == UpdateCheckReason.ALLOWED
}

/** Every default is a proposal, not a measured value. */
data class UpdateCheckConfig(
    /** Least time between two successful checks. */
    val minIntervalMillis: Long = DAY_MILLIS,
    /** Wait after the first failure; it doubles per further failure. */
    val backoffBaseMillis: Long = 15 * MINUTE_MILLIS,
    /** The backoff never exceeds this. */
    val backoffCapMillis: Long = 6 * HOUR_MILLIS,
    /** A wall clock this far past the last stamp is not trusted. */
    val maxPlausibleGapMillis: Long = 400 * DAY_MILLIS,
) {
    init {
        require(minIntervalMillis in 0..MAX_PERIOD_MILLIS) { "interval" }
        require(backoffBaseMillis in 1..MAX_PERIOD_MILLIS) { "backoff base" }
        require(backoffCapMillis in backoffBaseMillis..MAX_PERIOD_MILLIS) { "backoff cap" }
        require(maxPlausibleGapMillis in 1..MAX_PERIOD_MILLIS) { "plausible gap" }
        require(maxPlausibleGapMillis >= minIntervalMillis) { "plausible gap below interval" }
    }

    /** Wait after [failures] consecutive failures: base * 2^(failures-1), at most the cap. */
    fun backoffMillis(failures: Int): Long {
        if (failures <= 0) return 0L
        val shift = minOf(failures - 1, UpdateCheckRecord.MAX_FAILURES)
        val factor = 1L shl shift
        return if (backoffBaseMillis > backoffCapMillis / factor) backoffCapMillis else backoffBaseMillis * factor
    }

    companion object {
        const val MINUTE_MILLIS = 60_000L
        const val HOUR_MILLIS = 60 * MINUTE_MILLIS
        const val DAY_MILLIS = 24 * HOUR_MILLIS
        const val MAX_PERIOD_MILLIS = 1000 * DAY_MILLIS
    }
}

/** What the caller knows at the moment it wants to check. */
data class UpdateCheckRequest(
    val userEnabled: Boolean,
    val startPath: StartPath,
    /** True when a check already ran for this start path (REQ-SYS-210: at most one). */
    val checkedThisStart: Boolean,
    val driving: DrivingState,
    val network: UpdateNetwork,
    val record: UpdateCheckRecord,
)

/**
 * Pure decision: may an update check run now (REQ-SYS-210, REQ-SYS-220)?
 *
 * Fail closed. Rules apply in the order of [UpdateCheckReason]: a disabled feature answers DISABLED
 * before anything else is looked at. Only PARKED allows a check; UNKNOWN and STOPPED count as moving.
 * A wall clock behind a stored stamp, or more than the plausible gap ahead of it, allows nothing.
 * It never starts a request: the caller does that after ALLOWED.
 */
class UpdateCheckPolicy(
    private val clock: Clock,
    private val config: UpdateCheckConfig = UpdateCheckConfig(),
) {
    fun decide(request: UpdateCheckRequest): UpdateCheckDecision =
        UpdateCheckDecision(reasonFor(request))

    private fun reasonFor(r: UpdateCheckRequest): UpdateCheckReason {
        if (!r.userEnabled) return UpdateCheckReason.DISABLED
        if (r.checkedThisStart) return UpdateCheckReason.ALREADY_CHECKED_THIS_START
        if (r.driving != DrivingState.PARKED) return UpdateCheckReason.NOT_PARKED
        when (r.network) {
            UpdateNetwork.UNMETERED -> Unit
            UpdateNetwork.METERED -> return UpdateCheckReason.NETWORK_METERED
            UpdateNetwork.NONE, UpdateNetwork.UNKNOWN -> return UpdateCheckReason.NETWORK_UNAVAILABLE
        }
        val now = clock.wallMillis()
        if (now <= 0) return UpdateCheckReason.CLOCK_WENT_BACKWARDS
        val success = r.record.lastSuccessWallMillis
        val failure = r.record.lastFailureWallMillis
        for (stamp in listOfNotNull(success, failure)) {
            if (now < stamp) return UpdateCheckReason.CLOCK_WENT_BACKWARDS
            if (now - stamp > config.maxPlausibleGapMillis) return UpdateCheckReason.CLOCK_JUMPED_FORWARD
        }
        if (success != null && now - success < config.minIntervalMillis) return UpdateCheckReason.TOO_SOON
        if (failure != null && now - failure < config.backoffMillis(r.record.consecutiveFailures)) {
            return UpdateCheckReason.BACKING_OFF
        }
        return UpdateCheckReason.ALLOWED
    }
}
