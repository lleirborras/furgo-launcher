# [plugins] Add a replay provider for recorded signal logs

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-128
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-232]
depends_on: [T-118, T-127]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/sim/**
  - app/src/test/**/core/signals/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ReplayProvider*'
```

## Goal
A recording from a real unit reproduces a field bug in CI.

## Acceptance criteria
- [ ] The reader parses the ADR-0015 format, rejects an unknown major version with a clear error, and requires the provenance header (REQ-PLUG-232).
- [ ] A 60 s synthetic recorded log replays into the broker with the recorded sequence and timing within the configured tolerance under a fake clock (REQ-PLUG-232).

## Out of scope
Recording on the unit (T-196).

## Notes
The draft was needs-human because the format was open; ADR-0015 (accepted in T-118) now fixes it.
