# [vehicle] Evaluate threshold alerts with hysteresis and stale suppression

Labels: type:feature, area:vehicle, size:M, risk:med, overnight

```agent-meta
id: T-198
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-030, REQ-VEH-031]
depends_on: [T-123, T-124]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/alert/**
  - app/src/test/**/core/vehicle/alert/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleAlert*'
```

## Goal
A real overheating or low-voltage condition raises one clear alert; noise and lost data do not.

## Acceptance criteria
- [ ] Min and max per signal; oscillation around a limit raises one alert; hysteresis clears it; repeat interval honoured (REQ-VEH-030).
- [ ] No alert from stale, unsupported or offline values; source loss gives one passive status change and no dialog (REQ-VEH-031).

## Out of scope
Alert presentation (T-205). Default limit values (T-199).

## Notes
Hysteresis is injected; only a drive test can set it (architecture.md section 15).
