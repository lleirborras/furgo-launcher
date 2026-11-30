# User pain points with head-unit launchers

Research pass: 2026-11-30. Owner: researcher. Web research only; no device was tested.

## Question

What do drivers who own Android car radios actually complain about, and ask for, in third-party car launchers and stock head-unit UIs? Which complaints are frequent and strong enough to shape the launcher, and which of them can a launcher actually fix?

## Method

- Generic web searches (English and Russian) on: launcher default not sticking, sleep and ACC-off resume, music auto-resume, reverse camera return, steering wheel keys, boot time, brightness, volume, launcher reviews, ads and licences. No project or user details were used in queries.
- Opened and read 28 pages: user forums (Dasaita community, Plex, Spotify community, ih8mud, OzBargain, Fiat Forum, PriusChat, club8090, MG EVs, Tasker Google Group, drive2), store listings with visible reviews (RuStore), one review-aggregator page for Car Launcher Pro (grand-screen.com), GitHub READMEs and issue trackers of head-unit launcher projects, one vendor guide (ATOTO), and one AOSP page.
- Evidence labels:
  - `official`: vendor or platform documentation.
  - `web`: a page that was opened and read in this pass (forum post, store review, README, issue tracker). A forum user describing their own unit is `web`, not `hands-on`.
  - `unverified (snippet)`: seen only in a search-result summary; the page could not be opened (HTTP 403/410/429) or was not opened.
  - `hands-on`: reserved for tests recorded by the project's user or tester. There are none in this pass.
- Pages were read through an automated summarizer. Complaints are paraphrased; no verbatim quotes should be taken from this file.
- Ranking: population frequency cannot be measured from this sample. Each pain point lists the number of distinct sources opened, the number of snippet-only sources, the hardware families involved, and an intensity note. The rank is within this sample only. No percentages are given because none can be supported.
- Limits that affect the result: XDA Forums, the Poweramp forum, Rennlist, ClubLexus, AcuraZine and android-hilfe returned HTTP 403; a third-party report on CarWebGuru's Google Play reviews (kimola.com) returned HTTP 410; Reddit was not reachable directly; RuStore rate-limited three of five listings; 4PDA returned nothing in search; Google Play review pages were not reached. The session's web-search budget ran out after 20 searches, so six planned searches (Reddit head-unit community, stock-launcher-at-boot on FYT, CarWebGuru complaints, fixed stock layouts, last-app restore, audio-source conflicts) did not run.

## Findings

Each finding states whether the evidence shows the problem is launcher-controllable. Where that judgement is this researcher's inference and not stated by a source, it is marked `unverified`.

### Rank 1. State is lost across ACC-off sleep and wake (music, apps, radio)

Sources: 6 opened, about 6 snippet-only. Families: MTCx (Dasaita), ATOTO, XTRONS, Grom, an unnamed Android 9 unit. Intensity: high. Users force-close apps on every drive, reboot the unit, write helper apps, or consider root and custom ROMs.

- An Android 9 head unit enters a suspend-to-RAM style sleep; on wake all apps have been killed and an automation app no longer reacts until it is opened by hand. The owner wrote a helper app that his launcher starts on boot and on wake to restart needed apps; it did not fully solve it. Cold boot does not show the problem. `web` https://groups.google.com/g/tasker/c/UxaZAjg81Qw
- On a Dasaita MTCx unit, the radio often has no reception after wake from auto-sleep, in both the stock radio app and a third-party radio app; another sleep cycle or a reboot restores it. The poster later concluded that apps are frozen or lose permissions during auto-sleep, that the firmware offers no whitelist, and that workarounds need root or another ROM. He asked for a configurable or longer sleep timeout. At least two users on page 1 of a 79-post thread. `web` https://www.dasaita.com/community/forum/topic/86968/vivid11-radio-signal-after-auto-sleep?page=1
- XTRONS unit on Android 14: after ignition off and on, Spotify shows as playing but is silent; the fix on every drive is to force-close and reopen it. `web` https://community.spotify.com/t5/Android/XTRONS-Android-head-unit-have-to-restart-Spotify-when-i-return/td-p/7013047
- ATOTO S8: after engine off and on, the USB stick takes about 10 seconds to mount; the music app wakes first, finds no tracks, and loses its playlist and position. The reporter asked for a wake-up delay setting in the app. `web` https://github.com/SimpleMobileTools/Simple-Music-Player/issues/627
- Grom unit: the head unit resumes the last audio source by reading the media session at startup. A player that destroys its session while in the background during sleep is not resumed; the same player also crashed on start from a no-power state. One reporter; the app vendor agreed with the diagnosis but did not confirm a cause. `web` https://forums.plex.tv/t/resume-playback-at-startup-media-session/655360
- An open-source head-unit launcher has an open issue titled "Startup delay from sleep". `web` https://github.com/dw2lam/openlauncher/issues
- Several Poweramp forum threads describe playback not auto-starting after car start, audio muted after restart, and resume depending on whether the unit fully shuts down or only sleeps. `unverified (snippet)` https://forum.powerampapp.com/topic/27986-poweramp-doesnt-start-playing-music-automatically-after-car-startup-on-android-head-unit , https://forum.powerampapp.com/topic/28064-audio-muted-when-turning-car-back-on , https://forum.powerampapp.com/topic/17505-issues-with-android-head-unit/
- A community ROM for MTCx units added a setting for the delay before the player is restarted after sleep, which implies the stock behavior was a known annoyance. `unverified (snippet)` https://forum.xda-developers.com/t/rom-px5-px6-px30-q-10-hal9k-mod-v5-for-mtcx-hctx-head-units-with-android-10-9-8-6.4314163/post-85424361

