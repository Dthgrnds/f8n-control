# Liuku: decisions and progress

The specification is [SPEC.md](SPEC.md). This file holds what was decided after it.

## Decided by the product owner, 2026-12-30

- **Mixer faders (5.4):** pulling down lowers the level at once, in proportion. Pushing up does nothing until the
  fader meets the recorder's level. This replaces "no effect until it passes".
- **Outputs:** L/R, MAIN and SUB have their own view on the phone. Mixer faders 1-8 are always channels 1-8.
- **Slate (section 11):** use the timecode clock of Samtaka, the slate side project, with its estimated error in ms. It is in
  `core/src/main/kotlin/slate/core/TcClock.kt` in the folder `F8n slate app`, with its tests.
- **REC and STOP (4.1):** the names are written on the buttons, and "hold for 1s" stands inside STOP in italics while
  recording. The buttons are 72 dp instead of 56 to make room; the dead space is still 30 dp.
- **The name is Liuku everywhere**, for now. The early version in `app` had a preliminary name. It gets no new
  features and stays until everything in it has moved: Bluetooth control, the USB mixer with all its functions,
  button test, Bluetooth log and demo.
- **Demo** (called the emulator until 0.3.3): every version is saved as a fixed file in `site/demo`, so versions can be compared.

- **After the first test on a phone (Pixel 8 Pro, 0.1.3):** REC and STOP sit higher, and more so on tall phones. The
  information row is larger and a little higher. When REC is pressed, "Confirming connection…" is shown if the recorder
  has not answered within 100 ms; a white ring shows the press at once. A second tap while waiting sends nothing.
  The red theme is good enough for now. Landscape works.

- **After the second test (0.2.0):** REC and STOP sit another 15 mm higher. STOP is confirmed like REC: ring,
  "Confirming connection…", and "STOP not confirmed" after 3 s.

- **2027-01-01, released in 0.11.1 (Samtaka 0.6.2): Die hard mode,** in both apps, asked for by the user. Off from the start, under the gear icon (in Samtaka on the home page).
  - The phone's battery temperature is read every ten minutes or so by an alarm, also while the phone sleeps, for a day after the last contact. No new permission. Nothing leaves the phone.
  - Each drift report gets the mean temperature, its spread, the longest time without a reading and how much the phone slept. Without a reading for 30 minutes the temperature counts as unknown.
  - `DriftCurve.kt`: a parabola with 95 % limits for the next measurement. In 15,000 simulated cases 94 to 96 % fell inside; that holds only as far as real phones behave like the made-up ones.
  - `Correction`: off until chosen. Needs two measurements, and is used only where the limits are within ±30 ppm. The offset is never touched, so the drift is measured as before.
  - The curve belongs to one phone and one recorder. Liuku cannot see whether the recorder's timecode comes from outside, so such a measurement must be left out by hand; Samtaka does it by itself.
  - **Not tried:** on a phone, or against a real recorder.
- **2027-01-01, version 0.11.0:** a folder icon for the SD card, asked for by the user. Under construction: nothing in it works, and nothing is sent.
  - **Waits for a Bluetooth log** of F8 Control with the F8n Pro (`CAPTURE-CARD.md`). Only what it shows is built. F6-Remote (Lifo Suello) is used only to compare with.
  - **No command for deleting is known,** neither on the F8n Pro nor in the F6-Remote notes. If there is none, that part cannot be built.
  - **Marked as to be deleted:** the marks are kept in the phone. When the card is nearly full, and only between takes, the app suggests the marked folders, and the user
    confirms. It never deletes during a take or by itself, as a wrong mark or a full card cannot be undone. Formatting the card stays out.
  - **The appearance** moved to the top of the settings. It can still be changed during a take; the rest is locked.
- **2027-01-01, version 0.9.0:** listening to recorders that the app does not know (`Listening.kt`, `Listen.kt`, `Ear.kt`, `ListenScreen.kt`), asked for by the user.
  - **No commands.** `Ear.kt` has no code that writes to a characteristic, and a test checks that. It writes only the standard subscription, which every app needs to get messages.
  - **What it can hear** is only what the recorder sends to the phone by itself. It cannot hear what Zoom's app sends, so the log in `TESTERS.md` is still needed before REC.
  - **Report:** services, messages with times, and the tester's words. Bluetooth addresses, other devices and the serial number are left out. It goes by the tester's own email app to listening@liuku.app.
  - **`F2Driver.kt` is a guess** built on what the F8n Pro and H6studio have in common. The app does not use it, and a test checks that.
  - Liuku only, as Samtaka has nothing to gain from it.
