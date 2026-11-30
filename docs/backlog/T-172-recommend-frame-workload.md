# [system] Run the Recommend frame workload and collect frame timings

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-172
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-084, REQ-CORE-089]
depends_on: [T-050, T-168]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/frames/**
  - app/src/main/**/core/perf/probe/**
  - app/src/test/**/core/perf/probe/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FrameProbe*'
  - ./gradlew :app:assembleDebug
```

## Goal
Recommend measures the unit with a short fixed workload in the launcher's own UI on any supported Android version.

## Acceptance criteria
- [ ] A fixed workload (scripted scroll or page change) runs with progress and can be cancelled; cancel leaves the level unchanged (REQ-CORE-084).
- [ ] Frame durations come from `FrameMetrics` (API 24) through the `FrameSampler` interface, with no API that needs Android 12+; below API 24 the run reports "not available" (REQ-CORE-084; REQ-ENG-033).
- [ ] The run refuses to start while the T-043 gate blocks setup (REQ-CORE-089).
- [ ] Sample aggregation (percentiles, janky share) is pure and JVM-tested.
- [ ] The same sampler feeds T-170 during normal use at a low sampling cost.

## Out of scope
Threshold values (T-175).

## Notes
needs-human: workload is rendered UI in the chosen toolkit; emulator timings prove only the mechanism. Includes the notes of withdrawn draft D-ENG-22.
