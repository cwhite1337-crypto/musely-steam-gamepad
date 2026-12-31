import http.client
import json
import sys
import tempfile
import threading
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import auth  # noqa: E402
import daemon  # noqa: E402


class BridgeTestCase(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        pairing_file = Path(directory.name) / "paired-devices.json"
        patcher = mock.patch.object(auth, "PAIRING_FILE", pairing_file)
        patcher.start()
        self.addCleanup(patcher.stop)

        self.store = daemon.PairingStore()
        config = daemon.BridgeConfig(
            host="127.0.0.1", udp_port=0, http_port=0, name="test",
            require_pairing=True, verbose=False,
        )
        handler = type(
            "TestHandler", (daemon.BridgeHttpHandler,),
            {"store": self.store, "config": config},
        )
        self.server = daemon.LocalHTTPServer(("127.0.0.1", 0), handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.port = self.server.server_address[1]

    def request(self, method, path, body=None, headers=None):
        connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        payload = json.dumps(body) if body is not None else None
        connection.request(method, path, payload, headers or {})
        response = connection.getresponse()
        data = response.read()
        connection.close()
        return response.status, data


class PairingTests(BridgeTestCase):
    def test_wrong_codes_are_rate_limited_then_blocked(self) -> None:
        wrong = "000000" if self.store.code != "000000" else "111111"
        statuses = [
            self.request("POST", "/api/pair", {"code": wrong})[0] for _ in range(7)
        ]
        self.assertEqual(statuses[:5], [403] * 5)
        self.assertEqual(statuses[5:], [429, 429])
        status, _ = self.request("POST", "/api/pair", {"code": self.store.code})
        self.assertEqual(status, 429)

    def test_paired_token_is_persisted_and_verifiable(self) -> None:
        status, body = self.request(
            "POST", "/api/pair", {"code": self.store.code, "device": "phone"})
        self.assertEqual(status, 200)
        token = json.loads(body)["token"]
        self.assertTrue(self.store.verify(token))
        self.assertTrue(auth.is_paired(token))
        self.assertFalse(auth.is_paired("not-a-token"))

    def test_non_ascii_or_oversized_pairing_input_is_rejected(self) -> None:
        self.assertEqual(self.request("POST", "/api/pair", {"code": "é"})[0], 403)
        self.assertEqual(
            self.request("POST", "/api/pair", {"code": "1" * 10000})[0], 400)

    def test_code_rotates_after_repeated_failures_across_sources(self) -> None:
        original = self.store.code
        for index in range(self.store.ROTATE_AFTER_FAILURES):
            self.store.pair("x", "d", source=f"10.0.0.{index}")
        self.assertNotEqual(self.store.code, original)


class AuthorizationTests(BridgeTestCase):
    def test_info_exposes_pairing_code_only_to_local_requests(self) -> None:
        _, body = self.request("GET", "/api/info")
        self.assertEqual(json.loads(body)["pairing_code"], self.store.code)
        _, body = self.request("GET", "/api/info", headers={"Host": "evil.example"})
        self.assertNotIn("pairing_code", json.loads(body))

    def test_remote_style_requests_need_a_paired_token(self) -> None:
        rebound = {"Host": "evil.example"}
        for path in ("/api/session", "/api/devices", "/api/screenshot/latest"):
            self.assertEqual(self.request("GET", path, headers=rebound)[0], 401)
        self.assertEqual(
            self.request("POST", "/api/screenshot", headers=rebound)[0], 401)

        token = self.store.pair(self.store.code, "phone", "10.0.0.2")
        headers = {"Host": "evil.example", "Authorization": f"Bearer {token}"}
        self.assertEqual(self.request("GET", "/api/session", headers=headers)[0], 200)


class ActionRunnerTests(unittest.TestCase):
    def setUp(self) -> None:
        self.runner = daemon.ActionRunner()
        self.addCleanup(self.runner._executor.shutdown)

    def test_unknown_actions_are_ignored(self) -> None:
        with mock.patch.object(self.runner._executor, "submit") as submit:
            self.runner.submit("rm -rf /")
            self.runner.submit(None)
        submit.assert_not_called()

    def test_repeated_actions_are_debounced(self) -> None:
        with mock.patch.object(self.runner._executor, "submit") as submit:
            self.runner.submit("steam_menu")
            self.runner.submit("steam_menu")
            self.runner.submit("screenshot")
        self.assertEqual(submit.call_count, 2)

    def test_falls_through_every_input_method_until_one_works(self) -> None:
        tools = {"xdotool": "/bin/xdotool", "wtype": "/bin/wtype", "steam": "/bin/steam"}
        calls = []

        def fake_run(command, **_kwargs):
            calls.append(command[0])
            if command[0] != "/bin/steam":
                raise OSError("unsupported")

        with mock.patch.object(daemon.shutil, "which", tools.get), \
                mock.patch.object(daemon.subprocess, "run", fake_run):
            self.runner._run("steam_menu")
        self.assertEqual(calls, ["/bin/xdotool", "/bin/wtype", "/bin/steam"])

    def test_screenshot_has_no_steam_uri_fallback(self) -> None:
        with mock.patch.object(daemon.shutil, "which", {"steam": "/bin/steam"}.get), \
                mock.patch.object(self.runner, "_find_xdotool", return_value=None):
            self.assertEqual(self.runner._commands("screenshot"), [])


class ScreenshotTests(unittest.TestCase):
    def test_uses_installed_tools_in_preference_order(self) -> None:
        tools = {"grim": "/bin/grim", "spectacle": "/bin/spectacle"}
        with mock.patch.object(daemon.shutil, "which", tools.get):
            commands = daemon.screenshot_commands(Path("/tmp/shot.png"))
        self.assertEqual([command[0] for command in commands],
                         ["/bin/spectacle", "/bin/grim"])
        self.assertEqual(commands[1], ["/bin/grim", "/tmp/shot.png"])


if __name__ == "__main__":
    unittest.main()
