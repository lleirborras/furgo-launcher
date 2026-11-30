# [core] Build the settings registry with depth check and search

Labels: type:feature, area:core, size:M, risk:low, overnight

```agent-meta
id: T-044
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-050, REQ-CORE-051]
depends_on: [T-001, T-002]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/settings/**
  - app/src/test/**/core/state/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsRegistry*'
```

## Goal
Every setting is shallow, explained in place and findable by search, including settings added later by features and plugins.

## Acceptance criteria
- [ ] Entries carry id, section path, title, one-line explanation, synonyms and an owner (launcher feature or plugin id) (REQ-CORE-050, REQ-CORE-051).
- [ ] Registration rejects an entry deeper than two levels or without an explanation; a JVM test walks the registry (REQ-CORE-050).
- [ ] Search over title, explanation and synonyms, case- and diacritic-insensitive; searching an entry's title returns it first (REQ-CORE-051).
- [ ] Plugin entries are grouped under one plugins section and are searchable (REQ-CORE-051).

## Out of scope
Settings screens (T-070); value storage per setting.

## Notes
Reuse the T-042 normalizer if it has merged; otherwise extract it in whichever issue merges second. Evidence: `docs/research/user-pain-points.md` Rank 8; `docs/research/carwebguru.md` section 11.
