# 0004: AppWidget hosting and failure containment

Status: accepted (owner, 2026-12-04). Proposed by the architect, 2026-11-30. Picks the isolation option for draft D-PLUG-01 from `widgets-and-plugin-platform.md` "Isolation options". Spike D-PLUG-02 confirms or changes points 2 to 4.

Context: NFR-EXT-003 asks that no third-party code crash or hang home. Standard AppWidgets inflate the provider's RemoteViews, and hold their bitmaps, inside the launcher process (`plugin-and-widget-architecture.md` F2, F7, `official`). RemoteViews carry no provider code; only a fixed set of framework views is inflated (F1). The real risks are exceptions during inflation or drawing, image memory, and main-thread time. AOSP main catches widget exceptions and supports an inflation executor (F10), but that is unchecked on the Android 9 to 13 versions head units run. Out-of-process embedding (`SurfaceControlViewHost`, F12) needs API 30, so it is absent on the likely budget units. No source covers AppWidget memory or failures on head units (`android-platform-headunits.md` 5.5).

Decision: Option A (in-process host with containment) on every API level, stated as a documented exception to NFR-EXT-003 (option D), with the number of live AppWidgets limited by the performance level registry (part of option C). Option B is deferred.
1. The launcher process hosts AppWidgets with one `AppWidgetHost`; there is no secondary widget process. `FEATURE_APP_WIDGETS` is checked at run time (REQ-PLUG-010).
2. Containment: a launcher subclass of the host view catches `RuntimeException` during apply, measure, layout and draw, replaces only that widget with a launcher-drawn error state naming the provider (REQ-PLUG-014), and counts the failure toward that widget's quarantine. That these overrides catch the failures on API 26 to 33 is a hypothesis; the fault-injection plugin (REQ-ENG-012) on the API 29 emulator and spike D-PLUG-02 on one real unit confirm it.
3. Main thread: no AppWidget is bound, inflated or updated before the first home frame (REQ-PLUG-001). After the first frame, widgets inflate one per frame; where the framework's executor option exists (API level not confirmed, F10) inflation runs on a background executor.
4. Image memory: per-widget limit proposed at one full-screen ARGB_8888 buffer of the unit's display (about 2.3 MB at 1024x600, `performance-low-end-android.md` 3.4 item 2, derived), unmeasured. No pre-apply way to measure RemoteViews image size was found in the research; the proposed mechanism is a post-apply walk of the inflated view's drawables, replacing an oversized widget with "Widget too large for this unit". If D-PLUG-02 shows the transient allocation itself is the danger, REQ-PLUG-015 is downgraded rather than faked.
5. Crash attribution: the host keeps the ID of the widget it is applying or drawing; the uncaught-exception handler writes it to the crash log, so safe mode suspends only that widget (REQ-SYS-051). Native crashes cannot be attributed; then all third-party items are suspended (REQ-SYS-050).
6. A registry entry `appwidget.live_max` limits live AppWidgets per level; its values are provisional until measured (NFR-PERF-010, ADR-0013). Above the limit, extra AppWidgets show their placeholder with a tap-to-show action.
7. First frame: a placed AppWidget shows a launcher-drawn placeholder with the provider label and icon. Caching a bitmap snapshot of the last rendering is deferred (costs memory and disk; measure first).
8. NFR-EXT-003 is reworded in `non-functional.md`: third-party code never runs in the launcher; RemoteViews inflation is the one accepted exception, contained by this ADR.

Alternatives:
- B, host process plus `SurfaceControlViewHost`: true isolation, but API 30+ only, a second runtime footprint on 1 to 2 GB units, and unmeasured compositing cost. Reconsider when a reference unit on API 30+ exists and its memory is measured.
- C alone, no AppWidgets on weak units: users lose widgets they already own (`plugin-and-widget-architecture.md` idea 3).
- No AppWidgets at all: breaks NFR-EXT-002 and the catalog rows WID-09 and PLUG-03.

Consequences:
- Easier: works on every API level the units run; existing media and navigation widgets keep working.
- Harder: out-of-memory errors and long main-thread inflation are not fully containable; they are limited by the image cap, the per-level count limit, one-per-frame inflation and safe mode. AppWidget memory counts against NFR-PERF-005, so its measurement includes two AppWidgets.
- Catalog row PLUG-03 ("rendering outside launcher process") needs the wording proposed in `widgets-and-plugin-platform.md` (analyst).
