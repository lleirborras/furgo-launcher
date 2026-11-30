# [vehicle] Expose the fake ELM327 over TCP

Labels: type:chore, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-220
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-010]
depends_on: [T-209]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**/tcp/**
  - vehicle-obd/src/test/**/tcp/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*Elm327Tcp*'
```

## Goal
An OBD provider on an emulator can connect to the simulated adapter the way it would connect to a Wi-Fi adapter, so the adapter-to-widget path runs with no hardware.

## Acceptance criteria
- [ ] The fake ELM327 can listen on a configurable host and port and serves one client at a time (REQ-ENG-010).
- [ ] A JVM test connects over a socket, sends `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0` and `0105`, and receives prompt-terminated responses identical to the in-process fake (REQ-ENG-010).
- [ ] Closing the listener closes the client socket so the provider sees a disconnect (REQ-ENG-010).
- [ ] A README states the `adb reverse` or emulator host address needed to reach it from an emulator (REQ-ENG-010).

## Out of scope
The fake's protocol behaviour (T-209) and defect profiles (T-257).

## Notes
Lives in the same test-fixtures source set as T-209, so it never ships (REQ-ENG-014).
