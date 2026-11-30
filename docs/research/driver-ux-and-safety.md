# Research: driver UX and safety guidance

Research pass: 2026-11-30. Owner: researcher. Feeds: analyst (requirements), designer (tokens, touch and glance rules), tester (checklists).

Evidence labels used in this file:

- `official`: regulator, platform, or vendor documentation read in this pass.
- `web`: press, blog, or forum claim, or a research report published outside a regulator or platform.
- `hands-on`: a device test recorded by the user or tester. None exists for this topic yet.
- `unverified`: no source was read in this pass; do not treat as fact.
- `derived`: arithmetic or reasoning by the researcher from a labelled source. Each derived item names its source.

## 1. Question

Which published driver-distraction and in-car UX rules can be turned into numeric checks for a home-screen launcher on aftermarket Android head units, and which of those rules can the launcher enforce on itself, on hosted widgets and plugins, and on third-party apps?

## 2. Method

- Read the final NHTSA Phase 1 guideline text and the proposed Phase 2 text in the Federal Register.
- Read Google's Design for Driving pages (visual principles, interaction principles, sizing, colour, notifications, task flows), the Android Automotive OS (AAOS) driver-distraction pages on source.android.com, the `CarUxRestrictions` API reference, the AAOS notifications guide, the parked-apps guide, and the car app quality checklist.
- Read Apple's CarPlay Human Interface Guidelines page.
- Read WCAG 2.1 for contrast and target-size baselines.
- Read one simulator study (TRL PPR948), one press test (Vi Bilagare 2022), and the Euro NCAP release on physical controls.
- Read the `NotificationListenerService` reference to establish what a normal app can do with other apps' notifications.
- Limits of this pass: the shared web-search budget ran out part-way through. ISO 15008, the JAMA guideline, the European Statement of Principles, the Alliance (AAM) guideline text, the AAA Foundation studies, and the CarPlay App Programming Guide were not read. They are listed in Gaps and nothing about them is asserted from memory.

## 3. Findings

### 3.1 NHTSA Phase 1 (2013): visual-manual guidelines for in-vehicle devices

Source: Federal Register 78 FR 24817, 26 April 2013, https://www.govinfo.gov/content/pkg/FR-2013-04-26/html/2013-09883.htm. All items `official`.

Status and scope:

- Voluntary and non-binding. Not a regulation and not codified.
- Covers original-equipment devices in light vehicles (GVWR up to 10,000 lb). Aftermarket and portable devices were deferred to Phase 2; voice interfaces to Phase 3.

Task acceptance criteria (a task that fails should be locked out while driving):

- Eye-glance test, 24 participants in a driving simulator. At least 21 of 24 must meet all three:
  - no more than 15% of glances away from the road exceed 2.0 s;
  - mean glance duration is 2.0 s or less;
  - total eyes-off-road time for the task is 12.0 s or less.
- Occlusion test alternative: 1.5 s viewing and 1.5 s occluded, repeated. Mean total shutter-open time must be 12.0 s or less for at least 21 of 24 participants, each performing the task five times.
- A task with errors in more than 50% of trials is "unreasonably difficult" and should be locked out.

Per se lock-outs while driving (independent of the glance test):

- Video not related to driving. Exceptions: rear-view camera during reversing, and two-dimensional navigation maps.
- Static images not related to driving. Exception: an image that helps a selection and disappears when the task ends.
- Automatically scrolling text.
- Text for reading from books, periodicals, web pages, social media, text advertising, and text messages.
- Manual text entry for messaging, other communication, or internet browsing. Dialling a phone number is not counted as text entry.
- The 30-character limit from the 2012 proposal was removed from the final text. The final text sets no fixed character count; the amount of other text allowed is whatever passes the acceptance test.

Definition of driving:

- The vehicle is "driving" whenever propulsion is on, unless the transmission is in Park.
- For vehicles without a Park position (manual gearbox): not driving only when the parking brake is set, the transmission is in neutral (sensed or inferred), and speed is under 5 mph (8 km/h).

Other recommendations:

- Response time: the device should respond within 0.25 s of an input. If a response takes more than 2.0 s, show a clear "working" indication.
- Single-handed operation: no task may need both hands; one hand must be able to stay on the wheel.
- Interruptibility: the device must not discard partial input, and the driver must be able to resume where they left off. A time-out back to a default state is acceptable only if the state can be restored with one input or no more than four presses of one button.
- Sound: the driver must be able to reduce device sound to fully muted.
- Disablement: non-safety information displays need an off or dim option.
- Display position: maximum downward viewing angle of 30 degrees (2D method) from the driver's eye point for eye heights up to 1700 mm.

