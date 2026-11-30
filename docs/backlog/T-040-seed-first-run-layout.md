# [core] Seed the first-run layout from default apps and found vendor apps

Labels: type:feature, area:core, size:M, risk:low, overnight

```agent-meta
id: T-040
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-004, REQ-CORE-044]
depends_on: [T-036, T-038]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/seed/**
  - app/src/test/**/core/state/seed/**
  - app/src/main/assets/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutSeeder*'
```

## Goal
The first home screen already holds the driver's navigation and media apps and the unit's radio, phone, camera and projection apps, instead of an empty grid.

## Acceptance criteria
- [ ] Inputs: catalog, chosen navigation and media apps, standard intent handlers (from a fake resolver), a vendor package table (data file), a template. Output: a layout (REQ-CORE-004, REQ-CORE-044).
- [ ] Lookup order per item: vendor table, then standard intent handler, then label match; items not found are not placed; JVM tests cover each path (REQ-CORE-004).
- [ ] With an empty catalog the result holds only the drawer entry and settings, with no empty or broken slots (REQ-CORE-004).
- [ ] The vendor table format carries an evidence label and source per entry; it ships with no real vendor entries; tests use fixture entries (REQ-CORE-004; table shared with REQ-MEDIA-021).

## Out of scope
Real vendor package names (T-076). Setup screens (T-068).

## Notes
The standard intents behind "navigation", "media" and "phone" are passed in as data; which intents to use is marked `unverified` in the spec and is for the architect to confirm. No research source lists vendor package names.
