# Liuku – product specification

Version 0.3, 2026-12-30. Input for Claude Code.

Liuku is an Android app that shows and controls a Zoom F8n Pro field recorder over Bluetooth LE, using an M-VAVE SMC-Mixer (USB MIDI) as the physical fader surface. It is used by a solo production sound mixer during film takes.

## How to read this document

- **[D]** = decided by the product owner. Do not change without asking.
- **[P]** = proposed default, not yet confirmed. Implement it, but keep it easy to change.
- **[V]** = must be verified on real hardware before the app relies on it.
- Section 15 lists open questions. Ask instead of guessing when one of them blocks you.

## 1. Design principles

1. **[D]** Simple menus. It must be hard to do something wrong and quick to find the right thing.
2. **[D]** Spatial mapping. The position of a control on screen follows the position of the matching physical control. Channels never change place because of their state. The zoomed view (5.2) is the only exception.
3. **[P]** The recorder is the single source of truth. The UI shows a new state only after the recorder has confirmed it, never because a button was pressed.
4. **[P]** Stale data must never look live. An unknown value is shown as unknown, not as the last known number.
5. **[P]** Colour is never the only carrier of meaning. Add a number, letter, icon or shape.
6. **[P]** One tap for actions that must not be missed. Press and hold for actions that can destroy or end something.

## 2. Name and identity

- **[D]** App name: **Liuku**. Finnish for "slide, glide"; the first half of *liukusäädin*, "fader".
- **[D]** Main domain: `liuku.app`. `liuko.app` redirects to it (planned, not registered yet).
- **[P]** Package name: `app.liuku`. It cannot be changed after publication on Google Play.
- **[P]** Play Store title, max 30 characters: `Liuku: Recorder MIDI Mixer`.
- **[P]** Do not use "Zoom", "F8" or "F8n" in the app name or icon. In the description: "Works with Zoom F8n Pro. Not affiliated with Zoom Corporation."

## 3. System overview

```
SMC-Mixer --USB MIDI--> Android phone/tablet --Bluetooth LE--> Zoom F8n Pro
```

- **[D]** The phone or tablet is the USB host for the mixer and the BLE central for the recorder. No other computer is involved.
- **[D]** Runs on phones and tablets. On a tablet the on-screen keyboard is used for notes.
- **[P]** Other recorders (Tascam, Sound Devices MixPre) may come later. Put all recorder code behind a `RecorderDriver` interface that reports its capabilities, so the UI can hide what a recorder does not support. Implement only the F8n Pro driver now.
- **[P]** Also build a **simulated driver** with fake meters, takes, battery and connection loss. The whole UI must be testable without hardware.

## 4. Main screen

Layout from top to bottom. **[P]** Everything must fit without scrolling on a 360 x 800 dp portrait screen; the channel area takes the remaining height.

1. **Icon row** (4.3)
2. **Recording bar**
   - **[D]** Timecode is small. It must not take much space.
   - **[P]** Large value: elapsed time of the current take, as proof that recording is running. Also scene and take.
   - **[P]** The bar turns red only when the recorder has confirmed recording.
3. **Channel area** (5)
4. **Four mark buttons [D]:** Circle, NG, Room tone, False take (6)
5. **REC/STOP zone** (4.1)
6. **Information row** (8)

### 4.1 REC and STOP

- **[D]** Smaller but clear buttons, surrounded by dark empty space, so that a slanted press on another button cannot hit them.
- **[P]** The dark space is a dead zone: touches there do nothing. Disable Android's automatic touch-target expansion for these two buttons.
- **[P]** REC and STOP sit at opposite ends of the zone. Visible size 56 dp, never below 48 dp. At least 30 dp of dead space on all sides.
- **[P]** REC is round and red, STOP is square and light, so shape alone tells them apart.
- **[P]** REC: single tap. STOP: press and hold for 0.5 s (instant, 1 s and 2 s in the settings), with a visible fill. Releasing early cancels.
- **[P]** The zone is dark in all themes.
- **[P]** If the recorder has not confirmed recording within 1.5 s after REC, show a clear "REC not confirmed" warning. Do not resend REC automatically.
- **[P]** If the mixer has transport buttons, the same rules apply there: REC is direct, STOP must be held.

### 4.2 Bottom edge