### 3.2 NHTSA Phase 2 (2016 proposal): portable and aftermarket devices

Source: Federal Register 81 FR 87656, 5 December 2016, https://www.govinfo.gov/content/pkg/FR-2016-12-05/html/2016-29051.htm. All items `official` (as a proposal).

- Status: proposed, voluntary. Comments closed 3 February 2017. No final notice or withdrawal was found in this pass, so its final status is `unverified`.
- Aftermarket devices are in scope. The text names a non-OE in-dash audio/video or navigation head unit as the example.
- Installed aftermarket devices should meet the same Phase 1 criteria as OE devices: the 2 s / 12 s glance limits and the per se lock-outs. The pairing recommendations do not apply to them.
- "Driver Mode" for portable devices locks out: functions not meant for driving, manual text entry, video, images, automatically scrolling text, and text to be read.
- The proposal does not prescribe how an aftermarket device learns that the vehicle is driving. It notes that GPS or vehicle-supplied data can be used.
- Automatic activation of the restricted mode is the preferred option; driver-activated mode is described as a temporary fallback.

### 3.3 Google Design for Driving (Android Auto and AAOS)

All items `official`.

Visual rules. Source: https://developers.google.com/cars/design/design-foundations/visual-principles and https://developers.google.com/cars/design/automotive-os/design-system/sizing

- Touch targets: minimum 76 x 76 dp. Targets must not overlap. Allow at least 23 dp between targets where possible. Elements sit centred in the target.
- Text size: primary text 32 dp; secondary text 24 dp.
- Text length: no more than 120 characters per text item in Roman alphabets (31 for Japanese).
- Contrast: at least 4.5:1 for icons, text, and informational images.
- Night: content shown at night must be negative polarity (light on dark). Day may be either.
- Icon sizes: primary 44 dp, secondary 36 dp, tertiary 24 dp.
- Features not available while driving should be visibly different (dimmed) or hidden; the page gives a hidden search box as the example.

AOSP Car UI conformance appendix. Source: https://source.android.com/docs/automotive/hmi/car_ui/appendix_b

- Touch targets MUST be at least 76 dp wide. List rows and the app bar on settings screens MUST be at least 76 dp tall.
- Text against background MUST be at least 4.5:1. Button colour against background MUST be at least 3:1.

Colour and night theme. Source: https://developers.google.com/cars/design/android-auto/design-system/color

- Black background in both day and night themes. White text at 96% opacity at night; 88%, 72%, and 56% opacity steps for hierarchy.
- One accent colour, used sparingly. Additional colours muted.
- Reserve full contrast for primary information.

Interaction rules. Source: https://developers.google.com/cars/design/design-foundations/interaction-principles

- Content should be readable within 2 seconds.
- System response to input should not exceed 0.25 s. If loading takes more than 2 s, show a spinner or similar.
- No operation should need both hands off the wheel; gestures should need one hand only.
- Avoid moving visual content unrelated to driving, including auto-scrolling text. Use animation only when it helps the driver understand the situation.
- Interaction sequences should be interruptible and resumable; the driver controls the pace.
- Speech interaction should allow hands-free speaking and listening. Multi-step voice dialogues need care.
- Driving-related audio has priority; media ducks under navigation prompts. The user must always be able to mute.

Task length. Source: https://developer.android.com/design/ui/cars/guides/ux-requirements/overview and https://developer.android.com/design/ui/cars/guides/ux-requirements/plan-task-flows

- MUST: task flows of 5 steps or fewer, counting the first and last screens. Without the "adaptive task limits" feature, a sixth step crashes the app.
- SHOULD: 2 to 3 steps. Offer shortcuts back when a flow exceeds 3 screens.
- SHOULD: when a screen auto-advances, keep its content visible for at least 8 seconds first.
- Content updates while driving are throttled; step limits do not apply when parked.
- Map text should be 24 dp or larger; images, icons, and markers 36 x 36 dp or larger.

Car app quality checklist. Source: https://developer.android.com/docs/quality-guidelines/car-app-quality

