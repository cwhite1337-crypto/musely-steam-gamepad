import gzip
import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import gamemap  # noqa: E402

APP = "1462040"


class MapStoreTests(unittest.TestCase):
    def test_walk_fills_a_continuous_trail(self):
        store = gamemap.MapStore(APP)
        store.walk(0, 0, 1000, 0)
        xs = {cx for cx, cy in store.cells if cy == 0}
        self.assertTrue(set(range(0, 11)) <= xs)

    def test_pack_round_trip_merges_without_duplicates(self):
        a = gamemap.MapStore(APP)
        a.walk(0, 0, 500, 300)
        b = gamemap.MapStore(APP)
        added = b.merge_pack(gamemap.decode_pack(gamemap.encode_pack(a.pack())))
        self.assertEqual(added, len(a.cells))
        self.assertEqual(b.cells.keys(), a.cells.keys())
        self.assertEqual(b.merge_pack(a.pack()), 0)

    def test_pack_carries_no_personal_fields(self):
        pack = gamemap.MapStore(APP).pack()
        self.assertEqual(set(pack), {"format", "version", "app_id", "game", "cell_cm", "rows",
                                     "layout_cm", "layout"})

    def test_layout_cells_survive_a_pack_round_trip(self):
        a = gamemap.MapStore(APP)
        a.add_layout(5, 7)
        a.add_layout(6, 7)
        b = gamemap.MapStore(APP)
        b.merge_pack(gamemap.decode_pack(gamemap.encode_pack(a.pack())))
        self.assertEqual(set(b.layout), {(5, 7), (6, 7)})

    def test_rejects_wrong_game_format_and_garbage(self):
        store = gamemap.MapStore(APP)
        good = gamemap.MapStore(APP).pack()
        for bad in ({**good, "app_id": "5"}, {**good, "format": "x"}, {**good, "cell_cm": 7},
                    {**good, "rows": {"0": [[0, 10_000_000]]}}):
            with self.assertRaises(ValueError):
                store.merge_pack(bad)
        with self.assertRaises(ValueError):
            gamemap.decode_pack(b"not a pack")

    def test_save_and_load(self):
        import tempfile
        with tempfile.TemporaryDirectory() as folder:
            gamemap.DATA_DIR = Path(folder)
            store = gamemap.MapStore(APP)
            store.walk(0, 0, 300, 0)
            store.save()
            loaded = gamemap.MapStore(APP)
            loaded.load()
            self.assertEqual(loaded.cells.keys(), store.cells.keys())

    def test_deltas_and_reset(self):
        store = gamemap.MapStore(APP)
        store.stamp(0, 0)
        flat, cursor = store.since(0)
        self.assertEqual(len(flat), 18)
        self.assertEqual(store.since(cursor), ([], cursor))


class PositionTests(unittest.TestCase):
    def test_consensus_ignores_stale_and_invalid_copies(self):
        import io
        import struct
        spec = gamemap.GAMES[APP]
        blob = bytearray(64)
        struct.pack_into("<fff", blob, 0, -70000.0, 18000.0, 80.0)
        struct.pack_into("<fff", blob, 16, -70001.0, 18001.0, 90.0)
        struct.pack_into("<fff", blob, 32, 0.0, 0.0, 0.0)
        struct.pack_into("<fff", blob, 48, 5.0e9, 1.0, 1.0)
        position = gamemap.read_position(io.BytesIO(bytes(blob)), [0, 16, 32, 48], spec)
        self.assertAlmostEqual(position[0], -70000.0, delta=5)
        self.assertIsNone(gamemap.read_position(io.BytesIO(bytes(blob)), [32, 48], spec))


class FreshnessTests(unittest.TestCase):
    def test_frozen_copies_do_not_outvote_moving_one(self) -> None:
        fresh = gamemap.Freshness()
        stale = {1: (10000.0, 20000.0, 0.0), 2: (10000.0, 20000.0, 0.0), 3: (10000.0, 20000.0, 0.0)}
        fresh.pick({**stale, 4: (10000.0, 20000.0, 0.0)}, 0.0, None)
        position = None
        for step in range(1, 40):
            position = fresh.pick({**stale, 4: (10000.0 + step * 100, 20000.0, 0.0)},
                                  float(step), position)
        self.assertEqual(position, (13900.0, 20000.0, 0.0))


if __name__ == "__main__":
    unittest.main()
