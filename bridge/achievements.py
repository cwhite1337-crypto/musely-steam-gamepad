"""Per-game achievement progress read from Steam's local stats cache.

Steam keeps two binary KeyValues files per game in appcache/stats/:
UserGameStatsSchema_<app>.bin (names, descriptions, hidden flags) and
UserGameStats_<account>_<app>.bin (a bitmask of unlocked achievements plus
unlock times). Reading them needs no Web API key and never leaves the PC.
"""

from __future__ import annotations

import struct
from pathlib import Path

import steam_profile

MAX_ACHIEVEMENTS = 2000


def parse_kv(data: bytes) -> dict:
    """Parse Steam's binary KeyValues format (types 0, 1, 2, 3, 7, 8)."""
    position = 0

    def cstring() -> str:
        nonlocal position
        end = data.index(b"\0", position)
        text = data[position:end].decode("utf-8", "replace")
        position = end + 1
        return text

    def block(depth: int) -> dict:
        nonlocal position
        if depth > 16:
            raise ValueError("nesting too deep")
        result: dict = {}
        while position < len(data):
            kind = data[position]
            position += 1
            if kind == 8:
                return result
            key = cstring()
            if kind == 0:
                result[key] = block(depth + 1)
            elif kind == 1:
                result[key] = cstring()
            elif kind in (2, 3):
                result[key] = struct.unpack_from("<i" if kind == 2 else "<f", data, position)[0]
                position += 4
            elif kind == 7:
                result[key] = struct.unpack_from("<Q", data, position)[0]
                position += 8
            else:
                raise ValueError(f"unsupported type {kind}")
        return result

    return block(0)


def stats_dir() -> Path | None:
    user = steam_profile.active_user()
    if not user:
        return None
    path = Path(user["root"]) / "appcache" / "stats"
    return path if path.is_dir() else None


def _english(node: object) -> str:
    if isinstance(node, dict):
        return str(node.get("english") or node.get("token") or "")
    return str(node or "")


def read_achievements(app_id: str, directory: Path | None = None,
                      account_id: str | None = None) -> dict | None:
    """Achievements for one app, or None when Steam has no schema for it."""
    if not app_id.isdigit():
        return None
    if directory is None:
        directory = stats_dir()
        user = steam_profile.active_user()
        account_id = user["account_id"] if user else None
    if directory is None or not account_id:
        return None
    try:
        schema = parse_kv((directory / f"UserGameStatsSchema_{app_id}.bin").read_bytes())
    except (OSError, ValueError, struct.error):
        return None
    try:
        user_stats = parse_kv((directory / f"UserGameStats_{account_id}_{app_id}.bin").read_bytes())
    except (OSError, ValueError, struct.error):
        user_stats = {}

    stats = schema.get(app_id, {}).get("stats", {})
    cache = user_stats.get("cache", {})
    items = []
    for stat_id, stat in stats.items():
        bits = stat.get("bits") if isinstance(stat, dict) else None
        if not isinstance(bits, dict):
            continue
        entry = cache.get(stat_id, {}) if isinstance(cache.get(stat_id), dict) else {}
        mask = entry.get("data", 0) & 0xFFFFFFFF
        times = entry.get("AchievementTimes", {})
        for bit, info in bits.items():
            if not bit.isdigit() or not isinstance(info, dict):
                continue
            number = int(bit)
            display = info.get("display", {})
            unlocked = bool(mask >> number & 1) if number < 32 else False
            items.append({
                "id": info.get("name", ""),
                "name": _english(display.get("name")) or info.get("name", ""),
                "desc": _english(display.get("desc")),
                "hidden": bool(display.get("hidden", 0)),
                "unlocked": unlocked,
                "time": int(times.get(bit, 0)) if unlocked else 0,
            })
            if len(items) >= MAX_ACHIEVEMENTS:
                break
    if not items:
        return None
    for item in items:
        # Hidden achievements keep their description secret until earned.
        if item["hidden"] and not item["unlocked"]:
            item["desc"] = ""
    items.sort(key=lambda item: (not item["unlocked"], -item["time"], item["name"].lower()))
    unlocked = sum(1 for item in items if item["unlocked"])
    return {"app_id": app_id, "unlocked": unlocked, "total": len(items), "items": items}


def games_with_achievements() -> list[str]:
    """App ids that have an achievement schema in the local cache."""
    directory = stats_dir()
    if directory is None:
        return []
    ids = []
    for path in directory.glob("UserGameStatsSchema_*.bin"):
        app_id = path.stem.rsplit("_", 1)[-1]
        if app_id.isdigit():
            ids.append(app_id)
    return ids
