<div align="center">
  <img src="assets/branding/musely-logo.png" alt="Musely logo" width="160">
  <h1>Musely Steam Gamepad</h1>
  <p><strong>A Steam companion app and Wi-Fi controller for your Android phone.</strong></p>
  <p>Use your phone as a second screen for Steam, and plug a controller into it to play over Wi-Fi.</p>
  <p>
    <a href="https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases">Downloads</a> ·
    <a href="docs/quickstart.md">Quickstart</a> ·
    <a href="docs/security.md">Security</a> ·
    <a href="docs/controllers.md">Controllers</a> ·
    <a href="docs/themes.md">Make a theme</a>
  </p>
</div>

> **Pre-release (0.x).** This is testing software and has not had an independent
> security review. Use it on a home network you trust, and please read
> [Security](docs/security.md) first. Reports and reviews are very welcome.

<img src="docs/images/home.png" alt="Musely home screen on a phone: Steam profile, current game and quick actions">

## What it is

Musely is an independent fan project inspired by the Wii U GamePad. It is not affiliated with or endorsed by Valve, Steam or Nintendo.

Think of the Wii U GamePad, but for your Steam PC. Your game stays on the big
screen. Your phone sits beside you and shows the things you would otherwise
alt-tab for, and doubles as the controller.

- **Companion screen.** Your Steam profile, the game you are playing, your library, notes, a timer, and performance graphs.
- **Wi-Fi controller.** Plug a gamepad into the phone (USB or Bluetooth) or use the on-screen controls. The PC sees a virtual Xbox controller, with gyro.
- **Gameplay mode.** Full-screen controls with a trackpad, keyboard, macro tiles, a Steam overlay toggle and a live performance strip.
- **Desktop tray icon.** Shows the pairing code and lets you assign paired phones to Player 1-4.
- **Works with any controller** Android supports, not one specific model.

## Get started in three steps

