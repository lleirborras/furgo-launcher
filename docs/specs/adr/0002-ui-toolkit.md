# 0002: UI toolkit decision framework and prototype protocol

Status: proposed (architect, 2026-11-30). This ADR fixes how the toolkit is chosen, not which one. It becomes the record of the choice (draft D-CORE-01) when the measurements below are added and the owner accepts it.

Context: No Views-versus-Compose comparison exists on low-end hardware; Google's numbers come from a Pixel 6 with full ahead-of-time compilation (`performance-low-end-android.md` 3.1 items 1 and 5). Compose is a library, so its code runs interpreted or JIT-compiled until a Baseline Profile is compiled (3.1 item 3), and a sideloaded APK may wait a long time for that compilation on a head unit (3.6 items 6 and 8, the second `unverified`). The launcher cold-starts at most ignitions (3.9 item 7, `unverified`). Picking a toolkit without a measurement on the weakest unit is the first listed risk (section 6 risk 1).

Decision:
1. One toolkit for every launcher-owned screen, unless the measurement shows that a mixed setup pays for itself. Two toolkits mean two component sets to keep consistent (NFR-UX-007) and a larger APK.
2. Prototype protocol. Build two throwaway apps under `prototype/` (never shipped, own applicationIds with a `.proto.views` and `.proto.compose` suffix), each with the same screens and hard-coded token values:
   - Home at 1024x600: 12 shortcut tiles at the Tier D size (NFR-UX-004), a dock, two widget placeholders, two pages with page swipe.
   - Drawer: 150 synthetic apps with 96 px icons, scrolling list or pages as in `docs/specs/design/screens.md`.
   - Views variant: framework views plus custom-drawn tiles, `RecyclerView` for the drawer. Compose variant: Compose foundation with lazy layouts, stable keys.
   - Both: release-like build (R8, non-debuggable, profileable), each with its own Baseline Profile.
3. Measurements, per prototype, on the weakest reference unit R1 (non-functional.md), with the REQ-ENG-023 script or Macrobenchmark where it runs:
   - TTID and TTFD, median of 10 cold starts, in two compilation states: none (fresh install; resetting compilation state needs a reinstall before Android 14, `performance-low-end-android.md` 3.11) and profile compiled (`cmd package compile -r bg-dexopt`, checked with `dumpsys package dexopt`).
   - Frame percentiles P50, P90, P95, P99, janky-frame share and frozen-frame count for 10 page swipes and 5 drawer flings, with the metric per API level of NFR-PERF-004.
   - Total PSS after 2 minutes idle on home; APK size.
   - Emulator runs check that the prototypes work; their numbers are not used.
4. Decision rule: choose Compose only if, on R1 with no compiled profile, its TTID median is within 10% of the Views prototype, its drawer P95 frame time is within 10%, and its PSS is at most 15 MB higher. Otherwise choose Views. A tie goes to Views (platform code, no library JIT on first run). A mixed setup (Views home and drawer, Compose for settings and setup) is accepted only if the first opening of a Compose settings screen on R1 with no compiled profile stays under the NFR-PERF-002 budget.
5. Architect's prior, a hypothesis that the measurement confirms or overturns: Views for home and drawer, because launcher startup at most ignitions may run without a compiled profile on sideloaded units, which costs a library toolkit more than platform views (3.1 item 3, 3.6 items 6 and 8). The measurement that confirms it is rule 4 on R1 with no compiled profile.
6. Until this ADR is accepted, no issue renders UI with either toolkit. `core` packages (ADR-0003) stay toolkit-free, so all logic proceeds.
7. Follow-on decisions that wait for this one: token source format and generation (draft D-UX-01), JVM screenshot library (draft D-ENG-01), toolkit artifacts added to ADR-0012.

Alternatives:
- Choose Compose now: faster UI development and parity on a Pixel 6, but the evidence does not cover the target hardware or the unprofiled first runs that sideloading may cause.
- Choose Views now: lowest startup risk by reasoning, but unmeasured too, and more UI code.
- Mixed by default (the preflight recommendation): kept as an allowed outcome of rule 4, not as the default.

Consequences:
- Easier: the choice rests on numbers from the unit drivers will use, and the same script later checks NFR-PERF-001 and NFR-PERF-004.
- Harder: every UI issue waits for a real unit and a human-supervised benchmark; this is the main blocker for UI work in the first nights.
- If no unit is available, the decision stays open; it is not made on emulator numbers.
