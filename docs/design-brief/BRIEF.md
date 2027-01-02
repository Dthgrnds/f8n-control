# Liuku: design brief

Version 21, 2027-01-02. Describes Liuku 0.11.1.

**New since version 20:** nothing to draw. Die hard mode is released in 0.11.1, as experimental.

**New since version 19:** Die hard mode (S-21, pictures 65 and 66), a page under the gear icon with a chart.

**New since version 18:** a folder icon has taken the half circle's place in the icon row, for the SD card (S-20, picture 63). It is under construction: greyed out, and nothing in it works. The appearance (S-06) is now the top of the settings, and the gear can be opened during a take, with only the appearance in it (pictures 11 and 64). A small arrow shows when a panel has more below. Pictures that are not mentioned here still show the half circle.

**New since version 17:** the red buttons in Våg have new words (S-19, pictures 61 and 62).

**New since version 16:** an Easter egg, the groovebox Våg, which has its own look (S-19, pictures 60 to 62).

**New since version 15:** `controllers.html` and `controllers.csv`, tables of what each fader, knob and button does on each of 22 MIDI controllers, for drawing one picture of each. The app itself has not changed.

**New since version 14:** "Listen to a recorder", opened from the settings. It is a full screen of its own in five parts: before you begin, choose recorder, five steps, report ready, and the report itself (pictures 52 to 57). "Teach the controls" now has ready-made layouts (pictures 58 and 59).

**New since version 13:** several recorders with one REC button, experimental. The screens M-01 to M-05 in `multi-recorder.html` are now built (pictures 44 to 51), and the questions there to the product owner are answered. When the row of recorders leaves too little height, 2 x 4 channels become 1 x 8. Try it in `emulator.html`: "Add three simulated F2-BTs".

**New since version 12:** a choice of language in the settings, above Updates: English, which is the default, and Svenska. Each language is written in its own name (S-07, picture 41).

**New since version 11:** length and volume of the slate's sound, and the connection has moved up in the settings (S-07, picture 19). One new message, for recorders the app does not support.

**New since version 9:** 1 kHz is the default sound of the clap, and there is a fourth choice, a classic clapper.

**New since version 8:** a question at the top of the settings, "Check for updates?", with Yes and No, until it is answered (S-07, picture 42).

**New since version 7:** the final app icon, with rules in `icon-rules.pdf` (in Swedish). The logo in the app now uses the lettering from the icon.

**New since version 6** (which described 0.5.1): the app looks for updates. A blue dot on the gear, a box at the top of the settings and two buttons at the bottom (S-07, picture 41).

**New since version 4** (which described 0.4.0):

- The slate shows the error in ms and in frames, on two lines (pictures 21, 22, 38).
- The frame rate stands in a small frame of film, with a sign for where it comes from: C-15 below S-12 (picture 40).
- The logo with the version number stands at the lower left of the slate and the upper right of the settings.
- The slate text form also has the frame rate and the drift report (picture 39).

This file is written for a UI designer and for an AI assistant working with the designer. It can be read from start to end, or looked up by ID: screens are `S-01`…, components `C-01`…, rules `R-01`…, known problems `P-01`… and open questions `Q-01`….

## Contents

1. How to use this package
2. The product in one minute
3. The user and the situation
4. Words you need to know
5. Design principles and why they exist
6. What is fixed and what you may change
7. Structure and navigation
8. Screens
9. Rules that apply everywhere
10. Components and their states
11. Visual foundation as it is today
12. Sizes and layouts
13. Typical working situations
14. Known problems in the present design
15. Open questions
16. What to deliver
17. Texts for an AI assistant

---

## 1. How to use this package

| File | Content |
|---|---|
| `BRIEF.md` | This document |
| `screens/` | 59 numbered pictures, all from the Android app except 23, which is from the demo |
| `emulator.html` | The whole app in a web browser, with a simulated recorder. Open the file; no installation. **Try this before you design.** Press "What is this?" and tap any part to have it explained |
| `tokens.json` | All colours, sizes and text sizes in use |
| `strings.csv` | The app's texts in English and Swedish. |
| `icons/` | The 45 present symbols as SVG |
| `app-icon.png` | The app icon, new in 0.6.1 |
| `multi-recorder.html` | Spec for several recorders with one REC button, with sketches. Built in 0.8.0, and experimental. Open it in a web browser |
| `icon-rules.pdf` | The rules for the icons, in Swedish |

### Labels

Every important statement has a label. They matter: they say how free you are.

| Label | Meaning |
|---|---|
| **FIXED** | Decided by the product owner. Do not change it. If you believe it is wrong, say so and explain, but deliver a design that follows it |
| **SUGGESTED** | A default that works and has a reason. You may propose something better if the reason is still met |
| **FREE** | Nobody has designed this properly. Your judgement decides |

And for how far each part has come:

| State | Meaning |
|---|---|
| **BUILT** | Exists in the Android app |
| **PREVIEW** | Can be tried in the demo only, not yet in the app. Easiest to change. Nothing has this label in version 4 |
| **PLANNED** | Described, but cannot be tried yet |

The app has not been used on a real film set yet, and does not yet connect to a real recorder. What is written here about behaviour on set is reasoning, not test results.

If a picture and this text disagree, the text is right.

**About the reasons:** the FIXED points are the product owner's decisions. The SUGGESTED points, many of the "why" texts, the description of the user in section 3 and the examples in section 13 were worked out from the specification with the help of an AI. The product owner can correct them from experience. Ask when something is important for your design.

---

## 2. The product in one minute

Liuku is an Android app for a person who records sound on a film set. It is a **remote control and display** for a professional field recorder, the Zoom F8n Pro. The recorder hangs in a bag or stands on a cart; the phone is in the hand or on a stand.

```
USB fader mixer  --cable-->  Android phone or tablet  --Bluetooth-->  recorder
(M-Vave SMC-Mixer)           (Liuku)                                  (Zoom F8n Pro)
```

- The recorder records the sound. **The app never receives any audio.** It receives levels, states and timecode, and sends commands.
- If the phone dies, the recorder goes on recording. If the app shows something wrong, a take can be lost. So **truthfulness matters more than beauty**.
- The mixer is a small box with eight physical faders. It is optional.

