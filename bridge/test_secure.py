import asyncio
import http.client
import json
import socket
import ssl
import statistics
import tempfile
import threading
import time
import unittest
from pathlib import Path
from unittest import mock

import auth
import daemon
import secure


def make_config(**overrides):
    values = dict(host="127.0.0.1", udp_port=0, http_port=0, name="t",
                  require_pairing=True, verbose=False)
    values.update(overrides)
    return daemon.BridgeConfig(**values)


class SecureTestCase(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.directory = Path(directory.name)
        patcher = mock.patch.object(auth, "PAIRING_FILE", self.directory / "paired.json")
        patcher.start()
        self.addCleanup(patcher.stop)
        self.store = daemon.PairingStore()


class UdpEncryptionTests(SecureTestCase):
    def pair(self):
        token = self.store.pair(self.store.code, "phone", "10.0.0.2")
        key_id, key = self.store.udp_credentials(token)
        return bytes.fromhex(key_id), bytes.fromhex(key)

    def protocol(self, **config):
        protocol = daemon.PacketProtocol(self.store, make_config(**config))
        protocol.replay_guard = secure.ReplayGuard(None)
        return protocol

    def test_sealed_packet_round_trips_and_hides_content(self) -> None:
        key_id, key = self.pair()
        payload = json.dumps({"type": "button", "control": "a", "value": 1}).encode()
        packet = secure.seal(key, key_id, 1, payload)
        self.assertNotIn(b"button", packet)
        decoded = self.protocol()._decode(packet, ("10.0.0.2", 1))
        self.assertEqual(decoded[0]["control"], "a")

    def test_tampered_replayed_and_unknown_packets_are_dropped(self) -> None:
        key_id, key = self.pair()
        protocol = self.protocol()
        packet = secure.seal(key, key_id, 5, b'{"type":"reset"}')
        self.assertIsNotNone(protocol._decode(packet, None))
        self.assertIsNone(protocol._decode(packet, None))
        flipped = bytearray(secure.seal(key, key_id, 6, b'{"type":"reset"}'))
        flipped[-1] ^= 1
        self.assertIsNone(protocol._decode(bytes(flipped), None))
        self.assertIsNone(protocol._decode(secure.seal(key, b"\0" * 8, 7, b"{}"), None))

    def test_reordered_packets_inside_the_window_are_accepted_once(self) -> None:
        guard = secure.ReplayGuard(None)
        key_id = b"\1" * 8
        self.assertTrue(guard.accept(key_id, 10))
        self.assertTrue(guard.accept(key_id, 8))
        self.assertFalse(guard.accept(key_id, 8))
        self.assertFalse(guard.accept(key_id, 10 - secure.REPLAY_WINDOW))

    def test_replay_state_survives_restart(self) -> None:
        state = self.directory / "replay.json"
        guard = secure.ReplayGuard(state)
        guard.accept(b"\2" * 8, 100)
        guard._last_save = 0.0
        guard.accept(b"\2" * 8, 101)
        self.assertFalse(secure.ReplayGuard(state).accept(b"\2" * 8, 101))

    def test_plaintext_input_is_refused_unless_legacy_is_enabled(self) -> None:
        token = self.store.pair(self.store.code, "phone", "10.0.0.2")
        data = json.dumps({"type": "reset", "token": token}).encode()
        self.assertIsNone(self.protocol()._decode(data, None))
        self.assertIsNotNone(self.protocol(allow_legacy_plaintext=True)._decode(data, None))

    def test_pairings_without_keys_are_retired(self) -> None:
        auth.save_tokens({auth.hash_token("old"): {"device": "old"}})
        self.assertFalse(daemon.PairingStore().verify("old"))


class TlsApiTests(SecureTestCase):
    def setUp(self) -> None:
        super().setUp()
        cert, key = secure.ensure_certificate(self.directory)
        self.fingerprint = secure.certificate_fingerprint(cert)
        config = make_config()
        handler = type("H", (daemon.BridgeHttpHandler,), {
            "store": self.store, "config": config, "secure_transport": True})
        self.server = daemon.SecureHTTPServer(
            ("127.0.0.1", 0), handler, secure.server_context(cert, key))
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.port = self.server.server_address[1]
        plain = type("P", (daemon.BridgeHttpHandler,), {"store": self.store, "config": config})
        self.plain = daemon.LocalHTTPServer(("127.0.0.1", 0), plain)
        threading.Thread(target=self.plain.serve_forever, daemon=True).start()
        self.addCleanup(self.plain.server_close)
        self.addCleanup(self.plain.shutdown)

    def connection(self):
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
        context.check_hostname = False
        context.verify_mode = ssl.CERT_NONE
        return http.client.HTTPSConnection("127.0.0.1", self.port, context=context, timeout=5)

    def test_pairing_over_tls_returns_keys_and_certificate_is_stable(self) -> None:
        connection = self.connection()
        connection.request("POST", "/api/pair", json.dumps({"code": self.store.code, "device": "t"}))
        reply = json.loads(connection.getresponse().read())
        self.assertEqual(len(bytes.fromhex(reply["udp_key"])), 32)
        der = ssl.PEM_cert_to_DER_cert(ssl.get_server_certificate(("127.0.0.1", self.port)))
        import hashlib
        self.assertEqual(hashlib.sha256(der).hexdigest(), self.fingerprint)
        connection.request("GET", "/api/session", headers={"Authorization": "Bearer " + reply["token"]})
        self.assertEqual(connection.getresponse().status, 200)
        self.assertEqual(secure.ensure_certificate(self.directory), secure.ensure_certificate(self.directory))

    def test_plain_http_serves_info_but_refuses_pairing_and_data(self) -> None:
        port = self.plain.server_address[1]
        for method, path in (("GET", "/api/info"), ("POST", "/api/pair"), ("GET", "/api/session")):
            connection = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
            connection.request(method, path, "{}" if method == "POST" else None,
                               {"Host": "192.168.1.10:38129"})
            status = connection.getresponse().status
            self.assertEqual(status, 200 if path == "/api/info" else 426, path)

    def test_latency_of_encrypted_transport(self) -> None:
        """Encryption must stay far below anything a player can feel (one 60 Hz frame is 16.7 ms)."""
        token = self.store.pair(self.store.code, "phone", "10.0.0.2")
        key_id, key = (bytes.fromhex(v) for v in self.store.udp_credentials(token))
        payload = json.dumps({"type": "button", "control": "a", "value": 1}).encode()
        count = 2000
        start = time.perf_counter()
        for counter in range(count):
            secure.seal(key, key_id, counter, payload)
        seal_us = (time.perf_counter() - start) / count * 1e6
        protocol = daemon.PacketProtocol(self.store, make_config())
        protocol.replay_guard = secure.ReplayGuard(None)
        packets = [secure.seal(key, key_id, counter, payload) for counter in range(count)]
        start = time.perf_counter()
        for packet in packets:
            protocol._decode(packet, None)
        open_us = (time.perf_counter() - start) / count * 1e6

        connection = self.connection()
        headers = {"Authorization": "Bearer " + token}
        path = "/api/devices"
        connection.request("GET", path, headers=headers)
        connection.getresponse().read()
        reused = []
        for _ in range(30):
            start = time.perf_counter()
            connection.request("GET", path, headers=headers)
            connection.getresponse().read()
            reused.append((time.perf_counter() - start) * 1000)
        fresh = []
        for _ in range(15):
            start = time.perf_counter()
            single = self.connection()
            single.request("GET", path, headers=headers)
            single.getresponse().read()
            single.close()
            fresh.append((time.perf_counter() - start) * 1000)
        print(f"\nlatency: seal {seal_us:.1f} us, open+replay {open_us:.1f} us, "
              f"HTTPS reused {statistics.median(reused):.2f} ms, "
              f"HTTPS new connection {statistics.median(fresh):.2f} ms")
        self.assertLess(seal_us + open_us, 500)


class DownlinkTests(unittest.TestCase):
    def test_phone_can_open_a_downlink_packet_and_nonces_differ(self) -> None:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        import secure
        key, key_id = b"k" * 32, b"12345678"
        cipher = AESGCM(key)
        down = secure.seal_downlink(cipher, key_id, 5, b"rumble")
        up = secure.seal(key, key_id, 5, b"rumble")
        self.assertTrue(down.startswith(b"MR2"))
        header = down[:secure.HEADER_LENGTH]
        self.assertEqual(cipher.decrypt(b"\x01\0\0\0" + header[-8:], down[secure.HEADER_LENGTH:], header), b"rumble")
        self.assertNotEqual(down[secure.HEADER_LENGTH:], up[secure.HEADER_LENGTH:])
        self.assertIsNone(secure.open_packet(cipher, down))


if __name__ == "__main__":
    unittest.main()
