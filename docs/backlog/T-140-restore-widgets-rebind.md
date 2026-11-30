# [widgets] Restore widget layout after process death and rebind on every resume

Labels: type:feature, area:widgets, size:M, risk:med, needs-human

```agent-meta
id: T-140
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-002, REQ-PLUG-004]
depends_on: [T-013, T-134, T-138]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/appwidget/**
  - app/src/main/**/core/widgets/**
  - app/src/androidTest/**/widgets/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetRestore*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
After an ignition cycle or a killed launcher, every widget is back where it was, and dead ones reconnect on their own.

## Acceptance criteria
- [ ] Widget instances persist through the T-013 store; a layout with a built-in, an AppWidget and a plugin widget survives process kill and emulator reboot unchanged (REQ-PLUG-002).
- [ ] After a provider process is killed while another app is in front, returning home shows stale then live without a tap; the re-check is registered with T-016 (REQ-PLUG-004).

## Out of scope
Home grid model (T-036).

## Notes
needs-human: instrumented verify needs an emulator. Real-unit sleep behaviour is T-159.
