# Plan: Android Car Radio Launcher

Persistent project memory. Read this first in every session. Keep it short; details live in `docs/specs/`.

## Goal

Build an Android home-screen launcher for car head units (aftermarket and Android-based factory units). Target feel: the best of StradaOS, CarWebGuru, AGAMA, and similar launchers, with driver-safe, glanceable UI.

## Status

- Phase 0 (done): team of agents in `.claude/agents/`, persistent docs layout, first feature list.
- Phase 1 (next): analyst turns the feature catalog into prioritized specs (MUST set for v0.1). Architect writes `docs/specs/architecture.md` and first ADRs.
- Phase 2: designer produces tokens and first screens. Builder starts the home screen and app grid slice.
- 2026-12-02: Phase 2 core logic is merged: formatting and unit conversion, app catalog, start classifier, driving state and passenger override, crash-loop safe mode, capability report, feature status, local log, settings registry, setup step machine, revalidation coordinator, cache trim policy, default-home route, multi-state slot, unit check performance fields (core only, adapter in #327). In review: location rounding and redaction (PR #333). No screen exists yet. Blocked on the owner: gate identity (#298), TS18 adb session for spike #296, driving-state decisions (#309), CJK search choice (#320, #45). Open review leftovers: #325, #330, #332.

## Quality bar (applies to every feature from the first slice)

1. **Speed**: fast and sharp. Budgets in `docs/specs/non-functional.md` (NFR-PERF). Home never waits on widgets, plugins, or vehicle data.
2. **Look**: modern, clean, easy to use. Tokens only, dark-first, one accent, glanceable (NFR-UX).
3. **Extensibility**: widgets and plugins from the start. Versioned, permission-gated plugin host, crash-isolated (NFR-EXT, ADR-0001 proposed).

## Team and workflow

Agents live in `.claude/agents/`:

| Agent | Model | Role (per AI model guide) | Owns |
|---|---|---|---|
| triage | haiku | Router & high-volume worker | routing new items, completeness checks |
| documenter | sonnet | Writer | index, user guide, dev setup, PLAN.md status section |
| builder | sonnet | Implementer | implementation, one spec slice at a time |
| designer | sonnet | Implementer (UI) | screens, tokens, touch/glance rules |
| tester | sonnet | Implementer (tests) | automated and head-unit tests, test plans |
| analyst | opus | Planner | requirements, acceptance criteria, backlog priority |
| architect | opus | Tech lead | architecture, ADRs, hardware adapter design, budgets |
| reviewer | opus | Reviewer of complex work | separate-pass review against spec, ADRs, safety, Android correctness |
| security-reviewer | opus | Reviewer of complex work | separate-pass security review: permissions, exported components, intents, vehicle data, dependencies |
| researcher | fable | Deep researcher | competitor and platform research with evidence labels |

Mythos is not used. Per the model guide it is restricted to vetted cybersecurity or life-sciences programs, not standard project setups.

Fable as orchestrator/advisor: the main session is the orchestrator. Set it to Fable (`/model`) for long autonomous runs. Use Fable as advisor only for blockers that lower-tier agents cannot resolve.

Ownership of memory and context (one owner per file or section):
- `PLAN.md` Decisions: analyst (priority and scope), architect (accepted ADRs, one line each), orchestrator (process and team decisions).
- `PLAN.md` Status: documenter.
- Feature specs `docs/specs/<feature-slug>.md` and `feature-catalog.md`: analyst.
- `docs/specs/non-functional.md`: architect (budget numbers, reference device), analyst (requirement wording).
- `architecture.md` and `adr/`: architect.
- `competitor-research.md`: researcher.
- `design/`: designer; `design/tokens.md` also gets an architect review.
- `test-plans/` and acceptance tests: tester. Unit tests: builder.
- `docs/specs/README.md`, `docs/user-guide.md`, `docs/install.md`: documenter. `docs/dev-setup.md`: builder creates it with real command output; documenter maintains it from builder and tester reports.
- Routing and completeness checks: triage (edits nothing).

Status transitions (same vocabulary in catalog rows and spec files):

| From → To | Set by |
|---|---|
| idea → draft → ready | analyst |
| ready → in-build | builder, when the slice starts |
| in-build → done | documenter, after reviewer PASS and security-reviewer PASS |

Handoff protocol: subagents cannot contact each other. Every agent ends its report with `Next owner: <agent> — reason`. The orchestrator (main session) routes.

Order per feature: triage → researcher (skip when the catalog row Source is `hands-on` or `official` and current) → analyst → architect (if structural) → designer (if UI) → architect token review (if UI) → builder → tester → reviewer → security-reviewer → documenter.

Rework: on any FAIL, the builder fixes, then the tester re-runs and every reviewer that already passed re-reviews. After 2 failed loops on a slice, escalate to the architect, then to Fable as advisor. A critical or high security finding blocks the slice. Reviewers never fix code.

Security-reviewer runs on every slice, and also on its own when a manifest, network, or vehicle-data change lands outside a slice.

Test split: builder writes unit tests; tester writes acceptance tests in a separate source set. The user runs the hardware items of the head-unit checklist and the tester records the results.

The project is not a git repo yet. One slice = one change set until it is.

## Docs layout

- `PLAN.md` — this file: goal, status, next steps, decisions in one line each.
- `docs/specs/README.md` — index and spec template.
- `docs/specs/feature-catalog.md` — feature list from competitors and shared patterns, with priority and status.
- `docs/specs/competitor-research.md` — what research was done, sources, and gaps.
- `docs/specs/<feature>.md` — one spec per feature slice.
- `docs/specs/architecture.md` and `docs/specs/adr/` — structure and decisions.
- `docs/specs/design/` — screens and tokens.
- `docs/specs/test-plans/` — automated and head-unit checklists.
- `docs/research/` — one file per research topic, with evidence labels and sources.
- `docs/workflow/` — implementation workflow (GitHub issues and PRs, review loop, gate), driver spec, CI/CD, preflight checklist, issue schema.
- `.github/` — issue and PR templates, labels, CI workflows. `scripts/` — preflight, bootstrap, checks, `overnight/` driver.

## Open questions

1. Target head units: aftermarket Android car radios, from weak to strong. One real unit is known (Topway TS18-class, Android 10, 1920x720; RAM unknown). No tiers are defined; early web notes are in `docs/specs/non-functional.md` as unverified. Still open: the user's own unit models and which vendor families come first (e.g. UIS7862, PX6, MTCx/FYT).
1a. Vendor integration: no public SDK or documented steering-wheel/CAN API found for MTCx, FYT, or syu units (only community firmware and installer guides). Researcher must investigate; HW-01 and HW-03 stay unspecified until then.
2. Factory-integrated units (signal/CAN access) in scope for v0.1, or aftermarket only?
3. StradaOS: no documentation found in web search. Needs the official site or a hands-on test before its features are claimed.
4. Distribution: sideload APK only, or store listing?

## Decisions

- 2026-11-30: Agent team defined in `.claude/agents/` (analyst, architect, designer, builder, tester, reviewer, documenter). Superseded the same day: see the team table and later entries.
- 2026-11-30: Feature catalog is the single backlog source; specs are created per feature slice from it.
- 2026-11-30: Quality bar set: speed, modern clean UI, and widget/plugin extensibility are required from the first slice. Recorded in `docs/specs/non-functional.md`; ADR-0001 (plugin host) proposed.
- 2026-11-30: Implementation runs through a Node driver script (not a Workflow script, not Actions agents): GitHub issues are tasks, PRs are changes, labels are state, CI plus verdict comments bound to the PR patch-id are the gate; agents never write to GitHub; max 2 feedback loops; overnight scope limited to JVM and emulator-verifiable issues. Design in `docs/workflow/`. Not yet run; needs the repo and the human decisions in `docs/workflow/preflight-checklist.md`.
- 2026-11-30: Performance level setting recorded as an idea only (Low/Medium/High, cumulative, user-changeable, plus a Recommend button). Level contents and hardware tiers are intentionally undefined until measured on real units. See NFR-PERF-010 idea, catalog SYS-05 and SYS-06.
- 2026-11-30: Independent review of roles and models applied: single ownership table, unified status vocabulary and transitions, rework loop, `Next owner:` handoff protocol, builder/tester test split, tool grants fixed (triage read-only, security-reviewer WebFetch, researcher/architect no Bash, analyst no web), reviewers Bash read-only, designer tokens get architect review.
- 2026-11-30: Team realigned to the model-role guide: triage (haiku), researcher (fable) added, documenter moved haiku→sonnet (drafts user guide), Mythos not used.
- 2026-11-30: Added security-reviewer (opus) as a separate pass after reviewer. Tester scope limited to tests and checklist content. Ownership of memory and context assigned per table above. Basis: review of the AI roles guide (human job families, used as a checklist of missing ownership, not as an agent spec).
- 2026-11-30: Owner decisions (details in `docs/specs/decisions-needed.md`): applicationId `com.furgo.launcher` (OBD `com.furgo.launcher.obd`), minSdk 26, public repo, Apache-2.0, vehicle contracts read-only (no CAN transmit, no OBD service 04), no telemetry, no privileged paths in v1, one reviewer identity with verdict gate, stack ADRs 0003, 0012, 0016 to be accepted before night one. Night budget $60 total, $6 per builder, $2 per reviewer, 25 PRs max (orchestrator choice, unverified until smoke test). Reference unit R1: Topway TS18-class, Android 10; owner-reported 2026-12-02: top tier of the vendor line (8-core, 12 GB RAM confirmed by the owner, 256 GB), SoC claimed Unisoc SC9863A, QLED 2400x900 per the vendor table (not the 1920x720 assumed earlier; verify with `adb shell wm size` before fixing layout numbers).
- 2026-11-30: ADR-0003 accepted: Kotlin, Gradle KTS, `:app` layout, applicationId `com.furgo.launcher` (OBD `com.furgo.launcher.obd`, confirmed by the owner), minSdk 26, compileSdk 36, targetSdk 35 (confirmed by the owner). ADR-0012 accepted: dependency policy and allow-list including the test stack. ADR-0016 accepted: `:benchmark` module and Baseline Profile; emulator results never gate budgets.
- 2026-12-02: ADR-0003 point 7 amended (issue #293), status still accepted. It tightens the rule: `core` may use only `java`, `javax`, `kotlin`, `kotlinx` and `org.jetbrains.annotations` (in compiled classes only), with named platform packages and every first-party class outside `core` denied; JUnit and Hamcrest are allowed in core tests only. The ADR is the reference and `CorePackageRuleTest` enforces it.
