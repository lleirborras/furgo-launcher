# [nav] Extract guidance with a versioned per-app rule set and a generic fallback

Labels: type:feature, area:nav, size:M, risk:low, overnight

```agent-meta
id: T-112
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-011]
depends_on: [T-110, T-111]
area: nav
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/nav/guidance/**
  - app/src/main/assets/**
  - app/src/test/**/core/nav/guidance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceExtraction*'
```

## Goal
Next-turn data comes from the navigation app's notification, and a format change is fixed by a rule update.

## Acceptance criteria
- [ ] Every fixture from T-110 yields its expected manoeuvre, distance and road (REQ-NAV-010).
- [ ] Rules are a versioned data file separate from code; a test shows a rule-only change fixing a deliberately broken fixture (REQ-NAV-011).
- [ ] An app without a rule goes through the generic rule or is reported as "does not provide guidance" (REQ-NAV-011).

## Out of scope
New fixtures. Rendering.

## Notes
Do not invent notification formats; use only T-110 fixtures.
