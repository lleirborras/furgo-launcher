# [infra] Add head-unit emulator profile definitions and an AVD creation script

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-009
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-001, REQ-ENG-002, REQ-ENG-003, REQ-ENG-004, REQ-ENG-016]
depends_on: [T-001]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - tools/avd/**
verify:
  - tools/avd/hu-avd.sh check
  - tools/avd/hu-avd.sh create --dry-run hu-1024x600-a
```

## Goal
Every developer, CI runner and overnight agent can create the same head-unit-shaped emulators from checked-in definitions.

## Acceptance criteria
- [ ] Profile definition files exist for 1024x600, 1280x720, 1920x720 and 2400x900 landscape, each at two densities, at API 29 (REQ-ENG-001, REQ-ENG-002).
- [ ] Profiles exist for 800x480 and 1280x480 (REQ-ENG-004).
- [ ] A 1 GB RAM variant of the 1024x600 profile exists and its definition carries a `functional-only` flag (REQ-ENG-003).
- [ ] Every density has a `provenance` field set to `hypothesis` (REQ-ENG-002).
- [ ] `hu-avd.sh check` exits non-zero when any definition lacks resolution, density, provenance, RAM, API level or system image, and zero on the committed files (REQ-ENG-001, REQ-ENG-016).
- [ ] `hu-avd.sh create --dry-run <profile>` prints the exact `avdmanager` and config commands it would run (REQ-ENG-001).
- [ ] A README in `tools/avd/` states how to verify a created AVD with `adb shell wm size` and `adb shell wm density` (REQ-ENG-001).

## Out of scope
Profiles for the minimum SDK level (added once ADR-0003 fixes it). CI wiring. Real density values.

## Notes
needs-human: the builder allowlist (`scripts/overnight/lib/claude.mjs`) runs only `./gradlew`, `git`, `ls`, `cat`, `find`, `grep` and `test`, so a builder cannot run the `tools/avd/hu-avd.sh` verify lines. A supervised run or an allowlist change makes it eligible. Density values are hypotheses (`docs/research/android-platform-headunits.md` 9.7). Placed under `tools/` because `scripts/` is a protected path. T-058 and T-059 read these profiles.
