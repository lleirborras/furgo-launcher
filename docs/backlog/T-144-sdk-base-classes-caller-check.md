# [plugins] Add SDK base classes with launcher caller verification

Labels: type:feature, area:plugins, size:M, risk:high, needs-human

```agent-meta
id: T-144
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-153, REQ-PLUG-162]
depends_on: [T-142]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - plugin-sdk/**
verify:
  - ./gradlew :plugin-sdk:testDebugUnitTest
  - ./gradlew assembleDebug
```

## Goal
Plugin authors write one class and get the safety checks for free, and no other app can read a provider through the SDK.

## Acceptance criteria
- [ ] The provider base class rejects any caller that is not the launcher, by package and signing-certificate digest, before serving data (REQ-PLUG-153).
- [ ] A minimal plugin of each type is one subclass plus one manifest entry; the base class owns handshake, batching and caller verification (REQ-PLUG-162).

## Out of scope
Sample plugins (T-147).

## Notes
needs-human: how the SDK learns the launcher's certificate digest depends on the signing decision (HD-11, SDK spec open question 6); risk high; security-reviewer pass mandatory.
