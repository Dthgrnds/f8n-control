# Capture guide: F2-BT with Zoom's F2 Control

The aim is a log of what F2 Control and the F2-BT say to each other. About 45 minutes, and then one long recording of 60 minutes.
**Not tried yet:** the names of buttons and menus can differ a little from what is written here.

## Rules

- Use a card with nothing important on it.
- **Never touch "format SD card" or "factory reset"** in F2 Control.
- One thing at a time. Three times each. Write down the clock time of the first one.
- If something unexpected happens, write it down and go on. That is often the most useful part.

## Before

1. **Finish the drift test first.** This guide turns Bluetooth off and on, which ends it.
2. Install F2 Control. Close Liuku and Samtaka completely.
3. Turn off or move away headphones, watch and car. The log records every Bluetooth device that is connected, also their sound and data.
   The tool removes them later, but it is better if they are never there.
4. **Settings > About phone**: tap **Build number** seven times. **Settings > System > Developer options**: set **Enable Bluetooth HCI snoop log** to
   **Enabled** (not "filtered"), and turn on **USB debugging**.
5. Turn Bluetooth off and on. The log does not begin before that.
6. Let a clock with seconds be seen on a second device, or read the phone's own. Write times as hh:mm:ss. The log uses the phone's time.
7. Write down: the firmware version of the F2-BT (in F2 Control), the version of F2 Control, the battery type, and whether the recorder has a name you gave it.
   A name is sent in the open and will be in the log, so avoid real names.

## Part A: short actions

Wait **10 seconds** between actions and **30 seconds** between rows. The pauses are what make the log readable.

| # | Do this three times | Time of the first | What happened |
|---|---|---|---|
| 1 | Open F2 Control and connect. Wait 20 s. Disconnect in the app | | |
| 2 | Connect again and stay connected. Then do nothing for 60 s (once is enough) | | |
| 3 | REC in the app. Wait 10 s. STOP in the app | | |
| 4 | REC on the recorder itself. Wait 10 s. STOP on the recorder. Does the app show it? | | |
| 5 | REC in the app. Wait 10 s. STOP on the recorder | | |
| 6 | REC on the recorder. Wait 10 s. STOP in the app | | |
| 7 | REC in the app. After 5 s, press REC **on the recorder** once. Does it go on, pause or stop? Then STOP | | |
| 8 | REC in the app. After 5 s, press the app's REC button again, if it is still there. What happens? Then STOP | | |
| 9 | Level: 10 s of silence, 10 s of steady speech close to the microphone, one clap | | |
| 10 | Set date and time from the app, if it can | | |
| 11 | HOLD on, then off, if it has one. Then REC in the app while HOLD is on, and STOP | | |
| 12 | Card out. REC in the app. What does the app say? Card in | | |

Row 12 only while it is **not** recording.

## Part B: ending the contact

| # | Do this three times | Time of the first | What happened |
|---|---|---|---|
| 13 | REC in the app. Swipe the app away. Wait 20 s. **Is the recorder still recording?** Open the app again: does it show the recording? STOP | | |
| 14 | REC in the app. Walk away until contact is lost. Wait 20 s, come back. Does it reconnect by itself? STOP | | |
| 15 | Turn the recorder off while connected, then on. What does it take to connect again? | | |

Fetch the log now, before part C (see below). Android keeps only about the last 130,000 packets, and an hour can push out the beginning.

## Part C: 60 minutes

A review of F2 Control says that it stops responding while recording. This shows whether the link or only the app fails.

1. Turn Bluetooth off and on, to begin a new log. Connect.
2. REC in the app. Write down the time.
3. Let the phone lie with the screen off for 20 minutes, then on for 20 minutes, then in use with other apps for 20 minutes.
4. About every 10 minutes: does the elapsed time move, and does the level move? Write down the time of each look.
5. STOP in the app. If nothing happens, wait 10 s, write it down, and stop on the recorder.
6. Fetch the log at once.

## Fetching the log

1. Connect the phone with USB and allow debugging.
2. On the computer: `adb bugreport f2-a.zip` (and `f2-c.zip` after part C). It takes a few minutes.
3. Pick out the recorder:

       python3 tools/btsnoop-one.py f2-a.zip
       python3 tools/btsnoop-one.py f2-a.zip --device 1 -o captures/f2-a.txt

   If the F2-BT is not in the first list, use `--all`. That list shows everyone's devices nearby: do not share it.
4. Look through the text file. It should hold no addresses, serial numbers or other devices.
5. **Delete the .zip files.** A bug report holds far more about you than Bluetooth.

`captures/` is never put on GitHub.

## Afterwards

Set the snoop log to **Disabled**, turn USB debugging off, and turn Bluetooth off and on. Otherwise the phone goes on recording.

Then tell me: the text files, the tables with times, and the versions from step 7.