- SA-1: no animated elements such as animated graphics or video (exception: map canvas animation relevant to driving).
- ST-1: no automatically scrolling text.
- IU-1: no images, except one static background image for context such as album art, list icons, and images that help a driving decision.
- AD-1 and NA-1: no text advertising beyond the advertiser or product name; no advertising through notifications.
- IN-1: notifications only when relevant to the driver (a new message is acceptable; a new album release is not).
- MA-1: media must not autoplay at start-up without a user action.
- DR-1: buttons respond within 2 seconds. DR-2 and DR-3: launch and content load within 10 seconds.
- DD-2 and DD-3: video, game, and browser apps must not be launchable or visible while driving, and their audio must stop.
- Parked-app tier (video, games, browsers): UX-1 touch targets at least 64 dp; UX-2 targets at least 24 dp apart and 24 dp from screen edges; UX-3 font sizes at least 24 sp.

### 3.4 AAOS enforcement model (how a real car platform blocks apps)

All items `official`. Sources: https://source.android.com/docs/automotive/driver_distraction/car_uxr, https://source.android.com/docs/automotive/driver_distraction/consume, https://source.android.com/docs/automotive/driver_distraction/guidelines, https://developer.android.com/reference/android/car/drivingstate/CarUxRestrictions, https://developer.android.com/training/cars/parked/automotive-os

- Three driving states: Parked (gear in Park), Idling (gear not in Park, speed zero), Moving (gear not in Park, speed not zero). Inputs are the vehicle speed, gear selection, and parking brake properties from the vehicle HAL.
- Example mapping: Parked has no restrictions; Idling blocks video and setup screens; Moving applies every restriction.
- Restriction flags: no dialpad, no list filtering by typing, limited string length, no keyboard, no video (defined as no animated frames faster than 1 fps), limited content (item count and depth), no setup, no text messages, no voice transcription on screen.
- The numeric limits for string length, cumulative item count, and content depth are set by the car maker. The docs give no default values. The only number shown is an illustrative 60 cumulative items.
- An activity may stay in the foreground while restricted only if its manifest carries `distractionOptimized=true`. Otherwise the system covers it with a blocking screen and the activity is paused.
- The platform cannot check whether a tagged activity really follows the guidelines. Google states that adherence is enforced by Play Store review, not by the system.
- Fail-open behaviour: until the first driving-state value arrives (for example at boot), restrictions are not enforced and the system behaves as parked.
- Apps are told to read the restriction state, not raw speed or gear.
- Gesture navigation is not supported on AAOS; the system may or may not show a back button, and apps must be navigable without one.
- Whether aftermarket (non-AAOS) Android head units include the car service or `CarUxRestrictionsManager` at all: no source found. `unverified`.

### 3.5 Notifications while driving

All items `official`. Sources: https://developer.android.com/training/cars/notifications and https://developers.google.com/cars/design/android-auto/product-experience/system-ui/notifications

- A heads-up notification should be used only when the information is drive-critical, time-sensitive, and actionable.
- On AAOS, ordinary apps can raise a heads-up notification only for three categories: call, message, navigation.
- A heads-up notification auto-dismisses after 8 seconds. Only an incoming call may stay until answered or ended.
- Sound plays only for notifications that appear heads-up.
- Not allowed in car notifications: tap-to-expand, long-press menus, swipe-length gestures, custom layouts (`RemoteViews`), big-picture, big-text, inbox, and progress styles, badges, countdown timers, bubbles.
- Messages: only the last unread message is shown. The system adds Play (read aloud) and Mute (silence the conversation for the rest of the drive). Replies are by voice; the user cannot type.
- The car maker can, by driving state, truncate notification text, hide message previews, and cap the number of items in the notification centre.
- Android Auto: at most three action buttons on a notification. Navigation and call notifications appear heads-up only; messages appear heads-up and are then stored; reminders go to the notification centre only.

What a normal app can do with other apps' notifications. Source: https://developer.android.com/reference/android/service/notification/NotificationListenerService

- `official`: a notification listener can read active notifications, cancel them, snooze them for a set time, request an interruption filter (all, priority, alarms, none), and request that the host suppress notification or call effects.
- `official`: notification listeners cannot get notification access on low-RAM devices running Android 10 or below. Budget head units with about 1 GB RAM may be flagged low-RAM; whether the target units are flagged is `unverified`.
- `unverified` (general platform knowledge, not confirmed on the page read): the user must grant notification access in system settings, and a listener cannot dismiss ongoing or foreground-service notifications.

### 3.6 Apple CarPlay Human Interface Guidelines

Source: https://developer.apple.com/design/human-interface-guidelines/carplay. All items `official`.

