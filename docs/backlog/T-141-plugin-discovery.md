# [plugins] Discover plugins by intent action, read metadata, rescan on resume

Labels: type:feature, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-141
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-110, REQ-PLUG-111, REQ-PLUG-112, REQ-PLUG-130, REQ-PLUG-131]
depends_on: [T-117, T-130]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/plugins/discovery/**
  - app/src/androidTest/**/plugins/discovery/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Discovery*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
Installing, updating or removing a plugin APK shows up in the launcher at once, without a restart, and without the broad package-visibility permission.

## Acceptance criteria
- [ ] One intent action per plugin type, as named in ADR-0001; metadata read without starting the plugin (REQ-PLUG-110).
- [ ] `<queries>` entries per action; no `QUERY_ALL_PACKAGES` (REQ-PLUG-111).
- [ ] Identity is package plus component (REQ-PLUG-112).
- [ ] Package add, replace and remove events update the plugin list; removal marks widgets "plugin removed" (REQ-PLUG-130).
- [ ] Resume triggers a rescan that corrects a missed event (REQ-PLUG-131).

## Out of scope
Binding and handshake (T-142).

## Notes
needs-human: instrumented verify needs an emulator; manifest change needs the security-reviewer.
