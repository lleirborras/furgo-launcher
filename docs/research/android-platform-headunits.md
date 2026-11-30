# Research: Android platform issues on aftermarket head units

Date: 2026-11-30. Owner: researcher. Status: first pass, incomplete (see Gaps).

## Question

What are the technical realities of building a home-screen launcher for aftermarket Android head units running Android 8 to 13? Topics: HOME intent and default-launcher persistence, boot and fast start, ACC-off sleep and wake, vendor process killers, app standby, AppWidgetHost, NotificationListenerService and MediaSessionManager for now-playing, overlay and accessibility permissions, multi-window, resolution and density, safe areas, USB and serial access, rooted versus unrooted units, system-app installs, and signature permissions.

## Method

- Web search and page fetches on 2026-11-30. Platform behavior was taken from developer.android.com, source.android.com and support.google.com. Head-unit behavior was taken from user threads (Tasker and Automate Google Groups, Plex, Traccar, Khadas, Spotify community), vendor pages (ATOTO), GitHub READMEs of head-unit projects, and one security research report (NCC Group).
- Evidence labels:
  - `official`: platform or vendor documentation that was opened and read in this pass.
  - `web`: blog, forum, README or listing claim that was opened and read.
  - `web (excerpt)`: the claim comes from a search-result excerpt only. The page was not opened, or it refused the fetch. Treat these as leads, not facts.
  - `unverified`: an inference from the sources above that no source states directly.
  - `hands-on`: none in this pass. No device test has been recorded.
- Limits of this pass:
  - The shared web-search budget for the session ran out after about 20 searches. Three planned searches did not run (vendor kill whitelists on FYT, kill-on-sleep modules on MTCD, vendor split screen on FYT).
  - xdaforums.com and forum.powerampapp.com returned HTTP 403 to fetches. XDA is the main community for MTCD/MTCE and FYT units, so head-unit coverage is thinner than intended.
  - No search query contained project or user details.
- Nothing below was filled in from memory. Where no source was found, the item is in Gaps.

## Findings

### 1. HOME intent and default-launcher persistence

1.1 `official (excerpt)` — `RoleManager.ROLE_HOME` (string `android.app.role.HOME`) and `createRequestRoleIntent` exist from API 29 (Android 10). The request shows a system prompt; the result is `RESULT_OK` or `RESULT_CANCELED`. To qualify, the app needs an activity with action `MAIN` and categories `HOME` and `DEFAULT`. Source: https://developer.android.com/reference/android/app/role/RoleManager (read through search excerpt, not opened). The mechanism for Android 8 and 9 was not sourced in this pass.

1.2 `web (excerpt)` — On an Android 10 head unit (reported model string ZXDZ_01), a user of a third-party car launcher reported that at startup the system shows the original launcher even though the third-party launcher is the default; pressing Home switches to the third-party launcher at once. No fix was given in the excerpt. Source: https://forum.xda-developers.com/t/fcc-car-launcher-official-thread.3639659/post-85206721 (fetch refused, 403).

1.3 `web` — On an Android 9 single-board device (not a head unit), a custom launcher starts at boot, but the "choose default" prompt returns after every reboot on the second Home press. No root cause was found. The poster's workaround was to disable every other launcher. Source: https://forum.khadas.com/t/android-forgetting-launcher-default/12395

1.4 `web` — On one FYT-family unit, the factory launchers are reported to stay resident in RAM across sleep and resume instantly on wake, while aftermarket launchers do not stay resident and show a short delay on wake. The page says a forum post explains how to make them resident, but the post was not retrieved. Source: https://sites.google.com/view/yt5760bac8259/misc

1.5 `web` — On FYT units the first press of a remapped hardware key opens a chooser between the stock handler and the third-party handler ("Just Once" or "Always"). The same README documents `input keyevent 3` as "go to the Home screen of the default launcher". Source: https://github.com/hvdwolf/FytHWOneKey

Consequence for a launcher: holding the HOME role does not guarantee being the first screen after boot or wake on every unit. The mechanism that brings the stock launcher back was not found (see Gaps).

### 2. Boot, autostart and fast start

2.1 `official` — `ACTION_BOOT_COMPLETED` and `ACTION_LOCKED_BOOT_COMPLETED` remain deliverable to manifest-registered receivers on Android 8+, "because these broadcasts are sent only once, at first boot". Source: https://developer.android.com/guide/components/broadcast-exceptions

