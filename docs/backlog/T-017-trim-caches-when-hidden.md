# [system] Release rebuildable caches when home is hidden or memory is low

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-017
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-040]
depends_on: [T-001, T-002]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/memory/**
  - app/src/test/**/core/system/memory/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TrimPolicy*'
```

## Goal
Keep the launcher small while a navigation app is in front, so it is less likely to be killed and returns fast.

## Acceptance criteria
- [ ] A registry of rebuildable caches with a policy that maps trim levels (as integer constants) to which caches to clear; the "UI hidden" level clears every registered cache (REQ-SYS-040).
- [ ] Persisted state is never in the registry; a test asserts registering a non-rebuildable item is rejected (REQ-SYS-040).

## Out of scope
The icon cache itself. Measuring memory on a unit (head-unit checklist, NFR-PERF-005).

## Notes
Evidence: `docs/research/performance-low-end-android.md` 3.7 and feature idea 6. The one-line Android callback forwarding to this policy is added with the home screen (T-057).
