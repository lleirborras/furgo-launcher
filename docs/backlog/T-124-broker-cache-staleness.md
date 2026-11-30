# [plugins] Add the broker last-value cache and staleness state machine

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-124
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-210, REQ-PLUG-211, REQ-PLUG-212, REQ-PLUG-213]
depends_on: [T-120, T-250]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/broker/**
  - app/src/test/**/core/signals/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*BrokerStaleness*'
```

## Goal
Every signal on home has a last value, an age and a quality, so widgets can show live or stale honestly from the first frame.

## Acceptance criteria
- [ ] A sample type carries signal ID, value, source timestamp and quality (live, stale, unsupported, source offline, simulated); an unknown quality maps to source offline (REQ-PLUG-210).
- [ ] With a fake clock and an injected staleness limit, a signal turns stale exactly when the limit passes and live on the next sample (REQ-PLUG-211).
- [ ] A test asserts the cache emits only received values, never interpolated ones (REQ-PLUG-212).
- [ ] Reading a signal returns the cached sample synchronously from memory (REQ-PLUG-213).

## Out of scope
Subscriptions to providers, threading, IPC.

## Notes
Staleness limits are injected; defaults come from ADR-0005 when accepted (3 s, 5 s, 30 s proposed).
