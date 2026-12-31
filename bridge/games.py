"""Steam library discovery and game switching for the Musely bridge."""

from __future__ import annotations

import os
import re
import shutil
import signal
import subprocess
import threading
import time
from pathlib import Path

def steam_root_candidates() -> tuple[Path, ...]:
    """Every place a Steam client may live for the user running the bridge."""
    home = Path.home()
    roots = [
        home / ".steam/steam",
        home / ".local/share/Steam",
        home / ".var/app/com.valvesoftware.Steam/.local/share/Steam",
    ]
    for variable in ("PROGRAMFILES(X86)", "PROGRAMFILES", "LOCALAPPDATA"):
        base = os.environ.get(variable)
        if base:
            roots.append(Path(base) / "Steam")
    override = os.environ.get("MUSELY_STEAM_DIR")
    if override:
        roots.insert(0, Path(override))
    return tuple(roots)


DEFAULT_STEAMAPPS = tuple(root / "steamapps" for root in steam_root_candidates())
ART_PREFERENCE = ("header.jpg", "library_header.jpg", "library_hero.jpg", "library_600x900.jpg")
STATE_FULLY_INSTALLED = 4
NON_GAME_PREFIXES = (
    "proton",
    "steam linux runtime",
    "steamworks common redistributables",
    "steam controller configs",
)
GAME_PROCESS = re.compile(r"reaper\s+SteamLaunch\s+AppId=(\d+)")
switch_lock = threading.Lock()


def steamapps_dirs(defaults: tuple[Path, ...] = DEFAULT_STEAMAPPS) -> list[Path]:
    """Return every existing steamapps directory, including extra libraries."""
    directories: list[Path] = []
    seen: set[Path] = set()
    queue = list(defaults)
    while queue:
        path = queue.pop(0)
        try:
            resolved = path.resolve()
        except OSError:
            continue
        if resolved in seen or not path.is_dir():
            continue
        seen.add(resolved)
        directories.append(path)
        try:
            library_text = (path / "libraryfolders.vdf").read_text(errors="replace")
        except OSError:
            continue
        queue.extend(
            Path(library) / "steamapps"
            for library in re.findall(r'"path"\s+"([^"]+)"', library_text)
        )
    return directories


def _field(contents: str, key: str) -> str:
    match = re.search(rf'"{key}"\s+"([^"]*)"', contents, re.IGNORECASE)
    return match.group(1) if match else ""


def installed_games(directories: list[Path] | None = None) -> list[dict[str, str]]:
    """List fully installed Steam games, sorted by name, without tools and runtimes."""
    games: dict[str, str] = {}
    for steamapps in steamapps_dirs() if directories is None else directories:
        for manifest in steamapps.glob("appmanifest_*.acf"):
            try:
                contents = manifest.read_text(errors="replace")
            except OSError:
                continue
            app_id = _field(contents, "appid")
            name = _field(contents, "name") or _field(contents, "installdir")
            flags = _field(contents, "StateFlags")
            if not app_id.isdigit() or not name:
                continue
            if flags.isdigit() and not int(flags) & STATE_FULLY_INSTALLED:
                continue
            if name.lower().startswith(NON_GAME_PREFIXES):
                continue
            games[app_id] = name
    return [
        {"app_id": app_id, "name": name}
        for app_id, name in sorted(games.items(), key=lambda item: item[1].casefold())
    ]


def _process_table() -> list[tuple[int, int, str]]:
    output = subprocess.run(
        ["ps", "-eo", "pid=,ppid=,args="],
        check=True, capture_output=True, text=True, timeout=3,
    ).stdout
    table = []
    for line in output.splitlines():
        parts = line.split(None, 2)
        if len(parts) == 3 and parts[0].isdigit() and parts[1].isdigit():
            table.append((int(parts[0]), int(parts[1]), parts[2]))
    return table


