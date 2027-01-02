"""Transport security: a self-signed TLS identity and authenticated UDP packets.

The HTTPS API uses a certificate the phone pins when it pairs. Input packets
are AES-256-GCM encrypted with a per-device key handed out during pairing, so
nothing on the wire can be read, forged or replayed.
"""

from __future__ import annotations

import datetime
import hashlib
import json
import os
import ssl
import threading
import time
from pathlib import Path
from typing import Any

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.x509.oid import NameOID

import auth

TLS_DIR = auth.CONFIG_DIR / "tls"
CERT_FILE = TLS_DIR / "bridge.crt"
KEY_FILE = TLS_DIR / "bridge.key"
REPLAY_STATE_FILE = auth.CONFIG_DIR / "udp-replay.json"

MAGIC = b"MG2"
HEADER_LENGTH = len(MAGIC) + 8 + 8
KEY_ID_LENGTH = 8
REPLAY_WINDOW = 64


def ensure_certificate(directory: Path | None = None) -> tuple[Path, Path]:
    """Create the bridge's TLS identity on first run and reuse it afterwards."""
    cert_file = (directory / "bridge.crt") if directory else CERT_FILE
    key_file = (directory / "bridge.key") if directory else KEY_FILE
    if cert_file.exists() and key_file.exists():
        return cert_file, key_file
    cert_file.parent.mkdir(parents=True, exist_ok=True)
    key = ec.generate_private_key(ec.SECP256R1())
    name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Musely Bridge")])
    now = datetime.datetime.now(datetime.timezone.utc)
    certificate = (
        x509.CertificateBuilder()
        .subject_name(name)
        .issuer_name(name)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - datetime.timedelta(days=1))
        .not_valid_after(now + datetime.timedelta(days=3650))
        .sign(key, hashes.SHA256())
    )
    descriptor = os.open(key_file, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(descriptor, "wb") as handle:
        handle.write(key.private_bytes(
            serialization.Encoding.PEM,
            serialization.PrivateFormat.PKCS8,
            serialization.NoEncryption(),
        ))
    cert_file.write_bytes(certificate.public_bytes(serialization.Encoding.PEM))
    return cert_file, key_file


def certificate_fingerprint(cert_file: Path) -> str:
    certificate = x509.load_pem_x509_certificate(cert_file.read_bytes())
    return hashlib.sha256(certificate.public_bytes(serialization.Encoding.DER)).hexdigest()


def server_context(cert_file: Path, key_file: Path) -> ssl.SSLContext:
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(cert_file, key_file)
    return context


def new_udp_credentials() -> tuple[str, str]:
    """A random key id and a random 256-bit packet key, both hex encoded."""
    return os.urandom(KEY_ID_LENGTH).hex(), os.urandom(32).hex()


def seal(key: bytes, key_id: bytes, counter: int, plaintext: bytes) -> bytes:
    header = MAGIC + key_id + counter.to_bytes(8, "big")
    nonce = b"\0\0\0\0" + header[-8:]
    return header + AESGCM(key).encrypt(nonce, plaintext, header)


DOWNLINK_MAGIC = b"MR2"


def seal_downlink(cipher: AESGCM, key_id: bytes, counter: int, plaintext: bytes) -> bytes:
    """Bridge-to-phone packet. The nonce prefix differs from phone packets, so a key never repeats a nonce."""
    header = DOWNLINK_MAGIC + key_id + counter.to_bytes(8, "big")
    return header + cipher.encrypt(b"\x01\0\0\0" + header[-8:], plaintext, header)


def parse_header(data: bytes) -> tuple[bytes, int] | None:
    if len(data) <= HEADER_LENGTH + 16 or not data.startswith(MAGIC):
        return None
    start = len(MAGIC)
    return data[start:start + KEY_ID_LENGTH], int.from_bytes(data[start + KEY_ID_LENGTH:HEADER_LENGTH], "big")


def open_packet(cipher: AESGCM, data: bytes) -> bytes | None:
    header = data[:HEADER_LENGTH]
    try:
        return cipher.decrypt(b"\0\0\0\0" + header[-8:], data[HEADER_LENGTH:], header)
    except Exception:
        return None


class ReplayGuard:
    """Per-key sliding window that rejects repeated or very old packet counters.

    The highest accepted counter is saved every few seconds so a bridge restart
    does not reopen the window for packets captured earlier.
    """

    SAVE_INTERVAL = 5.0

    def __init__(self, state_file: Path | None = REPLAY_STATE_FILE) -> None:
        self._state_file = state_file
        self._highest: dict[str, int] = {}
        self._seen: dict[str, int] = {}
        self._dirty = False
        self._last_save = 0.0
        self._lock = threading.Lock()
        if state_file is not None:
            try:
                saved = json.loads(state_file.read_text())
                self._highest = {str(k): int(v) for k, v in saved.items()}
                self._seen = {k: (1 << REPLAY_WINDOW) - 1 for k in self._highest}
            except (OSError, ValueError, AttributeError):
                pass

    def accept(self, key_id: bytes, counter: int) -> bool:
        name = key_id.hex()
        with self._lock:
            highest = self._highest.get(name)
            if highest is None or counter > highest:
                shift = counter - highest if highest is not None else REPLAY_WINDOW
                mask = ((self._seen.get(name, 0) << shift) | 1) & ((1 << REPLAY_WINDOW) - 1) \
                    if shift < REPLAY_WINDOW else 1
                self._seen[name] = mask
                self._highest[name] = counter
                self._dirty = True
                self._save_if_due()
                return True
            offset = highest - counter
            if offset >= REPLAY_WINDOW:
                return False
            bit = 1 << offset
            if self._seen.get(name, 0) & bit:
                return False
            self._seen[name] = self._seen.get(name, 0) | bit
            return True

    def _save_if_due(self) -> None:
        now = time.monotonic()
        if self._state_file is None or not self._dirty or now - self._last_save < self.SAVE_INTERVAL:
            return
        self._last_save = now
        self._dirty = False
        try:
            self._state_file.parent.mkdir(parents=True, exist_ok=True)
            temporary = self._state_file.with_suffix(".tmp")
            descriptor = os.open(temporary, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
            with os.fdopen(descriptor, "w") as handle:
                handle.write(json.dumps(self._highest))
            os.replace(temporary, self._state_file)
        except OSError:
            pass


def load_cipher_table(tokens: dict[str, dict[str, Any]]) -> dict[bytes, AESGCM]:
    table: dict[bytes, AESGCM] = {}
    for entry in tokens.values():
        try:
            table[bytes.fromhex(entry["key_id"])] = AESGCM(bytes.fromhex(entry["udp_key"]))
        except (KeyError, ValueError, TypeError):
            continue
    return table
