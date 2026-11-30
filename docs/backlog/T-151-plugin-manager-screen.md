# [plugins] Build the plugin manager screen

Labels: type:feature, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-151
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-132, REQ-PLUG-135, REQ-PLUG-160]
depends_on: [T-070, T-131, T-141]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/plugins/**
  - app/src/test/**/ui/plugins/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PluginManager*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner sees every plugin, whether it works and why not, and can switch it off or back on.

## Acceptance criteria
- [ ] The list shows type, version, compatibility, data groups, cost class and state (REQ-PLUG-160).
- [ ] Setup-needed and compatibility reasons are shown (REQ-PLUG-132).
- [ ] Quarantined plugins are named with one re-enable action (REQ-PLUG-135).
- [ ] Enable and disable take effect on home without restart (REQ-PLUG-160).

## Out of scope
Data-access grants (T-152). Store or download of plugins.

## Notes
needs-human: rendered UI needing designer screens.
