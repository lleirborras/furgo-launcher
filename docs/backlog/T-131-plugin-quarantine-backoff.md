# [plugins] Add plugin quarantine policy and rebind back-off

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-131
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-134, REQ-PLUG-135]
depends_on: [T-001, T-002, T-117, T-250]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/plugins/health/**
  - app/src/test/**/core/plugins/health/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Quarantine*'
```

## Goal
A plugin that keeps crashing is switched off and named, instead of slowing home down forever.

## Acceptance criteria
- [ ] With a fake clock, rebind delays after successive deaths increase and are capped at an injected maximum (REQ-PLUG-134).
- [ ] After an injected number of crashes, timeouts or dropped messages within an injected window, the plugin state becomes quarantined and no further rebind is scheduled (REQ-PLUG-135).
- [ ] Re-enable resets the counter and state (REQ-PLUG-135).
- [ ] The back-off policy is a reusable type (T-230 uses it for vendor services).

## Out of scope
User-facing message and plugin manager UI (T-151).

## Notes
Defaults per architecture.md section 15: 1 s doubling to 60 s; quarantine after 3 failures in 10 min.
