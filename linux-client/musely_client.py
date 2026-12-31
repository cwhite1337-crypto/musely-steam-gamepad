#!/usr/bin/env python3
"""Local Linux client for testing Musely input and secondary-window capture."""

from __future__ import annotations

import io
import json
import os
import pathlib
import socket
import threading
import urllib.request
from dataclasses import dataclass

import gi

gi.require_version("Gdk", "3.0")
gi.require_version("GdkPixbuf", "2.0")
gi.require_version("Gtk", "3.0")
from gi.repository import Gdk, GdkPixbuf, GLib, Gtk


BRIDGE_PORT = 38127
CAPTURE_PORT = 38128
PAIRING_PORT = 38129
TOKEN_FILE = pathlib.Path.home() / ".config" / "musely-gamepad" / "linux-client.json"


@dataclass
class ClientState:
    host: str = "127.0.0.1"
    connected: bool = False


class UdpClient:
    def __init__(self) -> None:
        self.socket = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.host = "127.0.0.1"
        self.token = ""

    def set_host(self, host: str) -> None:
        self.host = host

    def set_token(self, token: str) -> None:
        self.token = token

    def send(self, packet: dict[str, object]) -> None:
        if self.token:
            packet = {**packet, "token": self.token}
        data = json.dumps(packet, separators=(",", ":")).encode("utf-8")
        self.socket.sendto(data, (self.host, BRIDGE_PORT))


class MjpegReader:
    def __init__(self, image: Gtk.Image, status: Gtk.Label) -> None:
        self.image = image
        self.status = status
        self.running = False
        self.thread: threading.Thread | None = None

    def start(self, url: str, token: str = "") -> None:
        self.stop()
        self.running = True
        self.thread = threading.Thread(
            target=self._read,
            args=(url, token),
            name="mjpeg-reader",
            daemon=True,
        )
        self.thread.start()

    def stop(self) -> None:
        self.running = False

    def _read(self, url: str, token: str) -> None:
        try:
            request = urllib.request.Request(
                url, headers={"Authorization": f"Bearer {token}"} if token else {})
            with urllib.request.urlopen(request, timeout=3) as response:
                frame = bytearray()
                previous = -1
                reading = False
                while self.running:
                    current = response.read(1)
                    if not current:
                        break
                    value = current[0]
                    if not reading:
                        if previous == 0xFF and value == 0xD8:
                            frame = bytearray((0xFF, 0xD8))
                            reading = True
                    else:
                        frame.append(value)
                        if previous == 0xFF and value == 0xD9:
                            self._show(bytes(frame))
                            frame = bytearray()
                            reading = False
                    previous = value
        except Exception as error:
            GLib.idle_add(self.status.set_text, f"Capture unavailable: {error}")

    def _show(self, jpeg: bytes) -> None:
        try:
            loader = GdkPixbuf.PixbufLoader.new_with_type("jpeg")
            loader.write(jpeg)
            loader.close()
            pixbuf = loader.get_pixbuf().copy()
            GLib.idle_add(self.image.set_from_pixbuf, pixbuf)
        except Exception:
            return


