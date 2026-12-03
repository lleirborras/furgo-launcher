package com.furgo.launcher.platform

import android.content.ComponentCallbacks2
import com.furgo.launcher.core.system.memory.TrimLevel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tags: REQ-SYS-040. */
class TrimLevelPlatformTest {
    @Test
    fun trimLevelsEqualComponentCallbacks2() {
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE, TrimLevel.RUNNING_MODERATE)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW, TrimLevel.RUNNING_LOW)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL, TrimLevel.RUNNING_CRITICAL)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN, TrimLevel.UI_HIDDEN)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND, TrimLevel.BACKGROUND)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_MODERATE, TrimLevel.MODERATE)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_COMPLETE, TrimLevel.COMPLETE)
    }
}
