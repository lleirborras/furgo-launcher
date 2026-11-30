# [vehicle] Implement the USB serial transport with a remembered grant

Labels: type:feature, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-224
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-121]
depends_on: [T-212, T-222]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - obd-provider/src/main/**/transport/**
  - obd-provider/src/main/res/xml/**
verify:
  - ./gradlew :obd-provider:testDebugUnitTest --tests '*UsbTransport*'
```

## Goal
USB adapters work and the permission prompt does not return after each start.

## Acceptance criteria
- [ ] A device filter is declared for the chip families in the spec (REQ-VEH-121).
- [ ] On a real unit with a USB adapter, the grant survives reboot (REQ-VEH-121).

## Out of scope
BLE and Wi-Fi.

## Notes
needs-human: library choice from ADR-0009 and a real USB adapter. Hardware: OBD2 ELM327 USB.
