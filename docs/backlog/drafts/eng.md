# Draft backlog: engineering enablement (ENG)

Draft issues for `docs/specs/engineering-enablement.md`, `docs/specs/engineering-enablement-performance.md` and `docs/specs/engineering-enablement-distribution.md`. Format per `docs/workflow/issue-schema.md`, except `id` is `D-ENG-NN` and `depends_on` lists draft ids; synthesis converts both.

Rules applied to every issue below:

- Every issue implicitly depends on the bootstrap issue (#1, T-001 in sibling drafts; `implementation-workflow.md` section 14). Issues marked `overnight: true` assume bootstrap provides JUnit, Robolectric and AndroidX instrumentation tests under an accepted ADR. If it does not, synthesis must set them to `false`.
- Harness code lives in the modules named by the vehicle module ADR (D-VEH-01: `vehicle-obd`, `vehicle-hu`, with test fixtures) and in debug or test source sets of `app`. Verify paths follow the sibling drafts; synthesis updates them if D-VEH-01 names other modules.
- Instrumented verify commands need a running emulator on the overnight machine (API 29 profile from D-ENG-02). Preflight must confirm one is available.
- Nothing here edits `.github/`, `scripts/`, `docs/workflow/` or signing files, except D-ENG-28, which is needs-human for that reason. Where CI wiring is needed, the issue produces a command and the Notes say a human adds it to `ci.yml`.

Withdrawn during drafting because a sibling draft already covers the work (ids not reused):

| Withdrawn | Covered by | Note |
|---|---|---|
| D-ENG-22 Recommend frame check | D-CORE-28 | Add to D-CORE-28: refuse while moving (REQ-CORE-089) and "not available" below API 24 (REQ-ENG-033). |
| D-ENG-25 Distribution decision | D-SYS-28 | Use the options table in `engineering-enablement-distribution.md` as input. |
| D-ENG-26 No Play Services check | D-SYS-32 | REQ-SYS-200. |
| D-ENG-27 Upgrade keeps state | REQ-SYS-213 owner (SYS drafts) | Can use the D-ENG-06 commands. |
| D-ENG-31 Theme and shortcut samples | D-PLUG-23 | REQ-PLUG-100, REQ-PLUG-161. |

## D-ENG-01 Decide the JVM screenshot-test library

```agent-meta
id: D-ENG-01
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-005]
depends_on: [D-CORE-01]
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - ls docs/specs/adr/ | grep -qi screenshot
```

## Goal
Pick the library that renders launcher screens on the JVM for screenshot tests, so visual regressions at head-unit resolutions are caught without an emulator.

## Acceptance criteria
- [ ] An ADR in `docs/specs/adr/` compares the JVM screenshot options named in `ci-cd.md` (Paparazzi style and Roborazzi style) against the chosen UI toolkit and records the decision (REQ-ENG-005).
- [ ] The ADR states whether the library can render at arbitrary pixel size and density, as needed by the emulator profiles (REQ-ENG-005).

## Out of scope
Writing screenshot tests (D-ENG-03). Choosing the UI toolkit (D-CORE-01).

## Notes
needs-human: new dependency, needs an accepted ADR (architect proposes, human accepts). Depends on the UI toolkit decision because library support differs by toolkit.

## D-ENG-02 Add head-unit emulator profile definitions and an AVD creation script

```agent-meta
id: D-ENG-02
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-001, REQ-ENG-002, REQ-ENG-003, REQ-ENG-004, REQ-ENG-016]
depends_on: []
area: infra
size: S
risk: low
overnight: true
files_hint:
  - tools/avd/**
verify:
  - tools/avd/hu-avd.sh check
  - tools/avd/hu-avd.sh create --dry-run hu-1024x600-a
```

## Goal
Every developer, CI runner and overnight agent can create the same head-unit-shaped emulators from checked-in definitions.

## Acceptance criteria
- [ ] Profile definition files exist for 1024x600, 1280x720 and 1920x720 landscape, each at two densities, at API 29 (REQ-ENG-001, REQ-ENG-002).
- [ ] Profiles exist for 800x480 and 1280x480 (REQ-ENG-004).
- [ ] A 1 GB RAM variant of the 1024x600 profile exists and its definition carries a `functional-only` flag (REQ-ENG-003).
- [ ] Every density has a `provenance` field set to `hypothesis` (REQ-ENG-002).
- [ ] `hu-avd.sh check` exits non-zero when any definition lacks resolution, density, provenance, RAM, API level or system image, and zero on the committed files (REQ-ENG-001, REQ-ENG-016).
- [ ] `hu-avd.sh create --dry-run <profile>` prints the exact `avdmanager` and config commands it would run (REQ-ENG-001).
- [ ] A README in `tools/avd/` states how to verify a created AVD with `adb shell wm size` and `adb shell wm density` (REQ-ENG-001).

## Out of scope
Profiles for the minimum SDK level (added once the architect sets it). CI wiring. Real density values.

## Notes
Density values are hypotheses (platform 9.7). Placed under `tools/` because `scripts/` is a protected path. D-CORE-38 should use these profiles instead of defining its own.

## D-ENG-03 Run screenshot tests at every head-unit profile in day and night themes

```agent-meta
id: D-ENG-03
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-005]
depends_on: [D-ENG-01, D-ENG-02, D-CORE-30]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/**/screenshot/**
  - app/src/test/snapshots/**
  - gradle/libs.versions.toml
  - app/build.gradle*
verify:
  - ./gradlew :app:testDebugUnitTest
```

## Goal
Any unapproved visual change to home, drawer or settings fails the build at every head-unit resolution and density, in day and night themes.

## Acceptance criteria
- [ ] A shared test rule renders a screen at each profile from `tools/avd/` (resolution and density read from the definitions) in day and night themes (REQ-ENG-005).
- [ ] Golden images for the home screen are committed (REQ-ENG-005).
- [ ] Changing one token colour makes the screenshot verification fail and writes a diff image; re-recording makes it pass (REQ-ENG-005).
- [ ] The verification runs as part of the unit-test task, with no emulator (REQ-ENG-005).

## Out of scope
Widget state screens (added by their own feature issues using this rule). Layout-size checks (D-ENG-04).

## Notes
needs-human until the D-ENG-01 ADR is accepted (new dependency). Flip to `overnight: true` once accepted.

## D-ENG-04 Check touch-target and label sizes in screenshot tests

```agent-meta
id: D-ENG-04
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-006]
depends_on: [D-ENG-03]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - app/src/test/**/screenshot/**
verify:
  - ./gradlew :app:testDebugUnitTest
```

## Goal
A screen with a touch target or primary label too small to hit or read at a glance fails the build at every profile.

## Acceptance criteria
- [ ] The check reads the minimum target size, spacing and text size per role (primary 32 sp on driving-reachable screens, any text 24 sp) from one constant documented as following NFR-UX-003 and NFR-UX-004 (REQ-ENG-006).
- [ ] A fixture screen with a target 8 dp below the minimum fails and names the element (REQ-ENG-006).
- [ ] All shipped screens pass (REQ-ENG-006).

## Out of scope
Resolving the 48 dp versus 76 dp contradiction (architect and designer).

## Notes
Becomes overnight-eligible once D-ENG-01 is accepted and D-ENG-03 is merged.

## D-ENG-05 Add key-event injection helpers and a test key recorder

```agent-meta
id: D-ENG-05
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-007, REQ-ENG-016]
depends_on: [D-ENG-02]
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/src/androidTest/**/keys/**
  - app/src/debug/**/keys/**
  - tools/keys/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
  - tools/keys/inject-check.sh
```

## Goal
Tests and testers can send media, volume and HOME keys as short and long presses and prove the effect, on any emulator profile.

## Acceptance criteria
- [ ] An instrumented helper injects KEYCODE_MEDIA_NEXT, KEYCODE_MEDIA_PREVIOUS, KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_VOLUME_UP and KEYCODE_VOLUME_DOWN as short and long presses, and KEYCODE_HOME (REQ-ENG-007).
- [ ] A key-recorder activity exists only in the debug or test source set and records code, action and long-press flag (REQ-ENG-007).
- [ ] An instrumented test injects every media and volume key in both styles and asserts the recorder saw each (REQ-ENG-007).
- [ ] Injecting HOME while the recorder is in front resumes the default home activity (checked through the activity manager, not the recorder) (REQ-ENG-007).
- [ ] `tools/keys/inject-check.sh` does the same through `adb shell input keyevent`, exits non-zero on any mismatch and non-zero when no device is attached (REQ-ENG-007, REQ-ENG-016).

## Out of scope
Launcher key mapping (D-VEH-43, D-VEH-44). Vendor broadcasts (D-VEH-40 fake adapter).

## Notes
Proves only the standard Android key path (canbus F10). That HOME never reaches app key callbacks is a hypothesis; the test asserts the effect so it holds either way.

## D-ENG-06 Add reusable wake-scenario commands

```agent-meta
id: D-ENG-06
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-008, REQ-ENG-016]
depends_on: [D-ENG-02]
area: system
size: M
risk: med
overnight: true
files_hint:
  - tools/wake/**
verify:
  - tools/wake/scenario.sh self-test
  - tools/wake/scenario.sh screen-cycle --home-package auto
  - tools/wake/scenario.sh process-death --home-package auto
```

## Goal
Every feature test that must survive an ignition cycle drives the same, reliable approximation of the three wake outcomes instead of scripting its own.

## Acceptance criteria
- [ ] `screen-cycle` turns the screen off and on and checks the home process ID is unchanged and the home activity is resumed (REQ-ENG-008).
- [ ] `process-death` starts another app, kills the home process, sends HOME, and checks a new process ID and the home activity resumed (REQ-ENG-008).
- [ ] `reboot` reboots a local emulator, waits for boot, and checks the home activity resumed; documented as local-only (REQ-ENG-008).
- [ ] Each command accepts an optional instrumented assertion (test class or runner argument) to run afterwards and fails if it fails (REQ-ENG-008).
- [ ] `--home-package auto` resolves the current default home, so the commands are verified against the emulator's stock launcher before this project's home exists (REQ-ENG-008).
- [ ] Each command prints pass or fail and exits non-zero on failure or when no device is attached; `self-test` checks argument parsing and output parsing without a device (REQ-ENG-016).

## Out of scope
Layout persistence assertions (D-SYS-33, REQ-SYS-002). Real MCU sleep.

## Notes
D-SYS-33 and D-VEH-12 should call these commands; synthesis to link.

## D-ENG-07 Play vehicle-event timelines on debug builds

```agent-meta
id: D-ENG-07
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-009, REQ-ENG-014]
depends_on: [D-VEH-40, D-ENG-12]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - vehicle-hu/src/testFixtures/**/timeline/**
  - vehicle-hu/src/test/**/timeline/**
  - app/src/debug/**/timeline/**
  - tools/timeline/**
verify:
  - ./gradlew :vehicle-hu:testDebugUnitTest --tests '*Timeline*'
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
A tester or designer can trigger ignition, reverse, illumination, speed and wheel-key events on an emulator and watch the launcher react, without a car.

## Acceptance criteria
- [ ] A timeline file format (time offset, event, value) is documented and parsed with unit tests (REQ-ENG-009).
- [ ] A documented command plays a timeline through the fake head-unit adapter on a debug build (REQ-ENG-009).
- [ ] A timeline turning reverse on and off produces the launcher's reverse behaviour at the scripted times in an instrumented test (REQ-ENG-009).
- [ ] The command has no effect on a release build, and the release check from D-ENG-12 passes (REQ-ENG-014).

## Out of scope
Vendor broadcast emulation (deferred in the spec).

## Notes
needs-human: the adapter interface (D-VEH-40) depends on the vehicle module ADR (D-VEH-01), not yet accepted. A debug-only input path into the launcher also needs a security-reviewer look.

## D-ENG-08 Expose the fake ELM327 over TCP

```agent-meta
id: D-ENG-08
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-010]
depends_on: [D-VEH-25]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**/tcp/**
  - vehicle-obd/src/test/**/tcp/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*Elm327Tcp*'
