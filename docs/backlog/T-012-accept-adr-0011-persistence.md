# [system] Accept ADR-0011: launcher state persistence and config file format

Labels: type:adr, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-012
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-004]
depends_on: [T-002]
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0011-config-file-format.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0011-config-file-format.md
```

## Goal
One accepted decision on how launcher state and backup files are stored, written atomically and versioned, so the store, migration and backup issues can be built unattended.

## Acceptance criteria
- [ ] ADR-0011 has `Status: accepted` and covers storage mechanism, atomic-write method, last-good copy and schema version field (REQ-SYS-004).
- [ ] It states the backup and share file encoding, type marker, schema version, size cap, extension and MIME type (REQ-CORE-060, REQ-CORE-063 in `shell-backup-and-sharing.md`).
- [ ] It names any library it adds, and that library is on the accepted ADR-0012 allow-list.

## Out of scope
Any code.

## Notes
needs-human: owner acceptance of an ADR (`decisions-needed.md` HD-03). Merges drafts D-SYS-01 and D-CORE-02. Evidence for the need: `docs/research/user-pain-points.md` Rank 7 (settings, layout and trip data reset themselves).
