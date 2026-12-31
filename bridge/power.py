"""Sleep and reboot for the PC, plus the network address the phone needs to wake it.

A sleeping PC cannot answer HTTP, so waking is a Wake-on-LAN packet sent by the
phone to the MAC address reported here while the PC was still awake.
"""

from __future__ import annotations

import re
import subprocess
import sys
import threading
import uuid
from pathlib import Path
from typing import Any

ACTIONS = ("sleep", "reboot")
MAC_PATTERN = re.compile(r"^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")
COMMANDS = {
    "linux": {"sleep": ["systemctl", "suspend"], "reboot": ["systemctl", "reboot"]},
    "win32": {"sleep": ["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"],
              "reboot": ["shutdown", "/r", "/t", "5"]},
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


def _run(command: list[str]) -> None:
    try:
        subprocess.run(command, check=False, timeout=15,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except (OSError, subprocess.SubprocessError):
        pass
