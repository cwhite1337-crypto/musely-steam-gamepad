"""Safe read-only GitHub release checks for host integrations."""

from __future__ import annotations

import json
import urllib.request
from typing import Any


RELEASES_URL = (
    "https://api.github.com/repos/cwhite1337-crypto/"
    "musely-steam-gamepad/releases/latest"
)


def _version_tuple(value: str) -> tuple[int, ...]:
    cleaned = value.strip().lstrip("v")
    try:
        return tuple(int(part) for part in cleaned.split("."))
    except ValueError:
        return (0,)


def check_latest(current: str, timeout: float = 3.0) -> dict[str, Any]:
    request = urllib.request.Request(
        RELEASES_URL,
        headers={"Accept": "application/vnd.github+json", "User-Agent": "MuselyGamepad"},
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        release = json.loads(response.read())
    latest = str(release.get("tag_name", "")).lstrip("v")
    return {
        "current_version": current,
        "latest_version": latest,
        "update_available": _version_tuple(latest) > _version_tuple(current),
        "release_url": release.get("html_url"),
    }
