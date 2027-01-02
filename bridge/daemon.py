#!/usr/bin/env python3
"""Musely bridge with LAN discovery and pairing."""

from __future__ import annotations

import argparse
import asyncio
import hashlib
import http.server
import json
import os
import re
import secrets
import shutil
import signal
import socket
import ssl
import socketserver
import subprocess
import sys
import threading
import time
from collections import defaultdict, deque
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Callable
from urllib.parse import parse_qs, quote, urlparse

import auth
import games
import gamemap
import mapshot
import achievements
import overview
import power
import replay
import shots
import secure
import steam_chat
import steam_profile
import telemetry
import update_checker
from input_mapping import ControllerState, Vector3
from virtual_gamepad import (
    VirtualGamepad, VirtualKeyboard, VirtualMouse, create_gamepad, create_virtual_devices,
)

try:
    from zeroconf import ServiceInfo, Zeroconf
except ImportError:  # pragma: no cover - optional during development
    ServiceInfo = None
    Zeroconf = None


SERVICE_TYPE = "_musely._tcp.local."
DISCOVERY_PORT = 38130
DISCOVERY_REQUEST = b"MUSELY_DISCOVER"
VERSION_FILE = Path(__file__).resolve().parent.parent / "VERSION"
APP_VERSION = VERSION_FILE.read_text().strip() if VERSION_FILE.exists() else "0.2.0"
SCREENSHOT_FILE = Path.home() / ".cache/musely/latest-screenshot.png"


class PairingRateLimited(Exception):
    """Raised when a source has made too many failed pairing attempts."""


class PairingStore:
    MAX_FAILURES = 5
    FAILURE_WINDOW = 60.0
    ROTATE_AFTER_FAILURES = 20
    MAX_PLAYERS = 4

    def __init__(self) -> None:
        self.code = self._new_code()
        stored = auth.load_tokens()
        # Tokens issued before encrypted transport were sent in the clear, so they are retired.
        self._tokens = {key: entry for key, entry in stored.items()
                        if entry.get("udp_key") and entry.get("key_id")}
        if len(self._tokens) != len(stored):
            auth.save_tokens(self._tokens)
            print("Retired pairings made before encryption; devices must pair again.")
        self.ciphers = secure.load_cipher_table(self._tokens)
        self._lock = threading.Lock()
        self._failures: dict[str, deque[float]] = defaultdict(deque)
        self._total_failures = 0

    @staticmethod
    def _new_code() -> str:
        return f"{secrets.randbelow(1_000_000):06d}"

    def verify(self, token: str | None) -> bool:
        if not token:
            return False
        with self._lock:
            return auth.hash_token(token) in self._tokens

    def pair(self, code: str, device: str, source: str = "unknown") -> str | None:
        now = time.monotonic()
        with self._lock:
            attempts = self._failures[source]
            while attempts and now - attempts[0] > self.FAILURE_WINDOW:
                attempts.popleft()
            if len(attempts) >= self.MAX_FAILURES:
                raise PairingRateLimited(source)
            if not secrets.compare_digest(code.encode(), self.code.encode()):
                attempts.append(now)
                self._total_failures += 1
                if self._total_failures >= self.ROTATE_AFTER_FAILURES:
                    self.code = self._new_code()
                    self._total_failures = 0
                    print(f"Pairing code rotated after repeated failures: {self.code}")
                return None
            self._failures.pop(source, None)
            token = secrets.token_urlsafe(32)
            key_id, udp_key = secure.new_udp_credentials()
            self._tokens[auth.hash_token(token)] = {
                "device": device[:80],
                "paired_at": int(time.time()),
                "key_id": key_id,
                "udp_key": udp_key,
                "player": self._free_player(),
            }
            self.ciphers = secure.load_cipher_table(self._tokens)
            auth.save_tokens(self._tokens)
        return token

    def udp_credentials(self, token: str) -> tuple[str, str] | None:
        with self._lock:
            entry = self._tokens.get(auth.hash_token(token))
        return (entry["key_id"], entry["udp_key"]) if entry else None

    def _free_player(self) -> int:
        taken = {entry.get("player") for entry in self._tokens.values()}
        return next((slot for slot in range(1, self.MAX_PLAYERS + 1) if slot not in taken), 1)

    def devices(self) -> list[dict[str, Any]]:
        with self._lock:
            return [{"id": entry.get("key_id"), "device": entry.get("device"),
                     "paired_at": entry.get("paired_at"),
                     "player": entry.get("player") or 1}
                    for entry in self._tokens.values()]

    def player_for(self, key_id: str) -> int:
        for entry in self._tokens.values():
            if entry.get("key_id") == key_id:
                return entry.get("player") or 1
        return 1

    def set_player(self, key_id: str, player: int) -> bool:
        if not 1 <= player <= self.MAX_PLAYERS:
            return False
        with self._lock:
            for entry in self._tokens.values():
                if entry.get("key_id") == key_id:
                    entry["player"] = player
                    auth.save_tokens(self._tokens)
                    return True
        return False


@dataclass
class BridgeConfig:
    host: str
    udp_port: int
    http_port: int
    name: str
    require_pairing: bool
    verbose: bool
    enable_chat: bool = False
    tls_port: int = 38131
    allow_legacy_plaintext: bool = False


LOCAL_HOSTS = {"127.0.0.1", "localhost", "[::1]"}
MAX_REQUEST_BYTES = 4096
screenshot_lock = threading.Lock()
sampler = telemetry.Sampler()
map_tracker = gamemap.Tracker(games.running_app_ids)
_map_shots: dict[str, Any] = {}


