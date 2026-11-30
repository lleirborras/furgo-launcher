# [infra] Add the adb-only measurement script

Labels: type:chore, area:infra, size:M, risk:low, needs-human

```agent-meta
id: T-010
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-023, REQ-ENG-024, REQ-ENG-025]
depends_on: [T-009]
area: infra
size: M
risk: low
overnight: false
files_hint:
  - tools/perf/**
verify:
  - tools/perf/measure.sh --self-test
  - tools/perf/measure.sh --package com.android.settings --activity .Settings --runs 3 --force-debuggable --out build/eng-perf-report.txt
```

## Goal
Startup, frame, memory and compilation facts can be measured on any unit with only adb, including units where Macrobenchmark does not run. This script measures the toolkit prototypes in T-050.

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
needs-human: the second verify line and the captured sample outputs need a running emulator or unit; preflight item 2 reports no AVD on the run machine. The second verify line targets a system app so the script is checked before the launcher exists.
