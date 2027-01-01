"""Screenshots taken with Steam (F12), read from the signed-in account's userdata folder."""
from __future__ import annotations

import re
from pathlib import Path

import steam_profile

IMAGE_RE = re.compile(r"^[\w .()-]+\.(jpg|jpeg|png)$", re.IGNORECASE)
APP_RE = re.compile(r"^\d+$")
LIMIT = 60


def screenshots_root() -> Path | None:
    user = steam_profile.active_user()
    if not user:
        return None
    path = Path(user["root"]) / "userdata" / user["account_id"] / "760" / "remote"
    return path if path.is_dir() else None


def list_screenshots(root: Path | None = None) -> list[dict]:
    """Newest first. The id is '<app_id>/<file name>'."""
    root = root or screenshots_root()
    if root is None:
        return []
    found = []
    for app in root.iterdir():
        folder = app / "screenshots"
        if not APP_RE.match(app.name) or not folder.is_dir():
            continue
        for image in folder.iterdir():
            if image.is_file() and IMAGE_RE.match(image.name):
                found.append({"id": f"{app.name}/{image.name}", "app_id": app.name,
                              "modified": int(image.stat().st_mtime), "bytes": image.stat().st_size})
    return sorted(found, key=lambda item: item["modified"], reverse=True)[:LIMIT]


def screenshot_path(shot_id: str, root: Path | None = None) -> Path | None:
    root = root or screenshots_root()
    app, _, name = shot_id.partition("/")
    if root is None or not APP_RE.match(app) or not IMAGE_RE.match(name):
        return None
    path = root / app / "screenshots" / name
    return path if path.is_file() else None