def map_shots(app_id: str) -> Any:
    if app_id not in _map_shots:
        _map_shots[app_id] = mapshot.Shots(app_id)
    return _map_shots[app_id]
update_lock = threading.Lock()


class BridgeHttpHandler(http.server.BaseHTTPRequestHandler):
    store: PairingStore
    config: BridgeConfig
    secure_transport = False
    # Keep-alive avoids a new TLS handshake for every request.
    protocol_version = "HTTP/1.1"
    timeout = 30
    # Headers and body go out as separate writes; Nagle would hold the second for ~40 ms.
    disable_nagle_algorithm = True

    def _json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        if status >= 400:
            # An unread request body would corrupt the next request on a reused connection.
            self.send_header("Connection", "close")
            self.close_connection = True
        self.end_headers()
        self.wfile.write(body)

    def _transport_allowed(self) -> bool:
        """Everything except /api/info needs TLS, unless the request never leaves this PC."""
        if (self.secure_transport or self.config.allow_legacy_plaintext
                or not self.config.require_pairing or self._is_local_request()):
            return True
        self._json(426, {"error": "https_required", "tls_port": self.config.tls_port})
        return False

    def _is_local_request(self) -> bool:
        """Trust loopback only when the Host header rules out DNS rebinding."""
        if not auth.is_loopback(self.client_address[0]):
            return False
        hostname = self.headers.get("Host", "").rsplit(":", 1)[0]
        if hostname.startswith("[") and not hostname.endswith("]"):
            hostname += "]"
        return hostname in LOCAL_HOSTS

    def _authorized(self) -> bool:
        if not self.config.require_pairing or self._is_local_request():
            return True
        return self.store.verify(auth.bearer_token(self.headers))

    def _require_auth(self) -> bool:
        if self._authorized():
            return True
        self._json(401, {"error": "unauthorized"})
        return False

    def do_GET(self) -> None:
        if self.path == "/api/info":
            info: dict[str, Any] = {
                "name": self.config.name,
                "version": APP_VERSION,
                "udp_port": self.config.udp_port,
                "http_port": self.config.http_port,
                "tls_port": self.config.tls_port,
                "encrypted": self.secure_transport,
                "pairing_required": self.config.require_pairing,
                "features": {"chat": self.config.enable_chat, "performance": True,
                             "update": True, "overview": True, "power": True},
            }
            if self._is_local_request():
                info["pairing_code"] = self.store.code
            self._json(200, info)
            return
        if not self._transport_allowed() or not self._require_auth():
            return
        if self.path == "/api/devices":
            self._json(200, {"devices": self.store.devices()})
        elif self.path == "/api/session":
            self._json(200, current_session())
        elif self.path == "/api/profile":
            self._json(200, steam_profile.profile() or {})
        elif self.path.startswith("/api/performance"):
            seconds = parse_qs(urlparse(self.path).query).get("seconds", ["60"])[0]
            self._json(200, {"samples": sampler.snapshot(int(seconds) if seconds.isdigit() else 60)})
        elif self.path == "/api/update/check":
            self._update_check()
        elif self.path == "/api/friends":
            self._json(200, {"friends": self._friends_with_status(),
                             "chat": self.config.enable_chat})
        elif self.path.startswith("/api/chat/messages?"):
            self._chat_messages()
        elif self.path == "/api/games":
            running = games.running_app_ids()
            self._json(200, {
                "games": [
                    {**game, "running": game["app_id"] in running,
                     "icon_url": games.icon_url(game["app_id"])}
                    for game in games.installed_games()
                ],
                "running": running,
            })
        elif self.path.startswith("/api/games/art?"):
            if not self._require_auth():
                return
            app_id = parse_qs(urlparse(self.path).query).get("app_id", [""])[0]
            art = games.local_art(app_id)
            try:
                body = art.read_bytes() if art else b""
            except OSError:
                body = b""
            if not body:
                self._json(404, {"error": "art_not_available"})
                return
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "max-age=86400")
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/api/replay/status":
            self._json(200, replay.status())
        elif self.path.startswith("/api/achievements?"):
            app_id = parse_qs(urlparse(self.path).query).get("app_id", [""])[0]
            result = achievements.read_achievements(app_id)
            if result is None:
                self._json(404, {"error": "achievements_not_available"})
            else:
                self._json(200, result)
        elif self.path.startswith("/api/overview?"):
            app_id = parse_qs(urlparse(self.path).query).get("app_id", [""])[0]
            result = overview.overview(app_id)
            self._json(200 if result else 400, result or {"error": "invalid_app_id"})
        elif self.path == "/api/power":
            self._json(200, power.info())
        elif self.path.startswith("/api/map/state"):
            query = parse_qs(urlparse(self.path).query)

            def number(name: str) -> int:
                value = query.get(name, ["0"])[0]
                return int(value) if value.isdigit() else 0

            self._json(200, map_tracker.state(query.get("app_id", [""])[0],
                                              number("since"), number("generation"),
                                              number("layout_since")))
        elif self.path.startswith("/api/map/shots"):
            app_id = gamemap.safe_app_id(parse_qs(urlparse(self.path).query).get("app_id", [""])[0])
            self._json(200 if app_id else 400,
                       {"shots": map_shots(app_id).listing()} if app_id else {"error": "unsupported_game"})
        elif self.path.startswith("/api/map/shot?"):
            query = parse_qs(urlparse(self.path).query)
            app_id = gamemap.safe_app_id(query.get("app_id", [""])[0])
            body = map_shots(app_id).image(query.get("id", [""])[0]) if app_id else None
            if body is None:
                self._json(404, {"error": "shot_not_found"})
                return
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path.startswith("/api/map/pack"):
            app_id = gamemap.safe_app_id(parse_qs(urlparse(self.path).query).get("app_id", [""])[0])
            if not app_id:
                self._json(400, {"error": "unsupported_game"})
                return
            body = gamemap.encode_pack(map_tracker.store(app_id).pack())
            self.send_response(200)
            self.send_header("Content-Type", "application/gzip")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Content-Disposition", f'attachment; filename="{app_id}.musmap"')
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/api/clips":
            self._json(200, {"clips": replay.list_steam_clips()})
        elif self.path.startswith("/api/clips/thumb?"):
            thumb = replay.steam_clip_thumbnail(
                parse_qs(urlparse(self.path).query).get("id", [""])[0])
            try:
                body = thumb.read_bytes() if thumb else b""
            except OSError:
                body = b""
            if not body:
                self._json(404, {"error": "thumbnail_not_available"})
                return
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path.startswith("/api/clips/video?"):
            self._replay_clip(parse_qs(urlparse(self.path).query).get("id", [""])[0])
        elif self.path.startswith("/api/replay/clip"):
            self._replay_clip()
        elif self.path == "/api/steam-screenshots":
            self._json(200, {"screenshots": shots.list_screenshots()})
        elif self.path.startswith("/api/steam-screenshots/image?"):
            image = shots.screenshot_path(
                parse_qs(urlparse(self.path).query).get("id", [""])[0])
            try:
                body = image.read_bytes() if image else b""
            except OSError:
                body = b""
            if not body:
                self._json(404, {"error": "screenshot_not_available"})
                return
            self.send_response(200)
            self.send_header("Content-Type",
                             "image/png" if image.suffix.lower() == ".png" else "image/jpeg")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif self.path == "/api/screenshot/latest":
            try:
                body = SCREENSHOT_FILE.read_bytes()
            except OSError:
                self._json(404, {"error": "screenshot_not_available"})
                return
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)
        else:
            self._json(404, {"error": "not_found"})

    def _replay_clip(self, steam_clip_id: str | None = None) -> None:
        if steam_clip_id is not None:
            clip = replay.build_steam_clip(steam_clip_id)
        else:
            raw = parse_qs(urlparse(self.path).query).get("seconds", ["30"])[0]
            clip = replay.build_clip(int(raw) if raw.isdigit() else 30)
        if clip is None:
            self._json(404, {"error": "replay_not_available"})
            return
        size = clip.stat().st_size
        start, end, status = 0, size - 1, 200
        match = re.match(r"bytes=(\d*)-(\d*)$", self.headers.get("Range", ""))
        if match and (match.group(1) or match.group(2)):
            if match.group(1):
                start = int(match.group(1))
                end = min(int(match.group(2)), size - 1) if match.group(2) else size - 1
            else:
                start = max(0, size - int(match.group(2)))
            if start >= size or start > end:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{size}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            status = 206
        self.send_response(status)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        try:
            with clip.open("rb") as handle:
                handle.seek(start)
                remaining = end - start + 1
                while remaining > 0:
                    block = handle.read(min(65536, remaining))
                    if not block:
                        break
                    self.wfile.write(block)
                    remaining -= len(block)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _read_json(self) -> dict[str, Any] | None:
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX_REQUEST_BYTES:
                return None
            request = json.loads(self.rfile.read(size))
        except (ValueError, json.JSONDecodeError):
            return None
        return request if isinstance(request, dict) else None

    def do_POST(self) -> None:
        if not self._transport_allowed():
            return
        if self.path == "/api/screenshot":
            if self._require_auth():
                self._take_screenshot()
        elif self.path == "/api/update/apply":
            if self._require_auth():
                self._update_apply()
        elif self.path == "/api/chat/send":
            if self._require_auth():
                self._chat_send()
        elif self.path == "/api/chat":
            if self._require_auth():
                request = self._read_json() or {}
                result = steam_profile.open_chat(str(request.get("steam_id", "")))
                self._json(200 if result["ok"] else 404, result)
        elif self.path == "/api/power":
            if self._require_auth():
                self._power_action()
        elif self.path == "/api/launch":
            if self._require_auth():
                self._launch_game()
        elif self.path == "/api/devices/player":
            if self._require_auth():
                request = self._read_json() or {}
                player = request.get("player")
                ok = (isinstance(player, int) and not isinstance(player, bool)
                      and self.store.set_player(str(request.get("id", "")), player))
                self._json(200 if ok else 400, {"ok": ok})
        elif self.path == "/api/map/pack":
            if self._require_auth():
                self._map_import()
        elif self.path == "/api/map/capture":
            if self._require_auth():
                self._map_capture()
        elif self.path == "/api/map/clear":
            if self._require_auth():
                request = self._read_json() or {}
                app_id = gamemap.safe_app_id(str(request.get("app_id", "")))
                if app_id:
                    map_tracker.store(app_id).clear()
                    map_shots(app_id).clear()
                self._json(200 if app_id else 400, {"ok": bool(app_id)})
        elif self.path == "/api/pair":
            self._pair()
        else:
            self._json(404, {"error": "not_found"})

    def _map_capture(self) -> None:
        request = self._read_json() or {}
        app_id = gamemap.safe_app_id(str(request.get("app_id", "")))
        if not app_id:
            self._json(400, {"error": "unsupported_game"})
            return
        position = map_tracker.position if map_tracker.app_id == app_id else None
        if position is None:
            self._json(409, {"error": "no_position", "detail": "Wait until the map shows 'live', then try again."})
            return
        try:
            info = mapshot.analyze(mapshot.screenshot())
        except (OSError, subprocess.SubprocessError, ValueError):
            self._json(500, {"error": "capture_failed", "detail": "Could not take a screenshot on the PC."})
            return
        if info is None:
            self._json(422, {"error": "not_a_map",
                             "detail": "Open the in-game map screen first, then capture."})
            return
        store = map_tracker.store(app_id)
        trail = [((cx + 0.5) * gamemap.CELL_CM, (cy + 0.5) * gamemap.CELL_CM)
                 for cx, cy in list(store.cells)]
        result = map_shots(app_id).add(info, position, map_tracker.heading, trail)
        self._json(200, {"ok": True, **result})

    def _map_import(self) -> None:
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= gamemap.MAX_PACK_BYTES:
                raise ValueError("bad size")
            pack = gamemap.decode_pack(self.rfile.read(size))
            app_id = gamemap.safe_app_id(str(pack.get("app_id", "")))
            if not app_id:
                raise ValueError("unsupported game")
            store = map_tracker.store(app_id)
            added = store.merge_pack(pack)
            store.save()
        except (ValueError, TypeError, KeyError, IndexError):
            self._json(400, {"error": "invalid_map_pack"})
            return
        self._json(200, {"ok": True, "added": added})

    def _friends_with_status(self) -> list[dict[str, Any]]:
        people = steam_profile.friends()
        live: dict[str, Any] = {}
        if self.config.enable_chat:
            try:
                live = steam_chat.statuses()
            except steam_chat.ChatUnavailable:
                pass
        for person in people:
            person.update(live.get(person["steam_id"],
                                   {"status": "unknown", "game": "", "unread": 0}))
        order = {"online": 0, "play": 0, "busy": 1, "away": 2, "snooze": 2, "trade": 1}
        return sorted(people, key=lambda p: (order.get(p["status"], 3), p["name"].lower()))

    def _known_friend(self, steam_id: str) -> bool:
        return steam_id.isdigit() and any(
            person["steam_id"] == steam_id for person in steam_profile.friends())

    def _chat_messages(self) -> None:
        if not self._require_auth():
            return
        if not self._chat_allowed():
            return
        steam_id = parse_qs(urlparse(self.path).query).get("steam_id", [""])[0]
        if not self._known_friend(steam_id):
            self._json(404, {"error": "unknown_friend"})
            return
        try:
            self._json(200, {"messages": steam_chat.messages(steam_id)})
        except steam_chat.ChatUnavailable:
            self._json(503, {"error": "steam_chat_unavailable"})

    def _chat_allowed(self) -> bool:
        if self.config.enable_chat:
            return True
        self._json(403, {"error": "chat_disabled"})
        return False

    def _update_check(self) -> None:
        try:
            self._json(200, update_checker.check_latest(APP_VERSION))
        except (OSError, ValueError) as error:
            self._json(502, {"error": "update_check_failed", "detail": str(error)})

    def _update_apply(self) -> None:
        if not update_lock.acquire(blocking=False):
            self._json(409, {"error": "update_in_progress"})
            return
        try:
            info = update_checker.check_latest(APP_VERSION)
            if not info["update_available"]:
                self._json(200, {"ok": True, "message": "already up to date"})
                return
            update_checker.apply_linux_update(info)
            self._json(200, {"ok": True, "version": info["latest_version"],
                             "message": "installing; the bridge restarts in a few seconds"})
        except (update_checker.UpdateError, OSError, ValueError) as error:
            self._json(500, {"error": "update_failed", "detail": str(error)})
        finally:
            update_lock.release()

    def _chat_send(self) -> None:
        if not self._chat_allowed():
            return
        request = self._read_json() or {}
        steam_id = str(request.get("steam_id", ""))
        if not self._known_friend(steam_id):
            self._json(404, {"error": "unknown_friend"})
            return
        try:
            result = steam_chat.send(steam_id, str(request.get("text", "")))
        except steam_chat.ChatUnavailable:
            self._json(503, {"error": "steam_chat_unavailable"})
            return
        self._json(200 if result["ok"] else 400, result)

    def _power_action(self) -> None:
        # Sleeping or rebooting the PC is never allowed on an unpaired bridge.
        if not self.config.require_pairing:
            self._json(403, {"error": "pairing_required"})
            return
        request = self._read_json() or {}
        result = power.request(str(request.get("action", "")))
        self._json(200 if result["ok"] else 400, result)

    def _launch_game(self) -> None:
        request = self._read_json()
        app_id = str(request.get("app_id", "")) if request else ""
        if not app_id.isdigit():
            self._json(400, {"error": "invalid_request"})
            return
        result = games.switch_game(app_id)
        self._json(200 if result.get("ok") else 409, result)

    def _take_screenshot(self) -> None:
        environment = os.environ.copy()
        environment.setdefault("WAYLAND_DISPLAY", "wayland-0")
        environment.setdefault("XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}")
        try:
            SCREENSHOT_FILE.parent.mkdir(parents=True, exist_ok=True)
            commands = screenshot_commands(SCREENSHOT_FILE)
            if not commands:
                raise OSError("install spectacle, grim, or gnome-screenshot")
            with screenshot_lock:
                for index, command in enumerate(commands):
                    try:
                        subprocess.run(command, check=True, timeout=15, env=environment)
                        break
                    except (OSError, subprocess.SubprocessError):
                        if index == len(commands) - 1:
                            raise
        except (OSError, subprocess.SubprocessError) as error:
            self._json(500, {"error": "screenshot_failed", "detail": str(error)})
            return
        self._json(200, {"ready": True, "url": "/api/screenshot/latest"})

    def _pair(self) -> None:
        request = self._read_json()
        if request is None or "code" not in request:
            self._json(400, {"error": "invalid_request"})
            return
        try:
            token = self.store.pair(
                str(request["code"]),
                str(request.get("device", "unknown")),
                self.client_address[0],
            )
        except PairingRateLimited:
            self._json(429, {"error": "too_many_attempts"})
            return
        if token is None:
            self._json(403, {"error": "invalid_pairing_code"})
            return
        key_id, udp_key = self.store.udp_credentials(token)
        self._json(200, {"token": token, "udp_port": self.config.udp_port,
                         "key_id": key_id, "udp_key": udp_key})

    def log_message(self, format: str, *args: Any) -> None:
        return


