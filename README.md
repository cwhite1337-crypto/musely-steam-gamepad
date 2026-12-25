# Musely Steam Gamepad

An iOS companion controller and second-screen app for Steam games running on
Ubuntu.

## Current direction

- iPhone app: SwiftUI, Game Controller framework, and Core Motion.
- Ubuntu bridge: receives low-latency controller and motion packets over the
  local network.
- Future bridge integrations: Linux `uinput`, keyboard shortcuts, macros,
  per-game profiles, notes, timers, and Steam actions.

The G8 Galileo supplies the physical buttons and sticks. The iPhone's motion
sensors are the initial gyro source because the controller may not expose its
own motion profile to iOS.

## Development

The Ubuntu bridge can be run now:

```bash
python3 bridge/server.py
```

The iOS source is under `ios/MuselyGamepad`. It requires Xcode on macOS to
create, sign, and install the app on an iPhone.

## Network

The first protocol uses UDP on port `38127`. The phone and Ubuntu machine must
be on the same trusted local network. Packets are JSON objects documented in
`docs/protocol.md`.
