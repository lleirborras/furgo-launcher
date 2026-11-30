# [design] Build the unit conversion module

Labels: type:feature, area:design, size:M, risk:low, overnight

```agent-meta
id: T-121
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-220, REQ-UX-221, REQ-UX-222]
depends_on: [T-001, T-002]
area: design
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/units/**
  - app/src/test/**/core/signals/units/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitFormat*'
```

## Goal
One shared module converts canonical signal values into display strings for the user's units and locale, so speed and temperature never disagree between widgets.

## Acceptance criteria
- [ ] Speed (m/s, km/h, mph), distance, temperature (K, °C, °F), pressure (Pa, kPa, bar, psi) and fuel consumption convert from canonical units to every unit in REQ-UX-220 with a table test and round-trip error under 0.01% (REQ-UX-220, REQ-UX-221).
- [ ] Regional defaults come from a data table and match the table in REQ-UX-220 for US, GB, DE and RU (REQ-UX-220).
- [ ] Whole numbers for speed and temperature, one decimal for distance and consumption; stale, unsupported, missing or NaN returns "--" with the unit, never zero (REQ-UX-222).
- [ ] A scan test shows conversion constants appear only in this module (REQ-UX-221).

## Out of scope
The units settings screen; the clock formatter (T-122); smoothing (T-191); locale separators and digit sets (T-258).

## Notes
Also serves REQ-PLUG-201 display conversion; draft D-PLUG-03's conversion part merged here so only one conversion module exists. The regional table is the hypothesis table in REQ-UX-220; the builder does not extend it. Localization was not researched (`_gap-check.md`).