- No interaction on the phone while CarPlay is active. Setup must happen before the vehicle moves. Never tell the driver to pick up the phone, including for errors.
- Clean layout that is easy to scan from the driver's seat; no non-essential detail. Most important content and controls in the upper half of the screen. Larger items read as more important and are easier to tap.
- Do not use the same colour for interactive and non-interactive elements. Limited palette.
- Test colours in a real car in several lighting conditions: bright colours at night, and low-contrast colours washing out in direct sun. Support both light and dark appearance; the system may switch automatically.
- Audio: let the user choose when playback starts; no autoplay except when resuming interrupted audio or when the app has a single audio source. Adjust relative levels only; never change the overall volume.
- Apps use system templates, so Apple handles touch, knob, and touchpad input.
- The page gives no touch-target size, font size, or hierarchy depth. A search summary mentioned "three levels or fewer" for hierarchy, but the page read in this pass does not contain it: `unverified`.

### 3.7 Baselines outside the automotive sources

Source: https://www.w3.org/TR/WCAG21/. `official`.

- Text contrast 4.5:1 minimum (AA), 3:1 for large text (18 pt, or 14 pt bold). Enhanced level 7:1.
- Non-text UI components and state indicators: 3:1 against adjacent colours.
- Target size (AAA): 44 x 44 CSS pixels.

Physical size conversion. `derived` from the Android definition of 1 dp = 1/160 inch.

| Size | Physical (if the unit reports density correctly) |
|---|---|
| 48 dp | 7.6 mm |
| 64 dp | 10.2 mm |
| 76 dp | 12.1 mm |
| 23 dp gap | 3.7 mm |
| 24 dp gap | 3.8 mm |

Whether aftermarket head units report a density that matches the panel is `unverified`. If a unit misreports density, a 76 dp target is not 12 mm.

Distance travelled during a glance. `derived` arithmetic.

| Speed | 2 s glance | 12 s total |
|---|---|---|
| 50 km/h | 28 m | 167 m |
| 90 km/h | 50 m | 300 m |
| 120 km/h | 67 m | 400 m |

### 3.8 Voice, touch, and physical controls: study evidence

TRL simulator study for IAM RoadSmart, report PPR948, 2020. Source: https://www.trl.co.uk/uploads/trl/documents/PPR948-_IAM-RoadSmart---infotainment-sim-study.pdf. `web` (published research report; executive summary read).

- 20 Android Auto users and 20 CarPlay users; control, voice-only, and touch-only drives.
- Touch control: total eyes-off-road time exceeded 12 seconds for most tasks on both systems, so the NHTSA criterion was not met. Voice control: all tasks stayed within the NHTSA criteria.
- Reaction time while choosing music by touch rose 53% (Android Auto) and 57% (CarPlay) against the control drive. By voice on Android Auto the rise was 30%.
- The report compares these with earlier TRL results on the same route: hand-held call 45.9%, texting 34.7%, hands-free call 26.5%. It says caution is needed in such comparisons.
- Lane keeping and headway were worse with touch. Drivers slowed down but that did not compensate.
- Drivers underestimated how long they looked away during touch use.
- Most participants said they normally use touch, not voice.
- Voice was not free of cost: voice drives still slowed reaction time on some tasks.

Vi Bilagare button test, 2022. Source: https://www.vibilagare.se/english/physical-buttons-outperform-touchscreens-new-cars-test-finds. `web`.

- Four simple tasks at 110 km/h in 12 cars. A 2005 car with physical buttons: 10.0 s and 306 m. The worst touchscreen car: about 45 s and 1,372 m.
- Two touchscreen cars with simple interfaces (13.5 s and 13.7 s) came close to the physical baseline. The test attributes this to fewer features on screen, not to screen size.
- Unlit touch controls were criticised as unusable at night.

Euro NCAP 2026 protocol. Source: https://www.euroncap.com/en/press-media/buttons-are-back-for-basic-functions-euro-ncap-confirms-in-testing/. `official` (Euro NCAP release, 12 October 2026).

- Indicators, wipers and washer, hazard lights, horn, and the eCall button should have a direct physical input, not a touchscreen menu path.
- Point values (5 of 100 under Safe Driving) come from press coverage only: `web`.

Swipe and multi-touch gestures: no source read in this pass quantifies their distraction cost. Google's pages say only that gestures should be one-handed, that swipe-length gestures are not allowed on car notifications, and that AAOS does not support gesture navigation. Anything stronger is `unverified`.

## 4. Candidate rules a designer and tester can check