- **[D]** The Android gesture area at the bottom may contain information only, nothing interactive. Respect the system gesture insets.

### 4.3 Icon row

**[D]** One row of symbols at the very top, without text, in this order:

| # | Symbol | Opens |
|---|---|---|
| 1 | Ear with crackling sound waves | Disturbance timeline (7) |
| 2 | Paper and pen | Notes (7.5) |
| 3 | Folder, greyed out until it works (0.11.0) | SD card. Before that the half-filled circle, for the appearance |
| 4 | Gear | Settings (10.2) |
| 5 | Clapperboard | Digital slate (11) |

- **[P]** The ear and the pen replace the earlier Note button on the main screen. The freed space goes to the channel area.
- **[P]** Touch targets at least 48 dp. Every icon has a content description for screen readers.
- While recording, the folder is visibly locked, and the gear shows only the appearance (0.11.0). The others always work.
- **[P]** The ear shows a small badge with the number of disturbances that have no source yet.

## 5. Channels

### 5.1 Channel strip

**[D]** Every channel strip shows: fader position, pan, armed state, PFL state. Solo was also requested; see the protocol limit in 12.4.

- **[P]** Also: channel number (most prominent), track name, level meter next to the fader.
- **[P]** Armed = red "R". PFL = yellow "PFL".
- **[D]** Channels 1–8 have rainbow colour coding, used everywhere a channel is shown.
- **[P]** Always print the channel number with the colour. Use the channel colour only for the channel number and disturbance bars, because red and yellow already mean armed and PFL.
- **[P]** Suggested colours, 1 to 8: `#E24B4A`, `#EF7F1A`, `#E8C020`, `#639922`, `#17B0A8`, `#378ADD`, `#6A5FD0`, `#D4537E`.
- **[P]** R and PFL are touch buttons only when they are at least 48 dp wide. Otherwise they are indicators, and a tap on the strip opens that channel in a large view.

### 5.2 Channel views

- **[D]** Default: all eight channels are visible, unarmed ones greyed out in place.
- **[D]** The user can choose between:
  - **1 x 8:** one row, like the faders on the SMC-Mixer
  - **2 x 4:** two rows, 1–4 on top and 5–8 below, like the knobs on the F8n Pro
- **[D]** Alternative: **Armed**, a zoomed view where only the armed channels fill the screen. Example: 1, 4, 5 and 8.
- **[P]** Switch in the appearance panel (10.1), not in settings. Remember the last choice.
- **[P]** In the Armed view, warn if a hidden channel has signal, and show a hidden channel for about 2 s if its physical fader is moved.
- **[P]** Never re-arrange channels during a take.

### 5.3 Greyed-out channels

- **[D]** A greyed-out channel shows the text "Empty", so the user understands why it cannot be used.
- **[P]** Show "Empty" when there is no signal, and "Not armed" when the channel has signal but is not armed. "Empty" on a connected microphone would hide a real mistake.

### 5.4 Mixer mapping

- **[D]** Faders never follow the visible channels. Fader 1 is always channel 1, up to fader 8 = channel 8. The user labels the mixer with tape and marker, and the labels must always stay true.
- **[D]** Other controllers can be taught in Settings (0.7.0). Ignore the mixer's bank buttons.
- **[P]** The mixer's faders are treated as non-motorised. Use soft takeover: a fader has no effect until it passes the recorder's current value. Show the physical position as a ghost mark while it does not match.
- **[P]** On connection or reconnection, send no fader values until each fader has been picked up.

## 6. Mark buttons

| Button | Effect | When |
|---|---|---|
| Circle | Sets the recorder's own circle flag | Any time [V] |
| NG | Text in the take's note field | Queued until STOP if the recorder refuses during recording [V] |
| Room tone | Text in the take's note field | Same as NG [V] |
| False take | Moves the last take to the recorder's FALSE TAKE folder | **[D]** Press and hold for 3 s. **[P]** Only after STOP |

- **[D]** False take must be held for 3 s, to reduce the risk of touching it by mistake.
- **[P]** Show a visible fill during the 3 s, cancel on early release, vibrate once when done. A short tap only shows "Hold 3 s".
- **[P]** Circle, NG and Room tone can be undone with a second tap.
- **[P]** No way to trigger False take over Bluetooth is documented so far [V]. Fallback: mark the take as a false take in the app and the sound report, and state clearly that the file was not moved.

