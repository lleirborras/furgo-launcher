# [plugins] Add the plugin protocol version compatibility check

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-130
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-120]
depends_on: [T-001, T-002, T-117]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/plugins/compat/**
  - app/src/test/**/core/plugins/compat/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PluginProtocolCompat*'
```

## Goal
An incompatible plugin is never bound and the user is told why in plain words.

## Acceptance criteria
- [ ] Given a launcher protocol range and a plugin's declared range, the check returns compatible, "too old for this launcher" or "needs a newer launcher" (REQ-PLUG-120).
- [ ] Table-driven tests cover below, overlapping, inside, above and malformed ranges (REQ-PLUG-120).

## Out of scope
Reading the range from the manifest (T-141). Handshake (T-142).

## Notes
Pure function over typed input; independent of the transport.
