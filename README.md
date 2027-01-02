<div align="center">
  <img src="assets/branding/musely-logo.png" alt="Musely Steam Gamepad logo" width="160">
  <h1>Musely Steam Gamepad</h1>
  <p><strong>Turn your phone into a Wii U GamePad-style second screen and Wi-Fi controller for Steam.</strong></p>
  <p>Open-source Steam companion app for Android and Steam Deck: Steam overlay tools, notes, achievements, performance stats and screenshots on your phone, plus wireless gamepad, gyro, trackpads and rumble for your Linux Steam PC.</p>
  <p>
    <a href="https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/latest">Download v0.2.6</a> ·
    <a href="docs/quickstart.md">Quickstart</a> ·
    <a href="docs/controllers.md">Controllers</a> ·
    <a href="docs/security.md">Security</a> ·
    <a href="docs/themes.md">Themes</a>
  </p>
  <p><img alt="Version" src="https://img.shields.io/badge/version-0.2.6-blue"> <img alt="License" src="https://img.shields.io/badge/license-Apache--2.0-green"> <img alt="Platforms" src="https://img.shields.io/badge/host-Linux%20%7C%20SteamOS-lightgrey"></p>
</div>

> **v0.2.6 pre-release.** Testing software that has not had an independent
> security review. Use it on a home network you trust, and read
> [Security](docs/security.md) first. Reports and reviews are welcome.

<img src="docs/images/home.png" alt="Musely Steam companion app on an Android phone showing the Steam profile, current game and quick actions">

## What is Musely?

Musely is a free, open-source **Steam second-screen app and wireless game controller**. Your game stays on the big screen; your phone shows what you would otherwise alt-tab for and doubles as a **Steam Controller-style gamepad** with gyro, trackpads and haptics. It works with Steam on Ubuntu, Debian, Fedora, Arch, CachyOS and SteamOS, and pairs nicely with Steam Link, Moonlight and Sunshine streaming setups.

It is an independent fan project inspired by the Wii U GamePad. It is not affiliated with or endorsed by Valve, Steam or Nintendo.

## Features

