# [system] Store launcher state with atomic writes and a last-good copy

Labels: type:feature, area:system, size:M, risk:med, overnight

```agent-meta
id: T-013
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-004]
depends_on: [T-001, T-002, T-012, T-250]
area: system
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/store/**
  - app/src/test/**/core/state/store/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*StateStore*'
```

## Goal
Layout and settings survive a power cut at any moment: load returns either the old or the new complete state, and a corrupt primary copy falls back to the last good copy.

## Acceptance criteria
- [ ] Writes follow ADR-0011 (temp file, sync, rename, last-good copy) behind the `StateStore` and `FileSystem` interfaces of architecture.md section 14 (REQ-SYS-004).
- [ ] A test interrupts a write at every byte boundary of a sample state through the in-memory file system and load returns either the previous or the new state (REQ-SYS-004).
- [ ] A corrupted primary copy loads the last good copy and emits one fallback event (REQ-SYS-004).
- [ ] Writes are coalesced with the ADR-0011 debounce and never run on the caller's thread.

## Out of scope
Schema migration (T-014). Backup and restore to USB (T-180 onward).

## Notes
Evidence: `docs/research/user-pain-points.md` Rank 7.
