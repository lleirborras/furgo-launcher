# [infra] Add the shared core seams and their test fakes

Labels: type:chore, area:infra, size:M, risk:low, overnight

```agent-meta
id: T-250
spec: docs/specs/architecture.md
requirements: []
depends_on: [T-001, T-002]
area: infra
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/common/**
  - app/src/test/**/core/common/**
  - app/src/testFixtures/**/core/common/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CoreSeams*'
```

## Goal
Every later logic issue uses one clock, one file store and one unit probe, so parallel builders do not each write their own and collide.

## Acceptance criteria
- [ ] `Clock` (monotonic and wall) and `FakeClock` with manual advance exist in `core.common` (architecture.md section 14).
- [ ] `FileSystem` and an in-memory fake that can cut a write at any byte offset given by the test exist; a test cuts a write at every offset of a 64-byte file and reads back either the old or the partial content as the fake defines (architecture.md section 14).
- [ ] `UnitProbe` and a fixture builder for probe values, including unavailable fields, exist (architecture.md section 14).
- [ ] `core.common` has no `android.` or `androidx.` import (ADR-0003 point 7).

## Out of scope
Production implementations backed by Android (each platform issue adds its own). `PackageCatalog`, `ActivityStarter`, `LocationSource` and the other seams of section 14 (their first consumer adds them, in `core.common`).

## Notes
Added 2026-11-30 (critique: shared seams had no issue). Requirements are empty under the infra exception of `scripts/overnight/lib/issue.mjs`; architecture.md has no REQ IDs. Consumers that name a fake clock, the file store or the unit probe depend on this issue.
