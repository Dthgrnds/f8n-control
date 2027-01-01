# Do you have a Zoom H recorder? Help us support it

**Liuku** and **Samtaka** are Android apps for sound recordists. They work with the Zoom F8n Pro. To support your recorder we need to see
what it says over Bluetooth. Liuku cannot control your recorder yet, but from version 0.9.0 it can listen to it.
We have nothing to do with Zoom Corporation.

## What you need

| | |
|---|---|
| Recorder | See the table below |
| Adapter | Zoom BTA-1, in the recorder |
| Phone | Android, for both steps |
| Computer | Only for step 2. Mac, Windows or Linux, with `adb` and Python 3 |

| Model | Firmware that Zoom's app asks for | Our status |
|---|---|---|
| H2essential | | Not tested |
| H4essential | 2.02 or later | Not tested |
| H6essential | 3.02 or later | Not tested |
| H5studio | | Not tested |
| H6studio | | Not tested |

Zoom does not list the H1essential for its app. Step 1 with one is still of interest, if the adapter fits.

## Step 1: let Liuku listen, 3 minutes

From version 0.9.0. Liuku sends no commands to the recorder: it connects, and notes what the recorder says by itself. You make one short recording with
the recorder's own buttons, so use a card with nothing important on it.

1. Put the adapter in if the recorder needs one, turn the recorder on, and turn Bluetooth on in its menu if it has such a choice. Close Zoom's app.
2. Install [Liuku](https://liuku.app/beta/). Open the gear, and tap **Listen to a recorder** under "Help us support more recorders".
3. Tap **Find recorder**, choose yours, and do the five things the app asks for, one at a time.
4. Write the model, and the firmware version from the recorder's menu. Tap **Read the report** if you want to see all of it.
5. Tap **Send by email**. Your own email app opens with the report attached, addressed to listening@liuku.app. Nothing is sent before you send it.

**Did the recorder say nothing?** That is common: many wait for a greeting that we do not know. Send the report anyway. It tells how the recorder can be reached.

Thank you! That already tells us a lot. You can stop here.

## Step 2: a log, 30 minutes. Only if we ask for it

Your phone notes what Zoom's own app and the recorder say to each other, while you connect, record and stop a few times. We send a short list
for your model. Use a card with nothing important on it, and **never touch "format" or "factory reset"**.

**The raw log holds more than the recorder:** other Bluetooth devices, and the full bug report holds much about you and your phone.
**Never send it to anyone, and not to us.** Run our tool, [btsnoop-one.py](../tools/btsnoop-one.py), on your own computer. It takes out your recorder only, as plain text:

    python3 btsnoop-one.py bugreport.zip
    python3 btsnoop-one.py bugreport.zip --device 1 -o recorder.txt

Read through `recorder.txt`, and send it only if you are happy with it.

## What we collect, and how to have it deleted

- **We get** only what you send: the report from step 1, which also tells your phone's model and Android version, and `recorder.txt`. Both hold the recorder's Bluetooth data with times, and can hold
  file and project names from its card. The app and the tool leave out Bluetooth addresses, serial numbers, pairing keys, and all other devices.
- **We use it** only to make the apps work with your model. Logs are not published. What we learn about the recorder is, without your name.
- **To delete it**, write to hello@samtaka.app and say what you sent. On Discord you can also remove your own message.
- **On your side**, afterwards: delete the bug report and `recorder.txt`, set the Bluetooth log to off in the developer options, turn off USB
  debugging, and turn Bluetooth off and on.

## What happens then

First the app only **reads** from your model: level, time, battery. REC comes only after a log from that model has shown how it is done. The table
says "Not tested" until somebody has confirmed it on a real recorder.

Send the report from step 1 to listening@liuku.app, and the log from step 2 to hello@samtaka.app, or as a private message on Discord: https://discord.gg/vY9xqfrtb. Please do not post logs in an open channel.
