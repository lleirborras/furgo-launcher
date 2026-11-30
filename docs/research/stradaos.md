# StradaOS research

Research pass: 2026-11-30. Owner: researcher. Next owner: analyst.

## Question

What is StradaOS (also searched as "Strada OS", "Strada launcher", "Strada head unit")? Where are its official site, store listing, and community channels, and what features, UX patterns, and user pain points can be documented from credible sources?

## Short answer

StradaOS exists and is well documented. It is a free, GPL-3.0, open-source home-screen launcher for Android car head units, published on GitHub by the account `lordnordic-debug`, with a GitHub Pages site. It is very young: the first public release (2.8.0) and the oldest issues date from early November 2026, and it shipped more than 50 releases in about four weeks. The earlier project note "no documentation found" is out of date.

One important caution: the domain `stradaos.com` presents itself as "StradaOS Official" and sells a "Pro" edition, but the upstream project states in its README, its site, and its 2.41.0 release notes that this domain is not theirs. Treat `stradaos.com` as an unaffiliated reseller and do not use it as a source of truth.

## Method

- Web searches with generic queries only: `StradaOS Android head unit launcher`, `"StradaOS"`, `"Strada OS" car launcher Android radio`, `StradaOS open-source launcher XDA "head unit" dashboard review`, `StradaOS launcher reddit OR 4pda OR xda forums android head unit`, `"Strada" launcher Android car stereo app Google Play OR F-Droid OR APKPure head unit`, and the exact XDA headline.
- Pages opened: upstream GitHub repository, GitHub Pages site, release list pages 1 to 5 (of 6), `CHANGELOG.md`, issue list pages 1 to 3 (all 65 issues), issues #2, #9, #20, #33, #44, #78, #79, #84, one fork (`Jaacern/StradaOS`), the XDA Developers article, a daily.dev summary of it, and `stradaos.com` (home, download, `llms-full.txt`).
- Evidence labels used below:
  - `official`: upstream project material (GitHub repository, releases, issues answered by the maintainer, GitHub Pages site).
  - `web`: third-party article, listing, user issue report, or the unaffiliated `stradaos.com`.
  - `hands-on`: a device test recorded by this project's user or tester. None exists for StradaOS.
  - `unverified`: stated somewhere but not confirmed by a second source.
- Limits of this pass: pages were read through a fetch tool that summarizes content, so wording is paraphrased and a detail may be lost. The source code itself was not read. Release dates on GitHub showed day and month only; the year 2026 is inferred from issue dates. Nothing was installed or run.

## Findings

### Identity, sources, and channels

| Item | Finding | Label | Source |
|---|---|---|---|
| Official repository | `lordnordic-debug/StradaOS`, GPL-3.0, about 566 stars, 83 forks, 540 commits, 30 open issues, 3 PRs on 2026-11-30 | official | https://github.com/lordnordic-debug/StradaOS |
| Official site | GitHub Pages site in Spanish, English, Portuguese, French, Malay. States "made in Colombia" | official | https://lordnordic-debug.github.io/StradaOS/ |
| Name | "Strada" is Italian for road; "OS" stands for Open Source. It is a launcher, not an operating system | official | https://lordnordic-debug.github.io/StradaOS/ |
| Origin | Started as "Picanto Launcher" prototype (1.0 to 1.9), renamed StradaOS at 2.1, first public open-source release 2.8.0 | official | https://raw.githubusercontent.com/lordnordic-debug/StradaOS/main/CHANGELOG.md |
| Latest version | 2.42.0, dated 30 Nov. Six pages of releases, roughly 55 releases since about 5 Nov | official | https://github.com/lordnordic-debug/StradaOS/releases |
| Package name | `com.stradaos.launcher` (from an ADB command given by the maintainer) | official | https://github.com/lordnordic-debug/StradaOS/issues/2 |
| Distribution | APK from GitHub Releases or the GitHub Pages site; Obtainium badge. No Google Play listing found | official | https://github.com/lordnordic-debug/StradaOS |
| F-Droid | Submitted and closed under F-Droid's three-month development rule; resubmission possible from 2027-02-04. Obtainium directory also deferred. IzzyOnDroid "on my list" | official | https://github.com/lordnordic-debug/StradaOS/issues/20 |
| Funding | Ko-fi (`ko-fi.com/stradaos`) and GitHub Sponsors. Donations unlock cosmetic themes only | official | https://lordnordic-debug.github.io/StradaOS/ |
| Community | GitHub Issues only. No Discord, Telegram, Reddit, XDA forum, or 4PDA thread found | official / no source found | https://github.com/lordnordic-debug/StradaOS/issues |
| Popularity claim | Release 2.24.0 mentions about 9,000 downloads and 356 stars at that time | official (self-reported) | https://github.com/lordnordic-debug/StradaOS/releases?page=3 |
| Press | XDA Developers article by Dhruv Bhutani, 2026-11-29, tested on an unnamed Blaupunkt Android head unit; links the upstream repo | web | https://www.xda-developers.com/i-replaced-my-cars-clunky-home-screen-with-open-source-dashboard-puts-android-auto-to-shame |
| `stradaos.com` | Claims to be official, "All rights reserved", sells "Pro" for $9.99 (regular $15) via Whop, says free tier is an older build (v2.40.0). Upstream says "stradaos.com is not ours" and that it never charges for the app | web (site) / official (disclaimer) | https://stradaos.com/ , https://stradaos.com/download , https://github.com/lordnordic-debug/StradaOS |

