# [vehicle] Accept ADR-0009: OBD provider packaging, process and memory budget

Labels: type:adr, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-206
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-121]
depends_on: [T-117]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0009-obd-provider-process.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0009-obd-provider-process.md
  - "! grep -q 'STILL OPEN' docs/specs/adr/0009-obd-provider-process.md"
```

## Goal
Settle how the OBD provider ships and which code is written in-house, so the command-layer issues can run unattended.

## Acceptance criteria
- [ ] ADR-0009 has `Status: accepted`: separate `:obd-provider` APK with its own foreground service and memory budget (NFR-PERF-011) (REQ-VEH-100).
- [ ] It states in-house command layer or a library, and USB serial library or in-house, with licences checked against ADR-0012 (REQ-VEH-100, REQ-VEH-121).
- [ ] It confirms `:vehicle-obd` as a Kotlin JVM library with task `:vehicle-obd:test` (ADR-0003).
- [ ] It names the foreground-service start trigger and the background-start exemption it relies on for reconnect after wake, closing the ADR-0009 open point; T-226 checks it on a unit (REQ-VEH-100).
- [ ] It states whether the provider is a separate APK, which decides whether T-256 (REQ-VEH-125) applies.

## Out of scope
The plugin contract (T-117).

## Notes
needs-human: owner acceptance; any library needs an accepted ADR. Replaces draft D-VEH-19. Resolves `_gap-check.md` contradiction "OBD provider placement".
