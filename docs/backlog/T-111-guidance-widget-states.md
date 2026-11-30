# [nav] Model the guidance widget states, throttle and truncation

Labels: type:feature, area:nav, size:M, risk:low, overnight

```agent-meta
id: T-111
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-012, REQ-NAV-013, REQ-NAV-014, REQ-NAV-015]
depends_on: [T-045, T-084]
area: nav
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/nav/guidance/**
  - app/src/test/**/core/nav/guidance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceState*'
```

## Goal
The guidance widget always shows a state the driver can read in a glance, including when there is nothing to show.

## Acceptance criteria
- [ ] States: not connected, waiting for guidance, guiding, app does not provide guidance; transitions driven by a parsed-guidance input and the access state (REQ-NAV-010, REQ-NAV-012).
- [ ] Redraw-relevant updates are limited to one per second; text fields are single-line truncated (REQ-NAV-013).
- [ ] Removal of guidance leaves "guiding" within 2 s of simulated time; a tap in any state yields the navigation launch target (REQ-NAV-014).
- [ ] Guidance start and end emit "show guidance" and "restore" signals for the home area, suppressed when the setting is off (REQ-NAV-015).

## Out of scope
Extraction from notifications (T-112). Rendering (T-113).

## Notes
The parsed-guidance input is a plain data type defined here; T-112 produces it. Evidence: AGAMA and CarWebGuru read turn guidance from notifications (`docs/research/agama.md`, `docs/research/carwebguru.md`).