The app does five things:

1. Shows whether the recorder is recording, and how all eight channels are doing.
2. Starts and stops recording.
3. Marks takes: good, not good, room tone, false take.
4. Keeps track of disturbances and notes: what went wrong, when, on which microphone.
5. Works as a digital slate (clapperboard) in front of the camera.

**The name:** *Liuku* is Finnish for "slide, glide", the first half of *liukusäädin*, "fader".

---

## 3. The user and the situation

One person, working alone as production sound mixer. They often hold a boom pole at the same time.

| Circumstance | What it means for the design |
|---|---|
| Eyes are on the actors, the boom and the frame, not on the phone | State must be readable in a glance, also at arm's length and in the corner of the eye |
| One hand is free, sometimes in a glove, cold or wet | Large targets, wide gaps, no precise gestures, nothing important that needs two fingers |
| The set is silent during a take | The app must never make a sound then. Feedback is visual or a short vibration |
| Sunlight at noon, darkness on a night shoot | Three themes: black, white and red |
| Light from the screen can disturb the picture or other people | Dark areas stay dark; red theme for darkness |
| Stress, and often waiting for one second that must not be missed | REC is one tap. No dialog may ever stand between the user and REC |
| Long days | Batteries, card space and Bluetooth must warn in good time |
| A mistake cannot be repaired afterwards | Actions that end or destroy something must be held, not tapped |

**The user is an expert.** They know the trade words. The app should not explain what a channel is, but it must be completely clear about what is happening right now.

---

## 4. Words you need to know

| Word | Meaning |
|---|---|
| Take | One recording of one shot. Numbered: Scene 12A, Take 4 |
| Channel | One microphone input. The recorder has eight, 1–8 |
| Armed | The channel will be recorded. Shown with a red **R**. An unarmed channel is heard but not recorded |
| Fader | The channel's level control |
| Trim | Input sensitivity, set before the fader. Rarely touched during a take |
| Pan | Position between left and right. L100 – C – R100 |
| Meter | Shows how loud the signal is right now |
| PFL | "Pre-fade listen": listening to one channel alone in the headphones. Yellow |
| L/R, MAIN, SUB | The recorder's three output levels |
| Boom | Microphone on a pole |
| Lav | Small microphone hidden in clothes. Rustles when cloth moves |
| Plant | Microphone hidden somewhere on the set |
| Room tone | Recording of the empty room's sound, needed in editing |
| Circle | A circled take is a good one that the editor should use |
| NG | "No good" |
| False take | A take that should not count. The recorder can move it to a separate folder |
| Timecode (TC) | Clock shared by camera and recorder, `hours:minutes:seconds:frames`. Used to match picture and sound |
| Frame | One picture: 1/25 second at 25 fps |
| Slate, clap | The board filmed at the start of a take. Its "clap" gives a visible and audible point for matching picture and sound |
| dB | Level. 0 dB is the fader's normal position; negative is lower |

---

## 5. Design principles and why they exist

Suggested order when two of them conflict: truthfulness first (R-01, R-02), then safety against mistakes, then looks.

**R-01. Never lie. (SUGGESTED, but the whole app is built on it: change only after talking to the product owner)**
The recorder is the only truth. The app shows "recording" only when the recorder has *confirmed* it, never because the button was pressed.
*Why:* a user who believes that sound is rolling when it is not loses the take.
*For you:* a pressed button needs its own look ("pressed, waiting"), different from the confirmed state. Do not animate straight to the end result.

**R-02. Old data must never look live. (SUGGESTED, but the whole app is built on it: change only after talking to the product owner)**
Without contact, values become `–`, meters are emptied and the picture is toned down.
*Why:* a frozen meter looks like silence, and a frozen "REC" looks like a recording.
*For you:* every value needs an "unknown" look.

**R-03. Hard to do wrong, quick to find right. (FIXED)**
Simple menus, few levels.
*Why:* the user has a second, and no attention to spare.

**R-04. Things stay where they are. (FIXED)**
The position on screen follows the position of the real control. Channel 3 is always third, also when it is empty. Nothing moves because its state changes. The only exception is the *Armed* view, which the user chooses.
*Why:* the hand learns positions. The user marks the physical faders with tape and pen, and those labels must stay true.
*For you:* never sort, hide or collapse channels to save space.

**R-05. One tap to start, hold to end. (SUGGESTED)**
What must not be missed is one tap. What ends or destroys is press and hold, with a visible fill and an early release that cancels.
*Why:* a missed REC and an accidental STOP both cost a take.

**R-06. Colour is never alone. (SUGGESTED)**
Every meaning also has a number, letter, icon or shape. REC is round, STOP is square. Armed is an **R**.
*Why:* colour blindness, sunlight, and the red theme, where all colours disappear.

**R-07. Empty space can be a function. (FIXED)**
The dark area around REC and STOP is a dead zone where touches do nothing.
*Why:* a thumb that slides off another button must not start or stop a recording.
*For you:* **this is not wasted space.** Do not fill it.

---

## 6. What is fixed and what you may change

| Area | FIXED | SUGGESTED | FREE |
|---|---|---|---|
| Name, language | Liuku | English first, Swedish second | Tone of the texts |
| Order on the main screen | The icon row on top, information row at the bottom, the four mark buttons, separate REC/STOP zone | The exact order between them (S-01) | Heights, proportions, dividers |
| REC and STOP | Text on the buttons; "hold for 1s" inside STOP in italics; dark dead space around them | 72 dp, 30 dp dead space, round/square, red/light, opposite ends | Surface, pressed look, fill animation |
| Icon row | Six symbols without text, in the given order | 48 dp targets | How the symbols are drawn |
| Channel strip | Shows fader, pan, armed, PFL. Rainbow colours for 1–8 | Number most prominent; name and meter; the exact colours | The whole layout inside the strip |
| Unarmed channels | Stay in place, greyed out, with a text | "Empty" without signal, "Not armed" with signal | How they are toned down |
| Channel views | 1 x 8, 2 x 4 and Armed; outputs on a view of their own | Outputs behind a symbol of their own in the icon row | Layout of each view |
| Themes | Black and white | Red for darkness | Exact colours, depth, type |
| Information row | Content, order, always exact numbers, the warning steps | One blink per second | Symbols, type, spacing |
| Lost contact | Red tint, toned-down channels, a large crossed-out Bluetooth symbol, and also a small one at the bottom | The text | How it is drawn |
| Disturbances | Tap = point, drag = range; never covers the waveform; overlaps on separate lines; source icons in a row, arrow to the channel picker; picker 4 + 4 with OK | Six sources, "Mark now" | Look and layout |
| Slate | Large timecode, film fields, CLAP large and at the bottom, BACK small and on top, zebra stripes along the long sides | Sizes, fields, REC sign, error in ms | Type and composition |
| Slate settings | As symbols, not text: tone, volume, length, colours | Three steps each | The symbols |