## 7. Notes and disturbance timeline

Purpose **[D]**: mark *where* a disturbance happened immediately, and describe *what* it was later, when there is time.

### 7.1 Timeline

- **[D]** The ear icon opens a timeline of the current recording.
- **[D]** Tap = a point. Drag = a range.
- **[D]** Markings must never cover or black out the waveform.
- **[D]** Overlapping disturbances are shown as separate lines.
- **[P]** Lines are placed below the waveform, automatically assigned to lanes, like clips in an editor.
- **[P]** The waveform is drawn from stored meter levels. The app receives no audio.
- **[P]** A "Mark now" button places a point about 2 s back, to compensate for reaction time.
- **[P]** Show the last 60 s by default, with a button for the whole take.
- **[P]** The view must not scroll or rescale while a finger is on the timeline.
- **[P]** STOP must be reachable from this screen as well.

### 7.2 Disturbance list

- **[D]** Each disturbance has a row of icons for the sound source (not a dropdown), and a small arrow at the far right that opens the channel picker.
- **[P]** Six icons: aircraft, traffic, clothing rustle, bang, talking, wind. Free text is available in addition.
- **[D]** The colours of the affected channels are visible in the overview.
- **[P]** Show how many disturbances have no source yet. Collapse completed ones to one line.

### 7.3 Channel picker

- **[D]** Two rows of four: 1–4 on top, 5–8 below, matching the F8n Pro knobs.
- **[D]** Only armed channels can be selected. The others stay in place, greyed out, with the text from 5.3.
- **[D]** Enough space between buttons to avoid mis-taps.
- **[D]** An "OK" button makes it clear what to do next. A tap anywhere outside the picker does the same thing.
- **[P]** Each selection is saved immediately, so OK and tapping outside only close the picker. The closing tap must not also activate what is underneath.
- **[P]** Gaps and greyed-out channels are dead areas: they neither select nor close.
- **[P]** Dragging across several channels selects them; starting on a selected channel deselects.

### 7.4 Storage

- **[P]** Store disturbances in the app with take name, timecode, source and channels. Include them in the exported sound report. The recorder's note field is too short for them.
- **[P]** Later version: export as a marker list for editing software; suggest channels automatically from level jumps, clearly shown as suggestions.

### 7.5 Notes

- **[D]** The paper-and-pen icon opens notes. This is separate from disturbances.
- **[P]** Shows the note for the current take first, then the list of earlier takes with their marks and notes. This is also the take list.
- **[P]** Show how many of the recorder's 40 characters are used. Longer text is kept in the app and in the sound report.

## 8. Information row

**[D]** One row at the very bottom, information only, in this order:

**time left – mixer – Bluetooth symbol – F8n battery – phone battery**

### 8.1 Escalating signals

| Level | Appearance | Time left | F8n battery | Phone battery |
|---|---|---|---|---|
| 0 | Dim | > 1 h | > 50 % | > 50 % |
| 1 | Brighter | ≤ 1 h | ≤ 50 % | ≤ 50 % |
| 2 | Bold | ≤ 30 min | ≤ 25 % | ≤ 25 % |
| 3 | Bold red | ≤ 15 min | ≤ 10 % | ≤ 15 % **[P]** |
| 4 | Blinking | ≤ 5 min | ≤ 5 % | ≤ 10 % |

- All values are **[D]** except where marked. The phone blinks earlier because an old phone battery can drop quickly from 10–15 %. Its level 3 was moved to 15 % so that the step still exists.
- **[D]** Always show the exact number.
- **[D]** Blinking alternates between red text on black and black text on red.
- **[P]** Exactly one full cycle per second. Never more than three flashes per second (photosensitive epilepsy).
- **[P]** The row is dark in all themes, so that "brighter" always works.

### 8.2 The items

- **Time left:** **[P]** use the card that runs out first. Show a dash when unknown.
- **Mixer:** **[D]** battery level if it can be read, otherwise connected, or a broken-connection symbol if the mixer cannot be reached. The manual describes no battery value over MIDI, only a flashing shift button, so plan for connected/broken.
- **Bluetooth:** see section 9.
- **F8n:** **[D]** battery percent, or a broken-connection symbol. **[P]** On DC or external power, show voltage instead, because the percentage may be misleading.
- **Phone:** **[D]** percent, green when charging. **[P]** If the level falls while charging, keep the escalation. The mixer draws power from the phone.