- **2027-01-01, version 0.9.0:** ready-made layouts for 21 controllers (`Presets.kt`, sources in `CONTROLLERS.md`), asked for by the user.
  - Found by the USB name, or chosen by hand. What the user teaches goes before a ready-made layout.
  - REC and STOP are never given to a button that the maker has not marked so.
  - The Launch Control 3 series is used outside its DAW mode, so nothing has to be switched on in it. The price is no lights and no REC button.
  - The APC40 is asked for its Live mode, as its own mode switches arm, solo and mute by itself. STOP ALL CLIPS is STOP on the mkII, which has no other.
  - Motor faders are sent the recorder's level, and not while touched. Never to the SMC-Mixer.
- **2027-01-01, version 0.8.0:** several recorders with one REC button, experimental and available before field testing (`Crew.kt`, `Recorders.kt`).
  - **The bar is red when any recorder that follows REC records,** also when the main recorder did not start, and then says "3 of 4" in yellow.
  - **At most four recorders,** the main one and A, B and C, until something else is decided.
  - **One that answers REC after STOP** is stopped once. Otherwise nothing is sent again by itself.
  - **Two rows of channels become one** when the row of recorders leaves less than 340 dp.
  - **Real recorders that can be added:** F8n Pro, and F6 with a BTA-1. The F2-BT is only simulated until its messages have been captured.
  - **On hold:** "All rolling" in Samtaka. It would have to connect to all recorders itself. This is an exception from "the slate goes in both apps".
- **2027-01-01, version 0.7.2:** the app is in English until another language is chosen in the settings, whatever the phone's language is. Swedish is the
  other choice. Samtaka 0.6.1 does the same, and has got Swedish texts. The license is MIT with the Commons Clause: all is allowed except to sell.
- **2027-01-01, version 0.7.1:**
  - **Slate sound (10.2):** length 40, 80 or 160 ms and volume 25, 50 or 100 %, in both apps. The phone's own volume is set to its top during the sound, so the choice
    gives the same loudness every time. This replaces "left out until they are missed" in 0.4.0.
  - **Samtaka has no BACK button** on its slate: back twice within 4 s, or hold the name for a second. Liuku keeps BACK (11.2).
  - **Other recorders are refused.** Behind a BTA-1 adapter only `B6` and `BA` are sent until the recorder has said that it is an F6 or F8.
  - **Feedback** goes to the Discord on both web sites. Email is for privacy questions.
- **2026-12-31, version 0.7.0:** other MIDI controllers can be taught, in Settings. This replaces "no setting for changing this" in 5.4.
  - One layout for each controller, kept under its USB name. The SMC-Mixer works as before until its layout is changed.
  - An unknown controller uses the standard layout (Mackie Control) until something is taught. After that only taught controls work.
  - Nothing reaches the recorder while teaching, and a take closes the screen. A fader is never accepted as a button.
  - Taught faders use the same soft takeover. Knobs with ends do nothing until they meet the recorder's value; endless knobs work at once.
  - Lights are sent as the button's own message. Nothing is ever sent to faders or knobs, so motors do not move.
  - Not supported: two controllers at once, fader banks, pressure messages, NRPN.
- **2026-12-31, version 0.6.3:** 1 kHz is the default slate sound, and a classic clapper is the fourth choice, in both apps. This replaces the choice below.
- **2026-12-31:**
  - **Slate sound (11), until 0.6.2:** 3 kHz is the default. 1 kHz stays, as it is the standard in many places. A sweep from 2 to 4 kHz is the
    option for when the others are not heard; it was the default in 0.3.3, but sounded too odd. The wood clap is gone.
    A phone's speaker is weak below about 800 Hz, camera microphones are made for speech, and noise lies mostly lower.
    Echoes can cancel one tone, but seldom a whole sweep. This is a judgement: nobody has measured phone to camera.
  - **STOP (4.1):** 0.5 s is the default; instant, 1 s and 2 s can be chosen. STOP on the mixer is always instant.
  - **Channel view (10.1):** 2 x 4 is the default upright and 1 x 8 sideways. Each direction remembers its own choice.
  - **Mixer:** M sets the fader to 0 and back, as the recorder has no mute. The light of the square button blinks while the
    fader is out of step.
  - **Logo:** "liuku" as written on the demo page. (Since 0.6.1: the lettering from the app icon, as outlines.)
  - **Bluetooth warnings** stay at -70 and -80 dBm, as a margin against false alarms.
  - The emulator is called the demo. Address: liuku.app/demo.

