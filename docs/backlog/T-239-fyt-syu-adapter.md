# [vehicle] Implement the FYT/SYU adapter (read-only)

Labels: type:feature, area:vehicle, size:M, risk:high, needs-human

```agent-meta
id: T-239
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-210, REQ-VEH-206]
depends_on: [T-230, T-236, T-238]
area: vehicle
size: M
risk: high
overnight: false
files_hint:
  - hu-adapter-fyt/**
  - settings.gradle.kts
verify:
  - ./gradlew :hu-adapter-fyt:testDebugUnitTest
```

## Goal
On FYT units, ignition, reverse, speed and keys reach the launcher where the firmware allows it.

## Acceptance criteria
- [ ] A `:hu-adapter-fyt` APK module (architecture.md section 3) implements the ADR-0010 extension contract; on a real FYT unit at least one capability moves to `works`; a recorded session replays through the adapter's JVM tests (REQ-VEH-210).
- [ ] Speed from the adapter feeds `vehicle.speed` through the broker (REQ-VEH-206).
- [ ] Security review confirms no write call to the vendor service.

## Out of scope
Shell-based key capture. Other families.

## Notes
needs-human: real FYT unit, only if T-236 shows the owner has one; reverse-engineered interface; risk high. Hardware: FYT/UIS7862 unit with MCU and CAN box. Evidence: `docs/research/canbus-and-mcu.md` F4 (best-documented family).