## 9. Bluetooth link quality

**[D]** The user must get a warning *before* the connection to the F8n is lost.

### 9.1 What to measure

**[P]** Combine two measurements:

1. **RSSI**, from `BluetoothGatt.readRemoteRssi()`, about twice per second. The unit is dBm, always negative; closer to zero is stronger. Single readings vary by about 10 dB when people move, so never use one reading alone. Use the **best value during the last 3 s**. If even the best value is poor, the link is poor.
2. **Data age**, the time since the last level-meter frame. The recorder sends them less than 100 ms apart. Gaps mean that packets are being resent, which is the most direct sign that the link is failing. Verify that the stream also runs while the recorder is stopped [V].

The worse of the two measurements decides the state.

| State | Best RSSI in 3 s | Data age | Symbol |
|---|---|---|---|
| Good | ≥ -70 dBm | < 0.5 s | Blue |
| Weak | -70 to -80 dBm | gaps ≥ 0.5 s | Amber |
| Critical | < -80 dBm | gaps ≥ 1 s | Red, blinking |
| Lost | – | disconnected, or no data for 5 s | Crossed out |

- **[D]** Small blue Bluetooth symbol when connected to the F8n. The colour changes with signal quality. Crossed out when there is no contact.
- **[P]** Hysteresis: get worse immediately, but improve only after 3 s and at least 5 dB above the threshold. This prevents flicker.
- **[P]** Do not show a percentage. Vibrate once when the state becomes Critical and once when it becomes Lost.
- **[P]** All thresholds are starting values in one config file. Calibrate them with a walk test: log RSSI and data age, walk away until the link drops, also with a body between phone and recorder.
- Put RSSI reads in the same serial queue as all other GATT operations.

### 9.2 Lost connection

- **[D]** All channels are toned down, the background is tinted red, and a semi-transparent crossed-out Bluetooth symbol lies over the channels.
- **[D]** The crossed-out symbol also appears in the information row. This redundancy is intended; it helps the user understand the fault faster.
- **[P]** Text: "No contact. The recorder may still be recording."
- **[P]** Meters are emptied. Time left and F8n battery show unknown. REC and STOP are inactive and say so.
- **[P]** "Mark now" and the timeline keep working, with timecode extrapolated from the phone clock.
- **[P]** Reconnect automatically at once. The protocol document describes a 300 s advertising window, after which Bluetooth must be re-enabled in the recorder's menu. Show a countdown, then the instruction [V].
- **[P]** After reconnection, read all state again before the screen becomes live.
- **[D]** With several recorders (decided 2027-01-01): only the lost recorder is marked, with "may be recording" if it was recording when last heard.
  REC and STOP go on working for the others. REC is never sent late to a recorder that comes back. With one recorder nothing changes.

## 10. Appearance and settings

### 10.1 Appearance panel

- **[D]** Switch between black and white background.
- **[P]** Third theme: red for darkness. The rainbow colours do not work there, so numbers and shapes must be enough.
- **[D]** At the top of the settings since 0.11.0, and can be reached during a take. Two rows of icons: theme (black, white, red) and channel view (1 x 8, 2 x 4, Armed).

### 10.2 Settings

- **[D]** Settings for the digital slate, shown as symbols instead of text, so that they need no translation:
  - type of tone
  - volume
  - length of the tone
  - white text on black background, or black text on white background
- **[D]** Four sounds, and three steps each for length (40, 80, 160 ms) and volume (25, 50, 100 %) (0.7.1). A tap on a choice plays it as a preview.
- **[P]** Also in version 1: STOP hold time.
- **[P]** Settings, except the appearance, are locked while recording. A preview tone would otherwise end up in the take.
- **[P]** Good defaults without a setting in version 1: keep screen on, automatic reconnection, vibration at confirmed start and stop.
- **[P]** Not in the app: sample rate, file format, format card. Deleting folders is planned (LIUKU.md, 0.11.0). Phantom power is shown but cannot be changed (see LIUKU.md, 0.4.0).
- **[P]** Use symbols where they are clear. Put all remaining UI text in string resources, English first, Swedish second.
- **[D]** The app starts in English whatever the phone's language is. Other languages are chosen in the settings (0.7.2).