Suggested priorities:

1. Make the **channel strip** excellent. It is the most crowded part, and it is shown eight times.
2. Make **recording / not recording / unknown** impossible to confuse, in all three themes.
3. Give the app **one coherent visual language**. The present look was made by a programmer to be correct, not beautiful.
4. Draw **one consistent set of symbols**.
5. Solve the **known problems** in section 14.

---

## 7. Structure and navigation

There is one main screen. Everything else opens on top of it and closes back to it. There are no tabs, no drawer menu and no pages in a row.

```
S-01 Main screen
├── Ear          → S-08 Disturbances ──→ S-09 Channel picker
├── Pen          → S-10 Notes and takes
├── Folder       → S-20 SD card (under construction; locked while recording)
├── Loudspeaker  → S-05 Outputs
├── Gear         → S-07 Settings, with S-06 Appearance at the top
│                    └── while recording only S-06
├── Clapperboard → S-11 Unplug picture → S-12 Slate → S-13 Slate text
└── A channel    → S-04 Large channel

S-15 Finding the recorder takes the place of the channels until there is one
```

| Level | What it covers | How it closes |
|---|---|---|
| Panel (S-06, S-07) | The top of the channel area, with the rest darkened | Same icon again, a tap outside, or Android's back |
| Working area (S-08, S-10) | The whole channel area | Same icon again, the cross, or back |
| In place of the channels (S-04, S-05) | The channel area | The cross. S-04 also with back, S-05 with the loudspeaker again |
| Full screen (S-11 to S-13) | Everything | Only by BACK on the slate |

**R-08. REC, STOP and the marks are never covered**, except by the slate. *Why:* the user must be able to stop from everywhere.

**R-09. A tap that closes something does nothing else.** It must not also press what lies underneath.

---

## 8. Screens

Sizes are in dp, Android's unit (1 dp ≈ 1 px on the 360 x 800 reference screen).

### S-01 Main screen

BUILT. Pictures: `01`, `02`, `03`, `06`, `08`

**Purpose:** see at a glance that everything is in order, and start or stop.

From top to bottom, on a 360 x 800 phone. Everything must fit without scrolling. **The channel area gets all height that is left.**

| # | Part | Height | Component |
|---|---|---|---|
| 1 | Icon row | 52 | C-01 |
| 2 | Recording bar | 60 | C-02 |
| 3 | Channel area | the rest, about 320 | C-03 |
| 4 | Mark buttons | 60 | C-05 |
| 5 | REC/STOP zone | 132, plus empty space below the buttons: about 115 on 360 x 800, up to 154 on tall phones, none on short ones | C-06 |
| 6 | Information row | 44 and 8 of space below, plus Android's own bottom area | C-07 |

**Why this order:** the thumb reaches the bottom of a phone most easily, so what is used under pressure is there. Menus are used in calm moments and are at the top. Information that is only read lies at the very bottom, because Android uses that edge for its own gestures: **nothing there may react to touch (FIXED).**

**States:** stopped, recording, recording paused, REC or STOP pressed but not confirmed, weak contact, lost contact, playing.

#### Recording (picture 02)
- The recording bar turns solid red, with a white dot, "REC" and the elapsed time.
- REC becomes an outline and cannot be pressed. STOP becomes light and gets "hold for 1s".
- The gear gets a padlock. False take is switched off.
- Channels cannot be armed or rearranged.

*Why the elapsed time is large and the timecode small (timecode FIXED as small):* a running counter is the proof that recording works. Timecode runs all the time and proves nothing.

#### REC pressed, waiting for the recorder (picture 25)
A white ring appears round REC at once. If the recorder has not answered after 100 ms, "Confirming connection…" is shown between the buttons (FIXED). The recording bar stays unchanged until the recorder has confirmed. *Why:* without this, the user cannot tell whether the press was registered.

#### REC not confirmed (picture 04)
If the recorder has not confirmed within 1.5 seconds, "REC not confirmed" is shown in yellow between the buttons. The app does not try again by itself. *Why:* a second REC could arrive late and do something unexpected; the user must look at the recorder.

#### STOP pressed, waiting, not confirmed (pictures 26, 27)
The same for STOP: a ring at once, "Confirming connection…" after 100 ms, and "STOP not confirmed" in yellow after 3 seconds (FIXED: always confirm). The bar stays red until the recorder has confirmed. The real recorder needs 0.7 to 1.3 seconds, so **this waiting is seen at every stop** and should feel calm.

#### Recording paused (picture 31)
Paused with the recorder's own keys. The take is still open: the bar stays red, with a pause symbol and "REC paused". STOP works, REC does not.

#### The recorder's own messages
If the recorder refuses, its own words, such as "No Card !", are shown in yellow between the buttons for 6 seconds. They are in English and at most about 16 characters.

### S-02 Channel views

BUILT. Pictures: `01` (1 x 8), `06` (2 x 4), `07` (Armed)

| View | Looks like | For |
|---|---|---|
| 1 x 8 (default) | One row, like the faders on the USB mixer | Working with the mixer |
| 2 x 4 | 1–4 above, 5–8 below, like the knobs on the recorder | Working at the recorder; larger strips |
| Armed | Only the armed channels, enlarged. Up to five in one row, more in two | Few microphones, reading at a distance |

- In *Armed*, a yellow bar says "Signal on hidden channel 6, 7". *Why:* a forgotten microphone that is not being recorded is a common and expensive mistake.
- The view cannot be changed during a take (SUGGESTED). Outputs can be opened at any time. *Why:* R-04.
- PLANNED: if a hidden channel's physical fader is moved, that channel is shown for about 2 seconds.