def running_app_ids(table: list[tuple[int, int, str]] | None = None) -> list[str]:
    """App IDs of games Steam has launched, based on their reaper processes."""
    try:
        table = _process_table() if table is None else table
    except (OSError, subprocess.SubprocessError):
        return []
    found: list[str] = []
    for _pid, _ppid, args in table:
        match = GAME_PROCESS.search(args)
        if match and match.group(1) not in found:
            found.append(match.group(1))
    return found


def _tree(root_pids: list[int], table: list[tuple[int, int, str]]) -> list[int]:
    children: dict[int, list[int]] = {}
    for pid, ppid, _args in table:
        children.setdefault(ppid, []).append(pid)
    ordered: list[int] = []
    stack = list(root_pids)
    while stack:
        pid = stack.pop()
        if pid not in ordered:
            ordered.append(pid)
            stack.extend(children.get(pid, []))
    return ordered


def _signal_all(pids: list[int], sig: int) -> None:
    for pid in pids:
        try:
            os.kill(pid, sig)
        except (ProcessLookupError, PermissionError):
            continue


def stop_game(app_id: str, timeout: float = 10.0) -> bool:
    """Close a running game, escalating from SIGTERM to SIGKILL. True if it exited."""
    def find() -> tuple[list[tuple[int, int, str]], list[int]]:
        table = _process_table()
        roots = [
            pid for pid, _ppid, args in table
            if (m := GAME_PROCESS.search(args)) and m.group(1) == app_id
        ]
        return table, roots

    try:
        _table, roots = find()
        if not roots:
            return True
        _signal_all(roots, signal.SIGTERM)
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            time.sleep(0.5)
            _table, roots = find()
            if not roots:
                return True
        table, roots = find()
        if not roots:
            return True
        _signal_all(_tree(roots, table), signal.SIGKILL)
        time.sleep(1.5)
        return not find()[1]
    except (OSError, subprocess.SubprocessError):
        return False


def icon_url(app_id: str) -> str:
    return f"https://cdn.cloudflare.steamstatic.com/steam/apps/{app_id}/capsule_231x87.jpg"


def local_art(app_id: str, steamapps_dirs: tuple[Path, ...] | None = None) -> Path | None:
    """Return Steam's cached header art for an app, if the client has downloaded it."""
    if not app_id.isdigit():
        return None
    for steamapps in steamapps_dirs or DEFAULT_STEAMAPPS:
        folder = steamapps.parent / "appcache" / "librarycache" / app_id
        if not folder.is_dir():
            continue
        # Steam keeps art either in the folder itself or in hashed subfolders;
        # loose <sha1>.jpg files are tiny app icons, so they are never used.
        for name in ART_PREFERENCE:
            for match in sorted(folder.rglob(name)):
                if match.is_file():
                    return match
    return None


def steam_command_for(uri: str) -> list[str]:
    steam = shutil.which("steam")
    return [steam, uri] if steam else ["xdg-open", uri]


def steam_command(app_id: str) -> list[str]:
    return steam_command_for(f"steam://rungameid/{app_id}")


def switch_game(app_id: str) -> dict[str, object]:
    """Close whatever game is running, then ask Steam to launch app_id."""
    games = {game["app_id"]: game["name"] for game in installed_games()}
    if app_id not in games:
        return {"ok": False, "error": "unknown_game"}
    with switch_lock:
        running = running_app_ids()
        if app_id in running:
            return {"ok": True, "status": "already_running", "name": games[app_id]}
        for other in running:
            if not stop_game(other):
                return {"ok": False, "error": "could_not_close_running_game"}
        try:
            subprocess.Popen(
                steam_command(app_id),
                stdin=subprocess.DEVNULL,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                start_new_session=True,
            )
        except OSError as error:
            return {"ok": False, "error": "launch_failed", "detail": str(error)}
    return {
        "ok": True,
        "status": "launching",
        "name": games[app_id],
        "closed": running,
    }
