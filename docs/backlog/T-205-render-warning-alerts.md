# [vehicle] Render the warning-light tile, code list and alert presentation

Labels: type:feature, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-205
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-026, REQ-VEH-030]
depends_on: [T-055, T-198, T-204]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/vehicle/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WarningLightUi*' --tests '*VehicleAlertUi*'
  - ./gradlew :app:assembleDebug
```

## Goal
Warnings appear on home in the designed, glanceable form.

## Acceptance criteria
- [ ] Tile and code list render each state from T-204 (REQ-VEH-026).
- [ ] An alert from T-198 renders as designed, with no modal dialog (REQ-VEH-030).

## Out of scope
Signal and speed widgets (T-150).

## Notes
needs-human: waits for designer screens for the tile, list and alert.
