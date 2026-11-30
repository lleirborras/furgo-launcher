# [core] Apply the settings root, row and performance screen design

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-174
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-130, REQ-UX-131, REQ-UX-132, REQ-UX-133]
depends_on: [T-055, T-070, T-173]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/settings/**
  - app/src/test/**/ui/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The settings screens of T-070 and the performance screen of T-173 use 80 dp rows, an explanation per row, the root order of REQ-UX-130, and the capability list from the registry.

## Acceptance criteria
- [ ] Depth from home is 2 for every setting, there are at most 8 categories plus the plugins section, rows are at least 80 dp, and the search field is absent when restricted (REQ-UX-130).
- [ ] A test over the settings registry fails when a row lacks a description string (REQ-UX-131).
- [ ] Selecting each level shows the capability list from a fake registry with provisional entries marked; a fake recommender result shows Apply and Keep and the level changes only on Apply (REQ-UX-132).
- [ ] "About and diagnostics" opens the unit check screen of REQ-SYS-230, which shows "reported by device" next to RAM and Android version; no settings screen renders those fields itself (REQ-UX-133).
- [ ] Every settings screen is registered as Tier P and shows a visible Back control (verifies REQ-UX-004 and REQ-UX-019 of `docs/specs/design-language.md`).

## Out of scope
What Recommend measures and what each level enables (T-168, T-175); the diagnostics contents (T-071).

## Notes
needs-human: rendered UI needing designer review; level contents are undefined until measured. The category list is a proposal.
