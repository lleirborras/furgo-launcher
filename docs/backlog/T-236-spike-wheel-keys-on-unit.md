# [vehicle] Spike: wheel key delivery and firmware markers on the owner's unit

Labels: type:spike, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-236
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-220, REQ-VEH-201, REQ-VEH-206]
depends_on: []
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/head-unit-keys.md
  - app/src/test/resources/**/hu/markers/**
verify:
  - test -s docs/specs/test-plans/head-unit-keys.md
```

## Goal
Find out, before the M3 media and key work is built on it, how the owner's unit delivers wheel keys and which markers identify its family.

## Acceptance criteria
- [ ] Recorded with `adb shell getevent -lt` and logcat for each wheel key: standard key event (with key code), vendor broadcast, binder callback, or nothing (REQ-VEH-220).
- [ ] Packages, relevant system properties and binder service names captured as a fixture file with a `recorded` provenance header (REQ-VEH-201).
- [ ] ACC, reverse, illumination, speed and voltage paths observed and recorded for the analyst's source table (REQ-VEH-206).

## Out of scope
Implementing a family adapter (T-239). Turning the markers into a detection rule (T-254).

## Notes
needs-human: requires the owner's head unit and adb access. Hardware: steering-wheel key input, MCU/CAN-equipped unit. No launcher code is needed: run it next to spikes T-030 and T-031. The result decides whether deferred draft D-VEH-45 (guided learning) returns. Dependencies on T-229 and T-232 removed 2026-11-30 (critique).
