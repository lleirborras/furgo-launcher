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
- [ ] It has a number-format row per reference unit (REQ-UX-224, T-258): the unit's text for the values below in en-US, de-DE, ru-RU, fr-FR and ar-EG, next to the JVM values pinned by the "JVM only" tests in `LocaleNumberFormatTest` (JDK version recorded in the test output). A difference is recorded, not fixed here.

| Value | en-US | de-DE | ru-RU | fr-FR | ar-EG |
|---|---|---|---|---|---|
| 1234.5, no grouping | `1234.5` | `1234,5` | `1234,5` | `1234,5` | `١٢٣٤٫٥` |
| 1234567.5, grouped (spaces shown as labelled) | `1,234,567.5` | `1.234.567,5` | `1 234 567,5` (U+00A0) | `1 234 567,5` (U+202F) | `١٬٢٣٤٬٥٦٧٫٥` |
| -12 (whole) | `-12` | `-12` | `-12` | `-12` | U+061C `-` `١٢` |
- [ ] It records the unit's clock text (REQ-UX-223, #305) for ru-RU in 12-hour mode at 00:05, 12:00 and 23:59, next to the JVM values pinned by `ClockFormatTest` ("12:05 AM", "12:00 PM", "11:59 PM"). Android ICU may differ; a difference is recorded, not fixed here.
- [ ] It records (REQ-UX-222, #153) the unit's text for the single-separator whole numbers 1000 or more in Pa, K and degF, in the five locales above, and whether grouping is ambiguous for zero-decimal units. A difference is recorded, not fixed here.

## Out of scope
Fixes; any claim of compliance (REQ-UX-030).

## Notes
needs-human: real units, people, sunlight. The tester owns the file; the designer updates tokens from it. The density result decides whether deferred draft D-UX-22 (UI scale calibration) returns. Evidence: `docs/research/driver-ux-and-safety.md` (glance and occlusion methods; density unverified).
