# [plugins] Add the plugin grant model keyed by package and signing certificate

Labels: type:feature, area:plugins, size:S, risk:med, overnight

```agent-meta
id: T-133
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-150, REQ-PLUG-155]
depends_on: [T-001, T-002, T-117]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/plugins/grant/**
  - app/src/test/**/core/plugins/grant/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PluginGrantModel*'
```

## Goal
Each plugin reads only the vehicle data the user allowed, and a re-signed impostor gets nothing.

## Acceptance criteria
- [ ] Grants are stored per plugin identity (package, component, certificate digest) and per data-group ID; a check returns false for any group not granted (REQ-PLUG-150).
- [ ] Revoking a group makes the next check return false (REQ-PLUG-150).
- [ ] The same package with a different certificate digest has no grants (REQ-PLUG-155).

## Out of scope
The list of data groups (SDK spec open question 2). UI (T-152).

## Notes
Group IDs are opaque strings so the model does not depend on the undecided group list. Security-reviewer pass required. Persistence goes through the T-013 store when the screen issue wires it.
