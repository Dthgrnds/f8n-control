# Ready-made layouts for MIDI controllers

From version 0.9.0. Only the M-VAVE SMC-Mixer has been tried with the app. **None of the controllers below has been tried with a real unit.**
If a control does the wrong thing, teach it in the app (gear, "Teach the controls"), and tell us at hello@samtaka.app.

Liuku recognises the controller by its USB name and uses its layout at once. You can also choose one by hand, and change any control afterwards.
All layouts expect factory settings. The code is in `Presets.kt`.

| Controller | Set it up like this | Level | Pan | Trim | Arm | PFL | Mute | REC, STOP, PLAY, << >> |
|---|---|---|---|---|---|---|---|---|
| Akai MIDImix | As it is | Faders | Bottom knobs | Top knobs | REC ARM | Hold SOLO, press MUTE | MUTE | None: teach two buttons, or use the phone |
| Korg nanoKONTROL (first) | Scene 1 | Faders 1–8 | Knobs | – | Lower button | Upper button | – | Yes |
| Korg nanoKONTROL2 | CC mode: hold SET MARKER and CYCLE while plugging in | Faders | Knobs | – | R | S | M | Yes |
| Samson Graphite MF8 | Preset 1 (Mackie Control) | Faders | Knobs | – | REC | SOLO | MUTE | Yes |
| Novation Launch Control | Factory template 1 | Lower knobs | Upper knobs | – | Pads | – | – | None |
| Novation Launch Control XL (the MK2 should act the same) | Factory template 1 | Faders | Bottom knobs | Top knobs | Upper buttons | – | Lower buttons | None |
| Novation Launch Control 3 | A custom mode with factory settings | Lower knobs | Upper knobs | – | Buttons | – | – | None |
| Novation Launch Control XL 3 | A custom mode with factory settings | Faders | Bottom knobs | Top knobs | Upper buttons | – | Lower buttons | None |
| Behringer X-Touch | Mackie Control (MC) over USB: hold SELECT on channel 1 at power-on | Motor faders | Knobs | Knobs, after Up | REC | SOLO | MUTE | Yes |
| Behringer X-Touch Compact | MC mode: hold MC at power-on | Motor faders | Knobs | – | Mackie's REC | SOLO | MUTE | Yes |
| Behringer X-Touch Mini | MC mode: hold MC while plugging in | Knobs | – | – | Upper buttons | Press a knob | – | Yes |

- **STOP on a controller stops at once**, without holding.
- **A button that works only every second time** is set to toggle. Set it to momentary in the maker's editor.
- **nanoKONTROL2 lights** need LED mode "External" in Korg's editor.
- **Motor faders** go to the recorder's levels when the controller is plugged in, and follow it. They rest while there is no contact. Motor commands are never sent to the SMC-Mixer, as they block its faders.
- **Without motors**, a fader does nothing upwards until it meets the recorder's level, as on the SMC-Mixer.
- **Not supported:** nanoKONTROL Studio, X-Touch One, the lights on the third-generation Launch Controls, lamp rings and displays.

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
