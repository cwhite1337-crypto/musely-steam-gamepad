# Live map

Open **MAP** in gameplay mode to see where your character is, drawn on a map that fills in as you explore.

## How it works

- The bridge reads your character's position from the running game's memory (**read-only**; it never writes to the game or sends input). It does this only while the MAP screen is open on the phone.
- Every place you walk is recorded into a grid of 1 m cells. The phone draws that grid in the app's colours, with a live arrow and your trail.
- **No game art, files or maps are read, copied, stored or shared.** The map is built only from your own movement.
- The first time in a session the status reads *Move your character around*. Run around for a few seconds while the bridge finds the position, then it goes *live*. If the game restarts, it finds the position again by itself.

## Controls

Drag to pan, pinch or **+** / **-** to zoom, **CENTER** to follow you again, **ROTATE** to turn the map in 90° steps (to match your game's own map), **CLEAR** to erase the explored area for this game.

## Save, load and share

Explored areas are saved on the PC in `~/.local/share/musely-gamepad/maps/<app id>.json.gz` and come back next time.

A map pack is that same file. Copy it to another PC to move it, or use the API:

- `GET /api/map/pack?app_id=1462040` downloads a pack.
- `POST /api/map/pack` (raw pack body, up to 2 MB) merges a pack into the local map.

A pack holds only the game id and grid cells: no account, device or personal data. Packs are plain walked-path data; do not add game art to them.

## Requirements

- Linux bridge with `numpy` (installed by `bridge/requirements.txt`).
- The game must run on the same PC as the bridge. Supported now: FINAL FANTASY VII REMAKE (Steam app 1462040).

## Adding a game

Add an entry to `GAMES` in `bridge/gamemap.py`: the Steam app id, the process name, and plausible coordinate bounds in cm. The locator finds the position by following float triples that move with the player, so most Unreal Engine games need no other change. Games that store position differently may need a custom reader.
