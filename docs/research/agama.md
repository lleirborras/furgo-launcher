# Research: AGAMA Car Launcher (altergames.carlauncher)

Date: 2026-11-30. Researcher pass, web only. No app was installed or tested.

## Question

What does AGAMA Car Launcher offer (features, home screen and widget system, theming, settings, free versus paid, update history), and what do real users praise and complain about? What makes it good, and what is missing or broken?

## Method

Web search and page fetches on 2026-11-30. Queries were generic (app name, package id, vendor name, forum names). Sources opened and read:

- Vendor site and manual: altercars.ru home page, English manual, Russian manual.
- Store listings: RuStore (listing, reviews, version history), Cafebazaar, Trashbox, APKPure, Malavida, a Belarusian APK mirror (prosmart.by).
- Listing aggregators: AppGoblin, chrome-stats.
- Blogs and comparisons: GoogleWatchBlog (2024, 2025), bestappsforandroid (two pages), eonon blog, respawn.media, eathealthy365, grand-screen, appviewable, coupebmw.ru.
- Owner posts: two DRIVE2 posts.

Evidence labels used:

- `official`: vendor site, vendor manual, or vendor-written store text and changelog. Official means "the vendor says so", not "confirmed to work".
- `web`: blog, aggregator, third-party listing, or a user post that was opened and read.
- `web (snippet)`: seen only in a search-result summary; the page itself was not opened. Treat as unverified.
- `unverified`: a claim with no reliable source behind it.
- `hands-on`: reserved for tests by the user or tester. None exist in this pass.

Sources that exist but could not be read (HTTP 403, truncated page, or fetch refused):

- Google Play listing for the launcher: the fetch returned only the page title (156 characters). The Play description, in-app price, data safety card, and Play reviews were therefore not read first-hand.
- Google Play listing for CRAB Car Scanner: same result.
- 4PDA thread `https://4pda.to/forum/index.php?showtopic=835814` (over 10,000 posts by the page offset): 403.
- XDA threads `https://xdaforums.com/t/agama-car-launcher.4036565/` and `https://xdaforums.com/t/agama-car-launcher-problem.4512855/`: 403.
- Poweramp forum topic `https://forum.powerampapp.com/topic/23691-agama-poweramp-integration-play-music-on-startup/`: 403.
- Vendor product pages `altercars.ru/agama/`, `/crab/`, `/manta/`: 403.
- Exodus Privacy report: the fetch returned unrelated garbled content; not usable.
- mbworld.org thread, appbrain, aptoide, tokenpedia: 403.
- web.archive.org copies: fetch refused by the tool.

Reddit: no thread about AGAMA was found. That is a true "no source found", not a blocked source.

## Findings

### 1. Product identity and scale

- AGAMA is a home-screen replacement for Android head units, also usable on phones and tablets in a car. Vendor: altercars.ru, a small Russian developer that also publishes CRAB (OBD) and MANTA (TPMS). `official` — https://altercars.ru , https://altercars.ru/agama/instructions/en.html
- First released 2017-07-27; about 5.8 million installs; 4.5 to 4.56 from about 47,000 ratings on Google Play. Monetization is 100% in-app purchase, no ads. `web` — https://appgoblin.info/apps/altergames.carlauncher , https://chrome-stats.com/d/altergames.carlauncher
- Current version 6.1.3, published 2026-11-13 to 2026-11-15 depending on the store. Download size 11.7 to 15.7 MB depending on the store. `web` — https://www.rustore.ru/catalog/app/altergames.carlauncher , https://cafebazaar.ir/app/altergames.carlauncher?l=en , https://malavida.com/en/soft/car-launcher-agama/android
- Trackers: Firebase Analytics and Google developer tooling per AppGoblin. `web`. An Exodus report listing 2 trackers (Crashlytics, Firebase Analytics) and 15 permissions was seen only in a search summary. `web (snippet)`
- Permissions listed by chrome-stats (list may be incomplete): fine, coarse, and background location; QUERY_ALL_PACKAGES; REQUEST_DELETE_PACKAGES; SYSTEM_ALERT_WINDOW; WRITE_SETTINGS; read and write external storage; Bluetooth. `web` — https://chrome-stats.com/d/altergames.carlauncher

### 2. Home screen structure

