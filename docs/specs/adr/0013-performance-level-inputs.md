# 0013: Performance level registry and Recommend inputs

Status: proposed (architect, 2026-11-30). Resolves the `_gap-check.md` contradictions "Recommend button versus spoofed specs" and, for the level, "Frame and thermal measurement on target OS". Level contents stay undefined until measured (PLAN.md decision 2026-11-30).

Context: `shell-performance-level.md` (REQ-CORE-080 to -089) defines one cumulative Low/Medium/High setting, a level registry as data, and a Recommend function that measures frames and reads cheap signals. RAM and Android version are falsified on some units (`performance-low-end-android.md` 3.9 items 1 and 2, `web`); whether `MemoryInfo.totalMem` is also falsified is unknown (3.9 item 3). `FrameMetrics` exists from API 24; `frameOverrunMs` and FrameTimeline need API 31 (3.10, 3.11). The thermal API is absent below Android 10 or 11 and `NONE` may mean unsupported (3.8). REQ-CORE-085 proposes "low-RAM caps at Medium", while the official meaning of the flag is "turn off certain features that require more RAM" (3.7 item 1); `engineering-enablement-performance.md` open question 7 records the conflict.

Decision:
1. Registry: a Kotlin table in `core.perf` mapping each costed capability ID to its minimum level, a provisional flag and a one-line cost note; plugin cost classes map to per-level caps on the number of active plugins and their delivery rate (REQ-PLUG-137, REQ-PLUG-224) in the same table. A capability missing from the registry is enabled only at High (REQ-CORE-082).
2. Runtime: one policy object, observed as state, answers "is capability X enabled" and "what is the cap for Y". Features never compare levels directly. A level change updates the state and every consumer reacts live (REQ-CORE-083).
3. Recommend inputs:
   - Decides: a fixed in-launcher workload of about 5 s (scripted page swipes and a drawer fling), measured with `FrameMetrics` total frame duration on API 24 and higher. The slow-frame threshold is one refresh interval of the display's reported refresh rate (16.7 ms at 60 Hz). On API 31 and higher, overrun is recorded as well, for calibration only.
   - Caps only: the low-RAM flag caps the proposal at Low (proposed; follows the official meaning of the flag and the loss of notification access on such units, `android-platform-headunits.md` 6.2). This replaces the "at most Medium" rule of REQ-CORE-085; the analyst updates that acceptance line.
   - Recorded for calibration, never used to raise the level: memory class, reported total memory, reported API level, processor count, readable CPU maximum frequencies.
   - Not used: thermal status and headroom (absent or ambiguous on likely targets), media performance class (3.10 observation 1).
4. No measurement (API below 24, workload cancelled or failed): the proposal is at most Medium, and Low if the low-RAM flag is set, with the reason "could not measure" (REQ-ENG-033).
5. Thresholds are a versioned data file with provenance (`provisional` until set from device runs, then `measured:<unit models>`; REQ-ENG-034). Provisional values: High when P90 frame duration is at most one refresh interval and slow frames are at most 5%; Medium when P90 is at most 1.5 intervals and slow frames at most 15%; otherwise Low. These numbers have no source; draft D-CORE-29 calibrates them on the reference units.
6. The sustained-jank suggestion (REQ-CORE-087) samples `FrameMetrics` in short windows while home is visible and parked; it never runs continuously and never lowers the level by itself.
7. Initial provisional registry candidates, all unmeasured and none enabled at Low until measured: wallpaper image instead of a solid surface, album art on the media card, page and panel transition animations, icon resolution above the grid cell size, more than the Low cap of live AppWidgets (`appwidget.live_max`, ADR-0004), fast-class delivery rate for plugin widgets. Shadows are not candidates: the design bans them at every level (`docs/specs/design/language.md` principle 6). Blur and translucency are decided by the separate glass level (REQ-CORE-090, REQ-UX-033), not by this registry; Recommend proposes its default from the same frame measurement (changed 2026-12-01, issue #297; architect to review).

Alternatives:
- Spec-based Recommend (RAM and Android version): defeated by falsified values (3.9). Rejected (REQ-CORE-085).
- Thermal-driven automatic downgrade: no API on most likely targets (3.8). Deferred.
- JankStats library: richer data, but a new dependency for what `FrameMetrics` already gives from API 24.

Consequences:
- Easier: one place to tune costs after measurement; Recommend cannot be fooled into High by a spoofed specification.
- Harder: the level is only as good as the calibration runs on real units; until then every entry and the Recommend reason say "provisional".
