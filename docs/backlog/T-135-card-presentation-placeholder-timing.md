# [core] Map widget and media states to card presentation and placeholder timing

Labels: type:feature, area:core, size:M, risk:low, overnight

```agent-meta
id: T-135
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-102, REQ-UX-104, REQ-UX-105]
depends_on: [T-089, T-134]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/widgets/cards/**
  - app/src/test/**/core/widgets/cards/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CardState*' --tests '*MediaCardFields*'
```

## Goal
No card is blank, resizes or shows a dialog: every slot has a fixed-size placeholder, a timeout, and a single next step.

## Acceptance criteria
- [ ] Given the T-089 presenter state and a card size class, a function returns the visible media fields in the fixed drop-out order of screens.md section 4 and the single action; every result has at least one Tier D action or an explicit "no action" (REQ-UX-104).
- [ ] A generic function maps T-134 states to loading, empty, no permission, no data source, timeout and error, each with a name, a reason string key and at most one action (REQ-UX-105).
- [ ] With a fake clock, a provider silent for 500 ms moves from loading to timeout, and a later result replaces the timeout with the same slot size (REQ-UX-102, REQ-UX-105).
- [ ] No state carries a dialog or modal flag (REQ-UX-105).

## Out of scope
Rendering; media session access; cover-art decode.

## Notes
Narrowed from draft D-UX-13: media card state itself is T-089; this issue only adds drop-out by size and the generic placeholder model. The drop-out order is a hypothesis to tune on real sources.

Blocked: the drop-out by card size class waits for open item 12 E of `docs/specs/design-language-screens.md`, now only for R-1024 (column 280 dp, transport fit) and the minimum cell width from 1024 dp wide. Sizes under 1024 dp wide are unsupported (owner decision 2026-12-04) and need no answer. Do not start the first criterion until the owner decides it.