These are candidates for the analyst. The researcher does not set priority. Each rule names its source section. "Driving" means the launcher's restricted state, however the architect chooses to detect it.

### 4.1 Launcher's own UI: layout and legibility

| ID | Rule | Threshold | How to check | Source |
|---|---|---|---|---|
| DS-01 | Touch target size on screens usable while driving | at least 76 x 76 dp; hard floor 64 dp for parked-only screens | layout inspector; automated test over all clickable nodes | 3.3 |
| DS-02 | Physical target size | at least 12 mm on the glass for driving screens | ruler on each reference unit | 3.7 |
| DS-03 | Target spacing | at least 23 dp between targets; 24 dp from screen edges; no overlap | layout inspector | 3.3 |
| DS-04 | Primary text size | 32 dp primary, 24 dp secondary; nothing below 24 sp on a driving screen | lint rule on text styles | 3.3 |
| DS-05 | Text length | at most 120 characters per text item; truncate, never auto-scroll | unit test on label components | 3.1, 3.3 |
| DS-06 | Text contrast | at least 4.5:1 for text and informational icons in every theme, including over wallpaper and album art | automated contrast check on tokens; screenshot sampling over real wallpapers | 3.3, 3.7 |
| DS-07 | Control contrast | at least 3:1 for button shapes, focus and selection states | token check | 3.3, 3.7 |
| DS-08 | Night theme | light-on-dark only at night; dark background; white text not at 100% | screenshot review in night mode | 3.3 |
| DS-09 | Sunlight and night check | each theme viewed in direct sun and in a dark cabin on a real unit | head-unit checklist item | 3.6 |
| DS-10 | Interactive versus static colour | the accent colour is used only on interactive elements | design review | 3.6 |
| DS-11 | Key content position | primary actions in the upper half or the side nearest the driver | design review; needs a left-hand-drive / right-hand-drive setting | 3.6 |

### 4.2 Launcher's own UI: interaction and timing

| ID | Rule | Threshold | How to check | Source |
|---|---|---|---|---|
| DS-20 | Glance readability | each home element understood in 2 s or less | 2-second flash test with 5 or more people: show screen for 2 s, ask for speed, track title, next turn | 3.1, 3.3 |
| DS-21 | Task length while driving | 3 steps target, 5 steps maximum, from home to goal | scripted walk-through of each driving task, counting screens | 3.3 |
| DS-22 | Total task time | every driving task completes within 12 s of screen time; any single look 2 s or less | occlusion-style test: 1.5 s visible, 1.5 s covered, total visible time 12 s or less | 3.1 |
| DS-23 | Input feedback | visible response within 250 ms; progress indicator if work exceeds 2 s | input latency trace | 3.1, 3.3 |
| DS-24 | One hand, one finger | no driving task needs two hands, pinch, multi-finger, or a precise drag | design review; test script | 3.1, 3.3 |
| DS-25 | No time pressure | no dialog or selection times out and discards input while driving; resume where left | test: start a task, wait 30 s, continue | 3.1 |
| DS-26 | No motion unrelated to driving | no auto-scrolling text, no looping animation, no video or animated wallpaper while driving; anything above 1 fps counts as video | screen recording while in driving state | 3.1, 3.3, 3.4 |
| DS-27 | No text entry while driving | keyboard, search field, and list filter hidden or disabled; voice entry offered instead | test in driving state | 3.1, 3.4 |
| DS-28 | Setup and settings parked-only | editing layout, adding widgets, plugin install, permissions, and sign-in are blocked while driving | test in driving state | 3.3, 3.4 |
| DS-29 | Restricted features look restricted | disabled items are dimmed or hidden and do nothing when tapped | test in driving state | 3.3 |
| DS-30 | Mute always reachable | volume to zero in one action from any launcher screen | test | 3.1, 3.3 |
| DS-31 | No autoplay | launcher never starts media on boot unless resuming what played before | test after cold boot | 3.3, 3.6 |
| DS-32 | Back without gestures | every launcher screen has a visible back or home control; no edge-swipe-only navigation | design review | 3.4 |

### 4.3 Notifications shown by the launcher