The vendor manual is version 2.5.1 and is stale: the app is at 6.1.3. The manual is the only detailed behavioral description found, so the structure below is confirmed for the 2.x design and may have changed.

- One main screen built around a central widget area, flanked by shortcut buttons, with a top status bar and a bottom bar. `official` (manual) and `web` (GoogleWatchBlog description of the same layout) — https://altercars.ru/agama/instructions/en.html , https://www.googlewatchblog.de/2025/01/android-auto-alternativer-launcher-bringt-flexibles-design-und-neue-funktionen-auf-smartphones-video/
- Central widget shows one view at a time. Views named by a reviewer: navigation, radio, compass, clock, music, speed, car brand logo. `web` — GoogleWatchBlog URL above.
- Top bar: connection status, time, location-based temperature, volume plus and minus. Bottom bar: voice-assistant button, music controls, settings, brightness. `web` — GoogleWatchBlog URL above.
- Buttons: five configurable buttons plus a sixth fixed APPS button that opens the app list. Swiping a button toward the center opens its submenu. Up to 23 apps can be assigned in total. Long-press a button to set icon, label, and app. `official` — manual section 4.1.
- Store text advertises "24 customizable buttons". This appears to be the same system counted differently (23 assignable plus APPS), but no source states that explicitly. `official` (store text) — https://cafebazaar.ir/app/altergames.carlauncher?l=en
- Some head-unit apps (stock radio, stock player) do not appear in the app list and cannot be assigned; the vendor ships a separate shortcut pack as a workaround. `official` — manual section 4.1.
- Connection information: six status icons exist, exactly two can be shown at once. `official` — manual section 4.3. Version 6.1.2 merged network state into one "Internet" icon showing type (Wi-Fi, 2G to 5G), signal level, and connectivity. `web` (changelog copied on an APK mirror) — https://prosmart.by/android/oformlenie_android/launcher_android/19310-agama-car-launcher-pro-214.html
- Quick button: Google voice search by default (no other assistant can be assigned), or a parking timer counting from GPS speed zero, or a camera shortcut. `official` — manual section 4.5.
- App shortcuts are supported since 5.0.2. `official` (changelog) — https://www.rustore.ru/catalog/app/altergames.carlauncher/versions
- No source describes multiple home pages. One RuStore review asks for "at least two screens". `web` — https://www.rustore.ru/catalog/app/altergames.carlauncher/reviews

### 3. Widgets and data sources

No source read says whether AGAMA can host standard third-party Android AppWidgets. Every widget that sources do describe is a built-in view fed by notification listeners or vendor companion apps.

- Speedometer: GPS-based; OBD speed as an alternative source. `official` (store text) — Cafebazaar URL above. Analog clock and speed widget redesigned in 6.0.3. `official` (changelog).
- Music widget: no built-in player. It reads track info from other players through the Android notification system and sends playback controls. Players that post no media notification (many stock head-unit players) do not work. Tested players named by the vendor: Poweramp, Spotify, Stellio, Yandex Music, AIMP, VLC, MX Player, jetAudio, PCRadio. A separate "Poweramp Direct Integration" option exists. A default player is used only when no player is active. High-resolution covers since 5.0.2. `official` — manual section 4.11; changelog.
- Radio: FM frequency and station switching are shown only if the radio app posts to the notification system. `official` — manual section 4.11.
- Navigation widget: no built-in navigator. It reads turn information from Google Maps, Sygic, Yandex Navigator, and 2GIS through a notification listener. The user enables the widget, long-presses it, picks the navigator, and grants notification access; the widget then shows a connected state. `official` — manual section 4.12. Version 5.1.1 "updated support for all navigators, removed unsupported ones" and added Yango Maps. `official` (changelog).
- Waze does not render in the navigation widget; a Waze button can open it full screen. `web`, and the source states it is not hands-on — https://bestappsforandroid.com/best-car-launcher-apps-for-android/
- Compass widget. `official` (store text).
- Weather: OpenWeatherMap, 5-day forecast in 3-hour steps, refreshed hourly, at launcher start, and on wake. Offline it shows the last cached forecast. Source and refresh rate cannot be changed. Weather can be replaced by a notification counter. A "new weather service" arrived in 5.0.2 (provider not named). `official` — manual section 4.4; changelog.
- OBD widgets: data comes from the companion app CRAB Car Scanner. CRAB is free as a standalone scanner; integration with AGAMA is a separate small one-time payment. When integrated, CRAB runs only a background service that connects to the adapter (Bluetooth or Wi-Fi) and pushes data to the launcher. Parameters named: speed, RPM, coolant temperature, fuel consumption, battery voltage, with user-set limits and alerts. `web` (vendor-written store text republished) — https://www.bluestacks.com/campaign/altergames.carscanner/en . A new OBD widget with current-trip parameters came in 6.0.3. `official` (changelog).
- TPMS widget: data from the companion app MANTA Car TPMS; integration added in 5.0.2 and improved in 5.1.1. `official` (changelog). Supported sensors: no source read.
- Radar-detector integration is named in store text. `official` (store text). An owner reports it working with a Russian speed-camera app. `web` — https://www.drive2.ru/l/685624390951388491/
- Auto widget: the central widget can switch automatically on external events; long-press the AUTO button to edit the rules. The manual does not list the events. `official` — manual section 4.13. Time-based automatic widget switching added in 5.1.1. `official` (changelog).
- Screensaver activated by timer, added in 5.1.1. `official` (changelog). Behavior not documented.

