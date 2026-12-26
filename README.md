# Musely Steam Gamepad

An iOS companion controller and second-screen app for Steam games running on
Ubuntu.

## Current direction

- iPhone app: SwiftUI, Game Controller framework, and Core Motion.
- Android app: Java, Android gamepad input, and device motion sensors.
- Linux test client: GTK desktop client for local input and capture testing.
- Ubuntu bridge: receives low-latency controller and motion packets over the
  local network.
- Future bridge integrations: Linux `uinput`, keyboard shortcuts, macros,
  per-game profiles, notes, timers, Steam actions, and Wayland window capture.

The G8 Galileo supplies the physical buttons and sticks. The iPhone's motion
sensors are the initial gyro source because the controller may not expose its
own motion profile to iOS.

The secondary display will first capture actual desktop windows per game using
the Wayland ScreenCast portal and PipeWire. Game-rendered maps or inventories
will require a later region-capture mode or game-specific integration.

## Development

The Ubuntu bridge can be run now:

```bash
python3 bridge/server.py
```

The Android source is under `android/app`. It can be built and sideloaded to
the Nexus 6P once Android SDK and JDK 17 are installed. The iOS source is
under `ios/MuselyGamepad`; it requires Xcode on macOS to create, sign, and
install the app on an iPhone.

The Linux test client is under `linux-client`. Run it with:

```bash
./linux-client/run.sh
```

Linux distribution uses **AppImage**, not APK. Build it with
`packaging/build-appimage.sh` after installing `appimagetool` and the GTK
runtime dependencies.

## Network

The first protocol uses UDP on port `38127`. The phone and Ubuntu machine must
be on the same trusted local network. Packets are JSON objects documented in
`docs/protocol.md`.