### Platform and technical facts

- Minimum Android 4.1 (API 16); any resolution; landscape and portrait. Tested by the project on Android 4.2 (Autochips AC8227, 1024x600), Android 10, and Android 17. `official` — https://github.com/Jaacern/StradaOS (fork README), https://lordnordic-debug.github.io/StradaOS/
- APK about 1.5 MB (about 1 MB quoted at 2.25.0). No root, no flashing. `official` — https://lordnordic-debug.github.io/StradaOS/
- Language is Java (Trendshift listing); Gradle build. Bundled third-party pieces: a modified mapsforge map reader (LGPL-3.0), Open-Meteo weather, Nayuki QR generator, Material Symbols. `official` / `web` — https://github.com/Jaacern/StradaOS , https://trendshift.io/repositories/344597
- Automated tests across Android 4.1 to 14 and a side-by-side beta package ("StradaOS Prueba") are mentioned in release notes. `official` — https://github.com/lordnordic-debug/StradaOS/releases?page=5
- Wider chipset list (FYT UIS7862 and SC9853i, Topway TS7/TS10/TS18, Rockchip PX5/PX6, Allwinner T3/T8) appears only on `stradaos.com`. `unverified` — https://stradaos.com/llms-full.txt
- No measured performance numbers (startup time, memory, frame rate) were found anywhere. `no source found`

### Home screen and layout

All `official`, from https://github.com/lordnordic-debug/StradaOS/releases (pages 1 to 5) and https://lordnordic-debug.github.io/StradaOS/ unless noted.

- Fixed-card home: live map, media card, vehicle card (user photo with optional background removal, name, year), speedometer, clock and date, weather, greeting, Android Auto and CarPlay buttons, and a bottom or side app bar.
- App bar: 4 to 10 buttons; each button can be assigned any installed app or a built-in function (Radio, Bluetooth, Camera, Music, Navigation, Android Auto, CarPlay) by long-press, and can be renamed or reset (2.10.0, 2.19.0). Bar position bottom, left, or right; normal, compact, side, or hidden modes; icon sizes up to "Extra large" and "Huge" (2.36.0).
- Layout options: media player left or right for left- and right-hand drive (2.15.0, 2.42.0); vehicle card hide; collapsible Android Auto and CarPlay; four free layouts (Classic, Music on left, Wide map, Minimal) (2.24.0).
- Screen shapes: wide 12.3 inch 1920x720-class layout (2.11.0), portrait "Tesla-style" layout (2.21.0), automatic/horizontal/vertical choice (2.22.0). `stradaos.com` also names 1280x480 ultrawide (`web`).
- Full-screen mode that hides the system navigation bar, with edge swipe to reveal (2.21.1).
- Idle screen: after 1 to 30 minutes without touch, a black screen with time, date, and speed; first tap only dismisses it (2.22.0).
- Optional startup welcome with fading logo and spoken greeting by name; off by default (2.38.0).
- Font size S/M/L/XL (2.19.0). Wi-Fi and Bluetooth status icons with tap to toggle and long-press for settings (2.17.0).
- First-run setup wizard: name, car, accent color, photo, units, font size, and a review of which app each button opens (2.0, 2.9.3, 2.13.0, 2.19.0).
- Settings regrouped into Display, Your car, and StradaOS; options that the active theme does not use are dimmed with a reason (2.42.0).
- XDA's first-hand account confirms the card dashboard, the notification-based music card, left/right swap, accent colors, light/dark, and preset buttons. `web` — XDA article above.

