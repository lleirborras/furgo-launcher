# [vehicle] Spike: measure OBD-active CPU and memory on the weakest unit

Labels: type:spike, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-225
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-115]
depends_on: [T-222, T-223]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/obd-performance.md
verify:
  - test -s docs/specs/test-plans/obd-performance.md
```

## Goal
Give the architect a measured OBD-active budget and input for the performance level.

## Acceptance criteria
- [ ] CPU and resident memory of launcher plus provider with 6 live OBD tiles, measured on the weakest unit with the T-082 method, recorded (REQ-VEH-100).
- [ ] The rate the provider publishes matches the measurement (REQ-VEH-115).

## Out of scope
Setting budget numbers (architect, `non-functional.md` NFR-PERF-011).

## Notes
needs-human: device benchmark on real hardware.
