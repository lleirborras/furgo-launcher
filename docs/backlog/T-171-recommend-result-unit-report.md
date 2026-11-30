# [system] Add the last Recommend result to the unit check report

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-171
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-088]
depends_on: [T-047, T-168]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/perf/report/**
  - app/src/test/**/core/perf/report/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RecommendReport*'
```

## Goal
The owner and tester can see and export what Recommend measured and why it proposed a level.

## Acceptance criteria
- [ ] The last Recommend run (frame statistics, signals read, proposed level, reason id, threshold version, date) is stored and exposed as a section of the T-047 report (REQ-CORE-088).
- [ ] The section appears in the plain-text export; JVM golden-file test (REQ-CORE-088).
- [ ] With no run yet, the section says so.

## Out of scope
The unit check screen and export flow (T-071).

## Notes
None.
