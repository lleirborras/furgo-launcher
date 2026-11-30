# Phone, voice entry and notification policy while driving

Status: draft   (transitions and owners: see PLAN.md)
Catalog ref: MED-04 (Bluetooth phone), MED-05 (voice assistant button), proposed MED-09 (notification policy). Main file of this domain: `docs/specs/media-phone-navigation.md` (tiers, driving-state rule, proposed decisions, cut list for media).
Hardware: Bluetooth (phone calls run through the unit's vendor Bluetooth app), microphone (voice). Speed source for driving state (REQ-SYS-120).

## Goal

The driver reaches the phone and the voice assistant with one tap from home, sees that a call is in progress without the call covering the next turn, and is not shown extra notification content by the launcher while moving. Research here is thin (`docs/research/_gap-check.md`, "Phone and contacts" and "Voice and assistants"), so most of this file is either a Tier 2 shortcut that works today or a hypothesis behind a spike.

## Evidence position

- Phone: on MTC units calling and the phonebook go through a vendor "Microntek Bluetooth Service" (radio-integrations.md section 8, MtcDialer README, web). The FYT Bluetooth APK is said to have intents for dialer and call receiver, not listed (same section, web). Stock Android dialers reportedly do not work on some units (web snippet). Whether these units expose call state through standard Android APIs is unverified (same section).
- Voice: AGAMA's voice button is fixed to Google voice search and users cannot change it (agama.md sections 2 and Pain points, vendor manual). Voice tasks stayed within NHTSA glance limits in the TRL study while touch did not (driver-ux-and-safety.md 3.8, web). Assistant availability on units without Google services was not researched (_gap-check.md).
- Notifications: the launcher can read, cancel and snooze other apps' notifications and request an interruption filter with notification access, which is unavailable on low-RAM units up to Android 10 (driver-ux-and-safety.md 3.5 and section 5, official). It cannot stop the system or another app from drawing its own heads-up banner (section 5, derived; vendor behaviour unverified).

## Requirements

### Bluetooth phone

- REQ-MEDIA-040 (SHOULD): Home has a Phone tile that opens the app resolved for the Bluetooth-phone slot (REQ-MEDIA-020 in the main media spec) in one tap, and shows the slot as dimmed with an "assign" action when unresolved.
  - Acceptance: Robolectric test: with the slot resolved to a fake package the tile produces a launch intent for it; unresolved, the tile renders dimmed with an assign action. Hardware check: on the reference unit the tile opens the vendor dialer.
  - Hardware: Bluetooth; vendor Bluetooth app. Device class: any aftermarket unit; package names differ per family and are unsourced except as noted in radio-integrations.md section 8.
  - Evidence: radio-integrations.md section 8 (Tier 2 shortcuts to the vendor Bluetooth app) and Pain points; other-launchers-and-oem-uis.md section 2 (StradaOS factory Bluetooth shortcut, Dashline Phone tab).
- REQ-MEDIA-041 (COULD): When a call-state source confirmed by spike D-MEDIA-19 is available, home shows a one-line call strip (caller name or number, call state, and an "open call" action that opens the vendor in-call screen) that does not cover the navigation guidance widget or the media card's transport buttons.
  - Acceptance: Robolectric test with a fake call-state source: ringing and active states show the strip; the guidance widget and transport buttons stay visible and tappable; idle state removes the strip within 1 s. Hardware check on the reference unit with a paired phone.
  - Hardware: Bluetooth hands-free via the vendor Bluetooth app. The call-state source (standard API, the vendor app's call notification read by the listener, or none) is unverified for every family.
  - Evidence: other-launchers-and-oem-uis.md section 6 and feature idea 23 (CarPlay iOS 26 compact incoming-call view that does not cover directions, official) and "Patterns to avoid" 11; section 2 StradaOS open request "handle phone calls inside the launcher" (user report). Priority COULD because the data source is unknown.
- REQ-MEDIA-042 (COULD): The call strip offers answer and hang-up buttons only when the call-state source exposes those actions, and otherwise offers only "open call".
  - Acceptance: Fake source with and without answer and hang-up actions: buttons appear only in the first case and each sends exactly one action to the source.
  - Hardware: as REQ-MEDIA-041.
  - Evidence: hypothesis. Reasoning: answering from home saves a screen change during the one task drivers must handle immediately; the actions exist only if the vendor app exposes them, which is unverified.

### Voice entry

- REQ-MEDIA-043 (SHOULD): Home has a voice button that opens the user's chosen voice assistant, defaulting to the system's default assistant handler when one exists; the button is hidden when no handler resolves on the unit.
  - Acceptance: Robolectric test: with a fake handler installed the button is visible and tapping it produces an intent for that handler; with none installed the button is absent. Hardware check: record which assistant handlers resolve on the reference unit.
  - Hardware: microphone; an installed assistant app. Device class: any unit; units without Google services may have no assistant (unverified).
  - Evidence: driver-ux-and-safety.md 3.8 and feature idea 4 (voice entry on the driving home; TRL study); agama.md sections 2 and Pain points (voice button fixed to Google voice search); other-launchers-and-oem-uis.md section 1 FCC (voice button, listing mirror). Hiding an unusable button follows radio-integrations.md feature idea 8 (a control that does nothing is worse than none). Which intents identify assistant handlers is to be confirmed by spike D-MEDIA-20; no intent name is asserted here.
- REQ-MEDIA-044 (SHOULD): The user can choose the voice assistant from the apps that resolve as assistant handlers, or pick any installed app as the voice target; the chooser is a setup action under the driving policy of REQ-SYS-123.
  - Acceptance: Robolectric test with two fake handlers: both are listed; choosing the second makes the voice button open it after a restart; with a fake policy that blocks setup, the chooser does not open.
  - Evidence: agama.md Pain points ("Voice button fixed to Google voice search"); driver-ux-and-safety.md DS-28 (settings parked-only); REQ-CORE-052 (every setup action obeys REQ-SYS-123, including the passenger override REQ-SYS-124).

### Notification policy while driving

- REQ-MEDIA-045 (MUST): The launcher does not re-display other apps' notification content on its own screens, except navigation guidance for the guidance widget (NAV spec) and call state for the call strip (REQ-MEDIA-041).
  - Acceptance: Robolectric test: posting fake message, promotional and reminder notifications from a test app changes nothing on the home screen; posting a fake navigation-guidance notification updates only the guidance widget.
  - Evidence: driver-ux-and-safety.md 3.1 (reading text messages is a per se lock-out while driving, official), 3.5 (heads-up limited to call, message, navigation), DS-40 and DS-46; agama.md section 3 (notification counter; cut, see below).
- REQ-MEDIA-046 (MUST): The launcher's own non-critical status messages (for example "notification access lost" or "radio app not found") are not shown as banners while moving; they appear as a static indicator and are shown in full once parked.
  - Acceptance: JVM test of the message policy: in moving state a raised message produces only an indicator; switching to parked shows the full message once; no message ever auto-scrolls or makes a sound.
  - Evidence: driver-ux-and-safety.md DS-26 (no moving content), DS-28 (setup parked-only), DS-44 (sound only for heads-up), 3.3 IN-1 (notify only when relevant to the driver).
- REQ-MEDIA-047 (COULD): An opt-in "Quiet while driving" setting asks the system for the priority-only interruption filter while moving and restores the user's previous filter when parked.
  - Acceptance: Robolectric test: moving requests the filter once, parked restores the saved previous value. Hardware check on the reference unit: whether vendor firmware honours the filter for heads-up banners is recorded.
  - Hardware: notification access (unavailable on low-RAM units up to Android 10); speed source for driving state.
  - Evidence: driver-ux-and-safety.md section 5 (listener can request an interruption filter, official; effect on vendor firmware unverified) and feature idea 6.

## Out of scope

- A dialer, contacts list, call history or keypad inside the launcher. Dialling and contact search are driving-time text and list tasks, and calling goes through vendor services (radio-integrations.md section 8).
- Drawing over other apps for calls (overlay permission). It is disabled on Android Go configurations (android-platform-headunits.md 7.1) and its use needs an architect and security decision. The call strip lives on the launcher's own screens only.
- Steering-wheel call and voice keys: HW-01.
- Reading messages aloud and voice replies: see Cut or deferred.

## Open questions

1. Which call-state source exists on the reference unit: a standard API, a notification posted by the vendor Bluetooth app, or none? Decides whether REQ-MEDIA-041 and REQ-MEDIA-042 can ship. Spike D-MEDIA-19, needs a unit and a paired phone.
2. Which assistant handlers exist on units without Google services? Researcher, then spike D-MEDIA-20.
3. Does vendor firmware show its own heads-up banners for calls and messages regardless of the interruption filter? Hands-on.
4. Should the call strip appear while the navigation app is in front? Not possible without an overlay; this spec says no until the overlay question is decided.

## Assumptions (with source or "unverified")

- Calls on these units are handled by a vendor Bluetooth app or service, not by the stock Android dialer. Source: radio-integrations.md section 8 (web, web snippet).
- Vendor Bluetooth apps post a notification during a call. Unverified; hypothesis behind spike D-MEDIA-19.
- An assistant app exists on many units. Unverified.
- Driving state is the single state of REQ-SYS-120; "moving" includes Unknown only when REQ-SYS-121 maps it to Moving (main media spec, "Driving state").

## Cut or deferred (this file)

| Candidate | Decision | Reason |
|---|---|---|
| Notification counter or badge on home (AGAMA) | Cut | Adds glance targets with no driving action; car guidance limits notifications to drive-relevant ones (driver-ux-and-safety.md 3.3 IN-1). |
| Read messages aloud and voice reply (Android Auto, Car Dashdroid) | Deferred | Driver would care, but it needs text-to-speech, per-app message parsing and reply actions; no research on availability of TTS or reply actions on target units. Researcher first. |
| In-launcher dialer, contacts and favourites (Car Dashdroid) | Cut | Text and list tasks while driving; phone stack is vendor-specific (MtcDialer). The vendor app already provides it. |
| Call strip over other apps via overlay | Deferred | Overlay disabled on Go configurations; permission weight. Architect and security-reviewer decide first. |
