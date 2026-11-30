# [system] Apply day and night brightness with a verified write or launcher-only dimming

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-163
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-110]
depends_on: [T-070, T-161]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/brightness/**
  - app/src/main/**/ui/settings/display/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Brightness*'
  - ./gradlew :app:assembleDebug
```

## Goal
Brightness changes with day and night where the unit allows it, and the user is told honestly when only the launcher dims.

## Acceptance criteria
- [ ] One-time check: the user confirms a visible change before system writes are used (REQ-SYS-110).
- [ ] Denied permission or "no change" selects the launcher-only dimming layer and settings show "launcher only" (REQ-SYS-110).

## Out of scope
Vendor brightness adapters.

## Notes
needs-human: `WRITE_SETTINGS` special access needs architect and security-reviewer review; a device must confirm the backlight follows the setting (HW-04 unverified on aftermarket units).
