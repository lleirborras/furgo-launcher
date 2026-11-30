# [vehicle] Publish the unit.awake proxy signal

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-193
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-013]
depends_on: [T-123, T-125, T-189]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/platform/power/**
  - app/src/test/**/platform/power/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitAwake*'
```

## Goal
Vehicle sources and the trip log pause when the unit sleeps, without relying on ACC broadcasts that do not reach apps.

## Acceptance criteria
- [ ] Robolectric: screen-off or power-disconnected gives `unit.awake=false`; screen-on gives `true`, through the `PowerStateSource` interface (REQ-VEH-013).
- [ ] Signal metadata labels it a proxy, not ignition (REQ-VEH-013).

## Out of scope
Vendor ACC broadcasts. Start-path classification (T-015).

## Notes
Real-unit behaviour across sleep is unverified (`docs/research/android-platform-headunits.md` section 3); T-031 and T-236 observe it. Source per ADR-0007.
