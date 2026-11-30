# Issue schema

Every unit of work is a GitHub issue in this schema. The orchestrator parses it, so the format is strict. The synthesis step that turns specs into a backlog must emit issues in exactly this shape.

## Title

`[<area>] <imperative sentence>` — for example `[core] Render the home grid from installed apps`.

`<area>` is one of the `area:*` labels without the prefix.

## Body

The body has a machine block followed by human sections.

````markdown
```agent-meta
id: T-012
spec: docs/specs/home-screen.md
requirements: [REQ-CORE-001, REQ-CORE-002]
depends_on: [4, 7]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Home*'
  - ./gradlew :app:assembleDebug
```

## Goal
One or two sentences. What changes for the driver.

## Acceptance criteria
- [ ] Each item is observable and testable without asking anyone.
- [ ] Each item cites the requirement ID it satisfies, e.g. (REQ-CORE-001).

## Out of scope
What this issue must not touch.

## Notes
Links to specs, ADRs, design screens. No new decisions here.
````

## Field rules

| Field | Rule |
|---|---|
| `id` | Stable key `T-NNN`, unique across the backlog. The issue number can change if an issue is recreated; `id` does not. |
| `spec` | Path to the spec file that owns the requirements. Must exist. |
| `requirements` | Requirement IDs from that spec. At least one. |
| `depends_on` | Live GitHub issues: issue numbers that must be closed first. Backlog files in `docs/backlog/T-*.md` (before issues exist): `T-` ids; the creator script converts them to issue numbers when it creates the issues in dependency order. Empty list if none. No cycles. |
| `area` | Matches an `area:*` label. Used to avoid running two builders in the same area at once. |
| `size` | `S` (under about 150 changed lines, one concern), `M` (under about 400), `L`. `L` is never overnight-eligible and must be split. |
| `risk` | `low`, `med`, `high`. `high` is never overnight-eligible. |
| `overnight` | `true` only when everything in the verify list can run unattended on this machine and CI, with no hardware, no human decision, and no unsettled stack choice. |
| `files_hint` | Globs of files the work will likely touch. Used to detect overlap between parallel issues. |
| `verify` | Commands the builder runs and the orchestrator re-runs. Each must exit non-zero on failure. |

## Not overnight-eligible

Do not mark `overnight: true` when the issue needs any of these:
- Real head-unit hardware, a real OBD adapter, a real CAN source, or a device benchmark.
- A product or stack decision that is not already in an accepted ADR.
- A new dependency that has no accepted ADR.
- A change to `.github/`, `.claude/agents/`, `docs/workflow/`, signing, or secrets.

Such issues get the label `needs-human` instead, with a one-line reason in the body.

## Lifecycle labels

See `labels.md` conventions in `implementation-workflow.md`. Summary: `status:ready` → `status:in-progress` → `status:in-review` → (`status:changes-requested` ↔ `status:in-review`) → merged and closed. Side states: `blocked`, `needs-human`.
