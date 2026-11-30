# [vehicle] Build the fake head-unit adapter

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-228
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-018]
depends_on: [T-227]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/core/hu/fake/**
  - app/src/testFixtures/**/hu/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FakeHeadUnitAdapter*'
```

## Goal
Key mapping, adapter recovery and learning can be tested on the JVM with no unit.

## Acceptance criteria
- [ ] The fake emits scripted keys with press durations, ACC-proxy events, capability states, bind timeouts and binder death (REQ-VEH-018).
- [ ] It lives in `:app` test sources, not a separate module (architecture.md section 3).

## Out of scope
Emulator timeline playback (T-235).

## Notes
None.
