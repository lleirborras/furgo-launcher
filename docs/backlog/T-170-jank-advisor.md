# [system] Suggest a lower level after sustained jank

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-170
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-087]
depends_on: [T-043, T-166]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/perf/jank/**
  - app/src/test/**/core/perf/jank/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*JankAdvisor*'
```

## Goal
When the unit struggles at the chosen level, the owner is offered a lower one while parked, never surprised by a silent change.

## Acceptance criteria
- [ ] Rolling window over frame samples: a sustained poor window yields one suggestion; a short spike yields none (REQ-CORE-087).
- [ ] Suggestions are held while the T-043 gate reports setup blocked and released when allowed (REQ-CORE-087).
- [ ] The advisor requests a sampling window only while Parked with home visible, and the window has a fixed maximum length (named constant); a test shows no window opens in any other state (REQ-CORE-087).
- [ ] After dismissal, no new suggestion for the same level during the quiet period (named constant, provisional) (REQ-CORE-087).
- [ ] The advisor never changes the level itself; JVM tests with recorded frame series.

## Out of scope
Collecting frame samples in the UI (T-172).

## Notes
REQ-CORE-087 is COULD since 2026-11-30; schedule after the MUST and SHOULD work of M5. Measuring the monitor's own cost on R1 (NFR-PERF-006) is part of T-175.
