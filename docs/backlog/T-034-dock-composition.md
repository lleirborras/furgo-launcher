# [core] Compute dock capacity and composition

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-034
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-106]
depends_on: [T-001, T-002]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/dock/**
  - app/src/test/**/core/state/dock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DockComposition*'
```

## Goal
A pure function returns the dock item list for a given length, the pinned apps, the Recent app, the page count, and whether a voice assistant resolves.

## Acceptance criteria
- [ ] Capacity is `floor((length + 24) / 104)` capped at 9; for the six sizes in screens.md section 2 it returns 9, 9, 9, 3, 3, 3 slots (REQ-UX-106).
- [ ] Apps, Mute and Quick settings are present in every result; the page switcher is present at regular sizes when there is more than one page, and at compact sizes the result flags the page control for Home placement, never for quick settings (REQ-UX-106).
- [ ] No result contains a Day/Night item; at R-1024 with Voice, Recent and two pages the result holds at least 3 pinned apps (REQ-UX-106).
- [ ] When space is short, items drop in the order pinned apps from the end, Recent, Voice (REQ-UX-106).
- [ ] Voice is absent when no assistant resolves; dropped pinned apps are returned so home can show them as cells (REQ-UX-106).

## Out of scope
Drawing; the launch history behind Recent (T-041); the dock data model (T-036).

## Notes
Order and drop rule are hypotheses from the designer (`docs/specs/design/screens.md`).