## 11. Digital slate

**[D]** The clapperboard icon opens a full-screen digital slate that is held in front of the camera.

### 11.0 Unplug picture

- **[D]** When the clapperboard icon is tapped, show a picture of the cable being pulled out of the phone, to make it clear that it can be removed.
- **[P]** A short looping animation without text: phone, cable moving out, green check mark. It must work in all themes and be drawn for this app.
- **[P]** Show it only when a cable is connected. Otherwise go straight to the slate.
- **[P]** The slate opens by itself as soon as the cable is removed. A tap anywhere on the picture opens the slate with the cable still connected, for example on a stand or a power bank.
- **[P]** Removing the mixer changes nothing in the recorder: levels stay where they were and recording continues. The app must not send any fader value when the mixer disappears.
- **[P]** After BACK, if the mixer was connected before, show the reverse picture (cable going in) in place of the mixer item's normal state until it is connected again. It does not block anything.

### 11.1 Content

- **[D]** Timecode from the F8n in large digits.
- **[D]** Space for film title, scene, take and the other fields normally found on a slate.
- **[P]** Fields: production, scene, take, roll, director, camera, date, frame rate. Scene, take and frame rate are filled in from the recorder; the rest are remembered. All can be edited.
- **[P]** A small red "REC" sign only while the recorder has confirmed recording, so the slate also proves that sound is rolling.

### 11.2 Layout

| | Portrait | Landscape |
|---|---|---|
| CLAP area | Bottom | Right |
| BACK area | Top | Left |
| Zebra stripes | Both long sides | Both long sides |

- **[D]** CLAP is a large touch area, labelled "CLAP" in slightly grey text. The person holding the phone may not see where they press.
- **[D]** BACK is labelled "BACK" in the same style. It is a small button, so that it is not touched by mistake.
- **[P]** BACK is about 64 x 48 dp, the smallest size that is still easy to hit. Its area is about 72 dp deep, much less than CLAP, and everything around the button is a dead zone. The space gained goes to the timecode.
- **[D]** Classic black-and-white diagonal zebra stripes run along both long sides. The phone is usually held around the middle, and the stripes give the fingers room without covering the content or touching anything.
- **[P]** The stripes are dead zones. A touch that starts on a stripe is ignored even if it slides out, and does not block a simultaneous press on CLAP.
- **[P]** Colours follow the slate setting in 10.2, not the app theme. Maximum screen brightness while the slate is open, then restore.

### 11.3 Behaviour

- **[D]** Pressing CLAP, or a volume key, plays a short, loud tone from the speaker and freezes the timecode.
- **[D]** Pressing again (CLAP or volume key) restarts the timecode from the F8n's timecode.
- **[D]** BACK returns to the main screen.
- **[P]** Ignore new presses for 0.8 s after a clap, so that a bounce does not unfreeze it.
- **[P]** Invert the screen for two frames at the same moment as the tone. The clap is then visible in the picture and audible in the sound, so the clip can be synchronised even if the timecode is wrong.
- **[P]** React on touch-down, not on release.
- **[P]** Volume keys do not change the volume here. Play the tone at the volume chosen in 10.2 through the built-in speaker, regardless of the phone's current volume, then restore it. Never route it to headphones.
- **[D]** Default sound: 1 kHz, 80 ms, the standard in many places. Alternatives: 3 kHz, a sweep from 2 to 4 kHz for when the others are not heard, and a classic clapper (0.6.3).
- **[P]** Save every clap in the app with take name and frozen timecode, and list it in the sound report.
- **[P]** Do not rotate the screen while the timecode is frozen.

### 11.4 Accuracy