### S-03 Lost contact

BUILT. Pictures: `05`, `32`

**Purpose:** the user must understand in half a second that nothing on the screen is live any more.

- Channels toned down, red tint, large crossed-out Bluetooth symbol over them, and the small symbol at the bottom crossed out too. The repetition is intended (FIXED).
- Text: "No contact. The recorder may still be recording."
- Values become `–`, meters are empty. REC and STOP are inactive, and say so.
- Disturbances can still be marked, using the phone's own clock.
- Appears after 3 seconds without contact. The app then tries to reconnect by itself, with a countdown from 5 minutes. After that the recorder has switched its Bluetooth off, and an instruction for its menu is shown instead (picture 32).

*Why the text says "may":* the app does not know. The recorder normally continues, but promising that would break R-01.

### S-04 Large channel

BUILT. Picture: `09`. Opens with a tap on any channel strip.

**Purpose:** change one channel's values by touch.

- Channel number, name, close button.
- Three horizontal sliders: Fader, Pan, Trim, each with its exact value.
- Two large buttons: R (arm) and PFL.

*Why levels cannot be changed directly on the main screen:* the strips are narrow and the phone is carried in the hand. A stray touch would change the level in a recording.

*How the sliders behave:* dragging starts from the present value, so a touch never makes it jump. The solid handle shows what the recorder has confirmed. An outline shows where the finger is asking it to go. The outline is twice as tall as the handle and rises above the finger (FIXED), *because* the finger covers the rest. They are normally together within a fifth of a second. Keep both.

### S-05 Outputs

BUILT. Picture: `10`. Opens with the loudspeaker in the icon row, also during a take. Closes with the cross or the loudspeaker.

Three sliders of the same kind: L/R, MAIN, SUB. A view of its own (FIXED). *Why:* the physical faders 1–8 are always channels 1–8, so outputs must not appear among them. It was first a choice under Appearance, where the product owner did not find it.

### S-06 Appearance

BUILT. Picture: `11`

Two rows of choices: theme (black, white, red) and channel view (1 x 8, 2 x 4, Armed). It changes at once; no "Save".
From 0.11.0 this is the top of the settings. Light changes many times a day, so it must work during a take, when the rest of the settings is locked.

### S-07 Settings

BUILT. Pictures: `19`, `41` a new version is found, `42` the question about updates

| Setting | Choices |
|---|---|
| How long to hold STOP | Instant, 0.5, 1 or 2 s |
| Slate: sound of the clap | 1 kHz (default), 3 kHz, 2-4 kHz rising, classic clapper |
| Slate: length and volume | 40, 80 (default) or 160 ms; 25, 50 or 100 % (default). One row, numbers only |
| MIDI controller | Opens S-18, where the app is taught another controller |
| Connection | Disconnect, or connect a real recorder; share the Bluetooth log for fault finding |
| Language | English (default), Svenska. Changes at once |
| Updates | Check for updates; check once a day, on or off |

- **A new version** gives a small blue dot on the gear and a box at the top with a Download button. It is never shown during a take or on the slate (FIXED). The look is FREE.
- The slate settings are symbols, not text (FIXED). *Why:* no translation needed.
- A tap on a tone setting plays it at once.
- **All but the appearance is locked while recording.** An open panel closes when a take begins. *Why:* the preview tone would end up in the take.
- *Why there are so few settings:* what the recorder already does well stays there. File format and format card are deliberately left out, as mistakes there are serious.

### S-08 Disturbances

BUILT. Pictures: `15`, `17`. Opened with the ear.

**Purpose (FIXED):** mark *where* something happened immediately. Describe *what* it was later, when there is time.

*Example:* a plane passes during the take. The user presses "Mark now". After the take, they choose "aircraft" and channels 1 and 5. The editor later gets a list of what to look out for.

| Part | Function |
|---|---|
| Heading | Take number, and how many disturbances have no source yet |
| Timeline | Waveform, with the disturbances as lines below it (SUGGESTED). Tap = point, drag = range (FIXED) |
| Mark now | Puts a point 2 seconds back. *Why:* it takes time to react and find the button |
| Last 60 s / Whole take | Length of the timeline |
| List | One row per disturbance, newest first |

Each row has the time, six source symbols (aircraft, traffic, clothing rustle, bang, talking, wind), an arrow to the channel picker, a free description and remove. When both source and channels are chosen, the row collapses to one line. A tap opens it again.

- The lines never cover the waveform; overlapping ones lie on separate lines (FIXED). *Why:* the waveform is how the user finds the right place.
- Lines take the colours of the affected channels (FIXED).
- Symbols in a row, not a drop-down list (FIXED). *Why:* one tap instead of two.
- The timeline does not move while a finger is on it.
- The waveform is drawn from the meter levels, as the app has no audio. It is coarse. Do not design it as a detailed waveform.
- The ear on the main screen has a badge with the number of disturbances without a source.

### S-09 Channel picker

BUILT. Picture: `16`

**Purpose:** say which channels a disturbance is on.

- 1–4 above and 5–8 below, as on the recorder (FIXED).
- Only armed channels can be chosen. The others stay in place, greyed out, with "Empty" or "Not armed" (FIXED).
- Generous gaps (FIXED). The gaps do nothing: they neither choose nor close.
- Dragging across several channels chooses them all.
- An "OK" button, although every choice is already saved. *Why (FIXED):* it makes clear what to do next. A tap outside does the same.

### S-10 Notes and takes

BUILT. Picture: `18`. Opened with the pen.

- On top: a note for the take, and its number of characters. Notes are kept in the app, not in the recorder.
- Last: "Share sound report", which makes a table (CSV) of all takes.
- Below: earlier takes, newest first, with marks, note, length, number of disturbances and claps. This is also the take list.

### S-11 Unplug picture

BUILT. Picture: `20`

A looping animation without text: a phone, the cable moving out, a green check mark. Shown when the clapperboard is tapped (FIXED), but only if a cable is connected (SUGGESTED). The slate opens by itself when the cable is out. A tap anywhere opens it with the cable still in.
*Why:* the phone must be carried to the camera, and it is not obvious that the mixer's cable may be pulled out while recording. It may: nothing changes in the recorder.

