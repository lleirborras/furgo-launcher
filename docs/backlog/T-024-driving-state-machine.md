# [system] Compute driving state with hysteresis and an Unknown policy

Labels: type:feature, area:system, size:M, risk:med, overnight

```agent-meta
id: T-024
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-120, REQ-SYS-121, REQ-SYS-122]
depends_on: [T-001, T-002, T-250]
area: system
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/driving/state/**
  - app/src/test/**/core/driving/state/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingState*'
```

## Goal
The launcher knows whether the car is parked, stopped or moving, does not flip at every traffic light, and behaves in a documented way when it does not know.

## Acceptance criteria
- [ ] States Parked, Stopped, Moving, Unknown from speed, gear and park-brake inputs, any of which may be absent (REQ-SYS-120).
- [ ] Manual-gearbox rule: Parked only with park brake set and speed under 8 km/h when both inputs exist (REQ-SYS-120).
- [ ] No input for longer than the timeout gives Unknown; the Unknown policy is a parameter with both values tested (REQ-SYS-121).
- [ ] Speed oscillating around the threshold for less than the hold time changes state at most once (REQ-SYS-122).

## Out of scope
GPS and vehicle provider adapters (T-192). Choosing the Unknown default (T-023; the code takes it as a parameter).

## Notes
Threshold and hold time are injected constants marked as proposals pending a drive test (architecture.md section 15). Evidence: `docs/research/driver-ux-and-safety.md` DS-50 to DS-53.
