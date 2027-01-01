# Test card: the recorder on a USB cable

For an F8n Pro and a Mac. Shows whether the recorder answers when a program acts as Zoom's remote, the FRC-8. Takes about 20 minutes.
The tool is `tools/frc8.swift`. In the first part it only greets the recorder and keeps the contact alive.

## First: one setting, BEFORE the cable goes in

1. On the recorder: **MENU > USB > FRC-8 > USB Bus Power**.
2. It must **NOT** be on **Supply to FRC-8**. If it is, choose the other option.
3. Cannot find the menu, or not sure? **Stop, and do not connect the cable.** Write to me what you see.

Why: with that setting the recorder sends power out through the USB port. Zoom's manual says that nothing but an FRC-8 may then be connected, as both
the recorder and the other device could be damaged. A Mac sends power out through its port too.

## Before you start

- **Cable:** USB Mini-B to the Mac, one that carries data. Straight into the Mac, or through a plain adapter. **No hub, and no charging hub.**
- **Power:** batteries or the recorder's own AC adapter. The recorder cannot run on USB.
- **SD card:** a spare one with nothing of value on it. Part 3 may damage a file.
- **Headphones off your ears,** and no loudspeakers connected.
- **MENU > USB > FRC-8 > Knob/Fader Mode:** write down what it says, then choose **Safety**. Put it back afterwards.
- While connected, **never open Firmware Version or the firmware update** in the FRC-8 menu. Others report that the recorder's screen hangs there until the cable is out.
- Close Liuku and F8 Control on all phones.
- Arm inputs 1 and 3, and set faders 1 and 2 to clearly different levels. Write down what you have set.

In Terminal, go to the project folder once: type `cd `, drag the folder into the window, and press Enter.

## Part 1: does it answer?

1. Start the tool: `swift -suppress-warnings tools/frc8.swift`
2. Connect the cable. On the recorder: **MENU > USB > FRC-8 > Connect**.
3. Wait 15 seconds. Then, on the recorder, one at a time, with about 5 seconds between: disarm input 3, arm it again, move fader 1, turn trim 1, press PFL on input 1 twice, speak into input 1.
4. Record 10 seconds **with the recorder's own buttons**, and stop.
5. Type `note` and what you saw, for example `note screen says connected`. Then type `quit`.
6. On the recorder, choose **Disconnect**. Then pull the cable.

Nothing happened at all? Do part 1 once more with `swift -suppress-warnings tools/frc8.swift --greeting 2`. It also tells the recorder a made-up
version number and that the remote has 12 V, which others needed. It still changes no settings.

**Stop here if neither answered,** and send me the logs.

## Part 2: commands, one at a time

1. Start with `--commands` at the end, and with `--greeting 2` too if that was what worked. Connect as before.
2. Type these one by one. After each, look at the recorder and write what happened: `note` and a few words.
   `arm 3`, `arm 3`, `pfl 1`, `pfl 1`, `fader 1 100`, `fader 1 110`, `rec`, wait 10 seconds, `stop`
3. Does a fader only move after it has passed the present level? That is what Safety should do.

## Part 3: pull the cable during a take

Zoom says to choose Disconnect first, so this is for the spare card only.

1. Type `rec`. Wait 10 seconds, and **pull the cable**.
2. Write down: does it go on recording? For how long? Any message on the screen?
3. Put the cable back after 20 seconds. Write down what happens. The tool greets again by itself, but never repeats a command.
4. Stop on the recorder. Play the take: is it whole?

## Part 4: Bluetooth at the same time

1. With the cable connected and the tool running without `--commands`, try to connect Liuku over Bluetooth. Does it work? Does the recorder say anything, and does the cable go on working?
2. Then the other way: Liuku first, then **FRC-8 > Connect**.
3. Record 10 seconds from Liuku in each case that works.

## Send me

- All files named `frc8-...log` in the folder `captures`. They hold times, levels and buttons, and can hold names if the recorder sends any. That folder never reaches GitHub. Do not post the files in the Discord.
- Your notes, and anything that differed from this card.
- What USB Bus Power and Knob/Fader Mode were set to from the start.

Then put Knob/Fader Mode back, and delete the test takes yourself.
