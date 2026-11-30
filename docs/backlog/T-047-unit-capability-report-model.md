# [system] Build the unit capability report model and export text

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-047
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-230]
depends_on: [T-001, T-002, T-250]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/unitcheck/**
  - app/src/test/**/core/system/unitcheck/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
```

## Goal
One report says what this unit really allows, so installers and support stop guessing from fake spec sheets.

## Acceptance criteria
- [ ] Report model with every field in REQ-SYS-230; each field can be "unknown" and is labelled "reported" where firmware can falsify it (REQ-SYS-230).
- [ ] Derived flag "multi-window usable" is false when low-RAM or multi-window unsupported (REQ-SYS-230).
- [ ] Plain-text export of the report, stable field order (REQ-SYS-230).
- [ ] Other domains add sections through one registration API (used by T-078, T-103, T-171, T-233).
- [ ] Inputs through the `UnitProbe` interface; no Android classes in the model.

## Out of scope
Android probe implementation and screen (T-071).

## Notes
Evidence: `docs/research/android-platform-headunits.md` feature idea 4, 11.5 (RAM and version falsified on units).
