# [design] Decide the token source format and generation

Labels: type:adr, area:design, size:S, risk:med, needs-human

```agent-meta
id: T-051
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-013, REQ-UX-014]
depends_on: [T-050]
area: design
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0017-token-source-format.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0017-token-source-format.md
```

## Goal
One token source format and the generator that produces toolkit resources from it, so tokens are defined once.

## Acceptance criteria
- [ ] ADR `0017-token-source-format.md` (number reserved) names the format and what it generates for the toolkit accepted in T-050 (REQ-UX-001).
- [ ] It states how "no literals outside tokens" (REQ-UX-001), "no shadow, glow or blur API outside the glass surface component of REQ-UX-033 and the dim overlay of REQ-UX-013" (REQ-UX-013) and "no layout animation, 200 ms ceiling" (REQ-UX-014) are enforced in that toolkit: lint, scan test, or not possible.
- [ ] Any generator dependency is added to ADR-0012; the owner sets `Status: accepted`.

## Out of scope
Choosing the toolkit, minSdk, applicationId.

## Notes
needs-human: architect proposes, owner accepts. Tokens: `docs/specs/design/tokens.md`.