```

## Goal
An OBD provider on an emulator can connect to the simulated adapter the way it would connect to a Wi-Fi adapter, so the adapter-to-widget path runs with no hardware.

## Acceptance criteria
- [ ] The fake ELM327 can listen on a configurable host and port and serves one client at a time (REQ-ENG-010).
- [ ] A JVM test connects over a socket, sends `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0` and `0105`, and receives prompt-terminated responses identical to the in-process fake (REQ-ENG-010).
- [ ] Closing the listener closes the client socket so the provider sees a disconnect (REQ-ENG-010).
- [ ] A README states the `adb reverse` or emulator host address needed to reach it from an emulator (REQ-ENG-010).

## Out of scope
The fake's protocol behaviour and defect profiles (D-VEH-25). End-to-end widget test (D-ENG-30).

## Notes
Lives in the same test-fixtures source set as D-VEH-25, so it never ships (REQ-ENG-014).

## D-ENG-09 Audit simulator requests against the read-only allow-list

```agent-meta
id: D-ENG-09
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-011]
depends_on: [D-VEH-25]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**/audit/**
  - vehicle-obd/src/test/**/audit/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ReadOnlyAudit*'
```

## Goal
No test run can pass while the OBD provider sends a request that could clear codes or change vehicle state.

## Acceptance criteria
- [ ] The fake ELM327 logs every request it receives (REQ-ENG-011).
- [ ] A test rule fails the test when any logged request falls outside services 01, 02, 03, 07, 09, 0A, profile-declared service 22 identifiers, or the fixed AT command set, and names the request (REQ-ENG-011).
- [ ] A test that sends `04` fails with the request in the message; a test sending only allowed requests passes (REQ-ENG-011).
- [ ] The rule is applied to every OBD provider test class by default (REQ-ENG-011).

## Out of scope
Enforcement inside the provider itself (D-VEH-26). This is the independent test-side check.

## Notes
None.

## D-ENG-10 Build the shared fault-injection test plugin

```agent-meta
id: D-ENG-10
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-012]
depends_on: [D-PLUG-01, D-PLUG-21]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - test-plugins/fault-injection/**
  - app/src/androidTest/**/fault/**
verify:
  - ./gradlew :test-plugins:fault-injection:assembleDebug
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
One misbehaving plugin, configured per test, proves home stays up and fast whatever a plugin does.

## Acceptance criteria
- [ ] Modes: crash on bind, no answer past the deadline, death mid-stream, sample flood, oversized batch, out-of-range values, over-long strings, AppWidget views that throw on apply (REQ-ENG-012).
- [ ] One instrumented test per mode on the API 29 emulator asserts: home first frame not delayed beyond the NFR-PERF-007 deadline, launcher PID unchanged, affected tile in error or stale state, a neighbouring tile still updating (REQ-ENG-012).
- [ ] The mode is selected by the test, not by editing the plugin (REQ-ENG-012).

## Out of scope
Quarantine policy and user messages (D-PLUG-11).

## Notes
needs-human: requires ADR-0001 accepted (D-PLUG-01) and the IPC contract (D-PLUG-21). A new Gradle module also needs the architect's module layout.

## D-ENG-11 Require a provenance header on every fixture

```agent-meta
id: D-ENG-11
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-013]
depends_on: []
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/provenance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FixtureProvenance*'
```

## Goal
Nobody can mistake a hand-written or emulator-captured fixture for evidence from a real unit.

## Acceptance criteria
- [ ] A test scans every file under any `fixtures` directory in the repository and every density in `tools/avd/`, and fails when the provenance header is missing or not `synthetic`, `captured` or `recorded` (REQ-ENG-013).
- [ ] For `captured`, the test requires emulator profile and date; for `recorded`, unit model, adapter or source, and date (REQ-ENG-013).
- [ ] The header format is documented next to the test (REQ-ENG-013).
- [ ] With no fixtures present the test passes (REQ-ENG-013).

## Out of scope
Writing fixtures.

## Notes
The header must fit the VEH recording format (D-VEH-08, REQ-VEH-016); synthesis to align. No new module.

## D-ENG-12 Keep harness code out of release builds

```agent-meta
id: D-ENG-12
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-014]
depends_on: []
area: infra
size: S
risk: med
overnight: true
files_hint:
  - app/build.gradle*
verify:
  - ./gradlew :app:checkReleaseHarnessFree
```

## Goal
No simulator, fake adapter, key recorder or fault-injection component can reach a driver's unit in a release build.

## Acceptance criteria
- [ ] A Gradle check task fails if any test-fixtures artifact or any module under `test-plugins` is on the release runtime classpath (REQ-ENG-014).
- [ ] The same task fails if the merged release manifest contains any component declared only in a debug or test source set (REQ-ENG-014).
- [ ] Adding a test-fixtures artifact as an `implementation` dependency in a test branch makes the task fail; the current build passes (REQ-ENG-014).

## Out of scope
CI wiring (human adds the task to `ci.yml`). Gating of shipped demo and simulated providers (REQ-VEH-015, REQ-PLUG-231).

## Notes
No new dependency. The task name is a proposal.

## D-ENG-13 Mark demo and simulated values on every widget

```agent-meta
id: D-ENG-13
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-015]
depends_on: [D-ENG-03, D-PLUG-34, D-VEH-20]
area: widgets
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/widget/**
  - app/src/test/**/screenshot/**
verify:
  - ./gradlew :app:testDebugUnitTest
```

## Goal
A driver can always tell a demo or simulated value from live vehicle data.

## Acceptance criteria
- [ ] Source identity (including the "simulated" mark of REQ-PLUG-231) travels from the demo, simulator or replay source to the widget model (REQ-ENG-015).
- [ ] Each vehicle and signal widget fed by the demo source shows the designer's demo marker in a screenshot test (REQ-ENG-015).
- [ ] The same widget fed by a non-demo fake source shows no marker (REQ-ENG-015).

## Out of scope
The demo source (D-VEH-10) and the simulated provider (D-PLUG-07).

## Notes
needs-human: needs the designer's marker design (design backlog) and the D-ENG-01 ADR through D-ENG-03.

## D-ENG-14 Decide the benchmark and baseline-profile dependencies

```agent-meta
id: D-ENG-14
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-020, REQ-ENG-030]
depends_on: []
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - ls docs/specs/adr/ | grep -qi benchmark
```

## Goal
Record which benchmark, baseline-profile and profile-installer libraries the project uses, so startup and frame measurements can be built.

## Acceptance criteria
- [ ] An ADR names the Macrobenchmark, Baseline Profile generator and ProfileInstaller artifacts and the module layout for them (REQ-ENG-020, REQ-ENG-030).
- [ ] The ADR records that emulator results never gate budgets (REQ-ENG-020).

## Out of scope
Writing benchmarks (D-ENG-15).

## Notes
needs-human: new dependencies need an accepted ADR. D-CORE-01 (toolkit decision by benchmark) needs this first.

## D-ENG-15 Add startup and frame-timing benchmarks

```agent-meta
id: D-ENG-15
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-020, REQ-ENG-021, REQ-ENG-022, REQ-ENG-024]
depends_on: [D-ENG-14, D-CORE-30]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - benchmark/**
  - app/build.gradle*
  - app/src/main/**/home/**
verify:
  - ./gradlew :benchmark:assemble
```

## Goal
The project can measure cold start, warm return and swipe smoothness the same way on every unit.

## Acceptance criteria
- [ ] Startup benchmarks for TTID and TTFD with compilation modes None and Partial (REQ-ENG-020).
- [ ] Warm return-to-home benchmark (REQ-ENG-020).
- [ ] Frame-timing benchmarks for home swipe and drawer scroll; the metric is chosen by API level and named in the output, with a frozen-frame count (REQ-ENG-022).
- [ ] The launcher reports fully drawn when visible tiles show cached content or placeholders (REQ-ENG-020).
- [ ] The benchmark target is non-debuggable and profileable (REQ-ENG-024).
- [ ] No budget threshold is applied to emulator output (REQ-ENG-021).

## Out of scope
Running on real units (D-ENG-23). CI wiring.

## Notes
needs-human: depends on the D-ENG-14 ADR.

## D-ENG-16 Add the adb-only measurement script

```agent-meta
id: D-ENG-16
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-023, REQ-ENG-024, REQ-ENG-025]
depends_on: [D-ENG-02]
area: infra
size: M
risk: low
overnight: true
files_hint:
  - tools/perf/**
verify:
  - tools/perf/measure.sh --self-test
  - tools/perf/measure.sh --package com.android.settings --activity .Settings --runs 3 --force-debuggable --out build/eng-perf-report.txt
```

## Goal
Startup, frame, memory and compilation facts can be measured on any unit with only adb, including units where Macrobenchmark does not run.

## Acceptance criteria
- [ ] The script runs N cold starts with `am start -S -W` and reports min, median and max TTID (REQ-ENG-023).
- [ ] It runs a scripted swipe and stores `dumpsys gfxinfo <package> framestats` percentiles and janky-frame count (REQ-ENG-023).
- [ ] It records `dumpsys meminfo`, `dumpsys package dexopt` state, real API level and RAM from `getprop` and `/proc/meminfo` (REQ-ENG-023).
- [ ] It refuses a debuggable package unless forced, and labels forced reports "not valid for budgets" (REQ-ENG-024).
- [ ] Package and activity are parameters (REQ-ENG-025).
- [ ] With no device attached it exits non-zero; `--self-test` checks report parsing against committed sample outputs captured from the emulator, each labelled `captured` (REQ-ENG-023).

## Out of scope
Interpreting results against budgets (architect).

## Notes
The second verify line targets a system app so the script can be checked before the launcher exists. The same script measures the toolkit prototypes of D-CORE-01 on a real unit.

## D-ENG-17 Fail the build when the release APK exceeds the size budget

```agent-meta
id: D-ENG-17
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-028]
depends_on: []
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/build.gradle*
verify:
  - ./gradlew :app:assembleRelease :app:checkReleaseApkSize
```

## Goal
The APK never silently grows past the size budget that keeps installs and cold starts small.

## Acceptance criteria
- [ ] A Gradle task prints the release APK size and fails when it exceeds the NFR-PERF-008 value, read from one property (REQ-ENG-028).
- [ ] A test build with a large unused asset fails the task (REQ-ENG-028).

## Out of scope
Adding the task to `ci.yml` (human; `.github/` is protected).

## Notes
Uses an unsigned release build; no signing material.

## D-ENG-18 Enable StrictMode in debug builds and test startup for violations

```agent-meta
id: D-ENG-18
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-029]
depends_on: [D-CORE-30]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/debug/**
  - app/src/androidTest/**/startup/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Any disk or network access on the main thread during startup is caught before it slows cold start on a weak unit.

