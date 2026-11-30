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
- [ ] applicationId and minSdk are taken from ADR-0003 (accepted in T-002) or the owner's preflight answers, not chosen by the builder
- [ ] The `app` module has no UI-toolkit dependency (neither Compose nor a Views UI library beyond the platform); ADR-0002 picks the toolkit later (T-049, T-050)

## Out of scope
Any feature code. Choosing the UI toolkit.

## Notes
Needs a human decision on applicationId and minSdk before it can start. See docs/workflow/preflight-checklist.md item 4. The copy of this body in `scripts/gh-bootstrap.sh` still asks for the UI toolkit and has no T-002 dependency; a human must apply the same change there (that issue is created before T-002 exists, so the dependency becomes a Notes line).
