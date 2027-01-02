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
import steam_chat  # noqa: E402


class BridgeTestCase(unittest.TestCase):
    chat_enabled = False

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
            require_pairing=True, verbose=False, enable_chat=self.chat_enabled,
        )
        handler = type(
            "TestHandler", (daemon.BridgeHttpHandler,),
            {"store": self.store, "config": config, "secure_transport": True},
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


class ChatRouteTests(BridgeTestCase):
    chat_enabled = True
    FRIEND = "76561198000000003"

    def setUp(self) -> None:
        super().setUp()
        patcher = mock.patch.object(
            daemon.steam_profile, "friends",
            return_value=[{"steam_id": self.FRIEND, "name": "x", "avatar_url": ""}])
        patcher.start()
        self.addCleanup(patcher.stop)

    def test_messages_and_send_only_work_for_known_friends(self) -> None:
        self.assertEqual(
            self.request("GET", "/api/chat/messages?steam_id=1")[0], 404)
        self.assertEqual(self.request(
            "POST", "/api/chat/send", {"steam_id": "1", "text": "hi"})[0], 404)

    def test_send_passes_text_to_steam(self) -> None:
        with mock.patch.object(daemon.steam_chat, "send",
                               return_value={"ok": True}) as send:
            status, _ = self.request(
                "POST", "/api/chat/send", {"steam_id": self.FRIEND, "text": "hi"})
        self.assertEqual(status, 200)
        send.assert_called_once_with(self.FRIEND, "hi")

    def test_reports_unavailable_when_steam_debug_port_is_down(self) -> None:
        with mock.patch.object(daemon.steam_chat, "messages",
                               side_effect=steam_chat.ChatUnavailable("down")):
            status, _ = self.request(
                "GET", f"/api/chat/messages?steam_id={self.FRIEND}")
        self.assertEqual(status, 503)

    def test_friends_fall_back_to_unknown_status_without_steam_debug_port(self) -> None:
        with mock.patch.object(daemon.steam_chat, "statuses",
                               side_effect=steam_chat.ChatUnavailable("down")):
            _, body = self.request("GET", "/api/friends")
        self.assertEqual(json.loads(body)["friends"][0]["status"], "unknown")

    def test_message_validation(self) -> None:
        self.assertFalse(steam_chat.send(self.FRIEND, "   ")["ok"])
        self.assertFalse(steam_chat.send(self.FRIEND, "x" * 501)["ok"])


class ChatDisabledTests(BridgeTestCase):
    def test_chat_is_off_by_default_even_for_paired_devices(self) -> None:
        token = self.store.pair(self.store.code, "phone", "192.168.1.5")
        headers = {"Authorization": f"Bearer {token}"}
        self.assertEqual(self.request(
            "GET", "/api/chat/messages?steam_id=1", headers=headers)[0], 403)
        self.assertEqual(self.request(
            "POST", "/api/chat/send", {"steam_id": "1", "text": "hi"}, headers)[0], 403)
        info = json.loads(self.request("GET", "/api/info")[1])
        self.assertFalse(info["features"]["chat"])


class AuthRequiredTests(BridgeTestCase):
    def test_sensitive_endpoints_reject_unpaired_clients(self) -> None:
        # Loopback with a matching Host is trusted, so spoof a LAN-style Host.
        headers = {"Host": "192.168.1.10:38129"}
        for method, path in [("GET", "/api/performance"), ("GET", "/api/update/check"),
                             ("POST", "/api/update/apply"), ("POST", "/api/screenshot"),
                             ("GET", "/api/screenshot/latest"), ("GET", "/api/games")]:
            self.assertEqual(self.request(method, path, headers=headers)[0], 401, path)

    def test_info_never_leaks_pairing_code_off_host(self) -> None:
        info = json.loads(self.request(
            "GET", "/api/info", headers={"Host": "192.168.1.10:38129"})[1])
        self.assertNotIn("pairing_code", info)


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


class PlayerSlotTests(BridgeTestCase):
    def pair_two(self):
        for name in ("phone", "tablet"):
            self.store.pair(self.store.code, name)
        return self.store.devices()

    def test_devices_get_the_next_free_player(self) -> None:
        self.assertEqual([d["player"] for d in self.pair_two()], [1, 2])

    def test_player_can_be_changed_but_only_to_1_to_4(self) -> None:
        devices = self.pair_two()
        self.assertTrue(self.store.set_player(devices[0]["id"], 4))
        self.assertEqual(self.store.player_for(devices[0]["id"]), 4)
        self.assertFalse(self.store.set_player(devices[0]["id"], 5))
        self.assertFalse(self.store.set_player("unknown", 2))

    def test_local_api_sets_player_and_rejects_bad_input(self) -> None:
        device = self.pair_two()[1]
        self.assertEqual(self.request(
            "POST", "/api/devices/player", {"id": device["id"], "player": 3})[0], 200)
        self.assertEqual(self.store.player_for(device["id"]), 3)
        self.assertEqual(self.request(
            "POST", "/api/devices/player", {"id": device["id"], "player": "2"})[0], 400)

    def test_each_player_drives_its_own_pad(self) -> None:
        devices = self.pair_two()
        config = daemon.BridgeConfig("127.0.0.1", 0, 0, "t", False, False)
        first, made = mock.Mock(), []
        protocol = daemon.PacketProtocol(
            self.store, config, first, gamepad_factory=lambda: made.append(mock.Mock()) or made[-1])
        self.assertIs(protocol._gamepad_for(devices[0]["id"]), first)
        second = protocol._gamepad_for(devices[1]["id"])
        self.assertIsNot(second, first)
        self.assertIs(protocol._gamepad_for(devices[1]["id"]), second)
        self.assertEqual(len(made), 1)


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

    def test_hotkeys_use_the_virtual_keyboard_first(self) -> None:
        presses = []

        class FakeKeyboard:
            def _open(self):
                return object()

            def set_key(self, key, pressed):
                presses.append((key, pressed))

        runner = daemon.ActionRunner(FakeKeyboard())
        self.addCleanup(runner._executor.shutdown)
        runner.KEY_HOLD_SECONDS = 0
        with mock.patch.object(daemon.subprocess, "run") as run:
            runner._run("steam_menu")
        run.assert_not_called()
        self.assertEqual(presses, [("shift", True), ("tab", True), ("tab", False), ("shift", False)])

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


class CurrentSessionTests(unittest.TestCase):
    def session(self, ps_output, manifests):
        result = mock.Mock(stdout=ps_output)
        with mock.patch.object(daemon.subprocess, "run", return_value=result), \
                mock.patch.object(daemon.games, "steamapps_dirs", return_value=[]), \
                mock.patch.object(daemon.games, "installed_games", return_value=manifests):
            return daemon.current_session()

    def test_proton_path_alone_is_not_a_running_game(self):
        ps = "/home/u/.steam/steamapps/common/Proton 11.0/proton run"
        self.assertFalse(self.session(ps, []).get("running"))


class SteamScreenshotTests(unittest.TestCase):
    def test_lists_newest_first_and_rejects_bad_ids(self):
        import os
        import shots
        import tempfile
        from pathlib import Path
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp) / "1462040" / "screenshots"
            (folder / "thumbnails").mkdir(parents=True)
            old, new = folder / "a.jpg", folder / "b.jpg"
            old.write_bytes(b"1")
            new.write_bytes(b"22")
            os.utime(old, (1000, 1000))
            os.utime(new, (2000, 2000))
            (folder / "notes.txt").write_text("x")
            ids = [item["id"] for item in shots.list_screenshots(Path(tmp))]
            self.assertEqual(ids, ["1462040/b.jpg", "1462040/a.jpg"])
            self.assertEqual(shots.screenshot_path("1462040/a.jpg", Path(tmp)), old)
            self.assertIsNone(shots.screenshot_path("1462040/../../etc/passwd", Path(tmp)))
            self.assertIsNone(shots.screenshot_path("../x/a.jpg", Path(tmp)))


if __name__ == "__main__":
    unittest.main()