## Acceptance criteria
- [ ] Debug builds enable StrictMode thread policy for disk reads, disk writes and network with a penalty visible to tests (REQ-ENG-029).
- [ ] An instrumented test launches home and fails on any violation (REQ-ENG-029).
- [ ] A deliberate main-thread file read in a test build makes the test fail (REQ-ENG-029).

## Out of scope
Release builds.

## Notes
None.

## D-ENG-19 Add misleading-unit fixtures and threshold provenance to the Recommend tests

```agent-meta
id: D-ENG-19
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-032, REQ-ENG-033, REQ-ENG-034]
depends_on: [D-CORE-26]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/shell/perf/recommend/**
  - app/src/main/**/shell/perf/recommend/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Recommend*'
```

## Goal
Recommend is proven to propose a safe level on units that misreport their RAM or Android version, and every proposal names the thresholds it used.

## Acceptance criteria
- [ ] Fixtures labelled `synthetic`: 1 GB shown as 2 GB; Android 8.1 shown as 12; low-RAM flag set; thermal status constantly `NONE`; every input unavailable (REQ-ENG-032).
- [ ] With each fixture the function never returns a level above what the frame measurement supports; with every input unavailable it returns the lowest level and "could not measure" (REQ-ENG-032).
- [ ] Fixtures "strong reported specifications, no frame measurement" and "API 23" return a level below the highest with "could not measure" (REQ-ENG-033).
- [ ] The thresholds file has version and provenance fields; a file without provenance fails to load; the result carries version and provenance (REQ-ENG-034).

