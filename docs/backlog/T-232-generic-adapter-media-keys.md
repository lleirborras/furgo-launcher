# [vehicle] Receive standard media key events on home and feed the key stream

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-232
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-220]
depends_on: [T-231]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/platform/hu/generic/**
  - app/src/test/**/platform/hu/generic/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*StandardKeyReceiver*'
```

## Goal
On any unit that delivers wheel keys as standard Android keys, they work with no vendor code.

## Acceptance criteria
- [ ] Robolectric: media next, previous, play/pause and volume keys dispatched to the home activity reach the T-231 key stream with raw code and press duration (REQ-VEH-220).
- [ ] The receiver has no dependency on the head-unit adapter interface (T-227); the generic adapter of ADR-0010 reuses it later (REQ-VEH-220).

## Out of scope
Whether real units deliver keys this way (T-236). The `HeadUnitAdapter` interface (T-227).

## Notes
The instrumented injection helper is T-234. Moved to M3 on 2026-11-30 (critique) together with T-231: user-pain-points Rank 2 is the second-ranked complaint.
