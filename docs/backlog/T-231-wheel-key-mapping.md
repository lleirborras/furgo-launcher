# [vehicle] Normalise wheel keys and map short and long presses

Labels: type:feature, area:vehicle, size:M, risk:low, overnight

```agent-meta
id: T-231
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-222, REQ-VEH-224, REQ-VEH-223]
depends_on: [T-102, T-189]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/hu/keys/**
  - app/src/test/**/core/hu/keys/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*KeyMapping*'
```

## Goal
Any wheel button does what the driver chose, by short or long press, and media keys reach the player by default.

## Acceptance criteria
- [ ] Raw codes map to the logical key set; unknown codes stay visible and are user-mappable (REQ-VEH-222).
- [ ] Short and long press map to separate actions; the long-press threshold is a setting (default: platform long-press timeout) (REQ-VEH-224).
- [ ] Unmapped next, previous and play/pause go to the T-102 media command entry exactly once; a remapped key does not (REQ-VEH-223).
- [ ] Key events are never coalesced (architecture.md section 5.3).
- [ ] The key stream type (raw code, source, down and up times) is defined in `core.hu.keys`; tests drive it with scripted key sequences, not with an adapter (REQ-VEH-222).

## Out of scope
App launching actions (core domain). Session selection (T-087).

## Notes
Hardware: steering-wheel key input; delivery per family is unverified (`PLAN.md` open question 1a). Evidence: `docs/research/canbus-and-mcu.md` F10; `docs/research/user-pain-points.md` Rank 2 and feature idea 2.
Moved to M3 on 2026-11-30 (critique): the standard-key path needs no vendor code, so it no longer waits for the adapter interface (T-227, T-228). The head-unit adapters of T-227 emit into the stream this issue defines. The key pipeline itself is ADR-0010 point 4, so this issue waits for T-189 (acceptance of ADR-0007 and ADR-0010, a paper decision with no hardware).