## Out of scope
The decision function itself (D-CORE-26) and the frame workload (D-CORE-28).

## Notes
If D-CORE-26's rules conflict with REQ-ENG-033 or with the low-RAM cap (performance spec open question 7), the builder returns needs-human rather than choosing.

## D-ENG-20 Add performance fields to the unit check report

```agent-meta
id: D-ENG-20
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-031]
depends_on: [D-SYS-26]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/unitcheck/**
  - app/src/test/java/**/system/unitcheck/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
```

## Goal
The exported unit report tells the tester and the user the facts that explain performance: memory class, cores, CPU frequencies and thermal state.

## Acceptance criteria
- [ ] The report adds memory class, `availableProcessors()`, per-core maximum frequency or "unreadable", thermal status or "not available", and headroom on API 30+ or "not available" (REQ-ENG-031).
- [ ] Robolectric tests at API 26, 28, 29 and 30 show every field filled or its fixed text (REQ-ENG-031).
- [ ] A test with unreadable sysfs shows "unreadable" (REQ-ENG-031).

## Out of scope
Baseline Profile compilation state (D-ENG-21). Last Recommend run (D-CORE-16). The unit check model and screen (D-SYS-26, D-SYS-27).

## Notes
None.

## D-ENG-21 Package the Baseline Profile and report compilation state

