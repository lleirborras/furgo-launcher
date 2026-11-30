# Head-unit integration points that matter

Research pass: 2026-11-30. Owner: researcher. Web research only; no device was tested.

## Question

Which functions of real aftermarket Android car radios should a third-party launcher integrate with, how can a launcher that is an ordinary installed app reach each one (intents, vendor apps, system settings), and how much of each is vendor-specific?

Functions covered: FM/AM/DAB radio, equalizer/DSP/amplifier, rear and 360 camera, DVR/dashcam, TPMS, GPS and NMEA sharing, Bluetooth phone and audio, Wi-Fi hotspot, USB media, CarPlay/Android Auto dongles and built-in projection, MirrorLink, brightness/volume/mute/standby, and split-screen navigation plus music.

## Method

- Web searches with generic queries, then direct reading of the best pages: Android and AOSP documentation, vendor pages (Carlinkit, ATOTO), and READMEs of open-source head-unit projects (Open Launcher, FYT-Launcher-Mod, FytHWOneKey, FET, MtcdTools, SpotifyKeys, MtcDialer, Headunit Revived).
- Evidence labels:
  - `official`: Android/AOSP documentation, or a vendor describing its own product.
  - `web`: community README, blog, listing, or forum claim about head-unit behaviour.
  - `web (snippet)`: the claim came from a search-result snippet; the page itself could not be opened (XDA returned 403, a Stack Overflow mirror returned 401).
  - `unverified`: stated by a tool summary or inferred, with no page text confirming it.
  - `hands-on`: none in this pass. Nothing here was verified on a device.
- Limits of this pass:
  - The session's web-search budget ran out before searches for equalizer/DSP, USB media, and MirrorLink could run. Those three sections rest only on pages fetched directly (Android reference docs and one Wikipedia article). They are thinner than the others and are flagged in Gaps.
  - About six searches for exact vendor broadcast or package strings (MTC key broadcasts, FYT ACC on/off broadcasts, FYT Bluetooth, DVR, and TPMS packages, the Carlinkit AutoKit package name) returned nothing. That is recorded as a finding, not filled from memory.
  - GitHub code search requires sign-in, so source files of the open-source projects were not read; only their READMEs and wiki pages were.

### Integration tiers used below

Each function is described by the tier a launcher would need. This is the direct answer to "how much is vendor-specific".

- **Tier 1, standard Android**: public APIs that should behave the same on any unit (subject to vendor breakage). No per-unit knowledge.
- **Tier 2, vendor app as a black box**: the launcher starts or observes the vendor's own app by package name, or controls it through its media session. Needs a per-unit lookup of package names, but no privileges.
- **Tier 3, vendor-private access**: MCU protocol, vendor service, system UID, platform signature, root, or Shizuku. Different for every vendor family and often for every firmware. This is what a hardware-adapter plugin would contain.

## Findings

### 0. Cross-cutting: there is no public vendor API

- No vendor SDK or public documentation of MCU, radio, CAN, or key interfaces was found for FYT/syu, MTC (Microntek), or TopWay units. Everything known comes from community projects that reverse-engineered a specific firmware. `web`
- FYT-Launcher-Mod shows what Tier 3 costs in practice. Its "FYT" build uses `android:sharedUserId="android.uid.system"` and is signed with the public AOSP test key, so it only installs on FYT units or ROMs signed with that key; on firmware signed with its own platform key it fails with `INSTALL_FAILED_SHARED_USER_INCOMPATIBLE`. Its "standard" build runs on any Android 8+ device and loses multi-window PiP, boot autostart, and the status-bar swipe area unless root or Shizuku is present. Radio, CAN bus, FYT music and navigation sources are described as FYT-only and are switched off on other ROMs. `web` https://github.com/vasyl91/FYT-Launcher-Mod
- The same project reads vehicle data (fuel, range, RPM, speed) from the stock `com.syu.canbus` app, and says the codes must be found by hand per car and that its bundled library may not match the installed app version. `web` (same URL)
- Open Launcher takes the opposite approach: one radio widget with two back ends. On szchoiceway-based units it talks to the MCU directly (seek, FM1/FM2/FM3/AM, presets). On every other unit the user assigns the vendor radio app once and the widget mirrors and controls it through that app's media session. `web` https://github.com/dw2lam/openlauncher
- Open Launcher's onboarding asks for location, notification-listener, and draw-over-apps permissions. `web` (same URL)

### 1. FM/AM radio

