# Backlog and spec change log

## 2026-11-30: critique pass (three critics: driver UX, feasibility and overnight, consistency and schema)

Each finding was checked against the files before it was acted on. "Applied" means the fix is in the files listed. "Remaining" means the fix is valid but sits in a guarded path (`scripts/`, `.github/`, `docs/workflow/`) or belongs to another owner, so a human or that owner must apply it. The full text a human should apply is in `docs/backlog/INDEX.md` under Concerns.

Neither `scripts/check-specs.sh` nor `scripts/check-agents.sh` was executed: this run had no shell. The spec check was emulated with Grep. The two new requirements (REQ-VEH-125, REQ-UX-216) each have an `Acceptance:` line on the next line, and neither ID existed before. No `.claude/` file was touched. Both scripts must be run before the backlog is loaded.

### Driver UX and usefulness critic

| Finding | Outcome | Where |
|---|---|---|
| Wheel keys (Rank 2) come last; T-236 gated behind adapter code | Applied. T-236 has no dependencies and records only (adb `getevent`, markers fixture). Its detection-rule part moved to new T-254. T-231 depends on T-102 and T-189 only (ADR-0010 point 4 defines the key pipeline, so the paper gate stays) and defines the key stream itself. T-232 no longer needs the adapter interface. New T-255 is the raw-code key test screen. T-237 keeps the status card. T-231, T-232, T-236 and T-255 move to M3. | T-231, T-232, T-236, T-237, T-254, T-255; INDEX M3, M7; catalog HW-01 |
| Stopped unlocks setup against DS-51; specs disagree on Unknown | Applied. REQ-UX-024 now defaults Stopped to restricted for setup until T-023 decides. `design/language.md` section 6 lists options (a) and (b) with DS-51, and names the passenger override as the escape for speed-only units. T-023 has one brief with both Unknown recommendations and DS-51. The manual Driving switch is not offered as an escape, because it only adds restriction. | `design-language.md` REQ-UX-024 and open questions 2 and 3; `design/language.md` section 6; `design/screens.md` states table; T-023 |
| Two clocks on Home | Applied. Clock removed from the default templates. Freed cells go to Speed (now also at 2 and 3 columns) and Pinned. WID-01 and REQ-PLUG-040 lowered to SHOULD. The section 4 drawing still shows the old cell; the designer must redraw it (note added). | `design/screens.md` section 3; REQ-UX-103; catalog WID-01; REQ-PLUG-040 |
| Dock mostly chrome; compact page switching behind Quick settings; Day/Night in three places | Applied. Day/Night removed from the dock, kept in Quick settings only. REQ-SYS-103 reworded to "one control, at most two taps". The dock now holds 4 pinned apps at R-1024, or 3 with the page switcher. On compact windows the page control stays on Home outside the rail. Exact placement is left to the designer. | REQ-UX-106, REQ-UX-011, REQ-SYS-103; `design/screens.md` section 2 and dock note; T-034, T-061 |
| App shortcuts long-press only | Applied. Edit mode offers a visible "App shortcuts" entry in the slot action bar and the "+" picker; long-press is an accelerator only. T-066 now depends on T-063 (edit mode). | REQ-CORE-034; T-066 |
| OBD as separate APK with no discovery path | Applied. The catalog says "separate process or APK (ADR decides)" for WID-08 and HW-07. New REQ-VEH-125: if the provider is a separate APK, the OBD widgets show a "needs the OBD add-on" entry with one explain action. New issue T-256 in M6. ADR-0009's own consequences line already said "setup must guide them". | `vehicle-data-obd-can-obd2.md`; catalog; T-256; ADR-0009 |
| Launch-history surfaces weak; Recent changes under the driver's finger | Applied as the smaller fix. REQ-UX-107 lowered to SHOULD to match REQ-CORE-006. The Recent slot is frozen while restricted. The slot was kept: once Day/Night left the dock, the 3-pinned-app target held without cutting it. | REQ-UX-107, REQ-CORE-006; T-041, T-061 |
| Invisible tap area cycles multi-state slot; media start switches it | Applied. The cycle control is visible; the rest of the slot follows the shown member. While restricted, only guidance start and end switch automatically. | REQ-PLUG-022, REQ-PLUG-031; T-136 |
| WID-02 evidence cell understated | Applied. Every citation was checked: `agama.md` line 70, `carwebguru.md` line 81 and idea 6, `stradaos.md` line 106, `other-launchers-and-oem-uis.md` idea 17. | catalog WID-02 |
| WID-12 MUST vs WID-08 SHOULD | Applied: "MUST if WID-08 ships". | catalog WID-12 |
| Language setting both required and deferred | Applied. REQ-UX-215 deferred; the language step was removed from setup step 2 and from REQ-UX-140. | REQ-UX-215, REQ-UX-140; `design/screens.md` section 9; T-077 |
| RTL mirroring MUST on hypothesis | Applied. REQ-UX-213 keeps start and end layout as MUST, checked by a scan. Mirroring and ar/he glyphs moved to new REQ-UX-216 (SHOULD). | REQ-UX-212, -213, -216; T-077 |
| Jank advisor monitors continuously on weak units | Applied. REQ-CORE-087 lowered to COULD. Sampling happens only in short windows while Parked. The monitor's own cost is measured under NFR-PERF-006. | REQ-CORE-087; T-170 |
| Diagnostics shown on two screens | Applied. REQ-UX-133 is the entry point to the REQ-SYS-230 unit check screen. | REQ-UX-133; T-174 |
| Stale WID-07 note | Applied. | `design/screens.md` section 3 |
| "Playing but silent" after wake not covered | Applied. A T-108 checklist item was added, plus media open question 12 with the proposed follow-up requirement. | T-108; `media-phone-navigation.md` |

