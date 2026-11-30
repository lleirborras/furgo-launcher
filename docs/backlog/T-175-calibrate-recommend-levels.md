# [system] Calibrate Recommend thresholds and level contents on reference units

Labels: type:spike, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-175
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-082, REQ-CORE-085]
depends_on: [T-082, T-172, T-173]
area: system
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/non-functional.md
  - app/src/main/**/core/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Recommend*'
```

## Goal
Low, Medium and High mean something measured: level contents and Recommend thresholds come from real units.

## Acceptance criteria
- [ ] Recommend and the cost of each registered capability are measured on every reference unit with the T-082 checklist; numbers recorded by the tester (REQ-CORE-082).
- [ ] The architect sets registry minimum levels and thresholds from those numbers; provisional flags are cleared only for measured entries; the thresholds file carries `recorded` provenance (REQ-CORE-082, REQ-CORE-085).
- [ ] Low meets every NFR-PERF budget on the weakest unit.

## Out of scope
New capabilities.

## Notes
needs-human: real head units and an architect decision recorded in `non-functional.md` NFR-PERF-010. After this, REQ-PLUG-137 and REQ-PLUG-224 can be sliced.
