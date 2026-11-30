# [widgets] Mark demo and simulated values on every widget

Labels: type:feature, area:widgets, size:S, risk:med, needs-human

```agent-meta
id: T-156
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-015]
depends_on: [T-058, T-127, T-150]
area: widgets
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/widgets/**
  - app/src/test/**/screenshot/**
verify:
  - ./gradlew :app:testDebugUnitTest
```

## Goal
A driver can always tell a demo or simulated value from live vehicle data.

## Acceptance criteria
- [ ] Source identity (including the "simulated" quality of REQ-PLUG-231) travels from the simulator or replay source to the widget model (REQ-ENG-015).
- [ ] Each vehicle and signal widget fed by the simulated source shows the designer's demo marker in a screenshot test (REQ-ENG-015).
- [ ] The same widget fed by a non-demo fake source shows no marker (REQ-ENG-015).

## Out of scope
The simulated provider itself (T-127).

## Notes
needs-human: needs the designer's marker design.
