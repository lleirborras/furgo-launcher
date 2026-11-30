# [system] Add the Android default-home adapter, home notice and Leave action

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-067
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-010, REQ-SYS-011, REQ-SYS-013]
depends_on: [T-029, T-030, T-055]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/homerole/**
  - app/src/main/**/ui/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeRole*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user sees when the launcher lost the home role and fixes it in one tap; the installer can leave the launcher without adb.

## Acceptance criteria
- [ ] Detection per ADR-0008: role query on API 29+, resolve-based on API 26 to 28 (REQ-SYS-010).
- [ ] Robolectric at API 29: role request OK and CANCELED both handled and reflected in status (REQ-SYS-010, REQ-SYS-011).
- [ ] Robolectric at API 28: the action never crashes when no settings activity resolves (REQ-SYS-011).
- [ ] Leave action makes a second installed home app the default without adb (REQ-SYS-013).

## Out of scope
Return-to-home after power-on (T-179).

## Notes
needs-human: rendered notice UI; the API 26 to 28 route comes from T-030.
