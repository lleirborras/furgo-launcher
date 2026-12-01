# Performance level setting and Recommend

Status: draft
Catalog ref: SYS-05, SYS-06; refines the NFR-PERF-010 idea in `non-functional.md`
Hardware: none to run. Calibration of the Recommend thresholds and of each level's contents needs measurements on real head units (reference devices, not yet defined).

Related: `shell-and-first-run.md` (REQ-CORE-048 setup step), `boot-resume-and-system-behavior-update-privacy-diagnostics.md` (REQ-SYS-230 unit check), `boot-resume-and-system-behavior-display-and-driving.md` (REQ-SYS-125 motion while moving), `non-functional.md` NFR-PERF.

## Goal

Aftermarket head units range from very weak to strong, and their reported specifications are often false. The owner wants one simple choice, Low, Medium or High, that trades visual richness for speed, plus a Recommend button that picks a sensible level for this unit by measuring it. The driver benefits from a launcher that stays smooth on a weak unit and looks richer on a strong one, without understanding the technical knobs. This spec defines the mechanics only. What each level turns on is deliberately not defined here: it is set from measurements on real units (PLAN.md decision 2026-11-30).

Evidence base: NFR-PERF-010 idea (owner's shape: one setting, cumulative levels, user-changeable, Recommend suggests, user decides); StradaOS tells users on slow units to turn off the live map under a Performance setting (`other-launchers-and-oem-uis.md` feature idea 20, `official` project claim); CarWebGuru gates its 3D theme behind a device compatibility test and has quality settings (`carwebguru.md` sections 4 and 11, `official`); RAM and Android version are falsified on some units, so a spec-only recommendation can be wrong (`performance-low-end-android.md` 3.9 and 3.10, `web` and `official`; contradiction recorded in `_gap-check.md`).

## Definitions

- **Costed capability**: any launcher feature, built-in widget behavior, or plugin behavior with a measurable frame, memory or CPU cost that the level may switch off or reduce. Each has a minimum level at which it is enabled.
- **Level registry**: the data that maps each costed capability to its minimum level. It is data, not code spread across features.

## Requirements

- REQ-CORE-080 (MUST): One setting offers the levels Low, Medium and High. Before the user has run Recommend or chosen a level, the level is Low.
  - Acceptance: Fresh install: settings show Low selected. The setting offers exactly three levels.
  - Evidence: NFR-PERF-010 idea. Default Low is a hypothesis: Low is the only level required to meet every NFR-PERF budget on the weakest unit, so it is the safe state until the unit is known; setup offers Recommend at once (REQ-CORE-048).
- REQ-CORE-081 (MUST): Levels are cumulative. Every costed capability enabled at a level is also enabled at every higher level. There are no per-capability toggles, except a reduce-motion switch (REQ-CORE-086), the glass level (REQ-UX-033, REQ-CORE-090) and the global panel opacity (REQ-UX-036).
  - Acceptance: JVM test over the level registry: for every capability, enabled(Low) implies enabled(Medium) implies enabled(High). Settings contain no per-effect switch other than reduce motion, the glass level and the global panel opacity.
  - Evidence: NFR-PERF-010 idea. Glass level and panel opacity added as exceptions on 2026-12-01 (issue #297, owner decision).
- REQ-CORE-082 (MUST): Whether a costed capability is enabled is decided only by the level registry and the current level, except the blur and translucency capabilities, which the glass level decides (REQ-CORE-090). Built-in features and plugins declare their capabilities and a cost class; the registry assigns the minimum level. Until measurements exist, every registry entry is marked as provisional.
  - Acceptance: JVM test: a capability not in the registry is treated as enabled only at High. Code review check: no feature compares the level directly. The performance settings screen marks provisional entries as provisional.
  - Evidence: NFR-PERF-010 idea ("how widgets and plugins declare their cost" open); `performance-low-end-android.md` feature ideas 2 and 10 (candidate knobs with documented cost; caps are a proposal with no source).
- REQ-CORE-083 (MUST): Changing the level takes effect on home without restarting the launcher and without losing layout, widget placement or settings.
  - Acceptance: On a head unit, change the level High to Low to High while a widget is on home: no process restart (same PID), layout unchanged, capabilities switch at each change.
  - Evidence: NFR-PERF-010 idea ("the user can change the level at any time").
- REQ-CORE-084 (MUST): Recommend runs a short, fixed workload in the launcher's own UI, measures frame durations with platform frame-timing APIs available on the unit's Android version, reads cheap device signals (low-RAM flag, per-app memory class, reported total memory, API level), and proposes a level with a one-sentence reason in plain words. It shows progress, can be cancelled, and never changes the level unless the user accepts.
  - Acceptance: Run Recommend on two emulator profiles: a proposal and a reason are shown; cancel during the run: the level is unchanged; dismiss the proposal: the level is unchanged; accept: the level is set.
  - Evidence: `performance-low-end-android.md` feature idea 1 and 3.10 (FrameMetrics from API 24, JankStats; `official`); 3.11 (frameOverrunMs and FrameTimeline only on Android 12+, so the workload must not depend on them).
- REQ-CORE-085 (MUST): The recommendation is a deterministic function of its measured and reported inputs, with its thresholds held as data. When measured frame performance and reported specifications disagree, the measurement decides.
  - Acceptance: JVM tests: identical inputs give identical output; a unit reporting 4 GB RAM with frame measurements in the Low band gets Low; a unit reporting the low-RAM flag gets at most Medium regardless of frame results (provisional rule, see Open questions 2).
  - Evidence: spoofed RAM and Android version (`performance-low-end-android.md` 3.9 items 1 to 3, `web`; `android-platform-headunits.md` 11.5, `web`); `_gap-check.md` contradiction "Recommend button versus spoofed specs".
- REQ-CORE-086 (MUST): A reduce-motion switch, independent of the level, turns off non-essential animation in the launcher at every level. The level and the switch never re-enable motion that the driving-state rule REQ-SYS-125 has stopped.
  - Acceptance: With the switch on, opening the drawer, entering edit mode and changing page happen without animated transitions (screen recording). JVM table test over level, switch and a fake "moving motion stop" input: ambient motion is never allowed while the stop input is set.
  - Evidence: NFR-PERF-010 idea (reduce motion as the only exception); `driver-ux-and-safety.md` DS-26 and feature idea 10. The moving rule itself is REQ-SYS-125 in `boot-resume-and-system-behavior-display-and-driving.md`.
- REQ-CORE-087 (COULD): If frame measurements stay poor over a sustained period at the current level, the launcher suggests a lower level. Frames are sampled only in short windows while Parked and home is visible, never continuously. The suggestion is shown only while Parked, can be dismissed, and is not repeated for the same level within a set period. The launcher never lowers the level by itself.
  - Acceptance: JVM test with recorded frame series: a sustained poor series produces one suggestion; a short spike produces none; after dismissal no second suggestion within the quiet period; no sampling window opens while the fake driving state is not Parked. The monitor's own CPU cost, with sampling active, is measured on R1 under NFR-PERF-006 and recorded (needs-human).
  - Evidence: NFR-PERF-010 idea (automatic downgrade open); `performance-low-end-android.md` feature idea 9 ("suggest, never switch silently" is a proposal; no source on user reaction); `_gap-check.md` "Frame and thermal measurement" (frame APIs limited below API 24 and 31). Lowered to COULD on 2026-11-30: Recommend (REQ-CORE-084) already covers the driver-visible need, and continuous monitoring costs most on the weak units it targets.
- REQ-CORE-088 (SHOULD): The unit check screen (REQ-SYS-230) shows the inputs and result of the last Recommend run: measured frame statistics, signals read, proposed level, and date. They are included in its text export.
  - Acceptance: After a Recommend run, the screen shows those fields and the export contains them.
  - Evidence: `performance-low-end-android.md` feature idea 8 (diagnostics screen and export).
- REQ-CORE-089 (MUST): Changing the level, changing the reduce-motion switch, and running Recommend are setup actions, allowed only in Parked or Unknown driving state (REQ-CORE-052). The current level stays visible in every state.
  - Acceptance: With a fake driving state in Moving, the level control and the Recommend button are dimmed and show the parked message.
  - Evidence: `driver-ux-and-safety.md` DS-28. Running a frame workload while driving would also show moving content (DS-26).

- REQ-CORE-090 (MUST): The Recommend run of REQ-CORE-084 also proposes a default glass level (Blur, Translucent or Solid; REQ-UX-033) from the same measured frame durations, with a second workload step that draws a translucent panel and a blurred panel over a moving backdrop. The proposal comes from a frame-time budget held as data, with thresholds `provisional` until measured (REQ-CORE-085). Rules: below API 31 the proposal is at most Translucent and the blur workload step is skipped (Blur falls back to Translucent, REQ-UX-033); the measurement decides; a failed or missing measurement, or the low-RAM flag, proposes Solid; Recommend never changes the glass level by itself: the proposal is applied only by Apply, in the Performance screen result (REQ-UX-132) and in the setup step (REQ-CORE-048), and it never overwrites a level the owner chose; changing the glass level is a setup action allowed only in Parked or Unknown (REQ-CORE-089). The glass level takes effect live, without restart (REQ-CORE-083).
  - Acceptance: JVM table test: frame statistics in each of three bands give Blur, Translucent, Solid; no measurement gives Solid; low-RAM flag gives Solid; on a fake API 30 with frame statistics in the best band the proposal is Translucent and the blur step is not run; with an owner-chosen level set, the result is shown as a proposal and the level is unchanged until Apply; with no owner-chosen level, the proposal is also not applied until Apply; with a fake Moving state the glass control is dimmed with the parked message.
  - Evidence: owner decision 2026-12-01 (issue #297): the unit picks the default from a measured frame-time budget and the owner can change it; REQ-UX-034; performance 3.3 item 4 and open question 9 (GPU cost unmeasured). Which band maps to which level, and whether the performance level caps glass, are open (below).

## Out of scope

- What each level enables. Set by the architect from measurements (D-CORE-29), recorded in `non-functional.md` NFR-PERF-010.
- Budget numbers: architect (`non-functional.md`).
- Plugin cost declaration format: plugin domain contract; this spec only requires that one exists (REQ-CORE-082).

## Open questions

1. Recommend workload duration and the frame-time thresholds per level: architect, from reference-unit measurements (D-CORE-29). Until then thresholds are placeholders and the feature must say "provisional" in its reason text.
2. Should the low-RAM flag cap the recommendation (REQ-CORE-085 provisional rule)? Proposed yes, because low-RAM units also lose notification access (`android-platform-headunits.md` 6.2), but no measurement supports it yet.
3. Is a fourth level needed? NFR-PERF-010 allows more levels if testing shows a need.
4. Does Recommend run again automatically after a launcher update that changes the registry? Proposed: no; the launcher shows a parked-only hint.
5. Glass default (REQ-CORE-090): the frame-time bands for Blur and Translucent, and whether the performance level Low caps the glass level at Solid (open; proposed independent). Architect, from reference-unit measurements (D-CORE-29).

## Assumptions (with source or "unverified")

- `FrameMetrics` is available from API 24 (`performance-low-end-android.md` 3.10, `official`); behavior on head-unit firmware is `unverified`.
- Whether `MemoryInfo.totalMem` is also spoofed is unknown (`performance-low-end-android.md` 3.9 item 3); REQ-CORE-085 does not rely on it.
- Emulator frame timings say nothing about real units; emulator runs only test the mechanism.

## Cut or deferred

- **Heat-aware automatic throttling.** Deferred: the thermal API is absent below Android 10 or 11 and may report nothing on head units (`performance-low-end-android.md` Risks 4); likely target units run 8.1 to 10.
- **Automatic silent downgrade on jank.** Cut in favor of a parked-only suggestion (REQ-CORE-087); the owner's shape says the user decides.
- **Spec-only Recommend (RAM and Android version rules alone).** Cut: specs are falsified on some units (`performance-low-end-android.md` 3.9).
- **Per-effect toggles (shadows, animations individually).** Cut: contradicts the cumulative one-switch design; reduce motion, the glass level (REQ-CORE-090) and the global panel opacity (REQ-UX-036) are the only exceptions (owner decision 2026-12-01). Blur and translucency were in this cut; they now have the glass level.
- **Head-unit vitals widget (CPU, memory, temperature).** Not in this domain; the widget domain may pick it up (`other-launchers-and-oem-uis.md` feature idea 21).