def screenshot_commands(output: Path) -> list[list[str]]:
    """Return screenshot commands for the installed desktop tools, best first."""
    candidates = [
        ("spectacle", ["--background", "--nonotify", "--fullscreen", "--output"]),
        ("grim", []),
        ("gnome-screenshot", ["--file"]),
    ]
    return [
        [path, *arguments, str(output)]
        for name, arguments in candidates
        if (path := shutil.which(name))
    ]


def current_session() -> dict[str, Any]:
    """Return the Steam game currently running on the host, when detectable."""
    running_app_id = ""
    install_dir = ""
    try:
        process_list = subprocess.run(
            ["ps", "-eo", "args="],
            check=True,
            capture_output=True,
            text=True,
            timeout=2,
        ).stdout
    except (OSError, subprocess.SubprocessError):
        process_list = ""

    match = re.search(r"steamapps[/\\]common[/\\]([^/\\\s]+)", process_list)
    if match:
        install_dir = match.group(1)
    app_match = re.search(r"SteamLaunch\s+AppId=(\d+)", process_list)
    if app_match:
        running_app_id = app_match.group(1)

    for steamapps in games.steamapps_dirs():
        for manifest in steamapps.glob("appmanifest_*.acf"):
            try:
                contents = manifest.read_text(errors="replace")
            except OSError:
                continue
            installed = re.search(r'"installdir"\s+"([^"]+)"', contents)
            name = re.search(r'"name"\s+"([^"]+)"', contents)
            manifest_app_id = re.search(r'"appid"\s+"(\d+)"', contents)
            if not installed:
                continue
            game_name = name.group(1) if name else installed.group(1)
            if game_name.lower().startswith(games.NON_GAME_PREFIXES):
                continue
            if running_app_id:
                if not manifest_app_id or manifest_app_id.group(1) != running_app_id:
                    continue
            elif installed.group(1) != install_dir:
                continue
            if manifest_app_id:
                return {
                    "running": True,
                    "name": game_name,
                    "app_id": manifest_app_id.group(1),
                    "guide_url": (
                        f"https://steamcommunity.com/app/{manifest_app_id.group(1)}/guides/"
                    ),
                }
            return {
                "running": True,
                "name": game_name,
                "guide_url": (
                    "https://steamcommunity.com/search/?q=" + quote(game_name)
                ),
            }

    if install_dir and not install_dir.lower().replace("_", " ").startswith(games.NON_GAME_PREFIXES):
        return {
            "running": True,
            "name": install_dir.replace("_", " "),
            "guide_url": (
                "https://steamcommunity.com/search/?q=" + quote(install_dir)
            ),
        }
    return {
        "running": False,
        "name": "Steam",
        "guide_url": "https://steamcommunity.com",
    }


class LocalHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    """Threaded server that avoids reverse-DNS lookup on local-only networks."""

    daemon_threads = True

    def server_bind(self) -> None:
        socketserver.TCPServer.server_bind(self)
        self.server_name = self.server_address[0]
        self.server_port = self.server_address[1]


class DiscoveryResponder:
    """Respond to LAN discovery without requiring an mDNS Python dependency."""

    def __init__(self, config: BridgeConfig, store: PairingStore) -> None:
        self.config = config
        self.store = store
        self.socket = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.socket.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.socket.bind(("", DISCOVERY_PORT))
        self.thread = threading.Thread(target=self._serve, daemon=True)

    def start(self) -> None:
        self.thread.start()

    def _serve(self) -> None:
        while True:
            try:
                data, address = self.socket.recvfrom(1024)
                if data.strip() != DISCOVERY_REQUEST:
                    continue
                response = json.dumps(
                    {
                        "name": self.config.name,
                        "version": APP_VERSION,
                        "udp_port": self.config.udp_port,
                        "http_port": self.config.http_port,
                        "tls_port": self.config.tls_port,
                    },
                    separators=(",", ":"),
                ).encode()
                self.socket.sendto(response, address)
            except OSError:
                return

    def close(self) -> None:
        self.socket.close()


class ActionRunner:
    """Inject host keystrokes off the event loop so input packets never stall."""

    KEYS = {"steam_menu": "shift+Tab", "screenshot": "F12", "clip": "ctrl+F11",
            "perf_overlay": "ctrl+F10"}
    WTYPE_KEYS = {
        "steam_menu": ["-M", "shift", "-k", "tab", "-m", "shift"],
        "screenshot": ["-k", "F12"],
        "clip": ["-M", "ctrl", "-k", "F11", "-m", "ctrl"],
        "perf_overlay": ["-M", "ctrl", "-k", "F10", "-m", "ctrl"],
    }
    DEBOUNCE_SECONDS = 0.3
    TOOLS_DIR = Path.home() / ".local/opt/musely-gamepad/tools/usr"

    KEY_HOLD_SECONDS = 0.05

    def __init__(self, keyboard: Any = None) -> None:
        self.keyboard = keyboard
        self._executor = ThreadPoolExecutor(max_workers=1, thread_name_prefix="action")
        self._last_run: dict[str, float] = {}

    def submit(self, action: Any) -> None:
        if not isinstance(action, str) or action not in self.KEYS:
            return
        now = time.monotonic()
        if now - self._last_run.get(action, 0.0) < self.DEBOUNCE_SECONDS:
            return
        self._last_run[action] = now
        self._executor.submit(self._run, action)

    def environment(self) -> dict[str, str]:
        """Use the Steam session's XWayland display, which a service lacks."""
        environment = os.environ.copy()
        runtime_dir = Path(environment.setdefault(
            "XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}"))
        environment.setdefault("DISPLAY", ":0")
        if "XAUTHORITY" not in environment:
            auth_files = list(runtime_dir.glob("xauth_*"))
            if auth_files:
                newest = max(auth_files, key=lambda path: path.stat().st_mtime)
                environment["XAUTHORITY"] = str(newest)
        library = self.TOOLS_DIR / "lib/x86_64-linux-gnu"
        if library.exists():
            existing = environment.get("LD_LIBRARY_PATH")
            environment["LD_LIBRARY_PATH"] = (
                f"{library}:{existing}" if existing else str(library))
        return environment

    def _find_xdotool(self) -> str | None:
        local = self.TOOLS_DIR / "bin/xdotool"
        return shutil.which("xdotool") or (str(local) if local.exists() else None)

    def _commands(self, action: str) -> list[list[str]]:
        commands: list[list[str]] = []
        xdotool = self._find_xdotool()
        if xdotool:
            commands.append([xdotool, "key", self.KEYS[action]])
        wtype = shutil.which("wtype")
        if wtype:
            commands.append([wtype, *self.WTYPE_KEYS[action]])
        if action == "steam_menu":
            steam = shutil.which("steam")
            if steam:
                commands.append([steam, "steam://open/overlay"])
        return commands

    WINDOWS_KEYS = {"steam_menu": ("tab", ["shift"]), "screenshot": ("f12", []),
                    "clip": ("f11", ["ctrl"]), "perf_overlay": ("f10", ["ctrl"])}

    def _run_windows(self, action: str) -> None:
        import windows_input

        key, modifiers = self.WINDOWS_KEYS[action]
        VirtualKeyboard(windows_input.SendInputDevice).tap(key, modifiers)

    UINPUT_KEYS = {"steam_menu": ("tab", ["shift"]), "screenshot": ("f12", []),
                   "clip": ("f11", ["ctrl"]), "perf_overlay": ("f10", ["ctrl"])}

    def _run_uinput(self, action: str) -> bool:
        """Press the hotkey on a virtual keyboard, which works on Wayland and X11 alike."""
        if self.keyboard is None or self.keyboard._open() is None:
            return False
        key, modifiers = self.UINPUT_KEYS[action]
        try:
            for name in modifiers:
                self.keyboard.set_key(name, True)
            self.keyboard.set_key(key, True)
            time.sleep(self.KEY_HOLD_SECONDS)
            self.keyboard.set_key(key, False)
            for name in reversed(modifiers):
                self.keyboard.set_key(name, False)
            return True
        except OSError:
            return False

    def _run(self, action: str) -> None:
        if sys.platform == "win32":
            self._run_windows(action)
            return
        if self._run_uinput(action):
            return
        environment = self.environment()
        commands = self._commands(action)
        if not commands:
            print(f"Action {action} unavailable: install xdotool or wtype")
            return
        for command in commands:
            try:
                subprocess.run(
                    command, check=True, timeout=5, env=environment,
                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                )
                return
            except (OSError, subprocess.SubprocessError):
                continue
        print(f"Action {action} failed with every input method")


