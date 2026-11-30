# [core] Build settings screens with search and the status list

Labels: type:feature, area:core, size:M, risk:low, needs-human

```agent-meta
id: T-070
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-050, REQ-CORE-051, REQ-CORE-052, REQ-CORE-053, REQ-CORE-036]
depends_on: [T-043, T-044, T-045, T-055]
area: core
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/settings/**
  - app/src/test/**/ui/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner finds and changes any setting in a few taps while parked, and sees at once what is not working and why.

## Acceptance criteria
- [ ] Screens are generated from the T-044 registry; no entry deeper than two levels; explanations in place (REQ-CORE-050).
- [ ] Search opens the matching setting directly (REQ-CORE-051).
- [ ] Settings follow the gate: blocked controls dimmed with the message; a block closes settings keeping saved values (REQ-CORE-052).
- [ ] Status list at the top from T-045 (REQ-CORE-053).
- [ ] "Clear launch history" action (REQ-CORE-036).

## Out of scope
Unit check screen (T-071), backup screens (T-186), performance screens (T-173), row design pass (T-174).

## Notes
needs-human: rendered UI needing designer review. Evidence: `docs/research/user-pain-points.md` Rank 8; `docs/research/carwebguru.md` section 11 (settings complaints).
