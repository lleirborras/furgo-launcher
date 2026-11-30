# [system] Validate, preview and atomically apply an imported configuration

Labels: type:feature, area:system, size:M, risk:high, needs-human

```agent-meta
id: T-181
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-061, REQ-CORE-062]
depends_on: [T-013, T-180]
area: system
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/core/state/backup/**
  - app/src/test/**/core/state/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigImport*'
```

## Goal
An imported file, possibly from a stranger, either applies completely after the user sees what will change, or changes nothing.

## Acceptance criteria
- [ ] Validation rejects truncated input, input over the size cap (1 MB, architecture.md section 15), a wrong type marker, out-of-range values, intent URIs with extras and embedded binaries, each with a distinct message (REQ-CORE-061, REQ-CORE-062).
- [ ] Unknown fields are ignored (REQ-CORE-062).
- [ ] A preview lists pages, missing apps and differing settings without changing anything (REQ-CORE-061).
- [ ] Apply is all-or-nothing through the T-013 store; a fault injected mid-apply leaves the stored configuration equal to before (REQ-CORE-061).
- [ ] JVM tests for every rejection case and the fault injection.

## Out of scope
UI, file picker, snapshots.

## Notes
needs-human: risk high because it parses untrusted input (never overnight under the schema); the security-reviewer must pass the rejection rule set.