2.2 `official` — From Android 8.0, a background app cannot start a background service. `startForegroundService()` requires `startForeground()` within five seconds, or the system stops the service and declares an ANR. An app counts as foreground when it has a visible activity, a foreground service, or when a foreground app is bound to it; the page lists a bound notification listener as one such binding. Source: https://developer.android.com/about/versions/oreo/background

2.3 `official` — Apps targeting Android 12+ cannot start foreground services from the background, with exemptions. Exemptions relevant here: receiving `ACTION_BOOT_COMPLETED`, `ACTION_LOCKED_BOOT_COMPLETED` or `ACTION_MY_PACKAGE_REPLACED`; the user turned off battery optimization for the app; the app holds `SYSTEM_ALERT_WINDOW`; the app transitions from a user-visible state. Source: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start

2.4 `official` — From Android 10, activity starts from the background are restricted. Listed exceptions include: the app has a visible window; the user granted `SYSTEM_ALERT_WINDOW`; "the launch is initiated by the device's launcher app, such as when a user taps an app icon or interacts with a widget". A blocked launch throws nothing; the system only logs "Background activity launch blocked!". Source: https://developer.android.com/guide/components/activities/background-starts

2.5 `official` — On Android 13, if the user puts an app that targets 13 into the "restricted" battery state, the system does not deliver `BOOT_COMPLETED` or `LOCKED_BOOT_COMPLETED` until the app is started for another reason. Source: https://developer.android.com/about/versions/13/behavior-changes-13

2.6 `official` — The Android Go guide warns that `BOOT_COMPLETED` work from many apps "can lead to apps not launching, or having foreground tasks fail, due to low memory" after boot. Source: https://developer.android.com/guide/topics/androidgo/develop

2.7 `unverified` — Because BOOT_COMPLETED is documented as sent once at first boot (2.1) and several units resume from a suspend state instead of booting (section 3), a boot receiver alone is unlikely to run after every ignition cycle. No source measured which broadcasts a head unit sends on wake.

### 3. ACC-off sleep and wake

3.1 `official` (vendor) — ATOTO states that sleep is controlled by the unit's MCU, not by Android settings. On ignition off the MCU puts the system into a low-power sleep ("typically under 5 mA"). After a fixed number of days without use the MCU does a full hard power-off (the number is not stated). The policy is "hard-coded and not user-adjustable". The screen is ready about two seconds after ignition, and the reverse-camera feed has priority "before the full launcher has even finished waking". Source: https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority

3.2 `web` — Android 9 head unit: the unit enters a suspend-to-RAM-like state "in which all apps are killed" and wakes in about one second. Cold boot works correctly; the fault appears only after wake. The poster wrote a helper app, started by the launcher, that re-applies accessibility settings and restarts the needed apps on startup and wake. He rejected dontkillmyapp.com as not useful because the behavior is vendor-specific. Source: https://groups.google.com/g/tasker/c/UxaZAjg81Qw

3.3 `web` — Lenovo D2 head unit, Android 10: waking within seconds restores the previous state. After roughly a minute off, the unit comes up in under two seconds but "in an initial state, e.g. there are no apps showing in App Overview", and "All Accessibility services are turned off". The poster says this is the third head unit from different manufacturers that behaves this way. Sources: https://groups.google.com/g/tasker/c/aIrKwC_ltA4 and https://groups.google.com/g/Tasker/c/LPbYaSGKkwY

3.4 `web` — Android 9 head unit used with an MTCD tools app: a background service starts correctly after a reboot, but "when my unit goes to sleep and wakes up, [the] service doesnt work anymore". No fix is confirmed. Source: https://www.traccar.org/forums/reply/45842

3.5 `web` — Grom Audio head unit: the vendor says the unit reads media-session data at startup to continue playback. A player that destroys its media session when the unit sleeps is not resumed on wake. The player's developer agreed with that diagnosis. Source: https://forums.plex.tv/t/resume-playback-at-startup-media-session/655360

3.6 `web (excerpt)` — Joying unit on Android 12 firmware: the USB drive is detached during sleep, and a player loses album art and track position after wake. Source: https://forum.powerampapp.com/topic/24417-no-album-art-track-progress-lost-after-returning-from-sleep-android-car-head-unit (not opened).

3.7 `web (excerpt)` — ATOTO units are reported to record which apps are running at ignition off, close them, and relaunch them at ignition on. Source: https://forum.powerampapp.com/topic/27986-poweramp-doesnt-start-playing-music-automatically-after-car-startup-on-android-head-unit (fetch refused, 403).