### S-12 Digital slate

BUILT. Pictures: `21` running, `22` frozen, `23` black on white. Landscape: `38`.

**Purpose:** held in front of the camera. The film shows the timecode, and the clap gives one moment that is both visible and audible.

**It is seen by two "users":** the person holding it, often from the side or from behind, and the camera, sometimes from several metres away and slightly out of focus.

| Part | Upright | Landscape | Note |
|---|---|---|---|
| CLAP | Bottom, large | Right | Large because the user may not see where they press (FIXED) |
| BACK | Top, small | Left | Small so that it is not pressed by mistake (FIXED) |
| Zebra stripes | Both long sides | Both long sides | Room for the fingers. Touches there do nothing (FIXED) |
| Timecode | Middle | Middle | The most important thing on the screen. As large as possible |
| Fields | Above | Above | Scene, take, roll, production, director, camera, date, frame rate |
| Error | Below | Below | For example "±13 ms" and under it "0.33 frame": how exact the timecode is estimated to be. Green under half a frame, yellow under one, red above |
| REC | Below | Below | Only when the recorder has confirmed recording |
| Logo and version | Lower left | Lower left | The product owner wants it here and in the settings (FIXED). The lettering is the one in the app icon |

**The frame rate sign (C-15):** the number stands in a frame of film. Beside it: a chain when the rate comes from the recorder, a broken chain when the recorder is away, a person when the user has set it, "?" when it is not known. Red when it is not the recorder's. Showing the rate and its source is FIXED, the drawing is FREE.

**What happens at a clap:**
1. The app reacts when the finger lands, not when it lifts.
2. In the same instant: a short tone, the whole screen inverted for about 80 ms, and the timecode frozen.
3. The button now says RUN. New presses are ignored for 0.8 s, so that a bounce does not start it again.
4. Another press starts the timecode again.

The volume keys do the same as CLAP. *Why:* they can be found without looking.

*Why the screen inverts:* if the timecode is wrong, picture and sound can still be matched by the flash and the tone.

*Why Android's back gesture does not work here:* it is triggered too easily when the phone is gripped at the edges.

**Design constraints:** pure black and white with high contrast. No thin lines, no gradients and no grey details that a camera would lose or that would flicker. The slate follows its own colour setting, not the app's theme. If the contact is lost there is no red picture, only a small crossed-out Bluetooth symbol. *Why:* the slate is on film, and its clock goes on by itself.

### S-13 Slate text

BUILT. Picture: `24`

A form for production, roll, director and camera, opened by touching the fields on the slate. Scene, take and frame rate come from the recorder. FREE: this is only a first sketch.
Also here: black or white slate, frame rate (from the recorder, or one of seven by hand), fine adjustment of the clock in steps of 5 ms, the drift report and the list of claps.

**The drift report** (picture `39`) says how far the phone's clock drifted while the recorder was away: one sentence, seven rows of figures and a button to share. For people who want exact numbers. FREE: it may well deserve a place of its own.

### S-14 Simulated faults

BUILT. A test panel behind the "SIMULATED" label. It will not be in the finished app. **It needs no design.**

### S-15 Finding the recorder

BUILT, FREE. Pictures: `28`, `29`. In the place of the channels. Everything else stays where it is, but toned down and without values, so that nothing looks live.

| Step | Shows |
|---|---|
| Start | What to switch on in the recorder, a large "Find recorder", and "Try without a recorder" |
| Searching | One large button for each recorder found, and Cancel. The recorder used last is connected without asking |
| Connecting | About 15 seconds, while all settings are read |
| Problem | What is wrong and what to do: Bluetooth is off, not allowed, not found |

*For you:* it is used once a day, often outdoors and in a hurry. Nothing has been designed yet; it is only text and buttons.

### S-16 Phantom power

BUILT, FREE. Pictures: `33`, `34`. 48 volts sent to a microphone. Some need it, and some can be damaged by it.

- The recorder reports it but lets no app change it, and its own menu is closed while the app is connected (FIXED by the recorder).
- The panel says whether 48 V is on, and has one button: "Let go of the recorder". Not during a take.
- After that, the place of the channels says that the recorder's menu is free, with a large "Connect again".

### S-17 Six channels

BUILT, FREE. Pictures: `35`, `36`. The F6 has 6 channels: 2 x 3 instead of 2 x 4, also in the channel picker, and one output instead of three.

### S-18 Teach the controls

BUILT (0.7.0). Picture: `43`. Opened from Settings, when a USB MIDI controller is plugged in.

*Purpose:* tell the app what each fader, knob and button on any MIDI controller does.

- New in 0.9.0: under the functions is a list of 21 ready-made layouts, two in a row. The one in use has a thick frame, and choosing another takes two taps. The box at the top then shows its name and how to set up the controller (pictures 58 and 59).
- A box at the top never scrolls: what is asked for, how to do it, what was learned last, the latest message from the controller, and Done.
- Below: eight numbered tiles each for Fader, Pan, Trim, Arm, PFL, Mute and Open channel; then REC, STOP, PLAY, `<<`, `>>`, Knobs set trim, Knobs set pan.
- Tile states: not learned, learned (thick frame), asked for now (filled). After a channel is learned, the next is asked for by itself.
- Standard layout and Clear all need a second tap within 3 s.
- REC and STOP stay visible. The mark buttons are hidden to give room. The screen closes when a take begins.

- What each control does on each unit: `controllers.html`, or `controllers.csv` for a spreadsheet. Pictures of the controllers are PLANNED, FREE: neither their place in the app nor their size is decided.

*Known problem:* on an ordinary phone only two or three rows fit without scrolling.

### S-19 Våg, an Easter egg

BUILT (0.10.0). Pictures: `60` (the way in, at the bottom of the settings), `61`, `62`. A small groovebox for breaks, with its own drawn look.

- The way in is FIXED: "on a break?" in small grey letters, no icon. Do not draw attention to it, and do not mention its place in public texts.
- Two large bright red BREAK OVER? EXIT HERE! buttons are FIXED: top and bottom when upright, far left and right when sideways. They are always in sight.
- It opens only beside the simulator, so it can never disturb a recording. It is not in the demo.

