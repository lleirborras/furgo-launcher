# [core] Enable StrictMode in debug builds and test startup for violations

Labels: type:chore, area:core, size:S, risk:low, needs-human

```agent-meta
id: T-081
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-029]
depends_on: [T-057]
area: core
size: S
risk: low
overnight: false
files_hint:
  - app/src/debug/**
  - app/src/androidTest/**/startup/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Any disk or network access on the main thread during startup is caught before it slows cold start on a weak unit.

## Acceptance criteria
- [ ] Debug builds enable StrictMode thread policy for disk reads, disk writes and network with a penalty visible to tests (REQ-ENG-029).
- [ ] An instrumented test launches home and fails on any violation (REQ-ENG-029).
- [ ] A deliberate main-thread file read in a test build makes the test fail (REQ-ENG-029).

## Out of scope
Release builds.

## Notes
needs-human: instrumented verify needs an emulator (preflight item 2).
