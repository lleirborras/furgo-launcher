# [vehicle] List OBD widgets in a "needs the OBD add-on" state when no provider is installed

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-256
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-125]
depends_on: [T-137, T-203, T-206]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/widgets/picker/addon/**
  - app/src/test/**/core/widgets/picker/addon/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ObdAddonEntry*'
```

## Goal
A driver who wants engine values finds the OBD widgets in the picker and learns there how to add the OBD part, instead of finding nothing.

## Acceptance criteria
- [ ] With no vehicle provider registered, the picker source model returns the OBD widget entries in the "needs the OBD add-on" state with exactly one explain action (REQ-VEH-125).
- [ ] After a fake provider registers, the same entries become selectable and the add-on state is gone (REQ-VEH-125).
- [ ] The explain text names where the add-on comes from and the offline file install path, read from one string resource (REQ-VEH-125).

## Out of scope
Rendering the picker (T-138). The setup-flow step that shows the same state (follows T-068). A plugin store (PLUG-07, deferred).

## Notes
If T-206 keeps the provider inside the launcher APK, the human closing T-206 also closes this issue as not applicable; a builder never runs it in that case. Added 2026-11-30 (critique): `docs/research/carwebguru.md` section 11 lists "OBD setup needs a second app" as clumsy. Placement in M6.