### S-20 SD card

UNDER CONSTRUCTION (0.11.0), FREE. Picture: `63`. The icon is greyed out, and so are the seven functions: browse folders, play takes, rename takes, new folder, rename folders, delete folders, mark as to be deleted.

- Locked while recording (FIXED).
- Deleting always needs a question with the folder's name and what is in it, and is never next to a button that is used often (FIXED).
- A folder marked as to be deleted keeps its mark in sight. When the card is nearly full, the app suggests deleting it, between takes. It never deletes by itself (FIXED, see `LIUKU.md`).

### Not designed at all yet

PLANNED, FREE. The app will need these:

- **Ghost mark on the fader** (C-04): where the physical fader is when it does not agree with the recorder.

---

### S-21 Die hard mode

Pictures 65 (off) and 66 (three measurements). Opened from the settings; not during a take. For the few who want to measure how their own phone's clock drifts
when it is cold or warm.

- **Chart:** temperature along the bottom, drift in ppm up the side. Dots are measurements with their uncertainty, the line is the most likely drift, and the two
  dashed lines hold 95 % of the next measurements. They must be seen to move apart where nothing is measured. A finger along the chart reads a temperature, and
  the sentence below says the same in words.
- **What to measure next**, in one sentence.
- **Correct the slate:** a choice of its own, off from the start.
- **The list:** a tap leaves a measurement out, or takes it back. One that is not used is crossed out, with the reason.
- **Free to change:** everything but the meaning. It must work in black, white and red.

## 9. Rules that apply everywhere

### Gestures

| Gesture | Used for | Never for |
|---|---|---|
| Tap | Start, choose, open, mark | Stopping or removing a take |
| Press and hold | STOP (1 s), False take (3 s) | Anything urgent |
| Drag | Sliders, ranges on the timeline, choosing several channels | Navigation |
| Swipe, double tap, pinch | Not used | |

*Why no swipe:* it happens by mistake when the phone is handled, and nothing shows that it exists.

### Warnings in the information row

The levels are FIXED, except phone level 3, which is SUGGESTED.

| Level | Look | Time left on card | Recorder battery | Phone battery |
|---|---|---|---|---|
| 0 | Dim | over 1 h | over 50 % | over 50 % |
| 1 | Brighter | 1 h | 50 % | 50 % |
| 2 | Bold | 30 min | 25 % | 25 % |
| 3 | Bold and red | 15 min | 10 % | 15 % |
| 4 | Blinking, red on black and black on red | 5 min | 5 % | 10 % |

- *Why so many steps:* a warning that is always loud is soon ignored. This one grows with the danger.
- The number is always shown.
- **One blink per second, never more than three flashes per second.** *Why:* photosensitive epilepsy.
- The phone's battery is green when charging, but keeps its warning if it goes down anyway. The mixer takes its power from the phone.
- With external power, the recorder shows volts instead of percent.
- The row is dark in all themes, so that "brighter" always works.

### Bluetooth contact

| State | Symbol | On the screen |
|---|---|---|
| Good | Blue | Nothing |
| Weak | Amber | Nothing |
| Critical | Red, blinking | One vibration |
| Lost | Red, crossed out | S-03, one vibration |

It gets worse at once, but better only after 3 seconds. *Why:* the user must be warned *before* contact is lost (FIXED), and the symbol must not flicker.

### What works when

| Function | Stopped | Recording | No contact |
|---|---|---|---|
| REC | Yes | No | No |
| STOP | No | Yes, held | No |
| Circle, NG, Room tone | Yes | Yes* | No |
| False take | Yes, held 3 s | No | No |
| Arming channels | Yes | No | No |
| Fader, pan, trim, PFL | Yes | Yes | No |
| Mark disturbances, notes | Yes | Yes | Yes |
| Appearance: theme | Yes | Yes | Yes |
| Appearance: channel view | Yes | No | Yes |
| Outputs: open | Yes | Yes | Yes, but not change |
| Settings, other than the appearance | Yes | No | Yes |
| Slate | Yes | Yes | Yes, on its own clock |

\* Only on the simulated recorder so far. The real one refuses Circle, and its note belongs to the *next* take. The marks will probably be kept in the app's own take list. Until then they look not available with a real recorder, and so does False take.

### Vibration

At confirmed start and stop, at critical and lost contact, and when False take is done. No sounds, except on the slate.

---

## 10. Components and their states

For each component, please design all states listed, in all three themes unless something else is said.

### C-01 Icon row
Six symbols: ear, pen, half circle, loudspeaker, gear, clapperboard. No text (FIXED). Touch area at least 48 x 48.
**States:** normal, pressed, open (its panel is showing), locked (the gear while recording, with a padlock), with a badge (the ear).

### C-02 Recording bar
Elapsed time large; state and "scene, take" beside it; timecode small to the right.
**States:** stopped, recording, paused (red, pause symbol, "REC paused"), playing, unknown.
Longest contents: `1:23:45`, `12A  Tagning 104` (Swedish). Digits must have equal width, so that the time does not shake.

### C-03 Channel strip
The most important component. In 1 x 8 on a phone it is only about **42 dp wide**; in 2 x 4 about 86; on a tablet about 96.

| Content, from the top | Note |
|---|---|
| Channel number | Most prominent, on the channel's colour |
| Name | Up to 16 characters. Two lines when narrow |
| Fader position | An indicator here, not a control |
| Level meter | Three steps: green up to 70 %, yellow to 92 %, red above |
| Pan | `L60`, `C`, `R60` |
| R | Armed: filled red. Not armed: outline only |
| PFL | On: filled yellow. Off: outline only |

**States:** armed; not armed with signal ("Not armed"); not armed without signal ("Empty"); PFL on; high level; no contact.

- *Why "Empty" and "Not armed" are different:* "Empty" on a microphone that is connected would hide a real mistake.
- R and PFL are buttons only when each is at least 48 dp wide. Otherwise they are only shown, and a tap opens S-04.
- The whole strip is one touch area.
- **Solo does not exist.** The recorder offers no solo command over Bluetooth, only PFL. Do not draw it.

