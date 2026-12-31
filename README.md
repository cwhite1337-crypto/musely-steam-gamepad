<div align="center">
  <img src="assets/branding/musely-logo.png" alt="Musely Steam Gamepad logo" width="180">
  <h1>Musely Steam Gamepad</h1>
  <p><strong>Your game. Your second screen. More control.</strong></p>
  <p>
    A Wii U-style companion display and controller experience for Steam,
    Steam Deck, SteamOS, Ubuntu, Android, and iOS.
  </p>
  <p>
    <a href="#quick-test-on-linux">Test on Linux</a> ·
    <a href="#android-testing">Android</a> ·
    <a href="#ios-testing">iOS</a> ·
    <a href="docs/controllers.md">Controllers</a>
  </p>
</div>

<img src="assets/branding/musely-hero.png" alt="A living-room gaming setup with a large game display and a companion second screen showing a map, notes, and controls">

Musely Steam Gamepad is an open-source companion app for people who want a
dedicated screen beside their game. A phone, tablet, or Linux device can show
notes, maps, guides, timers, Steam actions, captured game windows, and
controller controls without covering the main game.

## Why Musely?

Steam is excellent at putting the game on the screen. Musely is for everything
you want beside it: a quest note, a map, a build planner, a captured popup, a
timer, a controller profile, or a quick Steam action. It is inspired by the
Wii U GamePad's second-screen design, but built for the open Steam ecosystem
and modern Linux gaming.

The project is designed around the **GameSir G8 Galileo**, **Backbone One**,
and similar portable controllers. Phone motion sensors provide gyro input when
the physical controller does not expose motion data to the operating system.

## What we are building

The goal is not to replace Steam. The goal is to add the second-screen
experience that made the Wii U GamePad useful:

- Per-game maps, notes, quests, build ideas, and puzzle references
- A persistent guide and browser panel
- A quick panel for Steam shortcuts, screenshots, clips, timers, and chat
- Controller profiles, macros, hotkeys, deadzones, and gyro mappings
- A phone or Linux display for actual secondary game windows
- A companion interface that works with Steam Deck and SteamOS living-room
  devices
- Offline-first data that can later synchronize across devices

When a game creates a real secondary desktop window, Musely can capture it and
display it on the companion screen. A map or inventory rendered inside the
game's main framebuffer requires a crop mode or game-specific integration and
cannot be separated automatically from every game.

## Use cases

### Steam Deck and SteamOS

Use the Deck or SteamOS computer as the game host and a phone or tablet as the
second screen. The same Linux bridge is intended to work with desktop Ubuntu,
Steam Deck, and SteamOS living-room hardware.

The optional Decky Loader integration is documented in
[`docs/decky-plugin.md`](docs/decky-plugin.md). It starts the bridge with
Steam/Decky and exposes pairing status through Quick Access.

### Ubuntu gaming PC

Run the bridge and game on Ubuntu while using the Linux test client, Android
phone, or iPhone as the companion display and controller.

### GameSir G8 Galileo

Connect the G8 to the phone. Buttons and analog sticks are forwarded to the
Linux bridge, while the phone's gyroscope supplies motion data when available.

### Backbone and other controllers

Backbone One, Razer Kishi, 8BitDo, Xbox, PlayStation, Nintendo Switch Pro,
Bluetooth, and USB controllers are supported through standard iOS and Android
controller APIs when the operating system exposes them. The controller
compatibility matrix is in [`docs/controllers.md`](docs/controllers.md).
Mapping compatibility details and the planned SDL integration are in
[`docs/controller-mappings.md`](docs/controller-mappings.md).

## Architecture

```text
┌────────────────────┐       local network       ┌─────────────────────────┐
│ Android / iOS /    │  controller + motion      │ Ubuntu or SteamOS bridge │
│ Linux companion    │ ────────────────────────> │ Steam/game integration   │
│ second screen      │ <──── captured window ─── │ PipeWire + Wayland       │
└────────────────────┘                           └─────────────────────────┘
```

- **Mobile clients:** Android and iOS input, gyro, notes, and second-screen
  UI.
- **Linux client:** local desktop test client for development before installing
  anything on a phone or Steam Deck.
- **Bridge:** low-latency UDP input receiver and Linux integration layer.
- **Capture service:** Wayland ScreenCast portal, PipeWire, and an MJPEG test
  stream for captured windows.
- **Steam Deck plugin:** optional Decky Loader Quick Access controls for
  starting the bridge, checking status, and pairing a companion device.
- **Windows host:** portable bridge executable for Steam on Windows.
- **Future integrations:** Linux `uinput`, Steam Input profiles, macros,
  performance data, screenshots, recording, and per-game automation.

## Current status

| Component | Status |
| --- | --- |
| UDP input protocol | Working |
| Ubuntu bridge receiver | Working test receiver |
| Linux GTK test client | Working locally |
| Wayland window capture | First working slice; manual window selection |
| Android client | Source scaffold with controller, gyro, and capture display |
| iOS client | SwiftUI source scaffold with controller, gyro, and UDP transport |
| Per-game capture profiles | Profile storage started |
| Decky Loader plugin | Quick Access bridge controls and pairing status |
| Windows bridge executable | Automated release build; host-only bridge |
| Steam virtual controller/uinput | Planned |
| Notes, profiles, macros, and Steam panels | Planned |

