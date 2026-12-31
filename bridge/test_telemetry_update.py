import hashlib
import io
import sys
import tarfile
import tempfile
import time
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import telemetry  # noqa: E402
import update_checker  # noqa: E402


class TelemetryTests(unittest.TestCase):
    def test_cpu_percent_from_proc_stat(self) -> None:
        before = telemetry.cpu_times("cpu  100 0 100 700 100 0 0 0\n")
        after = telemetry.cpu_times("cpu  200 0 200 800 100 0 0 0\n")
        self.assertEqual(telemetry.cpu_percent(before, after), 66.7)

    def test_ram_percent(self) -> None:
        self.assertEqual(
            telemetry.ram_percent("MemTotal: 1000 kB\nMemFree: 1 kB\nMemAvailable: 250 kB\n"), 75.0)

    def test_nvidia_smi_output(self) -> None:
        self.assertEqual(telemetry.parse_nvidia_smi("61, 87, 4096, 8192\n"),
                         {"gpu_temp": 61.0, "gpu": 87.0, "vram": 50.0})

    def test_cpu_temp_prefers_tctl(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            hwmon = Path(directory) / "hwmon3"
            hwmon.mkdir()
            (hwmon / "name").write_text("k10temp\n")
            (hwmon / "temp1_label").write_text("Tctl\n")
            (hwmon / "temp1_input").write_text("54250\n")
            self.assertEqual(telemetry.hwmon_cpu_temp(Path(directory)), 54.2)

    def test_mangohud_fps_reads_latest_row_and_ignores_stale_logs(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "game.csv"
            log.write_text("os,cpu,gpu\nlinux,x,y\nfps,frametime,cpu_load\n"
                           "58.0,17.2,10\n61.5,16.3,11\n")
            self.assertEqual(telemetry.mangohud_fps([Path(directory)]), 58.0)
            self.assertIsNone(telemetry.mangohud_fps([Path(directory)], now=time.time() + 60))
        self.assertIsNone(telemetry.mangohud_fps([Path("/nonexistent")]))

    def test_sampler_returns_history(self) -> None:
        sampler = telemetry.Sampler(gpu_probe=lambda: {"gpu": 5.0}, fps_probe=lambda: 60.0)
        reading = sampler.sample()
        self.assertEqual((reading["gpu"], reading["fps"]), (5.0, 60.0))


class UpdateTests(unittest.TestCase):
    def test_newest_published_release_wins_and_drafts_are_ignored(self) -> None:
        releases = [{"tag_name": "v0.1.9", "draft": False},
                    {"tag_name": "v0.3.0", "draft": True},
                    {"tag_name": "v0.2.0", "draft": False, "prerelease": True}]
        self.assertEqual(update_checker.pick_release(releases)["tag_name"], "v0.2.0")

    def test_checksum_must_match(self) -> None:
        data = b"bundle"
        good = f"{hashlib.sha256(data).hexdigest()}  bundle.tar.gz\n"
        update_checker.verify_bundle(data, "bundle.tar.gz", good)
        with self.assertRaises(update_checker.UpdateError):
            update_checker.verify_bundle(b"tampered", "bundle.tar.gz", good)
        with self.assertRaises(update_checker.UpdateError):
            update_checker.verify_bundle(data, "other.tar.gz", good)

    def test_downloads_outside_project_releases_are_refused(self) -> None:
        with self.assertRaises(update_checker.UpdateError):
            update_checker._fetch("https://evil.example/MuselyBridge.tar.gz", 10)
        with self.assertRaises(update_checker.UpdateError):
            update_checker._fetch("http://github.com/cwhite1337-crypto/musely-steam-gamepad/releases/download/x", 10)

    def test_extraction_blocks_path_traversal_and_needs_installer(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            archive = Path(directory) / "evil.tar.gz"
            with tarfile.open(archive, "w:gz") as tar:
                info = tarfile.TarInfo("../escape.txt")
                info.size = 1
                tar.addfile(info, io.BytesIO(b"x"))
            target = Path(directory) / "out"
            target.mkdir()
            with self.assertRaises(Exception):
                update_checker.extract_bundle(archive, target)
            self.assertFalse((Path(directory) / "escape.txt").exists())


if __name__ == "__main__":
    unittest.main()
