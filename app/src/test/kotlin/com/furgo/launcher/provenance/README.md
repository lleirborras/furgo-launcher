# Fixture provenance header (REQ-ENG-013)

`FixtureProvenanceTest` scans:

- every regular file under a directory named `fixtures`, `fixture` or `testFixtures` (any case);
- every `*.profile` file under `tools/avd/` (any case). Scripts and READMEs there are not scanned.

Not scanned: `.git`, `.gradle`, `.idea`, `.kotlin`, `.claude`, `node_modules`, and `build` at the
repository root or directly under a module (`<module>/build`) when outside a fixtures directory.
Inside a fixtures directory nothing is skipped except `.gitkeep` and `.DS_Store`. Other dotfiles are scanned.
A symlink under a fixtures directory is a violation and is never followed or read. Special files
(FIFOs, devices) are skipped. At most the first 8192 bytes of a file are read, and at most the first
512 characters of each of the first 20 lines are matched.

## Header

A file passes when its first 20 lines hold comment lines `provenance: <kind>` plus the fields below,
one per line. A comment prefix is required: `#`, `//`, `--`, `;`, `/*`, `*` or `<!--`. A trailing `*/`
or `-->` is dropped. Bare lines and CSV data rows never count. A leading UTF-8 byte order mark is ignored.
Field names are lower case. Each field may appear once. `date` is `yyyy-MM-dd`.

| provenance | required fields | optional |
|---|---|---|
| `synthetic` (hand-written or generated) | `finding` (the research finding it imitates) | |
| `captured` (emulator or host tool output) | `emulator-profile`, `date` | |
| `recorded` (real unit) | `unit-model`, `adapter` or `source`, `date` | `firmware-family`, `vehicle` |

`adapter` or `source` follows the T-008 acceptance criteria; REQ-ENG-013 names only the adapter.
`vehicle` is make, model and year only. The scan fails on an unmasked 17-character VIN and on a
decimal latitude and longitude pair in a header. The failure message never echoes the value.

Example:

```
# provenance: captured
# emulator-profile: head-unit-1024x600
# date: 2026-12-01
```

## Sidecar

For files that cannot hold comment lines (JSON, XML, binary) put the same header lines, with comment
prefixes, in `<name>.provenance` next to the file. A sidecar needs a matching fixture, and a fixture
with a sidecar needs no inline header (the sidecar is the header that is checked).

## Profiles under tools/avd (REQ-ENG-002)

T-009's file naming is not fixed. The narrowest rule: a density definition is a file named `*.profile`
anywhere under `tools/avd/`. In these files the `provenance` field may be a bare line, `provenance: x`
or `provenance=x`, as well as a comment line, and two more values are accepted:

| value | meaning | rule |
|---|---|---|
| `hypothesis` | like `synthetic` | no other field required |
| `measured:<unit model>` | like `recorded` | the unit model must not be empty |

The three kinds above are also accepted in profiles, with their own required fields.
`hypothesis` and `measured:` are not accepted in fixtures.

## Notes

A test that claims to reproduce real-unit behaviour must use a `recorded` fixture.
Nothing is taken from ADR-0015 (proposed). JSON Lines recordings (architecture.md) are a future variant
for T-118 and ADR-0015: they would use a sidecar until then.

Gradle: `app/build.gradle.kts` declares the scanned files as inputs of the unit test tasks, so a
fixture-only change re-runs the tests even with the build cache on. Its patterns cover the directory
spellings `fixtures`, `Fixtures`, `fixture`, `Fixture`, `testFixtures`; other casings are scanned by the
test but do not invalidate the cache.