3.8 `web (excerpt)` — Android 13 head unit: sleep mode is configurable (7 days, 1 day, disabled) and the firmware has a sleep whitelist; adding an app to the whitelist did not keep it alive. Source: a Reddit thread in r/Androidheadunits titled "Android sleep mode" (mirror did not load).

3.9 `web` — FYT units: a button-remap tool lists `ACC_OFF` and `ACC_ON` broadcasts as "experimental and partly untested", supported only on Android 7 and lower, and states that ACC_ON "does certainly not work on Android 8.x and higher". The exact action strings are not given on the page. Source: https://github.com/hvdwolf/FytHWOneKey

3.10 `web (excerpt)` — UIS7862 unit: a user reports random screen freezes whenever sleep is set to two hours or more. Source: https://forum.xda-developers.com/t/new-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/post-86914269 (not opened).

Consequence for a launcher: three distinct wake outcomes are reported. (a) True resume with process intact. (b) Fast wake into a fresh state with processes killed and no cold boot. (c) Full cold boot after a long park. A launcher has to be correct in all three and cannot tell them apart from documentation; this needs device tests.

### 4. Vendor process killers and app standby

4.1 `official` — App Standby Buckets exist from Android 9. The docs state "every manufacturer can set their own criteria for how non-active apps are assigned to buckets". Bucket restrictions apply only on battery power, except the restricted bucket (Android 12+), which also applies while charging. Apps on the Doze exemption list, persistent apps, and "apps with active widgets" are exempt from the restricted bucket. Source: https://developer.android.com/topic/performance/appstandby

4.2 `web` — dontkillmyapp.com lists phone vendors only. No head-unit vendor or head-unit chipset family (FYT, MTCD, Joying, ATOTO, Teyes) is covered. Source: https://dontkillmyapp.com/

4.3 `web` — A head-unit owner reports that the word "battery" does not appear anywhere in the unit's settings, so the usual battery-optimization exemption screen is not reachable. Source: https://groups.google.com/g/Tasker/c/LPbYaSGKkwY

4.4 `web` — PX5 unit: an accessibility service "stays enabled with a full reboot but gets disabled every time I switch off the display". A PX3 user found that it is lost when the unit is powered off by its own button but kept when the car is switched off first. Battery optimization changes, disabling Doze, and limiting background processes did not help the thread's original poster (Lanix LT520, Android 7). The Automate developer says accessibility services are started by the system, so there is no app-side fix. Source: https://groups.google.com/g/automate-user/c/_TzJtcPxNbU

4.5 `web (excerpt)` — RSNav S2 unit: accessibility permission survives a manual reboot but is lost when the unit powers itself off after the 5 or 10 minute delay that follows ignition off. Source: https://audizine.com/threads/rsnav-s2-tuning.899997/ (not opened).

Consequence: on these units the standard Android power settings are often absent, and process death is driven by vendor sleep logic instead of Doze. A widget or plugin process that the launcher depends on can be gone after wake.

### 5. AppWidgetHost

5.1 `official` — `AppWidgetManager` requires the `FEATURE_APP_WIDGETS` system feature, detectable with `hasSystemFeature`. Source: https://developer.android.com/reference/android/appwidget/AppWidgetManager

5.2 `official` — `bindAppWidgetIdIfAllowed`: "You need the BIND_APPWIDGET permission or the user must have enabled binding widgets always for your component." When it returns false, the host launches `ACTION_APPWIDGET_BIND` to ask the user. Same source.

5.3 `web` — A commenter on the Spotify community forum states that `android.permission.BIND_APPWIDGET` "is only granted to system apps" and that Spotify's widget checks whether the host launcher holds it, so album art and playback buttons are missing on third-party launchers. Spotify reproduced the behavior and gave no fix date. Source: https://community.spotify.com/t5/Android/Android-widget-not-working-on-3rd-party-launchers/td-p/5690438

5.4 `official` — On Android Go configurations, "reduced maximum width and height of any image in remote view" applies, and launcher shortcuts and deep shortcuts are disabled by default. Source: https://developer.android.com/guide/topics/androidgo

5.5 No source was found on AppWidgetHost performance or failure modes on low-end head units specifically, or on which head-unit firmwares lack `FEATURE_APP_WIDGETS`.

### 6. Now-playing: NotificationListenerService and MediaSessionManager

