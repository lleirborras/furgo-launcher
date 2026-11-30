# [vehicle] Play vehicle-event timelines on debug builds

Labels: type:feature, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-235
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-009, REQ-ENG-014]
depends_on: [T-006, T-228]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/**/core/hu/timeline/**
  - app/src/debug/**/timeline/**
  - tools/timeline/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Timeline*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:checkReleaseHarnessFree
```

## Goal
A tester or designer can trigger ignition, reverse, illumination, speed and wheel-key events on an emulator and watch the launcher react, without a car.

## Acceptance criteria
- [ ] A timeline file format (time offset, event, value) is documented and parsed with unit tests (REQ-ENG-009).
- [ ] A documented command plays a timeline through the T-228 fake adapter on a debug build (REQ-ENG-009).
- [ ] A timeline turning reverse on and off produces the launcher's covered behaviour at the scripted times in an instrumented test (REQ-ENG-009).
- [ ] The command has no effect on a release build, and the T-006 check passes (REQ-ENG-014).

## Out of scope
Vendor broadcast emulation (deferred in the spec).

## Notes
needs-human: instrumented verify needs an emulator; a debug-only input path into the launcher needs a security-reviewer look.
