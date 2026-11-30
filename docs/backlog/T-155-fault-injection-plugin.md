# [plugins] Build the shared fault-injection test plugin

Labels: type:chore, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-155
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-012]
depends_on: [T-142]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - fault-plugin/**
  - settings.gradle.kts
  - app/src/androidTest/**/fault/**
verify:
  - ./gradlew :fault-plugin:assembleDebug
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
One misbehaving plugin, configured per test, proves home stays up and fast whatever a plugin does.

## Acceptance criteria
- [ ] The `:fault-plugin` module (architecture.md section 3) supports modes: crash on bind, no answer past the deadline, death mid-stream, sample flood, oversized batch, out-of-range values, over-long strings, AppWidget views that throw on apply (REQ-ENG-012).
- [ ] One instrumented test per mode on the API 29 emulator asserts: home first frame not delayed beyond the NFR-PERF-007 deadline, launcher PID unchanged, affected tile in error or stale state, a neighbouring tile still updating (REQ-ENG-012).
- [ ] The mode is selected by the test, not by editing the plugin (REQ-ENG-012).

## Out of scope
Quarantine policy and user messages (T-131, T-151).

## Notes
needs-human: instrumented verify needs an emulator. T-006 keeps this module out of release builds.
