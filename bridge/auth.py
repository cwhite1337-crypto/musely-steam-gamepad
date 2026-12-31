"""Device-token storage and verification shared by the bridge services."""

from __future__ import annotations

import hashlib
import json
import os
import threading
from pathlib import Path
from typing import Any, Mapping

CONFIG_DIR = Path.home() / ".config" / "musely-gamepad"
PAIRING_FILE = CONFIG_DIR / "paired-devices.json"
LOOPBACK_ADDRESSES = {"127.0.0.1", "::1", "::ffff:127.0.0.1"}

_file_lock = threading.Lock()


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def load_tokens(path: Path | None = None) -> dict[str, dict[str, Any]]:
    try:
        data = json.loads((path or PAIRING_FILE).read_text())
    except (OSError, ValueError):
        return {}
    return data if isinstance(data, dict) else {}


def save_tokens(tokens: dict[str, dict[str, Any]], path: Path | None = None) -> None:
    path = path or PAIRING_FILE
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(".tmp")
    descriptor = os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(descriptor, "w") as handle:
        handle.write(json.dumps(tokens, indent=2, sort_keys=True))
    os.replace(temporary, path)


def is_paired(token: str | None, path: Path | None = None) -> bool:
    """Check a token against the pairing file, so separate processes agree."""
    if not token:
        return False
    with _file_lock:
        return hash_token(token) in load_tokens(path)


def bearer_token(headers: Mapping[str, str]) -> str | None:
    value = headers.get("Authorization", "")
    scheme, _, token = value.partition(" ")
    if scheme.lower() == "bearer" and token.strip():
        return token.strip()
    return None


def is_loopback(address: str) -> bool:
    return address in LOOPBACK_ADDRESSES