- The tuner is behind the MCU. No public tuner API for aftermarket units was found. `web`
- Tier 2: start the vendor radio app. On FYT units the package is `com.syu.radio` and the launch activity is `com.syu.radio/com.syu.radio.Launch`. `web` https://www.github.com/hvdwolf/FytHWOneKey
- Tier 2: control the vendor radio app through its media session where it publishes one (Open Launcher's approach). Whether stock radio apps on FYT, MTC, or TopWay units actually publish a usable media session with frequency or station metadata was not confirmed. `web` for the approach, `unverified` for coverage. https://github.com/dw2lam/openlauncher
- Tier 1 prerequisite: reading other apps' media sessions requires either the `MEDIA_CONTENT_CONTROL` permission or an enabled notification listener, whose component name is passed to `MediaSessionManager.getActiveSessions()`. `official` https://developer.android.com/reference/android/media/session/MediaSessionManager
- Tier 3: direct MCU control exists only per family (Open Launcher on szchoiceway; FYT-Launcher-Mod on FYT with system UID). `web`
- A third-party replacement radio app, NavRadio+, is reported to cover TopWay (Allwinner T3/T8, TS9, TS10/UIS7862, TS18), MTC/HCT (PX3, PX5, PX6, PX30) and FYT units, with home-screen widgets. Reported limits: station logos are matched by station name because the TopWay MCU does not expose the RDS id; AF can only be switched on or off because the MCU handles it; night mode following the car lights is MTC-only. `web (snippet)`; the XDA thread returned 403. https://forum.xda-developers.com/t/dev-new-navradio-app-for-topway-based-units-t3-and-t8allwinner-ts9-intel-ts10-uis7862-and-ts18-uis8151.4024701/
- AOSP documents a radio control path built on `MediaSession` and `MediaBrowser` (Favorites, Programs, and band folders; play/stop mapped to unmute/mute). This describes Android Automotive OS. Nothing found shows aftermarket units implement it. `official`, applicability `unverified`. https://source.android.com/docs/automotive/radio/radio-control-implementation
- Vendor-specific share: high. Only "launch the radio app" and "show whatever the media session exposes" are generic.

### 2. DAB/DAB+

- On these units DAB is normally a USB dongle plus an app, not part of the MCU tuner. One head-unit vendor's guide tells owners to install the DAB-Z app from the Play Store and restart the app or reboot if it misbehaves. `official` (vendor guide) https://vhedia.tawk.help/article/t-series-setting-up-dab-app
- The "DAB+ Radio USB" app supports dongles with four specific USB device IDs (0416:b003, 0fd9:004c, 16c0:05dc, 1d19:110d), shows slideshow thumbnails and programme text, is fully offline, and has no station logos. Its page mentions no widget, key handling, or intents. `official` (developer's own page) https://draisberghof.de/android/dabradiousb.html
- Some dongles are sold as working only with one brand's head units. `web (snippet)`
- The DAB-Z Play Store listing could not be read (page content truncated), so its widget, logo, steering-wheel, and intent features are not confirmed. `unverified` https://play.google.com/store/apps/details?id=com.zoulou.dab
- Launcher interaction: Tier 2 only. Launch the DAB app; show and control it through its media session if it publishes one (not confirmed for either app).
- Vendor-specific share: low at the launcher level, because the DAB app owns the hardware. The dependency is on the DAB app, not on the head-unit vendor.

### 3. Equalizer, DSP, amplifier

- No web search could be run for this topic (budget exhausted). No source was found describing how FYT, MTC, or TopWay units expose their DSP or amplifier settings.
- Tier 1, standard intent: `android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` launches an audio-effect control panel if one is installed. It is intended to be started with `startActivityForResult` by a player app, with an audio-session extra. `official` https://developer.android.com/reference/android/media/audiofx/AudioEffect
- Attaching equalizer, bass boost, or virtualizer effects to the global output mix (session 0) is deprecated. `official` (same URL)
- Whether a head unit's vendor EQ app answers that intent, and whether Android-side effects touch MCU-routed sources (FM radio, Bluetooth audio, AUX), is not known. `unverified`
- Realistic launcher interaction: Tier 2, a shortcut that opens the vendor's EQ/DSP app, found per unit. Anything more is Tier 3.

### 4. Rear camera and 360 camera

- The reverse view is triggered by a physical reverse wire or by the CAN box, and the MCU or firmware switches the screen. Installer guides describe the dedicated reverse wire and a firmware setting for it; one forum thread states that without CAN bus the reverse wire must be connected for the camera to appear automatically. `web (snippet)` https://dasaita.com/community/forum/topic/88498/back-up-camera-wont-popup-automatically-on-vivid-11
- ATOTO states that on its units the camera feed takes priority on reverse "before the full launcher has even finished waking", under an MCU-controlled policy that is not user-adjustable. `official` (vendor) https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority
- Consequence for a launcher: the reverse view does not pass through the home app. No source showed a third-party launcher receiving or overriding the reverse event. The launcher must tolerate being covered and uncovered at any moment, including during its own start-up.
- 360/AVM systems are described in listings as a vendor "360 view" app fed by four cameras. No package name or intent was found. `web (snippet)`, package `unverified`.
- AOSP's automotive camera documentation restricts camera access for the system user to platform-signed apps holding a specific permission. This describes Android Automotive OS; applicability to aftermarket units is `unverified`. `official`, read from a search snippet only. https://source.android.com/docs/automotive/camera/acs
- Launcher interaction: Tier 2 at most, a button that opens the vendor camera or 360 app for manual viewing. Automatic reverse handling stays with the firmware.
- Vendor-specific share: total for anything beyond a shortcut.

### 5. DVR and dashcam

- USB dashcams for these units ship with their own APK, often installed from the camera's storage or a USB stick. `web (snippet)` https://cj-industries-help.groovehq.com/help/dash-camera-apk-file
- ATOTO states that its camera records on its own and the app is only the control interface: recording is not affected when the app is not running. `web (snippet)` of a vendor page https://www.atotodirect.com/products/ac-44p2-hd-1080p-dash-cam
- Camera-to-head-unit compatibility is frequently limited to one vendor's units. `web (snippet)`
- No DVR package names, intents, or status broadcasts were found.
- Launcher interaction: Tier 2, launch the DVR app. A recording-status indicator has no confirmed data source.

### 6. TPMS

- Head-unit TPMS is an accessory (USB receiver or Bluetooth sensors) with its own app. Examples found: a vendor app that only works with that vendor's receiver (`com.tpms.aware`), and BLE-sensor apps that require specific sensors (`com.ai.tpms`, `bletpms.maxmade`). `web (snippet)` of store listings https://play.google.com/store/apps/details?id=com.tpms.aware
- One forum poster describes a phone-oriented TPMS app as glitchy on a head unit. `web (snippet)`
- No source was found for any TPMS app exposing pressures to other apps (broadcast, content provider, or widget). `No source found.`
- Launcher interaction: Tier 2, launch the TPMS app. Showing pressures on the home screen needs either the TPMS app's own AppWidget (if it has one, not confirmed) or a data-provider plugin that speaks to the receiver, which is per-product work.

### 7. GPS and NMEA/GNSS sharing

- Tier 1: `OnNmeaMessageListener` (API 24), registered through `LocationManager.addNmeaListener`, delivers raw NMEA sentences from the GNSS engine to any app with location permission. `official` https://developer.android.com/reference/android/location/OnNmeaMessageListener
- GPS quality varies: Open Launcher ships a calibration offset for "GPS chips that report inaccurate baselines". `web` https://github.com/dw2lam/openlauncher
- Sharing the head unit's position to other devices is done by separate relay apps (NMEA over TCP/UDP or Bluetooth SPP). The examples found are phone apps; none is head-unit specific. `web (snippet)` https://f-droid.org/en/packages/io.github.project_kaat.gpsdrelay/
- Feeding the head unit's GPS into a phone projection session is handled by the projection app, not the launcher: Carlinkit's AutoKit has its own settings, and Headunit Revived exposes an `ACTION_REFRESH_SENSORS` broadcast. `official` (vendor pages cited in section 11)
- Vendor-specific share: low. Speedometer, trip, compass, and satellite status are all Tier 1.

### 8. Bluetooth phone and audio

- MtcDialer's README shows that on MTC units the phonebook and calling go through a "Microntek Bluetooth Service"; the app connects to that service to fetch contacts and place calls. `web` https://github.com/f1xpl/MtcDialer
- FytHWOneKey's README says the Joying (FYT) Bluetooth APK has intents for the dialer, the call receiver, Bluetooth streaming, pairing, and more, but does not list them. `web` https://www.github.com/hvdwolf/FytHWOneKey
- Anecdotal reports say stock Android dialers do not work on some units because telephony is implemented by proprietary software. `web (snippet)`
- Zlink's guide notes that Bluetooth can drop when Wi-Fi projection starts, which affects call routing. `web` https://cartechstudio.com/blogs/in-vehicle-apps/zlink-android-auto
- Whether these units expose a connected phone, signal, battery, or call state through the standard Android Bluetooth APIs was not confirmed. `unverified`
- Launcher interaction:
  - Tier 2: shortcuts to the vendor Bluetooth app's dialer, contacts, and music screens (package and activities found per unit).
  - Tier 1: Bluetooth music is shown through the media session if the vendor Bluetooth app publishes one (not confirmed per vendor).
  - Tier 3: connected-phone name, call state, and phonebook from the vendor Bluetooth service.
- Vendor-specific share: high.

### 9. Wi-Fi hotspot

- AOSP says some hotspot APIs "are system APIs and are restricted through permissions so that only the system's Settings app can access them". `official` https://source.android.com/docs/core/connect/wifi-softap
- `TetheringManager` (start/stop tethering) appears in the public SDK reference only from API level 36. The reference page does not state a permission for `startTethering`. Whether an ordinary app may call it is `unverified`. `official` for the API level. https://developer.android.com/reference/android/net/TetheringManager
- AOSP's persistent-hotspot feature for cars is an Android Automotive OS feature controlled from Settings. `official`, read from a search snippet only; applicability to aftermarket units `unverified`. https://source.android.com/docs/automotive/connectivity/persist-access-point
- User reports: Wi-Fi switches off when the car shuts down even with an always-on setting; a hotspot enabled at boot by an automation app did not give clients IP addresses until toggled by hand (Android 7.1.2 board). `web (snippet)` https://forum.khadas.com/t/how-to-auto-start-wifi-hotspot-at-android-7-1-2-boot/1658
- Wireless projection depends on the hotspot: Zlink shares hotspot credentials with the phone after Bluetooth pairing, and background Wi-Fi restrictions on Android 13 phones can block the automatic connection. `web` https://cartechstudio.com/blogs/in-vehicle-apps/zlink-android-auto
- Launcher interaction: Tier 1, show hotspot state and open the system hotspot settings screen. A one-tap toggle is Tier 3 on the Android versions these units ship (9 to 13).

### 10. USB media

- No web search could be run for this topic (budget exhausted). No head-unit-specific source was found on autoplay-on-insert or on stock music apps claiming USB drives.
- Tier 1: `StorageManager.getStorageVolumes()` (API 24) lists attached volumes including USB drives, and `registerStorageVolumeCallback` (API 30) reports volumes changing to mounted or unmounted. `official` https://developer.android.com/reference/android/os/storage/StorageManager
- Playback from USB belongs to a player app. The launcher sees it like any other source, through the media session. `official` for the mechanism (section 1 URL).
- Sleep and wake break players: a Poweramp user reports lost album art and a skipped track after a Joying unit wakes from sleep. `web (snippet)` https://forum.powerampapp.com/topic/24417-no-album-art-track-progress-lost-after-returning-from-sleep-android-car-head-unit
- Vendor-specific share: low for the launcher.

### 11. CarPlay and Android Auto: dongles and built-in projection

Three different things exist on these units, and the launcher's role is the same for all: start it, reflect its state, get out of its way.

- **Carlinkit dongle plus the AutoKit app.** AutoKit is sideloaded (browser download or USB stick) and requires Android 4.2 or later. `official` https://carlinkitcarplay.com/pages/faq-en-autokit-for-aftermarket-android-screen-cars-version1-0
  - It has an "Automatic Start" setting that opens the app at boot and looks for the dongle, a "Backstage Control" setting so steering-wheel keys still control it in the background, a floating "Quick ball", steering-wheel "Key learning (Beta)", an "APP Fullscreen" option that some head units do not support, and an option to show or hide the head unit's bottom navigation bar. `official` https://carlinkitcarplay.com/blogs/for-models-with-android-head-unit/explanation-of-autokit-app-options-settings
  - When the dongle is not detected, Carlinkit's last-resort advice is to root the head unit and install AutoKit as a system app. `official` (FAQ URL above)
  - The AutoKit package name was not confirmed by any source. `No source found.`
- **Zlink (built-in).** Described as middleware embedded in firmware on brands such as Atoto, Joying, Dasaita, Junsun, and Eonon, shown as a "ZLINK" or "ZLINK5" icon, not available from the Play Store. Installing a Zlink APK taken from a different model can crash it, and on Joying units has disabled CarPlay/Android Auto until a paid reactivation. `web` https://cartechstudio.com/blogs/in-vehicle-apps/zlink-android-auto
- **Headunit Revived (open-source Android Auto receiver app).** It documents a real automation surface: a broadcast receiver with actions such as `ACTION_CONNECT`, `ACTION_DISCONNECT`, `ACTION_SET_NIGHT_MODE` (`day`/`night`/`auto`), `ACTION_QUERY_STATE` (projection state as JSON via ordered broadcast), `ACTION_RAISE_PROJECTION`, and `ACTION_RESTART_AUDIO` under the prefix `com.andrerinas.openheadunit.`; `headunit://connect`, `headunit://disconnect`, and `headunit://nightmode?state=` deep links; and static launcher app shortcuts (Connect, Disconnect, Exit, Day/Night/Auto) from v1.15.0. `official` (project wiki) https://github.com/andreknieriem/open-headunit/wiki/Automation
- Open Launcher detects when CarPlay or Android Auto is in use and switches its music widget to a shortcut mode, and its app library deliberately lists "buried" CarPlay and Android Auto receiver apps that vendors hide. `web` https://github.com/dw2lam/openlauncher
- One launcher project targets Carlinkit Android AI boxes (SM6125, SM6225) rather than head units, which shows the same launcher may also run on those boxes. `web` https://www.github.com/jamal2362/Mini-Car-Launcher
- Launcher interaction:
  - Tier 1: launch by package; show and invoke the app's published app shortcuts; send documented broadcasts or deep links where they exist (Headunit Revived only, so far).
  - Tier 2: find and surface hidden projection apps; treat a projection app in the foreground as a state and reduce the launcher's own media UI.
  - Never bundle or reinstall Zlink.
- Vendor-specific share: medium. Package names differ per unit, but no privileges are needed.

### 12. MirrorLink

- No web search could be run for this topic (budget exhausted); one article was read directly.
- MirrorLink was a Car Connectivity Consortium standard using VNC over USB/IP. Samsung ended support on 1 June 2020. In September 2021 the consortium announced it would terminate all MirrorLink operations by 30 September 2023. `web` https://en.wikipedia.org/wiki/MirrorLink
- Many aftermarket units ship a differently named phone-mirroring app. No source was read on those apps in this pass. `No source found.`
- Launcher interaction: Tier 2, an ordinary app shortcut if a mirroring app is installed. Nothing MirrorLink-specific is warranted by the evidence.

### 13. Brightness, volume, mute, standby

**Volume and mute**

- On at least one MCU-based unit, `AudioManager.setStreamVolume(STREAM_MUSIC)` had no effect; a commenter found the FCC launcher controls volume through a vendor library (`libTWUtil.so`, class `android.tw.john.TWUtil`). `web (snippet)`; the page returned 401. https://kiwix.lema.org/stackoverflow.com_en_all_2023-11/questions/74684178/android-head-unit-not-able-to-control-volume-programmatically
- A TopWay TS10 user reports that audio focus ducking is not respected for the radio, and that writing 1 or 0 to `/sys/class/tw/misc/navi` ducks or restores radio volume without root. Single report. `web (snippet)`; XDA returned 403.
- Standard Android offers `AudioManager.adjustStreamVolume` with `ADJUST_MUTE` and `ADJUST_TOGGLE_MUTE` (API 23), and `isVolumeFixed()` to detect a fixed-volume policy. `official` for the constants and the method's existence; whether `isVolumeFixed()` returns a useful answer on these units is `unverified`. https://developer.android.com/reference/android/media/AudioManager
- Simulated media keys (`input keyevent 126/127`) are used by FytHWOneKey to resume and pause the active player on FYT units. `web` https://www.github.com/hvdwolf/FytHWOneKey
- Conclusion: a launcher volume slider is Tier 1 only where the unit's master volume follows Android's stream volume, and Tier 3 where the MCU owns it. Which families fall on which side is not established.

**Brightness**

- No head-unit source was found for programmatic brightness. On embedded Android boards the brightness setting and the sysfs backlight node are sometimes out of step. `web (snippet)`, not head-unit specific.
- FYT-Launcher-Mod applies separate day and night brightness, but the page does not say by what mechanism or privilege. `web` https://github.com/vasyl91/FYT-Launcher-Mod
- Open Launcher states that some head units cannot pass the car's headlight signal to Android, and offers "System Sync" (follow the unit's own light/dark setting) and an offline sunset calculation as alternatives. `web` https://github.com/dw2lam/openlauncher
- No headlight or illumination broadcast was found for any vendor family. `No source found.`

**Standby, sleep, ACC**

- Sleep policy is MCU-controlled. ATOTO describes ultra-low-power sleep at ignition off, about two seconds from ignition to a ready screen, a move to hard power-off after a set number of unused days, and no user-adjustable settings. `official` (vendor) https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority
- FytHWOneKey describes ACC_ON and ACC_OFF broadcast handling as experimental, limited to Android 7 or lower, and says ACC_ON does not work on Android 8 and higher. `web` https://www.github.com/hvdwolf/FytHWOneKey
- An MTC user reports listening for the `com.microntek.report.event` broadcast in Tasker. `web (snippet)`; no extras or meaning documented.
- Headunit Revived's `ACTION_SCREEN_OFF` needs a device-admin grant. `official` (project wiki, section 11 URL). This shows the generic route to "screen off" for an ordinary app.
- An accessibility service can trigger global actions (home, recents, quick settings, power dialog, split-screen toggle, lock screen). `official` for their existence https://developer.android.com/reference/android/accessibilityservice/AccessibilityService ; the API level of each action and the key-filtering behaviour were supplied by the tool from memory and are `unverified`.
- Consequence: most use of these units is resume-from-sleep, not cold boot, and the launcher cannot rely on any ACC broadcast.

**Hardware and steering-wheel keys (related)**

- MTC units report key presses as broadcast intents, and community tools (MtcdTools, SpotifyKeys) map them to actions. SpotifyKeys says it uses the Microntek "virtual keys" broadcast layer, that keys must first be bound in the stock KeyStudy app from Factory Settings, and that it should therefore work across resellers. Neither README lists the action strings. `web` https://github.com/f1xpl/MtcdTools , https://github.com/f1xpl/SpotifyKeys
- FytHWOneKey remaps FYT panel buttons without root by becoming the default handler for the button's launch action (the user picks it once with "Always"). It does not always work with steering-wheel keys when they are handled by the CAN box. `web` https://www.github.com/hvdwolf/FytHWOneKey
- An XDA user of the AppSwitcher tool reports that keys connected through a CAN box could not be reassigned with the unit's SWC app. `web (snippet)`

### 14. Split-screen navigation plus music

- Tier 1: `FLAG_ACTIVITY_LAUNCH_ADJACENT` with `FLAG_ACTIVITY_NEW_TASK` (API 24). From Android 12L (API 32) the flag lets an app running full screen enter split-screen and open the target in the adjacent window; before that it only applies when already in multi-window mode. The system treats it as best effort. `official` https://developer.android.com/develop/ui/views/layout/support-multi-window-mode
- "Device manufacturers can override these multi-window behaviors." `official` (same URL)
- From Android 12, large screens support all apps in multi-window regardless of the app's manifest. `official` (same URL)
- Freeform launch bounds (`ActivityOptions.setLaunchBounds`) only take effect in desktop windowing mode. `official` (same URL)
- Tier 3 in practice: FYT-Launcher-Mod offers up to four PiP windows using FYT's own pinned PiP, the hidden `ActivityView` on Android 8 to 10, and its own virtual displays on Android 11+. It needs the system build, root, or Shizuku. With Shizuku, windows start about 30 seconds after boot and `FLAG_SECURE` apps render black. Pinned PiP puts Google Maps into a minimal UI. `web` https://github.com/vasyl91/FYT-Launcher-Mod
- Open Launcher's PiP is a separate beta build that relies on AOSP platform signing for window embedding; the author says compatibility varies heavily by ROM and not all apps behave in a freeform window. `web` https://github.com/dw2lam/openlauncher
- FytHWOneKey's author describes his own split-screen code as unreliable and defers to a separate split-screen launcher app when installed. `web (snippet)`
- No source confirmed that the standard launch-adjacent flag works on any specific FYT, MTC, or TopWay firmware. `No source found.`
- Vendor-specific share: the standard path is generic but untested on these units; the reliable-looking implementations are all privileged.

## Feature ideas that matter to users

No priority is assigned here. Each idea names the tier it needs.

1. **Universal now-playing card with source awareness** (Tier 1). One card driven by the active media session, working for streaming apps, USB players, the DAB app, Bluetooth music, and the vendor radio where they publish sessions. Why it matters: it is the only media integration that needs no per-unit work, and Open Launcher and FYT-Launcher-Mod both build their music widgets this way.
2. **Radio card with "assign your radio app once"** (Tier 2, upgradable to Tier 3). The user picks the unit's radio app; the card launches it and shows station or frequency and seek controls if the session exposes them, otherwise it degrades to a clear shortcut. A per-family adapter can add real presets and band switching later. Why it matters: FM is the most-used function on these units and third-party launchers usually lose it.
3. **Vendor-app shortcut slots discovered per unit** (Tier 2). Named slots for Radio, Bluetooth phone, Bluetooth music, EQ/DSP, Camera/360, DVR, TPMS, and CarPlay/Android Auto, each resolved to whatever package the unit has, with manual override and an option to show apps the vendor hides. Why it matters: users switching launchers must not lose access to hardware functions, and package names differ per firmware.
4. **Projection awareness** (Tier 1/2). A prominent CarPlay/Android Auto tile; when a projection app is in front, the launcher stops duplicating media controls; show the projection app's own app shortcuts (Headunit Revived publishes Connect, Disconnect, and Day/Night). Why it matters: many owners use the launcher mainly as the way in and out of projection.
5. **Day/night switching that does not depend on the headlight wire** (Tier 1, Tier 3 optional). Modes: follow system dark mode, sunrise/sunset from location computed offline, fixed times, manual. A headlight-driven mode only through an adapter. Why it matters: sources report that many units never pass the illumination signal to Android.
6. **Split nav plus music as a best-effort action with a capability check** (Tier 1, Tier 3 optional). Offer "open maps beside music" through the standard adjacent-launch path, test once whether it works on the unit, and hide the action if it does not. Privileged multi-window belongs in an adapter. Why it matters: it is a highly requested layout, and every reliable implementation found needs privileges.
7. **Resume-first behaviour** (Tier 1). Treat wake-from-sleep as the main start path: restore state instantly, re-read media sessions and connectivity, and never assume an ACC broadcast arrives. Tolerate being covered by the reverse camera at any time. Why it matters: sleep is MCU-controlled, wake takes about two seconds on at least one vendor, and players are reported to lose state across sleep.
8. **Volume and brightness controls that verify they work** (Tier 1, Tier 3 optional). Show a launcher volume or brightness control only after checking the change takes effect on this unit; otherwise leave it to the hardware keys or an adapter. Why it matters: a slider that moves and changes nothing is worse than no slider, and one source documents exactly that failure.
9. **GPS widgets from the standard location and NMEA APIs** (Tier 1). Speed, heading, altitude, satellite count and fix quality, with a user calibration offset for speed. Why it matters: it works on every unit with no vendor work, and a satellite-fix indicator answers the common "why is my navigation lost" question.
10. **Connectivity status row with deep links to system settings** (Tier 1). Wi-Fi, hotspot, Bluetooth, and USB-drive presence shown as states; tapping opens the relevant settings screen instead of pretending to toggle what the platform restricts. Why it matters: wireless projection depends on hotspot and Bluetooth state, and users need to see it quickly.
11. **Hardware adapter contract shaped by what the two open projects actually need** (Tier 3). Capabilities seen in the wild: radio tune/seek/band/presets, vehicle values from the vendor CAN app, privileged multi-window, boot autostart, day/night signal, volume, and key events. Why it matters: the evidence supports the existing NFR-EXT-008 direction, and shows adapters will often need system UID, root, or Shizuku, which the plugin permission model has to anticipate.
12. **Compatibility self-report** (Tier 1). A screen listing which integrations were detected on this unit (which packages resolved, whether media sessions are visible, whether adjacent launch works, whether volume control takes effect), exportable by the user. Why it matters: with no vendor documentation, per-unit facts can only come from users' devices, and this turns each install into a `hands-on` record.

## Pain points

- Switching to a third-party launcher commonly costs access to the radio, hidden projection apps, and vendor settings unless the launcher finds and exposes them.
- Hardware functions are owned by the MCU: tuner, reverse camera, sleep, and sometimes master volume. Android-side controls can silently do nothing.
- Every vendor family, and often each firmware build, uses different package names and private interfaces. Nothing is documented.
- Headlight-based night mode often does not reach Android at all.
- Steering-wheel keys that go through a CAN box may not be remappable by apps.
- Multi-window on these units is unreliable without privileges; apps misbehave in freeform windows and Google Maps drops to a minimal UI in pinned PiP.
- Wireless projection is fragile: it depends on hotspot and Bluetooth state, breaks after phone updates, and can be disabled by installing the wrong Zlink APK.
- Sleep/wake cycles break media apps' state.
- Accessory apps (TPMS, DVR, DAB) are tied to specific hardware and expose no data to other apps as far as any source shows.

## Risks

- **Signature and privilege lock-in.** System-UID builds only install on firmware signed with the public AOSP test key. A Tier 3 adapter that needs it will not install on other vendors' firmware, and root or Shizuku paths add setup steps and a 30-second post-boot delay (Shizuku).
- **Firmware drift.** Adapters built on a decompiled vendor app can stop matching after a firmware update; FYT-Launcher-Mod already warns that its bundled CAN library may not match the installed app.
- **Silent failure of standard APIs.** Volume, brightness, and adjacent launch may be accepted by Android and ignored by the unit. Features built on them need a runtime check, and results must not be assumed across units.
- **Permission weight.** The useful Tier 1 integrations need notification-listener access (media sessions), location (GPS widgets), and possibly draw-over-apps or accessibility (global actions, key filtering). Each is a sensitive grant and a security-review item; accessibility use also has store-policy implications if the app is ever listed.
- **Breaking paid functionality.** Touching, reinstalling, or replacing Zlink can disable CarPlay/Android Auto until a paid reactivation, according to one source. The launcher should only launch such apps.
- **Reverse camera pre-emption.** The camera view can take the screen before or while the launcher starts. Any start-up path that assumes it owns the display is at risk.
- **Evidence quality.** Nothing in this document is hands-on. Several items rest on search snippets of pages that could not be opened. AOSP radio, camera, and hotspot documents describe Android Automotive OS and may not apply to aftermarket units at all.
- **Reverse engineering.** Tier 3 adapters depend on decompiling vendor apps. The legal position per jurisdiction and per vendor licence was not researched.

## Gaps

- **Exact vendor strings.** Not found by any search and not confirmed: MTC key-event broadcast actions and extras; the meaning and extras of `com.microntek.report.event`; FYT ACC on/off or sleep broadcasts; FYT Bluetooth, DVR, 360, EQ, and TPMS package names; the Carlinkit AutoKit package name; the Zlink package name; any headlight/illumination broadcast. These need a decompile or `logcat` and `pm list packages` on a real unit.
- **Equalizer/DSP/amplifier, USB media, MirrorLink.** No web searches ran for these (budget exhausted). Findings rest on Android reference pages and one Wikipedia article. A follow-up pass is needed.
- **Whether stock radio and Bluetooth apps publish media sessions** on FYT, MTC, and TopWay firmware, and with what metadata. Decides how good the generic radio and Bluetooth-music cards can be.
- **Whether master volume follows Android stream volume** per family, and what `isVolumeFixed()` returns.
- **Whether `Settings.System` brightness changes the backlight** per family, and whether `WRITE_SETTINGS` is enough. The Android reference for this was not fetched.
- **Whether `FLAG_ACTIVITY_LAUNCH_ADJACENT` works** on these firmwares (most ship Android 9 to 13; the full-screen-to-split behaviour is documented from 12L).
- **Whether an ordinary app can start tethering** on any Android version these units ship; the permission requirement was not found on the pages read.
- **Accessibility details.** API levels of global actions and key-event filtering behaviour were not read from the page.
- **DAB-Z features.** The store listing could not be read.
- **Pages that blocked fetching.** XDA threads (NavRadio+, AppSwitcher, FytHWOneKey, Hal9k ROM) and a Stack Overflow mirror. Their content is cited from snippets only.
- **Source code of open projects.** MtcdTools, SpotifyKeys, FytHWOneKey, FET, Open Launcher, and FYT-Launcher-Mod source files were not read; they are the most likely place to confirm the vendor strings above.
- **StradaOS.** Not researched in this pass; still no source.
- **Vendor families not covered at all.** Dasaita/HCT specifics, ATOTO's own SDK or lack of one, Teyes, and Qualcomm-based units.
- `docs/specs/competitor-research.md` and `docs/specs/feature-catalog.md` were not updated in this pass; this file is the only output.

## Verified behaviours and open questions

Verified from official documentation (not on a device):

- Reading and controlling other apps' media sessions requires an enabled notification listener or `MEDIA_CONTENT_CONTROL`.
- Raw NMEA is available to apps through `OnNmeaMessageListener` (API 24).
- `FLAG_ACTIVITY_LAUNCH_ADJACENT` exists from API 24, enters split-screen from full screen only from API 32, is best effort, and manufacturers can override multi-window behaviour.
- `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` is the standard intent for an effects panel; global-mix insert effects are deprecated.
- Attached storage volumes can be listed (API 24) and observed (API 30) through `StorageManager`.
- Headunit Revived exposes documented broadcasts, deep links, and app shortcuts for connect, disconnect, night mode, and state query.
- Carlinkit AutoKit has boot autostart, background key control, and a fullscreen option, and may need to be a system app on some units.
- ATOTO sleep and reverse-camera priority are MCU-controlled and not adjustable.

Reported by community sources (not verified):

- FYT radio launches as `com.syu.radio/com.syu.radio.Launch`.
- Privileged multi-window on FYT needs system UID with the AOSP test key, root, or Shizuku.
- Radio via MCU on szchoiceway units, and via media session elsewhere, is a working pattern in one open launcher.
- Standard volume calls can have no effect on MCU-based units.

Open questions for the analyst and architect:

1. Which vendor family is the first reference unit? Every Tier 3 item depends on it.
2. Is a privileged build (system UID, root, or Shizuku) acceptable for adapters, or must v0.1 stay at Tiers 1 and 2?
3. Are notification-listener and accessibility grants acceptable for the base launcher?
4. Who records the per-unit facts (package list, media sessions seen, volume and brightness behaviour, adjacent launch) from the user's unit so that findings can move to `hands-on`?

Next owner: analyst — turn the feature ideas and tiers into catalog rows and decide scope; the Tier 3 and permission questions need the architect and security-reviewer before any spec.
