# [system] Round stored location and redact it from diagnostics exports

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-162
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-221]
depends_on: [T-019]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/privacy/**
  - app/src/test/**/core/system/privacy/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LocationPrivacy*'
```

## Goal
The unit keeps only the location precision day and night need, and a shared diagnostics file does not reveal where the driver lives unless they choose to include it.

## Acceptance criteria
- [ ] Stored location is rounded to the precision constant (default 2 decimal places, architecture.md section 15) before persisting (REQ-SYS-221).
- [ ] The default T-019 export contains no coordinates; with the include option it does (REQ-SYS-221).

## Out of scope
Trip logs and OBD data (T-201, T-196).

## Notes
Evidence: `docs/research/stradaos.md` privacy statement; `docs/research/obd2.md` item 11. Privacy was not researched in depth (`_gap-check.md`).