6.1 `official` — `MediaSessionManager.getActiveSessions` and `addOnActiveSessionsChangedListener` require either the `MEDIA_CONTENT_CONTROL` permission or an enabled notification listener, whose `ComponentName` must be passed. Source: https://developer.android.com/reference/android/media/session/MediaSessionManager

6.2 `official` — "Notification listeners cannot get notification access or be bound by the system on low-RAM devices running Android Q (and below)." Source: https://developer.android.com/reference/android/service/notification/NotificationListenerService

6.3 `official (excerpt)` — The Compatibility Definition requires `isLowRamDevice()` to return true when less than 1 GB of memory is available to the kernel and userspace. Source: https://android.googlesource.com/platform/compatibility/cdd/+/android-cts-8.1_r10/7_hardware-compatibility/7_6_memory-and-storage.md (not opened).

6.4 `web (excerpt)` — A developer of a custom Android 9 launcher installed in `/system/priv-app/` found that Settings reported notification access as unavailable on the device, and resolved it only by changing the framework's low-RAM check in the system image. Source: https://blog.csdn.net/Agg_bin/article/details/136483571 (not opened).

6.5 `official` — After `onListenerDisconnected()` the service receives no events and may only call `requestRebind(ComponentName)`. From Android N, callbacks arrive on the main thread. Same source as 6.2.

6.6 `official` — Restricted settings (Android 13+): the system may lock certain settings for an installed app until the user opens Settings > Apps > the app > More > "Allow restricted settings". Google's help page gives accessibility as the example. Source: https://support.google.com/android/answer/12623953

6.7 `web (excerpt)` — Secondary reporting says restricted settings on Android 13 cover both accessibility and notification-listener access, and apply to apps installed by a non-session-based installer (typical sideload from a file manager). The "Allow restricted settings" entry appears only after the app has triggered the restriction once. Sources: https://www.androidauthority.com/android-15-enhanced-confirmation-mode-3436697 and https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis (not opened).

6.8 `web` — An open-source head-unit launcher uses the vendor radio app's media session to mirror and control radio on units where it has no direct MCU access, and asks for notification-listener, location and draw-over-apps permissions in a first-run flow that explains each one. Source: https://github.com/dw2lam/openlauncher

6.9 `web` — A reverse-engineered FYT launcher needs notification-listener permission for its music favorites and accessibility permission for its fuel statistics. Source: https://github.com/vasyl91/FYT-Launcher-Mod

Consequence: a sideloaded, unprivileged launcher has exactly one supported path to other apps' media sessions (an enabled notification listener). That path is closed on low-RAM units up to Android 10, and gated behind an extra, hard-to-find step on Android 13 sideloads. Whether a given head unit reports itself as low-RAM is unknown without a device check.

### 7. Overlay and accessibility permissions

7.1 `official` — Android Go configurations disable by default: picture-in-picture, the System Alert Window permission (draw over other apps), split-screen and multi-window, live wallpapers, multi-display, and launcher shortcuts. Minimum RAM for Go is 512 MB on Android 8.1 to 10, 1 GB on Android 11 and 12, 2 GB on Android 13. Source: https://developer.android.com/guide/topics/androidgo

7.2 `official` — `SYSTEM_ALERT_WINDOW`, when granted, is also an exemption for background activity starts (2.4) and for background foreground-service starts (2.3).

7.3 `web` — Accessibility services are repeatedly reported as switched off after wake or power-off on head units (3.3, 4.4, 4.5), and they also fall under restricted settings on Android 13 (6.6).

Consequence: accessibility is the least dependable permission on these units. A core launcher function that relies on it will fail silently after some wakes.

### 8. Multi-window and split screen

8.1 `official` — Split-screen support in the launcher is up to the device manufacturer: "it's up to device manufacturers to determine their implementations in their launchers". A launcher must be resizable; since Android 8.0, pressing Home in split-screen compresses the top pane and resizes the launcher. Source: https://source.android.com/docs/core/display/split-screen

8.2 `official` — `FLAG_ACTIVITY_LAUNCH_ADJACENT` (API 24+) with `FLAG_ACTIVITY_NEW_TASK` asks the system to open an activity in the adjacent window; it is best effort and "not guaranteed". On Android 12L (API 32) and higher the flag lets a full-screen app enter split-screen itself. "OEMs can enable 12L behavior on older Android versions", and "device manufacturers can override these multi-window behaviors". Source: https://developer.android.com/develop/ui/views/layout/support-multi-window-mode