Controllability: the kill or freeze on sleep is firmware and MCU behavior (`web`, Dasaita thread). A launcher cannot stop it. What a launcher might do is detect wake, wait for storage, and restart or resume the last media app and navigation app. That this works reliably across families is `unverified`; the Tasker thread shows one launcher-started helper that did not fully work.

### Rank 2. Steering wheel and hardware keys do not control the app the driver is using

Sources: 8 opened, about 4 snippet-only. Families: FYT, Dasaita, Lenovo D1, unnamed Android 8 unit, units running AGAMA and CarWebGuru. Intensity: medium. Users fall back to the touchscreen while driving, downgrade apps, or install key-remapping tools. One owner said he was not very concerned.

- Android 8 aftermarket unit: steering wheel play/pause/next/previous work with Spotify, AIMP, the native player and browser media, but not with one specific player. No cause found. `web` https://forums.plex.tv/t/cannot-use-steering-wheel-src-buttons-to-control-plexamp-on-android-head-unit/937481
- Lenovo D1, Android 10: keys do nothing in Spotify Lite; the vendor says that app does not support external buttons. `web` https://community.spotify.com/t5/Android/Android-Head-Unit-Steering-Wheel-controls-Next-Previous-Pause/td-p/5452539
- Prius with an Android unit: volume and next/previous work; mode and call buttons do not. `web` https://priuschat.com/threads/jdm-head-unit-replacement-and-steering-wheel-controls.253099
- A store review of AGAMA: steering-wheel track and station skip does not work with Yandex Music and Yandex Radio. `web` https://www.rustore.ru/catalog/app/altergames.carlauncher
- A store review of CarWebGuru: tracks from a phone over Bluetooth cannot be skipped or stopped. `web` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- Dasaita G12: the firmware does not let the owner change which app the physical radio button launches. `web` https://dasaita.com/community/forum/topic/142388/looking-for-recommendations-for-android-head-unit-apps
- A community tool exists only to remap FYT hardware buttons to apps, intents or media key events without root. Its README notes that the ACC-on broadcast does not work on Android 8 and later, and that the stock handler must be changed in system settings on first use. `web` https://www.github.com/hvdwolf/FytHWOneKey
- One launcher needs a separate companion app plus accessibility access to make the steering wheel MODE button cycle media apps. `web` (vendor page, a claim) https://sites.google.com/view/carl-launcher/faq
- Poweramp forum threads: keys work only while the player is on screen, not from the launcher; keys broke after an app update. An XDA tool exists to bind hard keys to Spotify on MTCD units. `unverified (snippet)` https://forum.powerampapp.com/topic/19478-problem-recognising-track-skip-buttons/ , https://forum.powerampapp.com/topic/15065-poweramp-797-car-steering-wheel-controls-no-longer-work-after-update/ , https://forum.xda-developers.com/t/mtcd-release-spotifykeys-control-spotify-using-hard-keys-and-steering-wheel-keys.3428930/post-68007394

