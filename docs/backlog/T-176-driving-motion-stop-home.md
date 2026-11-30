# [system] Apply driving state to home: stop decorative motion and show what is not restricted

Labels: type:feature, area:system, size:S, risk:low, needs-human

```agent-meta
id: T-176
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-125, REQ-SYS-126]
depends_on: [T-024, T-057, T-167]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingMotion*'
  - ./gradlew :app:assembleDebug
```

## Goal
Nothing decorative moves on home while the car moves, and the driver is told plainly what driving mode does not lock.

## Acceptance criteria
- [ ] Entering Moving sets the T-167 moving stop; every registered decorative animation stops; Parked restores them when the level allows (REQ-SYS-125).
- [ ] Driving-state help text lists the items in REQ-SYS-126 and claims no lock on other apps (REQ-SYS-126).

## Out of scope
Performance-level rules (T-166).

## Notes
needs-human: rendered UI; help text wording reviewed by the designer.
