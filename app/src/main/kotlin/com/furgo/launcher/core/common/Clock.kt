package com.furgo.launcher.core.common

/** One source of time. [monotonicNanos] only moves forward and has an arbitrary origin; [wallMillis] is epoch time and can jump. */
interface Clock {
    fun monotonicNanos(): Long

    fun wallMillis(): Long
}