```agent-meta
id: D-ENG-21
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-030, REQ-ENG-031]
depends_on: [D-ENG-14, D-ENG-15, D-ENG-20]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - app/build.gradle*
  - app/src/main/baseline-prof.txt
  - app/src/main/java/**/system/unitcheck/**
verify:
  - ./gradlew :app:assembleRelease :app:checkReleaseBaselineProfile
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
```

## Goal
Sideloaded installs get the startup gain of a compiled profile as soon as the unit allows, and the user and tester can see whether it is compiled.

## Acceptance criteria
- [ ] The release build contains a generated Baseline Profile and the profile installer (REQ-ENG-030).
- [ ] A build check fails when the profile is missing from the release APK (REQ-ENG-030).
- [ ] The unit check report shows the ProfileVerifier state on API 28+ and "unknown" below (REQ-ENG-031).

## Out of scope
Install documentation (D-ENG-35).

## Notes
needs-human: dependency ADR D-ENG-14.

## D-ENG-23 Write the head-unit performance checklist and results template

```agent-meta
id: D-ENG-23
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-026, REQ-ENG-027]
depends_on: [D-ENG-16]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - grep -q "dexopt" docs/specs/test-plans/head-unit-performance.md
```

## Goal
The user can run the real-unit measurements in one sitting and record results that the architect can trust when setting budgets and Recommend thresholds.

