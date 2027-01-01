# Capturing folders, take names and the card

Records what Zoom's F8 Control app sends when it shows and changes what is on the SD card, so that Liuku can do the same
on the F8n Pro. Only what this log shows is built. Takes about 10 minutes.

**Use a spare SD card with nothing of value on it.** Delete only what steps 11 and 12 say. Never press format.

## Before

1. On an Android phone with F8 Control: **Settings > About phone > Software information**, tap **Build number** seven times.
2. In **Developer options**, turn on **USB debugging** and set **Enable Bluetooth HCI snoop log** to the full option.
3. Turn Bluetooth off and on. Disconnect headphones, watches and everything else on Bluetooth.
4. Put the spare card in the recorder. Record three short takes, about 5 seconds each, on the recorder itself.
5. Open F8 Control and connect. Wait 10 seconds.

## The steps

Do them in F8 Control, in this order. Wait about 5 seconds after each, and write down the time and the exact names you see or type.
Skip what the app does not have, and note that you skipped it.

1. Open the list of takes or files. Scroll to the end and back.
2. Open a folder. Go back up.
3. Select the first take. Then the second.
4. Play the selected take for 5 seconds, then stop.
5. Change the take's scene name to `ABC`. Change its note to `TEST1`.
6. Rename a take or a file to `NAME1`.
7. Create a folder called `NEW1` and select it for the next recording.
8. Record 5 seconds and stop. Look at where the new take ended up.
9. Go back to the first folder and select it again.
10. If the recorder has two cards: change to the other, and back.
11. Rename the folder `NEW1` to `NEW2`.
12. Create a folder called `GONE1`. Delete it while it is empty. Then delete the take from step 8, if the app can.
    If F8 Control cannot delete, write that down: then there is probably no command for it.

## After

1. Close F8 Control. Turn the snoop log off after the next step, not before.
2. Connect the phone to the computer by USB and say that it is done. The log is fetched with `adb bugreport`, and only the
   `btsnoop_hci` file is taken out of it.

A bug report and a Bluetooth log contain private data from the phone. Do not commit, mail or share them;
`.gitignore` excludes the usual names.
