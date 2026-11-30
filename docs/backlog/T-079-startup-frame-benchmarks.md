# [infra] Add startup and frame-timing benchmarks

Labels: type:chore, area:infra, size:M, risk:med, needs-human

```agent-meta
id: T-079
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-020, REQ-ENG-021, REQ-ENG-022, REQ-ENG-024]
depends_on: [T-011, T-057]
area: infra
size: M
risk: med
overnight: false
files_hint:
  - benchmark/**
  - app/build.gradle*
  - app/src/main/**/ui/home/**
verify:
  - ./gradlew :benchmark:assemble
```

## Goal
The project can measure cold start, warm return and swipe smoothness the same way on every unit.

## Acceptance criteria
- [ ] Startup benchmarks for TTID and TTFD with compilation modes None and Partial (REQ-ENG-020).
- [ ] Warm return-to-home benchmark (REQ-ENG-020).
- [ ] Frame-timing benchmarks for home swipe and drawer scroll; the metric is chosen by API level and named in the output, with a frozen-frame count (REQ-ENG-022).
- [ ] The launcher reports fully drawn when visible tiles show cached content or placeholders (REQ-ENG-020).
- [ ] The benchmark target is non-debuggable and profileable (REQ-ENG-024).
- [ ] No budget threshold is applied to emulator output (REQ-ENG-021).

## Out of scope
Running on real units (T-082 checklist). CI wiring.

## Notes
needs-human: running the benchmarks needs a device; `:benchmark:assemble` only proves they build.
