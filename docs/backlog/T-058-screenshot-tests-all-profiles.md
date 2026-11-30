# [infra] Add the screenshot test rule for every head-unit profile in day and night themes

Labels: type:chore, area:infra, size:M, risk:med, needs-human

```agent-meta
id: T-058
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-005]
depends_on: [T-009, T-056, T-057]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/**/screenshot/**
  - gradle/libs.versions.toml
  - app/build.gradle*
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ScreenshotProfileRule*'
```

## Goal
Every later screen issue can fail the build on an unapproved visual change at every head-unit resolution and density, in day and night themes.

## Acceptance criteria
- [ ] A shared test rule renders a screen at each profile from `tools/avd/` (resolution and density read from the definitions) in day and night themes (REQ-ENG-005).
- [ ] A synthetic fixture screen in the test sources is rendered by the rule at every profile; structural assertions (rendered size per profile, both themes applied) pass on any host (REQ-ENG-005).
- [ ] The comparator is tested without committed goldens: the fixture rendered with two different token colours in the same test run is reported as different and a diff image is written; the same render twice is reported equal (REQ-ENG-005).
- [ ] No golden image is committed by this issue. Golden recording and comparison follow the host policy of the T-056 ADR and start with T-253 (REQ-ENG-005).
- [ ] The rule runs inside the unit-test task, with no emulator (REQ-ENG-005).

## Out of scope
Home, drawer and settings goldens (T-253 and each screen issue). Size checks (T-059).

## Notes
Library per the T-056 ADR; the dependency is on the ADR-0012 allow-list once T-056 closes. Split on 2026-11-30 (critique): JVM screenshot libraries render fonts differently per host OS, and a builder must not approve its own home goldens.

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
