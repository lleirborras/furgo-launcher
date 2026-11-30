# [widgets] Render the built-in clock widget

Labels: type:feature, area:widgets, size:S, risk:low, needs-human

```agent-meta
id: T-149
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-022, REQ-PLUG-040]
depends_on: [T-055, T-122, T-134]
area: widgets
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/widgets/clock/**
  - app/src/test/**/ui/widgets/clock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ClockWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the time and date at a glance, with no network.

## Acceptance criteria
- [ ] The clock uses the T-122 formatter, follows the 12/24-hour setting and updates within one minute of a time change, with network disabled (REQ-PLUG-040).
- [ ] The widget has no touch target except one meeting the token minimum, if the designer gives it an action (REQ-PLUG-022).

## Out of scope
Signal and speed widgets (T-150).

## Notes
needs-human: rendered UI needing designer review.
