# [system] Add misleading-unit fixtures and threshold provenance to the Recommend tests

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-169
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-032, REQ-ENG-033, REQ-ENG-034]
depends_on: [T-168]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/core/perf/recommend/**
  - app/src/main/**/core/perf/recommend/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RecommendMisleadingUnit*'
```

## Goal
Recommend is proven to propose a safe level on units that misreport their RAM or Android version, and every proposal names the thresholds it used.

## Acceptance criteria
- [ ] Fixtures labelled `synthetic`: 1 GB shown as 2 GB; Android 8.1 shown as 12; low-RAM flag set; thermal status constantly `NONE`; every input unavailable (REQ-ENG-032).
- [ ] With each fixture the function never returns a level above what the frame measurement supports; with every input unavailable it returns the lowest level and "could not measure" (REQ-ENG-032).
- [ ] Fixtures "strong reported specifications, no frame measurement" and "API 23" return a level below the highest with "could not measure" (REQ-ENG-033).
- [ ] The thresholds file has version and provenance fields; a file without provenance fails to load; the result carries version and provenance (REQ-ENG-034).

## Out of scope
The decision function itself (T-168) and the frame workload (T-172).

## Notes
If T-168's rules conflict with REQ-ENG-033, the builder returns needs-human rather than choosing.
