# [core] Model the two-step passenger override confirmation

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-028
spec: docs/specs/design-language.md
requirements: [REQ-UX-032]
depends_on: [T-025]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/driving/override/**
  - app/src/test/**/core/driving/override/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PassengerOverride*'
```

## Goal
A pure state machine for the two-step override: "I am not driving", then "Unlock until the car stops".

## Acceptance criteria
- [ ] One tap on the first target leaves blocking in place and requests the confirmation (REQ-UX-032).
- [ ] The second target lifts blocking through the T-025 override call; long-press and double-tap on either target do nothing (REQ-UX-032).
- [ ] With a fake clock, leaving the confirmation or waiting 10 s cancels it (REQ-UX-032).

## Out of scope
The blocking policy and override lifetime (T-025); drawing.

## Notes
Whether two taps is enough friction is unverified; it cannot stop a determined driver.
