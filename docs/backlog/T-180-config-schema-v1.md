# [system] Define configuration schema v1 and round-trip it

Labels: type:feature, area:system, size:M, risk:med, overnight

```agent-meta
id: T-180
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-062]
depends_on: [T-012, T-036, T-041]
area: system
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/backup/**
  - app/src/test/**/core/state/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigSchema*'
```

## Goal
One versioned, data-only file holds the whole launcher configuration, so a unit can be restored after a reflash or replacement.

## Acceptance criteria
- [ ] Schema v1 covers pages, dock, slots, hidden apps, default apps, settings values, theme selection, performance level, enabled plugins with launcher-side settings, a type marker and the schema version (REQ-CORE-060).
- [ ] Encoder and decoder per ADR-0011; JVM round-trip test: decode(encode(x)) equals x for randomized configurations (REQ-CORE-060).
- [ ] No field for launch history, permission grants or device identifiers; a test builds a configuration with T-041 history present and asserts the output contains none of it (REQ-CORE-062; REQ-CORE-036 in `shell-and-first-run.md`).
- [ ] App references are package and activity names only; no intent URIs (REQ-CORE-062).

## Out of scope
Import validation (T-181), migration (T-182), file picker (T-186).

## Notes
Evidence: CarWebGuru `.cwg` one-file backup (`docs/research/carwebguru.md` section 2); AGAMA settings save 5.0.2 (`docs/research/agama.md`).