### Feasibility and overnight critic

| Finding | Outcome | Where |
|---|---|---|
| Blocker: T-001 cycles through the toolkit ADR | Applied in the backlog file. The toolkit was dropped from the acceptance criteria, and `depends_on: [T-002]` was added. **Remaining:** the copy in `scripts/gh-bootstrap.sh` (guarded). | T-001; INDEX Concerns |
| No issue creates the shared seams | Applied. New T-250 (Clock, FileSystem with write-cut, UnitProbe), size M. It was added to `depends_on` of T-013, T-015, T-016, T-018, T-024, T-047, T-124, T-131, T-132, T-136 and T-160. Later consumers reach it through those issues. | T-250; INDEX |
| Overnight issues implement proposed ADRs | Applied with option (a) where it fits. T-117 was added to T-120 and T-130 to T-133, which shrinks the night-one set unless HD-03 accepts T-117 first. Rejected for T-008: it was decoupled from ADR-0015 instead, and uses only the REQ-ENG-013 fields. Rejected for T-161: it implements nothing beyond REQ-SYS-100. ADR-0007 point 6 says only that illumination is absent unless an adapter supplies it, and T-161 treats illumination as an optional injected input. The Note now says so. | T-008, T-120, T-130 to T-133, T-161 |
| Dependency guard turns off after the first accepted ADR | **Remaining** (`scripts/overnight/lib/guardrails.mjs` is guarded). The text of the fix is in INDEX Concerns. | INDEX |
| T-005 to T-007 checks not run by CI | Applied. New needs-human T-252 wires them into `ci.yml`. | T-252 |
| T-058 self-approved goldens, host-OS rendering | Applied. T-058 now covers the rule plus a synthetic fixture and commits no golden. It tests the comparator inside one run: two token colours must differ, and the same render must match. Its verify is filtered. New T-253 records the home goldens on the host the T-056 ADR names and needs designer approval. T-056 must state the host policy. | T-058, T-253, T-056 |
| T-059 unbounded scope | Applied. Scope is now the reusable assertion, the fixture and the seeded home. Verify is filtered. "All screens" became a rule for each screen issue. | T-059 |
| T-160 and T-208 invented reference values | Applied. New human T-251 commits the almanac fixture, and T-160 reads only from it. T-208 vectors need a cited source, or are marked "formula-derived, unverified". | T-160, T-251, T-208 |
| ADR-0009 background foreground-service start; targetSdk left to the builder | Applied as open points. Choosing a number would be a stack decision. ADR-0003 now requires the accepted ADR to state targetSdk and lists its consequences. ADR-0009 names the missing start trigger and exemption. The gates enforce both: T-002 and T-206 each got an acceptance item, and T-206 also states whether REQ-VEH-125 applies. T-226 tests reconnect after wake on Android 12+. | ADR-0003, ADR-0009, T-226 |
| Architecture claims emulator work is overnight | Applied with option (b). Section 14 now says the emulator layer is human-run for now. | `architecture.md` section 14 |
| Verify filters match earlier issues' tests | Applied. Unique filters in T-124, T-125, T-128, T-129, T-130, T-133, T-137, T-168, T-169 and T-184. | those files |
| T-054 docs scan fails on research quotes | Applied. Scope is string resources, `README.md` and store text; docs/research and docs/specs are excluded. REQ-UX-030 acceptance changed to match. | T-054; REQ-UX-030 |
| T-085 empty scenarios | Applied. Each scenario asserts the fake's event sequence. | T-085 |
| T-078 sysfs differs by host; Robolectric jars | Applied. Reads go through the T-250 seam. **Remaining:** pre-warming the jars is a preflight item (guarded `docs/workflow/`). | T-078; INDEX |
| T-121 JVM CLDR vs Android ICU | Applied. Values are labelled "JVM only"; a T-083 checklist row checks the device. | REQ-UX-224; T-258 |
| T-209 and T-121 too large for the diff limit | Applied. Split into T-257 (defect profiles; T-213 and T-217 now depend on it) and T-258 (locale formatting; T-150 depends on it). | T-209, T-257, T-121, T-258, T-150 |
| T-201 random kill points; T-012 missing T-002 | Applied. Exhaustive cut points through the T-250 fake; T-012 now depends on T-002. | T-201, T-012 |
| T-045 restricted-settings branch unlabelled | Applied. The branch is marked as a hypothesis, the source weakness is noted (6.7 `web`, not opened), and a T-108 check was added. | T-045, T-108 |

