# [design] Build the clock and date formatter

Labels: type:feature, area:design, size:S, risk:low, overnight

```agent-meta
id: T-122
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-223]
depends_on: [T-001, T-002]
area: design
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/format/**
  - app/src/test/**/core/state/format/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ClockFormat*'
```

## Goal
The home clock and date strings follow the 12 or 24 hour setting, the date order and a launcher override, without seconds.

## Acceptance criteria
- [ ] For 00:05, 12:00 and 23:59 in en-US and ru-RU, both hour settings return the expected strings (REQ-UX-223).
- [ ] A launcher override beats the system setting (REQ-UX-223).
- [ ] The formatter has no seconds field (REQ-UX-223).

## Out of scope
Time zone and daylight saving handling; the clock widget (T-149).

## Notes
Pure JVM.
