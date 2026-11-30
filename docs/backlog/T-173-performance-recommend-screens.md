# [system] Build the performance level and Recommend screens

Labels: type:feature, area:system, size:S, risk:low, needs-human

```agent-meta
id: T-173
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-080, REQ-CORE-083, REQ-CORE-084, REQ-CORE-089]
depends_on: [T-070, T-167, T-171, T-172]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/settings/performance/**
  - app/src/test/**/ui/settings/performance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PerformanceScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner picks Low, Medium or High, or presses Recommend and accepts or dismisses a proposal, while parked.

## Acceptance criteria
- [ ] Three-level control and reduce-motion switch; changes apply live (REQ-CORE-080, REQ-CORE-083).
- [ ] Recommend shows progress, can be cancelled, shows proposal and reason, applies only on accept; the run is stored for the unit check report (REQ-CORE-084).
- [ ] Controls follow the gate; the current level stays visible (REQ-CORE-089).
- [ ] The same Recommend screen is offered as the last setup step (REQ-CORE-048 in `shell-and-first-run.md`).

## Out of scope
Threshold calibration (T-175).

## Notes
needs-human: rendered UI needing designer review.