## Acceptance criteria
- [ ] The checklist lists every device-only item of REQ-ENG-026 with the command or steps (REQ-ENG-026).
- [ ] The results template has required columns for unit model, firmware family, real API level, real RAM, version and variant, compilation state, conditions, runs and median (REQ-ENG-027).

## Out of scope
Running it (user, on real units). Setting thresholds (D-CORE-29).

## Notes
Owner: tester (test plans), so not routed to the overnight builder. Results need a real head unit. Feeds D-CORE-29 and D-VEH-39.

## D-ENG-24 Decide the project licence, SDK licence and monetization model

```agent-meta
id: D-ENG-24
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-044, REQ-ENG-045, REQ-ENG-046, REQ-ENG-047, REQ-ENG-048]
depends_on: []
area: infra
size: S
risk: high
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - ls docs/specs/adr/ | grep -qi licen
```

## Goal
The owner chooses how the launcher and its SDK are licensed and whether anything is paid, knowing the consequences recorded in the spec.

## Acceptance criteria
- [ ] An ADR records the project licence, the SDK licence and the monetization option from the spec tables (REQ-ENG-048).
- [ ] The ADR states whether REQ-ENG-044 to REQ-ENG-047 apply (paid or unlockable option chosen) (REQ-ENG-044).
- [ ] The ADR lists the dependency-licence allow-list that follows from the choice (REQ-ENG-048).

