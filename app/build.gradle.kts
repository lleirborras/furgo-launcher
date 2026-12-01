plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.furgo.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.furgo.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    dependsOn("processDebugManifest", "processReleaseManifest")
    systemProperty("hygiene.moduleDir", projectDir.absolutePath)
    // The hygiene test reads these files by path, so Gradle must see them as inputs.
    inputs.files(
        layout.buildDirectory.dir("intermediates/merged_manifests"),
        layout.projectDirectory.dir("src/main/res/xml"),
    ).withPropertyName("hygieneInputs").withPathSensitivity(PathSensitivity.RELATIVE)
}
