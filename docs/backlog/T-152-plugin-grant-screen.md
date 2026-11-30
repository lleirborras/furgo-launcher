# [plugins] Build the per-plugin data-access grant screen

Labels: type:feature, area:plugins, size:S, risk:med, needs-human

```agent-meta
id: T-152
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-150]
depends_on: [T-133, T-151]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/plugins/grant/**
  - app/src/test/**/ui/plugins/grant/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GrantScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner decides which plugin may read which vehicle data, and can take it back at any time.

## Acceptance criteria
- [ ] For each plugin the screen lists its declared data groups with grant and revoke (REQ-PLUG-150).
- [ ] Revoke stops delivery within one sample period and the widget shows "permission needed", without restart (REQ-PLUG-150).

## Out of scope
Grant persistence format (T-013).

## Notes
needs-human: rendered UI needing designer screens, and the data-group list (SDK spec open question 2); security-reviewer pass.