class SecureHTTPServer(LocalHTTPServer):
    """HTTPS server whose TLS handshake runs on the request thread, not the accept loop."""

    def __init__(self, address: tuple[str, int], handler: type, context: ssl.SSLContext) -> None:
        super().__init__(address, handler)
        self.context = context

    def get_request(self) -> tuple[socket.socket, Any]:
        connection, address = self.socket.accept()
        return self.context.wrap_socket(
            connection, server_side=True, do_handshake_on_connect=False), address

    def handle_error(self, request: Any, client_address: Any) -> None:
        # Failed handshakes and dropped connections are routine on a LAN.
        return


class PacketProtocol(asyncio.DatagramProtocol):
    def __init__(
        self,
        store: PairingStore,
        config: BridgeConfig,
        gamepad: VirtualGamepad | None = None,
        mouse: VirtualMouse | None = None,
        keyboard: VirtualKeyboard | None = None,
        gamepad_factory: Callable[[], VirtualGamepad] | None = None,
    ) -> None:
        self.store = store
        self.config = config
        self.gamepad = gamepad
        self.gamepad_factory = gamepad_factory
        self._extra_gamepads: dict[int, VirtualGamepad] = {}
        self.mouse = mouse
        self.keyboard = keyboard
        self.transport: asyncio.DatagramTransport | None = None
        self._packet_count = 0
        self._last_report = time.monotonic()
        self._states: dict[str, ControllerState] = {}
        self.replay_guard = secure.ReplayGuard()
        self.actions = ActionRunner(keyboard)
        self._peers: dict[str, tuple[Any, bytes]] = {}
        self._downlink_counter = int(time.time() * 1000) << 20

    def connection_made(self, transport: asyncio.BaseTransport) -> None:
        self.transport = transport  # type: ignore[assignment]
        address = self.transport.get_extra_info("sockname")
        print(f"Input bridge listening on {address[0]}:{address[1]}")

    def _decode(self, data: bytes, addr: Any) -> tuple[dict[str, Any], str] | None:
        """Return the packet and the key that identifies its sender, or None to drop it."""
        header = secure.parse_header(data)
        if header is not None:
            key_id, counter = header
            cipher = self.store.ciphers.get(key_id)
            if cipher is None:
                return None
            plaintext = secure.open_packet(cipher, data)
            if plaintext is None or not self.replay_guard.accept(key_id, counter):
                return None
            try:
                packet = json.loads(plaintext)
            except (UnicodeDecodeError, json.JSONDecodeError):
                return None
            return (packet, key_id.hex()) if isinstance(packet, dict) else None
        if self.config.require_pairing and not self.config.allow_legacy_plaintext:
            return None
        try:
            packet = json.loads(data)
        except (UnicodeDecodeError, json.JSONDecodeError):
            return None
        if not isinstance(packet, dict):
            return None
        token = packet.get("token")
        if self.config.require_pairing and not self.store.verify(token):
            return None
        return packet, hashlib.sha256(str(token or addr).encode()).hexdigest()

    def _gamepad_for(self, state_key: str) -> VirtualGamepad | None:
        """Each paired device drives the virtual pad of its player slot."""
        player = self.store.player_for(state_key)
        if player == 1 or self.gamepad_factory is None:
            pad = self.gamepad
        else:
            if player not in self._extra_gamepads:
                self._extra_gamepads[player] = self.gamepad_factory()
            pad = self._extra_gamepads[player]
        if pad is not None and getattr(pad, "on_rumble", False) is None:
            loop = asyncio.get_running_loop()
            pad.on_rumble = lambda strong, weak, ms, key=state_key: loop.call_soon_threadsafe(
                self.send_rumble, key, strong, weak, ms)
        return pad

    def send_rumble(self, state_key: str, strong: float, weak: float, remaining_ms: int) -> None:
        """Tell the phone how hard to vibrate the controller. Runs on the event loop."""
        peer = self._peers.get(state_key)
        cipher = self.store.ciphers.get(peer[1]) if peer else None
        if peer is None or cipher is None or self.transport is None:
            return
        self._downlink_counter += 1
        self.transport.sendto(secure.seal_downlink(
            cipher, peer[1], self._downlink_counter,
            json.dumps({"type": "rumble", "strong": round(strong, 3), "weak": round(weak, 3),
                        "ms": remaining_ms}).encode()), peer[0])

    def datagram_received(self, data: bytes, addr: Any) -> None:
        decoded = self._decode(data, addr)
        if decoded is None:
            return
        packet, state_key = decoded
        if not isinstance(packet.get("type"), str):
            return
        state = self._states.setdefault(state_key, ControllerState())
        if len(state_key) == 16 and data[:3] == secure.MAGIC:
            self._peers[state_key] = (addr, bytes.fromhex(state_key))
        try:
            if packet["type"] == "button":
                control = packet.get("control")
                if isinstance(control, str):
                    state.update_button(control, float(packet.get("value", 0.0)))
                    pad = self._gamepad_for(state_key)
                    if pad is not None:
                        pad.sync(state.buttons, state.axes)
            elif packet["type"] == "pointer" and self.mouse is not None:
                self.mouse.move(float(packet.get("dx", 0.0)), float(packet.get("dy", 0.0)))
            elif packet["type"] == "scroll" and self.mouse is not None:
                self.mouse.scroll(int(packet.get("steps", 0)))
            elif packet["type"] == "click" and self.mouse is not None:
                self.mouse.click(str(packet.get("button", "")), float(packet.get("value", 0.0)) >= 0.5)
            elif packet["type"] == "key" and self.keyboard is not None:
                key = str(packet.get("key", ""))
                if "value" in packet:
                    self.keyboard.set_key(key, float(packet["value"]) >= 0.5)
                else:
                    mods = packet.get("mods", [])
                    self.keyboard.tap(key, mods if isinstance(mods, list) else [])
            elif packet["type"] == "reset":
                state.buttons.clear()
                state.axes.clear()
                pad = self._gamepad_for(state_key)
                if pad is not None:
                    pad.release_all()
                if self.mouse is not None:
                    for button in ("left", "right", "middle"):
                        self.mouse.click(button, False)
                if self.keyboard is not None:
                    self.keyboard.release_all()
            elif packet["type"] == "motion":
                gyro = packet.get("gyro", {})
                accel = packet.get("accel", {})
                if isinstance(gyro, dict) and isinstance(accel, dict):
                    state.update_motion(
                        Vector3(
                            float(gyro.get("x", 0.0)),
                            float(gyro.get("y", 0.0)),
                            float(gyro.get("z", 0.0)),
                        ),
                        Vector3(
                            float(accel.get("x", 0.0)),
                            float(accel.get("y", 0.0)),
                            float(accel.get("z", 0.0)),
                        ),
                        float(packet.get("timestamp", time.monotonic())),
                    )
            elif packet["type"] == "action":
                self.actions.submit(packet.get("action"))
        except (TypeError, ValueError):
            return
        self._packet_count += 1
        if self.config.verbose:
            now = time.monotonic()
            if now - self._last_report >= 1.0:
                print(
                    f"Received {self._packet_count} packets in the last second",
                    flush=True,
                )
                self._packet_count = 0
                self._last_report = now

    def error_received(self, exc: Exception) -> None:
        print(f"UDP receive error: {exc}")


