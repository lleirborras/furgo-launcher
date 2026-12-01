# Developer setup

Recorded by T-001 on 2026-11-30 (macOS, arm64). Output tails are copied from the runs.

## Pinned versions (ADR-0003 point 2, ADR-0012 point 1)

| Item | Version | Why |
|---|---|---|
| Android Gradle Plugin | 9.5.3 | latest stable in `dl.google.com/dl/android/maven2` (no alpha, beta or rc) on 2026-11-30 |
| Kotlin | 2.4.21 | latest stable `kotlin-gradle-plugin` on Maven Central on 2026-11-30 (a patch of the 2.4.x line, no rc) |
| Gradle | 9.9.3 | current release from `services.gradle.org/versions/current`; wrapper pins the distribution sha256 |
| JUnit | 4.13.2 | latest 4.x; allow-list requires >= 4.13.1 |
| JDK | 21 (Temurin) | ADR-0003 toolchain; bytecode target 17 |

AGP 9 has built-in Kotlin, so `:app` applies only `com.android.application`. The catalog also declares `org.jetbrains.kotlin.android` and the root build loads it with `apply false`; that is what makes AGP use Kotlin 2.4.21 instead of its bundled 2.2.10 (checked with `./gradlew buildEnvironment`: `kotlin-gradle-plugin:2.2.10 -> 2.4.21`).

Advisory check (ADR-0012 point 1), OSV `POST https://api.osv.dev/v1/query` on 2026-11-30: `junit:junit` 4.13.2, `org.jetbrains.kotlin:kotlin-gradle-plugin` 2.4.21 and `com.android.tools.build:gradle` 9.5.3 each returned `{}` (no known vulnerability). Transitive artifacts were not checked.

SDK: `~/Library/Android/sdk` with platforms 34, 35, 36. Put its path in `local.properties` (gitignored):

```
sdk.dir=/Users/<you>/Library/Android/sdk
```

## Commands

```
$ export JAVA_HOME=$(/usr/libexec/java_home -v 21)
/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

Wrapper, generated once from a downloaded 9.9.3 distribution (sha256 checked against `services.gradle.org`); the wrapper jar sha256 `621008af...3cdaf8` matches the published `gradle-9.9.3-wrapper.jar.sha256`:

```
$ gradle wrapper --gradle-version 9.9.3 --gradle-distribution-sha256-sum 4f2135b741f272acc88c168a52202a0a63fceee0cd61ee753da79694cd2b1e4b
BUILD SUCCESSFUL in 40s
1 actionable task: 1 executed
```

Build:

```
$ ./gradlew :app:assembleDebug
BUILD SUCCESSFUL in 55s
32 actionable tasks: 32 executed
```

Unit test (one test, `com.furgo.launcher.BootstrapTest`, 1 run, 0 failures, 0 skipped):

```
$ ./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL in 11s
23 actionable tasks: 6 executed, 1 from cache, 16 up-to-date
```

Dependency verification metadata (ADR-0012), generated against an empty `GRADLE_USER_HOME` after `clean`, with `--rerun-tasks` so that every task resolves its detached configurations. Without `--rerun-tasks` the file misses artifacts such as `aapt2`:

```
$ ./gradlew clean
$ ./gradlew --no-build-cache --rerun-tasks --write-verification-metadata sha256 :app:assembleDebug :app:testDebugUnitTest
BUILD SUCCESSFUL in 37s
39 actionable tasks: 39 executed
```

`aapt2` is published per operating system and Gradle records only the one it downloaded (`osx`). The `linux` and `windows` jars were added by hand to `gradle/verification-metadata.xml`; the linux sha256 equals the `.sha256` file published next to the jar on `dl.google.com`, the windows one was computed from the download. CI runs on Linux, so the linux entry matters.

Rerun with verification on, empty `GRADLE_USER_HOME`, after `clean`:

```
$ ./gradlew --no-build-cache :app:assembleDebug
BUILD SUCCESSFUL in 10s
$ ./gradlew --no-build-cache :app:testDebugUnitTest
BUILD SUCCESSFUL in 8s
$ ls app/build/outputs/apk/debug
app-debug.apk  913.8K
output-metadata.json  402B
```

## Manifest hygiene (T-004)

`ManifestHygieneTest` (`app/src/test/kotlin/com/furgo/launcher/hygiene/`) checks what ships, for every variant that `androidComponents.onVariants` reports:

- The merged manifest (`SingleArtifact.MERGED_MANIFEST`) is read for permissions and attributes.
- The xml resources it references are read from the variant's linked resources (`processXxxResources` output, `.ap_`) with `aapt2 dump resources` and `aapt2 dump xmltree`. Each must have exactly one configuration of type file (no alias, no qualifier variants). The decoded XML then gets the network, data-extraction and backup rule checks.
- A variant is checked as release unless its build type is debuggable. Gradle passes the flag and both paths to the test as `-Dhygiene.variant.<name>=...`, and the SDK directory as `-Dhygiene.sdkDir`.
- `aapt2` is the highest `build-tools/<version>/aapt2` under the SDK. If there is none the test fails (it does not skip), so SDK build-tools must be installed.
- A second, cheap layer scans `app/src/*/res/xml*` and `app/src/*/res/values*` (except `main/res/xml`, `test` and `androidTest`) for a file or an xml item with a referenced name.
- XML is parsed with DOCTYPE, external entities and XInclude disabled.

Planted failures live in `app/src/test/resources/hygiene/<case>/`; the `clean` case supplies the xml files that other cases do not override. Captured `aapt2` dump text is in `hygiene/aapt2/`. The `Test` tasks depend on each variant's `process<Variant>Resources` and take the manifests, linked resources and `src/*/res/xml*` and `values*` as inputs. The expected count is the number of `@Test` methods in `ManifestHygieneTest`; read it from `app/build/test-results/testDebugUnitTest/TEST-com.furgo.launcher.hygiene.ManifestHygieneTest.xml`.

```
$ ./gradlew --no-build-cache --rerun-tasks :app:testDebugUnitTest --tests '*ManifestHygiene*'
BUILD SUCCESSFUL
$ ./gradlew lint testDebugUnitTest assembleDebug
BUILD SUCCESSFUL
```

## Updating dependencies

Follow ADR-0012 point 1: check the exact version against OSV or the GitHub advisory database, then regenerate the metadata with the command above (empty `GRADLE_USER_HOME`, `clean`, `--rerun-tasks`) and keep the linux and windows `aapt2` entries in step with the AGP version. A human reviews every change to `gradle/verification-metadata.xml`.
