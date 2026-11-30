# [system] Add reusable wake-scenario commands

Labels: type:chore, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-032
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-008, REQ-ENG-016]
depends_on: [T-009]
area: system
size: M
risk: med
overnight: false
files_hint:
  - tools/wake/**
verify:
  - tools/wake/scenario.sh self-test
  - tools/wake/scenario.sh screen-cycle --home-package auto
  - tools/wake/scenario.sh process-death --home-package auto
```

## Goal
Every feature test that must survive an ignition cycle drives the same approximation of the three wake outcomes instead of scripting its own.

## Acceptance criteria
- [ ] `screen-cycle` turns the screen off and on and checks the home process ID is unchanged and the home activity is resumed (REQ-ENG-008).
- [ ] `process-death` starts another app, kills the home process, sends HOME, and checks a new process ID and the home activity resumed (REQ-ENG-008).
- [ ] `reboot` reboots a local emulator, waits for boot, and checks the home activity resumed; documented as local-only (REQ-ENG-008).
- [ ] Each command accepts an optional instrumented assertion to run afterwards and fails if it fails (REQ-ENG-008).
- [ ] `--home-package auto` resolves the current default home, so the commands work against the emulator's stock launcher before this project's home exists (REQ-ENG-008).
- [ ] Each command exits non-zero on failure or when no device is attached; `self-test` checks argument and output parsing without a device (REQ-ENG-016).

## Out of scope
Layout persistence assertions (T-073). Real MCU sleep.

## Notes
needs-human: verify lines 2 and 3 need a running emulator; preflight item 2 reports no AVD on the run machine. T-073 and T-197 call these commands.
