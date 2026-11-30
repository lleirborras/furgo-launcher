# [design] Format numbers with the locale's separators and digits

Labels: type:feature, area:design, size:S, risk:low, overnight

```agent-meta
id: T-258
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-222, REQ-UX-224]
depends_on: [T-121]
area: design
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/units/format/**
  - app/src/test/**/core/signals/units/format/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LocaleNumberFormat*'
```

## Goal
Speed, temperature and distance read the way the driver's language writes numbers.

## Acceptance criteria
- [ ] Separators and digit sets for en-US, de-DE, ru-RU, fr-FR and ar-EG are pinned by tests named "JVM only", recording the JDK version (REQ-UX-224).
- [ ] The REQ-UX-222 rounding and "--" rules hold in each of those locales (REQ-UX-222).
- [ ] A scan test finds this component as the only number-formatting call site (REQ-UX-224).
- [ ] A row for the same values is added to the T-083 checklist template, so the on-device result is compared with the JVM values (REQ-UX-224).

## Out of scope
Unit conversion (T-121). The clock formatter (T-122).

## Notes
Split from T-121 on 2026-11-30 (critique: size, and JVM CLDR data can differ from Android's ICU data). Localization was not researched (`_gap-check.md`).
