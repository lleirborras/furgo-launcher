# [infra] Report dependency licences and enforce the allow-list

Labels: type:chore, area:infra, size:S, risk:med, needs-human

```agent-meta
id: T-244
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-048]
depends_on: [T-243]
area: infra
size: S
risk: med
overnight: false
files_hint:
  - app/build.gradle*
  - gradle/libs.versions.toml
verify:
  - ./gradlew :app:checkDependencyLicenses
```

## Goal
The project never ships a dependency whose licence conflicts with its own.

## Acceptance criteria
- [ ] A generated report lists every release runtime dependency with its SPDX identifier (REQ-ENG-048).
- [ ] The check fails on an unknown licence or one outside the T-243 allow-list (REQ-ENG-048).

## Out of scope
Code review for copied code (reviewer).

## Notes
needs-human: the licence-report tool is a new dependency needing an ADR entry in ADR-0012.