## Out of scope
Implementing any licence check.

## Notes
needs-human: product and legal decision. Record the outcome in PLAN.md Decisions.

## D-ENG-28 Add the tag-triggered signed release with checksum and fingerprint

```agent-meta
id: D-ENG-28
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-041]
depends_on: [D-SYS-28]
area: infra
size: M
risk: high
overnight: false
files_hint:
  - .github/workflows/release.yml
verify:
  - test -f .github/workflows/release.yml
```

## Goal
Installers can verify that a sideloaded APK is the genuine release.

## Acceptance criteria
- [ ] A tag `vMAJOR.MINOR.PATCH` builds a signed release APK in CI and attaches it with its SHA-256 checksum and certificate fingerprint (REQ-ENG-041).
- [ ] Signing secrets are used only in this workflow and never on pull requests (REQ-ENG-041).
- [ ] `apksigner verify --print-certs` on the attached APK prints the documented fingerprint (REQ-ENG-041).

## Out of scope
Store uploads. The in-app update check (D-SYS-30).

## Notes
needs-human: `.github/` and signing material are protected paths; a human writes or merges this.

## D-ENG-29 Report dependency licences and enforce the allow-list

```agent-meta
id: D-ENG-29
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-048]
depends_on: [D-ENG-24]
area: infra
size: S
risk: med
overnight: false
files_hint:
  - app/build.gradle*
  - gradle/libs.versions.toml
verify:
  - ./gradlew :app:checkDependencyLicenses
```

## Goal
The project never ships a dependency whose licence conflicts with its own.

## Acceptance criteria
- [ ] A generated report lists every release runtime dependency with its SPDX identifier (REQ-ENG-048).
- [ ] The check fails on an unknown licence or one outside the D-ENG-24 allow-list (REQ-ENG-048).

## Out of scope
Code review for copied code (reviewer).

## Notes
needs-human: the licence-report tool is a new dependency needing an ADR, and the allow-list needs D-ENG-24.

## D-ENG-30 Feed the data-provider sample from the simulator and test it end to end

