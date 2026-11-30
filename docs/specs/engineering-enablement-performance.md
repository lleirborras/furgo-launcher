# Engineering enablement: benchmark plan, device runs and Recommend inputs

Status: draft
Catalog ref: CORE-07 (fast cold start and home return), SYS-05 and SYS-06 (performance level and Recommend: test fixtures and calibration inputs only), NFR-PERF-001 to NFR-PERF-010. Proposed new row ENG-03 (see `engineering-enablement.md`).
Hardware: real head units with adb access for every budget measurement (device class: aftermarket Android head unit; at least the weakest unit the user owns). None for the benchmark code, the CI proxies and the Recommend decision logic.
Main spec: `engineering-enablement.md` (REQ-ENG-001 to 019). Distribution and SDK samples: `engineering-enablement-distribution.md`.

## Goal

The driver feels startup at almost every ignition and feels every dropped frame while swiping home with one hand. The owner wants the launcher "super fast even on weak hardware" and a performance level with a Recommend button. Neither can be promised without numbers from real units, and the research has none. This spec defines what is measured, with which tool, on which device, and what may and may not count as evidence; the cheap guards that run in CI on every change; and the test fixtures and threshold provenance that keep the Recommend button honest on units that lie about their own specifications.

## Evidence base and what it does not establish

- `docs/research/performance-low-end-android.md` (cited as performance, section). Every finding there is `official` documentation or `web`; none is measured on a head unit (performance section 2, "Not done").
- `docs/research/_gap-check.md`: no sourced launcher RAM or startup figure on 1 to 2 GB devices; the 150 MB and 2.0 s targets have no source; NFR-PERF-004 "no frame over 16 ms" is unachievable as written; `frameOverrunMs` and FrameTimeline need Android 12+; Recommend must survive spoofed RAM and Android version.
- `docs/research/android-platform-headunits.md` (platform) items 9.x and 11.5 on reported versus real specifications.
- Ownership: the Recommend function, workload, button, setup step, jank suggestion and what each level enables belong to `shell-performance-level.md` (REQ-CORE-080 to 089) and REQ-CORE-048. The unit check belongs to REQ-SYS-230. Budget numbers belong to the architect in `non-functional.md`. This spec owns the measurement method, the device-run protocol, the CI proxies, extra diagnostic fields, and Recommend test fixtures and threshold provenance.

## Requirements

### A. Benchmark suite

- REQ-ENG-020 (MUST): A benchmark module holds Macrobenchmark tests for: cold start time to initial display and time to full display, each with no compiled profile and with the Baseline Profile (compilation modes None and Partial); warm return to home from another app; frame timing of a home page swipe and of an app drawer scroll. The launcher reports "fully drawn" when every visible tile shows cached content or its placeholder.
  - Acceptance: the benchmark module builds in CI; on any connected device the suite writes JSON with min, median and max for each startup metric and P50, P90, P95 and P99 for each frame metric.
  - Evidence: TTID and TTFD definitions, `reportFullyDrawn` (performance 3.6 item 1, `official`); `StartupTimingMetric`, `FrameTimingMetric`, `CompilationMode` (performance 3.11, `official`); NFR-PERF-001, NFR-PERF-002 and NFR-PERF-004 name these measurements. Dependency: ADR (draft D-ENG-14).
- REQ-ENG-021 (MUST): Results from emulators or CI runners never decide pass or fail for an NFR-PERF budget. CI only builds the suite and may run it as a smoke test that fails on a crash or on missing output.
  - Acceptance: no CI configuration or test compares an emulator benchmark value with a budget number; the smoke run fails when the benchmark crashes and passes otherwise.
  - Evidence: "Emulators are discouraged" (performance 3.11, `official`); `docs/workflow/ci-cd.md` "What is not in CI".
- REQ-ENG-022 (MUST): The frame metric is chosen by the device's real API level: `frameOverrunMs` and Perfetto FrameTimeline only on API 31 and later; below that, `frameDurationCpuMs`, `dumpsys gfxinfo` percentiles and janky-frame count. Every frame result names the metric it used, and percentile results are reported alongside a frozen-frame count (frames over 700 ms).
  - Acceptance: a run on the API 29 emulator reports `frameDurationCpuMs` and marks `frameOverrunMs` as not available; a run on an API 31+ emulator reports both; each report lists the frozen-frame count.
  - Evidence: `frameOverrunMs` and FrameTimeline are Android 12+ only (performance 3.11, `official`); startup and transition frames normally exceed 16 ms and frozen frames are tracked separately (performance 3.2 item 9, `official`); _gap-check contradictions "Frame budget" and "Frame and thermal measurement on target OS".
