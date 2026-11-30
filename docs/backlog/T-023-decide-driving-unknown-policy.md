# [system] Decide the Unknown driving-state policy, the first-run exemption and the Stopped treatment

Labels: type:adr, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-023
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-121]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - PLAN.md
verify:
  - grep -q 'HD-10' PLAN.md
```

## Goal
The owner settles how the launcher behaves when it does not know whether the car moves, so setup surfaces are neither open while driving nor locked in a garage.

## Acceptance criteria
- [ ] Decision recorded in `PLAN.md` Decisions with the tag HD-10: whether Unknown counts as Parked or Moving for setup surfaces (REQ-SYS-121).
- [ ] Decision on the first-run exemption (REQ-CORE-054 in `shell-and-first-run.md`, spec open question 1).
- [ ] Decision on whether Stopped counts as restricted for setup surfaces, choosing between the options in `docs/specs/design/language.md` section 6 (REQ-SYS-123).
- [ ] The analyst updates the three specs to match.

## Brief for the owner
- Unknown, two recommendations: the system analyst and the media spec recommend Unknown = Moving for setup surfaces (`boot-resume-and-system-behavior-display-and-driving.md` open question 1; `media-phone-navigation.md` decisions); the designer recommends Unknown = Parked with the manual Driving switch (`design-language.md` open question 2). AAOS fails open (`driver-ux-and-safety.md` DS-52); StradaOS assumes moving when speed is unknown (`stradaos.md` feature idea 16).
- Stopped, research constraint: `driver-ux-and-safety.md` DS-51, "stopped may allow more than moving but not video or setup". Stopped includes a red light.
- Speed-only units report Stopped at zero speed and never Parked (REQ-VEH-011). If Stopped stays restricted, the escape is the passenger override (REQ-SYS-124, REQ-UX-032), not unlocking setup in Stopped.
- Until this issue closes, the specs default to Stopped restricted for setup (REQ-UX-024).

## Out of scope
Code.

## Notes
needs-human: owner decision (`docs/specs/decisions-needed.md` HD-10). On stock units Unknown is common because no handbrake or gear source exists (ADR-0007). Blocks T-026 and T-043.
