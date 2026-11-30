# [core] Give every screen one restricted value from the driving state

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-026
spec: docs/specs/design-language.md
requirements: [REQ-UX-024]
depends_on: [T-023, T-024]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/driving/restriction/**
  - app/src/test/**/core/driving/restriction/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RestrictedValue*'
```

## Goal
One function gives the single "restricted" value every screen reads, from the driving state and the manual Driving switch.

## Acceptance criteria
- [ ] A table test over Parked, Stopped, Moving, Unknown x the Unknown mapping (as Parked, as Moving) x manual switch (off, on) returns the value decided in T-023 for all 16 rows (REQ-UX-024).
- [ ] The manual switch on forces true in every row (REQ-UX-024).
- [ ] A scan test shows no `ui` package reads the driving state directly (REQ-UX-024).

## Out of scope
Computing the driving state, hysteresis and the Unknown default (T-024); the setup-action policy (T-025).

## Notes
The Stopped row and the manual Driving switch follow the T-023 decision; the builder does not choose them. The Stopped mapping is a fixed decision, not a user setting; the `design/language.md` section 6 options and the DS-51 constraint are in the T-023 brief.
