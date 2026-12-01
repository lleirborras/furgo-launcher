// Script plugin: fails the build when the built APK is larger than the budget (REQ-ENG-028, NFR-PERF-008).
// Applied by app/build.gradle.kts once per release variant. Inputs come from project.extra:
//   apkSizeBudgetFile  File     properties file with the single entry apk.maxBytes
//   apkSizeApkDir      Any      directory (or provider of one) that holds exactly one built .apk
//   apkSizeTaskName    String   name of the task to register
import java.util.zip.ZipFile

abstract class ApkSizeCheck : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apkDir: ConfigurableFileCollection

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val budgetFile: RegularFileProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val budget = readBudget(budgetFile.get().asFile)
        val dirs = apkDir.files.toList()
        if (dirs.size != 1 || !dirs[0].isDirectory) {
            throw GradleException("APK directory missing or not a single directory: $dirs; refusing to pass")
        }
        val apks = dirs[0].walkTopDown().filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }.toList()
        if (apks.size != 1) {
            throw GradleException("Expected exactly one .apk under ${dirs[0]}, found ${apks.size}: $apks (a stale file, or ABI/density splits, which are not supported); refusing to pass")
        }
        val apk = apks[0]
        // A truncated or empty file is small, not valid: it must open as a zip that has a manifest.
        try {
            ZipFile(apk).use { z ->
                if (z.getEntry("AndroidManifest.xml") == null) throw GradleException("$apk has no AndroidManifest.xml; refusing to pass")
            }
        } catch (e: java.io.IOException) {
            throw GradleException("$apk is not a readable zip: ${e.message}")
        }
        val size = apk.length()
        val line = "APK size: $size bytes (${"%.2f".format(java.util.Locale.ROOT, size / 1_000_000.0)} MB) of budget $budget bytes " +
            "(${"%.1f".format(java.util.Locale.ROOT, size * 100.0 / budget)}%) for ${apk.name}"
        report.get().asFile.apply { parentFile.mkdirs() }.writeText(line + "\n")
        logger.lifecycle(line)
        if (size > budget) {
            throw GradleException("$line: over budget by ${size - budget} bytes. Shrink the APK; the budget is in ${budgetFile.get().asFile.name} (NFR-PERF-008).")
        }
    }

    private fun readBudget(file: File): Long {
        if (!file.isFile) throw GradleException("APK size budget file not found: $file")
        val entries = file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val m = entries.singleOrNull()?.let { Regex("^apk\\.maxBytes=([0-9]{1,15})$").matchEntire(it) }
            ?: throw GradleException("Invalid budget file $file: expected exactly one entry 'apk.maxBytes=<digits>' and nothing else")
        val value = m.groupValues[1].toLong()
        if (value <= 0) throw GradleException("Invalid budget in $file: apk.maxBytes must be positive")
        return value
    }
}

// Read every extra now, at apply time: the caller overwrites them for the next variant, and a lazy read
// inside the task configuration would see the last variant's values.
val sizeTaskName = project.extra["apkSizeTaskName"] as String
val sizeApkDir = project.extra["apkSizeApkDir"]
val sizeBudgetFile = project.extra["apkSizeBudgetFile"] as File
tasks.register<ApkSizeCheck>(sizeTaskName) {
    group = "verification"
    description = "Fails when the built APK exceeds the size budget (REQ-ENG-028)."
    apkDir.from(sizeApkDir)
    budgetFile.set(sizeBudgetFile)
    report.set(layout.buildDirectory.file("reports/apk-size/$sizeTaskName.txt"))
    // Always measure and print: an up-to-date result must never stand in for the current APK.
    outputs.upToDateWhen { false }
}