### 4. Theming

- Theme editor with two modes: LIGHT (few color controls, recommended) and EXPERT (color of almost every element). Opened from settings or by long-pressing the brightness icon. `official` — manual section 4.2.
- A 2024 review said there were no theme presets, only the brush-style editor. `web` — https://www.googlewatchblog.de/2024/01/android-auto-alternativer-launcher-agama/ . This is now outdated: presets were added in 5.0.2 and four more in 6.0.3. `official` (changelog).
- Light, dark, and dynamic themes. The dynamic theme derives colors from the current track cover (added 5.0.2, improved 6.0.3). `official` (store text, changelog).
- Day and night themes follow the Android system dark-theme setting since 6.1.2. `web` (changelog copy on APK mirror) — prosmart.by URL above.
- Backgrounds: static or animated. Animated and live backgrounds named in changelogs: Snow (4.3.0), Rain (5.1.1), Neo Wave and Glow (6.0.3). Store text also lists smoke and space effects. `official` (changelog, store text).
- Car brand logo as a central view. `web` — GoogleWatchBlog. One RuStore reviewer reports the logo feature stopped working. `web` — RuStore reviews URL above.

### 5. Settings and system behavior

- Volume: on-screen plus and minus, or a circular swipe that mimics a knob; both can be disabled. The launcher controls Android system volume only. Units whose amplifier is driven by the MCU cannot be controlled. `official` — manual section 4.6. A KeyEvent volume mode through Shizuku or root was added in 6.0.3, which suggests a workaround for such units, but its behavior is not documented. `official` (changelog).
- Brightness: one button cycles day, night, and automatic. Automatic switches at sunrise and sunset computed from GPS coordinates once a day, offline. Day and night levels are set separately. On units where system brightness cannot be changed, a dimming overlay is used that affects only the launcher. `official` — manual section 4.7.
- Launcher sleep mode: triggered by loss of external power or by screen off (selectable). In sleep the launcher drops GPS, stops its music, navigation, and notification services, and stops redrawing. On wake it reconnects and refreshes everything. Recommended for units that hibernate with ignition off. `official` — manual section 4.8.
- Set as home: four documented routes, including an in-app shortcut to the system default-home dialog. `official` — manual section 4.9.
- "Run on top of all windows": for 30 seconds after boot or wake, if another app takes focus the launcher simulates a Home press to come back. Stops on first tap. Works only when AGAMA is the default home. `official` — manual section 4.10.
- Autostart: up to five apps, each with its own delay after launcher start; at least 5 seconds between launches is advised. Started apps come to the front, so the documented way to end on the home screen is to autostart the launcher itself last. `official` — manual section 4.14. An owner uses delayed starts for Bluetooth, a camera-warning app, a navigator, and the launcher, and reports automatic music resume. `web` — DRIVE2 URL above.
- Startup volume: choose a fixed startup volume or restore the last one. Volume-by-speed exists and is reported as unreliable on some units. `web` — DRIVE2 URL above (owner comment thread).
- Settings save feature added in 5.0.2; expanded fullscreen options in 5.0.2. `official` (changelog). Format and scope (export, import, cloud) not documented.
- Notification access is required for three separate services: music, navigation, notification count. Location, write-settings, and storage permissions are requested as needed. `official` — manual section 2.
- Steering-wheel keys: the manual has no section on them. `official` (absence in manual).

