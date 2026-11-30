# [plugins] Authenticate plugin peers and forbid unverified entry points

Labels: type:feature, area:plugins, size:M, risk:high, needs-human

```agent-meta
id: T-143
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-101, REQ-PLUG-151, REQ-PLUG-152]
depends_on: [T-133, T-142]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/platform/plugins/ipc/**
  - app/src/androidTest/**/plugins/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PeerAuth*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
Another app cannot pose as a plugin and put a false speed or warning on the driver's screen.

## Acceptance criteria
- [ ] Every plugin peer is checked by UID and certificate digest against the recorded grant (REQ-PLUG-151).
- [ ] A forged broadcast carrying a speed value changes nothing on home (instrumented) (REQ-PLUG-152).
- [ ] A test fails on launcher references to class loaders or native loading of plugin code (REQ-PLUG-101).
- [ ] A test lists exported launcher components and fails on any plugin entry point without sender verification (REQ-PLUG-152).

## Out of scope
CI workflow changes.

## Notes
needs-human: risk high; security-reviewer pass mandatory; instrumented verify needs an emulator. Evidence: `docs/research/carwebguru.md` section 5 (plugin-side receiver exported with no sender check); `docs/research/plugin-and-widget-architecture.md` F13, F17, F33.
