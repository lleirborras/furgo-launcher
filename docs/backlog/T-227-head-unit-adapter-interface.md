# [vehicle] Define the head-unit adapter interface and capability model

Labels: type:feature, area:vehicle, size:M, risk:med, overnight

```agent-meta
id: T-227
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-200, REQ-VEH-203, REQ-VEH-205]
depends_on: [T-123, T-189]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/hu/**
  - app/src/test/**/core/hu/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HeadUnitAdapter*'
```

## Goal
A new head unit needs a new adapter, not a launcher change, and no adapter can write to the car.

## Acceptance criteria
- [ ] `HeadUnitAdapter` in `core.hu` per ADR-0010 declares per-capability state (`works`, `unverified`, `unsupported`) and privilege (`none`, `shell`, `root`) (REQ-VEH-200).
- [ ] A contract test fails if the interface gains a vehicle write method (REQ-VEH-203).
- [ ] With no shell available, shell capabilities report unsupported and the launcher runs (REQ-VEH-205).

## Out of scope
Any real family adapter. The fake adapter (T-228). The `:plugin-sdk` extension contract (follows T-142).

## Notes
Evidence: `docs/research/canbus-and-mcu.md` F4 (no public vendor API; per-family differences).
