# [plugins] Add the request deadline tracker that drops late replies

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-132
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-133]
depends_on: [T-001, T-002, T-117, T-250]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/plugins/health/**
  - app/src/test/**/core/plugins/health/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Deadline*'
```

## Goal
Home never waits on a slow plugin: a late reply is ignored and the widget falls back.

## Acceptance criteria
- [ ] Each request gets an ID and a deadline from an injected default; a reply after its deadline is discarded and reported as a timeout (REQ-PLUG-133).
- [ ] The deadline value passed to the plugin equals the one the tracker enforces (REQ-PLUG-133).
- [ ] Timeouts feed the failure counter used by T-131 (REQ-PLUG-133).

## Out of scope
Threading and dispatch (T-142).

## Notes
Pure bookkeeping with a fake clock; default 500 ms (NFR-PERF-007).
