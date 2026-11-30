# [system] Model performance levels with a cumulative capability registry

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-166
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-080, REQ-CORE-081, REQ-CORE-082, REQ-CORE-083]
depends_on: [T-001, T-002, T-165]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/perf/**
  - app/src/test/**/core/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PerformanceLevel*'
```

## Goal
One Low, Medium, High switch decides which costly features run, through one registry, and changes apply live.

## Acceptance criteria
- [ ] Levels Low, Medium, High; default Low (REQ-CORE-080).
- [ ] Registry maps capability id to minimum level and a provisional flag; an unknown capability resolves to High only (REQ-CORE-082).
- [ ] `isEnabled(capability)` is monotonic across levels; property test over the registry (REQ-CORE-081).
- [ ] A level change publishes an event; subscribers get the new level without a restart (REQ-CORE-083).
- [ ] Registry contents are placeholders marked provisional.

## Out of scope
Level contents (T-175). Plugin cost declaration (REQ-PLUG-137, not yet sliced).

## Notes
Owner goal: a user-changeable level whose contents are set by measurement (`PLAN.md` decision 2026-11-30). Evidence: StradaOS Performance switch, CarWebGuru quality settings (`docs/research/stradaos.md`, `docs/research/carwebguru.md`).
