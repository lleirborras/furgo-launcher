# [system] Spike: test chained app starts on API 29+ units for the autostart chain

Labels: type:spike, area:system, size:S, risk:high, needs-human

```agent-meta
id: T-177
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-012]
depends_on: [T-031]
area: system
size: S
risk: high
overnight: false
files_hint:
  - docs/specs/test-plans/system-autostart-feasibility.md
verify:
  - test -s docs/specs/test-plans/system-autostart-feasibility.md
```

## Goal
Find out whether the launcher can start a second and third app after the first one has taken the foreground, and bring itself back to front, on API 29+ units, with and without the overlay permission.

## Acceptance criteria
- [ ] For each API 29+ reference unit: result of starting app 2 and app 3 after app 1 is in front, without and with `SYSTEM_ALERT_WINDOW` (REQ-SYS-020, REQ-SYS-021).
- [ ] Result of the launcher bringing itself to front after start, without and with the overlay permission (REQ-SYS-012).
- [ ] Architect and security-reviewer note whether asking for the overlay permission is acceptable (HD-12).

## Out of scope
Accessibility-service workarounds.

## Notes
needs-human: device test plus a permission decision. Basis: `docs/research/android-platform-headunits.md` 2.4 (blocked background starts only log a line), 7.1 (overlay disabled on Go configurations). Risk high because the feature may be impossible on some units.
