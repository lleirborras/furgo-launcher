# [plugins] Add one sample plugin per type and build them in CI

Labels: type:feature, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-147
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-100, REQ-PLUG-161]
depends_on: [T-142, T-144, T-145]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - samples/**
verify:
  - ./gradlew -p samples assembleDebug
```

## Goal
Plugin authors have a working example of each type, and the launcher's plugin tests use the same samples as fixtures.

## Acceptance criteria
- [ ] Samples exist for widget pack, data provider, shortcut provider and theme (REQ-PLUG-100).
- [ ] Samples are a separate Gradle build under `samples/` (architecture.md section 3) and build with `assembleDebug` (REQ-PLUG-161).
- [ ] The launcher's instrumented plugin tests install them (REQ-PLUG-161).

## Out of scope
Publishing the SDK artifact (T-246).

## Notes
needs-human: building and installing the samples in CI needs a `.github/` workflow change, and running them on the reference unit is a user task.
