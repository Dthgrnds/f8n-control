# Zoom F8n Pro Bluetooth protocol

What the app relies on, and how sure we are. Packets are `[command][length][payload]`.

## Observed on an F8n Pro by others

- Service and characteristic UUIDs, and the 39-frame session start (`ZoomProtocol.kt`).
- Every notification must be answered with `80 01 00`, or the recorder stops sending.
- `A7 00` requests all parameters. The reply includes `A1` with sub-command `00` (trim), `01` (pan)
  and `02` (faders and outputs).
- Set commands: `A1 03 05 ch v` fader, `A1 03 05 08/0A/0C v` L/R, MAIN, SUB,
  `A1 04 03 ch lo hi` trim, `A1 04 04 ch lo hi` pan.

## Confirmed on our F8n Pro

The `01.00` it reports in `D3` is the Bluetooth module's version. The recorder's own firmware is not known yet;
it is shown in the recorder's menu.

- Pan is 0..200 with centre at 100, as two 7-bit bytes. Centred tracks report `64 00`.
- `A1 12 32 ch name` Home Screen track names, zero terminated (8 and 9 are L and R). Bytes after the
  zero are leftovers.
- `A5 11 page` fixed short labels: four to a packet, then L/R and SUB, then MAIN. Not used.
- `87 04 ff ss mm hh` timecode.
- `88 05 lo hi ...` supply voltage in tenths; `75 00 5C 00 00` on DC with 11.8 V shown. The other
  bytes and power sources are not mapped.
- `96 03 slot card 00`: 0 empty, 1 ok, 2 not usable, 3 playing.
- `A1 02 22 01` (Circle) is refused on our F8n Pro, stopped and recording: `D4` with "Error !", then `81 01 00`. So is the
  question `A1 01 23`. On the F6 a file must first be chosen in the file browser (LifoSuello/F6-Remote); how is unknown here.
- Levels sent by us are never repeated. Without a poor signal, no silence longer than 1 s was seen, and `91 00` was answered
  within 0.1 s. At -100 to -104 dBm the longest silence was 2.3 s before contact was lost.
- `92 01 state`: 0 stopped, 1 recording, 2 recording paused, 3 playing.
  On our F8n Pro every stop was announced, 0.7-1.3 s after the stop key. The counter stays as the fallback, because others
  have seen stops without an announcement.
- `9C 03 a b c` track status. `a + (b << 7) + (c << 14)` holds two bits per track (tracks 1-8, L, R):
  0 off, 1 armed, 2 playing.
- `86 06 xx xx ss mm hL hH` counter. `89 06 slot ss mm hL hH xx` remaining time per card.
- `BF` play name and `C0` record name: `00 kind lenLo lenHi text`. Later chunks (`n text`) are assumed.
- `D4 12 00 00 text` message on the recorder's screen, `DE 00` closes it.

- `A2 01 key` then `A3 01 key` about 35 ms later is a button press. Key `11` toggles arming of track 6.

- `A1 09 0C` + 8 values: phantom power on or off for inputs 1-8. `A1 03 0D ch v` one change, `A1 02 0E v`: 0 is +24 V, 1 is +48 V.
  Reported only: a change sent by us is silently ignored.
- `C0` with the name of the new take comes about 100 ms after `92 01 01`, and stays until the next recording.

## Zoom F6 with the BTA-1 adapter

Measured by [LifoSuello/F6-Remote](https://github.com/LifoSuello/F6-Remote) (MIT) on firmware 2.20. **Not checked by us.** The
messages are those of the F8n, with these differences:

- Advertises as "F6"; `BB` says "ZOOM F6". Service `5e981594-cd7d-4201-86b9-560cf375abae`, write `cbeb8809-028a-4195-b4a5-762ff6e500a9`,
  notify `4076b47f-130b-407c-a2f4-d52945cb84b5`. Another service, `530ca1f1-...`, is also accepted.
- A packet longer than 20 bytes blocks it. The greeting gives version `1.3.0.40`. Meters are not acknowledged.
- Six tracks and one output (`08`). Trim 0..63 is +12..+75 dB.
- With 32-bit float (`98 04 card type rate 2`) faders are `A1 04 35 ch lo hi`: 0 mute, 1..121 is -60..+60 dB.
- A key must be held at least 100 ms or so; one of 38 ms was ignored.
- File names: `AE 00` gives `EC` (the present file), and `ED` names the take that begins. Three bytes for each character, in parts.
- The app counts the length of a take itself when no counter comes. Changing names, and playing, are not built or not known.

## Still to be confirmed

- Keys `0C`-`13` arm tracks 1-8, following from track 6. On an H6studio `00`, `01`, `02` are record,
  play and stop.
- Trim 0..65 is +10..+75 dB (microphone inputs). Outputs 1..121 are -48..+12 dB, 0 is mute.
- The dB scale of the track faders is unknown (the manual gives mute, -48..+24 dB), so no dB is shown.
- `83` holds 14 meter bytes: 8 tracks, then L/R, MAIN, SUB pairs. Only seen silent so far.
- `84` limiter and `85` clip carry two bytes, probably 7 bits each in meter order.
- `C7` PFL: named on an H6studio, never sent by the app.

## Reported by others, not yet checked on our unit

From [Ashtry197/zoom-f8-ble-protocol](https://github.com/Ashtry197/zoom-f8-ble-protocol) (CC BY 4.0, firmware 1.20):

- Keys `00` REC, `01` PLAY, `02` STOP and `0C`-`13` arm were confirmed there on an F8n Pro.
- PFL keys are `04`-`0B`, not `14`-`1B`. `14` is forward and `15` rewind (tried on an F8n Pro on 2026-12-31; the source says the opposite), and **`16` is the slate tone**.
- Output fader ids are `08` L/R, `0A` **SUB**, `0C` **MAIN**. We send `0A` for MAIN and `0C` for SUB, so the two
  are probably swapped in the early version. The label order we saw ourselves (L/R and SUB, then MAIN) agrees with that.
- Track fader scale: 0 mute, 1..97 is -48..0 dB in 0.5 dB steps, 98..121 is +1..+24 dB in 1 dB steps.
- The first arm key after connecting can be dropped. `9B 00` reads the armed tracks again.

## Sources

- [LoicLac/ZOOM_CONTROL_8](https://github.com/LoicLac/ZOOM_CONTROL_8): F8n Pro captures
- [LifoSuello/F6-Remote](https://github.com/LifoSuello/F6-Remote) (MIT): the F6
- [jdaugherty/zoom-control](https://github.com/jdaugherty/zoom-control): command names (H6studio)
- [doctorsolberg/better-smc-mixer](https://github.com/doctorsolberg/better-smc-mixer): SMC-Mixer behaviour
- Zoom F8n operation manual: value ranges

These were used as documentation; no code was copied.
