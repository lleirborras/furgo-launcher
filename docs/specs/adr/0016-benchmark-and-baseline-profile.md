# 0016: Benchmark and Baseline Profile modules

Status: accepted by the owner 2026-11-30 (`docs/specs/decisions-needed.md` HD-03). Closes draft D-ENG-14. Artifacts are listed in ADR-0012.

Context: NFR-PERF-001, -002 and -004 are measured with startup and frame metrics (REQ-ENG-020). Baseline Profiles give about 30% faster code execution where compiled, but sideloaded installs wait for background dexopt (`performance-low-end-android.md` 3.6 items 5 and 6, `official`). Emulators are discouraged for Macrobenchmark (3.11, `official`), and Macrobenchmark may not run on a battery-less head unit (3.11 caveat, `unverified`). The toolkit decision (ADR-0002) needs the same measurement method.

Decision:
1. `:benchmark` is a `com.android.test` module that targets `:app` and holds both the Macrobenchmarks (`androidx.benchmark:benchmark-macro-junit4`) and the Baseline Profile generator.
2. `:app` applies the `androidx.baselineprofile` consumer plugin, depends on `androidx.profileinstaller:profileinstaller`, and packages the generated profile in release builds (REQ-ENG-030).
3. Benchmarks take target package and activity as parameters so the ADR-0002 prototypes use the same code (REQ-ENG-025).
4. Benchmarks run against a release-like build type (non-debuggable, profileable, R8) and record the compilation state (REQ-ENG-024).
5. Emulator and CI results never decide pass or fail for an NFR-PERF budget. CI builds `:benchmark` and may run it once as a smoke test that fails only on a crash or missing output (REQ-ENG-021).
6. Where Macrobenchmark does not run on a unit, the adb-only script of REQ-ENG-023 is the measurement of record, with the same metric names.

Alternatives:
- Script only, no Macrobenchmark: works on every unit, but gives no Baseline Profile generation and no structured frame metrics where the library does run.
- Profile generation in `:app` instrumented tests: mixes release-build measurement with debug test infrastructure.

Consequences:
- Easier: one method for the toolkit prototypes, the budgets and the profile.
- Harder: the profile's benefit on sideloaded units depends on dexopt timing nobody has measured; the unit check reports the compilation state (REQ-ENG-031) and install docs give the forcing command (REQ-ENG-043).