### 6. Free versus paid

- 30-day trial with every feature; the only difference is a notice window at start. After the trial a one-time lifetime license is required. No ads, no subscription. `official` — https://altercars.ru , manual sections 2 and 3.
- Two purchase paths. Google Play: tied to the Google account, usable on several devices with that account. Vendor website: login and password sent by email, one license per device, activating a new device deactivates the old one, works without Google services. `official` — manual section 3 (the one-device rule is in the Russian manual).
- Price is reported inconsistently: 1.99 EUR (earlier project note, source not re-read), 2.99 EUR (GoogleWatchBlog 2024 and 2025), USD 8.49 (bestappsforandroid, September 2026, read from the Play listing). The vendor site showed no price ("---") at fetch time. No winner picked; price may differ by region and date. `web`
- CRAB to AGAMA integration is a separate paid unlock. `web` — bluestacks URL above. Whether MANTA integration is also paid: no source read.
- A 4PDA thread header reportedly offers three builds: 6.1.3 TRIAL, 2.0 LIGHT (free), and 1.5 FREE. `web (snippet)`; thread not readable.
- Pirated builds are detected: users of cracked 2.8.x builds report icons replaced by a skull image, a "hello pirate" message, and settings resets. `web` — prosmart.by URL above.

### 7. Update history

From the RuStore version history (vendor-written). `official` — https://www.rustore.ru/catalog/app/altergames.carlauncher/versions

| Version | Date | Changes |
|---|---|---|
| 4.3.0 | 2025-12-24 | Mobile-data icon with signal level; Snow live background; support for newer Yandex Navigator versions |
| 5.0.2 | 2026-02-22 | MANTA TPMS integration; app shortcuts; dynamic theme; new weather service; settings save; more fullscreen options; new theme presets; high-resolution covers; new GPS service; Croatian |
| 5.0.3 | 2026-03-27 | Fixes |
| 5.0.4 | 2026-04-02 | Fixes |
| 5.0.5 | 2026-06-19 | New connection-point icon; fixes |
| 5.1.1 | 2026-09-24 | Android 16 support (minimum Android 6); navigator support refreshed, unsupported ones removed; Yango Maps; better MANTA integration; time-based widget switching; screensaver by timer; Rain live background |
| 6.0.3 | 2026-10-20 | Redesigned analog clock and speed widget; OBD trip widget; theme editor additions; Neo Wave and Glow animated backgrounds; four theme presets; better cover-based dynamic theme; KeyEvent volume mode via Shizuku or root |
| 6.1.2 | 2026-11-09 | Day and night theme follows system dark theme; unified Internet icon (from an APK mirror, `web`) |
| 6.1.3 | 2026-11-15 | Fixes |

The app has been maintained for over nine years and shipped five feature releases in 2026.

Minimum Android version is reported inconsistently: 4.4 (APK mirror), 5.0 (grand-screen, bestappsforandroid), 6.0 (vendor changelog for 5.1.1, Trashbox), 10 (Malavida), 12 (RuStore). The vendor changelog value of Android 6 is the only `official` one; the others are `web`.

### 8. What users praise

- Clean, car-like look that makes a cheap unit feel like a factory interface; easy to use. `web` — review summary at https://chrome-stats.com/d/altergames.carlauncher ; truncated Play review excerpts at https://grand-screen.com/apps/agama-car-launcher/reviews/
- Works out of the box with little setup; an owner chose it over a competitor after 40 minutes of failed setup there, and found the competitor heavier and laggy on the same unit. `web` — DRIVE2 URL above.
- Delayed autostart chain and automatic Bluetooth and music resume after ignition. `web` — DRIVE2 URL above.
- Users who tried other launchers and came back; one commenter reports eight years of use. `web` — grand-screen reviews; DRIVE2 comment.
- Low price for a lifetime license, no ads. `web` — grand-screen review excerpt; AppGoblin.
- "Smooth on cheap head units" is claimed by one comparison page that states it did no hands-on testing. `unverified` — bestappsforandroid URL above.

### 9. What users complain about

