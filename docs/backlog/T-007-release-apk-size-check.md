# [infra] Fail the build when the release APK exceeds the size budget

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-007
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-028]
depends_on: [T-001, T-002]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - app/build.gradle*
verify:
  - ./gradlew :app:assembleRelease :app:checkReleaseApkSize
```

## Goal
The APK never silently grows past the size budget that keeps installs and cold starts small.

## Acceptance criteria
- [ ] A Gradle task prints the release APK size and fails when it exceeds the NFR-PERF-008 value, read from one property (REQ-ENG-028).
- [ ] A test build with a large unused asset fails the task (REQ-ENG-028).

## Out of scope
Adding the task to `ci.yml` (human; `.github/` is protected).

## Notes
Uses an unsigned release build; no signing material.

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
