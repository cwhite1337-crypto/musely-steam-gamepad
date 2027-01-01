"""Per-game overview: session time, total playtime and recent news.

Playtime comes from Steam's local localconfig.vdf. Session time is the age of
the running game's launcher process. News is Valve's public ISteamNews feed
(no API key) and is cached so the phone polling does not hit the network.
"""

from __future__ import annotations

import json
import subprocess
import time
import urllib.request
from pathlib import Path
from typing import Any

import games
import steam_profile

NEWS_URL = ("https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/"
            "?appid={}&count=3&maxlength=1&format=json")
NEWS_TTL_SECONDS = 900
NEWS_TIMEOUT = 4.0
MAX_NEWS = 3

_news_cache: dict[str, tuple[float, list[dict[str, Any]]]] = {}
_config_cache: dict[str, Any] = {"path": None, "mtime": 0.0, "apps": {}}


def _localconfig_path() -> Path | None:
    user = steam_profile.active_user()
    if not user:
        return None
    return Path(user["root"]) / "userdata" / user["account_id"] / "config/localconfig.vdf"


def parse_apps(text: str) -> dict[str, dict[str, int]]:
    """Return {app_id: {"playtime": minutes, "last_played": unix}} from localconfig.vdf."""
    body = text
    for key in ("UserLocalConfigStore", "Software", "Valve", "Steam", "apps"):
        body = steam_profile._blocks(body).get(key, "")
        if not body:
            return {}
    apps = {}
    for app_id, block in steam_profile._blocks(body).items():
        if not app_id.isdigit():
            continue
        playtime = steam_profile._value(block, "Playtime")
        last = steam_profile._value(block, "LastPlayed")
        apps[app_id] = {"playtime": int(playtime) if playtime.isdigit() else 0,
                        "last_played": int(last) if last.isdigit() else 0}
    return apps


def _apps() -> dict[str, dict[str, int]]:
    path = _localconfig_path()
    if not path:
        return {}
    try:
        mtime = path.stat().st_mtime
        if _config_cache["path"] != path or _config_cache["mtime"] != mtime:
            _config_cache.update(path=path, mtime=mtime,
                                 apps=parse_apps(path.read_text(errors="replace")))
    except OSError:
        return {}
    return _config_cache["apps"]


def session_seconds(app_id: str) -> int | None:
    """Seconds since the game's launcher started, or None when it is not running."""
    try:
        output = subprocess.run(["ps", "-eo", "etimes=,args="], check=True,
                                capture_output=True, text=True, timeout=2).stdout
    except (OSError, subprocess.SubprocessError):
        return None
    ages = []
    for line in output.splitlines():
        match = games.GAME_PROCESS.search(line)
        if match and match.group(1) == app_id:
            seconds = line.split(None, 1)[0]
            if seconds.isdigit():
                ages.append(int(seconds))
    return max(ages) if ages else None


def parse_news(payload: dict[str, Any]) -> list[dict[str, Any]]:
    items = []
    for entry in payload.get("appnews", {}).get("newsitems", [])[:MAX_NEWS]:
        url = str(entry.get("url", ""))
        if not url.startswith("https://"):
            continue
        items.append({"title": str(entry.get("title", ""))[:140], "url": url,
                      "date": int(entry.get("date", 0) or 0),
                      "source": str(entry.get("feedlabel", ""))[:60]})
    return items


def news(app_id: str, now: float | None = None) -> list[dict[str, Any]]:
    now = time.time() if now is None else now
    cached = _news_cache.get(app_id)
    if cached and now - cached[0] < NEWS_TTL_SECONDS:
        return cached[1]
    try:
        with urllib.request.urlopen(NEWS_URL.format(app_id), timeout=NEWS_TIMEOUT) as reply:
            items = parse_news(json.load(reply))
    except (OSError, ValueError):
        items = cached[1] if cached else []
    _news_cache[app_id] = (now, items)
    return items


def overview(app_id: str) -> dict[str, Any] | None:
    if not app_id.isdigit():
        return None
    stats = _apps().get(app_id, {})
    session = session_seconds(app_id)
    # Steam only records playtime when the game closes, so never report less than the live session.
    playtime = max(stats.get("playtime", 0), (session or 0) // 60)
    return {
        "app_id": app_id,
        "session_seconds": session,
        "playtime_minutes": playtime,
        "last_played": stats.get("last_played", 0),
        "news": news(app_id),
    }
