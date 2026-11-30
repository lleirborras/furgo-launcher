# [widgets] Gate widget editing and apply AppWidget driving treatment by driving state

Labels: type:feature, area:widgets, size:S, risk:med, needs-human

```agent-meta
id: T-153
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-016, REQ-PLUG-021]
depends_on: [T-025, T-062, T-138]
area: widgets
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/widgets/**
  - app/src/test/**/ui/widgets/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetDriving*'
```

## Goal
Widgets cannot be rearranged by mistake while moving, and phone-style widgets do not demand attention while driving.

## Acceptance criteria
- [ ] Widget add, remove, move, resize and configure are setup actions in the T-025 policy; with the driving state simulated as moving, they show "available when parked" and change nothing (REQ-PLUG-021).
- [ ] Each configured AppWidget treatment (shown, dimmed and not touchable, hidden) is applied while moving (REQ-PLUG-016).

## Out of scope
Producing the driving-state signal (T-024).

## Notes
needs-human: the default treatment is open (main spec open question 3); rendered UI.