def advertise(config: BridgeConfig) -> tuple[Any, Any] | None:
    if Zeroconf is None or ServiceInfo is None:
        print("mDNS discovery unavailable; install zeroconf to enable it")
        return None
    address_socket = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        address_socket.connect(("8.8.8.8", 80))
        address = address_socket.getsockname()[0]
    except OSError:
        address = "127.0.0.1"
    finally:
        address_socket.close()
    info = ServiceInfo(
        SERVICE_TYPE,
        f"{config.name}.{SERVICE_TYPE}",
        addresses=[socket.inet_aton(address)],
        port=config.http_port,
        properties={
            "version": APP_VERSION,
            "udp_port": str(config.udp_port),
            "tls_port": str(config.tls_port),
            "pairing": "required" if config.require_pairing else "optional",
        },
    )
    zeroconf = Zeroconf()
    zeroconf.register_service(info)
    return zeroconf, info


def _die_with_parent() -> None:
    """Linux: the kernel ends the tray if the bridge is killed without cleanup."""
    import ctypes
    ctypes.CDLL(None).prctl(1, signal.SIGTERM)  # PR_SET_PDEATHSIG


def start_tray() -> subprocess.Popen | None:
    """Show the tray icon in its own process so a missing tray can never affect input."""
    if getattr(sys, "frozen", False) or os.environ.get("MUSELY_NO_TRAY"):
        return None
    try:
        return subprocess.Popen([sys.executable, str(Path(__file__).with_name("tray.py"))],
                                preexec_fn=_die_with_parent if sys.platform.startswith("linux") else None)
    except OSError:
        return None


