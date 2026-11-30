# [core] Commit an edit session as one durable write

Labels: type:feature, area:core, size:S, risk:med, overnight

```agent-meta
id: T-037
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-023]
depends_on: [T-013, T-036]
area: core
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/layout/**
  - app/src/test/**/core/state/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutCommit*'
```

## Goal
A power cut during or right after Done never leaves half an edit on home.

## Acceptance criteria
- [ ] Commit writes the whole session through the T-013 `StateStore` in one call (REQ-CORE-023).
- [ ] JVM test with the in-memory store failing at each write step: reload returns the pre-session or full post-session layout, never a mix (REQ-CORE-023).
- [ ] The commit API does no I/O on the caller's thread, so home never blocks on it (NFR-PERF-009).

## Out of scope
The atomic file mechanism itself (T-013).

## Notes
None.
