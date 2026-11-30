# [infra] Require a provenance header on every fixture

Labels: type:chore, area:infra, size:S, risk:low, overnight

```agent-meta
id: T-008
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-013]
depends_on: [T-001, T-002]
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/provenance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FixtureProvenance*'
```

## Goal
Nobody can mistake a hand-written or emulator-captured fixture for evidence from a real unit.

## Acceptance criteria
- [ ] A test scans every file under any `fixtures` directory in the repository and every density in `tools/avd/`, and fails when the provenance header is missing or not `synthetic`, `captured` or `recorded` (REQ-ENG-013).
- [ ] For `captured`, the test requires emulator profile and date; for `recorded`, unit model, adapter or source, and date (REQ-ENG-013).
- [ ] The header format is documented next to the test and uses exactly the fields REQ-ENG-013 names; nothing is taken from ADR-0015, which is still proposed (REQ-ENG-013).
- [ ] With no fixtures present the test passes (REQ-ENG-013).

## Out of scope
Writing fixtures.

## Notes
No new module. Decoupled from ADR-0015 on 2026-11-30 (critique: overnight work must not implement a proposed ADR). When T-118 accepts ADR-0015, its recording header must reuse these fields.