- REQ-ENG-023 (MUST): An adb-only measurement script works on any unit where Macrobenchmark cannot run. It performs repeated cold starts with `am start -S -W` and takes TTID from the reported time, runs a scripted home swipe and collects `dumpsys gfxinfo <package> framestats`, takes `dumpsys meminfo <package>` after a set idle time, reads `dumpsys package dexopt` for the launcher, and reads the real API level and RAM from `getprop` and `/proc/meminfo`. It writes one plain-text report with a fixed header.
  - Acceptance: against the API 29 emulator the script produces a report with every section filled and exits 0; with no device attached it exits non-zero with a message; the target package and activity are parameters.
  - Evidence: `am start -S -W`, `dumpsys gfxinfo`, `dumpsys meminfo`, `dumpsys package dexopt` work with adb only (performance 3.11, `official`); Macrobenchmark on battery-less units is unknown and errors on low-battery devices (performance 3.11 caveat and risk 6).
- REQ-ENG-024 (MUST): Benchmarks and the script measure a release-like build (not debuggable, profileable, R8 enabled) and record the compilation state at measurement time. The script refuses a debuggable build unless forced, and a forced report is labelled "not valid for budgets".
  - Acceptance: a report from the release-like build shows `debuggable=false` and the dexopt state; running against a debug build exits non-zero unless the force flag is given, and then the report carries the label.
  - Evidence: debug builds are not representative (performance 3.2 item 10, `official`); profileable and non-debuggable requirement (performance 3.11, `official`); sideloaded profile timing (performance 3.6 items 6 to 8).
- REQ-ENG-025 (SHOULD): The suite and the script take the target package and activity as parameters, so the toolkit prototypes for the UI toolkit decision (draft D-CORE-01) are measured with the same method on the weakest available unit before that decision is accepted.
  - Acceptance: running the script with a second package name produces a report for that package with no code change.
  - Evidence: no Views-versus-Compose comparison exists on low-end hardware; only a same-benchmark run on the weakest unit can settle it (performance 3.1 item 5, risk 1, open question 1).

### B. What must run on real units

- REQ-ENG-026 (MUST): These measurements run only on real head units, recorded per unit by the tester or the user, and nowhere else count as evidence: cold-start TTID and TTFD with and without a compiled profile; warm return to home; frame percentiles for home swipe and drawer scroll; launcher resident memory after 10 minutes idle with 6 widgets; whether the launcher process survives 30 minutes with a navigation app in front; Baseline Profile compilation state after a plain sideload install, after one day and after one week of normal use; thermal status after a long drive where the API exists; `MemoryInfo.totalMem` compared with the RAM shown in Settings; display refresh rate.
  - Acceptance: the head-unit performance checklist (tester-owned, under `docs/specs/test-plans/`) lists every item with the command or steps to run it, and each recorded run has a value or "not supported" for every item.
  - Evidence: performance open questions 1 to 9 and gaps 2, 3, 4, 7, 8 and 16; _gap-check performance entry; `non-functional.md` "Which measurements run in CI and which run on hardware only". Hardware: real head unit with adb.
- REQ-ENG-027 (MUST): Every recorded device result states the unit model, firmware family if known, real API level, real RAM, launcher version and build variant, compilation state, ambient conditions note, number of runs and the median. Budgets are compared against the median only.
  - Acceptance: the results template has these fields as required columns; a reviewer rejects a result row with any field empty.
  - Evidence: "Always focus on median values" (performance 3.11, `official`); advertised RAM and Android version are falsified on some units (performance 3.9 items 1 and 2, `web`; platform 11.5).

### C. CI proxies on every change

- REQ-ENG-028 (MUST): A build check fails when the release APK exceeds the NFR-PERF-008 size budget and prints the measured size.
  - Acceptance: the check passes on the current build and prints the size; adding a large unused asset beyond the budget makes it fail.
  - Evidence: NFR-PERF-008; `ci-cd.md` lists APK size as a cheap CI proxy; the lightweight claim of one competitor sits next to a 62 MB APK (other-launchers, FCC entry, `web`), while StradaOS ships about 1.5 MB (stradaos.md, `official` project claim).
- REQ-ENG-029 (MUST): Debug and test builds enable StrictMode detection of disk and network access on the main thread, and an instrumented startup test launches home and fails on any violation.
  - Acceptance: adding a main-thread file read to startup makes the startup test fail with the StrictMode violation; the current startup passes.
  - Evidence: NFR-PERF-009 is "measured by StrictMode in debug builds"; disk I/O during initialisation is a named startup blocker (performance 3.6 item 3, `official`).
- REQ-ENG-030 (MUST): The release build contains a Baseline Profile and the profile installer, and a build check confirms the profile is packaged in the release artifact.
  - Acceptance: the check finds the profile in the release APK and fails when profile generation is disabled.
  - Evidence: about 30% faster code execution from first launch where compiled (performance 3.6 item 5, `official`); on non-Play installs the profile waits for background dexopt (performance 3.6 item 6, `official`). Dependency: ADR (D-ENG-14).

### D. Device facts for diagnostics

