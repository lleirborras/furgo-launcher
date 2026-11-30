# [plugins] Feed the data-provider sample from a replay fixture and test it end to end

Labels: type:feature, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-157
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-051]
depends_on: [T-128, T-147, T-156]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - samples/data-provider/**
  - app/src/androidTest/**/plugins/**
verify:
  - ./gradlew -p samples assembleDebug
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
A plugin author gets a working data provider to copy, and the launcher's data path is tested end to end without hardware.

## Acceptance criteria
- [ ] The data-provider sample publishes signals from an ADR-0015 replay fixture (REQ-ENG-051).
- [ ] Installed and granted on the emulator, it feeds a launcher signal widget that shows `live` values with the demo marker (REQ-ENG-051).
- [ ] A test app that is not the launcher cannot bind to it (REQ-ENG-051).
- [ ] Stopping its fixture shows its reason text in the widget (REQ-ENG-051).

## Out of scope
A real OBD provider (T-222). Other sample types (T-147).

## Notes
needs-human: instrumented verify needs an emulator. The fake ELM327 over TCP (T-220) is an alternative source once it exists.
