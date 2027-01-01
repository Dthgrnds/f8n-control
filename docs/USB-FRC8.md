# A Zoom recorder over USB, as an FRC-8

**State, 2027-01-01: nothing here has been seen on our own recorder.** It is what others report, in our words, to have something to compare our log with.
Each line gets "seen" only when our log shows it. The test card is `USB-CARD.md`.

Sources: two projects by howardlin551155 (see NOTICE), called **E** (the emulator, F4) and **M** (the mapper, F4) below, and the discussions there: **#2** is about
the F8n Pro, and at the end about the F6. Zoom's own F8n Pro manual is **Z**.

## Decided for the app (phase 3, not built)

Decided by the user on 2027-01-01, because of the risk below. It holds for every recorder on a cable, the F4 and the F8n Pro alike.

- The cable connection is **off** until it is activated under the gear icon. Until then Liuku opens no recorder port and sends nothing over USB, and
  "Connect with a cable" leads to the setting.
- Activating it shows a full-screen warning that **cannot be closed for 15 seconds**: not by a button, by going back or by a tap beside it. The seconds are
  counted down, and only while the warning is on the screen.
- It says that the setting could seriously damage the equipment, and why: USB Bus Power in the recorder must not be on "Supply to FRC-8".
- After 15 seconds there are two choices, to activate or to leave it off. Nothing is chosen beforehand, and closing the app leaves it off.
- It cannot be opened during a take. If a take begins meanwhile, the warning goes away and the setting stays off, so that STOP can always be reached.
- In English and Swedish, with tests for each of these points.

## The link

| What | Reported by |
|---|---|
| The recorder is the USB device, `1686:0351`, "F Series MIDI Interface". No audio over this connection | #2 |
| The recorder's menu: USB, FRC-8, Connect. Choose Disconnect before the cable is pulled | Z |
| Says it is fed by the bus, up to 500 mA | #2 |
| With USB Bus Power on "Supply to FRC-8", only an FRC-8 may be connected, or both can be damaged | Z |
| Greeting `F0 52 00 74 00 00 00 63 00 01 F7`, every 2 s until there is an answer | M |
| `80 00 00` is the answer; then `B7 02 00`, `91 00 00`, `93 00 00`, `CA 00`, 50 ms apart | E, M (F4) |
| Keep-alive `FE` every 250 ms | M |
| Knob/Fader Mode in the recorder: Absolute, or Safety, where nothing changes until the control has passed the present value | Z |

## To the recorder

Press is `7F`, release `00`, in `90 note value`.

| What | Bytes |
|---|---|
| Arm 1-8, PFL 1-8 | notes `00`-`07`, `08`-`0F` |
| STOP, PLAY, REC, previous, next | notes `22` to `26` |
| Change between trim and pan | note `1F` |
| User keys 1-3, scene +1, scene name, note, track name, False take, output, timecode | notes `10` to `19` |
| Menu, press the menu wheel | notes `20`, `21` |
| Fader, 0-255, master is channel 8 | touch `90 68+ch 7F`, `E1 ch*8+high bit, low 7 bits`, touch ends `00` |
| Trim or pan, whichever is active | `E0`, packed in the same way |
| Headphones | `E2` |

## From the recorder

| What | Bytes |
|---|---|
| Lamps: arm, PFL, green | `90`, notes `00`-`07`, `08`-`0F`, `18`-`1F` |
| Lamps: LR, MAIN, SUB, STOP, TRIM, PAN, PLAY, REC | `90`, notes `10` `11` `12` `22` `26` `27` `28` `29` |
| Meters 1-8, left, right | `D0`-`D9`, value |
| Fader, pan, arm, PFL | `92`, `98`, `8A`, `8B`, channel, 0-127 |
| Zoom messages after `... 63`: `10` shutdown and nominal voltage, `11` kind of battery, `13` brightness of the lamps, `16` the keyboard window | `F0 52 ...` |

Never found: timecode, scene, take, the recorder's battery level, time left on the card.

## Where they do not agree

1. **The answer `80 00 00`.** The F4 sends it. The F8n Pro did not (#2): it sent its lamps and settings at once, and sending the rest of the greeting anyway gave nothing.
   **So the F8n Pro may not behave as the F4.**
2. **Fader values.** The F4 sends them. In #2 the F8n Pro never did, and the writer has seen them only over Bluetooth. Without them Liuku cannot show a fader, or pick one up safely.
3. **Another greeting.** #2 got further with the Zoom messages `03` (a version number) and `0F` (the remote's voltage). That is `--greeting 2` in our tool.
4. **The menu wheel.** E's text says `01` is clockwise and `41` the other way. M, and E's own recording, say `41` is up and `01` down.
5. **Meters.** E calls the value an intensity. In #2 it is the number of lit segments on an F6, 0 to 12, where 12 is red.
6. **The end of the greeting.** M sends `CA 00`, E sends `CA 00 00`. A message of that kind has one value, so the last byte should not be there.
7. **Arming** is said to come both as a lamp and as `8A`. Nobody says whether both always come.
8. **The F6.** One discussion (#4) says that it does not work, a later one (#2, October 2026) that it does, if the message `0F` is repeated along with `FE`. It is left out of this task.
