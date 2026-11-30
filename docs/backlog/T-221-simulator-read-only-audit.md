# [vehicle] Audit simulator requests against the read-only allow-list

Labels: type:chore, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-221
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-011]
depends_on: [T-209]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**/audit/**
  - vehicle-obd/src/test/**/audit/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ReadOnlyAudit*'
```

## Goal
No test run can pass while the OBD code sends a request that could clear codes or change vehicle state.

## Acceptance criteria
- [ ] The fake ELM327 logs every request it receives (REQ-ENG-011).
- [ ] A test rule fails the test when any logged request falls outside the set REQ-ENG-011 lists, and names the request (REQ-ENG-011).
- [ ] A test that sends `04` fails with the request in the message; a test sending only allowed requests passes (REQ-ENG-011).
- [ ] The rule is applied to every OBD test class by default (REQ-ENG-011).

## Out of scope
Enforcement inside the provider itself (T-210). This is the independent test-side check.

## Notes
The REQ-ENG-011 set includes services 02 and 22, which REQ-VEH-103 does not; OBD spec open question 7 is unresolved. Implement REQ-ENG-011 as written; do not reconcile.