8.3 `official` — On Android 12+ large screens, all apps run in multi-window regardless of `resizeableActivity`. Multi-resume (all visible activities stay RESUMED) starts at Android 10; on Android 9 and lower only the topmost activity is resumed. Same source.

8.4 `web` — Picture-in-picture inside a third-party head-unit launcher needs platform-level access. One project ships it only in a separate build because it "relies on AOSP platform-level signing" and says compatibility "varies heavily by head unit ROM". Another uses `ActivityView` on Android 8 to 10 and its own virtual displays on Android 11+, and needs system UID, root or Shizuku. Apps that set `FLAG_SECURE` render black in the Shizuku-driven mode. Sources: https://github.com/dw2lam/openlauncher and https://github.com/vasyl91/FYT-Launcher-Mod

8.5 No source was found that describes how vendor split-screen on FYT or MTCD firmware interacts with a third-party default launcher.

### 9. Resolution, density and safe areas

9.1 `web` — FYT-family factory launcher UIs are built per resolution; the page warns that installing a UI package for the wrong resolution can blank the display. It names 1024x600 as one such resolution. Source: https://sites.google.com/view/yt5760bac8259/misc

9.2 `web` — A reverse-engineered FYT launcher was developed and tested on a 2000x1200 unit on Android 10. Source: https://github.com/vasyl91/FYT-Launcher-Mod

9.3 `web` — A community hardware list for an Android Auto receiver app records the DPI value users chose inside that app, per device: PX5 (RK3368), Android 10, 720p: 175. TS10-based UIS7862 unit, Android 10, 720p: 210. "Ultrawide" 1920x720 unit, Android 8.1: 240. These are in-app projection DPI settings, not the system density of the units. Source: https://github.com/andreknieriem/open-headunit/wiki/Supported-Hardware

9.4 `official` — From API 30 the supported way to get window bounds is `WindowManager.getCurrentWindowMetrics()` and `getMaximumWindowMetrics()`; `Display.getSize()` and `getMetrics()` are deprecated, and density should be read from `Configuration.densityDpi`. Source: https://developer.android.com/develop/ui/views/layout/support-multi-window-mode

9.5 `web (excerpt)` — On an Android 8.1 head unit the status bar is reported to overlap an app's menu and cover its home button. Source: a Spotify community thread surfaced in search (not opened).

9.6 `web` — An open-source head-unit launcher exposes separate "UI scale" and "text scale" settings and lists scaling across head-unit resolutions as an open roadmap item. Source: https://github.com/dw2lam/openlauncher

9.7 No source was found for the actual system density (`ro.sf.lcd_density` or `wm density` output) shipped on 1024x600, 1280x720, 1920x720 or 2K head units, or for how vendor status and navigation bars report window insets.

### 10. USB and serial access

10.1 `web` — USB host permission grants are often lost after reboot. A vendor blog attributes this to the app, not to AOSP: the grant persists when the handling activity declares `android:directBootAware="true"`, an intent filter for `android.hardware.usb.action.USB_DEVICE_ATTACHED`, and a `device_filter` meta-data file with decimal vendor and product IDs, and the user ticks "use by default" once. The grant is tied to specific vendor and product IDs. Source: https://emteria.com/blog/remember-android-usb-permissions

10.2 `official` — `ACTION_USB_DEVICE_ATTACHED` and `ACTION_USB_DEVICE_DETACHED` are exempt from the Android 8 manifest-receiver restriction. Source: https://developer.android.com/guide/components/broadcast-exceptions

10.3 `web` — Direct UART access from an ordinary app is blocked by SELinux on a stock image: the log shows `avc: denied { open } for path="/dev/ttyS4"` for the untrusted-app domain, with matching read, write and ioctl denials. Source: https://forum.khadas.com/t/using-uart-in-android/2330

10.4 `web (excerpt)` — Fixes reported on other boards are all at image level: a sepolicy rule for the app domain, a label in `file_contexts` with access for `system_app`, or node permissions in `ueventd.rc`. Sources: NXP community threads surfaced in search (not opened).

10.5 `web` — NCC Group examined one MediaTek MT8127 head unit with an STM32 MCU and found SELinux "not in enforcement mode", a userdebug build with a working `su`, and a build "signed with Google's public test-keys". This is one unit from one vendor. Source: https://www.nccgroup.com/uk/research-blog/the-sorry-state-of-aftermarket-head-unit-security/