Controllability: mixed. Key delivery is firmware-specific (FYT README, `web`). A launcher that holds notification-listener access can forward media commands to the active media session when it receives a key; whether keys reach a third-party launcher at all on each family is `unverified` and matches PLAN.md open question 1a.

### Rank 3. Slow boot and sluggish response

Sources: 3 opened plus 1 official, about 3 snippet-only. Families: Tesla-style PX6-class units, an Android 6 quad-core unit, an Android box, ATOTO. Intensity: high where it occurs; one owner returned the unit.

- Tesla-style unit: cold boot of about 5 minutes after the vehicle sat five days; another owner measured about 2.5 minutes for a full boot and 1.5 minutes for a soft boot. During the slow boot the screen is black while a Google component starts, the home screen is not the first thing shown, and on-screen climate controls do not respond until boot ends. Fast boot applies only within a time window (24 to 48 hours mentioned). `web` https://forum.ih8mud.com/threads/tesla-head-unit-install-pre2016-lc-first-impressions-and-a-couple-bugs-to-figure-out.1286433/page-4
- Android 6 quad-core unit: 4 to 6 minutes before maps and music were usable, about 5 seconds delay per tap, apps crashing, restarts about every 30 minutes; returned. Another commenter in the same thread reports a 2-second start with music widgets and reverse camera available at once. `web` https://www.ozbargain.com.au/node/400671
- Android box: 20 to 25 seconds to boot, described as slow and sluggish but livable. `web` https://www.drive2.ru/l/701455434246017961/
- ATOTO states its units wake from MCU-controlled sleep to a ready home screen in about two seconds, that the reverse camera takes priority over the launcher on wake, that sleep draw is typically under 5 mA, and that the unit powers off fully after a fixed, non-adjustable number of unused days. `official` (vendor claim, not measured) https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority
- About 60 seconds to boot the Android side on a Lexus-fit unit; up to three minutes on first boot per a vendor manual. `unverified (snippet)` https://clublexus.com/forums/is-3rd-gen-2014-present/898772-10-25-inch-display-android-car-radio-gps-navigation-head-unit-from-4x4shop-ca-123.html

Controllability: OS boot time is firmware. The launcher controls only its own start and what it shows first. The ih8mud report shows the cost of a home screen that waits on something else. Cold boots still happen after the fast-boot window expires, so both paths matter.

### Rank 4. The chosen launcher does not stay the home screen

Sources: 2 opened, 3 snippet-only. Families: Android 6 unit, units targeted by an open-source launcher, Android 10 units (snippets). Intensity: high for those affected; it defeats the purpose of installing a launcher.

- An owner could not change the default launcher at all; the unit always opened the vendor's. `web` https://www.ozbargain.com.au/node/400671
- An open-source head-unit launcher has an open issue about forcing itself as home launcher on some units. `web` https://github.com/dw2lam/openlauncher/issues
- On an Android 10 unit the stock launcher appears at startup even though a third-party launcher is the default; pressing Home then switches to the third-party one. `unverified (snippet)` https://forum.xda-developers.com/t/fcc-car-launcher-official-thread.3639659/post-85206721
- The same pattern is reported for another launcher: set as default, but the unit starts with the stock launcher. `unverified (snippet)` https://forum.xda-developers.com/t/car-launcher-pro.3295086/post-84951805
- A modified FYT launcher is installed in place of the stock one and fails on firmware signed with a different platform key. `web` https://github.onedrive11.workers.dev/vasyl91/FYT-Launcher-Mod

Controllability: partly. The cause on each family is `unverified`. No source in this pass documents a reliable, non-root method.

### Rank 5. Launchers crash or keep stopping, mostly on old or weak units

Sources: 2 opened, 2 snippet-only. Intensity: high; a crash of the home app while driving is the complaint that makes paid users angry.

- Open issues on one launcher: crash on start on Android 9 (API 28), "keeps stopping", and a crash on a legacy head unit. `web` https://github.com/dw2lam/openlauncher/issues
- Car Launcher Pro: two of three visible review excerpts mention bugs or frequent crashes, one after buying the Pro version. The page is a third-party aggregator over Google Play reviews (it cites 41,558 reviews and a 4.4 rating); only three excerpts are visible, so this is not a tally. `web` https://grand-screen.com/apps/car-launcher-pro/reviews/
- The same launcher's paid version crashing daily while driving; another launcher described as very slow and crashing on the reviewer's unit. `unverified (snippet)` https://grand-screen.com/apps/car-penguin-launcher-maps/

