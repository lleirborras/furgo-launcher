# [infra] Add key-event injection helpers and a test key recorder

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-234
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-007, REQ-ENG-016]
depends_on: [T-009]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - app/src/androidTest/**/keys/**
  - app/src/debug/**/keys/**
  - tools/keys/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
  - tools/keys/inject-check.sh
```

## Goal
Tests and testers can send media, volume and HOME keys as short and long presses and prove the effect, on any emulator profile.

## Acceptance criteria
- [ ] An instrumented helper injects KEYCODE_MEDIA_NEXT, KEYCODE_MEDIA_PREVIOUS, KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_VOLUME_UP and KEYCODE_VOLUME_DOWN as short and long presses, and KEYCODE_HOME (REQ-ENG-007).
- [ ] A key-recorder activity exists only in the debug or test source set and records code, action and long-press flag (REQ-ENG-007).
- [ ] An instrumented test injects every media and volume key in both styles and asserts the recorder saw each (REQ-ENG-007).
- [ ] Injecting HOME while the recorder is in front resumes the default home activity, checked through the activity manager (REQ-ENG-007).
- [ ] `tools/keys/inject-check.sh` does the same through `adb shell input keyevent`, exits non-zero on any mismatch and when no device is attached (REQ-ENG-007, REQ-ENG-016).

## Out of scope
Launcher key mapping (T-231, T-232). Vendor broadcasts.

## Notes
needs-human: both verify lines need a running emulator (preflight item 2). Proves only the standard Android key path (`docs/research/canbus-and-mcu.md` F10).
