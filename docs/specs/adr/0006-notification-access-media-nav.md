# 0006: Notification access and fallbacks for now-playing and navigation guidance

Status: proposed (architect, 2026-11-30). Closes draft D-MEDIA-01 (media access path, module boundary, fake-session approach) and resolves the `_gap-check.md` contradiction "Notification access as the main data path".

Context: An unprivileged app reaches other apps' media sessions only through an enabled notification listener; the alternative permission `MEDIA_CONTENT_CONTROL` is not available to ordinary apps (`android-platform-headunits.md` 6.1, `official`; that the permission is privileged is general platform knowledge, not sourced in the research). Notification listeners cannot be enabled on low-RAM devices up to Android 10 (6.2, `official`), and are behind "Allow restricted settings" for sideloads on Android 13 (6.6, 6.7). AGAMA and CarWebGuru read navigation guidance from notifications (`media-phone-navigation-guidance.md`). Accessibility services are switched off after wake on several units and restricted on Android 13 (7.3). The budget profile (about 1 GB, Android 9) is exactly the exposed combination, but whether real units set the low-RAM flag is unknown (6.3, gap 4).

Decision:
1. One path: the launcher's own `NotificationListenerService`, running in the launcher process, gives media sessions (`MediaSessionManager.getActiveSessions` with the listener component) and the chosen navigation app's guidance notifications. No accessibility service, for any function in this domain or elsewhere.
2. Access state is computed once by the feature-status resolver (REQ-CORE-045, REQ-MEDIA-001): granted; not granted; unsupported (low-RAM flag and API 29 or lower); restricted (API 33 or higher, not granted after the user returned from the system screen).
3. Fallbacks:
   - Unsupported or not granted, media: the card shows its reason and next step, and the player tile opens the chosen player. Transport-only buttons (REQ-MEDIA-017) ship only if spike D-MEDIA-17 confirms that `AudioManager.dispatchMediaKeyEvent` reaches the active player on the reference unit; that mechanism is a hypothesis (not in the research).
   - Unsupported or not granted, navigation: the guidance widget becomes the open-navigation tile (REQ-NAV-012). No other guidance source is attempted.
   - Restricted (Android 13): a guided step with the "Allow restricted settings" instructions (REQ-CORE-045, REQ-ENG-043).
   - Disconnected listener: `requestRebind` on each visible event and on disconnect (REQ-MEDIA-002, `android-platform-headunits.md` 6.5).
4. Data minimisation: the listener drops every notification except those from packages with an active media session, from the user's chosen navigation app, and, only if spike D-MEDIA-19 confirms it as the call-state source, call notifications from the app resolved for the Bluetooth-phone slot (REQ-MEDIA-041, REQ-MEDIA-045). It stores only the media last-known state (title, artist, art reference, package, playing flag; ADR-0011). It never mirrors or stores other notification content, and call state is held in memory only. The optional priority-only interruption filter (REQ-MEDIA-047) uses the same listener access.
5. Threading: listener callbacks arrive on the main thread (6.5); the service copies the few needed fields and hands them to a background thread at once. Album art is decoded off the main thread at display size (REQ-MEDIA-012).
6. Module and packages: `:app`; interfaces and logic in `core.media`, `core.nav`, `core.phone`, `core.voice`; framework adapters (listener, session controllers, media key dispatch) in `platform.media` and `platform.nav`.
7. Fake-session approach: launcher-owned interfaces `MediaSessionSource` and `GuidanceNotificationSource` in `core`; all logic tests use in-memory fakes on the JVM (REQ-MEDIA-013). Robolectric is used only for tests of the `platform` adapters.

Alternatives:
- `MEDIA_CONTENT_CONTROL` through a system-signed build: works only on firmware signed with a known key (`android-platform-headunits.md` 11.2); see HD-12.
- Accessibility service for guidance or media: switched off after wake and restricted on Android 13 (7.3). Rejected.
- AppWidgets of the player as the only now-playing surface: they work without notification access, but cannot be themed or sized for driving (`driver-ux-and-safety.md` section 5). Kept as a user option through the widget host, not as the main path.

Consequences:
- Easier: one permission, one listener, testable logic.
- Harder: on a low-RAM unit with Android 10 or lower, now-playing and guidance are unavailable and the launcher must say so plainly; the unit check (REQ-SYS-230) shows the flag so the owner knows before setup.
- The security-reviewer checks that the listener's package filter in point 4 holds (media spec open question 4).
