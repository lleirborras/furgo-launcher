# [vehicle] Add the built-in GPS speed provider

Labels: type:feature, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-148
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-230]
depends_on: [T-123, T-125]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/location/**
  - app/src/androidTest/**/location/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GpsSpeed*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
The driver sees speed on home from the unit's GPS, with "No GPS fix" when there is none.

## Acceptance criteria
- [ ] The provider publishes `vehicle.speed` and `vehicle.heading` through the broker seam (REQ-PLUG-230).
- [ ] Emulator mock location at a known speed produces matching samples; location off yields "No GPS fix" (REQ-PLUG-230).
- [ ] Location permission is requested only when the user enables a feature that needs it (architecture.md section 13).

## Out of scope
Speed smoothing (T-191).

## Notes
needs-human: adds a location permission to the manifest (security-reviewer); instrumented verify needs an emulator; behaviour on a real GPS receiver needs the user's unit. Hardware: GPS.
