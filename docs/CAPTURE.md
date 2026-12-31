# Capturing arm, solo and transport

Records what Zoom's F8 Control app sends, so this app can send the same.

1. On the phone, open **Settings > About phone > Software information** and tap **Build number** seven
   times. In **Developer options**, turn on **USB debugging** and set
   **Enable Bluetooth HCI snoop log** to the full option.
2. Turn Bluetooth off and on. Disconnect other Bluetooth devices.
3. Put a spare SD card in the recorder. Open F8 Control and connect.
4. Press everything **in F8 Control on the phone**, not on the recorder, except the last step. Wait about 5 seconds between steps and do them in this order:
   1. Track 1 off, then on. Track 2 off, then on. Track 8 off, then on.
   2. PFL on track 1 on, then off. Track 2 on, then off. Track 8 on, then off.
   3. Rec, wait 10 seconds, Stop. Play, wait 5 seconds, Stop.
   4. On the recorder itself: track 1 off, then on.
5. Close F8 Control and connect the phone to the computer by USB.
6. Run `adb bugreport` and take only the `btsnoop_hci` log out of the zip.
7. Turn the snoop log off again.

A bug report and a Bluetooth log contain private data from the phone. Do not commit or share them;
`.gitignore` excludes the usual names.