- The recorder sends timecode every 60–90 ms, which is more seldom than one video frame, and Bluetooth adds delay. **[P]** Never draw received values directly. Run a local clock at the recorder's frame rate, and lock its offset to the samples with the *shortest* delay.
- **[P]** Correct slowly. The display must never jump or run backwards while visible.
- Read frame rate and drop-frame from the recorder. Do not hard-code them. The user can set the rate by hand if that fails (0.5.0).
- **[D]** Show the error in ms and in frames, the frame rate with a sign for its source, and, after time without contact, a report on how far the phone's clock has drifted (0.5.0).
- **[P]** Compensate for speaker latency, so that tone, flash and frozen value refer to the same moment. Measure the latency per device [V].
- **[P]** Calibration: film the phone and the F8n display together, compare frame by frame, and enter a fixed offset in frames [V].
- **[P]** Target: within ±1 frame. If this cannot be reached, keep the slate and use tone and flash for synchronisation.

### 11.5 Interaction with the rest of the app

- **[P]** The phone must normally be unplugged from the mixer to be used as a slate (11.0). In slate mode, a missing mixer gives no alarm. Soft takeover (5.4) applies when it is plugged in again.
- **[P]** If the Bluetooth link is lost, the local clock continues and a small crossed-out Bluetooth symbol is shown. No red overlay on the slate. A phone clock can drift about one frame in half an hour.
- **[P]** Hide the system bars. Android's back gesture must not leave the slate; only BACK does. The 4.2 rule applies to the main screen; CLAP may extend to the edge, but must also work when pressed well above it.
- REC and STOP are not on this screen.

### 11.6 Second phone as slate

- **[P]** Later version, not required for version 1. A second phone with Liuku runs only the slate, so that the main phone stays connected to the mixer.
- **[P]** The second phone does not connect to the recorder. The main phone relays timecode offset, frame rate, scene, take and REC state to it, over a direct Bluetooth or local Wi-Fi link between the phones.
- **[P]** Send the clock offset, not a stream of timecode values. The second phone runs its own clock (11.4) and stays correct for a long time if the link drops.
- **[P]** Pairing by QR code. Claps made on the second phone are sent back and saved with the take.
- **[P]** Keep the slate module independent of the recorder driver, so that this can be added without rewriting it.

## 12. F8n Pro protocol facts

Source: <https://github.com/Ashtry197/zoom-f8-ble-protocol>. Read it before writing the driver. It is based on **one unit with firmware 1.20**; F8 and F8n are untested. "Confirmed" below means confirmed in that document, not by us.

### 12.1 Connection

- No pairing or encryption.
- Handshake: 38 frames in strict order, 120–150 ms apart. An incorrect handshake makes the recorder silently refuse commands ("Controlled by Bluetooth device").
- Connection interval 30 ms, supervision timeout 5 s. Android can therefore report a loss several seconds late.
- Hold one connection for the whole session.
- The advertisement is static: service UUID and name only, no timecode or status. Live data is sent only to a connected client, after notification subscription, handshake and stream subscriptions.
- The recorder stops advertising while a client is connected. A second simultaneous connection is inferred to be impossible, not tested [V].
- F8 Control mode (used by this app) and UltraSync BLUE cannot be used at the same time on the recorder.

### 12.2 Data from the recorder

| Data | Opcode | Notes |
|---|---|---|
| Level meters | `0x83` | Less than 100 ms apart, 14 slots |
| Limiter / clip | `0x84`, `0x85` | Meaning derived from the app, not observed |
| Rolling indicator | `0x86` | Ticks once per second while recording **or playing**, holds when stopped. Use this to detect STOP |
| Record start | `0x92` | Sent once at start, never at stop |
| Battery | `0x88` | Voltage (0.1 V units), percent, source type (0 = DC, 1 = EXT, 2 = AA; derived) |
| Time left | `0x89` | Per card slot. Sentinel values mean unknown |
| Armed mask | `9B 00` -> `0x9C` | Channel n is armed if bit 2n is set. Ask again after menu writes and reconnection |
| Take name | `BF` | Pushed when the take changes |
| Timecode | `0x87` | Enable with `8E 01 01`. Frame `87 04 <ff> <ss> <mm> <hh>`, every 60–90 ms, also when stopped. `0x7F` = no value. Read-only |
| Timecode rate | `93 00` -> `94 02 <source> <rate>` | Source 1 = internal, 2 = external. Rate 0–6: 23.976, 24, 25, 29.97 ND, 29.97 DF, 30 ND, 30 DF. Derived; one frame observed |

### 12.3 Commands

