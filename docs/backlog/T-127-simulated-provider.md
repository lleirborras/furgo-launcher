# [plugins] Add the simulated provider with deterministic scenarios

Labels: type:feature, area:plugins, size:M, risk:low, overnight

```agent-meta
id: T-127
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-202, REQ-PLUG-231, REQ-PLUG-234]
depends_on: [T-125]
area: plugins
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/sim/**
  - app/src/test/**/core/signals/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Simulated*'
```

## Goal
Widgets, the broker and every later issue can be tested without a car, with the same contract real providers use.

## Acceptance criteria
- [ ] The simulated provider reports a configurable list of supported signals; signals not in the list are absent from its capability answer and never sent (REQ-PLUG-202).
- [ ] Scenarios exist for steady values, ramps, out-of-range values, stale gaps, source offline and provider crash (REQ-PLUG-231).
- [ ] Two runs with the same seed produce identical sample sequences (REQ-PLUG-231).
- [ ] Every sample carries the simulated quality flag (REQ-PLUG-231).
- [ ] The provider emits each status (connected, connecting, not set up, adapter offline, ignition off, custom reason) on script, and the broker passes it to subscribers (REQ-PLUG-234).

## Out of scope
Developer-settings toggle and release-build exclusion. Recorded-log replay (T-128).

## Notes
Runs in the launcher process because it is launcher-owned code, not a third-party plugin (architecture.md section 4).
