# [system] Accept ADR-0014 and decide the release channel and signing-key custody

Labels: type:adr, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-240
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-210, REQ-SYS-211, REQ-SYS-212]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0014-release-channel-self-update.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0014-release-channel-self-update.md
```

## Goal
Decide where updates come from, the feed format, how an APK reaches the system installer, and who holds the key, so self-update and signed releases can be built.

## Acceptance criteria
- [ ] HD-11 answered: release host and feed, signing-key custody (REQ-SYS-210).
- [ ] ADR-0014 has `Status: accepted`: install hand-off method, behaviour on units that hide "install unknown apps", signature-check method (REQ-SYS-211, REQ-SYS-212).

## Out of scope
Store listings.

## Notes
needs-human: depends on `PLAN.md` open question 4 (distribution) and signing, which the workflow reserves for the human. Update and distribution were not researched (`_gap-check.md`). Replaces draft D-SYS-28.
