# [infra] Record and approve the home screen golden images

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-253
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-005]
depends_on: [T-058, T-060]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - app/src/test/snapshots/**
  - app/src/test/**/screenshot/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeScreenshot*'
```

## Goal
Any unapproved visual change to home fails the build at every head-unit profile, against images a designer approved.

## Acceptance criteria
- [ ] Home goldens at every profile in day and night themes are recorded with the T-058 rule on the host the T-056 ADR names (CI Linux assumed), and the comparison runs there on every PR (REQ-ENG-005).
- [ ] Changing one token colour makes the home comparison fail and writes a diff image; re-recording makes it pass (REQ-ENG-005).
- [ ] The designer compares them with `docs/specs/design/screens.md` sections 2 to 4 and approves them in the pull request (REQ-ENG-005).

## Out of scope
Drawer and settings goldens (their screen issues).

## Notes
needs-human: designer approval of images. Split from T-058 on 2026-11-30.
