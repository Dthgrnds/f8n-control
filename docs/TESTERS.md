# Do you have a Zoom H recorder? Help us support it

**Liuku** and **Samtaka** are Android apps for sound recordists. They work with the Zoom F8n Pro. To support your recorder we need to see
what it says over Bluetooth. Liuku refuses your recorder for now, so you do not need our apps for this.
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

## Step 1: a scan, 5 minutes

Nothing is sent to the recorder, and nothing is recorded.

1. Put the BTA-1 in, turn the recorder on, and turn Bluetooth on in its menu if it has such a choice. Close Zoom's app.
2. Install **nRF Connect for Mobile** (by Nordic Semiconductor) and tap **Scan**. Do **not** tap **Connect**.
3. Find your recorder, and tap its row to open the details. If it is not there, look through the scanner's filter: it can hide devices.
4. Send us, **as text and not as a picture** (a picture also shows addresses, and your neighbours' devices):
   - model, and firmware version from the recorder's menu
   - the name in the list. If you gave the recorder a name of your own, write "own name"
   - the service UUID. Does it begin with `530ca1f1`?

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

- **We get** only what you send: the text from step 1, and `recorder.txt`. It holds the recorder's Bluetooth data with times, and can hold
  file and project names from its card. The tool leaves out Bluetooth addresses, serial numbers, pairing keys, and all other devices.
- **We use it** only to make the apps work with your model. Logs are not published. What we learn about the recorder is, without your name.
- **To delete it**, write to hello@samtaka.app and say what you sent. On Discord you can also remove your own message.
- **On your side**, afterwards: delete the bug report and `recorder.txt`, set the Bluetooth log to off in the developer options, turn off USB
  debugging, turn Bluetooth off and on, and uninstall nRF Connect.

## What happens then

First the app only **reads** from your model: level, time, battery. REC comes only after a log from that model has shown how it is done. The table
says "Not tested" until somebody has confirmed it on a real recorder.

Send to hello@samtaka.app, or as a private message on Discord: https://discord.gg/vY9xqfrtb. Please do not post logs in an open channel.
