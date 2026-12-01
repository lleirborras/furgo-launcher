package com.furgo.launcher.harness

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wiring of :app:checkReleaseHarnessFree, read by Gradle from the real task graph. It runs in testDebugUnitTest as well, so that a
 * disabled, excluded or conditional check is seen by a task that still runs. Covers REQ-ENG-014.
 */
class HarnessWiringTest {
    private fun prop(name: String): String = System.getProperty(name) ?: throw AssertionError("system property $name is not set")

    // Gradle-internal class names of a plain Test task (Gradle 9.9.3): one built-in onlyIf spec and one task action. Recheck on every Gradle upgrade.
    private val EXPECTED_ONLY_IF = "org.gradle.api.internal.tasks.execution.DescribingAndSpec:org.gradle.api.internal.tasks.execution.SelfDescribingSpec"
    private val EXPECTED_ACTIONS = "org.gradle.api.internal.project.taskfactory.StandardTaskAction"
    @Test fun checkIsWiredIntoEveryReleaseBuildTask() {
        val variants = prop("harness.variants").split(',').filter { it.isNotEmpty() }
        assertTrue("no release-like variant reported by Gradle", variants.isNotEmpty())
        val wiring = File(prop("harness.wiring")).readLines().filter { it.isNotEmpty() }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val required = variants.flatMap { v -> val cap = v.replaceFirstChar { it.uppercase() }; listOf("assemble$cap", "package$cap", "bundle$cap") } + "check"
        for (t in required) assertEquals("$t must reach checkReleaseHarnessFree (dependsOn or finalizedBy)", "true", wiring["reaches.$t"])
        assertEquals("task is enabled", "true", wiring["task.enabled"])
        assertEquals("task has an onlyIf condition besides the built-in one", EXPECTED_ONLY_IF, wiring["task.onlyIf"])
        assertEquals("task actions", EXPECTED_ACTIONS, wiring["task.actions"])
        assertEquals("task class is the real Test task type", "true", wiring["task.isTest"])
        assertEquals("task class", "org.gradle.api.tasks.testing.Test_Decorated", wiring["task.class"])
        assertEquals("ignoreFailures", "false", wiring["task.ignoreFailures"])
        assertEquals("test filter includes", "com.furgo.launcher.harness.HarnessWiringTest,com.furgo.launcher.harness.ReleaseHarnessFreeTest", wiring["task.includes"])
        assertEquals("test filter excludes", "", wiring["task.excludes"])
        assertEquals("test classes directories", "true", wiring["task.testClassesDirsNonEmpty"])
        assertEquals("heap", "1g", wiring["task.maxHeap"])
        // The finalizer that proves the check ran and reads its result files.
        assertEquals("verifyHarnessResults is a finalizer of the check", "true", wiring["verify.finalizerOfCheck"])
        assertEquals("verifyHarnessResults is enabled", "true", wiring["verify.enabled"])
        assertEquals("verifyHarnessResults has no onlyIf besides the built-in one", EXPECTED_ONLY_IF, wiring["verify.onlyIf"])
        assertEquals("verifyHarnessResults class", "org.gradle.api.DefaultTask_Decorated", wiring["verify.class"])
        assertEquals("verifyHarnessResults actions", "org.gradle.api.internal.AbstractTask\$TaskActionWrapper", wiring["verify.actions"])
        assertEquals("unit-test task for the classpath", "true", wiring["unitTestTask.found"])
    }

}
