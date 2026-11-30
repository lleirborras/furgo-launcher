# [nav] Render the guidance widget

Labels: type:feature, area:nav, size:S, risk:low, needs-human

```agent-meta
id: T-113
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-012, REQ-NAV-013]
depends_on: [T-055, T-111]
area: nav
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/nav/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
The next turn is readable at a glance on home.

## Acceptance criteria
- [ ] Every state from T-111 renders (REQ-NAV-010, REQ-NAV-012).
- [ ] Long road names render on one truncated line with no scrolling (REQ-NAV-013).

## Out of scope
Home layout placement.

## Notes
needs-human: rendered UI needing designer review against the guidance-widget screen.