10.6 `web` — On units built on one specific vendor stack (szchoiceway), an open-source launcher talks to the MCU directly for radio; on other units it cannot. The FYT launcher's README says its radio, CAN-bus and vendor music and navigation source features exist only on FYT units. Sources: https://github.com/dw2lam/openlauncher and https://github.com/vasyl91/FYT-Launcher-Mod

Consequence: MCU and CAN access is vendor-specific and not reachable through a public Android API. This matches the open question already recorded in PLAN.md (item 1a). USB adapters (for example a USB OBD adapter) are the only path with a documented, unprivileged Android API.

### 11. Root, system-app installs and signature permissions

11.1 `official` — Privileged apps are system apps in a `priv-app` directory on a system image partition (`/system` up to Android 8.1; `/system`, `/product`, `/vendor` from Android 9). Privileged permissions must be allowlisted in XML under `/etc/permissions` (for example `privapp-permissions-OEM_NAME.xml`). From Android 9, "violations of privileged permissions prevent the device from starting" when enforcement is on (`ro.control_privapp_permissions=enforce`). Source: https://source.android.com/docs/core/permissions/perms-allowlist

11.2 `web` — FYT firmware is reported to be built with the public AOSP test key. A third-party FYT launcher uses this: it declares `android:sharedUserId="android.uid.system"`, is signed with the AOSP test key, runs as UID 1000, and installs as a privileged system app from a FAT32 USB stick through the unit's own update mechanism. On firmware signed with a vendor's own platform key the install fails with `INSTALL_FAILED_SHARED_USER_INCOMPATIBLE`. Switching between its system build and its normal build requires an uninstall that wipes launcher data. Source: https://github.com/vasyl91/FYT-Launcher-Mod

11.3 `web` — UIS7862 units can be rooted without a PC: a root package on a FAT32 USB stick is applied by the unit's updater, followed by Magisk "Direct Install". The guide recommends a full image backup first by the same method. Source: https://shidevil.github.io/tutorial/Rooting-UIS7862-Android-Car-Headunit

11.4 `web` — The same FYT launcher's unprivileged build needs root (a Magisk module) or Shizuku for its window features. Source: https://github.com/vasyl91/FYT-Launcher-Mod

11.5 `web` — Reported Android versions on these units are not reliable. A widely used FYT tool lists support for "Android 10.0 (uis7862 and uis8581) (and fake Android 11)". Source: https://github.com/hvdwolf/FytHWOneKey. `web (excerpt)`: Team-BHP threads describe units advertised as Android 12 that report Android 8.1 in diagnostic apps (https://www.team-bhp.com/forum/car-entertainment/276530-identifying-fake-android-head-unit.html, not opened).

Consequence: a system-signed install is possible on some FYT firmware today and gives access to features an ordinary launcher cannot have. It depends on a publicly known signing key, which is also the security weakness described in 10.5, and it does not work on vendor-keyed firmware.

## Feature ideas that matter to users

Each idea is tied to findings above. No priority is implied.

1. **Default-launcher setup with a health check.** Guide the user through becoming the home app (role request on Android 10+), then detect on each start whether the launcher still holds the role and say so plainly. Why: users report the stock launcher reappearing at startup and the default being forgotten (1.2, 1.3). A silent loss looks like the product is broken.

2. **Correct state after every wake, not only after boot.** Re-check listeners, widgets, and media state every time the launcher becomes visible, and treat "process was killed during sleep" as a normal path. Why: units resume into a fresh state without a cold boot, and boot broadcasts are sent only at first boot (2.1, 3.2, 3.3).

3. **Now-playing card that explains itself.** Show track, art and controls from the active media session when notification access is granted. When it is not available, state the reason (low-RAM unit on Android 10 or lower; restricted setting on Android 13 sideload; access not yet granted) and offer the exact next step. Why: the only unprivileged path is closed or hidden on some units (6.1, 6.2, 6.6, 6.7).

4. **Unit check screen.** One screen that reports what this unit allows: real API level, low-RAM flag, widget feature present, notification access state, overlay availability, split-screen support, window size and density. Why: reported Android versions are unreliable and capabilities differ per firmware (5.1, 7.1, 11.5). It also gives the tester a fast way to record device facts, and it is a natural input to the planned performance-level Recommend button.

