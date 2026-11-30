# [vehicle] Build the fake ELM327 core

Labels: type:feature, area:vehicle, size:M, risk:low, overnight

```agent-meta
id: T-209
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-017]
depends_on: [T-207]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**
  - vehicle-obd/src/test/**/fake/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*FakeElm*'
```

## Goal
The OBD provider can be built and regression-tested with no adapter and no car.

## Acceptance criteria
- [ ] The full (well-behaved) profile answers the fixed AT set and standard PID requests (REQ-VEH-017).
- [ ] Prompt timing, `STOPPED` on early input, configurable request rate, multi-ECU replies, protocol number (REQ-VEH-017).
- [ ] Replays raw request and response lines from an inline fixture with a `synthetic` provenance header (REQ-VEH-017).
- [ ] A profile is a data object, so T-257 adds defect profiles without changing the core (REQ-VEH-017).
- [ ] The fake lives in `testFixtures` so it never ships (REQ-ENG-014, `engineering-enablement.md`; see T-006).

## Out of scope
Transport code. TCP listener (T-220). Clone defect profiles and replay of T-195 recordings (T-257).

## Notes
Used by T-212 to T-221. Split on 2026-11-30 (critique): the original scope was likely to exceed the 800-line M limit of the driver's diff guard.
