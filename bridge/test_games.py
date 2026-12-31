import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import games  # noqa: E402


def write_manifest(directory: Path, app_id: str, name: str, flags: str = "4") -> None:
    (directory / f"appmanifest_{app_id}.acf").write_text(
        '"AppState"\n{\n'
        f'\t"appid"\t\t"{app_id}"\n\t"name"\t\t"{name}"\n'
        f'\t"installdir"\t\t"dir{app_id}"\n\t"StateFlags"\t\t"{flags}"\n}}\n'
    )


class InstalledGamesTest(unittest.TestCase):
    def test_lists_only_installed_games_sorted_without_tools(self) -> None:
        with tempfile.TemporaryDirectory() as root:
            steamapps = Path(root)
            write_manifest(steamapps, "20", "zelda")
            write_manifest(steamapps, "10", "Alan Wake")
            write_manifest(steamapps, "30", "Half-Life", flags="1026")
            write_manifest(steamapps, "40", "Proton Experimental")
            write_manifest(steamapps, "50", "Steam Linux Runtime 3.0 (sniper)")
            self.assertEqual(
                games.installed_games([steamapps]),
                [{"app_id": "10", "name": "Alan Wake"},
                 {"app_id": "20", "name": "zelda"}],
            )

    def test_follows_extra_library_folders(self) -> None:
        with tempfile.TemporaryDirectory() as root:
            primary = Path(root) / "primary" / "steamapps"
            extra = Path(root) / "extra" / "steamapps"
            primary.mkdir(parents=True)
            extra.mkdir(parents=True)
            (primary / "libraryfolders.vdf").write_text(
                f'"libraryfolders"\n{{\n"0"\n{{\n"path"\t"{extra.parent}"\n}}\n}}\n')
            self.assertEqual(games.steamapps_dirs((primary,)), [primary, extra])


class RunningGameTest(unittest.TestCase):
    def test_detects_only_reaper_processes(self) -> None:
        table = [
            (1, 0, "/sbin/init"),
            (10, 1, "/x/reaper SteamLaunch AppId=3768760 -- /x/entry"),
            (11, 10, "/x/steamapps/common/Game/game.exe"),
            (12, 1, "sh -c /x/steam-launch-wrapper -- /x/reaper SteamLaunch AppId=3768760 --"),
        ]
        self.assertEqual(games.running_app_ids(table), ["3768760"])

    def test_tree_collects_descendants(self) -> None:
        table = [(1, 0, "a"), (2, 1, "b"), (3, 2, "c"), (4, 0, "other")]
        self.assertEqual(sorted(games._tree([1], table)), [1, 2, 3])


class SwitchGameTest(unittest.TestCase):
    def setUp(self) -> None:
        for name, value in {
            "installed_games": [{"app_id": "10", "name": "Alan Wake"},
                                {"app_id": "20", "name": "Zelda"}],
        }.items():
            patcher = mock.patch.object(games, name, return_value=value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def test_rejects_games_that_are_not_installed(self) -> None:
        with mock.patch.object(games.subprocess, "Popen") as popen:
            self.assertEqual(games.switch_game("999")["error"], "unknown_game")
            popen.assert_not_called()

    def test_closes_running_game_then_launches(self) -> None:
        with mock.patch.object(games, "running_app_ids", return_value=["20"]), \
                mock.patch.object(games, "stop_game", return_value=True) as stop, \
                mock.patch.object(games, "steam_command", return_value=["steam", "uri"]), \
                mock.patch.object(games.subprocess, "Popen") as popen:
            result = games.switch_game("10")
        stop.assert_called_once_with("20")
        popen.assert_called_once()
        self.assertEqual(result["status"], "launching")
        self.assertEqual(result["closed"], ["20"])

    def test_does_not_relaunch_the_running_game(self) -> None:
        with mock.patch.object(games, "running_app_ids", return_value=["10"]), \
                mock.patch.object(games, "stop_game") as stop, \
                mock.patch.object(games.subprocess, "Popen") as popen:
            result = games.switch_game("10")
        self.assertEqual(result["status"], "already_running")
        stop.assert_not_called()
        popen.assert_not_called()

    def test_does_not_launch_when_running_game_will_not_close(self) -> None:
        with mock.patch.object(games, "running_app_ids", return_value=["20"]), \
                mock.patch.object(games, "stop_game", return_value=False), \
                mock.patch.object(games.subprocess, "Popen") as popen:
            result = games.switch_game("10")
        self.assertEqual(result["error"], "could_not_close_running_game")
        popen.assert_not_called()


class LocalArtTest(unittest.TestCase):
    def test_finds_header_hashed_and_rejects_bad_ids(self):
        with tempfile.TemporaryDirectory() as tmp:
            steamapps = Path(tmp) / "steamapps"
            cache = Path(tmp) / "appcache" / "librarycache"
            (cache / "10").mkdir(parents=True)
            (cache / "10" / "header.jpg").write_bytes(b"x")
            (cache / "20" / "hash1").mkdir(parents=True)
            (cache / "20" / "abc123.jpg").write_bytes(b"icon")
            (cache / "20" / "hash1" / "library_header.jpg").write_bytes(b"xx")
            dirs = (steamapps,)
            self.assertEqual(games.local_art("10", dirs).name, "header.jpg")
            self.assertEqual(games.local_art("20", dirs).name, "library_header.jpg")
            self.assertIsNone(games.local_art("30", dirs))
            self.assertIsNone(games.local_art("../10", dirs))


if __name__ == "__main__":
    unittest.main()
