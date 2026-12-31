# Input protocol

The initial transport is one JSON object per UDP datagram to port `38127`.
Packets are intentionally small and disposable: a newer input state replaces
an older one.

Every packet must include the device token returned by the HTTP pairing
endpoint in release 0.1:

```json
{"type":"hello","device":"iphone","token":"device-token","app_version":"0.1.0"}
```

## Hello

```json
{"type":"hello","device":"iphone","app_version":"0.1.0"}
```

## Button or control event

```json
{"type":"button","control":"a","value":1.0,"timestamp":1735160000.123}
```

`value` is normally `0` or `1`, but analog controls may use a value between
`-1` and `1`.

## Motion event

```json
{
  "type":"motion",
  "gyro":{"x":0.01,"y":-0.04,"z":0.12},
  "accel":{"x":0.0,"y":0.1,"z":0.98},
  "timestamp":1735160000.123
}
```

The values use the phone's device motion coordinate system. The bridge now
normalizes controller aliases, applies an initial analog deadzone, and fuses
gyro plus accelerometer data into a stable orientation. The fusion approach
is adapted independently from Cemu's MPL-2.0 motion-fusion implementation;
see [`../THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).

## Capture profile

Capture settings are owned by the Ubuntu bridge and associated with a Steam
game. The client can request the current capture state:

```json
{"type":"capture_state","game_id":"steam:123456","enabled":true}
```

The bridge reports a matching window:

```json
{
  "type":"capture_target",
  "game_id":"steam:123456",
  "window_id":"hypr:0x1234",
  "title":"Map",
  "state":"available"
}
```

## Gameplay mode packets

In Gameplay mode the phone forwards the attached controller and two trackpads to the host. The bridge exposes a virtual Xbox 360 gamepad and a virtual mouse through `/dev/uinput` (the host user needs read/write access to it).

```json
{"type":"reset"}
{"type":"pointer","dx":4.0,"dy":-2.5}
{"type":"scroll","steps":1}
{"type":"click","button":"left","value":1}
```

- `reset` releases every virtual button, axis and mouse button.
- `pointer` moves the mouse by a relative amount.
- `scroll` sends wheel steps (positive means the finger moved down, natural scrolling).
- `click` presses (`1`) or releases (`0`) `left` or `right`.

Gyro is streamed but not yet injected into the virtual devices.
