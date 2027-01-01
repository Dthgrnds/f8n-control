# Task: multi-recorder mode in Liuku, F2-BT first

> The product owner's plan, 2027-01-01. "LIUKU-SPEC.md" is [SPEC.md](SPEC.md). Progress:
>
> | Phase | State |
> |---|---|
> | 1. Before the F2-BT | Done 2027-01-01: [comparison](PROTOCOL-COMPARE.md), `Device` and `Channel` in `Recorder.kt`, `SimulatedF2.kt`, `tools/btsnoop-one.py`, [capture guide](CAPTURE-F2.md). Simulation only; the log tool has not been tried on a real log |
> | 2 | Waits for the F2-BT |
> | 3-5 | Logic with pretend recorders (`Crew.kt`) and [the spec for the designer](design-brief/multi-recorder.html) done 2027-01-01. Screens built in Liuku 0.8.0, with real F8n Pro and F6 and simulated F2-BTs, and released as experimental before field testing. "All rolling" in Samtaka is on hold |

## Goal
One Liuku session controls several physical recorders. One REC button can
start all of them, with confirmation, level, battery and time left per
recorder, and a shared take. Example: F8n Pro (boom, plant) plus one
F2-BT per actor.

Labels: [D] decided, [P] proposal, [V] verify on hardware.
Work in a branch. F8n Pro behaviour must not change.
Stop after each phase and wait for my go-ahead.

## Recorders
| Priority | Model | Bluetooth | Status |
|---|---|---|---|
| 1 | F2-BT | Built in | Being ordered, tested first |
| 2 | H4essential, H6essential | BTA-1 | Need testers |
| 3 | H5studio, H6studio, H2essential | BTA-1 | Need testers |
| Later | H8, H3-VR | BTA-1, Zoom app for iOS only | Parked |

- F2-BT: Zoom's F2 Control app (Android) has REC/STOP, level meter,
  battery, elapsed and remaining time. I found no published protocol.
- Essential/studio series: Zoom's Handy Control & Sync app.
  H6studio protocol: https://github.com/jdaugherty/zoom-control
  (MIT, other models untested).
- H4essential has per-input monitor faders in Zoom's separate iOS app.
- F8n Pro: https://github.com/Ashtry197/zoom-f8-ble-protocol

## Phase 1: before the F2-BT arrives
1. Compare the H6studio and F8n Pro protocols: UUIDs, handshake,
   transport, status, meters, battery, disconnect.
   Mark each: same / different / missing / unverified.
2. Separate **device** from **channel** in the data model. REC state,
   battery, time left and connection belong to the device. Level and
   name belong to the channel.
3. Add simulated F2-BT recorders, including refused REC, lost
   connection and low battery.
4. Write a tool that extracts one recorder's traffic from an Android
   btsnoop log and removes all other devices.
5. Write a capture guide for me: one action at a time, three times
   each, with clock times.

## Phase 2: map the F2-BT
I capture F2 Control on a Pixel 8 Pro. You analyse the log.
- Find: UUIDs, handshake, REC, STOP, status, meter, battery, time left,
  date/time, disconnect.
- Is REC a toggle? Is a REC press on the recorder itself reported?
- Does the connection survive a 60-minute recording? A user review
  reports that F2 Control stops responding while recording on Android.
- Deliver a protocol note: confirmed / inferred / unknown.

Safety:
- Send only commands seen in our captures or documented.
- Never implement or send SD card format or factory reset.
- Use a card without important material.
- Work from captures. Do not decompile Zoom's apps.

## Phase 3: F2-BT driver and multi-recorder mode
- [D] One REC button can start all recorders, each confirmed separately.
- [P] Start the F8n Pro first. Show "3 of 4 rolling".
- [P] Setting per recorder: "follows REC" or "rolls continuously"
  (REC then only marks the take).
- If REC is a toggle, never send it when the state is unknown, and never
  resend it automatically.
- [P] F2-BTs are labelled A, B, C, so fader n stays F8n channel n.
- [P] Lost contact is shown per recorder: "unknown, may still be
  recording". This changes spec 9.2 in this mode. Ask me first.
- Test how many connections a phone can hold together with the F8n
  Pro [V].

## Phase 4: sync with the clap
The F2-BT cannot be assumed to have timecode while remote controlled.
- Slate (Liuku and Samtaka): show when all recorders are rolling.
- Desktop script: find the clap in every file, use the F8n Pro file's
  timecode as reference, and write the start time (BWF TimeReference)
  to COPIES. Never change originals.
- Use a second clap at the end to measure and report clock drift.
- Flag uncertain matches instead of guessing.

## Phase 5: kit for H-series testers
- One page: what is needed (model, firmware, BTA-1, Android phone),
  what to do, what is collected and how to delete it.
- Step 1 is only a Bluetooth scan for the service UUID.
- Testers share only the filtered log, never a full bug report.
- Read-only drivers first. REC only after a capture from that model.
- List each model as "not tested" until someone has confirmed it.

## Acceptance tests
- All existing F8n Pro tests pass.
- 50 REC/STOP cycles with F8n Pro and F2-BT: no wrong state for more
  than 2 s with a working link.
- Losing one recorder never affects the others.
- Killing the app never stops a recording.
- Clap sync is within 1 frame at 25 fps at the clap.

## Out of scope
Zoom M4, H2n, remote port, USB audio, H8 and H3-VR drivers.

Start with phase 1, item 1. Ask instead of guessing if something
contradicts LIUKU-SPEC.md.
