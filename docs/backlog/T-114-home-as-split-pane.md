# [nav] Make the home layout usable as a split-screen pane

Labels: type:feature, area:nav, size:M, risk:med, needs-human

```agent-meta
id: T-114
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-020]
depends_on: [T-075, T-095, T-113]
area: nav
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SplitPaneLayout*'
```

## Goal
When the unit puts home beside the navigation app, the driver still has music controls and the next turn.

## Acceptance criteria
- [ ] At 1/2 and 1/3 of 1024x600 and 1920x720 widths, transport buttons and the guidance widget are fully visible with no overlapping targets (REQ-NAV-020).

## Out of scope
Starting split screen (T-115). Resize stability and loop prevention (T-075).

## Notes
needs-human: needs the designer's compact layout; overlaps the home files.
