# [plugins] Add the signal declaration schema and its validator

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-120
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-200]
depends_on: [T-001, T-002, T-117]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/catalogue/**
  - app/src/test/**/core/signals/catalogue/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SignalDeclaration*'
```

## Goal
Widgets and providers share one list of named signals; this issue builds the shape of that list and the checks on it, so the real list can be filled in without new code.

## Acceptance criteria
- [ ] A signal declaration type holds ID, value type, refresh class and label, plus canonical unit and range for numeric signals (REQ-PLUG-200).
- [ ] A validator fails on a duplicate ID, a missing required field, or a numeric signal without exactly one unit and a range; tests run it against a test-fixture table only (REQ-PLUG-200).

## Out of scope
The production signal list (T-123). Unit conversion (T-121). Parsing a catalogue file. OBD PID mapping.

## Notes
Fixture IDs in tests must be clearly test-only (for example `test.speed`). The conversion part of draft D-PLUG-03 moved to T-121.
