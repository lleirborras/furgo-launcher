# [core] Run first-run setup as a resumable step machine

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-046
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-040, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048]
depends_on: [T-045]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/setup/**
  - app/src/test/**/core/state/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupFlow*'
```

## Goal
Setup can be skipped at any step and resumes where it stopped after a restart or a sleep and wake, so a unit that sleeps mid-setup does not start over.

## Acceptance criteria
- [ ] Steps in order: default home, default apps, feature permissions (generated from the T-045 registry), unit step, performance Recommend (REQ-CORE-040, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048).
- [ ] Each step can be completed or skipped; progress is persisted after each step through the store interface; a new instance restores the current step (REQ-CORE-040).
- [ ] Setup can be re-entered from settings; completed steps show their result (REQ-CORE-040).
- [ ] JVM tests: skip all; kill at step 3 and resume; re-entry.

## Out of scope
Screens and system prompts (T-068).

## Notes
Step order is a hypothesis for the designer (`docs/research/_gap-check.md`: onboarding not researched).