### App drawer

`official`, releases pages 2 to 4.

- Hide apps (still launchable and assignable to the bar), search, hidden-apps list (2.13.0).
- Sort A–Z, Z–A, recently used, recently installed, or manual (2.22.0).
- Long-press to uninstall (2.14.0).
- Icon packs in Nova or ADW format for bar and drawer (2.19.0); custom per-app icons with separate light and dark variants, included in backups (2.41.0).

### Media

`official`, releases and issues #2, #5, #79.

- Metadata and controls come from Android's notification listener (MediaSession) on Android 5+. A vendor bridge (`BtBridge.java`) reads the factory Bluetooth music app where no MediaSession exists; supported for Autochips/Clinkway and HCN/Hengchen (2.25.0). NWD/K2501 (Allwinner T5) is not supported yet.
- Bluetooth sends only title, artist, and time; album art appears with Android Auto or local apps. Optional online art lookup (MusicBrainz, iTunes, Deezer), off by default, sends only title and artist and caches locally (2.36.0).
- Swipe on the player to change track; large controls; the play button can start a preferred music app even if nothing has played yet (2.14.0). Optional autoplay of a chosen music app at startup (2.41.0).
- "Player diagnostics" screen shows notification access state and which app publishes which track.
- Video in the center card, swiped in place of the map, with a picker showing thumbnails and folders. While the car moves, video is blurred and asks for confirmation; with no GPS or scanner the car is assumed to be moving (2.35.0).

### Map and navigation

`official`, releases pages 1 to 5 and the GitHub Pages site.

- Live OpenStreetMap with position and heading; offline country maps downloaded in-app with pause, resume, and cancel; load from a `.map` file (2.16.0).
- Map can be dragged, pinch-zoomed, and recentered; rotates to heading; car position center or bottom; speed-based auto zoom with hysteresis (2.12.0, 2.35.0, 2.37.0).
- Optional built-in navigation, off by default: search, alternate routes, voice turn-by-turn with music ducking, ETA, rerouting, waypoints, Home/Work, favorites, avoid tolls or highways, offline routing marked approximate, optional traffic with the user's own TomTom key (2.23.0). By default the map button opens the user's preferred navigation app (Waze, Google Maps).
- Map status is explicit: shows why there is no position ("no GPS signal"), tap to fix, long-press for diagnostics; position 0,0 is ignored and the last good location is reused on cold start (2.11.0, 2.24.1).
- Performance switch to turn the live map off on slow screens while the speedometer keeps running (2.10.1).
- Map dark/light mode independent from the interface (2.41.0).
- XDA describes the map as not a navigation app; this conflicts with the release notes for 2.23.0 and likely reflects navigation being off by default. `web`

### Vehicle, OBD-II, and CAN

`official`, releases pages 1 to 3 and the GitHub Pages site.