Controllability: fully launcher-controllable.

### Rank 6. Paywalls, ads, trials, and paid apps that stop being updated

Sources: 3 opened, about 4 snippet-only. Intensity: medium to high; refund requests and a 2.5 store rating.

- AGAMA on RuStore: rating 2.5 from 19 ratings. In five visible reviews: three say updates stopped, two say the device is shown as unsupported although the app runs, one asks for a refund. `web` https://www.rustore.ru/catalog/app/altergames.carlauncher
- The author of an open-source launcher gives as motives: not wanting to pay for basic dashboard functions, and existing launchers that look like cheap video games or ship broken features. `web` https://github.com/dw2lam/openlauncher
- Car Launcher Pro aggregator page: ads are annoying unless you upgrade; the free version has limited customization (editorial summary, no counts). `web` https://grand-screen.com/apps/car-launcher-pro/reviews/
- CarWebGuru's Google Play reviews are described as mixed, with payment problems for the Pro version among the themes. `unverified (snippet)`; the page returned HTTP 410. https://kimola.com/reports/exclusive-carwebguru-car-launcher-feedback-report-google-play-151265
- AGAMA becomes paid after a 30-day trial; a user asks how to move a paid licence to another device; one launcher's paid functions could not be purchased; intrusive ads in another launcher's free tier. `unverified (snippet)` https://ichip.ru/podborki/programmy-prilozheniya/prilozheniya-dlya-avtomagnitoly-na-android-5-luchshih-variantov-748492 , https://forum.xda-developers.com/t/fcc-car-launcher-official-thread.3639659/post-85206721 , https://grand-screen.com/apps/autozen-car-dashboardlauncher/reviews/

Controllability: a product decision, not a technical one. Reported here as a pain point only.

### Rank 7. Settings, layout and trip data reset themselves

Sources: 2 opened, 2 snippet-only. Intensity: medium.

- Wallpaper resets when the device restarts (open issue); a separate request asks for backup and restore. `web` https://github.com/dw2lam/openlauncher/issues
- Switching between two builds of a launcher requires an uninstall that wipes all launcher data. `web` https://github.onedrive11.workers.dev/vasyl91/FYT-Launcher-Mod
- A launcher's menu returns to default when the head unit is reset or powered down; a trip counter resets itself and sometimes starts negative after the unit shuts down. `unverified (snippet)`; neither review was among the excerpts visible when the second page was opened. https://grand-screen.com/apps/car-launcher/reviews/ , https://grand-screen.com/apps/car-launcher-pro/reviews/

Controllability: launcher-controllable. The trip-counter case suggests data is lost when power is cut without a clean shutdown; that cause is `unverified`.

### Rank 8. Settings are complicated and undocumented

Sources: 2 opened, 1 snippet-only. Intensity: medium.

- CarWebGuru on RuStore (rating 4.5 from 140 ratings; five reviews visible): one reviewer finds settings complicated and cannot find instructions; one cannot work out how to add or control a navigation app; one asks how to set up an ELM adapter; one reports gauges that do not work. `web` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- Car Launcher Pro aggregator page: navigation menus described as clunky (editorial summary). `web` https://grand-screen.com/apps/car-launcher-pro/reviews/
- Another launcher's interface called ten years out of date and confusing. `unverified (snippet)` https://www.rustore.ru/catalog/app/ru.speedfire.flycontrolcenter

Controllability: launcher-controllable.

### Rank 9. Day and night mode and brightness follow the wrong signal

Sources: 1 opened, about 3 snippet-only. Intensity: low to medium; "blinding at night" in one snippet.

- ATOTO unit: night mode switches on with sidelights, so the screen and map stay dim and dark in daylight; brightness can be overridden but the map style cannot. The owner wants an override of the car's light signal. `web` https://www.fiatforum.com/threads/head-unit-dimming-issue.512044/
- A Car Launcher Pro review: no choice of what to show at night and no hybrid mode. `web` https://grand-screen.com/apps/car-launcher-pro/reviews/
- Units without a light sensor are too bright at night; owners want time-based dimming instead of headlight-based; maps not switching to dark mode on a head unit. `unverified (snippet)` https://www.tacomaworld.com/posts/29277452 , https://axebps-redlib.hf.space/r/Androidheadunits/comments/1jgi8qp/maps_wont_switch_to_dark_mode/mj01a9c/?context=3
- Two launcher projects ship sunrise and sunset based night mode computed offline, which indicates demand. `web` https://github.com/dw2lam/openlauncher , https://github.onedrive11.workers.dev/vasyl91/FYT-Launcher-Mod

