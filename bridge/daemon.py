#!/usr/bin/env python3
"""Musely bridge with LAN discovery and pairing."""

from __future__ import annotations

import argparse
import asyncio
import base64
import hashlib
import http.server
import json
import secrets
import shutil
import socket
import socketserver
import subprocess
import threading
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from input_mapping import ControllerState, Vector3

try:
    from zeroconf import ServiceInfo, Zeroconf
except ImportError:  # pragma: no cover - optional during development
    ServiceInfo = None
    Zeroconf = None


CONFIG_DIR = Path.home() / ".config" / "musely-gamepad"
PAIRING_FILE = CONFIG_DIR / "paired-devices.json"
SERVICE_TYPE = "_musely._tcp.local."
DISCOVERY_PORT = 38130
DISCOVERY_REQUEST = b"MUSELY_DISCOVER"
VERSION_FILE = Path(__file__).resolve().parent.parent / "VERSION"
APP_VERSION = VERSION_FILE.read_text().strip() if VERSION_FILE.exists() else "0.1.7"


class PairingStore:
    def __init__(self) -> None:
        self.code = f"{secrets.randbelow(1_000_000):06d}"
        self._tokens: dict[str, dict[str, Any]] = {}
        self._lock = threading.Lock()
        self._load()

    def _load(self) -> None:
        if PAIRING_FILE.exists():
            self._tokens = json.loads(PAIRING_FILE.read_text())

    def _save(self) -> None:
        CONFIG_DIR.mkdir(parents=True, exist_ok=True)
        PAIRING_FILE.write_text(json.dumps(self._tokens, indent=2, sort_keys=True))

    def verify(self, token: str | None) -> bool:
        if not token:
            return False
        digest = hashlib.sha256(token.encode()).hexdigest()
        with self._lock:
            return digest in self._tokens

    def pair(self, code: str, device: str) -> str | None:
        if not secrets.compare_digest(code, self.code):
            return None
        token = secrets.token_urlsafe(32)
        digest = hashlib.sha256(token.encode()).hexdigest()
        with self._lock:
            self._tokens[digest] = {
                "device": device[:80],
                "paired_at": int(time.time()),
            }
            self._save()
        return token

    def devices(self) -> list[dict[str, Any]]:
        with self._lock:
            return list(self._tokens.values())


@dataclass
class BridgeConfig:
    host: str
    udp_port: int
    http_port: int
    name: str
    require_pairing: bool
    verbose: bool


class BridgeHttpHandler(http.server.BaseHTTPRequestHandler):
    store: PairingStore
    config: BridgeConfig

    def _json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self) -> None:
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.end_headers()

    def do_GET(self) -> None:
        if self.path == "/api/info":
            self._json(
                200,
                {
                    "name": self.config.name,
                    "version": APP_VERSION,
                    "pairing_code": self.store.code,
                    "udp_port": self.config.udp_port,
                    "http_port": self.config.http_port,
                    "pairing_required": self.config.require_pairing,
                },
            )
            return
        if self.path == "/api/devices":
            self._json(200, {"devices": self.store.devices()})
            return
        self._json(404, {"error": "not_found"})

    def do_POST(self) -> None:
        if self.path != "/api/pair":
            self._json(404, {"error": "not_found"})
            return
        try:
            size = int(self.headers.get("Content-Length", "0"))
            request = json.loads(self.rfile.read(size))
            code = str(request["code"])
            device = str(request.get("device", "unknown"))
        except (ValueError, KeyError, TypeError, json.JSONDecodeError):
            self._json(400, {"error": "invalid_request"})
            return

        token = self.store.pair(code, device)
        if token is None:
            self._json(403, {"error": "invalid_pairing_code"})
            return
        self._json(200, {"token": token, "udp_port": self.config.udp_port})

    def log_message(self, format: str, *args: Any) -> None:
        return


