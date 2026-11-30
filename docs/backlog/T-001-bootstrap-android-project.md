# [infra] Bootstrap Android project and green CI

Labels: type:chore, area:infra, size:M, risk:low, needs-human

```agent-meta
id: T-001
spec: docs/specs/architecture.md
requirements: []
depends_on: [T-002]
area: infra
size: M
risk: low
overnight: false
files_hint:
  - settings.gradle.kts
  - build.gradle.kts
  - gradle/**
  - app/**
verify:
  - ./gradlew :app:assembleDebug
  - ./gradlew :app:testDebugUnitTest
```

## Goal
Create the empty Android project so CI can run: JDK 21 toolchain, Gradle wrapper, version catalog, an empty `app` module that builds, one passing unit test, and a green CI run.

## Acceptance criteria
- [ ] `./gradlew :app:assembleDebug` and `:app:testDebugUnitTest` pass locally and in CI
- [ ] `ci-ok` and `agent-gate` checks are reported on a PR
- [ ] applicationId `com.furgo.launcher`, minSdk 26, compileSdk 36 and targetSdk 35 are taken from ADR-0003 (accepted in T-002), not chosen by the builder
- [ ] The `app` module has no UI-toolkit dependency (neither Compose nor a Views UI library beyond the platform); ADR-0002 picks the toolkit later (T-049, T-050)

## Out of scope
Any feature code. Choosing the UI toolkit.

## Notes
The applicationId and SDK levels were decided by the owner on 2026-11-30 (HD-01, HD-02, ADR-0003); the run is still supervised. The copy of this body in `scripts/gh-bootstrap.sh` still asks for the UI toolkit and has no T-002 dependency; a human must apply the same change there (that issue is created before T-002 exists, so the dependency becomes a Notes line).