- Updates blocked on RuStore: from February to November 2026, most of the 13 RuStore reviews say the store reports "not supported by your device" and refuses to update a paid, working install. One reviewer names a Teyes CC3, which the reviewer calls a flagship unit. RuStore rating is 2.5 from 19 ratings. This is scoped to RuStore; RuStore lists minimum Android 12 while the vendor changelog says Android 6, so a store-side packaging or manifest setting is a plausible cause, but that is a hypothesis. `web` — https://www.rustore.ru/catalog/app/altergames.carlauncher/reviews
- License activation friction: paid but received no login details; payment requested again after reinstall. `web` — Trashbox comments https://trashbox.ru/link/agama-car-launcher-android ; DRIVE2 comment; chrome-stats review summary. One Play reviewer could not log in and purchase on the head unit and bought on a phone instead. `web (snippet)`. The manual offers the website license for units without Google services, so the purchase is possible there but takes a different path.
- Trial notice at startup slows loading until the license is bought. `web` — DRIVE2 URL above.
- Stock apps integrate poorly: stock radio and player missing from the app list; music and radio problems on a budget unit that took time to fix. `official` (manual admits the missing apps) and `web` — grand-screen reviews. On XDA, users report steering-wheel radio and phone keys working only under the stock launcher, and stock apps hidden from third-party launchers on MTCD units. `web (snippet)`
- Steering-wheel track and station skip does not work with one streaming app and its radio. `web` — RuStore reviews.
- Volume control has no effect on MCU-amplifier units (documented limitation); startup volume lowered unexpectedly in one report. `official` — manual 4.6; `web` — DRIVE2 comment.
- Limited layout freedom: cannot remove icons, lock controls, or adjust the clock and music areas; alignment and load-position bugs; requests for a second screen and a refreshed skin. `web` — chrome-stats review summary; RuStore reviews.
- Weather cannot be turned into something else in its corner and goes stale without internet (the manual says it can be swapped for a notification counter, so the option may be hard to find). `web (snippet)` for the complaint; `official` for the option.
- Occasional freezes and slow loading; custom buttons not working; "too restrictive for a paid launcher". `web (snippet)` — Play review excerpts seen only in a search summary.
- No x86 build. `web` — RuStore reviews.
- Request for integration with third-party car-scanner apps, not only the vendor's own. `web` — RuStore reviews.
- Support email unanswered in some reports; another owner says the developer answers quickly on the forum. Mixed. `web` — RuStore reviews; DRIVE2 comment.
- "Heavy graphics on old units" comes from a low-credibility page (a recipe blog). `unverified` — https://eathealthy365.com/a-car-launcher-app-feature-comparison/

### 10. Sources judged unreliable

These were read. Their own claims were not used as a basis for any feature idea; the only exception is the Play review excerpts quoted on grand-screen, which are user text.

- appviewable.com: says core features are free with paid themes and cites App Store ratings; contradicts the vendor.
- coupebmw.ru: lists settings (1 to 5 screens, Android Auto mode, gestures) that appear in no vendor source.
- respawn.media: credits the launcher with automatic rerouting, which is the navigator's job.
- grand-screen.com: states its text is generated from the listing and is not hands-on; only its quoted review excerpts were used.
- eathealthy365.com: recipe blog with no test details.

## Feature ideas that matter to users

Each idea is tied to a finding above. No priority is assigned here.

