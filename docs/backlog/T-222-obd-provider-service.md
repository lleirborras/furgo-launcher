# [vehicle] Package the OBD provider as an isolated, caller-checked service

Labels: type:feature, area:vehicle, size:M, risk:high, needs-human

```agent-meta
id: T-222
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-101, REQ-VEH-119]
depends_on: [T-142, T-143, T-206, T-215, T-218]
area: vehicle
size: M
risk: high
overnight: false
files_hint:
  - obd-provider/**
  - settings.gradle.kts
verify:
  - ./gradlew :obd-provider:testDebugUnitTest
  - ./gradlew :obd-provider:connectedDebugAndroidTest
```

## Goal
OBD data reaches home through the plugin contract, a provider crash never touches home, and only the launcher can read it.

## Acceptance criteria
- [ ] `:obd-provider` exists per ADR-0009; killing the provider leaves home interactive and OBD tiles go offline (REQ-VEH-100).
- [ ] A differently signed test app is refused; the launcher is accepted (REQ-VEH-101).
- [ ] `BLUETOOTH_CONNECT` is requested only on entering OBD setup (API 31+); the `connectedDevice` foreground service type is declared (API 34+) (REQ-VEH-119).
- [ ] The provider receives the sleep input used by T-218 (REQ-VEH-100).

## Out of scope
Bluetooth socket code (T-223).

## Notes
needs-human: manifest, permission and IPC surface change; risk high; security-reviewer required; instrumented verify needs an emulator.