| ID | Rule | Threshold | How to check | Source |
|---|---|---|---|---|
| DS-40 | Heads-up categories while driving | call, message, navigation only; everything else waits in a list | post test notifications of each category in driving state | 3.5 |
| DS-41 | Heads-up duration | auto-dismiss at 8 s; only an incoming call persists | timed test | 3.5 |
| DS-42 | Message content | sender name only on screen while driving; body read aloud on request; reply by voice only | test with a messaging notification | 3.1, 3.5 |
| DS-43 | Notification actions | at most 3 buttons, each a full-size target; no expand, long-press, or swipe-length gesture | design review | 3.5 |
| DS-44 | Sound | only heads-up notifications make a sound | test | 3.5 |
| DS-45 | Mute for the drive | one tap silences a conversation or app until the drive ends | test | 3.5 |
| DS-46 | No advertising | launcher never surfaces promotional notifications while driving | test with a promo-category notification | 3.3 |

### 4.4 Driving-state detection

| ID | Rule | Threshold | How to check | Source |
|---|---|---|---|---|
| DS-50 | Definition | restricted when moving; a manual-gearbox vehicle counts as parked only with parking brake set and speed under 8 km/h (5 mph) | review of the state machine | 3.1 |
| DS-51 | Three states | parked, stopped (in gear, speed zero), moving; stopped may allow more than moving but not video or setup | review | 3.4 |
| DS-52 | Unknown state | the behaviour when no speed source is available is a written decision, not an accident. AAOS fails open (treats unknown as parked) | fault-injection test: no GPS fix, no vehicle data | 3.4 |
| DS-53 | Hysteresis | the UI does not flip between modes at every traffic light without a defined delay; no source gives a number, so the value must come from testing | drive test | none: open |

## 5. What the launcher can and cannot enforce

Labels: `official` where a source read in this pass states it; `derived` where the researcher reasons from the platform model; `unverified` where no source was read.

The launcher can enforce on itself (`derived`):

- Every rule in sections 4.1 to 4.3 for its own screens, built-in widgets, and its own notification surface.
- Its own driving state and what it shows or hides in that state.

The launcher can enforce on plugins that use its own SDK (`derived`):

- Size, colour tokens, text size, and tap regions, if the plugin supplies data and the launcher draws it. This is the only model in which rules DS-01 to DS-08 can be guaranteed for third-party content.
- A refresh-rate cap on plugin updates while driving. Google throttles template refreshes for the same reason (`official`, section 3.3).
- A declared "usable while driving" flag per plugin screen, mirroring `distractionOptimized` (`official` precedent, section 3.4). As on AAOS, a flag is a declaration, not proof; the platform itself relies on store review (`official`).

The launcher has partial control over hosted Android AppWidgets (`derived`):

- It controls the widget's cell size and whether the widget is shown, dimmed, or covered in driving state.
- It does not control what the widget draws inside its `RemoteViews`: text size, contrast, tap-target size, or animation. A widget designed for a phone will usually fail DS-01 and DS-04.
- Note that AAOS itself refuses `RemoteViews` in car notifications (`official`, section 3.5).

The launcher has partial control over notifications from other apps:

- `official`: with notification access it can read, cancel, and snooze notifications, and request an interruption filter.
- `official`: on low-RAM devices running Android 10 or below, notification access is not available at all.
- `derived`: it cannot stop another app or the system UI from drawing its own heads-up banner unless the interruption filter does so on that firmware. Behaviour on vendor firmware is `unverified` and needs a hands-on test.

The launcher cannot enforce on third-party apps (`derived`, with `official` support where noted):

- It cannot change another app's layout, text size, contrast, or behaviour once that app is in the foreground.
- It can decline to start an app from its own grid while driving, but it is not the only way to start an app. Recents, notifications, voice assistants, steering-wheel keys, and other apps can all start activities.
- System-level blocking of a foreground activity is a platform function on AAOS, done by the car service (`official`). No source was found that an ordinary launcher on an aftermarket unit has an equivalent. `unverified`.
- It cannot verify that any third-party app meets the 2 s / 12 s criteria. Only a human-participant test can show that (`official`: the criteria are defined as participant tests).

Options that exist on Android but need an architect and security decision (`unverified` in this pass; none were researched): an accessibility service to observe or cover the foreground app, a draw-over-other-apps overlay, and device-owner or system-app privileges on rooted or vendor-signed units. Each has permission, policy, and trust costs.

## 6. Feature ideas that matter to users

Each idea names the evidence behind it. None is a priority decision.