- Speedometer: GPS by default; digital, analog, or mixed; optional overlay on the map; display correction by offset or percent that does not affect odometer (2.20.0, 2.21.1). Units km/h or mph, auto by region.
- Maintenance reminders: oil plus custom items (filters, brakes, tires, battery, inspection, insurance), by distance, time, or whichever first; maintenance units independent of speed units (2.12.0, 2.20.0, 2.41.0).
- OBD-II via ELM327, off by default (2.26.0): classic Bluetooth SPP, Wi-Fi, or USB serial (CH340, FTDI, PL2303, CP2102, CDC) (2.31.0). BLE-only adapters are not supported. USB support was added because "many FYT units" cannot see Bluetooth scanners (issue #51).
- OBD panel overlays any theme: coolant, battery voltage, RPM, engine data, live graphs (15 s to 30 min), trouble codes explained offline in 11 to 13 languages with severity and suggested action, clear codes with engine off.
- Spoken alerts for overheating, charging fault, and high RPM, over navigation or music; a serious alert opens the panel automatically. Coolant rapid-rise threshold was moved to 99 °C to cut false alarms (2.34.0).
- Batching up to six PIDs per request on CAN vehicles, self-reported about 5 readings per second instead of 1.4, with automatic fallback for adapters that stall (2.34.0, 2.35.0). Clone "ELM327 v1.5" adapters still caused a connection loop for one user (issue #77, open).
- OBD speed replaces GPS speed when connected, with fallback to GPS (2.29.0); odometer from OBD feeds maintenance (2.34.0).
- "Simulated car" mode to try the panel without a scanner; built-in scanner buying and connection guide.
- Optional AI explanation of codes with the user's own API key.
- CAN bus: no direct CAN integration found. The only vendor vehicle data is on FYT units: battery voltage without a CAN box, outside temperature with a CAN box, and headlight state for day/night switching, behind a "screen brand" setting (Auto, Generic, FYT) contributed by a user with an EKIY T7 (2.25.1).
- Steering-wheel keys: no feature found. The sites only state that factory radio, camera, and keys are left untouched. `no source found`
- The OBD scanner was not tested by XDA. `web`

### Themes and appearance

`official`, releases and GitHub Pages site.

- Free themes: Classic (10 accent colors), Aurora, Cobalto. Donation-unlocked themes: Faro, Carbono, Premium Cards, Sport Cockpit (5 USD for one, 8 USD for two). Unlock by code tied to a screen ID, or an offline license file over USB.
- Every theme has dark and light versions. Automatic mode by schedule, offline sunrise/sunset from GPS, system setting, screen brightness, or FYT headlight state, with an optional 1 to 5 second switch delay.
- Themes change layout, not only colors (for example Sport Cockpit's round map and pill dashboard).

### System, safety, and recovery

`official`, releases pages 1, 4, 5 and issue #9.

- Default-launcher helper: one-tap "pin now" prompt, status shown in settings, and "open at power-on" for Android 4 to 9 units that always boot to the factory menu (2.10.1).
- Open a chosen app at power-on (for example the radio), then return to home (2.21.0).
- "Leave StradaOS": open factory launcher, disable StradaOS, or uninstall (2.14.0), added after a soft-brick report.
- On Android 10+, the Settings button opens the manufacturer's settings app, because opening hidden Android settings left apps and the reverse camera black on one Android 14 unit until reboot (2.9.8).
- Crash and freeze log (freezes over 8 seconds) viewable in About and written to a diagnostics folder; exportable diagnostics zip; export of factory Bluetooth apps without ADB for vendor support work (2.9.7, 2.38.0).
- Guard against an endless window-resize loop caused by system bars (2.9.7).
- Backup and restore of settings, maintenance, mileage, and vehicle photo to internal storage or USB, with optional auto-backup (2.21.0).
- In-app update notice with changelog and a QR code for units that cannot download; updates verified against the official repository and the installed signature (2.12.0).
- In-app compatibility table showing which features work on which Android version or brand (2.9.2).
- 13 languages, with an automated check for untranslated strings (2.32.0, 2.36.0).
- Privacy: no accounts, ads, or analytics; location stays on the device.

### What users ask for (open issues on 2026-11-30)

`web` (user requests), from https://github.com/lordnordic-debug/StradaOS/issues

- Handle phone calls inside the launcher (#97).
- Speed-limit and traffic-sign display (#93, #96); road name next to the navigation arrow (#85).
- Replace the map card with a widget or another live app (#33, 8 comments, open since 15 Nov). The maintainer says a widget option is planned and that embedding a full app such as Waze in a card is not possible. Follow-up request: prayer-time widgets.
- Icon packs (#94), volume slider customization (#25), 3D map (#62), Google Maps live in the card (#92).
- Full-screen map with all cards layered above it, larger text, symmetrical alignment (#84).
- Factory Bluetooth metadata and controls on NWD/K2501 units (#79).
- Automatic maintenance sync from OBD without internet (#52).

## Feature ideas that matter to users

Each idea is backed by something StradaOS shipped or by a request from its users. Priority is for the analyst.

1. **Recovery path out of the launcher.** A visible "return to factory launcher / disable" action. Why: a user soft-bricked a unit after forcing the launcher from factory mode (issue #9); on closed head units there is often no ADB.
2. **Default-launcher and boot helper.** Detect that the launcher is not the home app, offer a one-tap fix, and handle units that always boot to the factory menu. Why: the most common first-run failure on these units (2.10.1, FAQ).
3. **Assignable dock with built-in functions.** Long-press any dock button to assign an app or a function (Radio, Bluetooth, Camera, Navigation). Why: factory apps differ per vendor; users must keep one-tap access to them.
4. **Media card built on MediaSession, with vendor adapters for factory Bluetooth and radio apps.** Why: the largest single source of bug reports (#2, #5 with 17 comments, #72, #78, #79). Standard APIs do not cover factory Bluetooth players on Autochips, HCN, or NWD units. This maps directly to the planned hardware-adapter plugin type.
5. **Diagnostics the user can read and export.** Player diagnostics, map/GPS diagnostics, crash and freeze log, export to USB. Why: the maintainer resolves most issues with these, because head units rarely allow ADB.
6. **Performance switch that removes the live map.** Why: the project's own answer to "it is slow" and to a suspected reverse-camera delay on an RK3326 unit (#44). Supports the planned Low/Medium/High level: the live map is a concrete item to gate.
7. **Day/night switching from several signals.** Schedule, offline sunrise/sunset, system, brightness, and headlight state where a vendor exposes it, with a short debounce delay. Why: requested repeatedly (#33, #36, #58, #86).
8. **Layouts for left- and right-hand drive, wide, and portrait screens.** Why: requested and shipped within days (#17, 2.11.0, 2.42.0); XDA highlighted the left/right swap.
9. **OBD as an optional, off-by-default module with a simulated mode.** Classic Bluetooth, Wi-Fi, and USB serial ELM327; spoken alerts; offline code dictionary; OBD speed feeding the speedometer; fallback for clone adapters. Why: the fastest-growing feature area in StradaOS and already contributed by an outside developer, which shows the value of a plugin boundary.
10. **Maintenance reminders tied to distance from GPS or OBD.** Why: shipped early (2.12.0), extended many times, and praised in requests (#52).
11. **Idle screen with clock and speed.** Why: requested twice (#27, #28) and shipped.
12. **Backup and restore to USB.** Why: head units get factory-reset or replaced; users lose setup otherwise.
13. **App drawer basics: hide, sort, search, icon packs.** Why: requested (#6, #27, #94) and shipped.
14. **Widget slot in place of a fixed card.** Why: an open request for three weeks (#33) that StradaOS has not delivered. A real widget host is a point where a new launcher can do better.
15. **Offline-first behavior.** Cached weather, offline maps, offline sunrise calculation, QR-code update path. Why: head units often have no data connection except a phone hotspot (#46).
16. **Driving-safety gate on video.** Blur and confirm while moving; assume moving when speed is unknown. Why: a safe default worth copying if video is ever in scope.

## Pain points

- **Media metadata and control gaps on vendor units.** Factory Bluetooth apps bypass MediaSession; notification-access settings are hidden on some units and need ADB (#2, #5, #79). `official` / `web`
- **Bluetooth audio routing.** Audio stops when the factory Bluetooth app is closed with Back; the launcher briefly opens the factory app to route audio; auto-return did not work for at least one user (#47). Five releases in a row (2.9.0 to 2.9.6) reworked this. `official`
- **Launcher replacement can break units.** Setting the launcher through factory mode on Android 10+ can stop other apps from opening (#9). Opening hidden Android settings blacked out apps and the reverse camera on one Android 14 unit (2.9.8). `official`
- **Reverse camera delay or blank on a weak unit.** Reported after updates on an RK3326, Android 8.1 unit; cause unconfirmed; maintainer suspects load from the live map (#44, open). `web`
- **OBD adapter variance.** Clone ELM327 v1.5 adapters stall on batched requests; some FYT units cannot see Bluetooth scanners (#51, #77). `official` / `web`
- **Old Android TLS.** Map servers reject Android 4.x connections; update checks returned stale results (2.9.2, 2.11.1). `official`
- **Text and icons too small** even at the largest setting (#74, #84). `web`
- **Translation leaks.** Changelogs and diagnostics appeared in Spanish with English selected (#11, #71). `web`
- **Polling waste.** A 2-second retry against a vendor service that did not exist on other units cost CPU until fixed (#30, 2.21.2). `official`
- **Low memory.** A missing app icon crashed the app list on low-memory units until 2.31.0. `official`
- **Impersonation.** A look-alike domain sells the free app; the project had to add an in-app warning (2.41.0). `official`

## Risks

- **License.** StradaOS is GPL-3.0. Copying its code, layouts, or assets into a launcher with a different license would bind that launcher to GPL-3.0. Use it for behavior reference only.
- **Source confusion.** `stradaos.com` ranks as "official" in search results. Its feature and chipset claims must not be recorded as upstream facts.
- **Volatility.** About 55 releases in four weeks and one main maintainer. Features and settings paths change daily; any snapshot ages quickly.
- **Scope creep as a warning.** In four weeks the project grew from a launcher into navigation, OBD, video, AI diagnostics, and seven themes, all in one APK. Its issues show regressions arriving with that pace (#44, #77). This supports keeping such features behind a plugin boundary.
- **No performance evidence.** The "lightweight" reputation rests on APK size and Android 4 support, not on measured startup, memory, or frame data.
- **Vendor adapters depend on reverse engineering.** The maintainer has no vendor API documentation and asks users to export factory apps for study. The same limit applies to any launcher that wants factory Bluetooth, radio, or FYT vehicle data.

## Gaps

- No hands-on test by this project's user or tester. Every UX statement here is from documentation or one press article.
- Source code not read. `BtBridge.java`, the FYT reader, and the OBD engine would show exactly which vendor intents and services are used; this is the most useful follow-up for the hardware-adapter design.
- Release list page 6 (releases before 2.9.2) and most individual issues were not opened.
- No measurements of startup time, memory use, or frame rate on any unit.
- No steering-wheel-key handling and no direct CAN bus integration found; absence is from documentation only, not from code.
- Whether the home screen can host standard Android AppWidgets: no source found; issue #33 suggests it cannot yet.
- No independent user reviews outside GitHub Issues (no Reddit, XDA forum, 4PDA, or store reviews found).
- Who operates `stradaos.com` and whether its APK matches upstream: not investigated and not needed; avoid the site.
- Project documents that still say StradaOS has no source (`PLAN.md` open question 3, `docs/specs/competitor-research.md`, the note in `docs/specs/feature-catalog.md`) are now out of date. This pass did not edit them.

## Verified behaviors and open questions

Verified from upstream documentation (`official`), not hands-on:

- StradaOS is a GPL-3.0 Java launcher for Android 4.1+, about 1.5 MB, distributed as an APK from GitHub.
- Home is a set of fixed cards (map, media, vehicle, speed, weather) with an assignable app bar and several layouts including portrait and wide.
- Media uses the notification listener plus vendor bridges for Autochips/Clinkway and HCN.
- OBD-II is an optional ELM327 module over Bluetooth SPP, Wi-Fi, or USB serial, with spoken alerts and offline code text.
- Vehicle data beyond OBD exists only for FYT units (voltage, outside temperature with CAN box, headlights).
- Recovery, diagnostics export, backup to USB, and a live-map performance switch are built in.

Open questions:

1. How does it feel and perform on a real weak unit (startup, scroll, map load)? Needs a hands-on install.
2. Which exact vendor intents and services do its Bluetooth and FYT bridges use? Needs a source read.
3. Does it handle steering-wheel keys at all? No source found.
4. Will the planned "widget in place of the map" be an AppWidget host or something custom?

Next owner: analyst — fold the sourced behaviors and pain points into the feature catalog and update the stale "no source" notes.