Controllability: the launcher controls its own theme. Whether it can set screen brightness or read the illumination signal on each family is `unverified`.

### Rank 10. Stock radio and Bluetooth are tied to vendor apps

Sources: 3 opened. Intensity: medium.

- Owners replace the stock radio app with a third-party one because the stock app is poor. `web` https://dasaita.com/community/forum/topic/142388/looking-for-recommendations-for-android-head-unit-apps
- An open-source launcher gets direct tuner control on one vendor family only and mirrors the vendor radio app through its media session elsewhere; it has open issues on universal radio support and on radio and phone-projection integration for an MT6765 Android 14 unit. `web` https://github.com/dw2lam/openlauncher , https://github.com/dw2lam/openlauncher/issues
- On a custom ROM, the FYT-specific build of a launcher mod keeps radio, CAN bus, and the vendor's music and navigation sources switched off. `web` https://github.onedrive11.workers.dev/vasyl91/FYT-Launcher-Mod
- One brand's units are said to lack a proper Bluetooth stack, which no launcher can fix. `unverified (snippet)`, no page opened.

Controllability: mostly firmware. A launcher can show and control the vendor radio app only as far as that app exposes a media session.

### Rank 11. Volume at startup

Sources: 0 opened, 1 official, about 3 snippet-only. Intensity: unknown.

- Media volume returns to 100 percent at every start on one unit; users ask for a fixed start-up volume. `unverified (snippet)` https://forum.powerampapp.com/topic/26236-poweramp-player-volume-issue/ , https://forum.powerampapp.com/topic/26017-lock-start-up-volume/
- In Android Automotive, volume is applied by a hardware amplifier through volume groups, and default, minimum and maximum gain come from device configuration files set by the device maker. `official` https://source.android.com/docs/devices/automotive/audio/volume-management . Note: aftermarket units run modified phone or tablet Android, not necessarily Android Automotive, so whether this applies to them is `unverified`.

Controllability: `unverified`. No source shows a third-party launcher setting head-unit volume.

### Rank 12. Battery drain and units that never sleep

Sources: 1 opened, about 2 snippet-only. Intensity: high for those affected (flat battery), but outside launcher scope.

- A unit stays powered with ignition off and drains the battery to about 10 V in three to four days; suggested fixes are wiring changes and disabling quick boot in a PIN-protected factory menu. `web` https://club8090.co.uk/forum/viewtopic.php?p=8341611

Controllability: wiring and firmware. Not launcher-controllable. Relevant only because disabling quick boot to save the battery turns every start into a cold boot, which raises the weight of Rank 3.

### Hypotheses from the task with no supporting evidence in this pass

- **Launcher resets or loses state after the reverse camera.** No source found for aftermarket Android head units. The only reports found concern factory systems using Android Auto or CarPlay: after the camera closes, one navigation app returns to the projection dashboard while another returns to its map. `web` https://www.mgevs.com/threads/zs-ev-2023-waze-android-auto.23646/latest . This is not evidence about head-unit launchers.
- **Bad icons.** No user complaint found. Only a developer's remark that competing launchers look like cheap video games. `web` https://github.com/dw2lam/openlauncher
- **Apps closing because of low memory during normal use.** No user report found; one vendor blamed low battery voltage or too many installed apps. `web` (ih8mud thread above).

### What users ask for or praise (positive signals)

