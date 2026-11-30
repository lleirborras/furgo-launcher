# [vehicle] Create the :vehicle-obd module and parse ELM327 responses

Labels: type:feature, area:vehicle, size:M, risk:low, needs-human

```agent-meta
id: T-207
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-106]
depends_on: [T-001, T-002, T-206]
area: vehicle
size: M
risk: low
overnight: false
files_hint:
  - settings.gradle.kts
  - vehicle-obd/build.gradle*
  - vehicle-obd/src/main/**/elm/**
  - vehicle-obd/src/test/**/elm/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ElmResponseParser*'
  - ./gradlew testDebugUnitTest
```

## Goal
Every reply from any clone is understood or classified, so a quirky adapter never crashes the provider.

## Acceptance criteria
- [ ] `:vehicle-obd` exists as a Kotlin JVM library (ADR-0003, ADR-0009) and is included in the build (REQ-VEH-106).
- [ ] The module registers a `testDebugUnitTest` task that depends on its `test` task, so the CI `android-unit` job runs its tests without a `.github/` change; `./gradlew testDebugUnitTest` runs `:vehicle-obd:test`.
- [ ] A table-driven test covers spaced, unspaced and echoed replies, two-ECU replies, `SEARCHING...` and each status string in the spec (REQ-VEH-106).
- [ ] An unknown string maps to a defined unknown-response outcome (REQ-VEH-106).

## Out of scope
Value decoding (T-208).

## Notes
If the reviewer rejects the alias task, a human adds `:vehicle-obd:test` to `ci.yml`. Evidence: `docs/research/obd2.md` 3.1 (clone reply variants).

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
