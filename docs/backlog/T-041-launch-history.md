# [core] Record launch history for the recent slot and frequent strip

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-041
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-006, REQ-CORE-033, REQ-CORE-036]
depends_on: [T-036]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/history/**
  - app/src/test/**/core/state/history/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LaunchHistory*'
```

## Goal
The app the driver used last, and the apps used most, are one tap away without opening the drawer.

## Acceptance criteria
- [ ] Each launch from the launcher records (app, time); history has a fixed maximum size and drops the oldest (REQ-CORE-036).
- [ ] `mostRecentNotPinned(layout)` returns the most recent app not pinned on home or dock (REQ-CORE-006).
- [ ] With the restricted flag set, `mostRecentNotPinned` keeps returning the value from before the flag was set; after the flag clears it returns the current value (REQ-CORE-006).
- [ ] `frequent(n)` returns apps by launch count, ties broken by recency (REQ-CORE-033).
- [ ] `clear()` empties history; both queries then return empty (REQ-CORE-036).
- [ ] History is a separate type from layout and settings, so backup code cannot include it by accident (checked again in T-180) (REQ-CORE-036).

## Out of scope
System recents or usage-access APIs.

## Notes
Storage goes through the T-013 store when wired by the screens; tests use a fake. Evidence: Rivian recent slot, Dashline frequent strip (`docs/research/other-launchers-and-oem-uis.md` sections 2 and 7).
