# [system] Record start-path, wake, default-home and cover behavior on the reference units

Labels: type:spike, area:system, size:M, risk:low, needs-human

```agent-meta
id: T-031
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-001, REQ-SYS-002, REQ-SYS-010, REQ-SYS-040, REQ-SYS-041]
depends_on: []
area: system
size: M
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/system-start-paths-results.md
verify:
  - test -s docs/specs/test-plans/system-start-paths-results.md
```

## Goal
Learn, per reference unit, which wake outcome happens after short and long parking, whether the stock launcher comes back, whether the launcher is killed under a navigation app, and what is on screen when the reverse camera closes.

## Acceptance criteria
- [ ] For each reference unit: wake outcome (resume, fresh state, cold boot) after 1 minute, 1 hour and overnight off, with how it was observed (REQ-SYS-001, REQ-SYS-002).
- [ ] Whether the stock launcher appears first at boot and at wake while another launcher is default (REQ-SYS-010).
- [ ] Whether a launcher process survives 10 minutes behind a navigation app, from `dumpsys activity` or process id comparison (REQ-SYS-040).
- [ ] Reverse engaged during wake and during normal use: launcher state after the camera closes (REQ-SYS-041).
- [ ] Which signals distinguish boot or wake from a Home press on that unit (spec open question 4).

## Out of scope
Code changes. Vendor broadcast reverse engineering.

## Notes
needs-human: requires real head units, ACC switching and a rear camera on the reverse trigger. Any installed launcher (the stock one or a test build) can be observed, so this does not wait for the home screen. Basis: `docs/research/android-platform-headunits.md` open questions 1 to 3; `docs/research/performance-low-end-android.md` open question 8.
