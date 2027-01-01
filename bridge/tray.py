"""System tray icon for the Musely bridge.

Right-click it to see the pairing code, copy it, or open the log. It reads the code
from the bridge on this PC, so it never needs the log file. Optional: without pystray
or a desktop tray the bridge runs normally.
"""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import urllib.request
import webbrowser
from pathlib import Path

API = "http://127.0.0.1:38129"
INFO_URL = f"{API}/api/info"
LOG_FILE = Path.home() / ".local/state/musely/bridge.log"


def pairing_code() -> str:
    try:
        with urllib.request.urlopen(INFO_URL, timeout=2) as reply:
            return str(json.load(reply).get("pairing_code") or "")
    except (OSError, ValueError):
        return ""


def paired_devices() -> list[dict]:
    try:
        with urllib.request.urlopen(f"{API}/api/devices", timeout=2) as reply:
            return list(json.load(reply).get("devices", []))
    except (OSError, ValueError):
        return []


def set_player(device_id: str, player: int) -> None:
    request = urllib.request.Request(
        f"{API}/api/devices/player",
        data=json.dumps({"id": device_id, "player": player}).encode(),
        headers={"Content-Type": "application/json"}, method="POST")
    try:
        urllib.request.urlopen(request, timeout=2).close()
    except OSError:
        pass


def _icon_image():
    from PIL import Image, ImageDraw

    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.ellipse((2, 2, 62, 62), fill=(27, 40, 56, 255), outline=(102, 192, 244, 255), width=4)
    draw.polygon([(24, 18), (24, 46), (48, 32)], fill=(102, 192, 244, 255))
    return image


def _copy(text: str) -> bool:
    candidates = [["clip"]] if sys.platform == "win32" else [
        ["wl-copy"], ["xclip", "-selection", "clipboard"], ["xsel", "-ib"]]
    for command in candidates:
        if shutil.which(command[0]):
            try:
                subprocess.run(command, input=text.encode(), check=True, timeout=3)
                return True
            except (OSError, subprocess.SubprocessError):
                continue
    return False


def _message(icon, text: str) -> None:
    """Show a message that stays until dismissed where a dialog tool exists."""
    for command in (["kdialog", "--title", "Musely", "--msgbox", text],
                    ["zenity", "--info", "--title=Musely", f"--text={text}"]):
        if shutil.which(command[0]):
            subprocess.Popen(command)
            return
    icon.notify(text, "Musely")


def build_icon():
    import pystray

    def show(icon, _item=None):
        code = pairing_code()
        _message(icon, f"Pairing code: {code}\nEnter it in the Musely app on your phone."
                 if code else "The Musely bridge is not running yet.")

    def copy(icon, _item=None):
        code = pairing_code()
        if not code:
            icon.notify("The Musely bridge is not running yet.", "Musely")
        elif _copy(code):
            icon.notify("Pairing code copied.", "Musely")
        else:
            show(icon)

    def open_log(_icon, _item=None):
        if sys.platform == "win32":
            os.startfile(str(LOG_FILE))  # noqa: S606
        else:
            subprocess.Popen(["xdg-open", str(LOG_FILE)])

    def device_menu(device: dict) -> "pystray.Menu":
        def chooser(player: int):
            return pystray.MenuItem(
                f"Player {player}",
                lambda _icon, _item: set_player(device["id"], player),
                checked=lambda _item: _current_player(device["id"]) == player,
                radio=True)
        return pystray.Menu(*(chooser(player) for player in range(1, 5)))

    def _current_player(device_id: str) -> int:
        for device in paired_devices():
            if device.get("id") == device_id:
                return int(device.get("player") or 1)
        return 1

    def devices_items():
        devices = paired_devices()
        if not devices:
            yield pystray.MenuItem("No paired devices", None, enabled=False)
        for device in devices:
            yield pystray.MenuItem(
                f"{device.get('device') or 'Device'} — Player {device.get('player') or 1}",
                device_menu(device))

    menu = pystray.Menu(
        pystray.MenuItem(lambda _item: f"Pairing code: {pairing_code() or '—'}", show, default=True),
        pystray.MenuItem("Copy pairing code", copy),
        pystray.MenuItem("Controllers", pystray.Menu(devices_items)),
        pystray.MenuItem("Open log", open_log, visible=sys.platform != "win32" or LOG_FILE.exists()),
        pystray.MenuItem("Quit tray icon", lambda icon, _item: icon.stop()),
    )
    return pystray.Icon("musely-bridge", _icon_image(), "Musely bridge", menu)


def _tolerate_missing_notifier() -> None:
    """Keep the tray alive on desktops with no notification service.

    pystray's notifier blocks for ~25 s and then aborts the whole icon when
    org.freedesktop.Notifications has no owner; notifications then simply no-op.
    """
    try:
        from pystray._util import notify_dbus
    except Exception:
        return
    original = notify_dbus.Notifier

    class Notifier(original):
        def __init__(self):
            from gi.repository import Gio, GLib
            bus = Gio.bus_get_sync(Gio.BusType.SESSION, None)
            owned = bus.call_sync(
                "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
                "NameHasOwner", GLib.Variant("(s)", (notify_dbus.DESTINATION,)),
                None, Gio.DBusCallFlags.NONE, 2000, None).unpack()[0]
            self._notify = None
            self._nid = 0
            if owned:
                super().__init__()

        def notify(self, *args):
            if self._notify is not None:
                try:
                    super().notify(*args)
                except Exception:
                    pass

        def hide(self):
            if self._notify is not None:
                super().hide()

    notify_dbus.Notifier = Notifier


def main() -> None:
    _tolerate_missing_notifier()
    try:
        icon = build_icon()
    except Exception as error:
        print(f"Tray icon unavailable: {error}")
        return
    try:
        icon.run()
    except Exception as error:
        print(f"Tray icon stopped: {error}")


if __name__ == "__main__":
    main()
