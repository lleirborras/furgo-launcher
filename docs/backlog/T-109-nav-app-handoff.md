# [nav] Choose the navigation app and open it without losing the route

Labels: type:feature, area:nav, size:S, risk:low, overnight

```agent-meta
id: T-109
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-001, REQ-NAV-002]
depends_on: [T-025, T-084]
area: nav
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/nav/handoff/**
  - app/src/test/**/core/nav/handoff/**
  - app/src/main/**/platform/nav/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NavHandoff*'
```

## Goal
The driver's navigation app is one tap from home and comes back with its route.

## Acceptance criteria
- [ ] With a chosen fake package the tile state carries its launch target; with none it shows "choose navigation app" (REQ-NAV-001).
- [ ] Tapping the unset tile opens the REQ-CORE-044 chooser when the T-025 policy allows setup and not when it blocks setup (REQ-NAV-001).
- [ ] The launch intent uses the same flags as a normal launcher icon tap, asserted in a Robolectric test (REQ-NAV-002).

## Out of scope
The chooser and first-run flow (T-068). The emulator route-preservation test (tester, acceptance source set).

## Notes
Evidence: AGAMA pairs a user-chosen navigator with its home widget (`docs/research/agama.md`, manual 4.12). Handoff and route preservation are not researched (`_gap-check.md`, "Navigation and maps handoff"), so the flag rule is a hypothesis checked in T-116.
