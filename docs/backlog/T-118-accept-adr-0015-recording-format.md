# [plugins] Accept ADR-0015: signal recording and replay format

Labels: type:adr, area:plugins, size:S, risk:low, needs-human

```agent-meta
id: T-118
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-232]
depends_on: []
area: plugins
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/adr/0015-signal-recording-format.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0015-signal-recording-format.md
```

## Goal
One recording format, so a drive captured on a unit reproduces a field bug in CI.

## Acceptance criteria
- [ ] ADR-0015 has `Status: accepted`: JSON Lines with a provenance header, versioned, covering signal samples and the extension for raw OBD lines and adapter events (REQ-PLUG-232; REQ-VEH-016).

## Out of scope
Code.

## Notes
needs-human: owner acceptance of an ADR. Answers data-provider open question 3 and vehicle open question 5.