async def run(config: BridgeConfig) -> None:
    store = PairingStore()
    print(f"Pairing code: {store.code}")
    handler = type(
        "ConfiguredBridgeHttpHandler",
        (BridgeHttpHandler,),
        {"store": store, "config": config},
    )
    http_server = LocalHTTPServer((config.host, config.http_port), handler)
    threading.Thread(target=http_server.serve_forever, daemon=True).start()
    print(f"Discovery HTTP (info only) on {config.host}:{config.http_port}")
    cert_file, key_file = secure.ensure_certificate()
    secure_handler = type("SecureBridgeHttpHandler", (handler,), {"secure_transport": True})
    secure_server = SecureHTTPServer(
        (config.host, config.tls_port), secure_handler, secure.server_context(cert_file, key_file))
    threading.Thread(target=secure_server.serve_forever, daemon=True).start()
    print(f"Encrypted API on {config.host}:{config.tls_port} "
          f"(certificate {secure.certificate_fingerprint(cert_file)[:16]}...)")
    # zeroconf's blocking register call raises EventLoopBlocked if run on the event loop thread.
    try:
        advertisement = await asyncio.get_running_loop().run_in_executor(
            None, advertise, config)
    except Exception as error:
        print(f"mDNS discovery unavailable: {error}")
        advertisement = None
    tray = start_tray()
    discovery = DiscoveryResponder(config, store)
    discovery.start()
    print(f"LAN discovery listening on 0.0.0.0:{DISCOVERY_PORT}/udp")

    loop = asyncio.get_running_loop()
    udp_socket = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    udp_socket.setblocking(False)
    udp_socket.bind((config.host, config.udp_port))
    transport, _ = await loop.create_datagram_endpoint(
        lambda: PacketProtocol(store, config, *create_virtual_devices(),
                               gamepad_factory=create_gamepad),
        sock=udp_socket,
    )
    try:
        await asyncio.Future()
    finally:
        transport.close()
        http_server.shutdown()
        secure_server.shutdown()
        discovery.close()
        if tray:
            tray.terminate()
        if advertisement:
            zeroconf, info = advertisement
            try:
                zeroconf.unregister_service(info)
                zeroconf.close()
            except Exception:
                pass