5. **Widget add flow that handles refusal.** Handle the bind-permission prompt, and show a clear placeholder when a third-party widget renders incompletely or refuses a non-system host. Why: unprivileged hosts need user consent to bind, and at least one major app's widget degrades on third-party launchers (5.2, 5.3).

6. **UI scale setting independent of system density.** A user-adjustable scale for the launcher's own UI, plus layouts driven by window size, including a wide 1920x720 layout. Why: head-unit densities vary and are not documented; an existing head-unit launcher already exposes UI and text scale (9.3, 9.6, 9.7).

7. **Manual screen-edge margins.** Let the user add top, bottom and side margins when a vendor bar covers launcher content. Why: one report of a vendor status bar covering app controls (9.5); how vendor bars report insets is unknown (9.7). Evidence is thin; confirm on a device before specifying.

8. **Split-screen launch as a capability-gated action.** Offer "open beside" only where the unit supports it, and hide it elsewhere. Why: adjacent launch is best effort, depends on Android version and on the manufacturer, and is disabled on Go configurations (7.1, 8.1, 8.2).

9. **Resume the last media app after wake.** Optionally relaunch or re-trigger the last active player when the unit wakes. Why: players lose their session or position during sleep, and at least one vendor expects a live media session at startup to continue playback (3.5, 3.6, 3.7).

10. **Remembered USB adapters.** For USB OBD or serial adapters used by plugins, declare device filters so the grant survives reboot and the user is asked once. Why: repeated USB permission prompts after each start are a documented complaint with a documented app-side fix (10.1, 10.2).

11. **No core function behind accessibility.** Keep accessibility optional and only for extras. Why: it is switched off after wake on several units and is a restricted setting on Android 13 (4.4, 4.5, 6.6).

12. **Optional privileged build for known firmware (to be assessed, not assumed).** A separate system-signed variant could unlock embedded picture-in-picture panes and vendor data on FYT firmware. Why: existing FYT launchers rely on it for their most visible features (8.4, 11.2). It carries the risks listed below and needs architect and security review before any decision.

## Pain points

- The stock launcher appears at startup even when a third-party launcher is the default; the default can be forgotten after reboot (1.2, 1.3).
- Third-party launchers resume more slowly after wake than the factory launcher on at least one FYT-family unit (1.4).
- Apps and services are killed during ACC-off sleep and are not restarted on wake; a cold boot behaves correctly, so the fault is hard for users to describe (3.2, 3.3, 3.4).
- Accessibility services are switched off after wake or power-off (3.3, 4.4, 4.5).
- Sleep policy is fixed in the MCU on some units and cannot be changed by the user or by an app (3.1); a firmware sleep whitelist did not help one user (3.8).
- Music does not resume after wake; album art and position are lost; USB storage detaches during sleep (3.5, 3.6).
- Standard battery-optimization settings are missing from some units, so normal keep-alive advice does not apply (4.3).
- Notification access is unavailable on low-RAM units up to Android 10 and hidden behind "Allow restricted settings" for sideloaded apps on Android 13 (6.2, 6.6, 6.7).
- Some third-party widgets render incompletely on non-system launchers (5.3).
- Advertised Android version and hardware specs can be false (11.5).
- USB permission prompts return after every reboot when the app is not set up for it (10.1).

## Risks

- **Wake-path correctness.** Three different wake outcomes exist (3, consequence). A design validated only on cold boot will fail in daily use. This cannot be closed by research; it needs device tests.
- **Now-playing may be unavailable on the weakest units.** If a target unit reports low-RAM on Android 10 or lower, the standard media-session path is closed for an unprivileged app (6.2). The project's own notes (`docs/specs/non-functional.md`, marked unverified there) put budget units at around 1 GB RAM and Android 9, which is the exposed combination. Whether those units set the low-RAM flag is unknown.
- **Android 13 sideload friction.** Distribution by APK sideload makes notification access and accessibility restricted settings on Android 13 (6.6, 6.7). This interacts with the open distribution question in PLAN.md.
- **Version spoofing.** Firmware that reports a newer Android version than it runs can make API-level checks choose the wrong code path (11.5). The mechanism of the spoof was not found, so it is unknown whether `Build.VERSION.SDK_INT` itself is affected.
- **Privileged install depends on a public key.** The system-app route on FYT works because the firmware is signed with the public AOSP test key (11.2). Any other app can use the same route, the route fails on vendor-keyed firmware, and a missing privileged-permission allowlist entry can stop an Android 9+ device from booting when enforcement is on (11.1). Rooting and flashing guides also carry a bricking risk for the user (9.1, 11.3).
- **Vendor data is closed.** MCU, CAN and radio access is vendor-specific, with SELinux blocking raw serial access on stock images (10.3, 10.6). Plugins for these will be per-vendor work with no public API to build on.
- **Split-screen and picture-in-picture are not portable.** Both depend on Android version, manufacturer overrides and, for embedded panes, platform signing or root (8.2, 8.4).
- **Widget-dependent processes may not survive sleep.** Vendor sleep logic kills processes outside the standard standby rules (section 4). Out-of-process widgets and plugins need a recovery path.
- **Thin evidence base.** Several head-unit findings rest on single forum reports or search excerpts. The main community source (XDA) could not be opened in this pass.