### C-04 Fader with ghost mark
PLANNED. The physical faders have no motors, so they can be in another position than the recorder's level.
- Pulling the fader down lowers the level at once, in proportion (FIXED).
- Pushing it up does nothing until it meets the recorder's level (FIXED). *Why:* a level must never jump up during a recording.
- While they differ, the physical position should be shown as a "ghost" beside the real one, so that the user sees which way to move.

### C-05 Mark buttons
Circle, NG, Room tone, False take. Symbol and text.
**States:** off, on (filled), pressed, not available, and for False take: filling (3 s) and "Hold 3 s" after a short tap.
Circle, NG and Room tone are undone with a second tap. *Why False take takes 3 s (FIXED):* it moves the recording to another folder.

### C-06 REC and STOP
Two buttons of 72 x 72 at opposite ends, on an area that is dark in all themes. They sit well above the bottom edge (FIXED), higher the taller the phone is, *because* the thumb cannot reach the lowest part without a new grip. At least 30 dp of dead space on every side.
**REC:** ready (red, white text), pressed and waiting for the recorder (white ring), not available (outline).
**STOP:** not available (outline), ready (light, black text, *hold for 1s*), filling from the bottom, waiting for the recorder.
**Between them:** empty, "Confirming connection…", "REC not confirmed", "STOP not confirmed", the recorder's own message, or "No contact: REC and STOP do not work". Not touchable.
The rings, white on REC and red on STOP, are first sketches. Please design both.

### C-07 Information row
It must be readable at a glance (FIXED: larger than in 0.1.2, where it was too small). The text is now 17 dp on a 360 dp wide screen and 21 on a large phone.
Fixed order (FIXED): time left, mixer, Bluetooth, recorder battery, phone battery. Information only.
**States:** the five warning levels, unknown (`–`), mixer connected or missing, charging, external power. After the slate, the mixer's place shows "plug in" until it is connected.

### C-08 Slider
Used in S-04 and S-05. Name, exact value, track, confirmed handle, outline for the wanted position. The outline is 80 high, the handle 40, with the same bottom edge. Touch height 48.

### C-09 Choice tile
Used in panels. Symbol and text, or symbol only. **States:** normal, chosen, pressed, not available. Chosen is shown with a thick outline, not only with colour.

### C-10 Disturbance row, timeline, picker button, take card
See S-08 to S-10.

---

## 11. Visual foundation as it is today

Everything here is SUGGESTED or FREE. Exact values are in `tokens.json`.

**Overall look:** dark and flat, rounded corners of 4–14 dp, no shadows. Closer to equipment than to a consumer app.

**App icon:** black #070707 on white: a hexagon with a recorder, level meters, a record button and the name in lower case (FIXED). The rules are in `icon-rules.pdf`. Samtaka, the slate app, has an icon of the same family.

### Channel colours (FIXED that they are rainbow colours, SUGGESTED values)

| 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|
| `#E24B4A` | `#EF7F1A` | `#E8C020` | `#639922` | `#17B0A8` | `#378ADD` | `#6A5FD0` | `#D4537E` |

Used only for channel numbers and disturbance lines. *Why:* red already means armed or recording, and yellow means PFL. Always print the number with the colour.

### Colours that carry meaning

| Meaning | Black theme | Also shown by |
|---|---|---|
| Recording | `#D3231A` | White dot, "REC", running time |
| Armed | `#F0483E` | The letter R |
| PFL | `#F2C21A` | The letters PFL |
| Warning, REC not confirmed | `#FFC52E` | Text |
| Contact good, weak, critical | `#4C9BFF`, `#FFB02E`, `#FF4438` | Blinking, crossed-out symbol |

Four meanings compete for red: recording, armed, high level and warnings. So does channel 1. This needs a good solution (P-02).

### Themes

| Theme | For | Note |
|---|---|---|
| Black | Normal use | Default |
| White | Sunlight | The REC/STOP zone and information row stay dark |
| Red | Darkness | One hue only. *Why:* red light disturbs night vision least. Numbers, letters and shapes must carry everything, so the rainbow disappears |

### Type
Android's standard typeface, Roboto, in weights 400, 500, 700 and 900. Digits of equal width for all running numbers. Sizes: 11–15 for small text, 20–24 for channel numbers, 34 for elapsed time. FREE: another typeface is welcome if its licence allows use in an app, its digits have equal width, it has å, ä, ö, and 0/O, 1/l and 6/8 are easy to tell apart.

### Symbols
Drawn on a 24 x 24 grid, 1.8 line, round ends. All in `icons/`. FREE to redraw. Requirements: recognisable at 19 dp, one colour, and deliverable as SVG.

---

## 12. Sizes and layouts

| Layout | Size in dp | State | Picture |
|---|---|---|---|
| Phone, upright | 360 x 800 is the smallest. **Design this first** | BUILT | 01 |
| Phone, landscape | 780 x 360 | BUILT | 12 |
| Tablet, upright | 800 x 1280 | BUILT | 13 |
| Tablet, landscape | 1280 x 800 | Works as landscape, not specially designed | |

- **Landscape:** recording bar and channels to the left, symbols, marks and REC/STOP in a 272 dp column to the right.
- **Tablet:** the same layout, only stretched. This is weak today (P-06).
- The test phones are a Samsung Galaxy S22 and a Google Pixel 8 Pro. Leave room for camera holes and Android's own bars.
- Users can enlarge text in Android. The text on REC and STOP keeps its size, as it must fit; other text grows.

**Smallest measures**

| | dp |
|---|---|
| Touch area | 48 x 48 |
| Dead space around REC and STOP | 30 |
| Text | 11 today; larger is better |

---

## 13. Typical working situations

Use these to test your design.

**A. A normal take.** The assistant director calls for sound. The user taps REC, looks for one second, sees red and a running time, and says "speed". After the take they hold STOP for one second and tap Circle.

**B. A plane.** In the middle of the dialogue a plane comes. The user opens the ear and taps "Mark now", without looking away from the boom for more than a moment. After the take they choose aircraft and channel 1.

**C. REC does not work.** The card is full. The user taps REC. The screen must *not* turn red. After 1.5 seconds it says "REC not confirmed".

**D. Out of range.** The user walks away with the boom. The Bluetooth symbol turns amber, then red and blinking, and the phone vibrates. They step back, and it recovers. If they go on, the picture turns red and says that contact is lost.