- Map or navigation shown on the home screen, or picture-in-picture: an open issue asks for it for Google Maps and Spotify; two launchers advertise it; one README warns that not all apps work in a window and that behavior varies heavily by ROM, and that one vendor's pinned mode pushes Google Maps into a minimal UI. `web` https://github.com/dw2lam/openlauncher/issues , https://github.onedrive11.workers.dev/vasyl91/FYT-Launcher-Mod , https://sites.google.com/view/carl-launcher/ . A user praising a launcher for this on a head unit: `unverified (snippet)`.
- Music controls on the home screen available immediately at start, and the reverse camera working at once on ignition, are what a satisfied owner singles out. `web` https://www.ozbargain.com.au/node/400671
- Music widget requests: a seek bar that actually seeks, and better album art quality. `web` https://github.com/dw2lam/openlauncher/issues
- Works offline: one launcher is designed for units that are offline most of the time; its weather widget hides itself when offline and night mode is computed without network. `web` https://github.com/dw2lam/openlauncher
- Other open requests on that launcher: app shortcuts, multiple home pages and gestures, widget background and transparency options, language selection, backup and restore, sidebar resizing. `web` https://github.com/dw2lam/openlauncher/issues
- A minimap with few options that refreshes about twice a second is called jumpy (Car Launcher Pro review). `web` https://grand-screen.com/apps/car-launcher-pro/reviews/

## Feature ideas that matter to users

Not prioritized; priority is the analyst's decision. Each idea is tied to the rank above that motivates it.

1. **Wake and boot recovery.** On every wake from sleep and every cold boot, the launcher restores the driving setup: last media app resumed, chosen navigation app reopened, with a configurable delay so storage and network are ready. Why it matters: Rank 1 is the strongest complaint in the sample, and owners currently force-close apps, build helper apps, or reboot. Evidence that a launcher can do this reliably is incomplete (see Risks).
2. **Media key routing to the active player.** When a steering wheel or hardware key arrives, send play, pause, next and previous to whichever media session is active, including while the launcher is in front. Include a key test screen that shows which keys the launcher receives. Why: Rank 2; users find that keys work in one app and not another and cannot tell why.
3. **Universal now-playing widget on home, usable at first frame.** Works with any player through its media session, with a working seek bar and good album art, and with a clear state when no session exists instead of a dead widget. Why: praised when present (OzBargain), requested in issues, and a missing session is the root of one resume failure (Plex thread).
4. **Home screen that never waits.** First frame shows usable controls before widgets, GPS, network or vendor services respond. Why: Rank 3; a black screen and dead controls during boot is exactly what owners describe. This matches the existing NFR-PERF-007 and NFR-PERF-009 intent.
5. **Default-home guidance and self-check.** Detect when the launcher is not the current home app or when the stock launcher came up first, and walk the user through the fix for that unit. Why: Rank 4.
6. **Crash containment for the home screen.** A failing widget or plugin must not take the launcher down; the launcher must run on old Android versions found on weak units (API 28 is named in a crash report). Why: Rank 5.
7. **Durable settings with backup and restore.** Write settings and trip data so they survive abrupt power loss; export and import the full layout to a file. Why: Rank 7.
8. **Short settings with a guided first run.** A small number of settings, each explained in place; setup of navigation app, media app and OBD source as guided steps. Why: Rank 8; reviewers of an established launcher cannot find how to set basic things.
9. **Day and night mode with a user-chosen trigger.** Manual, by time, by offline sunrise and sunset, or by the car's illumination signal where an adapter provides it. Why: Rank 9; the headlight signal alone is wrong for people who drive with lights on.
10. **Fully offline operation.** No feature on home requires network; widgets that need network hide or show a neutral state. Why: many units are offline most of the time (openlauncher README).
11. **Navigation on the home screen.** Either a map area or a picture-in-picture window. Why: the most visible request and praise item. High compatibility risk (see Risks).
12. **Radio and vendor-source card.** Show and control the vendor radio app through its media session where it exposes one; deeper control only through a per-family adapter. Why: Rank 10.

## Pain points

Ranked within this sample by number of sources and strength of complaint.

1. State lost across ACC-off sleep and wake: music does not resume, apps are killed or frozen, radio is dead until reboot.
2. Steering wheel and hardware keys do not control the app in use, or only some keys work.
3. Slow boot (20 seconds to several minutes) and sluggish response; a home screen that is black or dead while something else loads.
4. The chosen launcher does not stay the home screen; the stock launcher appears at boot or cannot be replaced.
5. Launchers crash or keep stopping, mostly on old Android versions and weak units.
6. Paywalls, ads, trial expiry, licence transfer problems, and paid launchers that stop being updated.
7. Settings, wallpaper, layout and trip counters reset after restart or power loss; no backup.
8. Settings are complicated and undocumented; basic setup (navigation app, OBD adapter) is not discoverable.
9. Day and night mode and brightness follow the wrong signal or cannot be chosen.
10. Radio and Bluetooth are locked to poor vendor apps.
11. Volume jumps to a default at startup (snippet evidence only).
12. Battery drain and units that never sleep (not launcher-controllable).