## Quick test on Linux

The Linux client is the fastest way to test the project on a development
computer.

### 1. Start the input bridge

```bash
python3 bridge/server.py
```

The bridge listens for JSON controller packets on UDP port `38127`.

Before connecting a client, enter the six-digit pairing code printed by the
bridge. The Linux client stores its device token locally after pairing.

### 2. Start the Linux client

In another terminal:

```bash
./linux-client/run.sh
```

Enter the bridge IP address. Use `127.0.0.1` when the bridge and client run on
the same computer.

Keyboard test controls:

| Keys | Input |
| --- | --- |
| `WASD` | Left stick |
| `IJKL` | Right stick |
| `Space` | A |
| `Shift` | B |
| `E` | X |
| `Q` | Y |
| `Enter` | Start |
| `Esc` | Select |

### 3. Test secondary-window capture

Install the Python image dependency if needed:

```bash
python3 -m pip install -r bridge/requirements.txt
```

Start the capture service with a Steam game identifier:

```bash
python3 bridge/capture_server.py --game-id steam:APP_ID
```

Approve and select the secondary window in the Wayland desktop picker. The
capture stream is exposed at:

```text
http://127.0.0.1:38128/capture.mjpg
```

When `ffmpeg` is available, the capture service also keeps a rolling
30-second buffer. Replay clients can use `/replay/status`,
`/replay/playback`, and `/replay/export?seconds=N` for playback and clip
export. Steam Game Recording has no supported consumer API, and its
configurable hotkey and disabled state make URI or keyboard automation
unreliable, so Musely uses its own host-side buffer instead.

The Linux client connects to this stream automatically when it connects to the
bridge.

## Android testing

The Android target is under `android/`. It is intended for the Nexus 6P and
other Android 8.0+ devices compatible with the GameSir G8 Galileo.

Open the `android/` directory in Android Studio, install the Android SDK and
JDK 17, then build and sideload the debug APK. Android uses an **APK**.

## iOS testing

The iOS source is under `ios/MuselyGamepad`. Building and installing it on an
iPhone requires Xcode on macOS and an Apple signing account. A free Apple
Account is sufficient for initial personal testing, subject to Apple's
development signing limits.

## Linux packaging

Linux uses **AppImage**, not APK. The packaging target is:

```bash
packaging/build-appimage.sh
```

The script creates an AppDir and uses `appimagetool` when it is installed.
The current test client also expects the GTK/Python runtime and GStreamer
capture dependencies to be available on the host.

## Release 0.1 pairing

Release 0.1 adds local-network discovery and pairing. The bridge exposes HTTP
pairing on port `38129`, controller packets on UDP `38127`, and window capture
on HTTP `38128`. When `zeroconf` is installed, clients can discover the bridge
as `_musely._tcp.local.` instead of requiring a manually entered IP address.

See [`docs/pairing.md`](docs/pairing.md) for the pairing API, device-token
flow, and security model.

## Release packages

Release tags use the `v0.1.0` format. GitHub Actions publishes the available
downloads automatically:

- **Android:** debug APK for sideloading on compatible Android devices
- **Linux:** x86_64 portable bundle with the bridge and GTK test client
- **Steam Deck:** Decky Loader plugin for Quick Access bridge hosting
- **Windows:** portable bridge executable for Windows Steam hosts
- **iOS:** source package for opening and signing with Xcode on macOS

The complete file-by-file deployment guide is in
[`docs/downloads.md`](docs/downloads.md).

The Linux AppImage target is also available locally through
`packaging/build-appimage.sh` when `appimagetool` is installed.

## Network and security

The release 0.1 protocol uses JSON over paired UDP on port `38127`, pairing and
discovery on HTTP port `38129`, and capture video on HTTP port `38128`. Keep
testing on a trusted local network. Encryption, device removal, and code
expiration are planned before exposing the bridge outside the local network.

Protocol details are documented in [`docs/protocol.md`](docs/protocol.md).
Secondary-window behavior is documented in
[`docs/secondary-display.md`](docs/secondary-display.md).
Sunshine and Moonlight coexistence is documented in
[`docs/remote-streaming.md`](docs/remote-streaming.md).

## Search terms

Steam second screen, Wii U GamePad for Steam, Steam Deck companion app,
SteamOS second screen, phone gamepad for PC, GameSir G8 Galileo Steam,
Backbone One Steam controller, Backbone gamepad, Razer Kishi Steam,
8BitDo Steam controller, Android Steam controller, iOS Steam controller, gyro
gamepad, Linux Steam controller, Ubuntu Steam companion, Steam overlay
companion, Wayland window capture, PipeWire game capture, Steam remote play
companion, Steam notes, Steam macros, Steam Input, and Steam living-room
gaming.