1. **Delayed autostart chain with a defined end state.** Per-app start delays after boot, plus a guaranteed return to home at the end. Why: it is the most concretely praised AGAMA behavior (Bluetooth, navigator, camera-warning app, music all up without touching the screen). AGAMA's own design needs a workaround (autostart the launcher last), which is a chance to do it more cleanly. Evidence: manual 4.14 `official`; DRIVE2 `web`.
2. **Launcher sleep and wake handling for ignition cycles.** Stop location, listeners, and redraws when power drops or the screen goes off; refresh everything on wake; hold the foreground for a short window after boot. Why: head units hibernate rather than reboot, and stock apps grab focus at wake. Evidence: manual 4.8 and 4.10 `official`; DRIVE2 comment about the stock Bluetooth app opening first `web`.
3. **Music widget driven by media notifications and sessions, with an honest fallback.** Works with any player that publishes media state; shows a clear "this player is not supported" state instead of an empty widget. Why: this is how AGAMA covers many players without a built-in one, and the failure case (stock players) is a top complaint. Evidence: manual 4.11 `official`; grand-screen review excerpt `web`.
4. **Navigation widget fed by the navigator's notification, with an explicit connected state.** Why: turn info on home without embedding a map; AGAMA's one-time setup with a visible "connected" label is simple to understand. Navigators that expose nothing (Waze) need a plain launch tile. Evidence: manual 4.12 `official`; Waze note `web`.
5. **Event-driven central widget.** One glanceable center area that switches by event or time (for example to navigation when guidance starts), with user-editable rules. Why: keeps one screen useful without manual switching. Evidence: manual 4.13, changelog 5.1.1 `official`. The rule set itself is undocumented.
6. **Day and night handling with three sources.** Sunrise and sunset from GPS (offline), system dark theme, or manual; separate day and night brightness; an overlay fallback where system brightness cannot be written. Why: units differ in what they allow; AGAMA documents the fallback. Evidence: manual 4.7 `official`; changelog 6.1.2 `web`.
7. **Volume path that works on MCU-amplifier units.** AGAMA admits system-volume control fails on many head units. In late 2026 it added a key-event volume mode needing Shizuku or root; whether that mode targets these units is not stated. Why: a volume control that does nothing is worse than none; this is a hardware-adapter question. Evidence: manual 4.6, changelog 6.0.3 `official`.
8. **Stock app discovery.** Find and launch the unit's hidden radio, Bluetooth phone, and player components that do not appear in the normal app list. Why: AGAMA needs a separate shortcut pack for this, and XDA users report stock apps vanishing under third-party launchers. Evidence: manual 4.1 `official`; XDA `web (snippet)`.
9. **Steering-wheel key behavior that survives a launcher change.** Why: users report keys for radio, phone, and track skip working only under the stock launcher or failing with specific apps; AGAMA's manual has no section on it. Evidence: RuStore review `web`; XDA `web (snippet)`.
10. **Theme presets first, fine color editing second.** Simple mode with a few controls and presets, expert mode behind it; optional cover-derived accent. Why: AGAMA started with only an editor, was criticized for it, and added presets and a dynamic theme later. Evidence: manual 4.2, changelogs 5.0.2 and 6.0.3 `official`; GoogleWatchBlog `web`.
11. **Vehicle data from separate provider apps.** AGAMA keeps OBD and TPMS in companion apps that run a background service and push data to launcher widgets. Why: it is one shipped example of an OBD and TPMS companion-app pattern, and a user explicitly asks for third-party scanner support, which AGAMA's pairing with its own apps does not give. No AGAMA source mentions CAN bus. Evidence: CRAB store text `web`; changelog `official`; RuStore request `web`.
12. **Offline-safe weather with a visible age, and a replaceable slot.** Why: head units are often offline; stale weather is a named complaint. Evidence: manual 4.4 `official`; Play review excerpt `web (snippet)`.
13. **Settings backup and restore.** Why: AGAMA added "settings saving" in 2026 after years without it; users of reinstalled or replaced units lose their layout otherwise. Evidence: changelog 5.0.2 `official`. Scope of AGAMA's feature is unknown.
14. **Licensing that works without Google services and survives reinstall.** Why: the largest non-functional complaint cluster is about activation, lost credentials, and re-payment prompts, and head units often lack Play services. Evidence: Trashbox, DRIVE2, chrome-stats summary `web`; manual 3 `official`.
15. **More layout freedom than one fixed screen.** Remove or lock elements, resize clock and music areas, optional second page. Why: these are repeated requests against AGAMA's fixed layout. Evidence: chrome-stats review summary, RuStore reviews `web`.
16. **Small utilities on a quick button: parking timer and camera shortcut.** Why: cheap, concrete, and already valued enough for the vendor to document. Evidence: manual 4.5 `official`.

## Pain points

- Paid installs that a store refuses to update ("device not supported"), scoped to RuStore. `web`
- License activation: missing credentials email, website-only purchase path on units without Google services, re-payment prompts after reinstall, one-device limit on website licenses. `web`, `official`
- Trial notice delays startup. `web`
- Stock radio, phone, and player apps hidden or uncontrollable; steering-wheel keys not carried over. `official`, `web`, `web (snippet)`
- Volume control ineffective on MCU-amplifier units. `official`
- Fixed single-screen layout; limited element removal and resizing; alignment bugs. `web`
- Waze cannot feed the navigation widget. `web`
- Weather stale when offline and not configurable. `official`, `web (snippet)`
- Voice button fixed to Google voice search. `official`
- No x86 build. `web`
- Only the vendor's own OBD and TPMS apps integrate. `web`
- Manual is several major versions behind the app, so newer features are undocumented. `official`

