# [nav] Spike: capture guidance notification fixtures from navigation apps

Labels: type:spike, area:nav, size:M, risk:med, needs-human

```agent-meta
id: T-110
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-011]
depends_on: [T-086]
area: nav
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/resources/nav-guidance/**
verify:
  - test -d app/src/test/resources/nav-guidance
```

## Goal
Get real examples of what navigation apps put in their guidance notifications, so extraction is built on data, not guesses.

## Acceptance criteria
- [ ] For each app in the owner's list (HD-15), at least three guidance states (turn ahead, roundabout, arrival) and the "no guidance" state are recorded as fixture files with package, version, Android version, all text fields and the icon (REQ-NAV-010).
- [ ] Each fixture has the expected manoeuvre, distance and road written by the person who captured it, and a `captured` or `recorded` provenance header (REQ-NAV-011).
- [ ] Apps that expose no usable guidance are listed as such.

## Out of scope
Parsing code.

## Notes
needs-human: needs real navigation apps driving a route (mock location on a device or a real drive) and the app list (guidance spec open question 1). Remove personal location data from fixtures before commit.
