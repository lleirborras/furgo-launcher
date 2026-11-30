# [plugins] Add broker subscription fan-out, visibility-driven subscribe and rate coalescing

Labels: type:feature, area:plugins, size:M, risk:low, overnight

```agent-meta
id: T-125
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-220, REQ-PLUG-221, REQ-PLUG-222]
depends_on: [T-124]
area: plugins
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/broker/**
  - app/src/test/**/core/signals/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*BrokerFanout*'
```

## Goal
Any number of widgets can show the same vehicle value while the provider sees one subscription at a bounded rate, so the adapter and the unit are not overloaded.

## Acceptance criteria
- [ ] Against the `SignalProvider` interface, three subscribers to one signal create one provider subscription; it ends when the last subscriber leaves (REQ-PLUG-220).
- [ ] The provider subscription uses the highest refresh class requested by visible subscribers and ends when no visible subscriber remains (REQ-PLUG-221).
- [ ] With injected rate caps, 100 samples per second for one signal are delivered at no more than the cap, each delivery being the newest value; a batch over the injected size cap is rejected (REQ-PLUG-222).

## Out of scope
The real IPC transport (T-142). Idle-unbind timing (REQ-PLUG-136, not yet sliced).

## Notes
The `SignalProvider` interface is the seam that T-127, T-148 and T-142 implement.
