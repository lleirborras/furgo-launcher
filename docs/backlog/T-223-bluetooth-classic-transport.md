# [vehicle] Implement the Bluetooth Classic transport

Labels: type:feature, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-223
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-119]
depends_on: [T-212, T-222]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - obd-provider/src/main/**/transport/**
  - obd-provider/src/test/**/transport/**
verify:
  - ./gradlew :obd-provider:testDebugUnitTest --tests '*BtTransport*'
```

## Goal
The provider talks to a real Bluetooth Classic adapter.

## Acceptance criteria
- [ ] The transport implements `ElmTransport` and passes the T-212 link tests through a socket abstraction (REQ-VEH-119).
- [ ] On the owner's unit with a real adapter, connect, poll and reconnect work; results recorded in the issue (REQ-VEH-119).

## Out of scope
USB, BLE, Wi-Fi.

## Notes
needs-human: needs a real head unit and an ELM327 adapter (HD-20). Hardware: OBD2 ELM327 Bluetooth Classic.