class MuselyWindow(Gtk.Window):
    def __init__(self) -> None:
        super().__init__(title="Musely Gamepad Linux Test Client")
        self.set_default_size(960, 640)
        self.state = ClientState()
        self.udp = UdpClient()
        self._load_token()
        self.capture_reader: MjpegReader | None = None
        self.set_events(Gdk.EventMask.KEY_PRESS_MASK | Gdk.EventMask.KEY_RELEASE_MASK)
        self.connect("key-press-event", self.on_key, True)
        self.connect("key-release-event", self.on_key, False)

        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=8)
        root.set_border_width(12)
        self.add(root)

        controls = Gtk.Box(spacing=8)
        root.pack_start(controls, False, False, 0)
        controls.pack_start(Gtk.Label(label="Bridge IP"), False, False, 0)
        self.host = Gtk.Entry()
        self.host.set_text(self.state.host)
        controls.pack_start(self.host, False, False, 0)
        self.connect_button = Gtk.Button(label="Connect")
        self.connect_button.connect("clicked", self.toggle_connection)
        controls.pack_start(self.connect_button, False, False, 0)
        controls.pack_start(Gtk.Label(label="Pair code"), False, False, 0)
        self.pair_code = Gtk.Entry()
        self.pair_code.set_placeholder_text("6 digits")
        self.pair_code.set_width_chars(8)
        controls.pack_start(self.pair_code, False, False, 0)
        pair_button = Gtk.Button(label="Pair")
        pair_button.connect("clicked", self.pair)
        controls.pack_start(pair_button, False, False, 0)
        self.status = Gtk.Label(label="Not connected")
        controls.pack_start(self.status, True, True, 0)

        self.image = Gtk.Image()
        self.image.set_hexpand(True)
        self.image.set_vexpand(True)
        self.image.set_tooltip_text("Secondary-window capture")
        root.pack_start(self.image, True, True, 0)

        hint = Gtk.Label(
            label="Keyboard test controls: WASD = left stick, IJKL = right stick, "
            "Space = A, Shift = B, E = X, Q = Y, Enter = Start, Esc = Select"
        )
        hint.set_line_wrap(True)
        root.pack_start(hint, False, False, 0)
        self.show_all()

    def _load_token(self) -> None:
        try:
            settings = json.loads(TOKEN_FILE.read_text())
            self.udp.set_token(str(settings.get("token", "")))
        except (OSError, json.JSONDecodeError, TypeError):
            return

    def pair(self, _button: Gtk.Button) -> None:
        host = self.host.get_text().strip()
        code = self.pair_code.get_text().strip()
        if not host or len(code) != 6 or not code.isdigit():
            self.status.set_text("Enter the bridge IP and six-digit code")
            return
        self.status.set_text("Pairing...")
        threading.Thread(
            target=self._pair_request,
            args=(host, code),
            name="pairing-request",
            daemon=True,
        ).start()

    def _pair_request(self, host: str, code: str) -> None:
        try:
            body = json.dumps({"device": "linux-client", "code": code}).encode()
            request = urllib.request.Request(
                f"http://{host}:{PAIRING_PORT}/api/pair",
                data=body,
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urllib.request.urlopen(request, timeout=5) as response:
                result = json.loads(response.read())
            token = str(result["token"])
            TOKEN_FILE.parent.mkdir(parents=True, exist_ok=True)
            descriptor = os.open(TOKEN_FILE, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
            with os.fdopen(descriptor, "w") as handle:
                handle.write(json.dumps({"token": token}, indent=2))
            GLib.idle_add(self._pair_succeeded, host, token)
        except Exception as error:
            GLib.idle_add(self.status.set_text, f"Pairing failed: {error}")

    def _pair_succeeded(self, host: str, token: str) -> bool:
        self.udp.set_host(host)
        self.udp.set_token(token)
        self.status.set_text("Paired. Ready to connect.")
        return False

    def toggle_connection(self, _button: Gtk.Button) -> None:
        if self.state.connected:
            self.state.connected = False
            if self.capture_reader:
                self.capture_reader.stop()
            self.connect_button.set_label("Connect")
            self.status.set_text("Not connected")
            return

        host = self.host.get_text().strip()
        if not host:
            self.status.set_text("Enter a bridge IP address")
            return
        if not self.udp.token:
            self.status.set_text("Pair with the bridge first")
            return
        self.udp.set_host(host)
        self.state.host = host
        self.state.connected = True
        self.connect_button.set_label("Disconnect")
        self.status.set_text(f"Connected to {host}")
        self.udp.send({"type": "hello", "device": "linux", "app_version": "0.1.0"})
        self.capture_reader = MjpegReader(self.image, self.status)
        self.capture_reader.start(
            f"http://{host}:{CAPTURE_PORT}/capture.mjpg", self.udp.token)

    def on_key(
        self,
        _window: Gtk.Window,
        event: Gdk.EventKey,
        pressed: bool,
    ) -> bool:
        if not self.state.connected:
            return False
        key = Gdk.keyval_name(event.keyval)
        if key is None:
            return False

        controls = {
            "space": ("button", "a"),
            "Shift_L": ("button", "b"),
            "e": ("button", "x"),
            "q": ("button", "y"),
            "Return": ("button", "start"),
            "Escape": ("button", "select"),
        }
        axes = {
            "w": ("left_y", -1.0),
            "a": ("left_x", -1.0),
            "s": ("left_y", 1.0),
            "d": ("left_x", 1.0),
            "i": ("right_y", -1.0),
            "j": ("right_x", -1.0),
            "k": ("right_y", 1.0),
            "l": ("right_x", 1.0),
        }
        if key in controls:
            _, control = controls[key]
            self.udp.send({
                "type": "button",
                "control": control,
                "value": 1.0 if pressed else 0.0,
            })
            return True
        if key in axes:
            control, value = axes[key]
            self.udp.send({
                "type": "button",
                "control": control,
                "value": value if pressed else 0.0,
            })
            return True
        return False


def main() -> None:
    window = MuselyWindow()
    window.connect("destroy", Gtk.main_quit)
    Gtk.main()


if __name__ == "__main__":
    main()