**E. A forgotten microphone.** Channel 6 has signal but is not armed. The strip says "Not armed", and the meter moves. In the Armed view there is a yellow bar.

**F. The slate.** The user taps the clapperboard, pulls out the cable, walks to the camera, holds the phone by its zebra stripes and presses CLAP without seeing the screen. Then BACK, and the cable in again.

**G. Night shoot.** Total darkness, an actor two metres away. Red theme. The user must still be able to tell armed from not armed, and recording from stopped.

---

## 14. Known problems in the present design

Contrast is given as a ratio. 4.5 is the usual minimum for text, 3 for large text and symbols.

| ID | Problem | Where |
|---|---|---|
| P-01 | The strips in 1 x 8 are cramped: names break or are cut, R and PFL are small, and "Not armed" lies over the fader | Picture 01 |
| P-02 | Red means recording, armed, high level, warning, lost contact **and** channel 1. Yellow means PFL, medium level, warning and channel 3 | Everywhere |
| P-03 | Numbers on toned-down channels are hard to read in the black theme: contrast 2.0–3.6 | Pictures 01, 02 |
| P-04 | In the red theme, less important text has a contrast of 2.5, and recording differs less from stopped than in the other themes | Picture 08 |
| P-05 | The red theme is not consistent: the information row, the STOP button and the text between the buttons still have grey, white and blue | Picture 08 |
| P-06 | On a tablet, everything is small and far apart | Picture 13 |
| P-07 | "Pressed, waiting for the recorder" is only a first sketch on REC and STOP, and has no look on the marks | C-05, C-06 |
| P-08 | Lines and outlines are faint: 1.7 against the panel. It is hard to see where a button ends | Everywhere |
| P-09 | The black number on channel 7's colour has a contrast of 4.2, slightly low | Everywhere |
| P-10 | The settings panel is full. One more setting will not fit | Picture 19 |
| P-11 | The six source symbols are small and close together, and some are hard to understand without text, especially bang and wind | Picture 15 |
| P-12 | The slate's upright layout has much empty space, while the timecode is limited by the width | Picture 21 |
| P-13 | The slate text form does not look like the rest | Picture 24 |
| P-15 | REC and STOP now sit so high that less is left for the rest: on 360 x 800 the disturbance list shows one row, and the settings must be scrolled | Pictures 15, 17, 19 |
| P-14 | The toned-down channels are easily confused with "not available" | Picture 01 |

---

## 15. Open questions

Your opinion is welcome.

| ID | Question |
|---|---|
| Q-01 | Is the half circle a good symbol for appearance, and should one panel hold both theme and channel view? |
| Q-03 | How should the tablet use its space? For example channels and disturbances side by side |
| Q-04 | Should the slate also work upside down, for a clap at the end of a take ("tail slate")? |
| Q-05 | Does the error in ms belong on the filmed slate, or only on a screen for the user? |
| Q-06 | How should a mark that waits to be sent to the recorder look? |

These cannot be answered by design, but affect it. They must be tested on the recorder: whether False take works over Bluetooth (otherwise the app can only note it and must say that the file was not moved), and how the app can keep marks and notes for the right take, as the recorder has refused Circle.

---

## 16. What to deliver

SUGGESTED. Agree on scope, order and format with the product owner before you start.

**Step 1: direction.** The main screen in the black theme, 360 x 800, in two or three directions: stopped, recording and lost contact. Choose one together.

**Step 2: the system.** Colours for three themes, type, spacing, symbols, and components C-01 to C-10 with all their states.

**Step 3: the screens.** S-01 to S-13 on a phone, then landscape and tablet, then the parts that are not designed yet.

**Format that is easiest to build from:**
- An editable file (for example Figma) with components and named states.
- Colours as a file with the same structure as `tokens.json`.
- Symbols as SVG on a 24 x 24 grid, one colour, no text.
- Sizes in dp and text in sp.
- A short reason for every change that differs from a SUGGESTED point, and a list of objections to FIXED points.

**Check before you deliver:**
- [ ] Recording, stopped and unknown can be told apart in one second, at two metres, in all three themes
- [ ] The same in greyscale
- [ ] Nothing touchable in the bottom Android area
- [ ] 30 dp of dead space around REC and STOP
- [ ] All touch areas at least 48 x 48
- [ ] Everything on the main screen fits in 360 x 800 without scrolling
- [ ] Swedish texts fit: "Feltagning", "Ej armerad", "STOPP"
- [ ] Every value has an "unknown" look
- [ ] No channel ever moves or disappears, except in the Armed view

**Legal:**
- Do not copy symbols, texts or layouts from Zoom's own app, F8 Control. Everything must be original.
- "Zoom", "F8" and "F8n" may not be part of the app's name or icon.
- Typefaces and symbols must have licences that allow use in a commercial app.

---

## 17. Texts for an AI assistant

Give the assistant this whole file, `tokens.json`, and the pictures for the screen you are working on. Start with:

> You are helping a UI designer redesign Liuku, an Android app that controls a professional sound recorder on film sets. Read BRIEF.md completely before you answer.
>
> Rules:
> 1. Points marked FIXED may not be changed. If you disagree, follow them and list your objection separately.
> 2. Points marked SUGGESTED may be changed if the reason given for them is still met. Say which reason you considered.
> 3. Points marked FREE are open.
> 4. Do not add functions, screens, buttons or settings that are not in the brief. If something seems to be missing, ask.
> 5. Refer to screens, components, rules and problems by their ID.
> 6. For every screen, cover all states in the brief, including "unknown" and "no contact", in the black, white and red themes.
> 7. Never treat the dark space around REC and STOP as unused.
> 8. If a fact is not in the brief, say that you do not know. Do not guess how the recorder works.

Then one task at a time, for example:

> Design C-03, the channel strip, for a width of 42 dp. Solve P-01, P-02, P-03 and P-14. Show armed, "Not armed", "Empty", PFL on, high level and no contact. Give sizes in dp and colours for all three themes.

> Go through my design of S-01 against rules R-01 to R-09 and the checklist in section 16. List every violation with its ID.

> Propose a solution for P-02: red and yellow have too many meanings. Keep the rainbow colours for channels 1 to 8, which are FIXED.
