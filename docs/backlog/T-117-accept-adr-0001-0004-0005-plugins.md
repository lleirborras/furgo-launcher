# [plugins] Accept ADR-0001, ADR-0004 and ADR-0005: plugin transport, AppWidget hosting, signal broker

Labels: type:adr, area:plugins, size:S, risk:med, needs-human

```agent-meta
id: T-117
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-101, REQ-PLUG-121, REQ-PLUG-122, REQ-PLUG-133]
depends_on: []
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0001-plugin-extensibility.md
  - docs/specs/adr/0004-appwidget-host-containment.md
  - docs/specs/adr/0005-signal-broker.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0001-plugin-extensibility.md
  - grep -q '^Status:.accepted' docs/specs/adr/0004-appwidget-host-containment.md
  - grep -q '^Status:.accepted' docs/specs/adr/0005-signal-broker.md
```

## Goal
The owner accepts the plugin transport, the AppWidget isolation option and the broker placement with its canonical units, so plugin, widget and vehicle work can start without guessing.

## Acceptance criteria
- [ ] ADR-0001 is accepted: IPC transport per plugin type, SDK module layout, the corrected AppWidget statement, and the 500 ms default deadline (REQ-PLUG-121, REQ-PLUG-122, REQ-PLUG-133).
- [ ] ADR-0004 is accepted: the AppWidget isolation option per API level (REQ-PLUG-101).
- [ ] ADR-0005 is accepted: broker placement, refresh classes, staleness and delivery caps, canonical units of the vehicle signal set.
- [ ] If spike T-119 has results, ADR-0004 points 2 to 4 reflect them.

## Out of scope
Code. Budget numbers other than the deadline.

## Notes
needs-human: owner acceptance; ADR-0001 states the three are accepted together. Replaces draft D-PLUG-01. Evidence: `docs/research/plugin-and-widget-architecture.md` sections 4 and 9; `_gap-check.md` contradiction "Plugin isolation versus widgets".
