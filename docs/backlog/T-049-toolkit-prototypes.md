# [infra] Build the Views and Compose toolkit prototypes

Labels: type:spike, area:infra, size:M, risk:med, needs-human

```agent-meta
id: T-049
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-002, REQ-CORE-030]
depends_on: [T-001]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - prototype/**
verify:
  - test -d prototype/views
  - test -d prototype/compose
```

## Goal
Two throwaway apps with the same home and drawer screens, one per candidate toolkit, so the toolkit can be chosen by measurement on the weakest unit instead of preference.

## Acceptance criteria
- [ ] Both prototypes follow ADR-0002 point 2: home at 1024x600 with 12 Tier D shortcut tiles, a dock, two widget placeholders and two pages; a drawer with 150 synthetic apps and 96 px icons (REQ-CORE-002, REQ-CORE-030).
- [ ] Own applicationIds with `.proto.views` and `.proto.compose` suffixes; never part of the launcher build or release.
- [ ] Both build release-like (R8, non-debuggable, profileable), each with its own Baseline Profile.
- [ ] Both run on the API 29 emulator; emulator numbers are not recorded as results.

## Out of scope
Production UI. The measurement and decision (T-050).

## Notes
needs-human: `docs/workflow/implementation-workflow.md` section 13 excludes the Compose-versus-Views prototype comparison from unattended runs, and the Compose prototype needs artifacts outside the ADR-0012 allow-list. Replaces draft D-CORE-01 (part 1). Evidence: `docs/research/performance-low-end-android.md` section 6 risk 1.
