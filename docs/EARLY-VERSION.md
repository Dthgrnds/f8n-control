# The early version, 0.2.1

The first test version of [Liuku](../README.md), made before the present design. It gets no new features, but it is the
one that can use the USB fader mixer until Liuku can. It installs as an app of its own, under a preliminary name.

[Download the early version (APK)](https://github.com/Dthgrnds/f8n-control/releases/download/v0.2.1/Liuku-early-0.2.1.apk)

![The mixer screen](images/early-version.png)

Needs Android 12 or later. The mixer, an M-Vave SMC-Mixer, is optional and needs a USB-C (OTG) connection.
On the recorder, turn on Bluetooth for F8 Control and close Zoom's own app. Then tap **Find recorder**.

> **Be careful with MAIN and SUB:** these two output faders may be swapped. Check on the recorder which one moves.

| Feature | State |
|---|---|
| Faders, trim, pan, L/R, MAIN and SUB levels, both directions | Built from a documented F8n Pro protocol |
| Track names, armed tracks, timecode, counter, supply voltage, cards, take name | Shown |
| Meters | Built; to be confirmed |
| Arming tracks | Track 6 confirmed, others to be confirmed. Only while stopped |
| Controlling solo (PFL) and transport | Demo only, until the Bluetooth format is captured ([how](CAPTURE.md)) |
| Limiter and clip indicators | Not shown yet; format to be confirmed |

## Screen

Colours follow the logo. The moon button switches to night mode, and the choice is remembered. The blue
button in the upper right opens the settings: USB mixer, faders, knobs, button test, Bluetooth log and
disconnect.

## SMC-Mixer

Use DAW mode (Shift + left arrow on the mixer).

| Control | Function |
|---|---|
| Faders | Track levels, or L/R, MAIN and SUB on faders 1-3 |
| Knobs | Pan or trim |
| R / S | Arm / solo |
| Left / right arrow | Faders control tracks / outputs |
| Down / up arrow | Knobs control pan / trim; that row lights up on the screen |
| Rec, Play, Stop | Transport |

The faders have no motors, so a fader can be out of step with the recorder. SELECT is lit while it is.
Pulling it down lowers the level at once, in proportion, down to silence. Pushing it up does nothing
until it meets the recorder's level.

