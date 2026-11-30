# [plugins] Device test: provider survival, widget restore and bind grant across sleep

Labels: type:spike, area:plugins, size:S, risk:med, needs-human

```agent-meta
id: T-159
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-235]
depends_on: [T-140, T-147]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/plugins-head-unit.md
verify:
  - test -s docs/specs/test-plans/plugins-head-unit.md
```

## Goal
Confirm on the user's head unit that providers and widgets survive a navigation app in front and an ignition cycle.

## Acceptance criteria
- [ ] The sample provider with its foreground service keeps delivering for 10 minutes with a navigation app in front (REQ-PLUG-235).
- [ ] Widget layout restore and rebind after ignition-off sleep (REQ-PLUG-002, REQ-PLUG-004) and bind-grant validity (REQ-PLUG-011) are checked in the same session.
- [ ] Results are recorded per unit model and real Android version (REQ-PLUG-235).

## Out of scope
Fixes found by the test (new issues).

## Notes
needs-human: real head unit required. The tester writes the checklist; the user runs it. Research gaps: `plugin-and-widget-architecture.md` open questions 2 and 3, `android-platform-headunits.md` section 4.