1. **PC:** install the bridge from the [latest release](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases) (`./packaging/install-linux.sh` on Linux, the Setup `.exe` on Windows).
2. **Phone:** install `MuselyCompanion-Android-v*.apk` from the same page.
3. **Pair:** right-click the Musely tray icon on the PC and read **Pairing code**. On the phone tap **FIND BRIDGE**, type the code and tap **PAIR**. Details and fixes: [Quickstart, step 3](docs/quickstart.md#3-pair-your-phone).

## Screenshots

| Home | Game library |
| --- | --- |
| <img src="docs/images/home.png" width="420"> | <img src="docs/images/games.png" width="420"> |
| **Achievements** | **Notes** |
| <img src="docs/images/achievements.png" width="420"> | <img src="docs/images/notes.png" width="420"> |
| **Instant replay and clips** | **Gallery** |
| <img src="docs/images/replay.png" width="420"> | <img src="docs/images/gallery.png" width="420"> |
| **Performance** | **Gameplay mode** |
| <img src="docs/images/performance.png" width="420"> | <img src="docs/images/gameplay.png" width="420"> |
| **Controller** | **Friends** |
| <img src="docs/images/controller.png" width="420"> | <img src="docs/images/friends.png" width="420"> |
| **Options, updates and themes** | **On-screen keyboard** |
| <img src="docs/images/options.png" width="420"> | <img src="docs/images/keyboard.png" width="420"> |
| **PC power** | |
| <img src="docs/images/power.png" width="420"> | |

Names and avatars in these screenshots are masked.

## Features

- Per-user Steam profile and installed games, read from the Steam files of whoever runs the bridge. Launch or switch games from the phone.
- Live CPU, GPU, RAM and temperature graphs, plus FPS when [MangoHud](docs/performance.md) is set up.
- Steam overlay on/off button in gameplay mode.
- Virtual Xbox controller, mouse, trackpads and keyboard on the host, with gyro on Linux.
- Screenshots, Steam's rolling recording ("Instant Replay") and a TAKE CLIP button. Clips Steam saves show up in a list on the phone, with playback, rename and download.
- Gallery to browse, rename and share screenshots and clips.
- Per-game achievements read from Steam's local files, with a progress bar in gameplay mode and a toast when you unlock one.
- Steam FPS overlay toggle (sends your Steam shortcut, Ctrl+F10 by default).
- Per-game notes with tags, and a timer, on the phone.
- Four color themes, plus an update checker and installer in Options.
- Hidden system navigation bar; swipe with two fingers to reveal it.
- Steam chat (experimental, off by default; [why](docs/security.md#in-app-steam-chat-is-experimental-and-off-by-default)).

## Get started

You need **two downloads**: the app for your phone and the bridge for your Steam PC.
Everything is on the [Releases page](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases); these buttons skip straight to the right file.
Then follow the [Quickstart](docs/quickstart.md).

**1. App for your phone or handheld**

| I have | Download |
| --- | --- |
| Android phone or tablet | [MuselyCompanion-Android-v0.2.5.apk](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.5/MuselyCompanion-Android-v0.2.5.apk) |
| Steam Deck | [MuselyCompanion-SteamDeck-v0.2.5.tar.gz](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.5/MuselyCompanion-SteamDeck-v0.2.5.tar.gz) |
| iPhone or iPad | [iOS source (build in Xcode)](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.5/MuselyGamepad-iOS-source-v0.2.5.zip) |

**2. Bridge for the PC running Steam**

| My Steam PC runs | Download |
| --- | --- |
| Windows 10 / 11 | Not available in this release; the Windows build is paused until it can be tested on a real PC. |
| Ubuntu, Debian, Fedora, Arch, CachyOS, SteamOS | [MuselyBridge-Linux-x86_64-v0.2.5.tar.gz](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.5/MuselyBridge-Linux-x86_64-v0.2.5.tar.gz) |
| Steam Deck with Decky Loader | [MuselyGamepad-Decky.zip](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.5/MuselyGamepad-Decky.zip) |

## How it works

```
 Phone / tablet  ──  Wi-Fi (HTTP + UDP)  ──  Bridge on the Steam PC
  companion app                                 ├─ virtual Xbox pad, mouse, keyboard
  + controller                                  ├─ reads Steam profile and library
                                                └─ system stats, screenshots, replay
```

The bridge is a small Python service. Protocol details are in
[docs/protocol.md](docs/protocol.md).

## Tested on

Please tell us what works for you; open an issue with your setup.

| Item | Result |
| --- | --- |
| Android phone (Nexus 6P, Android 8.1) | Works |
| Ubuntu 24.x KDE Wayland host, NVIDIA GPU | Works |
| Steam games launched from the app | Works |
| Real hardware controllers through the phone, e.g. GameSir G8 | Not yet tested hands-on |
| Windows bridge | Built and unit-tested with fakes; not yet tested on a real PC |
| Steam Deck companion, non-Ubuntu Linux installers | Not yet tested |
| iOS | Source only, unsigned |

## Known limitations

- Wi-Fi traffic is **not encrypted**. See [Security](docs/security.md).
- The phone cannot read Steam's own FPS counter. FPS on the phone needs MangoHud; the FPS tile only toggles Steam's on-screen monitor on the PC.
- Instant Replay and clips rely on Steam's shortcuts (Ctrl+F11 for a clip, Ctrl+F10 for the performance monitor) and on Steam's background recording being on.
- Achievement dates come from the PC's clock, and only Steam's locally cached stats are shown.
- Most games do not use a second screen for menus or maps; Musely gives you notes, guides and macros instead.
- The Windows bridge does not inject gyro.
- The bridge can self-update on Linux only.

## Roadmap

- Independent security review and encrypted transport.
- Tested Windows and Steam Deck builds.
- Signed iOS build.
- More customization in Options.

## Docs

[Quickstart](docs/quickstart.md) · [Downloads](docs/downloads.md) · [Pairing](docs/pairing.md) · [Controllers](docs/controllers.md) · [Performance](docs/performance.md) · [Security](docs/security.md) · [Protocol](docs/protocol.md) · [Decky plugin](docs/decky-plugin.md)

## Contributing

Issues and pull requests are welcome. Run the tests with:

```bash
python3 -m unittest bridge.test_input_mapping bridge.test_daemon bridge.test_games \
  bridge.test_steam_profile bridge.test_virtual_gamepad bridge.test_telemetry_update
```

## Support

Musely is free and open source. If it is useful to you and you want to chip in, you can send a tip on Venmo: [@pecaroo22](https://venmo.com/u/pecaroo22). It is completely optional and nothing is locked behind it.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Icons are from [Lucide](https://lucide.dev) (ISC).
