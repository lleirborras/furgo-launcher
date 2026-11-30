# [plugins] Build samples from the published SDK artifact

Labels: type:chore, area:plugins, size:S, risk:med, needs-human

```agent-meta
id: T-246
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-052]
depends_on: [T-147]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - plugin-sdk/build.gradle*
  - samples/settings.gradle*
  - samples/build.gradle*
verify:
  - ./gradlew :plugin-sdk:publishToMavenLocal
  - ./gradlew -p samples assembleDebug
```

## Goal
Packaging mistakes in the SDK are caught before a plugin author hits them.

## Acceptance criteria
- [ ] The SDK publishes to a local Maven repository (REQ-ENG-052).
- [ ] The `samples/` build depends on the published coordinates only (REQ-ENG-052).
- [ ] Removing a public class from the published artifact breaks the sample build (REQ-ENG-052).

## Out of scope
Publishing to a public repository (HD-19).

## Notes
needs-human: the publishing setup and its CI step need the owner (HD-19) and a `.github/` change.
