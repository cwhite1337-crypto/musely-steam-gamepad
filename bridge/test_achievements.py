import struct
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import achievements  # noqa: E402


def cstr(text):
    return text.encode() + b"\0"


def sub(key, body):
    return b"\x00" + cstr(key) + body + b"\x08"


def text(key, value):
    return b"\x01" + cstr(key) + cstr(value)


def number(key, value):
    return b"\x02" + cstr(key) + struct.pack("<i", value)


def bit(index, name, desc, hidden=0):
    display = sub("name", text("english", name)) + sub("desc", text("english", desc)) + number("hidden", hidden)
    return sub(str(index), text("name", f"ACH_{index}") + sub("display", display))


class AchievementTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        schema = sub("42", sub("stats", sub("1", sub("bits",
                     bit(1, "First", "Do it") + bit(2, "Secret", "Hidden text", 1) + bit(3, "Third", "Last")))))
        (self.dir / "UserGameStatsSchema_42.bin").write_bytes(schema + b"\x08")
        user = sub("cache", sub("1", number("data", 0b1010)
                                + sub("AchievementTimes", number("1", 100) + number("3", 200))))
        (self.dir / "UserGameStats_7_42.bin").write_bytes(user + b"\x08")

    def tearDown(self):
        self.tmp.cleanup()

    def test_progress_and_order(self):
        result = achievements.read_achievements("42", self.dir, "7")
        self.assertEqual((result["unlocked"], result["total"]), (2, 3))
        self.assertEqual([item["name"] for item in result["items"]], ["Third", "First", "Secret"])

    def test_hidden_locked_description_is_blank(self):
        result = achievements.read_achievements("42", self.dir, "7")
        secret = next(item for item in result["items"] if item["name"] == "Secret")
        self.assertEqual(secret["desc"], "")
        self.assertFalse(secret["unlocked"])

    def test_missing_user_file_means_nothing_unlocked(self):
        (self.dir / "UserGameStats_7_42.bin").unlink()
        self.assertEqual(achievements.read_achievements("42", self.dir, "7")["unlocked"], 0)

    def test_rejects_bad_app_id(self):
        self.assertIsNone(achievements.read_achievements("../x", self.dir, "7"))


if __name__ == "__main__":
    unittest.main()
