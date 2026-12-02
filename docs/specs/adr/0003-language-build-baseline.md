# 0003: Language, build baseline and module layout

Status: accepted by the owner 2026-11-30 (`docs/specs/decisions-needed.md` HD-02 minSdk 26, HD-03 accept this ADR). The owner confirmed applicationId `com.furgo.launcher` (HD-01) and targetSdk 35 with compileSdk 36 on 2026-11-30. Point 7 amended 2026-12-02 (issue #293); the amendment tightens the package rule, status unchanged.

Context: The bootstrap issue (T-001, `docs/workflow/implementation-workflow.md` section 14) and every draft issue assume a Gradle build with a `:app` module and `:app:testDebugUnitTest`. Overnight issues are only eligible when they run as plain JVM tests with no unsettled stack choice (`docs/workflow/issue-schema.md`). The drafts already name `:app`, `:vehicle-obd` and `plugin-sdk`. Cold start happens at most ignitions (`docs/research/performance-low-end-android.md` 3.9 item 7, `unverified`), so build choices that add startup work (reflection, annotation-processed DI graphs) carry a cost on every drive.

Decision:
1. Language: Kotlin for all new code. No Java sources except generated code.
2. Build: Gradle with Kotlin DSL, one version catalog `gradle/libs.versions.toml`, no dynamic versions. Android Gradle Plugin and Kotlin at the latest stable release on the day T-001 runs, pinned; the builder records the exact versions in `docs/dev-setup.md`. JDK 21 toolchain on build machines (preflight confirms JDK 21). Bytecode target Java 17.
2a. Network, backup and permission baseline (lettered so that existing references to points 3 to 8 stay valid):
   - `:app` and `:obd-provider` set `android:usesCleartextTraffic="false"` and a network security config with `cleartextTrafficPermitted="false"` (cleartext is allowed by default on API 26 and 27). The release config trusts system CAs only; user CAs are trusted only inside `debug-overrides`.
   - Both modules set `android:allowBackup="false"` and point `android:dataExtractionRules` and `android:fullBackupContent` to rule files. `dataExtractionRules` points to a file whose `<cloud-backup>` and `<device-transfer>` sections each contain `<exclude path="."/>` for the `root`, `file`, `database`, `sharedpref`, `external`, `device_root`, `device_file`, `device_database` and `device_sharedpref` domains. `fullBackupContent` points to a file with the same excludes. No rule file contains an `<include>`. Some OEM builds keep device-to-device transfer on even with `allowBackup="false"`, so the rule files are required on Android 12 and later, not just a precaution.
   - `RECORD_AUDIO` is not requested unless a separate accepted ADR authorises it. `SYSTEM_ALERT_WINDOW`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE*` are allowed only in `:obd-provider`, and only after ADR-0009 is accepted. The OBD provider's foreground-service start trigger is decided in ADR-0009 (T-206); this ADR does not choose it.
   - Build check: the merged-manifest test of T-004 (`docs/backlog/T-004-no-record-audio-permission.md`) is extended to read the merged manifest and the network security config and backup rule files it references, and to fail on cleartext, user CAs in the release config, enabled backup, and, in `:app`, on `SYSTEM_ALERT_WINDOW`, `RECEIVE_BOOT_COMPLETED` or any `FOREGROUND_SERVICE*` permission. T-004 carries this extension in its acceptance criteria, including the checks on the backup rule file contents. `:obd-provider` gets the same test when that module is created.
3. Application ids and SDK levels:
   - applicationId of the launcher APK (`:app`): `com.furgo.launcher`. applicationId of the OBD provider APK (`:obd-provider`): `com.furgo.launcher.obd`. These follow the owner's existing `com.furgo.nostartstop` convention (HD-01, confirmed by the owner).
   - minSdk 26 (Android 8.0) for every Android module (HD-02).
   - compileSdk 36. It is the highest platform installed per the preflight check, and current AndroidX releases may require it to compile. compileSdk does not change runtime behaviour; lint `NewApi` stays an error so newer APIs are not called below their level.
   - targetSdk 35 for `:app` and `:obd-provider`. Reason, in one line: 35 is the highest level whose new behaviours the design already handles, while 36 removes the edge-to-edge opt-out and ignores orientation and resizability limits on displays of 600dp smallest width or more, which a head-unit screen can reach, before ADR-0002 has an insets design. Chosen by the architect, confirmed by the owner 2026-11-30; raising it to 36 needs a new ADR or an amendment.
   - Head units in scope run Android 8 to 14 (the upper end is unverified; ADR-0008 scopes default-home detection to 8 to 13). Behaviours gated at 35 apply only on units running Android 15 or later, and on emulators at that level.
   - Consequences of targetSdk 35 that code and tests must respect:
     - From 31: no foreground-service start from the background except the listed exemptions (`android-platform-headunits.md` 2.3). The OBD provider must start its service from an exempt trigger; ADR-0009 must name that trigger (its open point, resolved in T-206).
     - From 33: posting any notification, including the foreground-service notification, needs the `POST_NOTIFICATIONS` runtime permission. A denied permission must not stop the service; only the notification is hidden from the shade.
     - From 34: every foreground service declares a type and the matching `FOREGROUND_SERVICE_*` permission. The OBD provider uses `connectedDevice` (`obd2.md` 3.2, REQ-VEH-119).
     - From 35: a `BOOT_COMPLETED` receiver may not start a foreground service of type `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` or `microphone`; `connectedDevice` is not on that list. The `SYSTEM_ALERT_WINDOW` exemption from the background-start limit now also needs a visible overlay window, so ADR-0009 cannot rely on the permission alone. `dataSync` foreground services are limited to 6 hours in 24, so no service of that type is used. Windows are edge-to-edge by default; the launcher applies window insets, and may use `windowOptOutEdgeToEdgeEnforcement` only as a stopgap. An app must be the top app or run a foreground service to get audio focus. The platform refuses TLS 1.0 and 1.1 only for apps targeting 35 on Android 15 or later, so units on Android 8 to 14 do not get that from the target level. Every network client in the launcher (the ADR-0014 update check included) therefore limits itself to TLS 1.2 or later in app code.
4. Release builds: R8 full mode with `proguard-android-optimize.txt` (performance 3.6 item 9, `official`), non-debuggable, `profileable` for measurement builds (REQ-ENG-024).
5. No dependency-injection framework and no annotation processing (no kapt). One hand-written object graph per process, built lazily. Reason: no reflection or generated graph initialisation on the startup path (NFR-PERF-009, performance 3.6 item 3).
6. Module layout (Gradle path, kind, contents, test task):

| Module | Kind | Contents | Unit test task |
|---|---|---|---|
| `:app` | Android application (launcher APK) | All launcher code, organised by package (below) | `:app:testDebugUnitTest`; instrumented `:app:connectedDebugAndroidTest` |
| `:plugin-sdk` | Android library, published artifact with its own semver | Plugin contracts (AIDL, parcelables), base classes, peer verification, HU adapter extension contract (ADR-0010) | `:plugin-sdk:testDebugUnitTest` |
| `:vehicle-obd` | Kotlin JVM library (no Android) | ELM327 command layer, parser, scheduler, read-only gate; fake ELM327 in `testFixtures` | `:vehicle-obd:test` |
| `:obd-provider` | Android application (OBD provider plugin APK `com.furgo.launcher.obd`, ADR-0009) | Transport, foreground service, setup screen | `:obd-provider:testDebugUnitTest` |
| `:fault-plugin` | Android application, test only, never released | Fault-injection plugin (REQ-ENG-012) | none |
| `:benchmark` | Android test module (`com.android.test`) | Macrobenchmarks and Baseline Profile generation (ADR-0016; artifacts in ADR-0012) | run on a device only |
| `samples/` | Separate Gradle build | One sample plugin per type, consuming the published `:plugin-sdk` (REQ-ENG-052) | its own `test` tasks |

7. Package rule inside `:app` (root package = applicationId, `com.furgo.launcher`). Amended 2026-12-02 (issue #293): the amendment tightens the rule, it does not loosen it, and the status stays accepted. This point is the reference for the rule; the guard test enforces it.
   - `…core.<domain>` packages, listed in `docs/specs/architecture.md` section 3, hold all decision logic. `…platform.<domain>` packages wrap framework APIs behind the interfaces in `core`. `…ui.<screen>` packages hold toolkit code once ADR-0002 is accepted.
   - Allowed in `core` main code: `java`, `javax`, `kotlin`, `kotlinx`, and `core` itself. A `javax`, `kotlin` or `kotlinx` class must come from the JDK runtime or `kotlin-stdlib`, or from a dependency jar that itself references no denied package.
   - `org.jetbrains.annotations` is allowed in compiled classes only, because the Kotlin compiler writes it there. Core sources do not import it.
   - Denied in `core`, by name and by origin: `android`, `androidx`, `dalvik`, `com.android`, `org.json`, `org.xmlpull`, `org.apache.http`, `javax.microedition` and `kotlinx.coroutines.android`; any other package not listed as allowed; and any first-party class outside `core`. First-party means every class that `:app` compiles outside `core`, whatever its package, which includes `BuildConfig` and `R`.
   - Core test classes may also use JUnit and Hamcrest. Those two are allowed in test sources only, never in main code. Core tests are otherwise held to the same rule, so no Robolectric and no mocking library in `core` tests.
   - Before this amendment the point named only `android.*` and `androidx.*` imports; the guard already enforced the wider rule above.
   - A JVM test in `:app` (`CorePackageRuleTest`) scans `core` sources and the compiled classes of every variant and fails on any violation. Mechanics and known gaps are in the KDoc of `CorePackageRule` and in `docs/dev-setup.md` "Core package import guard"; they implement this point and do not widen it.
   - Reason: this keeps the logic testable by `:app:testDebugUnitTest` without Robolectric, which is what overnight issues need, while keeping the draft verify commands unchanged.
8. Test stack: JUnit 4, kotlinx-coroutines-test, Robolectric for `platform` adapter tests, AndroidX Test for instrumented tests on the CI API 29 emulator (artifacts in ADR-0012).

Alternatives:
- Many pure Kotlin JVM modules (`:core:state`, `:core:signals`, …): enforces the Android-free rule by the compiler and builds faster incrementally, but every draft's `files_hint` and `verify` would need remapping before night one. Revisit when `:app` unit-test build time exceeds a few minutes.
- Dagger/Hilt or Koin: less wiring code, but generated or reflective graph setup at startup and a larger APK.
- Java: no benefit; the AndroidX and test stack are Kotlin-first.

Consequences:
- Easier: the drafts run as written; overnight JVM issues need only this ADR, ADR-0012 and, for state code, ADR-0011.
- Harder: the package rule of point 7 is enforced by a JVM test that scans sources and compiled classes, not by the compiler; that test has known gaps (listed in `docs/dev-setup.md`). Manual wiring must stay lazy, or startup grows.
- Needs: T-001 creates `:app` only; other modules are created by the first issue that needs them.
