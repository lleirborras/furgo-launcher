# Specs index

Specs are the source of truth for what the launcher must do. Code follows specs; if they disagree, the spec is updated first, through the analyst.

## Files

| File | Purpose | Status |
|---|---|---|
| `feature-catalog.md` | All candidate features, priority, source | draft |
| `competitor-research.md` | Research sources and gaps | draft |
| `architecture.md` | Module layout, hardware adapter, budgets | not started |
| `adr/` | One decision per file | empty |
| `design/` | Screen designs and tokens | not started |
| `test-plans/` | Automated and head-unit checklists | not started |

## Spec template

File: `docs/specs/<feature-slug>.md`

```
# <Feature name>

Status: draft | ready | in-build | done   (transitions and owners: see PLAN.md)
Catalog ref: <row in feature-catalog.md>
Hardware: <none | GPS | OBD | steering-wheel keys | rear camera | CAN>

## Goal
One paragraph. Who uses it and why, while driving or parked.

## Requirements
- REQ-<AREA>-001 (MUST): <testable statement>
  - Acceptance: <observable check>
- REQ-<AREA>-002 (SHOULD): ...

## Out of scope

## Open questions

## Assumptions (with source or "unverified")
```

## ADR template

File: `docs/specs/adr/NNNN-short-title.md`

```
# NNNN: Title
Status: proposed | accepted | superseded by NNNN
Context: what forced the decision.
Decision: what we do.
Alternatives: short list.
Consequences: what gets easier and harder.
```
