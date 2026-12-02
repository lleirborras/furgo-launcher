package com.furgo.launcher.core.system.update

/**
 * What the launcher remembers about update checks (REQ-SYS-210). Wall-clock stamps, because the record
 * must survive a reboot and the monotonic clock restarts then. The policy fails closed when the wall
 * clock disagrees with a stamp.
 *
 * Build one from stored values with [fromStored]; the constructor is for already validated data.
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

    fun afterSuccess(nowWallMillis: Long): UpdateCheckRecord =
        UpdateCheckRecord(stamp(nowWallMillis), null, 0)

    fun afterFailure(nowWallMillis: Long): UpdateCheckRecord =
        UpdateCheckRecord(
            lastSuccessWallMillis,
            stamp(nowWallMillis),
            minOf(consecutiveFailures + 1, MAX_FAILURES),
        )

    /** A stored record and whether it passed validation. A rejected one is [conservative]. */
    data class Loaded(val record: UpdateCheckRecord, val valid: Boolean)

    companion object {
        /** Bounds the backoff exponent and rejects a corrupt counter. */
        const val MAX_FAILURES = 30

        val NONE = UpdateCheckRecord(null, null, 0)

        /** Treats a record of unknown quality as a check that just happened: the next one waits one interval. */
        fun conservative(nowWallMillis: Long): UpdateCheckRecord =
            UpdateCheckRecord(stamp(nowWallMillis), null, 0)

        /**
         * Validates stored values. A stamp must be positive; the failure count must be in
         * 0..[MAX_FAILURES] and agree with the failure stamp. A stamp in the future is kept: the policy
         * reads it as a clock that went backwards and checks nothing.
         */
        fun fromStored(
            lastSuccessWallMillis: Long?,
            lastFailureWallMillis: Long?,
            consecutiveFailures: Int?,
            nowWallMillis: Long,
        ): Loaded {
            val failures = consecutiveFailures ?: 0
            val ok = (lastSuccessWallMillis == null || lastSuccessWallMillis > 0) &&
                (lastFailureWallMillis == null || lastFailureWallMillis > 0) &&
                failures in 0..MAX_FAILURES &&
                (failures > 0) == (lastFailureWallMillis != null)
            return if (ok) {
                Loaded(UpdateCheckRecord(lastSuccessWallMillis, lastFailureWallMillis, failures), true)
            } else {
                Loaded(conservative(nowWallMillis), false)
            }
        }

        private fun stamp(nowWallMillis: Long): Long = maxOf(nowWallMillis, 1L)
    }
}
