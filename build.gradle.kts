plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
}

// BEGIN T-005 dependency denylist (ADR-0012 point 4): every subproject gets :<project>:checkDependencyDenylist, wired before its build tasks.
subprojects {
    extra["dependencyDenylistFile"] = rootProject.file("build-logic/dependency-denylist.txt")
    apply(from = rootProject.file("build-logic/dependency-denylist.gradle.kts"))
    tasks.matching { it.name == "preBuild" || it.name == "check" || it.name == "assemble" }.configureEach { dependsOn("checkDependencyDenylist") }
}
// END T-005 dependency denylist
