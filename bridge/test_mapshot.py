import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).parent))

try:
    import numpy as np
    from PIL import Image
    import mapshot
except ImportError:  # optional dependencies
    mapshot = None


@unittest.skipIf(mapshot is None, "numpy/Pillow not installed")
class MapShotTests(unittest.TestCase):
    def test_fit_recovers_scale_and_position(self):
        # 1 px per metre, +X up and +Y right on screen.
        def sample(x, y):
            return {"world": [x, y, 0], "marker": [500 + y / 100.0, 300 - x / 100.0]}

        samples = [sample(-70000, 14000), sample(-68000, 15500)]
        transform = mapshot.fit(samples)
        self.assertIsNotNone(transform)
        px, py = mapshot.to_pixels(transform, -69000, 14750)
        self.assertAlmostEqual(px, 500 + 147.5, delta=1.0)
        self.assertAlmostEqual(py, 300 + 690.0, delta=1.0)

    def test_fit_needs_spread(self):
        near = [{"world": [0, 0, 0], "marker": [10, 10]}, {"world": [50, 50, 0], "marker": [11, 11]}]
        self.assertIsNone(mapshot.fit(near))

    def test_same_view_groups_and_calibrates(self):
        def picture(marker_x):
            rgb = np.zeros((600, 1000, 3), dtype=np.uint8)
            rgb[...] = (9, 31, 60)
            rgb[100:500, 300:340] = (22, 64, 104)
            rgb[250:300, 300:600] = (22, 64, 104)
            image = Image.fromarray(rgb)
            info = {"street": np.asarray(image.convert("L")) > 40, "marker": (marker_x, 275.0),
                    "size": (1000, 600), "rgb": rgb}
            return info

        with tempfile.TemporaryDirectory() as folder:
            with mock.patch.object(mapshot, "DATA_DIR", Path(folder)):
                shots = mapshot.Shots("1462040")
                first = shots.add(picture(320.0), (-70000.0, 14000.0, 0.0), 0.0)
                second = shots.add(picture(520.0), (-70000.0, 16000.0, 0.0), 0.0)
                self.assertTrue(first["new_view"])
                self.assertFalse(first["calibrated"])
                self.assertFalse(second["new_view"])
                self.assertTrue(second["calibrated"])
                self.assertEqual(len(shots.listing()), 1)
                self.assertIsNotNone(shots.image(first["group"]))
                self.assertIsNone(shots.image("../secret"))

    def test_register_finds_scroll_and_merges(self):
        rng = np.random.default_rng(3)
        world = np.zeros((500, 1400), dtype=bool)
        for _ in range(14):
            y, x = int(rng.integers(20, 460)), int(rng.integers(20, 1300))
            world[y:y + 40, x:x + int(rng.integers(60, 400))] = True
            world[y:y + int(rng.integers(60, 300)), x:x + 40] = True

        def view(left):
            crop = world[:, left:left + 1000]
            rgb = np.zeros(crop.shape + (3,), dtype=np.uint8)
            rgb[..., 2] = np.where(crop, 120, 60)
            return {"street": crop.copy(), "marker": (500.0, 250.0), "size": (1000, 500), "rgb": rgb}

        self.assertEqual(mapshot.register(view(0)["street"], view(200)["street"]), (200, 0))
        with tempfile.TemporaryDirectory() as folder:
            with mock.patch.object(mapshot, "DATA_DIR", Path(folder)):
                shots = mapshot.Shots("1462040")
                shots.add(view(0), (-70000.0, 14000.0, 0.0), 0.0)
                # Walking 4 m of world per 40 px: the map scrolled 200 px for 2000 cm.
                second = shots.add(view(200), (-70000.0, 16000.0, 0.0), 0.0)
                self.assertTrue(second["registered"])
                self.assertTrue(second["calibrated"])
                self.assertEqual(len(shots.listing()), 1)
                self.assertEqual(shots.listing()[0]["size"][0], 1200)

    def test_marker_is_the_solid_blob_not_text(self):
        bright = np.zeros((300, 400), dtype=bool)
        for x in range(20, 200, 12):
            bright[250:258, x:x + 3] = True  # thin text strokes
        bright[100:118, 300:322] = True  # chevron
        x, y = mapshot.find_marker(bright)
        self.assertAlmostEqual(x, 310.5, delta=1.0)
        self.assertAlmostEqual(y, 108.5, delta=1.0)

    def test_fit_picks_mirrored_picture_from_trail(self):
        layer = np.zeros((600, 1000), dtype=bool)
        layer[:, 700:740] = True  # a vertical street, right of centre
        # Player walks along x only; the mirrored picture puts the street at x=300 instead.
        samples = [{"world": [0, 0, 0], "marker": [500, 300]},
                   {"world": [-3000, 0, 0], "marker": [500, 600]}]
        trail = [(0.0, 2200.0), (-1500.0, 2200.0)]
        plain = mapshot.fit(samples, 1000, layer, trail)
        self.assertFalse(plain["mirror"])
        trail = [(0.0, -2200.0), (-1500.0, -2200.0)]
        mirrored = mapshot.fit(samples, 1000, layer, trail)
        self.assertTrue(mirrored["mirror"])


if __name__ == "__main__":
    unittest.main()
