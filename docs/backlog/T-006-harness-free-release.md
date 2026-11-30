# [infra] Keep harness code out of release builds

Labels: type:chore, area:infra, size:S, risk:med, needs-human

```agent-meta
id: T-006
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-014]
depends_on: [T-001, T-002]
area: infra
size: S
risk: med
overnight: false
files_hint:
  - app/build.gradle*
verify:
  - ./gradlew :app:checkReleaseHarnessFree
```

## Goal
No simulator, fake adapter, key recorder or fault-injection component can reach a driver's unit in a release build.

## Acceptance criteria
- [ ] A Gradle check task fails if any test-fixtures artifact or the `:fault-plugin` module is on the release runtime classpath (REQ-ENG-014).
- [ ] The same task fails if the merged release manifest contains any component declared only in a debug or test source set (REQ-ENG-014).
- [ ] Adding a test-fixtures artifact as an `implementation` dependency in a test branch makes the task fail; the current build passes (REQ-ENG-014).

## Out of scope
CI wiring (a human adds the task to `ci.yml`). Gating of shipped demo and simulated providers (REQ-VEH-015, REQ-PLUG-231).

## Notes
No new dependency. The task name is a proposal. Module names per architecture.md section 3.

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
