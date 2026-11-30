# [system] Evaluate default-home status and choose the fix route

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-029
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-010, REQ-SYS-011]
depends_on: [T-001, T-002]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/homerole/**
  - app/src/test/**/core/system/homerole/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeRole*'
```

## Goal
The launcher always knows if it is the home app and which fix to offer, and never nags while the car moves.

## Acceptance criteria
- [ ] Inputs: is-default (true, false, unknown), reported API level, driving state, settings-activity-resolves flag; output: show notice yes or no, and route (role request, system settings, written instructions) (REQ-SYS-010, REQ-SYS-011).
- [ ] No notice in Moving; notice in Parked when not default; no notice when status is unknown (REQ-SYS-010).
- [ ] API 29+ gives role request; API 26 to 28 gives system settings when it resolves and instructions otherwise (REQ-SYS-011).

## Out of scope
Android adapter and notice UI (T-067).

## Notes
The API 26 to 28 route may change after T-030; only the route table changes. Evidence: `docs/research/android-platform-headunits.md` 1.2, 1.3.
