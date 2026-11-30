# [plugins] Add the read-only API-surface test for the data-provider contract

Labels: type:chore, area:plugins, size:S, risk:med, overnight

```agent-meta
id: T-146
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-233]
depends_on: [T-142]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - plugin-sdk/src/test/**
verify:
  - ./gradlew :plugin-sdk:testDebugUnitTest --tests '*ReadOnlySurface*'
```

## Goal
No plugin can ever send commands to the vehicle through the v1 contract, and a future change that adds such a path fails the build.

## Acceptance criteria
- [ ] A test enumerates the operations and message types of the published data contract from T-142 and fails on anything other than subscribe, unsubscribe, list-signals, handshake, status and sample delivery (REQ-PLUG-233).
- [ ] Adding a dummy write operation in a test branch makes the test fail.

## Out of scope
Any write capability (HD-14: no vehicle writes in v1).

## Notes
Once T-142 has merged the transport is fixed, so the enumeration method is settled. Evidence: `docs/research/plugin-and-widget-architecture.md` F34, `docs/research/obd2.md` section 4.1.
