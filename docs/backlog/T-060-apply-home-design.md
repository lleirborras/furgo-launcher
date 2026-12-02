# [core] Apply the home design to the slot renderer

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-060
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-100, REQ-UX-101, REQ-UX-102, REQ-UX-105]
depends_on: [T-057]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/test/**/ui/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the status strip, grid, cards and states of `docs/specs/design/screens.md` section 4 on the slot renderer of T-057.

## Acceptance criteria
- [ ] At 1024x600, 1280x720, 1920x720 and 2400x900, strip, grid and cell bounds match T-033 (REQ-UX-100, REQ-UX-101).
- [ ] With all providers pending, slot bounds equal the bounds after each provider resolves (REQ-UX-102).
- [ ] Each built-in card renders each of the six states without a blank area or dialog (REQ-UX-105).
- [ ] Home bounds are identical with the restricted value on and off (REQ-UX-102; rule REQ-UX-025).
- [ ] Home is registered as Tier D, and a navigation-graph test finds a visible tap control for every destination reachable from Home (verifies REQ-UX-004 and REQ-UX-019 of `docs/specs/design-language.md`).

## Out of scope
Slot model, seeding, durable layout (T-036, T-040); dock (T-061); real providers.

## Notes
needs-human: visual design work; the designer reviews screenshots. Cold-start timing is a unit measurement.
