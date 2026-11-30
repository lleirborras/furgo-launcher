# [infra] Accept ADR-0003 and ADR-0012: build baseline, modules and dependency policy

Labels: type:adr, area:infra, size:S, risk:med, needs-human

```agent-meta
id: T-002
spec: docs/specs/architecture.md
requirements: []
depends_on: []
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0003-language-build-baseline.md
  - docs/specs/adr/0012-dependency-policy.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0003-language-build-baseline.md
  - grep -q '^Status:.accepted' docs/specs/adr/0012-dependency-policy.md
```

## Goal
The owner accepts, changes or rejects the language, build, module layout and dependency allow-list, so every code issue can run without choosing a stack.

## Acceptance criteria
- [ ] HD-01 (applicationId) and HD-02 (minSdk) are answered and recorded in `PLAN.md` Decisions.
- [ ] ADR-0003 has `Status: accepted` with the chosen applicationId and minSdk.
- [ ] ADR-0003 states the targetSdk number and its consequences (background foreground-service start limits from 31, `POST_NOTIFICATIONS` from 33, foreground-service types from 34), closing the open point in its point 3.
- [ ] ADR-0012 has `Status: accepted`; its allow-list includes the test stack (JUnit 4, kotlinx-coroutines-test, Robolectric, AndroidX Test) that the overnight issues assume.

## Out of scope
UI toolkit (T-050). Any code.

## Notes
needs-human: owner decision (`docs/specs/decisions-needed.md` HD-01, HD-02, HD-03). Do this before T-001: T-001 takes applicationId and minSdk from ADR-0003.
