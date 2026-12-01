# Fixture provenance header (REQ-ENG-013)

`FixtureProvenanceTest` scans every file under any directory named `fixtures`
and every file under `tools/avd/`. Directories `.git`, `.gradle`, `.idea`,
`.kotlin`, `.claude`, `build` and `node_modules` are skipped.

A file passes when its first 20 lines hold a comment line `provenance: <kind>`
plus the fields below, one per line. Comment prefixes: `#`, `//`, `--`, `;`, `/*`, `*`.
Field names are lower case. `date` is `yyyy-MM-dd`.

| provenance | required fields | optional |
|---|---|---|
| `synthetic` (hand-written or generated) | `finding` (the research finding it imitates) | |
| `captured` (emulator or host tool output) | `emulator-profile`, `date` | |
| `recorded` (real unit) | `unit-model`, `adapter` or `source`, `date` | `firmware-family`, `vehicle` |

Example:

```
# provenance: captured
# emulator-profile: head-unit-1024x600
# date: 2026-12-01
```

A test that claims to reproduce real-unit behaviour must use a `recorded` fixture.
The format uses only the fields REQ-ENG-013 names. Nothing is taken from ADR-0015
(proposed). Formats that cannot hold comment lines (strict JSON) are not covered yet.
