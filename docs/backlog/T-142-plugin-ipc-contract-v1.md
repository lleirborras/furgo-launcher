# [plugins] Implement plugin IPC contract v1 and its handshake

Labels: type:feature, area:plugins, size:M, risk:high, needs-human

```agent-meta
id: T-142
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-121, REQ-PLUG-122]
depends_on: [T-117, T-125]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - plugin-sdk/**
  - settings.gradle.kts
  - app/src/main/**/platform/plugins/ipc/**
verify:
  - ./gradlew :plugin-sdk:testDebugUnitTest
  - ./gradlew :app:testDebugUnitTest
  - ./gradlew assembleDebug
```

## Goal
The broker can talk to real out-of-process providers through a versioned contract that can grow without breaking existing plugins.

## Acceptance criteria
- [ ] The `:plugin-sdk` module exists per ADR-0003; the v1 data-provider contract and its handshake exist in the transport chosen by ADR-0001; the handshake returns protocol version and capability flags (REQ-PLUG-121).
- [ ] The launcher uses an optional feature only when the plugin's capability flag is present, verified against a test plugin's request log (REQ-PLUG-121).
- [ ] Rules for additive change are written in the SDK docs, and a compatibility test runs the launcher against a fixture built from the previous contract version (REQ-PLUG-122).
- [ ] All plugin IPC runs on the plugin host thread with the T-132 deadlines and T-129 validation.

## Out of scope
SDK base classes (T-144). Read-only surface test (T-146). Samples (T-147). Peer authentication (T-143).

## Notes
needs-human: risk high (a public contract is hard to change, `docs/research/plugin-and-widget-architecture.md` F26, F28); security-reviewer pass mandatory.