**Second screen for Steam**
- Your Steam profile, installed games and currently running game, launched or switched from the phone.
- Per-game **achievements** with progress and unlock toasts, read from Steam's local files.
- Per-game **notes** with tags, a timer, and a built-in guide browser.
- Live **CPU, GPU, RAM and temperature graphs**, plus FPS with [MangoHud](docs/performance.md).
- **Screenshots, Instant Replay and clips** with a gallery to browse, rename and share.
- Steam overlay and FPS-counter toggles, plus PC power controls.
- Steam chat (experimental, off by default; [why](docs/security.md#in-app-steam-chat-is-experimental-and-off-by-default)).

**Wireless controller for Steam**
- Use the phone's on-screen controls or plug in **any Android-supported gamepad** (USB or Bluetooth), such as the GameSir G8.
- The PC sees a virtual **Xbox Series X|S controller**, mouse, trackpads and keyboard.
- **Gyro aiming**, a radial dead zone, and game **rumble** felt on the phone.
- **Gameplay mode**: a Steam Controller-style layout with a large STEAM button, keyboard, macro tiles and a live performance strip.
- Desktop tray icon with the pairing code and Player 1-4 slot assignment.

**Made to be yours**
- Encrypted transport (HTTPS plus AES-256-GCM packets) with pairing.
- Eleven game themes, and a [theme kit](docs/themes.md) for making your own.
- Map packs: [musely-map-packs](https://github.com/cwhite1337-crypto/musely-map-packs) for game developers and modders.

## Get started in three steps

1. **PC:** install the bridge from the [latest release](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/latest) (`./packaging/install-linux.sh`).
2. **Phone:** install `MuselyCompanion-Android-v0.2.6.apk` from the same page.
3. **Pair:** right-click the Musely tray icon on the PC and read **Pairing code**, then on the phone tap **FIND BRIDGE**, type the code and tap **PAIR**. Details: [Quickstart](docs/quickstart.md#3-pair-your-phone).

## Downloads

**App for your phone or handheld**

| I have | Download |
| --- | --- |
| Android phone or tablet (8.1+) | [MuselyCompanion-Android-v0.2.6.apk](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.6/MuselyCompanion-Android-v0.2.6.apk) |
| Steam Deck | [MuselyCompanion-SteamDeck-v0.2.6.tar.gz](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.6/MuselyCompanion-SteamDeck-v0.2.6.tar.gz) |
| iPhone or iPad | [iOS source (build in Xcode)](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.6/MuselyGamepad-iOS-source-v0.2.6.zip) |

**Bridge for the PC running Steam**

| My Steam PC runs | Download |
| --- | --- |
| Ubuntu, Debian, Fedora, Arch, CachyOS, SteamOS | [MuselyBridge-Linux-x86_64-v0.2.6.tar.gz](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.6/MuselyBridge-Linux-x86_64-v0.2.6.tar.gz) |
| Steam Deck with Decky Loader | [MuselyGamepad-Decky.zip](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.2.6/MuselyGamepad-Decky.zip) |
| Windows 10 / 11 | Paused until it can be tested on a real PC. |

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

## FAQ

**Can I use my phone as a Steam controller?** Yes. Pair the app with the bridge on your Steam PC and it creates a virtual Xbox Series X|S controller with gyro, trackpads and a Steam button.

**Does it work with Steam Link or Moonlight?** Musely is a separate companion that runs over your local Wi-Fi, so it can sit next to a Steam Link, Moonlight or Sunshine session.

**Does it need an account or the cloud?** No. Everything stays on your home network.

**Which controllers work?** Any gamepad Android supports, including the GameSir G8, plus the on-screen controls. See [Controllers](docs/controllers.md).

**Does it work on Windows or iPhone?** The Windows bridge is paused until tested, and iOS is source-only for now.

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
| GameSir G8 controller through the phone (buttons, sticks, gyro, trackpads) | Works; rumble plays on the phone |
| Windows bridge | Built and unit-tested with fakes; not yet tested on a real PC |
| Steam Deck companion, non-Ubuntu Linux installers | Not yet tested |
| iOS | Source only, unsigned |

## Known limitations

- Transport is encrypted and pinned, but there has been no independent security review. See [Security](docs/security.md).
- Rumble plays on the phone, not on the controller, and the Windows bridge still shows an Xbox 360 pad.
- The phone cannot read Steam's own FPS counter. FPS on the phone needs MangoHud; the FPS tile only toggles Steam's on-screen monitor on the PC.
- Instant Replay and clips rely on Steam's shortcuts (Ctrl+F11 for a clip, Ctrl+F10 for the performance monitor) and on Steam's background recording being on.
- Achievement dates come from the PC's clock, and only Steam's locally cached stats are shown.
- Most games do not use a second screen for menus or maps; Musely gives you notes, guides and macros instead.
- The Windows bridge does not inject gyro.
- The bridge can self-update on Linux only.

## Roadmap

- Independent security review.
- The full set of Steam settings inside the companion.
- Tested Windows and Steam Deck builds.
- Signed iOS build.
- More customization in Options.

## Docs

[Quickstart](docs/quickstart.md) · [Downloads](docs/downloads.md) · [Pairing](docs/pairing.md) · [Controllers](docs/controllers.md) · [Performance](docs/performance.md) · [Security](docs/security.md) · [Protocol](docs/protocol.md) · [Decky plugin](docs/decky-plugin.md)

## Contributing

Issues and pull requests are welcome. Run the tests with:

```bash
python3 -m unittest bridge.test_input_mapping bridge.test_daemon bridge.test_games \
  bridge.test_steam_profile bridge.test_virtual_gamepad bridge.test_telemetry_update \
  bridge.test_secure bridge.test_achievements bridge.test_overview_power
```

## Support

Musely is free and open source. If it is useful to you and you want to chip in, you can send a tip on Venmo: [@pecaroo22](https://venmo.com/u/pecaroo22). It is completely optional and nothing is locked behind it.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Icons are from [Lucide](https://lucide.dev) (ISC).