- REQ-ENG-031 (SHOULD): The unit check report (REQ-SYS-230) also contains: Baseline Profile compilation state (ProfileVerifier on API 28+, "unknown" below), thermal status where the API exists and headroom on API 30+ (else "not available"), `Runtime.availableProcessors()`, per-core maximum CPU frequency where sysfs is readable (else "unreadable"), and memory class. No field is estimated; a missing value is shown as its fixed text. The last Recommend run is added by REQ-CORE-088.
  - Acceptance: Robolectric tests at API 26, 28, 29 and 30 show every field filled or showing its fixed text; a test with unreadable sysfs shows "unreadable".
  - Evidence: compilation-state check and diagnostics screen (performance feature ideas 7 and 8); thermal API levels and the "NONE may mean unsupported" caveat (performance 3.8 items 1 and 2, `official`); CPU sysfs reading is `web` and unconfirmed on head-unit firmware (performance 3.10 observation 3); unit check screen (platform feature idea 4).

### E. Recommend: test fixtures and calibration inputs

The Recommend function, its workload and its UI are REQ-CORE-084 to REQ-CORE-089 (drafts D-CORE-26, D-CORE-28, D-CORE-29). This section adds only the test cases drawn from the research and the rules that make its thresholds traceable to device runs.

- REQ-ENG-032 (MUST): The Recommend function's tests include fixtures for each documented way a unit misleads: RAM shown higher than real (1 GB shown as 2 GB), Android version shown higher than real (8.1 shown as 12), the low-RAM flag set, thermal status constantly `NONE`, and every input unavailable. Each fixture is labelled `synthetic` with the finding it imitates.
  - Acceptance: the fixtures exist in the Recommend test suite; with each, the function returns a level and a reason and never a level above what the frame measurement supports; with every input unavailable it returns the lowest level and a "could not measure" reason.
  - Evidence: falsified RAM and Android version (performance 3.9 items 1 and 2, `web`; platform 11.5); low-RAM flag definition (performance 3.7 item 1, `official`); constant `NONE` may mean unsupported (performance 3.8 item 2, `official`); _gap-check contradiction "Recommend button versus spoofed specs".
- REQ-ENG-033 (MUST): When no frame measurement is available (API below 24, or the workload failed or was cancelled), Recommend never proposes the highest level and says that it could not measure.
  - Acceptance: JVM fixtures "strong reported specifications, no frame measurement" and "API 23" return a level below the highest with the "could not measure" reason.
  - Evidence: `FrameMetrics` only from API 24 (performance 3.10, `official`); reported specifications are unreliable (performance 3.9). Hypothesis: without a measurement, the safe proposal is one that cannot overload a unit whose real specification is unknown. Reconcile with REQ-CORE-085.
- REQ-ENG-034 (MUST): The Recommend thresholds file carries a version and a provenance field, `provisional` until its values are set from device runs recorded under REQ-ENG-026 and REQ-ENG-027 (then `measured:<unit models>`). The Recommend result and the unit check export name the threshold version and provenance used.
  - Acceptance: a thresholds file without provenance fails to load in a unit test; the result object carries version and provenance.
  - Evidence: no sourced numeric budget for frames beyond 16 ms and 700 ms, none for memory (performance 3.12 and gaps); NFR-PERF-010 "level contents undefined until measured"; REQ-CORE-085 requires thresholds as data and its open question 1 marks them provisional.

## Out of scope

- Budget numbers and the reference device list (architect, `non-functional.md`).
- What each performance level enables, the Recommend button UI and the setup step (`shell-performance-level.md`, REQ-CORE-048).
- Heat-aware automatic behaviour and plugin cost caps per level (performance level spec and plugin SDK spec).
- Power measurement: `PowerMetric` needs a Pixel 6 or later (performance 3.11) and cannot run on head units.

## Open questions

1. NFR-PERF-004 wording: replace "no frame over 16 ms" with percentiles plus a frozen-frame rule, and name the metric per API level (architect; performance 3.12 flag 1 and 2).
2. NFR-PERF-001 must name TTID or TTFD and the compilation state (architect; performance 3.12 flag 3).
3. Does Macrobenchmark run at all on the user's units (no battery, possibly old API)? First device run answers it; REQ-ENG-023 is the fallback either way.
4. Workload duration and the share of slow frames that separates levels: unknown until device runs; values stay `provisional` (REQ-ENG-034; D-CORE-29 calibrates them).
7. Low-RAM cap conflict: REQ-CORE-085 proposes "at most Medium" when the low-RAM flag is set. The official definition of the flag ("turn off certain features that require more RAM", performance 3.7 item 1) supports capping at Low instead. Owner of REQ-CORE-085 to decide; this spec does not set a competing rule.
8. Heat-aware behaviour and the thermal and CPU fields of REQ-ENG-031 are diagnostics only until a device run shows any unit reports a thermal status (performance open question 4).
5. Whether `MemoryInfo.totalMem` is also spoofed on units that falsify Settings (performance 3.9 item 3): device run item in REQ-ENG-026.
6. Benchmark and baseline-profile dependencies need an ADR (D-ENG-14).

## Assumptions (with source or "unverified")

- A sideloaded launcher may run without its compiled profile for a long time because head units may rarely run background dexopt. `unverified` (performance 3.6 item 8).
- The home process can be killed while a navigation app is in front on 1 to 2 GB units. `web`, `unverified` for target units (performance 3.7 item 5, open question 8).
- Units may report thermal status `NONE` because the API is unsupported, not because they are cool. `official` caveat (performance 3.8 item 2).
