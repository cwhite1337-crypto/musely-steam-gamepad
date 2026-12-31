"""Release checks and self-update for the bridge.

Updates only ever come from this project's GitHub releases over HTTPS. The
bundle is checked against the SHA256SUMS.txt published next to it. That guards
against corrupt or swapped downloads, but it is not a signature: whoever can
publish a release on the repository can publish an update.
"""

from __future__ import annotations

import hashlib
import json
import os
import subprocess
import sys
import tarfile
import tempfile
import urllib.request
from pathlib import Path
from typing import Any

REPO = "cwhite1337-crypto/musely-steam-gamepad"
RELEASES_URL = f"https://api.github.com/repos/{REPO}/releases?per_page=10"
DOWNLOAD_PREFIX = f"https://github.com/{REPO}/releases/download/"
CHECKSUMS_NAME = "SHA256SUMS.txt"
MAX_BUNDLE_BYTES = 100 * 1024 * 1024
HEADERS = {"Accept": "application/vnd.github+json", "User-Agent": "MuselyGamepad"}


class UpdateError(Exception):
    pass


def _version_tuple(value: str) -> tuple[int, ...]:
    cleaned = value.strip().lstrip("v").split("-")[0]
    try:
        return tuple(int(part) for part in cleaned.split("."))
    except ValueError:
        return (0,)


def pick_release(releases: list[dict[str, Any]]) -> dict[str, Any] | None:
    """Newest published release, pre-releases included while the project is 0.x."""
    published = [release for release in releases if not release.get("draft")]
    return max(published, key=lambda r: _version_tuple(str(r.get("tag_name", ""))), default=None)


def asset_urls(release: dict[str, Any]) -> dict[str, str]:
    return {asset["name"]: asset["browser_download_url"]
            for asset in release.get("assets", []) if "browser_download_url" in asset}


def check_latest(current: str, timeout: float = 5.0) -> dict[str, Any]:
    request = urllib.request.Request(RELEASES_URL, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        release = pick_release(json.loads(response.read()))
    if release is None:
        return {"current_version": current, "latest_version": current,
                "update_available": False, "release_url": None, "assets": {}, "notes": ""}
    latest = str(release.get("tag_name", "")).lstrip("v")
    return {
        "current_version": current,
        "latest_version": latest,
        "update_available": _version_tuple(latest) > _version_tuple(current),
        "release_url": release.get("html_url"),
        "prerelease": bool(release.get("prerelease")),
        "notes": str(release.get("body") or "")[:1500],
        "assets": asset_urls(release),
    }


def parse_checksums(text: str) -> dict[str, str]:
    sums = {}
    for line in text.splitlines():
        parts = line.split()
        if len(parts) == 2:
            sums[parts[1].lstrip("*")] = parts[0].lower()
    return sums


def _fetch(url: str, limit: int, timeout: float = 60.0) -> bytes:
    if not url.startswith(DOWNLOAD_PREFIX):
        raise UpdateError("refusing to download from outside the project's releases")
    request = urllib.request.Request(url, headers={"User-Agent": "MuselyGamepad"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise UpdateError("download is larger than expected")
    return data


def verify_bundle(data: bytes, name: str, checksums: str) -> None:
    expected = parse_checksums(checksums).get(name)
    if expected is None:
        raise UpdateError(f"{CHECKSUMS_NAME} has no entry for {name}")
    if hashlib.sha256(data).hexdigest() != expected:
        raise UpdateError("checksum mismatch; the download was not installed")


def extract_bundle(archive: Path, destination: Path) -> Path:
    with tarfile.open(archive) as tar:
        tar.extractall(destination, filter="data")
    roots = [entry for entry in destination.iterdir() if entry.is_dir()]
    if len(roots) != 1 or not (roots[0] / "packaging" / "install-linux.sh").exists():
        raise UpdateError("bundle does not contain the installer")
    return roots[0]


def apply_linux_update(info: dict[str, Any]) -> None:
    """Download, verify, then run the bundled installer in the background."""
    if not sys.platform.startswith("linux"):
        raise UpdateError("in-app install is Linux only; use the installer from the release page")
    version = info["latest_version"]
    name = f"MuselyBridge-Linux-x86_64-v{version}.tar.gz"
    assets = info.get("assets", {})
    if name not in assets or CHECKSUMS_NAME not in assets:
        raise UpdateError("release is missing the Linux bundle or its checksums")
    data = _fetch(assets[name], MAX_BUNDLE_BYTES)
    verify_bundle(data, name, _fetch(assets[CHECKSUMS_NAME], 64 * 1024).decode())
    workdir = Path(tempfile.mkdtemp(prefix="musely-update-"))
    archive = workdir / name
    archive.write_bytes(data)
    root = extract_bundle(archive, workdir)
    subprocess.Popen(
        ["bash", str(root / "packaging" / "install-linux.sh")],
        env={**os.environ, "MUSELY_SKIP_PACKAGES": "1", "MUSELY_UPDATE": "1"},
        stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        start_new_session=True)
