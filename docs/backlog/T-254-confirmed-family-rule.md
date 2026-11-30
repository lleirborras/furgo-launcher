# [vehicle] Add the confirmed firmware-family rule from the owner's unit recording

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-254
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-201]
depends_on: [T-229, T-236]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/assets/**/hu/**
  - app/src/test/**/core/hu/detect/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FamilyRuleConfirmed*'
```

## Goal
The launcher recognises the owner's unit family from markers recorded on that unit, not from reverse-engineered guesses.

## Acceptance criteria
- [ ] One rule built only from markers in the T-236 fixture is enabled in the shipped rule file (REQ-VEH-201).
- [ ] A snapshot test over the T-236 fixture returns that family; the existing `generic` cases still pass (REQ-VEH-201).
- [ ] If T-236 recorded no distinguishing marker, the rule file stays without enabled vendor rules and the test asserts `generic` for the fixture (REQ-VEH-201).

## Out of scope
Rules for families no unit was recorded for. The FYT/SYU adapter (T-239).

## Notes
Split from T-236 on 2026-11-30 so the spike needs no launcher code. Uses only the recorded fixture; the builder adds no marker that is not in it.
