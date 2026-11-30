# [infra] Decide the JVM screenshot-test library

Labels: type:adr, area:infra, size:S, risk:med, needs-human

```agent-meta
id: T-056
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-005]
depends_on: [T-050]
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0018-screenshot-tests.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0018-screenshot-tests.md
```

## Goal
Pick the library that renders launcher screens on the JVM, so visual regressions at head-unit resolutions are caught without an emulator.

## Acceptance criteria
- [ ] ADR `0018-screenshot-tests.md` (number reserved) compares the JVM screenshot options named in `docs/workflow/ci-cd.md` (Paparazzi style and Roborazzi style) against the toolkit accepted in T-050 and records the decision (REQ-ENG-005).
- [ ] The ADR states the host policy for golden images: on which OS goldens are recorded and compared (T-058 assumes CI Linux only), and what other hosts do (REQ-ENG-005).
- [ ] The ADR states whether the library renders at arbitrary pixel size and density, as the T-009 profiles need (REQ-ENG-005).
- [ ] The artifact is added to ADR-0012; the owner sets `Status: accepted`.

## Out of scope
Writing screenshot tests (T-058).

## Notes
needs-human: new dependency needs an accepted ADR (architect proposes, owner accepts).
