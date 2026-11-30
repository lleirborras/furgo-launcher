# [infra] Fail the build on Android imports in core packages

Labels: type:chore, area:infra, size:S, risk:low, overnight

```agent-meta
id: T-003
spec: docs/specs/architecture.md
requirements: []
depends_on: [T-001, T-002]
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/arch/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CorePackageRule*'
```

## Goal
All decision logic stays plain Kotlin, so every later logic issue is tested on the JVM in seconds and never needs a device.

## Acceptance criteria
- [ ] A JVM test scans every source file under the `core` packages of `:app` and fails on any `android.` or `androidx.` import, naming the file and line (architecture.md section 3, ADR-0003 point 7).
- [ ] The test fails on a planted fixture file with an `android.` import and passes on the clean tree.
- [ ] With no `core` sources present the test passes.

## Out of scope
Splitting `core` into separate Gradle modules (ADR-0003 alternative).

## Notes
Rule from ADR-0003 point 7 and architecture.md section 1 rule 4.
