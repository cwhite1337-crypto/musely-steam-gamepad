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
| HTTPS | 38131 | Encrypted API: pairing, games, friends, power, clips and updates |
| HTTP | 38129 | Plain `GET /api/info` only (name, version, ports); every other request gets `426` |
| HTTPS | 38128 | Captured-window MJPEG stream and instant replay (optional) |
| UDP | 38130 | Dependency-free LAN discovery broadcast |

When `zeroconf` is installed, the bridge advertises the mDNS service
`_musely._tcp.local.`. Clients can discover the bridge without manually
entering an IP address.
The Android client also broadcasts `MUSELY_DISCOVER` to `38130/udp`, so it can
find the bridge even when mDNS support is unavailable. The response includes
the bridge name and ports but never the pairing code; the user types the code
shown on the host.

The default Musely ports (`38127/udp`, `38128/tcp`, `38129/tcp`, and `38131/tcp`) are
independent of Sunshine/Moonlight's streaming ports, so both services can run
on the same host. See [`remote-streaming.md`](remote-streaming.md) for capture
selection and input-isolation guidance.

## Client flow

1. Discover `_musely._tcp.local.`, broadcast `MUSELY_DISCOVER`, or enter the
   bridge IP manually.
2. Request `GET /api/info`.
3. Show the user a six-digit code field. `GET /api/info` includes
   `pairing_code` only for requests from the bridge's own machine (the Decky
   plugin uses this to display it).
4. Send `POST /api/pair` with the code and device name.
5. Store the returned device token in protected local storage.
6. Include the token in every UDP packet and send it as
   `Authorization: Bearer <token>` on every other bridge request
   (`/api/session`, `/api/screenshot`, `/api/screenshot/latest`,
   `/api/games`, `/api/launch`, `/api/profile`, `/api/friends`, `/api/chat`,
   `/replay/*`, and `/capture.mjpg`). Requests without a paired token receive
   `401`.

Game, profile and friends endpoints:

- `GET /api/games` lists installed games with `running` and `icon_url`.
- `POST /api/launch` with `{"app_id": "<digits>"}` closes the running game and
  launches the chosen installed game.
- `GET /api/profile` returns the active Steam user's name and avatar.
- `GET /api/friends` returns friends from the local Steam config.
- `GET /api/chat/messages?steam_id=<id64>` returns recent messages with a
  friend, and `POST /api/chat/send` with `{"steam_id", "text"}` sends one.
  Both, and the `status`/`game`/`unread` fields on `/api/friends`, are
  **disabled unless the bridge runs with `--enable-chat`** (they return `403`
  `chat_disabled`) and use the
  Steam client's local debug port (`localhost:8080`, enabled by an empty
  `.cef-enable-remote-debugging` file in the Steam folder), so no Steam login is
  needed on the phone. They return `503` if the port is unavailable. Read the
  [security notes](security.md) before enabling.
- `POST /api/chat` with `{"steam_id": "<id64>"}` opens that friend's chat in
  the Steam client on the PC.

Example:

```json
{"device":"android","code":"123456"}
```

The response contains a token:

```json
{"token":"device-token","udp_port":38127}
```

Pairing attempts are limited to five failures per minute per address (then
`429`), and the code rotates after repeated failures from any source.
Tokens are stored as hashes by the bridge. Pairing data is kept in
`~/.config/musely-gamepad/paired-devices.json`.

## Security boundaries

Pairing is intended for a trusted home LAN. Local-only trust is granted to
loopback requests whose `Host` header is `127.0.0.1`, `localhost`, or `[::1]`,
which blocks DNS-rebinding from a web page, and the bridge sends no CORS
headers. The bridge does not
expose itself to the public internet. Future releases should add encrypted
transport, device removal, code expiration, and a confirmation prompt on the
bridge.

The bridge intentionally does not log individual controller or gyro packets.
Use `python3 bridge/server.py --verbose` only when a rate-limited packet count
is needed for diagnostics, especially while Sunshine is streaming.