class LocalHTTPServer(http.server.HTTPServer):
    """Avoid reverse-DNS lookup during startup on local-only networks."""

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
                        "pairing_code": self.store.code,
                        "udp_port": self.config.udp_port,
                        "http_port": self.config.http_port,
                    },
                    separators=(",", ":"),
                ).encode()
                self.socket.sendto(response, address)
            except OSError:
                return

    def close(self) -> None:
        self.socket.close()


class PacketProtocol(asyncio.DatagramProtocol):
    def __init__(self, store: PairingStore, config: BridgeConfig) -> None:
        self.store = store
        self.config = config
        self.transport: asyncio.DatagramTransport | None = None
        self._packet_count = 0
        self._last_report = time.monotonic()
        self._states: dict[str, ControllerState] = {}

    def connection_made(self, transport: asyncio.BaseTransport) -> None:
        self.transport = transport  # type: ignore[assignment]
        address = self.transport.get_extra_info("sockname")
        print(f"Input bridge listening on {address[0]}:{address[1]}")

    def datagram_received(self, data: bytes, addr: Any) -> None:
        try:
            packet = json.loads(data)
        except (UnicodeDecodeError, json.JSONDecodeError):
            return
        if not isinstance(packet, dict) or not isinstance(packet.get("type"), str):
            return
        token = packet.get("token")
        if self.config.require_pairing and not self.store.verify(token):
            return
        state_key = hashlib.sha256(str(token or addr).encode()).hexdigest()
        state = self._states.setdefault(state_key, ControllerState())
        try:
            if packet["type"] == "button":
                control = packet.get("control")
                if isinstance(control, str):
                    state.update_button(control, float(packet.get("value", 0.0)))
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
                action = packet.get("action")
                self._run_action(action)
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

    def _run_action(self, action: Any) -> None:
        xdotool_commands = {
            "steam_menu": "shift+Tab",
            "screenshot": "F12",
        }
        wtype_commands = {
            "steam_menu": ["-M", "shift", "-k", "tab", "-m", "shift"],
            "screenshot": ["-k", "F12"],
        }
        if not isinstance(action, str) or action not in xdotool_commands:
            return
        xdotool = shutil.which("xdotool")
        wtype = shutil.which("wtype")
        if not xdotool and not wtype:
            print(f"Action {action} unavailable: install wtype on the Wayland Steam host")
            return
        try:
            command = (
                [xdotool, "key", xdotool_commands[action]]
                if xdotool
                else [wtype, *wtype_commands[action]]
            )
            subprocess.run(
                command,
                check=True,
                timeout=2,
            )
        except (OSError, subprocess.SubprocessError) as error:
            print(f"Action {action} failed: {error}")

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
            "pairing": "required" if config.require_pairing else "optional",
        },
    )
    zeroconf = Zeroconf()
    zeroconf.register_service(info)
    return zeroconf, info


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
    print(f"Pairing and discovery HTTP server on {config.host}:{config.http_port}")
    advertisement = advertise(config)
    discovery = DiscoveryResponder(config, store)
    discovery.start()
    print(f"LAN discovery listening on 0.0.0.0:{DISCOVERY_PORT}/udp")

    loop = asyncio.get_running_loop()
    udp_socket = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    udp_socket.setblocking(False)
    udp_socket.bind((config.host, config.udp_port))
    transport, _ = await loop.create_datagram_endpoint(
        lambda: PacketProtocol(store, config),
        sock=udp_socket,
    )
    try:
        await asyncio.Future()
    finally:
        transport.close()
        http_server.shutdown()
        discovery.close()
        if advertisement:
            zeroconf, info = advertisement
            zeroconf.unregister_service(info)
            zeroconf.close()


def parse_args() -> BridgeConfig:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=38127)
    parser.add_argument("--http-port", type=int, default=38129)
    parser.add_argument("--name", default=socket.gethostname())
    parser.add_argument("--allow-unpaired", action="store_true")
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
    )


def main() -> None:
    try:
        asyncio.run(run(parse_args()))
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
