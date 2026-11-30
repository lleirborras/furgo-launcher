# [system] Compute the Recommend proposal from measurements and signals

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-168
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-084, REQ-CORE-085]
depends_on: [T-166]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/perf/recommend/**
  - app/src/test/**/core/perf/recommend/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RecommendProposal*'
```

## Goal
Recommend proposes a level from what the unit actually does, not from what its seller claims.

## Acceptance criteria
- [ ] Pure function: (frame statistics, low-RAM flag, memory class, reported total memory, API level, thresholds) to (level, reason id, provisional flag) (REQ-CORE-084, REQ-CORE-085).
- [ ] Thresholds are a data object with placeholder values marked provisional (REQ-CORE-085).
- [ ] JVM tests: determinism; high reported RAM with poor frames gives Low; the low-RAM flag caps the result as ADR-0013 states (REQ-CORE-085).
- [ ] Reason ids map to plain-language string resources (REQ-CORE-084).

## Out of scope
Running the workload (T-172). Calibrating thresholds (T-175).

## Notes
Evidence: `docs/research/performance-low-end-android.md` 3.9 and `docs/research/android-platform-headunits.md` 11.5 (RAM and version falsified on units); CarWebGuru 3D compatibility test (`docs/research/carwebguru.md`).
