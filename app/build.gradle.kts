import com.android.build.api.artifact.SingleArtifact
import org.gradle.process.CommandLineArgumentProvider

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

// The hygiene test reads what ships: each current variant's merged manifest and linked resources.
androidComponents {
    onVariants { variant ->
        val name = variant.name
        val cap = name.replaceFirstChar { it.uppercase() }
        val debuggable = android.buildTypes.getByName(checkNotNull(variant.buildType)).isDebuggable
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val resources = layout.buildDirectory.file(
            "intermediates/linked_resources_binary_format/$name/process${cap}Resources/linked-resources-binary-format-$name.ap_",
        )
        tasks.withType<Test>().configureEach {
            dependsOn("process${cap}Resources")
            inputs.file(manifest).withPropertyName("hygieneManifest$cap").withPathSensitivity(PathSensitivity.NONE)
            inputs.file(resources).withPropertyName("hygieneResources$cap").withPathSensitivity(PathSensitivity.NONE)
            jvmArgumentProviders.add(
                CommandLineArgumentProvider {
                    listOf(
                        "-Dhygiene.variant.$name=$debuggable|${manifest.get().asFile.absolutePath}|${resources.get().asFile.absolutePath}",
                    )
                },
            )
        }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("hygiene.moduleDir", projectDir.absolutePath)
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf("-Dhygiene.sdkDir=${androidComponents.sdkComponents.sdkDirectory.get().asFile.absolutePath}")
        },
    )
    // The hygiene test also scans source-set resources, so edits there must rerun it.
    inputs.files(
        fileTree(layout.projectDirectory.dir("src")) { include("*/res/xml*/**", "*/res/values*/**") },
    ).withPropertyName("hygieneSourceRes").withPathSensitivity(PathSensitivity.RELATIVE)
}
