# 0008: Default home detection and fix route on Android 8 to 13

Status: proposed (architect, 2026-11-30). Resolves the `_gap-check.md` contradiction "Default launcher persistence" as far as an ordinary app can; the API 26 to 28 mechanism is confirmed by spike D-SYS-03.

Context: Users report the stock launcher reappearing at startup and the default being forgotten (`android-platform-headunits.md` 1.2, 1.3; `user-pain-points.md` Rank 4). `RoleManager.ROLE_HOME` exists from API 29 only (1.1, `official (excerpt)`); the Android 8 and 9 mechanism was not sourced (gap 8), yet those versions are the likeliest on budget units. Reported Android versions are sometimes falsified, and whether `SDK_INT` is affected is unknown (11.5, risks). REQ-SYS-010 to -013 and REQ-CORE-042 need a detection and a fix route per API level.

Decision:
1. API 29 and higher: detection by `RoleManager.isRoleHeld(ROLE_HOME)`; fix by `createRequestRoleIntent(ROLE_HOME)` with `RESULT_OK` and `RESULT_CANCELED` both handled (1.1).
2. API 26 to 28 (hypothesis, general platform behaviour not in the research; D-SYS-03 confirms on an API 26 or 28 emulator and on a real 8.1 or 9 unit):
   - Detection: resolve the `MAIN`/`HOME` intent with `MATCH_DEFAULT_ONLY`. Our package means default; another launcher's package means "other default"; the system chooser means "no default"; anything else, or an exception, means "unknown".
   - Fix route: open `Settings.ACTION_HOME_SETTINGS` if it resolves; else start the `HOME` intent, which shows the chooser when no default is set; else show written instructions. Never crash when nothing resolves (REQ-SYS-011).
3. Version spoofing: role calls are wrapped so that a missing class or method falls back to the API 26 to 28 path, and a failure in both yields "unknown", which shows in settings and never as a home notice (REQ-SYS-010).
4. Persistence: an ordinary app cannot stop firmware from restoring the stock launcher. The launcher re-checks on every start path and visible event and offers the mitigations already specified: the non-modal notice while parked (REQ-SYS-010), the optional "return to home after power-on" (REQ-SYS-012; off by default; works on API 29+ only with a visible window or overlay permission, 2.4), and the "Leave this launcher" action (REQ-SYS-013).
5. Not done in v1: disabling or hiding the stock launcher (needs privilege; REQ-CORE-042 forbids it), and a system-signed build (11.1, 11.2; human decision HD-12).

Alternatives:
- System-signed build on FYT test-key firmware: holds home reliably and stays resident, but fails on vendor-keyed firmware, wipes data when switching builds, and a wrong privileged-permission allowlist can stop an Android 9+ unit from booting (11.1, 11.2). Deferred to HD-12.
- Clearing other launchers' preferred activity: needs a system permission. Not possible.

Consequences:
- Easier: one detector interface with two implementations, fake in tests.
- Harder: on API 26 to 28 units the status stays "unknown" until D-SYS-03 reports; the persistence problem is detected and explained, not prevented.
