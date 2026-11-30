# [system] Add performance fields to the unit check report

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-078
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-031]
depends_on: [T-047]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/platform/unitprobe/perf/**
  - app/src/test/**/platform/unitprobe/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheckPerf*'
```

## Goal
The exported unit report tells the tester and the user the facts that explain performance: memory class, cores, CPU frequencies and thermal state.

## Acceptance criteria
- [ ] The report gains a section with memory class, `availableProcessors()`, per-core maximum frequency or "unreadable", thermal status or "not available", and headroom on API 30+ or "not available" (REQ-ENG-031).
- [ ] Robolectric tests at API 26, 28, 29 and 30 show every field filled or its fixed text (REQ-ENG-031).
- [ ] A test with unreadable sysfs shows "unreadable" (REQ-ENG-031).
- [ ] Every sysfs read goes through the `FileSystem` or `UnitProbe` seam of T-250 with fixture contents, so tests give the same result on Linux CI and macOS (REQ-ENG-031).

## Out of scope
Baseline Profile compilation state (T-080). Last Recommend run (T-171). The report screen (T-071).

## Notes
Robolectric is on the ADR-0012 allow-list (T-002). Robolectric downloads android-all jars for each SDK level on first use; the run machine must have them cached before an unattended night (preflight, human).