def parse_args() -> BridgeConfig:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=38127)
    parser.add_argument("--http-port", type=int, default=38129)
    parser.add_argument("--tls-port", type=int, default=38131)
    parser.add_argument(
        "--allow-legacy-plaintext",
        action="store_true",
        help="Accept unencrypted clients (older Deck/iOS/Decky builds). Anyone on the LAN can read this traffic.",
    )
    parser.add_argument("--name", default=socket.gethostname())
    parser.add_argument("--allow-unpaired", action="store_true")
    parser.add_argument(
        "--enable-chat",
        action="store_true",
        default=os.environ.get("MUSELY_ENABLE_CHAT") == "1",
        help="Experimental Steam chat. Needs Steam's unauthenticated debug port; see docs/security.md",
    )
    parser.add_argument(
        "--verbose",
        action="store_true",
        help="Print a once-per-second packet rate (never individual input packets)",
    )
    args = parser.parse_args()
    return BridgeConfig(
        host=args.host,
        udp_port=args.port,
        http_port=args.http_port,
        name=args.name,
        require_pairing=not args.allow_unpaired,
        verbose=args.verbose,
        enable_chat=args.enable_chat,
        tls_port=args.tls_port,
        allow_legacy_plaintext=args.allow_legacy_plaintext,
    )


def main() -> None:
    # Redirected to a log file, stdout is block-buffered and the pairing code would never appear.
    sys.stdout.reconfigure(line_buffering=True)
    # The launcher stops the bridge with SIGTERM; unwinding lets the tray icon close with it.
    signal.signal(signal.SIGTERM, lambda *_: (_ for _ in ()).throw(KeyboardInterrupt()))
    try:
        asyncio.run(run(parse_args()))
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