```agent-meta
id: D-ENG-30
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-051]
depends_on: [D-PLUG-23, D-ENG-08, D-ENG-13]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - samples/data-provider/**
  - app/src/androidTest/**/plugins/**
verify:
  - ./gradlew assembleDebug
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
A plugin author gets a working data provider to copy, and the launcher's data path is tested end to end without hardware.

## Acceptance criteria
- [ ] The data-provider sample publishes signals from a replay fixture or the fake ELM327 over TCP (REQ-ENG-051).
- [ ] Installed and granted on the emulator, it feeds a launcher signal widget that shows `live` values with the demo marker (REQ-ENG-051).
- [ ] A test app that is not the launcher cannot bind to it (REQ-ENG-051).
- [ ] Stopping its fixture shows its reason text in the widget (REQ-ENG-051).

## Out of scope
A real OBD provider (VEH). Other sample types (D-PLUG-23).

## Notes
needs-human: requires ADR-0001 accepted (through D-PLUG-23) and the designer's demo marker (through D-ENG-13).

## D-ENG-32 Build samples from the published SDK artifact

```agent-meta
id: D-ENG-32
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-052]
depends_on: [D-PLUG-23]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - plugin-sdk/build.gradle*
  - samples/settings.gradle*
  - samples/build.gradle*
verify:
  - ./gradlew :plugin-sdk:publishToMavenLocal
  - ./gradlew -p samples assembleDebug
```

## Goal
Packaging mistakes in the SDK are caught before a plugin author hits them.

## Acceptance criteria
- [ ] The SDK publishes to a local Maven repository (REQ-ENG-052).
- [ ] Samples are a separate Gradle build that depends on the published coordinates only (REQ-ENG-052).
- [ ] Removing a public class from the published artifact breaks the sample build (REQ-ENG-052).

## Out of scope
Publishing to a public repository.

## Notes
needs-human: depends on the SDK module layout (D-PLUG-01) and moves samples out of the main build that D-PLUG-23 sets up; owners must agree (distribution spec open question 5). Module name follows D-PLUG-31 (`plugin-sdk`).

## D-ENG-33 Test plugin discovery, grant and removal end to end on the emulator

```agent-meta
id: D-ENG-33
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-053]
depends_on: [D-PLUG-23, D-PLUG-20, D-PLUG-35]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/**/plugins/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Installing, enabling, disabling and removing a plugin never needs a launcher restart.

## Acceptance criteria
- [ ] With the launcher running, installing each sample makes it appear without a restart (REQ-ENG-053).
- [ ] The grant prompt appears and granting applies the sample's data or theme (REQ-ENG-053).
- [ ] Disable and uninstall work without a restart; the launcher process ID is unchanged throughout (REQ-ENG-053).

## Out of scope
Quarantine behaviour (D-ENG-10, D-PLUG-11).

## Notes
needs-human: ADR-0001 (through D-PLUG-23).

## D-ENG-34 Fail CI on incompatible SDK API or IPC changes

```agent-meta
id: D-ENG-34
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-054]
depends_on: [D-ENG-32, D-PLUG-21]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
verify:
  - ./gradlew :plugin-sdk:apiCheck
```

## Goal
A plugin that works today keeps working after an SDK minor release.

## Acceptance criteria
- [ ] A committed API dump of the SDK's public surface; removing or changing a public signature fails the check (REQ-ENG-054).
- [ ] A test pins every IPC transaction code and parcelable field; renumbering or removing one fails (REQ-ENG-054).
- [ ] Adding a method passes (REQ-ENG-054).

## Out of scope
Version bump automation. Run-time protocol version check (D-PLUG-10).

## Notes
needs-human: the API-dump tool is a new dependency needing an ADR; the IPC contract depends on ADR-0001. The task name is a proposal.

## D-ENG-35 Document sideload install steps and record sample runs on the reference unit

```agent-meta
id: D-ENG-35
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-043, REQ-ENG-055, REQ-ENG-056]
depends_on: [D-SYS-28, D-ENG-21, D-ENG-33]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - docs/install.md
  - docs/specs/test-plans/**
verify:
  - grep -q "bg-dexopt" docs/install.md
```

## Goal
Installers know how to make a sideloaded launcher fast and how to enable notification access on Android 13, and each release's samples are checked on a real unit.

## Acceptance criteria
- [ ] `docs/install.md` contains `cmd package compile -r bg-dexopt` and the Android 13 "Allow restricted settings" step (REQ-ENG-043).
- [ ] The head-unit checklist has one row per sample per release with unit model and pass or fail (REQ-ENG-056).
- [ ] A previous-SDK compatibility job is specified for the human to add to CI after the second SDK release (REQ-ENG-055).

## Out of scope
Writing the CI job (protected path).

## Notes
Owners: documenter (`docs/install.md`), tester (checklist). needs-human: device run on the reference unit and CI wiring. Synthesis may split this into a documenter issue and a tester issue.
