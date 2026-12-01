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
}