1. Drive mode with three states (parked, stopped, moving). Why it matters: every published guideline ties restrictions to driving state, and a launcher that restricts the driver while parked is as annoying as one that never restricts. Evidence: 3.1, 3.2, 3.4.
2. Passenger override with a deliberate, non-trivial action. Why it matters: NHTSA Phase 2 says restrictions should not apply to passengers, and a single head unit cannot tell who is touching it. Without an override users disable the feature entirely. Evidence: 3.2. The override design is open.
3. Large-target driving home: a small number of full-size tiles (navigation, media, phone, one or two favourites) instead of an icon grid. Why it matters: the Swedish test found simple touch interfaces nearly matched physical buttons, while feature-dense ones were two to four times slower. Evidence: 3.3, 3.8.
4. Voice entry point always on the driving home. Why it matters: in the TRL study voice kept every task within the NHTSA limits and touch did not, yet most drivers said they use touch. Putting the voice button where the search field would be is the cheapest way to move behaviour. Evidence: 3.8.
5. Steering-wheel and hardware-key operation for the top tasks (next track, answer call, home, voice). Why it matters: physical controls beat touch in both studies read and are now rewarded by Euro NCAP. Evidence: 3.8. Depends on the vendor key integration that is still an open question in the plan.
6. Notification gate while driving: calls, messages, and navigation only; sender name, read-aloud, voice reply, and "mute for this drive". Why it matters: reading and typing messages are per se lock-outs in NHTSA's text and the largest eyes-off-road tasks. Evidence: 3.1, 3.5.
7. Automatic day and night theme with a manual override, driven by the illumination signal where available and by time or sunrise data otherwise. Why it matters: a bright screen at night and a washed-out screen in sun are both named in the CarPlay and Google guidance. Evidence: 3.3, 3.6.
8. Parked-only editing: layout edit, widget picker, plugin store, and settings open only when parked, with a clear message when blocked. Why it matters: setup while moving is a restricted class on AAOS, and it removes accidental layout changes from bumps and mis-taps. Evidence: 3.3, 3.4.
9. "Drive-safe" badge for plugins and widgets, with non-badged content dimmed or covered while moving. Why it matters: it gives the plugin SDK the same contract Google uses and gives users a reason to trust third-party widgets. Evidence: 3.4.
10. Motion reduction tied to driving state: animated wallpapers, tickers, and visualisers stop above 0 km/h regardless of the performance level. Why it matters: moving content unrelated to driving is restricted in every source read, and stopping it also helps weak hardware. Evidence: 3.1, 3.3.
11. Screen-off or minimal-clock mode in one action. Why it matters: NHTSA recommends a way to blank non-safety displays; night drivers ask for it. Evidence: 3.1.
12. Driver-side setting (left-hand or right-hand drive) that mirrors the position of primary controls. Why it matters: reach and viewing angle depend on the side; the guidance places key content nearest the driver's view. Evidence: 3.6 and the NHTSA display-angle rule in 3.1.

## 7. Pain points

- Touch use of even well-designed car interfaces exceeds the 12-second criterion for common tasks such as picking music. `web`, 3.8.
- Drivers underestimate how long they look away. Self-reported "it feels fine" is not evidence. `web`, 3.8.
- Phone-sized targets and text do not work at arm's length in a moving car. Google's car minimum is 76 dp against the 48 dp phone norm. `official`, 3.3.
- Dense, feature-heavy screens are the main cause of slow tasks, more than the touchscreen itself. `web`, 3.8.
- Controls without illumination or with low contrast disappear at night; low-contrast colours wash out in sun. `web` and `official`, 3.6, 3.8.
- Blanket lock-outs frustrate passengers and drivers who are stopped. NHTSA itself calls driver-activated mode a stopgap because devices cannot tell driver from passenger. `official`, 3.2.
- Third-party Android widgets and apps on a head unit are phone designs. The launcher cannot fix their size, contrast, or motion. `derived`, section 5.

## 8. Risks

