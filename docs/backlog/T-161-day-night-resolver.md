# [system] Resolve day or night from the chosen source with delay and override

Labels: type:feature, area:system, size:M, risk:low, overnight

```agent-meta
id: T-161
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-100, REQ-SYS-101, REQ-SYS-102, REQ-SYS-103]
depends_on: [T-160]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/daynight/**
  - app/src/test/**/core/system/daynight/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DayNight*'
```

## Goal
The screen is dark at night and bright by day from whichever source the user trusts, does not flicker in tunnels, and can be overridden in one action.

## Acceptance criteria
- [ ] Sources: sun times, schedule, system dark setting, provider illumination; illumination listed only when a provider reports it (REQ-SYS-100).
- [ ] With no stored location, sun-times mode falls back to schedule and raises "no location yet" (REQ-SYS-101).
- [ ] Signal sources switch only after the value is stable for the delay (REQ-SYS-102).
- [ ] Override holds until the next opposite automatic transition, the next start path, or return to Automatic (REQ-SYS-103).
- [ ] A fresh install resolves to Night; each of the modes Day, Night and Auto resolves as set (verifies REQ-UX-010 and the mode set of REQ-UX-011 in `docs/specs/design-language.md`).

## Out of scope
Applying theme tokens (T-164); brightness (T-163).

## Notes
Evidence: `docs/research/user-pain-points.md` Rank 9; `docs/research/stradaos.md` theming. Illumination is an optional injected input: this issue implements nothing from ADR-0007 (accepted) and tests the source list with and without a fake illumination provider. On stock units it is absent.
