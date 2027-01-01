# F8n Pro and H6studio compared

Phase 1, item 1 of [MULTI-RECORDER.md](MULTI-RECORDER.md). 2027-01-01.

**Sources.** F8n Pro: our own measurements ([PROTOCOL.md](PROTOCOL.md)) and [Ashtry197/zoom-f8-ble-protocol](https://github.com/Ashtry197/zoom-f8-ble-protocol)
(CC BY 4.0), condensed here. H6studio with BTA-1: [jdaugherty/zoom-control](https://github.com/jdaugherty/zoom-control) (MIT), one unit.
**Nothing about the H6studio has been checked by us**, and nothing here says how the F2-BT works.

**Marks.** *Same*: both sources show the same bytes. *Different*: both are known and differ. *Missing*: one of them does not have it, or it was
never seen there. *Unverified*: not known well enough to say.

## Connection

| What | F8n Pro | H6studio | Mark |
|---|---|---|---|
| Service | `70bcfdf1-3600-185b-d562-b64c851dc87d` | `530ca1f1-ae57-208b-d745-7e1550e00cc3` | Different |
| Recorder to phone (notify) | `69abc935-4eb8-982e-6e55-b812ef754bbf` | `3dd03220-904f-ddae-be4c-c3209199ab2d` | Different |
| Phone to recorder (write without answer) | `22eb6fbe-75e4-c334-f1ce-73b59c6847e0` | `a81759ef-a552-789f-8347-b53abb5e631e` | Different |
| Flow control characteristic | `064131ea-...`, never used | `81b02f4f-...`, reads `01`; Zoom's app never uses it | Different id, same role |
| Shape of the service: notify, write, flow control | Yes | Yes | Same |
| Pairing, encryption | None | None | Same |
| Name in advertising | "F8n Pro" | "H6studio" | Different |
| When it can be found | 300 s after F8 Control is chosen in its menu | While the menu says "Searching". Time limit not told | Unverified |
| Largest packet | 20 bytes, set by the recorder | Zoom's app asks for an MTU of 100. Limit not told | Unverified |
| Packet form `[command][length][data]` | Yes | Yes | Same |
| Several packets in one notification | Parser handles it | Yes | Same |
| Numbers above 127 in 7-bit parts, low part first | Yes | Yes | Same |
| Firmware text in Device Information | `v_3.0.9.504` | `v_3.0.9.504` | Same |

The last row matters: two different recorders give the same number, so it is most likely the Bluetooth module's. The H6studio's own
firmware version is then **not known**, although that source calls it the recorder's firmware. Ask testers to read it in the recorder's menu.

## Greeting

| What | F8n Pro | H6studio | Mark |
|---|---|---|---|
| First and last message | `B6 00` ... `CA 00` | `B6 00` ... `CA 00` | Same |
| Number of messages | 38 | 14 | Different |
| Pace | Fixed gaps of 120-150 ms, and a wait for the settings | Each waits for its answer, at most 3 s | Different |
| Who are you | `BA 00`, answer `BB` with "ZOOM F8n Pro" | `FA 00`, answer `FB` with a name the user can change | Different |
| `BA 00` on the H6studio | | In the command list, not tried | Unverified |
| App version `D1`, module version `D2` | Yes | In the command list, not used | Missing |
| Kind of app `FF 01 01` | Not used | Yes | Missing on F8n Pro |
| Timecode on `FD 01 01` | Not used | Yes | Missing on F8n Pro |
| All settings `A7 00`, about 48 packets, ends with `82` | Yes, and must be waited for | In the command list, not used | Missing |
| State `91 00`, answer `92` | Yes | Yes | Same |
| Card `95 01 slot`, answer `96` | Two cards | Slot 0 only | Same bytes |
| Format `97 01 slot`, answer `98` | Two cards | Slot 0 only | Same bytes, different codes |
| Name of the file `AE 00` | Answer `BF`, plain text | `AE 01 00`, answer `EC`, three bytes a character (as on the F6) | Different |
| Menu questions `E0`, `E8` | Ten, needed | Not used | Missing |
| Switching on streams `8A 8D 8E 8F 90` with `01 01` | Yes | Yes, another order | Same bytes |
| Streams `8B` limiter, `8C` clip | Yes | In the command list, not used | Missing |
| Confirming received data with `80 01 00` | Needed during the settings; we always do it | The source's program never does it | Different |

## REC, STOP and state

| What | F8n Pro | H6studio | Mark |
|---|---|---|---|
| Key down `A2 01 key`, key up `A3 01 key` | Both are sent | Zoom's app sends only key down; key up is optional | Same bytes, different use |
| Keys `00` REC, `01` PLAY, `02` STOP | Yes | Yes | Same |
| Answer to the key itself | None | None | Same |
| State `92 01 x`: 0 stopped, 1 recording, 2 recording paused, 3 playing | Yes | Yes | Same |
| Start is told | Yes | Yes | Same |
| Stop is told | Every time on ours, after 0.7-1.3 s; others have seen it missing | Yes, in the one example | Same, needs more tests |
| A press on the recorder itself is told | Yes, tried by us | Not told in the source | Unverified |
| REC while recording: nothing, pause or stop | Not tried. Our app never sends it | Not told in the source | Unverified |
| REC without a card | `D4` with the text "No Card !" | `D4` exists, not seen in this case | Unverified |
| Arming `0C`-`13`, answer `9C` | Yes | In the command list, not seen | Missing |

## Values

| What | F8n Pro | H6studio | Mark |
|---|---|---|---|
| Level | `83`, 14 values of 0-127, every 60-90 ms | `FE 03 kind L R`, 0-127, about 8 a second | Different |
| Scale of the level | Linear: `20 log10(v/127)` dB | Called linear; dB not told | Unverified |
| Battery | `88 05`: voltage, percent, source | `88 03`: 0 none, 1 empty to 4 full, source | Different |
| Power source | 0 DC, 1 EXT, 2 AA | 0 internal, 1 external, 2 battery | Different |
| Battery on internal power | | The example shows level 0, "not available" | Unverified |
| Time left `89 06 slot ss mm hL hH x` | Yes | Yes | Same |
| Elapsed time `86 06 x x ss mm hL hH` | Yes | Yes | Same |
| Card state in `96` | 1 ok, 2 not usable | 1 ok, 2 not playable. But the example **shows 2 and then records** | Unverified |
| Timecode from the recorder, `87` | Every 60-90 ms, also when stopped | Never seen, although switched on | Missing |
| Timecode to the recorder, `87 06` | Not known | Zoom's app sends it once a second during sync | Missing on F8n Pro |
| Date and time `A9 06 ss mm hh DD MM YY` | Yes, without an answer | Yes, answered with `80` | Same bytes |
| Names of channels | `A1 12 32` | Not seen | Missing |
| Message on its screen `D4`, closed by `DE` | Two zeros, then text | Text | Same commands, form of the data unverified |

## Ending

| What | F8n Pro | H6studio | Mark |
|---|---|---|---|
| Goodbye `B7 00` | Not used by Zoom's app, and no goodbye is documented | Yes, before the link is dropped | Different |
| Link dropped without a goodbye | Can be found again at once, within its 300 s | **Can stop answering until the menu is chosen again** | Different |
| Recording goes on after a lost link | Expected, but not noted in our tests | Not told in the source | Unverified |

## What this means for the app

1. **One family, two dialects.** Packet form, REC/STOP, state, elapsed time and time left can share code. Greeting, level, battery, names and
   goodbye need a driver for each. An F2-BT driver should be new and small, not more special cases in `F8nDriver`.
2. **Battery cannot always be a percentage.** The data model has percent; steps of 1-4 must be added when the first recorder that needs them is built.
3. **No timecode can be expected** outside the F series, which is why phase 4 uses the clap.
4. **A goodbye may be needed**, also when Android closes the app. A phone that disappears can leave an H-series recorder stuck.
5. **Found on the way: until 0.7.0 Liuku connected to H-series recorders.** `BleWire` accepts service `530ca1f1-...`, because an F6 was reported to use it
   too. An H6studio would then have got the F8n Pro's greeting, which nobody has tried on one. That broke the rule to send only what has been seen.
   **Changed in 0.7.1:** behind the adapter only `B6` and `BA` are sent until the recorder has said that it is an F6 or F8.

## The guess at the F2-BT

`F2Driver.kt` assumes that what is marked *Same* above also holds for the F2-BT. It is tested only against a pretend one and is not used by the app. Nothing in it is to be sent to a real recorder before a capture has shown it.

## Questions for the F2-BT capture

All of the above, and first: is the service one of these three, and does the packet form `[command][length][data]` hold? [CAPTURE-F2.md](CAPTURE-F2.md) is made to answer them.
