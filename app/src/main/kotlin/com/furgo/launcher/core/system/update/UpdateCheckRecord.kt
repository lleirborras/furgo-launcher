package com.furgo.launcher.core.system.update

/**
 * What the launcher remembers about update checks (REQ-SYS-210). Wall-clock stamps, because the record
 * must survive a reboot and the monotonic clock restarts then.
 *
 * The safe failure here is one extra check, never no check again: [UpdateCheckPolicy] ignores a stamp
 * that is too old or too far ahead, and the next real check overwrites it.
 *
 * Keep this record out of backup and export files, or validate it with [fromStored] on import
 * (ADR-0011): a foreign stamp must not delay checks.
 *
 * T-242 owns ONE persisting helper that holds the attempt contract below; no other code writes this
 * record. Attempt contract for the code that does the request: persist [afterAttemptStarted] BEFORE
 * sending, so a crash or restart loop during the fetch cannot issue one request per start. After the
 * fetch persist [afterSuccess] on success. On failure persist nothing more: the attempt stamp already
 * counts as the failure. Never call [afterFailure] after [afterAttemptStarted] for the same attempt.
 *
 * Accepted residual risk: a user with control of the wall clock (+401 days) makes every stamp stale
 * and so resets the interval once per start. That is one extra check, never a loop.
 *
 * The persisting helper is the only writer of this record. It must never put the record into a backup or
 * export file. A restored or imported record always passes [fromStored] and is never used unchecked, even
 * while the clock is unsynced (then [fromStored] can only check shape, not stamps). The helper persists a replacement from [fromStored] only after a clock-synced signal;
 * while the clock is unsynced the record already on disk is kept and nothing is rewritten, so a unit without
 * an RTC cannot wipe a valid failure count.
 *
 * A unit without an RTC whose firmware date is past [WALL_CLOCK_FLOOR_MILLIS] can see the policy report
 * CLOCK_WENT_BACKWARDS until the clock syncs, bounded by [FUTURE_TOLERANCE_MILLIS] ahead of the stamp. That is
 * accepted: skipped checks, never a loop.
 *
 * Stamps are never written while the clock is below [WALL_CLOCK_FLOOR_MILLIS]; the policy refuses to
 * decide then, so no request is sent either.
 */
data class UpdateCheckRecord(
    val lastSuccessWallMillis: Long?,
    val lastFailureWallMillis: Long?,
    val consecutiveFailures: Int,
) {
    init {
        require(lastSuccessWallMillis == null || lastSuccessWallMillis > 0) { "success stamp" }
        require(lastFailureWallMillis == null || lastFailureWallMillis > 0) { "failure stamp" }
        require(consecutiveFailures in 0..MAX_FAILURES) { "failure count" }
        require((consecutiveFailures > 0) == (lastFailureWallMillis != null)) { "failures need a stamp" }
    }

    /** A check finished well. Clears the failures. Unchanged when the clock is not plausible. */
    fun afterSuccess(nowWallMillis: Long): UpdateCheckRecord =
        if (nowWallMillis < WALL_CLOCK_FLOOR_MILLIS) this else UpdateCheckRecord(nowWallMillis, null, 0)

    /** A check failed. Unchanged when the clock is not plausible. */
    fun afterFailure(nowWallMillis: Long): UpdateCheckRecord =
        if (nowWallMillis < WALL_CLOCK_FLOOR_MILLIS) {
            this
        } else {
            UpdateCheckRecord(
                lastSuccessWallMillis,
                nowWallMillis,
                minOf(consecutiveFailures + 1, MAX_FAILURES),
            )
        }

    /**
     * Persist this before the request is sent. It counts as a failure until [afterSuccess] replaces it,
     * so the next decision is BACKING_OFF (or TOO_SOON after an earlier success).
     */
    fun afterAttemptStarted(nowWallMillis: Long): UpdateCheckRecord = afterFailure(nowWallMillis)

    /**
     * A stored record and whether it passed validation. When [valid] is false the replacement [record] is the
     * one to keep. Persist it only after a clock-synced signal (a wall clock at or above
     * [WALL_CLOCK_FLOOR_MILLIS]): on an unset clock the replacement is [NONE] and would erase real history.
     */
    data class Loaded(val record: UpdateCheckRecord, val valid: Boolean)

    companion object {
        /** Bounds the backoff exponent and rejects a corrupt counter. */
        const val MAX_FAILURES = 30

        /** 2025-01-01T00:00:00Z. A wall clock below this (epoch, firmware date) is not set. */
        const val WALL_CLOCK_FLOOR_MILLIS = 1_735_689_600_000L

        /** A stored stamp further ahead of now than this is rejected. */
        const val FUTURE_TOLERANCE_MILLIS = 24L * 60 * 60 * 1000

        val NONE = UpdateCheckRecord(null, null, 0)

        /**
         * Treats a record of unknown quality as a check that just happened: the next one waits one
         * interval. With an implausible clock there is nothing to stamp, so it returns [NONE].
         */
        fun conservative(nowWallMillis: Long): UpdateCheckRecord =
            if (nowWallMillis < WALL_CLOCK_FLOOR_MILLIS) NONE else UpdateCheckRecord(nowWallMillis, null, 0)

        /**
         * Validates stored values. The failure count must be in 0..[MAX_FAILURES] and agree with the
         * failure stamp; a stamp must be positive. When [nowWallMillis] is below
         * [WALL_CLOCK_FLOOR_MILLIS] that is all: the clock cannot judge a stamp, so the record is
         * returned as is, valid. From the floor up, a stamp must also be at least the floor and at
         * most [FUTURE_TOLERANCE_MILLIS] ahead of now. Otherwise the record is [conservative].
         */
        fun fromStored(
            lastSuccessWallMillis: Long?,
            lastFailureWallMillis: Long?,
            consecutiveFailures: Int?,
            nowWallMillis: Long,
        ): Loaded {
            val failures = consecutiveFailures ?: 0
            val synced = nowWallMillis >= WALL_CLOCK_FLOOR_MILLIS
            val ok = stampOk(lastSuccessWallMillis, nowWallMillis, synced) &&
                stampOk(lastFailureWallMillis, nowWallMillis, synced) &&
                failures in 0..MAX_FAILURES &&
                (failures > 0) == (lastFailureWallMillis != null)
            return if (ok) {
                Loaded(UpdateCheckRecord(lastSuccessWallMillis, lastFailureWallMillis, failures), true)
            } else {
                Loaded(conservative(nowWallMillis), false)
            }
        }

        private fun stampOk(stamp: Long?, now: Long, synced: Boolean): Boolean = when {
            stamp == null -> true
            stamp <= 0 -> false
            !synced -> true
            else -> stamp >= WALL_CLOCK_FLOOR_MILLIS && !(stamp > now && stamp - now > FUTURE_TOLERANCE_MILLIS)
        }
    }
}
