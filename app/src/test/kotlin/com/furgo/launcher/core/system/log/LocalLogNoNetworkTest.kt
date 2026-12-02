package com.furgo.launcher.core.system.log

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLogNoNetworkTest {
    private val forbidden = listOf(
        "java.net", "javax.net", "java.nio.channels", "okhttp", "HttpURLConnection", "Socket", "URLConnection",
        "kotlinx.coroutines", "import android.", "import androidx.", "android.os.", "android.content.", "android.net.",
    )

    private fun sources(): List<File> {
        val dir = File(requireNotNull(System.getProperty("coreguard.moduleDir")), "src/main/kotlin/com/furgo/launcher/core/system/log")
        return dir.listFiles { f -> f.extension == "kt" }.orEmpty().sortedBy { it.name }
    }

    // REQ-SYS-052, REQ-SYS-222
    @Test fun logModuleSourceHasNoNetworkOrPlatformCode() {
        val files = sources()
        assertEquals(listOf("FreezeWatchdog.kt", "LocalLog.kt", "LogEntry.kt"), files.map { it.name })
        for (file in files) {
            val code = file.readLines().filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("/**") || it.trimStart().startsWith("//") }
            for (word in forbidden) {
                assertTrue("${file.name} mentions $word", code.none { it.contains(word) })
            }
        }
    }

    // REQ-SYS-052, REQ-SYS-222
    @Test fun logModuleImportsOnlyJavaIoKotlinAndCore() {
        for (file in sources()) {
            val imports = file.readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ") }
            assertTrue(file.name, imports.all { it.startsWith("java.io.") || it.startsWith("com.furgo.launcher.core.") })
        }
    }
}
