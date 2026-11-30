# [system] Switch day and night in place without reloading home

Labels: type:feature, area:system, size:S, risk:low, needs-human

```agent-meta
id: T-164
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-104]
depends_on: [T-057, T-161]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/main/**/ui/theme/**
  - app/src/androidTest/**/daynight/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
At dusk the colors change without the home screen reloading in front of the driver.

## Acceptance criteria
- [ ] During a theme switch the widget host performs no rebind and the selected page is unchanged (REQ-SYS-104).
- [ ] Token values change in place (REQ-UX-012 in `design-language.md`).

## Out of scope
Token values (designer).

## Notes
needs-human: instrumented verify needs an emulator.