## Risks

- **Notification-listener dependence.** The music and navigation widgets rely on other apps' notifications. Navigator notification formats change; the vendor had to refresh and drop navigators in 5.1.1. Any similar design carries ongoing maintenance and breaks silently.
- **Permission footprint.** Background location, QUERY_ALL_PACKAGES, overlay, write-settings, and notification access are all used by AGAMA. These draw store-policy scrutiny and user distrust; each needs a clear reason shown to the user.
- **Simulated Home presses and focus grabbing** at boot can fight with vendor apps and may differ by firmware. AGAMA limits the behavior to 30 seconds or the first tap; the vendor does not say why.
- **Vendor firmware variance.** Brightness, volume, stock app visibility, and sleep behavior differ per unit. AGAMA handles this with fallbacks and manual settings; none of it is verified per chipset here.
- **Store update failures are costly.** On RuStore, paying users who could not update left low ratings for months. The cause is not established; a store-side minimum-version or device filter is a hypothesis only.
- **Evidence quality.** The Play listing, 4PDA, and XDA could not be read. Most complaint evidence comes from a small RuStore sample, two owner posts, and aggregator summaries. Frequency of any complaint across the 47,000 Play ratings is unknown.
- **Stale documentation.** Structure and settings described from manual 2.5.1 may not match 6.1.3.

## Gaps

- Google Play listing not read: official description, in-app price, data safety card, and Play reviews with developer replies.
- 4PDA thread (largest user discussion) and both XDA threads not read; the TRIAL, LIGHT, and FREE build differences are unconfirmed.
- Behavior of 5.x and 6.x features is undocumented: auto-widget rule list, screensaver, time-based switching, dynamic theme, settings save format, fullscreen options, Shizuku volume mode, OBD trip widget contents.
- Whether AGAMA hosts standard Android AppWidgets: no source found.
- Whether more than one home page exists in 6.x: no source found.
- Steering-wheel key handling: no vendor documentation found.
- CRAB and MANTA details: supported adapters and sensors, parameter list, the launcher-to-companion data interface, and MANTA pricing.
- Current price per region.
- Performance on weak hardware: no measurement found anywhere; only opinion.
- Rear camera, split screen, and driving-lock behavior: no source found.
- Reddit: no source found.
- The AGAMA entry in `docs/specs/competitor-research.md` is older and thinner than this file (for example it lacks the manual-derived behavior and the 2026 changelog); it was not edited in this pass.
- No hands-on test exists. Every behavior above needs a device check before it is treated as fact.

## Verified behaviors (vendor-documented, not device-tested)

Items marked (manual) come from manual 2.5.1 and may not match app 6.1.3.

- Main screen with a central switchable widget, five configurable buttons with submenus, and a fixed app-list button (manual). Whether 6.x has more than one page is an open question.
- Music and navigation widgets fed by notification listeners; no built-in player or navigator (manual).
- Delayed autostart of up to five apps (manual).
- Launcher sleep mode on power loss or screen off (manual).
- Day, night, and automatic brightness with GPS sunrise and sunset and an overlay fallback (manual).
- Theme editor with simple and expert modes (manual); presets, dynamic theme, and animated backgrounds added in 2026 (changelog).
- OBD and TPMS through companion apps (store text, changelog).
- 30-day full trial, then a one-time lifetime license (manual, vendor site); no ads (aggregator, `web`).
- Active releases through November 2026 (changelog).

## Open questions

1. What do the Play listing and Play reviews say first-hand (price, data safety, top complaints by volume)?
2. What do the 4PDA and XDA threads report about specific head-unit families (MTCD, FYT, UIS7862), steering-wheel keys, and stock app access?
3. How do the 6.x features actually behave on a device, and does the 2.5.1 layout description still hold?
4. How does the companion-app data link work (broadcast, bound service, content provider)?
5. How does AGAMA perform on a 1 to 2 GB RAM unit?

Next owner: analyst — turn the labelled findings and feature ideas into catalog rows; items marked `web (snippet)` or listed under Gaps need a hands-on check or a readable source first.
