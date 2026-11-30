# [plugins] Fail CI on incompatible SDK API or IPC changes

Labels: type:chore, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-247
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-054]
depends_on: [T-142, T-246]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
verify:
  - ./gradlew :plugin-sdk:apiCheck
```

## Goal
A plugin that works today keeps working after an SDK minor release.

## Acceptance criteria
- [ ] A committed API dump of the SDK's public surface; removing or changing a public signature fails the check (REQ-ENG-054).
- [ ] A test pins every IPC transaction code and parcelable field; renumbering or removing one fails (REQ-ENG-054).
- [ ] Adding a method passes (REQ-ENG-054).

## Out of scope
Version bump automation. Run-time protocol version check (T-130).

## Notes
needs-human: the API-dump tool is a new dependency needing an ADR-0012 entry. The task name is a proposal.
