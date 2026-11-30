# [system] Gate setup actions while moving and add the passenger override

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-025
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-123, REQ-SYS-124]
depends_on: [T-024]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/driving/policy/**
  - app/src/test/**/core/driving/policy/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingPolicy*'
```

## Goal
While moving, the launcher does not invite setup work, and a passenger can still use it after a deliberate action.

## Acceptance criteria
- [ ] Policy table: layout edit, widget picker, plugin install and permissions, autostart editor and non-driving settings are blocked in Moving and allowed in Parked (REQ-SYS-123).
- [ ] Other domains register their setup actions in the same table through one API (used by T-043, T-096, T-106, T-109).
- [ ] Override lifts blocking until the next Parked state or start path; a single-step trigger is rejected by the API (REQ-SYS-124).

## Out of scope
Blocked-message UI and the override confirmation (T-028).

## Notes
Stopped follows the T-023 decision; until then the table treats Stopped as Moving and the test names that row.
