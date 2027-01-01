# Ready-made layouts for MIDI controllers

From version 0.9.0. Only the M-VAVE SMC-Mixer has been tried with the app. **None of the controllers below has been tried with a real unit.**
If a control does the wrong thing, teach it in the app (gear icon, "Teach the controls"), and tell us at hello@liuku.app.

Liuku recognises the controller by its USB name and uses its layout at once. You can also choose one by hand, and change any control afterwards.
All layouts expect factory settings. The code is in `Presets.kt`.

| Controller | Set it up like this | Level | Pan | Trim | Arm | PFL | Mute | REC, STOP, PLAY, << >> |
|---|---|---|---|---|---|---|---|---|
| Akai MIDImix | As it is | Faders | Bottom knobs | Top knobs | REC ARM | Hold SOLO, press MUTE | MUTE | None: teach two buttons, or use the phone |
| Korg nanoKONTROL (first) | Scene 1 | Faders 1–8 | Knobs | – | Lower button | Upper button | – | Yes |
| Korg nanoKONTROL2 | CC mode: hold SET MARKER and CYCLE while plugging in | Faders | Knobs | – | R | S | M | Yes |
| Samson Graphite MF8 | Preset 1 (Mackie Control) | Faders | Knobs | – | REC | SOLO/MUTE | SHIFT, then SOLO/MUTE | Yes |
| Novation Launch Control | Factory template 1 | Lower knobs | Upper knobs | – | Pads | – | – | None |
| Novation Launch Control XL (the MK2 should act the same) | Factory template 1 | Faders | Bottom knobs | Top knobs | Upper buttons | – | Lower buttons | None |
| Novation Launch Control 3 | A custom mode with factory settings | Lower knobs | Upper knobs | – | Buttons | – | – | None |
| Novation Launch Control XL 3 | A custom mode with factory settings | Faders | Bottom knobs | Top knobs | Upper buttons | – | Lower buttons | None |
| Behringer X-Touch | Mackie Control (MC) over USB: hold SELECT on channel 1 at power-on | Motor faders | Knobs | Knobs, after Up | REC | SOLO | MUTE | Yes |
| Behringer X-Touch Compact | MC mode: hold MC at power-on | Motor faders | Knobs | – | Mackie's REC | SOLO | MUTE | Yes |
| Behringer X-Touch Mini | MC mode: hold MC while plugging in | Knobs | – | – | Upper buttons | Press a knob | – | Yes |
| Akai APC40 | As it is. Liuku asks for the mode where it sets the lights, until the controller is unplugged | Faders | Track control knobs | – | RECORD ARM | SOLO/CUE | ACTIVATOR | REC, STOP, PLAY |
| Akai APC40 mkII | The same | Faders | Top knobs | – | Record arm | S | Number buttons | REC, PLAY. STOP ALL CLIPS is STOP |
| Icon P1-M | DAW 1, set up as Mackie Control | Motor faders | Knobs | Mackie's Up | REC | SOLO | MUTE | Yes |
| Icon V1-M, V1-X | DAW 1, set up as Mackie Control | Motor faders | Knobs | Mackie's Up | REC | SOLO | MUTE | V1-M only |
| PreSonus FaderPort 8 and 16 | MCU: hold the first two SELECT buttons at power-on. On the 16, faders 1–8 are used | Motor faders | – | – | Mackie's REC | SOLO | MUTE | Yes |
| PreSonus FaderPort (2018) | MCU: hold NEXT at power-on, then press MUTE | Its fader, channel 1 only | – | – | Channel 1 | Channel 1 | Channel 1 | Yes |
| midiplus UP | MCU: hold F1 and F2 at power-on, then choose MCU | Motor faders | Knobs | Mackie's Up | REC | SOLO | MUTE | Yes |
| Asparion D700 FT | A Mackie Control preset. The list came with the controller | Motor faders | Knobs | Mackie's Up | REC | SOLO | MUTE | If the preset has them |
| Studiologic SL Mixface | DAW mode over USB, with Ableton Live as type under DAW Port and Type | Faders | Knobs | – | Rec function | Solo function | Mute function | Yes |

- **STOP on a controller stops at once**, without holding.
- **A button that works only every second time** is set to toggle. Set it to momentary in the maker's editor.
- **nanoKONTROL2 lights** need LED mode "External" in Korg's editor.
- **Motor faders** go to the recorder's levels when the controller is plugged in, and follow it. They rest while there is no contact. Motor commands are never sent to the SMC-Mixer, as they block its faders.
- **Without motors**, a fader does nothing upwards until it meets the recorder's level, as on the SMC-Mixer.
- **Not supported:** nanoKONTROL Studio, X-Touch One, the first FaderPort (before 2018), extra units linked to a controller, faders 9–16, the lights on the third-generation Launch Controls, lamp rings and displays.

## Where the numbers come from

Only message numbers, which are facts, were taken. No code was copied.

| Controller | Source | How sure |
|---|---|---|
| MIDImix | Ardour's map and the library tstriker/akai-midimix agree | Two independent sources |
| nanoKONTROL | Ardour's and Mixxx's maps agree on faders, knobs and channel buttons. REC, STOP, PLAY, << and >> are in Ardour's only | Two sources, one for the transport |
| nanoKONTROL2 | Ardour's and Mixxx's maps agree | Two independent sources |
| Graphite MF8 | Samson's manual: preset 1 uses Mackie Control | Maker, but not number by number |
| Launch Control | The library npisanti/ofxLaunchControllers; channel 9 as on the XL | One source |
| Launch Control XL | Ardour's map and ofxLaunchControllers agree | Two independent sources |
| Launch Control XL 3 | Novation's programmer's guide, and a user's measurements on a real unit | Maker and a real unit |
| Launch Control 3 | Novation's guide; assumed to act as the XL 3 outside DAW mode | Partly assumed |
| X-Touch, X-Touch Compact | Mackie Control; the need to answer motor faders is from users' reports | Standard, not number by number |
| X-Touch Mini | The library walfie/xtouchmini, MC mode | One source |
| APC40, APC40 mkII | Akai's communications protocols | Maker, number by number |
| Icon P1-M, V1-M, V1-X | Icon's manuals, and Ardour's device files, which say that they need no greeting | Mackie Control, not number by number |
| FaderPort | PreSonus's setup guides. The names are from Ardour's source | Mackie Control, not number by number |
| midiplus UP | midiplus's manual and shop pages. Its USB name is a guess, so it may have to be chosen by hand | Mackie Control, not number by number |
| D700 FT | Asparion's manual | Mackie Control, not number by number |
| SL Mixface | Studiologic's manual: DAW mode is on USB port 3 | Mackie Control, not number by number |
