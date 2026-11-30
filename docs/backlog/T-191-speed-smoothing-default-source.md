# [vehicle] Declare bounded smoothing and the default source for vehicle speed

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-191
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-009, REQ-VEH-008]
depends_on: [T-123, T-124, T-126]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/speed/**
  - app/src/test/**/core/vehicle/speed/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SpeedSmoothing*'
```

## Goal
The speed readout is steady without lying.

## Acceptance criteria
- [ ] On a jittery synthetic fixture, displayed steps stay below the set bound and inside the raw window's min and max (REQ-VEH-009).
- [ ] Speed metadata declares smoothing, as REQ-PLUG-212 requires (REQ-VEH-009).
- [ ] With no stored preference and GPS and OBD speed both live, GPS is selected through T-126 (REQ-VEH-008).

## Out of scope
Source preference mechanics (T-126).

## Notes
Bound and window are injected placeholders until a drive test (architecture.md section 15). The GPS-first default follows the spec's interim rule and may change after T-188.
