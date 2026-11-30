# [widgets] Render the built-in signal and speed widgets

Labels: type:feature, area:widgets, size:M, risk:low, needs-human

```agent-meta
id: T-150
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-022, REQ-PLUG-041, REQ-PLUG-043]
depends_on: [T-121, T-123, T-134, T-149, T-258]
area: widgets
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/widgets/signal/**
  - app/src/test/**/ui/widgets/signal/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SignalWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows speed and any vehicle value as a large tile or gauge that a driver can read at a glance.

## Acceptance criteria
- [ ] The signal widget shows a tile or gauge with label, unit, range, warning zones, user overrides and an option to hide the digital value, driven by the simulated provider (REQ-PLUG-041).
- [ ] The speed widget shows `vehicle.speed` in the user's unit through T-121 and "No GPS fix" when unavailable (REQ-PLUG-043).
- [ ] All touch targets meet the token minimum (REQ-PLUG-022).

## Out of scope
Now-playing and guidance widgets (T-095, T-113). The GPS provider (T-148).

## Notes
needs-human: rendered UI needing designer screens for tile and gauge. Evidence: a large speedometer is listed for AGAMA and CarWebGuru in the earlier catalog from web claims (`web`, not confirmed in the topic files).
