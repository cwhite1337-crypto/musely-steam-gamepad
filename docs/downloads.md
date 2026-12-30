# Downloads and deployment

The current release is [`v0.1.7`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/tag/v0.1.7).
The release page contains one download for each supported target.

## Choose a download

| File | Use it on | What it contains |
| --- | --- | --- |
| [`MuselyGamepad-Linux-x86_64-v0.1.7.tar.gz`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.1.7/MuselyGamepad-Linux-x86_64-v0.1.7.tar.gz) | Ubuntu, SteamOS, Steam Deck desktop mode, x86_64 Linux | Bridge, GTK test client, capture service, protocol docs |
| [`MuselyGamepad-Decky.zip`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.1.7/MuselyGamepad-Decky.zip) | Steam Deck or SteamOS with Decky Loader | Quick Access plugin that starts the bridge with Steam |
| [`app-debug.apk`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.1.7/app-debug.apk) | Android 8.0+ phones and tablets | Android controller, gyro, pairing, and capture client |
| [`MuselyGamepad-iOS-source-v0.1.7.zip`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.1.7/MuselyGamepad-iOS-source-v0.1.7.zip) | macOS with Xcode | Unsigned iOS source for local device installation |
| [`MuselyBridge-Windows-x86_64-v0.1.7.exe`](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/v0.1.7/MuselyBridge-Windows-x86_64-v0.1.7.exe) | Windows Steam host | Host-only bridge executable |

## Ubuntu or SteamOS host

Download the Linux bundle on the computer running Steam:

```bash
tar -xzf MuselyGamepad-Linux-x86_64-v0.1.7.tar.gz
cd MuselyGamepad-Linux-x86_64
python3 bridge/server.py
```

The bridge prints a six-digit pairing code. Keep this terminal running while
using a phone or Linux client. Pairing uses HTTP `38129`, controller and gyro
packets use UDP `38127`, and the optional captured-window stream uses HTTP
`38128`.

To test from the same computer, open another terminal and run:

```bash
./linux-client/run.sh
```

The host needs Python 3, GTK 3/PyGObject, and the capture dependencies listed
in `bridge/requirements.txt`. The Linux bundle is portable source/runtime
packaging, not a fully self-contained binary.

If Ubuntu UFW is enabled, allow Musely on the trusted LAN:

```bash
sudo ufw allow from 192.168.10.0/24 to any port 38127 proto udp
sudo ufw allow from 192.168.10.0/24 to any port 38128 proto tcp
sudo ufw allow from 192.168.10.0/24 to any port 38129 proto tcp
sudo ufw allow from 192.168.10.0/24 to any port 38130 proto udp
```

On Wayland, install `wtype` for the Steam Menu and Screenshot quick actions:

```bash
sudo apt update
sudo apt install wtype
```

`xdotool` is also supported for X11 sessions, but it does not reliably inject
keys into a Wayland Steam session.

## Windows Steam host

Download `MuselyBridge-Windows-x86_64-v0.1.7.exe` on the Windows computer
running Steam and start it:

```powershell
.\MuselyBridge-Windows-x86_64-v0.1.7.exe
```

For Steam-session startup, create a shortcut in `shell:startup` or a Windows
Task Scheduler task triggered at user logon. This executable hosts controller
and gyro packets but does not yet provide Wayland/PipeWire secondary-window
capture.

## Steam Deck Quick Access

1. Install [Decky Loader](https://github.com/SteamDeckHomebrew/decky-loader).
2. Download `MuselyGamepad-Decky.zip`.
3. Install the ZIP through Decky Loader's manual plugin installation flow.
4. Restart Deck or reload Decky.
5. Open Steam's Quick Access menu and select **Musely Gamepad**.

The plugin starts the Musely bridge when Decky loads with Steam, displays the
pairing code, and stops only the bridge process it owns when unloaded. It does
not install a systemd service and does not replace Sunshine or Moonlight.

The plugin checks GitHub for newer Musely releases from Quick Access. Once
published to a Decky plugin repository, Decky Loader can manage plugin
updates. Steam itself has no supported cross-platform plugin API, so Musely
does not modify Steam files or silently replace binaries.

## Android phone or tablet

1. Download `app-debug.apk`.
2. Allow installation from the file manager or browser used to download it.
3. Install the APK.
4. Start the Musely bridge on Ubuntu/SteamOS.
5. Enter the host IP and six-digit pairing code in the Android app.
6. Pair, then connect the GameSir G8, Backbone, or another supported
   controller.

The Android client sends controller input and phone motion over the LAN. The
phone and host should be on the same trusted network.

## iPhone or iPad

The iOS download is source code, not a signed application. Installation
requires a Mac with Xcode:

1. Download and unzip the iOS source package.
2. Create or open an Xcode iOS SwiftUI application.
3. Add the files under `ios/MuselyGamepad/` to the Xcode target.
4. Add the local-network usage permission required for bridge pairing.
5. Select an iPhone, sign with an Apple Account, and run the app.
6. Pair with the bridge using its LAN address and six-digit code.

A paid Apple Developer account is required for longer-lived or
redistributable signing; a free Apple Account is suitable for personal
development testing with Apple's limits.

## Capture the secondary game window

On the Ubuntu/SteamOS host, after starting the bridge:

```bash
python3 bridge/capture_server.py --game-id steam:APP_ID
```

Approve the desktop ScreenCast prompt and select only the intended secondary
window. Do not select the Moonlight window, Sunshine desktop stream, or main
game window unless that is intentional. The companion client connects to the
capture stream automatically.

## Network and streaming safety

Musely uses `38127/udp`, `38128/tcp`, and `38129/tcp`, separate from Sunshine's
standard streaming/control ports. Musely does not intercept Moonlight input or
modify the Sunshine video stream. See
[`remote-streaming.md`](remote-streaming.md) for the coexistence guidance.