### Consistency and schema critic

| Finding | Outcome | Where |
|---|---|---|
| Blocker: no script turns T-ids into issues; 232 bodies fail `parseIssue` | **Remaining** (`scripts/` is guarded). INDEX Concerns now specifies the script. Its creation order is topological, not id order, because the new issues T-250 to T-258 and two corrected edges point to higher ids. INDEX conventions were restated to match. | INDEX |
| T-001 missing edge and cycle | Applied (see the feasibility table). | T-001 |
| Nine MUST UX requirements cited by no issue | Applied, within the schema rule that `requirements` lists own-spec IDs only. REQ-UX-010 went onto the T-052 line and REQ-UX-016 onto the T-055 line (same spec). Cross-spec acceptance items ("verifies REQ-UX-NNN of `<file>`") were added to T-043 (023), T-055 (201), T-060 and T-174 (004, 019), T-061 (011), T-161 (010, 011) and T-167 (015, 016, 028). INDEX states the cross-spec rule once. | those files; INDEX |
| Empty `requirements` in T-001 to T-003 vs schema | Partly rejected. No REQ ID covers bootstrap or the core-package rule, and inventing one to satisfy the parser adds no check. The `issue.mjs` infra exception stays in use, and T-250 uses it too. **Remaining:** document the exception in `docs/workflow/issue-schema.md` (guarded). | INDEX Concerns |
| 24 files cite IDs not in `requirements` | Partly applied. The cross-spec citation rule is now documented, and new or edited items use the "verifies ... of `<file>`" form. The same-spec cases in the 24 listed files were not rewritten in this pass. **Remaining.** | INDEX |
| About 90 acceptance items cite no ID | **Remaining**. The finding is valid but broad. Most items are engineering constraints; moving them to Notes is a mechanical pass for the next run. | — |
| Stale NFR-UX-003/004 text in the design specs | Applied. Past tense; open question 1 closed. | `design/language.md` section 2; `design-language.md` |
| Architecture budget table incomplete | Applied. A header line now says the table is a summary, non-functional.md is authoritative, and it names the omitted limits. | `architecture.md` section 2 |
| `docs/specs/README.md` file table stale | **Remaining**. The file is not owned by the analyst; the owner should regenerate the table. | — |
| Unnumbered new ADRs | Applied. Reserved 0017 (token source format), 0018 (screenshot tests), 0019 (licence); exact paths in verify. | T-051, T-056, T-243 |
| `check-specs.sh` misses design/ and `*` bullets | **Remaining** (guarded). The fix text is in INDEX Concerns. | INDEX |

### Counts after this pass

258 issues (T-001 to T-258), 140 `overnight: true`. The night-one reachability figures (52, 67, 70) were not recomputed. INDEX gives the direction of change.
