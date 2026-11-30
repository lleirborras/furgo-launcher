# [infra] Document sideload install steps for fast start and notification access

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-248
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-043]
depends_on: [T-001]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - docs/install.md
verify:
  - grep -q "bg-dexopt" docs/install.md
```

## Goal
Installers know how to make a sideloaded launcher start fast and how to enable notification access on Android 13.

## Acceptance criteria
- [ ] `docs/install.md` contains `cmd package compile -r bg-dexopt` with the check through `dumpsys package dexopt` (REQ-ENG-043).
- [ ] It contains the Android 13 "Allow restricted settings" step before granting notification access (REQ-ENG-043).

## Out of scope
Store installs.

## Notes
needs-human: owner is the documenter (`docs/install.md`), not the overnight builder. Evidence: `docs/research/performance-low-end-android.md` 3.6; `docs/research/android-platform-headunits.md` 6.7. Split from draft D-ENG-35.
