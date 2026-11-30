# [system] Spike: confirm default-home detection on API 26 to 28 units and accept ADR-0008

Labels: type:spike, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-030
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-011]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/system-default-home-api26-28.md
  - docs/specs/adr/0008-default-home-detection.md
verify:
  - test -s docs/specs/test-plans/system-default-home-api26-28.md
  - grep -q '^Status:.accepted' docs/specs/adr/0008-default-home-detection.md
```

## Goal
Establish a sourced, tested way to detect the default home and send the user to the right screen on Android 8 and 9 units, the likeliest budget versions.

## Acceptance criteria
- [ ] Official documentation for the pre-API-29 route is cited, or its absence is stated (REQ-SYS-011).
- [ ] The resolve-based detection and settings route of ADR-0008 are tried on at least one API 26 to 28 unit; the result is recorded with unit model and firmware (REQ-SYS-011).
- [ ] ADR-0008 is accepted, or revised and then accepted, from that result.

## Out of scope
API 29+ role request (already sourced). Privileged or root methods.

## Notes
needs-human: research gap (`docs/research/android-platform-headunits.md` Gaps item 8; `_gap-check.md` contradiction "Default launcher persistence") plus a device test. Researcher first, then tester; the owner accepts the ADR.
