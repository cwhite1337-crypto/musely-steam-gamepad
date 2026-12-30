# Pairing and LAN discovery

Release 0.1 uses local-network discovery and a short-lived bridge pairing
code. Pairing is required before controller UDP packets are accepted.

## Bridge

Start the bridge:

```bash
python3 bridge/server.py
```

The bridge prints a six-digit pairing code and exposes:

| Service | Port | Purpose |
| --- | ---: | --- |
| UDP | 38127 | Paired controller and motion packets |
| HTTP | 38129 | Discovery, pairing, and bridge information |
| HTTP | 38128 | Captured-window MJPEG stream |
| UDP | 38130 | Dependency-free LAN discovery broadcast |

When `zeroconf` is installed, the bridge advertises the mDNS service
`_musely._tcp.local.`. Clients can discover the bridge without manually
entering an IP address.
The Android client also broadcasts `MUSELY_DISCOVER` to `38130/udp`, so it can
find the bridge even when mDNS support is unavailable. The response includes
the bridge address and current pairing code.

The default Musely ports (`38127/udp`, `38128/tcp`, and `38129/tcp`) are
independent of Sunshine/Moonlight's streaming ports, so both services can run
on the same host. See [`remote-streaming.md`](remote-streaming.md) for capture
selection and input-isolation guidance.

## Client flow

1. Discover `_musely._tcp.local.`, broadcast `MUSELY_DISCOVER`, or enter the
   bridge IP manually.
2. Request `GET /api/info`.
3. Show the user a six-digit code field.
4. Send `POST /api/pair` with the code and device name.
5. Store the returned device token in protected local storage.
6. Include the token in every UDP packet.

Example:

```json
{"device":"android","code":"123456"}
```

The response contains a token:

```json
{"token":"device-token","udp_port":38127}
```

Tokens are stored as hashes by the bridge. Pairing data is kept in
`~/.config/musely-gamepad/paired-devices.json`.

## Security boundaries

Pairing is intended for a trusted home LAN in release 0.1. The bridge does not
expose itself to the public internet. Future releases should add encrypted
transport, device removal, code expiration, and a confirmation prompt on the
bridge.

The bridge intentionally does not log individual controller or gyro packets.
Use `python3 bridge/server.py --verbose` only when a rate-limited packet count
is needed for diagnostics, especially while Sunshine is streaming.
