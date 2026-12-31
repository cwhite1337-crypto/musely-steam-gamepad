"""Active Steam user, friends list and chat launching from the local Steam install."""

from __future__ import annotations

import re
import subprocess
from pathlib import Path

import games

STEAM_ID_BASE = 76561197960265728
AVATAR_URL = "https://avatars.steamstatic.com/{}_full.jpg"
DEFAULT_AVATAR = "fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb"
STEAM_ROOTS = games.steam_root_candidates()


def _blocks(text: str) -> dict[str, str]:
    """Maps each top-level quoted key in a VDF body to its brace-delimited body."""
    result: dict[str, str] = {}
    for match in re.finditer(r'"([^"]+)"\s*\{', text):
        depth, index = 1, match.end()
        while index < len(text) and depth:
            depth += {"{": 1, "}": -1}.get(text[index], 0)
            index += 1
        result.setdefault(match.group(1), text[match.end():index - 1])
    return result


def _value(body: str, key: str) -> str:
    match = re.search(r'"%s"\s+"([^"]*)"' % re.escape(key), body)
    return match.group(1) if match else ""


def steam_roots() -> list[Path]:
    roots = [root for root in STEAM_ROOTS if (root / "config/loginusers.vdf").is_file()]
    for steamapps in games.steamapps_dirs():
        if (steamapps.parent / "config/loginusers.vdf").is_file() and steamapps.parent not in roots:
            roots.append(steamapps.parent)
    return roots


def active_user(root: Path | None = None) -> dict | None:
    for candidate in [root] if root else steam_roots():
        try:
            text = (candidate / "config/loginusers.vdf").read_text(errors="replace")
        except OSError:
            continue
        users = _blocks(_blocks(text).get("users", text))
        best = None
        for steam_id, body in users.items():
            if not steam_id.isdigit():
                continue
            # Steam flags the signed-in account with MostRecent; timestamp is the fallback.
            rank = (_value(body, "MostRecent") == "1", int(_value(body, "Timestamp") or _value(body, "timestamp") or 0))
            if best is None or rank > best[0]:
                best = (rank, steam_id, body)
        if best:
            steam_id = best[1]
            return {
                "steam_id": steam_id,
                "account_id": str(int(steam_id) - STEAM_ID_BASE),
                "name": _value(best[2], "PersonaName") or _value(best[2], "AccountName"),
                "root": str(candidate),
            }
    return None


def _friend_entries(user: dict) -> dict[str, tuple[str, str]]:
    path = Path(user["root"]) / "userdata" / user["account_id"] / "config/localconfig.vdf"
    try:
        text = path.read_text(errors="replace")
    except OSError:
        return {}
    entries = {}
    for account_id, body in _blocks(_blocks(text).get("friends", "")).items():
        if account_id.isdigit():
            entries[account_id] = (_value(body, "name"), _value(body, "avatar"))
    return entries


def _person(account_id: str, name: str, avatar: str) -> dict:
    return {
        "steam_id": str(int(account_id) + STEAM_ID_BASE),
        "name": name,
        "avatar_url": AVATAR_URL.format(avatar or DEFAULT_AVATAR),
    }


def profile() -> dict | None:
    user = active_user()
    if not user:
        return None
    name, avatar = _friend_entries(user).get(user["account_id"], (user["name"], ""))
    return _person(user["account_id"], user["name"] or name, avatar)


def friends() -> list[dict]:
    user = active_user()
    if not user:
        return []
    people = [
        _person(account_id, name, avatar)
        for account_id, (name, avatar) in _friend_entries(user).items()
        if name and account_id != user["account_id"]
    ]
    return sorted(people, key=lambda person: person["name"].lower())


def open_chat(steam_id: str) -> dict:
    if not steam_id.isdigit() or steam_id not in {person["steam_id"] for person in friends()}:
        return {"ok": False, "error": "unknown_friend"}
    command = games.steam_command_for(f"steam://friends/message/{steam_id}")
    subprocess.Popen(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                     start_new_session=True)
    return {"ok": True}
