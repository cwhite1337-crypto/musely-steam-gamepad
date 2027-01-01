"""Sleep and reboot for the PC, plus the network address the phone needs to wake it.

A sleeping PC cannot answer HTTP, so waking is a Wake-on-LAN packet sent by the
phone to the MAC address reported here while the PC was still awake.
"""

from __future__ import annotations

import os
import re
import subprocess
import sys
import threading
import uuid
from pathlib import Path
from typing import Any

ACTIONS = ("sleep", "reboot")
MAC_PATTERN = re.compile(r"^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")
_KDE_POWER = "org.kde.Solid.PowerManagement"
_SESSION_CALL = ["dbus-send", "--session", "--type=method_call"]
# Tried in order until one succeeds. systemctl is refused by polkit when the bridge was
# not started from the desktop session, so the desktop's own power service is the fallback.
COMMANDS = {
    "linux": {
        "sleep": [
            ["systemctl", "--no-ask-password", "suspend"],
            _SESSION_CALL + [f"--dest={_KDE_POWER}", "/org/kde/Solid/PowerManagement/Actions/SuspendSession",
                             f"{_KDE_POWER}.Actions.SuspendSession.suspendToRam"],
            _SESSION_CALL + ["--dest=org.gnome.SessionManager", "/org/gnome/SessionManager",
                             "org.gnome.SessionManager.Suspend"],
        ],
        "reboot": [
            ["systemctl", "--no-ask-password", "reboot"],
            _SESSION_CALL + ["--dest=org.kde.Shutdown", "/Shutdown", "org.kde.Shutdown.logoutAndReboot"],
            _SESSION_CALL + ["--dest=org.gnome.SessionManager", "/org/gnome/SessionManager",
                             "org.gnome.SessionManager.Reboot"],
        ],
    },
    "win32": {
        "sleep": [["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"]],
        "reboot": [["shutdown", "/r", "/t", "5"]],
    },
}
ACTION_DELAY_SECONDS = 1.5


def _default_interface() -> str:
    try:
        route = subprocess.run(["ip", "-o", "route", "get", "1.1.1.1"], check=True,
                               capture_output=True, text=True, timeout=2).stdout
    except (OSError, subprocess.SubprocessError):
        return ""
    match = re.search(r"\bdev\s+(\S+)", route)
    return match.group(1) if match else ""


def network() -> dict[str, Any]:
    """MAC of the interface carrying the default route, and whether it is Wi-Fi."""
    interface = _default_interface()
    mac = ""
    wireless = False
    if interface:
        base = Path("/sys/class/net") / interface
        try:
            mac = (base / "address").read_text().strip().lower()
        except OSError:
            mac = ""
        wireless = (base / "wireless").exists()
    if not MAC_PATTERN.match(mac):
        node = uuid.getnode()
        mac = ":".join(f"{(node >> shift) & 0xFF:02x}" for shift in range(40, -1, -8))
    return {"mac": mac, "wireless": wireless}


def info() -> dict[str, Any]:
    platform = "win32" if sys.platform == "win32" else "linux"
    return {**network(), "actions": list(COMMANDS.get(platform, {}))}


def request(action: str) -> dict[str, Any]:
    platform = "win32" if sys.platform == "win32" else "linux"
    command = COMMANDS.get(platform, {}).get(action)
    if action not in ACTIONS or not command:
        return {"ok": False, "error": "unsupported_action"}
    # Reply first; the command may take the network down immediately.
    threading.Timer(ACTION_DELAY_SECONDS, _run, args=(command,)).start()
    return {"ok": True, "action": action}


def _session_environment() -> dict[str, str]:
    environment = os.environ.copy()
    runtime = environment.setdefault("XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}")
    environment.setdefault("DBUS_SESSION_BUS_ADDRESS", f"unix:path={runtime}/bus")
    return environment


def _run(commands: list[list[str]]) -> bool:
    """Run each alternative until one succeeds; report failures instead of hiding them."""
    environment = _session_environment()
    for command in commands:
        try:
            done = subprocess.run(command, check=False, timeout=15, env=environment,
                                  stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True)
        except (OSError, subprocess.SubprocessError):
            continue
        if done.returncode == 0:
            return True
        print(f"Power command failed ({command[0]}): {(done.stderr or '').strip()[:200]}", flush=True)
    print("No power command succeeded", flush=True)
    return False
