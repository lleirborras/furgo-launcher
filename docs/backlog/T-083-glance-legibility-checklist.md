# [design] Run the head-unit legibility and glance checklist

Labels: type:spike, area:design, size:M, risk:med, needs-human

```agent-meta
id: T-083
spec: docs/specs/design-language.md
requirements: [REQ-UX-007, REQ-UX-031]
depends_on: [T-060, T-061]
area: design
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/design-glance-and-legibility.md
verify:
  - test -s docs/specs/test-plans/design-glance-and-legibility.md
```

## Goal
Run the checks the sources require and automation cannot do, and record results per reference unit.

## Acceptance criteria
- [ ] For each reference unit the result file records the reported density and a ruler measurement of the 76 dp target in millimetres (REQ-UX-007).
- [ ] It records night and direct-sun legibility of both palettes with photographs and a recommendation on the day palette (REQ-UX-007).
- [ ] It records the 2-second flash test and the occlusion-style task test with at least 5 participants for the tasks in REQ-UX-020, with pass or fail per task (REQ-UX-031).
- [ ] It records touch accuracy problems seen on each unit.

## Out of scope
Fixes; any claim of compliance (REQ-UX-030).

## Notes
needs-human: real units, people, sunlight. The tester owns the file; the designer updates tokens from it. The density result decides whether deferred draft D-UX-22 (UI scale calibration) returns. Evidence: `docs/research/driver-ux-and-safety.md` (glance and occlusion methods; density unverified).
