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

// Every variant's merged manifest is built before the hygiene test reads it.
androidComponents {
    onVariants { variant ->
        val manifestTask = "process${variant.name.replaceFirstChar { it.uppercase() }}Manifest"
        tasks.withType<Test>().configureEach { dependsOn(manifestTask) }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("hygiene.moduleDir", projectDir.absolutePath)
    // The hygiene test reads these files by path, so Gradle must see them as inputs.
    inputs.files(
        layout.buildDirectory.dir("intermediates/merged_manifests"),
        fileTree(layout.projectDirectory.dir("src")) { include("*/res/xml*/**") },
    ).withPropertyName("hygieneInputs").withPathSensitivity(PathSensitivity.RELATIVE)
}
