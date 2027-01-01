<p align="center"><img src="art/Liuku.png" width="140" alt="Liuku icon"></p>

<h1 align="center">Liuku</h1>

<p align="center">Remote control for the Zoom F8n Pro and F6 recorders, made for one hand on a film set.</p>

<p align="center">
<a href="https://github.com/Dthgrnds/f8n-control/releases/latest/download/Liuku.apk"><b>Download the app (APK)</b></a>
&nbsp;·&nbsp;
<a href="https://liuku.app/demo/"><b>Try the demo</b></a>
</p>

> **Test version:** Liuku controls a real F8n Pro over Bluetooth, tried on one recorder so far. The F6 is new and has not been tried on a real one yet. Tested phones: Google Pixel 8 Pro, Samsung Galaxy S22 5G and S9. **Try it on a spare card before you use it on a job.**

> The download is version 0.11.0. The app asks before it checks for updates, and nothing else uses the internet. [Privacy](https://liuku.app/privacy)
>
> **From 0.5.0 the app is signed with its own permanent key.** Uninstall an older version first, as Android does not update across the change. Share the sound report before that: marks and notes in the phone are lost. This happens only once.

| Ready | Recording | White, 2 x 4 | Red |
|---|---|---|---|
| ![Ready](docs/images/liuku-row-black.png) | ![Recording](docs/images/liuku-recording.png) | ![White theme](docs/images/liuku-grid-white.png) | ![Red theme](docs/images/liuku-row-red.png) |

**Do you have another recorder with Bluetooth, such as a Zoom F2-BT or an H-series with a BTA-1?** [Help us support it](docs/TESTERS.md). Liuku can listen to it for three minutes, without sending it any commands, and make a report for you to send us.

### Several recorders (experimental)

<img src="docs/images/liuku-several.png" width="250" alt="Four recorders, three recording and one that did not start">

One REC starts all recorders, each is confirmed on its own, and the app shows which one is missing. It has not been tried on real recorders together, so always check the recorders themselves. Try it without a recorder: tap **Try without a recorder**, then the gear icon and **Add or change recorders**.

## Install

1. Open this page on your Android phone (Android 8 or later) and tap **Download the app** above.
2. Open the downloaded file. If Android asks, allow your browser to install apps, then go back and tap **Install**.
3. On an F8n Pro, choose **MENU, SYSTEM, Bluetooth, F8 Control, Yes**. On an F6 with a BTA-1 adapter, choose **MENU, SYSTEM, Bluetooth, F6 Control, Connect**. Close other apps that control the recorder.
4. Open Liuku, tap **Find recorder** and choose yours. Connecting takes about 15 seconds.

**No recorder?** Tap **Try without a recorder**, then **SIMULATED** to try a lost connection, a low battery and other faults.

**No Android phone?** Tap **Try the demo**: the app opens in your browser. Press **What is this?** there to have any part explained.
You can also compare two versions.

## What works

| Part | State |
|---|---|
| REC and STOP with confirmation, meters, faders, arming, PFL, names, timecode, battery, time left | Works on an F8n Pro |
| Reconnecting after lost contact | Works on an F8n Pro |
| L/R, MAIN and SUB levels, pan, trim | Built; not yet checked on a recorder |
| Digital slate with timecode, clap and estimated error in ms and frames | New in 0.4.0; not yet tried with a camera |
| Drift report: how far the phone's clock drifted while the recorder was away | New in 0.5.0; not yet tried on a recorder |
| Notes, NG, Room tone, disturbances on a timeline, sound report (CSV) | New in 0.4.0; kept in the phone |
| Tells when there is a newer version, when asked, or once a day if you say yes | From 0.6.2 it asks first. Only reads a version number from liuku.app; sends nothing about you |
| 48 V phantom power | Shown. The recorder lets no app change it |
| Several recorders with one REC button, at most four (F8n Pro, and F6 with BTA-1) | **Experimental**, new in 0.8.0, available before field testing: not yet tried on real recorders together. The Zoom F2-BT cannot be connected yet, only simulated |
| Zoom F6 with BTA-1, 6 channels | New in 0.4.0; not yet tried on a real F6 |
| Circle, False take | Only on the simulated recorder |
| Black, white and red themes; phone, tablet, landscape | Works |
| Folders and takes on the SD card: browse, rename, create, delete | Under construction: the menu is there, greyed out. The folder functions are being evaluated. We are not sure that all of them will work, and parts of this update may be withdrawn, depending on compatibility and performance. |
| English, and Swedish if you choose it in the settings | New in 0.7.2: English is used whatever the phone's language is |
| Other USB MIDI mixers and controllers: teach the app what each fader, knob and button does | New in 0.7.0; not yet tried with a real one |
| [Ready-made layouts](docs/CONTROLLERS.md) for 21 controllers from Akai, Asparion, Behringer, Icon, Korg, midiplus, Novation, PreSonus, Samson and Studiologic | New in 0.9.0; not yet tried with real ones |
| USB fader mixer (M-Vave SMC-Mixer) | Faders and arrow buttons work; the other buttons are being tried |

More: [progress and decisions](docs/LIUKU.md), [specification](docs/SPEC.md).

**Not affiliated with any brand.** Liuku is an independent app, made by Tilvik. It is not affiliated with, sponsored by or endorsed by Ableton, Akai Professional, Asparion, Behringer, Google, Icon Pro Audio, Korg, Mackie, midiplus, M-VAVE, Novation, PreSonus, Samson, Samsung, Studiologic, Tascam or Zoom. Their names and trademarks belong to them. We use the names only to say which devices Liuku is made for, or may work with.

## For developers

Needs JDK 17 and the Android SDK (platform 35, build-tools 35.0.0).

    ./gradlew :core:test :app:testDebugUnitTest :app:assembleRelease \
        :liuku:testDebugUnitTest :liuku:assembleRelease

`core` is plain Kotlin: protocol, state, mixer mapping and a simulated recorder. `liuku` is the app; `app` is
the early version. Screen tests write pictures to `liuku/build/screens`;
`tools/update-screenshots.sh` copies the ones used on this page.

See [docs/PROTOCOL.md](docs/PROTOCOL.md) for the protocol and its sources.

## The early version

[Version 0.2.1](docs/EARLY-VERSION.md) looks different. It gets no new features.

## License

Free to use, also on paid jobs, and free to change and share. **Nobody may sell it**, or a service that is mainly this app. In legal terms: MIT with the
[Commons Clause](LICENSE). That makes the code open to read and use, but not "open source" in the strict sense. The names and logos Liuku, Samtaka and Tilvik are not
included. Thanks to the projects in [NOTICE](NOTICE).
