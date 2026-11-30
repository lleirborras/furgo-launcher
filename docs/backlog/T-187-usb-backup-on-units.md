# [system] Verify export and import through the system file picker on real units

Labels: type:spike, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-187
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-068]
depends_on: [T-186]
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/shell-backup-hands-on.md
verify:
  - test -s docs/specs/test-plans/shell-backup-hands-on.md
```

## Goal
Confirm that a full backup can be written to and read from a USB stick on the owner's units, or learn that a fallback is needed.

## Acceptance criteria
- [ ] On each owned unit the system file picker opens, shows the USB stick, and export and import complete (REQ-CORE-060).
- [ ] Same with networking off (REQ-CORE-068).
- [ ] If the picker is missing or cannot reach USB, the firmware version and failure are recorded and an architect question is raised for a fallback.

## Out of scope
Implementing a fallback.

## Notes
needs-human: real head units and a USB stick. Assumption under test: `shell-backup-and-sharing.md` Assumptions.
