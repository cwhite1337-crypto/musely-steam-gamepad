# Downloads

Every build is attached to the [Releases page](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases).
Builds are **0.x pre-releases** for testers. Check `SHA256SUMS.txt` on the
release if you want to verify a download.

You need two things: the **bridge** on the PC that runs Steam, and the
**companion app** on your phone, tablet or Steam Deck.

## Bridge (the PC running Steam)

| Your PC | Download |
| --- | --- |
| Ubuntu, Debian, Fedora, Arch, CachyOS, SteamOS and other x86_64 Linux | [`MuselyBridge-Linux-x86_64-v0.2.1.tar.gz`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyBridge-Linux-x86_64-v0.2.1.tar.gz), then run `packaging/install-linux.sh` |
| Windows 10 / 11 | [`MuselyBridge-Windows-Setup-v0.2.1.exe`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyBridge-Windows-Setup-v0.2.1.exe) (installer) or [`MuselyBridge-Windows-x86_64-v0.2.1.exe`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyBridge-Windows-x86_64-v0.2.1.exe) (portable) |
| Steam Deck or SteamOS with Decky Loader | [`MuselyGamepad-Decky.zip`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyGamepad-Decky.zip) |

## Companion app

| Your device | Download |
| --- | --- |
| Android phone or tablet (8.1+) | [`MuselyCompanion-Android-v0.2.1.apk`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyCompanion-Android-v0.2.1.apk) |
| Steam Deck (limited GTK client) | [`MuselyCompanion-SteamDeck-v0.2.1.tar.gz`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyCompanion-SteamDeck-v0.2.1.tar.gz) |
| iPhone / iPad | [`MuselyGamepad-iOS-source-v0.2.1.zip`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.1/MuselyGamepad-iOS-source-v0.2.1.zip) (build it yourself in Xcode; no signed build yet) |

## Install

Step by step instructions: [Quickstart](quickstart.md).

Android: allow "install unknown apps" for your browser or file manager, open
the APK, then pair with the code shown in the bridge log. The app can update
itself from **Options** afterwards.

## Updating

Open **Options -> Check for updates** in the app. It updates itself and, on
Linux, the bridge too. See [Security](security.md#updates) for how that works and
what it does and does not guarantee.
