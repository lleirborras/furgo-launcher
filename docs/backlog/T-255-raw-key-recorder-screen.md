# [vehicle] Show which keys the launcher receives on a key test screen

Labels: type:feature, area:vehicle, size:S, risk:low, needs-human

```agent-meta
id: T-255
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-221]
depends_on: [T-055, T-070, T-232]
area: vehicle
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/settings/keys/**
  - app/src/test/**/ui/settings/keys/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*KeyTestScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
A driver or installer whose wheel buttons do nothing can see, without logcat, whether the keys reach the launcher at all.

## Acceptance criteria
- [ ] Three keys sent into the T-231 key stream appear in order with source, normalised key, raw code, press and release (REQ-VEH-221).
- [ ] The screen is reachable from Settings in two taps and is parked-only (REQ-VEH-221).

## Out of scope
The adapter status card (T-237). The mapping editor.

## Notes
needs-human: rendered UI needing designer screens. Split from T-237 on 2026-11-30 so the raw-code part ships in M3 with T-231 and T-232 (`docs/research/user-pain-points.md` feature idea 2: "a key test screen that shows which keys the launcher receives"). Before T-227 exists the source is the standard-key receiver of T-232.
