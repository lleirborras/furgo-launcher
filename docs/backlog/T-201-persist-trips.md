# [vehicle] Persist trips so they survive power loss

Labels: type:feature, area:vehicle, size:M, risk:med, overnight

```agent-meta
id: T-201
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-042, REQ-VEH-044]
depends_on: [T-013, T-200]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/trip/**
  - app/src/test/**/core/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripStore*'
```

## Goal
Trip data never resets or goes negative after the unit loses power.

## Acceptance criteria
- [ ] Cut the write at every byte offset of each persist during a replayed trip, using the in-memory `FileSystem` of T-250 (exhaustive, no random seed); every recovered trip is monotonic and loses at most one persist interval (default 30 s) (REQ-VEH-042).
- [ ] Delete-all removes every trip; retention is a setting with a named placeholder default until T-188; no network use (REQ-VEH-044).

## Out of scope
Export formats (deferred).

## Notes
Uses the atomic state store of T-013. Evidence: `docs/research/user-pain-points.md` Rank 7 (a trip counter resets and sometimes starts negative after shutdown; `unverified` snippet).