- **2026-12-31, version 0.4.0** (built while the product owner was away; to be tried and judged):
  - **Phantom power (replaces "not in the app" in 10.2):** shown, not changed. The F8n Pro reports 48 V for each input, but
    silently ignores a change sent over Bluetooth, and its INPUT menu is closed while an app is connected. So a channel
    with 48 V has a red mark, and the large view offers "Let go of the recorder" and then "Connect again".
  - **Square buttons on the mixer:** lit = 48 V on, blinking = fader out of step. Each has one colour, which cannot be
    changed from outside, so red and green are not possible. A press opens that channel large on the phone.
  - **Take log (6, 7):** marks, notes, disturbances, waveform and claps are kept in the phone, one file for each take, tied
    to the take's name. NG and Room tone therefore work with a real recorder. Notes are not sent to the recorder: its note
    belongs to the next take. The sound report is a CSV table.
  - **Slate (11):** as in the demo, with black or white, fine adjustment in steps of 5 ms and a list of claps under the slate's
    text. The phone's delay in playing sound is measured. Volume and length are left out until they are missed.
  - **Zoom F6 with BTA-1:** same app, recognised by the name it reports. See PROTOCOL.md. Not tried on an F6 by us.

- **2026-12-31, version 0.5.0** (the user: "all relevant functions should be on both apps"):
  - **Slate functions go in both Liuku and Samtaka** from now on.
  - **From Samtaka:** the error also in frames, always rounded up; the frame rate in a frame of film with a sign for its source
    (chain, broken chain, person); the rate can be set by hand; the logo with version in the settings and on the slate.
  - **Drift report:** when the recorder has been away for at least a minute, the old clock is compared with a new one after
    about 12 s. It stands under the slate's text: time without contact, ms, frames, ppm, per hour. The last 50 are kept and can be
    shared. It works across "Let go of the recorder" and a closed app, but not across a restart of the phone or a change of
    recorder. Nothing simulated is saved. The frame rate is asked for every 8 s also outside the slate, to measure the radio delay.
  - **After lost contact** the slate runs on the old clock until the new one is ready (3 s), then changes to it. Before, the old clock went on and was corrected.
  - **Signing:** Liuku and Samtaka each have a permanent private key. Versions before 0.5.0 must be uninstalled first.

- **2026-12-31, version 0.6.2:** the app asks before it looks for updates by itself, in both apps. The question is in the settings, never over REC.
- **2026-12-31, version 0.6.0:** the app can look for updates, once a day when it is opened or when asked, in both Liuku and Samtaka.
  - It reads `version.json` on its own web site and sends only the app's name. It is the only use of the internet.
  - It never downloads or installs by itself: a silent change in the middle of a shoot is a risk. The browser downloads, Android asks.
  - A newer version gives a blue dot on the gear and a box at the top of the settings. Never during a take or on the slate.
  - If the app comes to Google Play, this must be removed there.

## The real recorder

`F8nDriver` in `core` speaks the protocol; `BleWire` and `Connection` in `liuku` hold the Bluetooth link.

- REC, STOP, arming and PFL are shown only when the recorder reports them. Levels are the exception: no answer to a
  changed level is documented, so it counts as set as soon as data has arrived after it was sent (at least 60 ms). The real recorder repeats nothing either.
- The recorder does not reliably announce a stop, so a counter that stands still for 2.2 s counts as stopped.
- **First test on the F8n Pro (2026-12-31, version 0.2.0):** connecting, REC, STOP, following the recorder's own keys,
  arming seen from the recorder, and PFL work. It showed three faults, corrected in 0.2.1:
  - A drag could send level 0 first, which mutes the channel. It now always starts from the present level.
  - The solid fader stood still until the finger did, as each new value restarted the wait. Each value now counts by itself.
  - A paused take was shown as stopped. It is now "REC paused", and STOP works.