| Function | Opcode | Notes |
|---|---|---|
| REC / PLAY / STOP | `A2`/`A3` keys `0x00`/`0x01`/`0x02` | Confirmed |
| Arm track | `A2`/`A3` keys `0x0C`–`0x13` | Confirmed. The first key press after connecting can be dropped, so check the mask |
| Trim | `A1` sub `0x00`/`0x03` | 0–65 |
| Pan | `A1` sub `0x01`/`0x04` | 0–200, 100 = centre |
| Fader | `A1` sub `0x02`/`0x05` | Inputs 0–121 |
| Circle | `A1 02 22 <0/1>` | Derived from the app |
| Note | `E5` to leaf `0x0043` | Max 40 characters |
| Track name | `E5` to `0x0050` (track 1) | Max 16 characters; other tracks inferred |

Characters not allowed in notes: full stop, slash, colon, quotation mark. Å, Ä and Ö are untested [V].

### 12.4 Limits

- **Solo:** the document states that there is no solo command. Per-channel monitoring exists only as PFL keys. Show PFL, and do not draw a solo indicator that the app cannot verify.
- **Cue marks in the file:** the official app has no way to add them, and the document advises against sending such frames. Keep markings in the app.
- **False take:** not found in the parts of the document reviewed so far.
- **Phantom power:** writes are ignored.

## 13. Technical requirements

- **[P]** Kotlin, Jetpack Compose, minimum Android 8 (API 26).
- **[P]** Foreground service of type connected device, so that Android does not stop the connection. Guide the user to disable battery optimisation.
- **[P]** Runtime permissions for Bluetooth scan and connect, and for notifications.
- **[P]** One serial queue for all GATT operations. Priority: STOP, REC, other commands, fader values, RSSI. Merge fader moves and send only the latest value.
- **[P]** Save markings and notes to a local database immediately. A crash must not lose them.
- **[P]** Keep a log of raw frames, connection state, RSSI and data age, with an export function.
- Use the Android MIDI API for the USB mixer. Verify its mode and messages on hardware [V].
- Test phone charging through a USB-C hub with PD passthrough while the mixer is connected [V].
- Recommended field setup: airplane mode with only Bluetooth on.

### Legal rules for the code

- Write all code from scratch. Do not copy code, icons, texts or layouts from Zoom's F8 Control app.
- Check the licence of the protocol repository before using anything from it in a commercial product. Record where each protocol fact comes from.
- Prefer own Bluetooth captures over facts marked as derived from the app or firmware.

## 14. Suggested build order

1. Project setup, `RecorderDriver` interface, simulated driver.
2. Main screen with all channel views, information row and connection states, on simulated data.
3. BLE read-only: handshake, meters, transport state, armed mask, battery, time left.
4. REC, STOP, Circle, note writes.
5. USB mixer with soft takeover.
6. Disturbance timeline and channel picker.
7. Digital slate, including timecode and speaker calibration.
8. Walk test, calibration, long-duration test, sound report export.

### Acceptance tests

- The screen never shows recording when the recorder is stopped, or the reverse, for more than 2 s with a working link.
- 200 random touches in the dead zone around REC and STOP trigger nothing.
- In a walk test, the state becomes Weak or Critical before the link is lost.
- Moving a mixer fader never causes a level jump, including after reconnection.
- A two-hour recording with the screen on: no lost connection within normal range, no lost markings.
- Slate: in 20 filmed claps, tone, flash and frozen timecode agree within ±1 frame.
- Slate: 100 grips around the middle of the phone trigger neither CLAP nor BACK.
- With the phone killed during a take, the recorder keeps recording and all markings exist after restart.

## 15. Open questions

1. Is the half-filled circle right for appearance, and should it hold both theme and channel view (10.1)?
2. Can False take be triggered over Bluetooth?
3. Does the recorder accept Circle, notes and track names during recording?
4. What do the mixer's rotary encoders and buttons control? Proposal: encoders = pan, buttons = arm and PFL. Trim is risky during a take.
5. Which mixer button is "Mark now"?
6. At which voltages should an externally powered F8n warn?
7. Is the recorder's firmware version 1.20? If not, compare its behaviour with the document.
8. Is the package name `app.liuku` final?
9. How large is the timecode error on the slate in practice, and does it vary between phones?
10. Should the slate support a tail slate (held upside down)?
