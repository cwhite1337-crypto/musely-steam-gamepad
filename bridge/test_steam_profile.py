import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import steam_profile  # noqa: E402

LOGIN = '''"users"
{
\t"76561198000000002"
\t{
\t\t"PersonaName"\t\t"older"
\t\t"timestamp"\t\t"100"
\t}
\t"76561198000000001"
\t{
\t\t"PersonaName"\t\t"newest"
\t\t"timestamp"\t\t"200"
\t}
}
'''

LOCAL = '''"UserLocalConfigStore"
{
\t"friends"
\t{
\t\t"39734273"
\t\t{
\t\t\t"name"\t\t"me"
\t\t\t"avatar"\t\t"aaa"
\t\t}
\t\t"123"
\t\t{
\t\t\t"NameHistory"
\t\t\t{
\t\t\t\t"0"\t\t"zed"
\t\t\t}
\t\t\t"name"\t\t"Zed"
\t\t\t"avatar"\t\t"bbb"
\t\t}
\t\t"456"
\t\t{
\t\t\t"name"\t\t"alice"
\t\t\t"avatar"\t\t"ccc"
\t\t}
\t}
}
'''


class SteamProfileTest(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        (self.root / "config").mkdir()
        (self.root / "config/loginusers.vdf").write_text(LOGIN)
        config = self.root / "userdata/39734273/config"
        config.mkdir(parents=True)
        (config / "localconfig.vdf").write_text(LOCAL)
        patcher = mock.patch.object(steam_profile, "steam_roots", return_value=[self.root])
        patcher.start()
        self.addCleanup(patcher.stop)

    def test_active_user_is_most_recent_login(self) -> None:
        user = steam_profile.active_user()
        self.assertEqual(user["name"], "newest")
        self.assertEqual(user["account_id"], "39734273")

    def test_most_recent_flag_beats_timestamp(self) -> None:
        text = (self.root / "config/loginusers.vdf").read_text().replace(
            '"timestamp"\t\t"200"', '"timestamp"\t\t"200"\n\t\t"MostRecent"\t\t"0"', 1)
        flagged = text.replace('"PersonaName"\t\t"older"', '"PersonaName"\t\t"older"\n\t\t"MostRecent"\t\t"1"')
        (self.root / "config/loginusers.vdf").write_text(flagged)
        self.assertEqual(steam_profile.active_user()["name"], "older")

    def test_profile_and_friends_come_from_local_config(self) -> None:
        self.assertIn("aaa_full.jpg", steam_profile.profile()["avatar_url"])
        self.assertEqual([f["name"] for f in steam_profile.friends()], ["alice", "Zed"])

    def test_open_chat_rejects_non_friends(self) -> None:
        with mock.patch.object(steam_profile.subprocess, "Popen") as popen:
            self.assertEqual(steam_profile.open_chat("1")["error"], "unknown_friend")
            popen.assert_not_called()

    def test_open_chat_launches_steam_uri_for_a_friend(self) -> None:
        friend = steam_profile.friends()[0]["steam_id"]
        with mock.patch.object(steam_profile.subprocess, "Popen") as popen, \
                mock.patch.object(steam_profile.games, "steam_command_for",
                                  side_effect=lambda uri: ["steam", uri]):
            self.assertTrue(steam_profile.open_chat(friend)["ok"])
        self.assertEqual(popen.call_args[0][0], ["steam", f"steam://friends/message/{friend}"])


if __name__ == "__main__":
    unittest.main()
