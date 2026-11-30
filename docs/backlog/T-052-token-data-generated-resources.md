# [design] Generate platform resources from one token data source

Labels: type:feature, area:design, size:M, risk:low, overnight

```agent-meta
id: T-052
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-002, REQ-UX-005, REQ-UX-010]
depends_on: [T-051]
area: design
size: M
risk: low
overnight: true
files_hint:
  - design/tokens/**
  - app/src/main/**/ui/theme/**
  - app/src/test/**/ui/theme/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TokenData*'
  - ./gradlew :app:assembleDebug
```

## Goal
The values of `docs/specs/design/tokens.md` exist as one data source for night and day, and platform resources or constants are generated from it.

## Acceptance criteria
- [ ] The data holds every color role, spacing, size, type, radius and motion token of tokens.md for night and day (REQ-UX-001).
- [ ] A test fails when a spacing or size value is not a multiple of 8, apart from the listed exceptions (REQ-UX-002).
- [ ] A test fails when a text style is below 24 sp or below weight 400 (REQ-UX-005).
- [ ] Generated output is rebuilt by the build and not edited by hand.
- [ ] The token data marks the Night set as the default, and a test resolves a fresh install to the Night token set (REQ-UX-010).

## Out of scope
Components, screens, theme plugin loading.

## Notes
Format and generator per the T-051 ADR; the dependency on T-051 keeps this from starting before acceptance.
