# [infra] Accept ADR-0016: benchmark and Baseline Profile modules

Labels: type:adr, area:infra, size:S, risk:med, needs-human

```agent-meta
id: T-011
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-020, REQ-ENG-030]
depends_on: []
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0016-benchmark-and-baseline-profile.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0016-benchmark-and-baseline-profile.md
```

## Goal
The benchmark, Baseline Profile generator and profile-installer artifacts and their module are settled, so startup and frame measurements can be built.

## Acceptance criteria
- [ ] ADR-0016 has `Status: accepted`; it names the Macrobenchmark, Baseline Profile generator and ProfileInstaller artifacts (listed in ADR-0012) and the `:benchmark` module (REQ-ENG-020, REQ-ENG-030).
- [ ] The ADR records that emulator results never gate budgets (REQ-ENG-020).

## Out of scope
Writing benchmarks (T-079).

## Notes
needs-human: new dependencies need an accepted ADR (`docs/specs/decisions-needed.md` HD-03). Replaces draft D-ENG-14.