## Gaps

No source found, or source not reachable, in this pass:

1. What makes the stock launcher appear at boot or wake on FYT and MTCD firmware, and whether any unprivileged setting prevents it.
2. The vendor broadcast actions sent on ACC off, ACC on, sleep and wake for MTCD/MTCE and FYT on Android 8 to 13, and whether ordinary apps can receive them. One FYT tool says ACC_ON does not work on Android 8+ but gives no action strings.
3. The vendor process-kill mechanism during sleep and any whitelist file, property or setting on FYT and MTCD firmware. Planned searches did not run (budget).
4. Whether common 1 GB and 2 GB head units return true from `isLowRamDevice()`.
5. Real system density and window insets on 1024x600, 1280x720, 1920x720 and 2K units; how vendor status and navigation bars are implemented; any display cutout or rounded-corner cases.
6. How vendor split-screen on FYT and MTCD interacts with a third-party default launcher. Planned search did not run.
7. Which head-unit firmwares lack `FEATURE_APP_WIDGETS`, and AppWidgetHost memory or performance data on low-end units.
8. The default-launcher mechanism for Android 8 and 9 (before `ROLE_HOME`) was not sourced from official documentation in this pass.
9. Doze behavior on head units (no battery; permanently powered when on). Not sourced.
10. Official wording for which settings Android 13 restricts for sideloaded apps; only Google's help page (accessibility example) and secondary reporting were found.
11. Signing-key practice on MTCD/MTCE, Joying, Teyes and ATOTO firmware. Only FYT (README claim) and one MediaTek unit (NCC Group) are covered.
12. How version spoofing is implemented and whether it changes the SDK level apps see.
13. USB host behavior across head-unit sleep beyond one report of storage detaching.
14. No hands-on data exists for any item in this document.

## Verified behaviors (official documentation, opened in this pass)

- Access to other apps' media sessions requires `MEDIA_CONTENT_CONTROL` or an enabled notification listener.
- Notification listeners cannot be enabled or bound on low-RAM devices running Android 10 or lower.
- `BOOT_COMPLETED` is still deliverable to manifest receivers on Android 8+, is sent once at first boot, and is withheld on Android 13 from apps in the restricted battery state.
- Background activity starts are restricted from Android 10; a visible window or a granted `SYSTEM_ALERT_WINDOW` are exceptions.
- Foreground-service starts from the background are restricted for apps targeting Android 12+, with a boot-receiver exemption.
- An unprivileged widget host needs user consent to bind widgets; `BIND_APPWIDGET` is the alternative.
- Android Go configurations disable overlay permission, picture-in-picture, split-screen and launcher shortcuts by default.
- Adjacent launch is best effort; manufacturers decide launcher split-screen behavior and may override multi-window behavior.
- Privileged apps need allowlisted privileged permissions; violations can prevent boot on Android 9+.
- Manufacturers may set their own app-standby bucket criteria.

## Open questions

1. Which wake outcome (resume, fresh state, cold boot) does each of the user's units produce, and after how long parked?
2. Do the user's units report low-RAM, and what API level, density and insets do they report?
3. Does the stock launcher reappear at boot or wake on the user's units when another launcher holds the home role?
4. Is a privileged, system-signed build variant in scope at all, given the security trade-off?
5. Sideload only, or a store listing? This decides how hard Android 13 restricted settings hit first-run setup.
6. Which vendor families come first, so the next research pass can target their sleep, key and CAN interfaces?

Next owner: analyst — turn the feature ideas and pain points into catalog rows; route questions 1 to 3 to the tester and user as hands-on checks, question 4 to the architect and security-reviewer, and gaps 1 to 3, 6 and 11 back to the researcher when XDA access or search budget is available.
