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

// FixtureProvenanceTest scans files outside the module; declare them as inputs so that a
// fixture-only change re-runs the unit tests instead of being served from the build cache.
tasks.withType<Test>().configureEach {
    inputs.files(
        fileTree(rootDir) {
            include(
                "**/fixtures/**", "**/Fixtures/**", "**/fixture/**", "**/Fixture/**", "**/testFixtures/**",
                "**/*.provenance", "tools/avd/**", "tools/AVD/**",
            )
            exclude(".git/**", ".gradle/**", ".claude/**", ".idea/**", ".kotlin/**", "build/**", "*/build/**", "**/node_modules/**")
        },
    ).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("fixtureProvenanceScan")
}