- The current project numbers are below the car guidance. `non-functional.md` sets touch targets at 48 dp with 8 dp spacing (NFR-UX-004) and primary labels at 18 sp (NFR-UX-003). Google's car guidance is 76 dp, 23 dp spacing, and 32 dp / 24 dp text. The analyst and architect need to decide which applies to driving screens.
- A 76 dp minimum reduces how many items fit. On a 1024 x 600 panel at 160 dpi (a common budget configuration, `unverified`), 76 dp targets with 23 dp gaps allow roughly ten columns by six rows before any margins or bars. `derived`.
- Head units may misreport display density, which breaks every dp-based rule. Physical measurement (DS-02) is the only safe check. `unverified` cause, `derived` mitigation.
- Driving-state detection on aftermarket units has no documented API. GPS speed lags at start-up and is absent in tunnels and garages; the parking-brake wire is often bypassed by installers (`unverified`). A wrong state either blocks a parked user or frees a moving one.
- Fail-open versus fail-closed when the state is unknown is a safety and usability trade-off with no neutral answer. AAOS fails open. `official`.
- A "drive-safe" flag on plugins is self-declared. Without review it gives false assurance. Google relies on store review for the same flag. `official`.
- Notification filtering depends on notification access, which low-RAM devices on Android 10 or below do not grant. The feature may be unavailable on exactly the weakest units. `official`.
- Voice is not automatically safe. The TRL study still found slower reactions with voice on some tasks, and NHTSA has no final voice guideline. Long voice dialogues and on-screen transcripts add load. `web`, `official`.
- Legal exposure: the NHTSA documents are voluntary, but video-in-motion and phone-use laws vary by country and were not researched. Offering a way to play video while moving is the highest-risk feature in this area. `unverified`.
- Any claim that the launcher "meets NHTSA guidelines" would need the 24-participant test. Without it, the honest wording is "designed with reference to".

## 9. Gaps

No source was read for the following. Nothing in this file should be taken as covering them.

- ISO 15008 (in-vehicle display legibility, minimum character height by viewing distance). Needed to turn text size into a rule in millimetres at a stated viewing distance. Paywalled standard.
- JAMA guideline (Japan), the European Statement of Principles, and the Alliance of Automobile Manufacturers guideline text. The Google docs mention JAMA-affiliated vehicles having stricter limits; the numbers were not read.
- NHTSA Phase 2 final status and any Phase 3 (voice) document.
- AAA Foundation / University of Utah infotainment studies (cited inside the TRL report but not read).
- CarPlay App Programming Guide (template depth limits, list and grid item caps). The PDF fetch timed out. Apple's HIG page gives no numbers.
- Research that quantifies swipe, drag, or multi-touch gesture cost while driving.
- Brightness guidance in numbers (nits by ambient light) for day and night. None of the sources read gives a value.
- Whether aftermarket Android head units ship the car service, `CarUxRestrictionsManager`, or `FEATURE_AUTOMOTIVE`; how they expose speed, parking brake, reverse, and illumination signals. Ties to open question 1a in `PLAN.md`.
- How vendor firmware (FYT, MTCx and similar) handles heads-up notifications and interruption filters. Needs a hands-on test.
- Video-in-motion and distracted-driving law per target market.
- StradaOS, CarWebGuru, and AGAMA drive-mode behaviour: out of scope for this pass; no claim is made.
- No hands-on evidence exists for any rule in section 4. Every threshold is a published value, not a measured result on a reference unit.

## 10. Verified behaviours and open questions

Verified from official sources in this pass:

- NHTSA: 2.0 s glance limit, 12.0 s total, 21 of 24 participants; per se lock-outs for video, images, scrolling text, reading text, and text entry; 0.25 s response; voluntary; the 2016 proposal extends the same criteria to aftermarket head units.
- Google car guidance: 76 dp targets, 23 dp spacing, 32 dp and 24 dp text, 4.5:1 contrast, negative polarity at night, 120-character text limit, 5-step task limit (2 to 3 recommended), 8 s heads-up notifications limited to call, message, and navigation.
- AAOS blocks non-optimised activities at system level by driving state, fails open until state is known, and relies on store review for adherence.
- Apple CarPlay: no phone interaction, setup before moving, no autoplay, test colours in a real car by day and night; no numeric sizes published on the HIG page.
- A notification listener can cancel and snooze other apps' notifications but is unavailable on low-RAM devices on Android 10 or below.

Open questions for the analyst and architect:

1. Do driving screens adopt 76 dp / 32 dp / 24 dp, replacing the 48 dp and 18 sp values in NFR-UX-003 and NFR-UX-004, or do the current values remain for parked screens only?
2. Which signals define driving state on the reference units, and is the unknown state treated as parked or as moving?
3. Is there a passenger override, and what action triggers it?
4. Are third-party AppWidgets shown while moving, dimmed, or covered?
5. Does the launcher gate app launches while moving, given it cannot block other launch paths?
6. Is the notification gate in scope on units where notification access is unavailable?
7. Who runs the 2-second flash test and the occlusion-style test, and with how many people?

Next owner: analyst — turn the candidate rules in section 4 and the open questions above into requirement wording, and reconcile them with NFR-UX-003, NFR-UX-004, and NFR-UX-005.
