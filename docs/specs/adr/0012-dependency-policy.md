# 0012: Dependency policy and initial allow-list

Status: accepted by the owner 2026-11-30 (`docs/specs/decisions-needed.md` HD-03). The allow-list includes the test stack the overnight issues assume: JUnit 4, kotlinx-coroutines-test, Robolectric and AndroidX Test. Lists the artifacts that ADR-0016 (benchmark, draft D-ENG-14) uses and gives the driver guardrail its list (`docs/workflow/implementation-workflow.md` section 7: a new dependency without an accepted ADR goes to `needs-human`).

Context: The launcher must run without Play services and send nothing over the network by default (REQ-SYS-200, REQ-SYS-220), keep the APK small (NFR-PERF-008), and keep licences compatible with a project licence that is not chosen yet (REQ-ENG-048, decision HD-08). Agents cannot judge licences or size on their own during an unattended run.

Decision:
1. A dependency (runtime library, test library, Gradle plugin) is added only if an accepted ADR lists its `group:artifact`. The list below counts once this ADR is accepted. Version bumps of a listed artifact (Dependabot or builder) need no new ADR (the verification-metadata diff below still needs a human), but every add and every bump is checked against OSV or the GitHub advisory database for the exact version; a known vulnerability makes the issue `needs-human`. Gradle dependency verification (`gradle/verification-metadata.xml`, sha256) is enabled, and repositories are limited to `google()` and `mavenCentral()` through `dependencyResolutionManagement` with `FAIL_ON_PROJECT_REPOS`. `pluginManagement` repositories are `google()` and `mavenCentral()`, plus `gradlePluginPortal()` only if a listed plugin is not published elsewhere; each repository has content filters for the groups it serves, and plugins get the same sha256 verification. A bump regenerates the verification metadata with `./gradlew --write-verification-metadata sha256`, and CI runs the OSV check on every PR that changes `libs.versions.toml` or `verification-metadata.xml`. Any change to `gradle/verification-metadata.xml` is a `needs-human` diff, and a human reviews the first generated file. T-001 records the pinned versions in `libs.versions.toml` and runs the advisory check against them. CVE status of the listed artifacts is unverified until then.
2. Each entry records purpose, scope and licence. The builder checks the licence in the artifact's POM when adding it; a mismatch with this table stops the issue as `needs-human`.
3. Licence allow-list until HD-08 is decided: Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause for any scope; EPL-1.0 and EPL-2.0 for test scope only. GPL, LGPL, AGPL, unknown or missing licence: `needs-human`. Code is never copied from repositories without a licence or with a no-reuse licence (`canbus-and-mcu.md` F8, risk 6).
4. Denylist, any scope that reaches a runtime classpath: Google Play services (`com.google.android.gms:*`), Firebase (`com.google.firebase:*`), and any analytics, advertising, attribution or remote crash-reporting SDK (REQ-SYS-200, REQ-SYS-220). A build check enforces it (draft D-SYS-32).
5. Runtime dependencies in the launcher APK need a one-line reason why a platform API is not enough. No image-loading library (platform decoding, draft D-MEDIA-10), no DI framework (ADR-0003), no reflection-based serialization, no HTTP client library (ADR-0014 uses the platform `HttpsURLConnection`).
6. `:plugin-sdk` has no runtime dependency except the Kotlin standard library and `androidx.annotation`, so plugin authors inherit nothing else.

Initial allow-list (licences as published by the projects; verify at adoption):

| Artifact | Scope | Purpose | Licence |
|---|---|---|---|
| `org.jetbrains.kotlin:kotlin-stdlib` (>= 1.6.0) | runtime | language | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-android` | runtime | off-main-thread work, dispatchers per ADR threading model | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` and the Kotlin serialization compiler plugin | runtime, build | state and file formats (ADR-0011, ADR-0015) | Apache-2.0 |
| `androidx.core:core` | runtime | compat helpers (for example `ContextCompat`) | Apache-2.0 |
| `androidx.annotation:annotation` | runtime | nullability and thread annotations | Apache-2.0 |
| `androidx.profileinstaller:profileinstaller` | runtime | installs the Baseline Profile on sideloaded installs (REQ-ENG-030) | Apache-2.0 |
| `junit:junit` (>= 4.13.1) | test | JVM tests | EPL-1.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | test | virtual time | Apache-2.0 |
| `org.robolectric:robolectric` | test | `platform` adapter tests | MIT |
| `androidx.test:core`, `androidx.test:runner`, `androidx.test:rules`, `androidx.test.ext:junit` | test | instrumented tests | Apache-2.0 |
| `androidx.test.uiautomator:uiautomator` | test | cross-app instrumented tests (wake scenarios, HOME) | Apache-2.0 |
| `androidx.benchmark:benchmark-macro-junit4` | `:benchmark` only | startup and frame benchmarks (REQ-ENG-020) | Apache-2.0 |
| Gradle plugin `androidx.baselineprofile` | build | generates the Baseline Profile from `:benchmark` into `:app` (REQ-ENG-030) | Apache-2.0 |
| Gradle plugin `org.jetbrains.kotlinx.binary-compatibility-validator` | build, `:plugin-sdk` only | fails on incompatible public API change (REQ-ENG-054) | Apache-2.0 |

Benchmark module layout and the rule that emulator results never gate budgets: ADR-0016.

Deferred to their own ADR or entry, added when the issue that needs them starts:
- UI toolkit artifacts (ADR-0002 adds them when accepted).
- JVM screenshot library (draft D-ENG-01; Paparazzi-style or Roborazzi-style, depends on ADR-0002).
- usb-serial-for-android for USB OBD adapters (ADR-0009; MIT per `obd2.md` 3.10; Maven coordinate unverified: the library is normally published through JitPack, so before adoption pin the exact coordinate and a commit-tagged version with checksum verification, or vendor the MIT source; adding JitPack requires amending point 1 to allow it through `exclusiveContent` for that group only).
- Static analysis (ktlint or detekt) and a licence-report tool (REQ-ENG-048).

Alternatives:
- Free choice by the builder, reviewed per PR: unattended runs would add libraries no human looked at, and licence or size mistakes surface late.
- No third-party runtime library at all: hand-written JSON and async code would cost more code and bugs than the two Kotlin libraries above, and `android.util.JsonReader` or `org.json` are stubbed in plain JVM tests, forcing Robolectric into every state test.

Consequences:
- Easier: overnight issues can add only listed artifacts; the guardrail is mechanical.
- Harder: any new need stops at `needs-human` until an ADR lists it. Every add or bump changes the verification metadata, so it also stops for a human review of that diff. Kotlin serialization and coroutines add runtime size, which the APK size check (REQ-ENG-028) measures.
