# [infra] Add the tag-triggered signed release with checksum and fingerprint

Labels: type:chore, area:infra, size:M, risk:high, needs-human

```agent-meta
id: T-245
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-041]
depends_on: [T-240]
area: infra
size: M
risk: high
overnight: false
files_hint:
  - .github/workflows/release.yml
verify:
  - test -f .github/workflows/release.yml
```

## Goal
Installers can verify that a sideloaded APK is the genuine release.

## Acceptance criteria
- [ ] A tag `vMAJOR.MINOR.PATCH` builds a signed release APK in CI and attaches it with its SHA-256 checksum and certificate fingerprint (REQ-ENG-041).
- [ ] Signing secrets are used only in this workflow and never on pull requests (REQ-ENG-041).
- [ ] `apksigner verify --print-certs` on the attached APK prints the documented fingerprint (REQ-ENG-041).

## Out of scope
Store uploads. The in-app update check (T-242).

## Notes
needs-human: `.github/` and signing material are protected paths; a human writes or merges this.
