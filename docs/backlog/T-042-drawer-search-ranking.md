# [core] Match and rank drawer search results

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-042
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-031, REQ-CORE-032]
depends_on: [T-038, T-041]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/search/**
  - app/src/test/**/core/state/search/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppSearch*'
```

## Goal
While parked, the driver finds any app in a few keystrokes regardless of case, accents or script.

## Acceptance criteria
- [ ] Matching is case-insensitive and diacritic-insensitive (Unicode decomposition), on label prefix and word starts (REQ-CORE-031).
- [ ] Ranking: prefix matches, then word-start matches, then launch count from T-041 (REQ-CORE-031).
- [ ] JVM tests: "map" finds "Google Maps"; "e" matches "é"; Cyrillic "е" matches "ё"; hidden apps never appear (REQ-CORE-031, REQ-CORE-032).
- [ ] Matching 300 apps for one query completes in under 5 ms on the test host (guard against quadratic work).
- [ ] The normalizer is a separate function that T-044 reuses.

## Out of scope
The search field and its driving-state behavior (T-064). Transliteration across scripts.

## Notes
Uses only `java.text.Normalizer`; no new dependency.
