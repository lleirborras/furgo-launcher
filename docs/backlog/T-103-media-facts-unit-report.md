# [media] Expose media facts to the unit check report

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-103
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-014]
depends_on: [T-045, T-047, T-093]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/facts/**
  - app/src/test/**/core/media/facts/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaFacts*'
```

## Goal
Each install can report what media integration works on that unit, so per-unit facts become hands-on records.

## Acceptance criteria
- [ ] The provider returns access state, low-RAM flag, packages with a session and their advertised actions, and slot results; a test checks every field against fakes (REQ-MEDIA-014).
- [ ] The facts are a section of the T-047 report through its registration API.

## Out of scope
The unit check screen (T-071).

## Notes
None.
