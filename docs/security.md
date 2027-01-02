# Security

Musely controls a computer from a phone. That is powerful, so this page says
plainly what it does, what protects it, and where it is weak. It is written for
people deciding whether to run it, and for anyone willing to review it.

**Status: v0.2.6 pre-release. It has not had an independent security review.**
If you have security experience, please read [the bridge code](../bridge) and
open an issue. That would help more than anything else right now.

## Threat model

Musely is built for a **trusted home network**: your own Wi-Fi, your own devices.

It is **not** designed to be exposed to the internet, used on public Wi-Fi, or
used on a network where you do not trust the other devices. Do not port-forward
any Musely port.

What we try to prevent:

- Another device on your network pairing without you reading the code on the host.
- Anyone without a paired token reading your screen, profile, games or
  screenshots, or sending input.
- The bridge doing anything you did not expect on the host.

What we do **not** protect against:

- An attacker who is already in the middle of the network at the exact moment you
  pair for the first time. The phone pins the bridge's certificate on first
  pairing (trust on first use), so pair on a network you trust. Later
  connections reject any other certificate.
- Malware already running as you on the host.
- A malicious or compromised GitHub release (see [Updates](#updates)).

## Encryption

- **API (TCP 38131):** HTTPS with TLS 1.2+ and a self-signed P-256 certificate
  the bridge creates on first run (`~/.config/musely-gamepad/tls/`, key mode
  0600). The phone pins the certificate's SHA-256 fingerprint when pairing and
  refuses any other. Port 38129 only answers `GET /api/info`; everything else,
  including pairing, gets `426` unless the request comes from the PC itself.
- **Input (UDP 38127):** every packet is AES-256-GCM encrypted and
  authenticated with a random per-device key handed out over the pinned TLS
  connection. The header carries a key id and a 64-bit counter; a sliding
  window rejects replays and the highest counter is saved every few seconds so
  a restart does not reopen it. Tampered, unknown-key and plaintext packets
  are dropped.
- **Older pairings** made before this existed were sent in the clear, so they
  are retired and each device pairs again.
- **Older clients** (Deck GTK client, Decky plugin, iOS source) do not speak
  this yet. `--allow-legacy-plaintext` re-enables unencrypted input and API
  access for them; anyone on your LAN can then read that traffic.
- Discovery (UDP 38130) and `/api/info` stay unencrypted and contain no secrets.

## How pairing works

1. The bridge generates a random six-digit code at start. It is printed to the
   bridge log and returned **only to requests from the host itself** (loopback,
   with a `Host` header check that rules out DNS rebinding). It is never returned
   to the network.
2. The phone sends the code to `POST /api/pair`. After repeated wrong guesses
   the code rotates, so it cannot be brute-forced.
3. On success the bridge issues a random token. The phone stores it, and sends
   it on every request. Paired devices are listed on the host and can be revoked.

Earlier releases (v0.1.8 and older) leaked the pairing code and allowed
unauthenticated screenshots. **Those releases are withdrawn. Do not use them.**

## Every network endpoint

Ports: TCP **38129** (HTTP API), UDP **38127** (input), UDP **38130**
(discovery). TCP **38128** (screen capture) is optional and off by default.

### Without a token

| Endpoint | What it does |
| --- | --- |
| `GET /api/info` (plain HTTP 38129 or HTTPS) | Bridge name, version, ports, feature flags. The pairing code is included **only for loopback requests**. |
| `POST /api/pair` | Exchanges a correct pairing code for a token. Rate limited, code rotates after repeated failures. |
| UDP 38130 discovery | Answers "who is a Musely bridge?" with its name and ports. |

### With a token

| Endpoint | What it does |
| --- | --- |
| `GET /api/devices` | Lists paired devices. |
| `GET /api/session` | The currently running Steam game. |
| `GET /api/profile` | The signed-in Steam user's name and avatar, from local Steam files. |
| `GET /api/friends` | Friends list from local Steam files. |
| `GET /api/games` | Installed games, from Steam's library files. |
| `GET /api/games/art` | Cached game art from Steam's local cache. The app id must be digits only. |
| `GET /api/performance` | CPU, GPU, memory, temperatures and FPS samples. |
| `GET /api/achievements` | A game's achievements, parsed from Steam's local stats files. The app id must be digits only. |
| `GET /api/clips`, `GET /api/clips/thumb`, `GET /api/clips/video` | Lists, thumbnails and streams clips saved by Steam on the host. The clip id is validated and confined to Steam's clip folder. |
| `GET /api/replay/status`, `GET /api/replay/clip` | Instant replay status and the most recent replay clip. |
| `GET /api/screenshot/latest` | The most recent screenshot the bridge took. |
| `POST /api/screenshot` | Takes a screenshot of the host screen. |
| `POST /api/launch` | Launches or switches to an installed Steam game by numeric app id, through Steam. |
| `POST /api/chat` | Opens a friend's chat window in Steam on the host. |
| `GET /api/overview` | Session time, playtime and recent news for a game. Playtime is read from local Steam files; news is fetched over https from Valve's public Steam news API. The app id must be digits only. |
| `GET /api/power`, `POST /api/power` | Reports the PC's MAC address (so the phone can send Wake-on-LAN) and accepts `sleep` or `reboot`. Only those two fixed actions are accepted, and the request is refused unless pairing is required. |
| `GET /api/update/check` | Asks GitHub whether a newer release exists. |
| `POST /api/update/apply` | Downloads and installs a newer bridge (Linux only, see below). |
| UDP 38127 input | Controller, mouse and keyboard packets. Every packet carries the token. |
| `GET /api/chat/messages`, `POST /api/chat/send` | **Disabled by default.** See below. |

Everything above that is not in the first table answers `401` without a valid
token. This is covered by tests (`AuthRequiredTests` in `bridge/test_daemon.py`).

### Screen capture (optional, port 38128)

`bridge/capture_server.py` streams a captured window and serves instant replay
clips. It checks the token before serving anything and uses the same TLS
certificate as the API. It is not started by the installers; you start it
deliberately.

## In-app Steam chat is experimental and off by default

Reading and sending Steam chat messages works by talking to the Steam client's
**CEF remote-debugging port**, which has **no authentication**. While that port
is open, any program on the host can run code inside your logged-in Steam
client. On top of that, chat text and tokens cross Wi-Fi as plain HTTP.

For those reasons chat is **off** unless you opt in with
`--enable-chat` (or `MUSELY_ENABLE_CHAT=1`). With it off, the bridge never
touches the debug port, and tapping a friend simply opens their chat on the
host through a normal `steam://` link. We do not recommend enabling chat on a
shared network.

## Updates

- The **Android app** checks GitHub for a newer release, downloads the APK over
  HTTPS, verifies its SHA-256 against `SHA256SUMS.txt`, and hands it to Android's
  installer. Android only accepts the update if it is signed with the **same key**
  as the installed app.
- The **Linux bridge** can update itself from the phone. It only downloads from
  this repository's release URLs, verifies the checksum, extracts with the tar
  `data` filter, and runs the bundled installer. A paired device is allowed to
  trigger this.
- **Windows** reports that an update is available; you run the new installer
  yourself.

The checksum protects against corruption and swapped files. **It is not a
signature.** Anyone who can publish a release in this repository can publish an
update. Protect the maintainer's GitHub account accordingly, and you can turn
off automatic checks in **Options**.

## Other things worth knowing

- Input is injected as a virtual Xbox controller, virtual mouse and virtual
  keyboard. A paired phone can do anything those can: type, click, press
  shortcuts. Only pair devices you own.
- On Linux the installer asks for `sudo` once, to grant your user access to
  `/dev/uinput` and to open firewall ports to your local subnet when `ufw` is
  active. Read `packaging/install-linux.sh` before running it.
- Steam profile, friends and game lists are read from the Steam files of the
  user who runs the bridge. Nothing is sent to us or to third parties. The only
  outside requests are to GitHub (updates) and Steam's public CDN (avatars and
  fallback game art).
- There is no telemetry, no account and no analytics.

## Reporting a problem

Please use GitHub's **private vulnerability reporting** (Security tab ->
"Report a vulnerability"). If that is unavailable, open an issue that says "security"
without publishing exploit details, and we will reach out.