- The outline that follows the finger is twice as tall, so it shows above the finger.
- **Second test (2026-12-31, version 0.2.1):** faders follow without dropouts, meters move, a paused take can be stopped, and
  reconnecting works. Changed in 0.2.2:
  - Outputs were hard to find under Appearance. They have a button of their own in the icon row.
  - Circle made the recorder show "Error !", so it is off with a real recorder.
  - Contact counts as lost after 3 s instead of 5. On a weak link the app also asks for the state every 2 s, as data can
    arrive although the recorder no longer hears the phone.
- NG and Room tone are kept in the app: the recorder's note belongs to the *next* take. False take is off, as no command is known; it is started on the recorder.
- The USB mixer: faders, arrows and transport tried on hardware. Play, M, and STOP from the mixer are not confirmed.

Still to try on hardware: which of MAIN and SUB moves, pan and trim, arming 1-8 from the phone, and a new walk test.

## Proposals made while building

- The outputs view is a fourth choice in the appearance panel.
- Levels are changed in the large channel view, never by touching a strip on the main screen.
- During a take the channel view is locked, but the outputs can be opened and closed.
- A panel covers only the channels, so REC and STOP can always be reached.
- Landscape: channels to the left; icons, marks, REC and STOP to the right.

## Progress (section 14)

| Step | State |
|---|---|
| 1. Recorder interface, simulated recorder | Done |
| 2. Main screen on simulated data | Done, except the badge on the ear and showing a hidden channel when its fader moves |
| 3-4. Bluetooth, REC, STOP, levels, arming, PFL, Circle | Tried on a real F8n Pro, except the output levels, pan and trim. Circle is refused by the recorder |
| 5. USB mixer | Built. Faders and arrows tried |
| 6-8. Slate, notes, disturbances | Built in 0.4.0. Not tried on hardware |
| Drift report | Built in 0.5.0. Worked once with a real F8n Pro, in Samtaka, 2026-12-31: a Pixel 8 Pro ran 179.9 ms (± 13.6) ahead in 2 h 35 min, which is 19.2 ppm (± 1.5) or one frame at 25 fps in 34 min. The slate's own estimate, ± 298 ms, was enough |
| Zoom F6 | Built in 0.4.0 from measurements by others. Never tried on an F6 by us |

The icon is `art/Liuku.svg` (0.6.1), with Samtaka's as a family. The rules for icons are in `art/Tilvik-Ikonregler.pdf`: black #070707 and white,
a 0.4 mm grid, one hexagon. The name in the app is the lettering from the icon. Liuku and Samtaka share a Discord icon, which must be redone when either changes.

## Choices first made in the demo

Disturbances (7), notes (7.5) and the digital slate (11) were previews in the demo from 0.1.2, and are in the app from 0.4.0:

- The timeline and the notes cover only the channels, so STOP and the marks stay in reach.
- The ear shows how many disturbances have no source.
- The slate shows the estimated error in ms, from the clock in Samtaka (`demo/clock.js` is a copy).
- Touching the text on the slate opens a form for production, roll, director and camera.

## On a break? Våg, a hidden groovebox

New in 0.10.0. Våg 1.1 is a module of its own, `vag`, which knows nothing about recorders. It is an Easter egg: there is one
small way in, no icon, and the public texts do not say where it is.

- It opens only beside the simulator, chosen by the user and standing still, while no real recorder is connected, looked for
  or waited for. Anything unknown means no (`UiModel.mayRest`). Liuku never disconnects a recorder to open it, but says what to do.
- While it is open, Liuku connects to nothing and sends nothing, to recorders or MIDI controllers. If the state changes, Våg is
  silenced and closed at once (`BreakPass.revoke`).
- It opens silent, and sounds only after a press. Pause, a lost audio focus or unplugged headphones silence it, and it never
  starts again by itself. MIDI is left out.
- Two large red BREAK OVER? EXIT HERE! buttons are always in sight: at the top and bottom, or left and right when the phone lies down.
  They stop all sound and lead to Liuku's start, where a recorder is found with one press.
- The project is kept between breaks in `files/vag/session.vag`. The pass is never saved, so after a restart of the process Våg closes.
- The metronome clicks on each beat, higher on the first. It is only heard, and is never recorded, saved or exported.
