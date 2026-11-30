# 0003: Language, build baseline and module layout

Status: proposed (architect, 2026-11-30). Acceptance needs the human decisions on applicationId and minSdk in `docs/specs/decisions-needed.md` (HD-01, HD-02).

Context: The bootstrap issue (T-001, `docs/workflow/implementation-workflow.md` section 14) and every draft issue assume a Gradle build with a `:app` module and `:app:testDebugUnitTest`. Overnight issues are only eligible when they run as plain JVM tests with no unsettled stack choice (`docs/workflow/issue-schema.md`). The drafts already name `:app`, `:vehicle-obd` and `plugin-sdk`. Cold start happens at most ignitions (`docs/research/performance-low-end-android.md` 3.9 item 7, `unverified`), so build choices that add startup work (reflection, annotation-processed DI graphs) carry a cost on every drive.

Decision:
1. Language: Kotlin for all new code. No Java sources except generated code.
2. Build: Gradle with Kotlin DSL, one version catalog `gradle/libs.versions.toml`, no dynamic versions. Android Gradle Plugin and Kotlin at the latest stable release on the day T-001 runs, pinned; the builder records the exact versions in `docs/dev-setup.md`. JDK 21 toolchain on build machines (preflight confirms JDK 21). Bytecode target Java 17.
3. SDK levels: minSdk 26 (proposed; human decision HD-02). compileSdk and targetSdk equal the highest stable platform installed at bootstrap (34 to 36 are installed per the preflight check); the builder records the number. Open point (added 2026-11-30, critique; resolve at acceptance in T-002): targetSdk changes runtime behaviour and is a stack decision, so the accepted ADR must state the number, not leave it to the builder, and list its consequences: from 31, no foreground-service start from the background except listed exemptions (`android-platform-headunits.md` 2.3; affects ADR-0009); from 33, the `POST_NOTIFICATIONS` runtime permission; from 34, a declared type for every foreground service (`obd2.md` 3.2).
4. Release builds: R8 full mode with `proguard-android-optimize.txt` (performance 3.6 item 9, `official`), non-debuggable, `profileable` for measurement builds (REQ-ENG-024).
5. No dependency-injection framework and no annotation processing (no kapt). One hand-written object graph per process, built lazily. Reason: no reflection or generated graph initialisation on the startup path (NFR-PERF-009, performance 3.6 item 3).
6. Module layout (Gradle path, kind, contents, test task):

| Module | Kind | Contents | Unit test task |
|---|---|---|---|
| `:app` | Android application (launcher APK) | All launcher code, organised by package (below) | `:app:testDebugUnitTest`; instrumented `:app:connectedDebugAndroidTest` |
| `:plugin-sdk` | Android library, published artifact with its own semver | Plugin contracts (AIDL, parcelables), base classes, peer verification, HU adapter extension contract (ADR-0010) | `:plugin-sdk:testDebugUnitTest` |
| `:vehicle-obd` | Kotlin JVM library (no Android) | ELM327 command layer, parser, scheduler, read-only gate; fake ELM327 in `testFixtures` | `:vehicle-obd:test` |
| `:obd-provider` | Android application (OBD provider plugin APK, ADR-0009) | Transport, foreground service, setup screen | `:obd-provider:testDebugUnitTest` |
| `:fault-plugin` | Android application, test only, never released | Fault-injection plugin (REQ-ENG-012) | none |
| `:benchmark` | Android test module (`com.android.test`) | Macrobenchmarks and Baseline Profile generation (ADR-0012) | run on a device only |
| `samples/` | Separate Gradle build | One sample plugin per type, consuming the published `:plugin-sdk` (REQ-ENG-052) | its own `test` tasks |

7. Package rule inside `:app` (root package = applicationId): `…core.<domain>` packages, listed in `docs/specs/architecture.md` section 3, contain no `android.*` or `androidx.*` imports and hold all decision logic; `…platform.<domain>` packages wrap framework APIs behind the interfaces in `core`; `…ui.<screen>` packages hold toolkit code once ADR-0002 is accepted. A JVM test in `:app` scans `core` sources and fails on an Android import. This keeps the logic testable by `:app:testDebugUnitTest` without Robolectric, which is what overnight issues need, while keeping the draft verify commands unchanged.
8. Test stack: JUnit 4, kotlinx-coroutines-test, Robolectric for `platform` adapter tests, AndroidX Test for instrumented tests on the CI API 29 emulator (artifacts in ADR-0012).

Alternatives:
- Many pure Kotlin JVM modules (`:core:state`, `:core:signals`, …): enforces the Android-free rule by the compiler and builds faster incrementally, but every draft's `files_hint` and `verify` would need remapping before night one. Revisit when `:app` unit-test build time exceeds a few minutes.
- Dagger/Hilt or Koin: less wiring code, but generated or reflective graph setup at startup and a larger APK.
- Java: no benefit; the AndroidX and test stack are Kotlin-first.

Consequences:
- Easier: the drafts run as written; overnight JVM issues need only this ADR, ADR-0012 and, for state code, ADR-0011.
- Harder: the Android-free rule in `core` is enforced by a source scan, not the compiler. Manual wiring must stay lazy, or startup grows.
- Needs: T-001 creates `:app` only; other modules are created by the first issue that needs them.