## Risks

- **The top pain point may be only partly fixable by a launcher.** Sleep-time app killing is firmware behavior. One owner's launcher-started helper did not fully fix it. A recovery feature that works on one family and fails on another will itself generate complaints.
- **Key routing depends on the firmware delivering keys.** No public source documents how MTCx or FYT units deliver steering wheel keys to third-party apps. One existing launcher needs a companion app and accessibility access for a single button.
- **Becoming and staying the home app may need vendor-specific steps or system privileges.** A mod that replaces the stock launcher fails on firmware signed with a different key.
- **Picture-in-picture and maps on home vary heavily by ROM.** One project calls it beta with rough edges; one vendor mode degrades Google Maps to a minimal UI; protected content shows black.
- **ACC-on cannot be detected by a broadcast on Android 8 and later** (FYT tool README). Wake detection needs another mechanism, which is `unverified`.
- **Sampling bias.** The largest head-unit communities (XDA, Reddit, 4PDA) and Google Play reviews could not be read. Forums of media apps are over-represented, which inflates media-related complaints. Complainers are over-represented compared with satisfied users.
- **Summarizer error.** Pages were read through an automated summarizer; details such as counts and versions should be rechecked before being quoted in a spec.
- **Old reports.** Some sources describe Android 6 to 9 units; current mainstream units may behave differently.

## Gaps

- XDA Forums threads (launcher threads for two commercial launchers, FYT and MTCx sections): HTTP 403. All XDA items are snippet-only.
- Reddit head-unit and car-audio communities: not reachable; the planned domain-restricted search did not run.
- 4PDA: no result surfaced; no page read.
- Google Play reviews of car launchers: not reached. Only a three-excerpt aggregator page for Car Launcher Pro and two RuStore listings with five visible reviews each were read. RuStore listings for three launchers returned HTTP 429. The CarWebGuru review report returned HTTP 410. Other grand-screen pages were not opened and are snippet-only.
- Poweramp forum (many relevant head-unit threads), Rennlist, ClubLexus, AcuraZine, android-hilfe: HTTP 403; snippet-only.
- Reverse camera and launcher state on aftermarket units: no source found.
- Launcher behavior under low memory on 1 to 2 GB units: no source found.
- Audio-source conflicts (radio playing over a streaming app), last-app restore after sleep, and fixed stock layouts: searches did not run (budget exhausted).
- StradaOS: not researched in this pass; still no source.
- No hands-on evidence for any item. Every controllability judgement needs a test on a real unit.
- This pass was written to this file only. The dated section in `docs/specs/competitor-research.md` was not added and should be merged by its owner.

## Verified behaviors (opened sources only; none hands-on)

- Some head units kill or freeze all third-party apps during ACC-off sleep, and the firmware offers no whitelist (`web`, two independent sources, Android 9 and MTCx).
- Some head units resume audio at startup by reading the last media session; a player without a live session is not resumed (`web`, one source).
- External storage can mount about 10 seconds after wake, later than the media app starts (`web`, one source).
- Steering wheel keys can work with some media apps and not others on the same unit (`web`, three sources).
- Cold boot on some units takes minutes, and fast boot applies only within a limited off-time window (`web`, two sources).
- One vendor states a wake time of about two seconds from sleep and that the reverse camera has priority over the launcher on wake (`official` vendor claim).
- Existing launchers have open or reviewed complaints about crashes on old Android versions, being forced as home app, startup delay from sleep, and settings reset on restart (`web`).

## Open questions

1. On the user's own units, are third-party apps (including a launcher) killed, frozen, or kept during sleep? Does the launcher receive any signal on wake?
2. Which keys reach a third-party launcher on MTCx and FYT units, and through which mechanism?
3. Does the stock launcher come up first at boot on those units when another home app is set, and can that be prevented without root?
4. Does the launcher process survive the reverse camera overlay, and what is on screen when the camera closes?
5. Can a third-party app set brightness and volume on those units?
6. How often do the user's units cold boot compared with waking from sleep?
7. What do Google Play, XDA, Reddit and 4PDA users say? These sources remain unread and could change the ranking.

Next owner: analyst — use the ranked pain points and controllability notes to decide what enters the feature catalog; route open questions 1 to 6 to the tester for hands-on checks.
