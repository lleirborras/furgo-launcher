# [core] Summarize unit check results for the setup unit step

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-048
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-046, REQ-CORE-034]
depends_on: [T-045, T-047]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/setup/**
  - app/src/test/**/core/state/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitSummary*'
```

## Goal
In setup, the owner reads in plain words what will and will not work on this unit, before blaming the launcher.

## Acceptance criteria
- [ ] Input: a T-047 report plus "launcher shortcuts available"; output: a list of features with Working or Unavailable(reason id), using the T-045 resolver (REQ-CORE-046, REQ-CORE-034).
- [ ] JVM test: a low-RAM API 29 report lists every notification-access feature as unavailable with the "blocked on this unit" reason; an API 33 report does not (REQ-CORE-046).
- [ ] Reason ids map to plain-language string resources.

## Out of scope
Collecting the report and the unit check screen (T-071).

## Notes
None.
