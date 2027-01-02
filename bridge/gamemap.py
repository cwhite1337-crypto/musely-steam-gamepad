"""Live player position and explored-map data for supported games (Linux, read-only).

The bridge reads the running game's process memory (never writes) to find the player's
world position, then records where the player has walked into a sparse grid. The phone
draws that grid as its own map. No game art or files are read, stored or shared.

Tracking only runs while the phone is asking for it (see Tracker.touch).
"""

from __future__ import annotations

import base64
import gzip
import io
import json
import math
import os
import re
import struct
import threading
import time
from pathlib import Path
from typing import Any

try:
    import numpy as np
except ImportError:  # pragma: no cover - optional dependency
    np = None

CELL_CM = 100
DATA_DIR = Path(os.environ.get("MUSELY_MAP_DIR",
                               Path.home() / ".local/share/musely-gamepad/maps"))
MAX_PACK_BYTES = 2_000_000
MAX_CELLS = 400_000
ACTIVE_SECONDS = 20.0
HEADING_CM = 80.0
# Experimental: memory-derived object layout is too noisy to show by default.
LAYOUT_ENABLED = os.environ.get("MUSELY_MAP_LAYOUT") == "1"
JUMP_CM = 5000.0
LAYOUT_CM = 200
LAYOUT_RADIUS_CM = 9000.0
LAYOUT_HEIGHT_CM = 2500.0
LAYOUT_EVERY_SECONDS = 15.0
LAYOUT_MOVE_CM = 3000.0

# Supported games: Steam app id -> process name and plausible coordinate bounds (cm).
GAMES: dict[str, dict[str, Any]] = {
    "1462040": {"name": "FINAL FANTASY VII REMAKE", "exe": "ff7remake_.exe",
                "lo": 5000.0, "hi": 1.0e6, "zmax": 5000.0},
}


# --------------------------------------------------------------------------- store

class MapStore:
    """Sparse set of visited grid cells for one game."""

    def __init__(self, app_id: str) -> None:
        self.app_id = app_id
        self.cells: dict[tuple[int, int], int] = {}
        self.order: list[tuple[int, int]] = []
        self.layout: dict[tuple[int, int], int] = {}
        self.layout_order: list[tuple[int, int]] = []
        self.generation = 0
        self.dirty = False

    def add_layout(self, cx: int, cy: int) -> bool:
        key = (cx, cy)
        if key in self.layout or len(self.layout) >= MAX_CELLS:
            return False
        self.layout[key] = 1
        self.layout_order.append(key)
        self.dirty = True
        return True

    def add(self, cx: int, cy: int) -> bool:
        key = (cx, cy)
        if key in self.cells or len(self.cells) >= MAX_CELLS:
            return False
        self.cells[key] = 1
        self.order.append(key)
        self.dirty = True
        return True

    def stamp(self, x: float, y: float) -> None:
        cx, cy = math.floor(x / CELL_CM), math.floor(y / CELL_CM)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                self.add(cx + dx, cy + dy)

    def walk(self, x0: float, y0: float, x1: float, y1: float) -> None:
        distance = math.hypot(x1 - x0, y1 - y0)
        steps = max(1, int(distance / (CELL_CM / 2)))
        for step in range(steps + 1):
            t = step / steps
            self.stamp(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)

    def clear(self) -> None:
        self.cells.clear()
        self.order.clear()
        self.layout.clear()
        self.layout_order.clear()
        self.generation += 1
        self.dirty = True

    def since(self, index: int, limit: int = 6000) -> tuple[list[int], int]:
        chunk = self.order[index:index + limit]
        flat: list[int] = []
        for cx, cy in chunk:
            flat.extend((cx, cy))
        return flat, index + len(chunk)

    def layout_since(self, index: int, limit: int = 6000) -> tuple[list[int], int]:
        chunk = self.layout_order[index:index + limit]
        flat: list[int] = []
        for cx, cy in chunk:
            flat.extend((cx, cy))
        return flat, index + len(chunk)

    # Run-length rows keep packs small: {"y": [[x_start, length], ...]}.
    @staticmethod
    def _rows(cells) -> dict[str, list[list[int]]]:
        rows: dict[int, list[int]] = {}
        for cx, cy in cells:
            rows.setdefault(cy, []).append(cx)
        out: dict[str, list[list[int]]] = {}
        for cy, xs in rows.items():
            xs.sort()
            runs: list[list[int]] = []
            for x in xs:
                if runs and x == runs[-1][0] + runs[-1][1]:
                    runs[-1][1] += 1
                else:
                    runs.append([x, 1])
            out[str(cy)] = runs
        return out

    def pack(self) -> dict[str, Any]:
        info = GAMES.get(self.app_id, {})
        return {"format": "musely-map", "version": 1, "app_id": self.app_id,
                "game": info.get("name", ""), "cell_cm": CELL_CM,
                "rows": self._rows(self.cells), "layout_cm": LAYOUT_CM,
                "layout": self._rows(self.layout)}

    def merge_pack(self, pack: dict[str, Any]) -> int:
        """Merge a pack into the store; returns the number of new cells. Raises ValueError."""
        if (not isinstance(pack, dict) or pack.get("format") != "musely-map"
                or pack.get("version") != 1 or str(pack.get("app_id")) != self.app_id
                or pack.get("cell_cm") != CELL_CM or not isinstance(pack.get("rows"), dict)):
            raise ValueError("not a compatible map pack")
        added = 0
        budget = MAX_CELLS * 2

        def merge(rows: Any, add) -> int:
            nonlocal budget
            if not isinstance(rows, dict):
                raise ValueError("bad rows")
            count = 0
            for key, runs in rows.items():
                if not isinstance(runs, list):
                    raise ValueError("bad rows")
                cy = int(key)
                for run in runs:
                    start, length = int(run[0]), int(run[1])
                    if length < 0 or length > 100_000:
                        raise ValueError("bad run")
                    for cx in range(start, start + length):
                        budget -= 1
                        if budget < 0:
                            raise ValueError("pack too large")
                        if add(cx, cy):
                            count += 1
            return count

        added += merge(pack["rows"], self.add)
        if "layout" in pack and pack.get("layout_cm") == LAYOUT_CM:
            added += merge(pack["layout"], self.add_layout)
        return added

    def path(self) -> Path:
        return DATA_DIR / f"{self.app_id}.json.gz"

    def save(self) -> None:
        if not self.dirty:
            return
        DATA_DIR.mkdir(parents=True, exist_ok=True)
        target = self.path()
        temp = target.with_suffix(".tmp")
        temp.write_bytes(gzip.compress(json.dumps(self.pack(), separators=(",", ":")).encode()))
        temp.replace(target)
        self.dirty = False

    def load(self) -> None:
        try:
            pack = json.loads(gzip.decompress(self.path().read_bytes()))
            self.merge_pack(pack)
        except (OSError, ValueError, EOFError, gzip.BadGzipFile):
            pass
        self.dirty = False


def encode_pack(pack: dict[str, Any]) -> bytes:
    return gzip.compress(json.dumps(pack, separators=(",", ":")).encode())


def decode_pack(data: bytes) -> dict[str, Any]:
    if len(data) > MAX_PACK_BYTES:
        raise ValueError("pack too large")
    try:
        if data[:2] == b"\x1f\x8b":
            raw = gzip.GzipFile(fileobj=io.BytesIO(data)).read(MAX_PACK_BYTES * 10)
        else:
            raw = data
        pack = json.loads(raw)
    except (OSError, EOFError, json.JSONDecodeError) as error:
        raise ValueError("unreadable pack") from error
    if not isinstance(pack, dict):
        raise ValueError("unreadable pack")
    return pack


# ------------------------------------------------------------------ process memory

def find_pid(exe: str) -> int | None:
    best, best_rss = None, 0
    needle = exe.lower().encode()
    for entry in Path("/proc").iterdir():
        if not entry.name.isdigit():
            continue
        try:
            command = (entry / "cmdline").read_bytes().lower()
            if needle not in command:
                continue
            rss = int((entry / "statm").read_text().split()[1])
        except (OSError, ValueError, IndexError):
            continue
        if rss > best_rss:
            best, best_rss = int(entry.name), rss
    return best


def writable_regions(pid: int) -> list[tuple[int, int]]:
    regions = []
    with open(f"/proc/{pid}/maps") as maps:
        for line in maps:
            parts = line.split(None, 5)
            if len(parts) < 5 or parts[1] != "rw-p":
                continue
            path = parts[5].strip() if len(parts) > 5 else ""
            if path.startswith(("/usr", "/lib", "/opt", "[stack", "[vvar", "[vsyscall")):
                continue
            start, end = (int(v, 16) for v in parts[0].split("-"))
            if 0 < end - start <= 2 << 30:
                regions.append((start, end - start))
    return regions


class Locator:
    """Finds the player's (x, y, z) by following float triples that move with the player."""

    PASSES = 4
    INTERVAL = 0.2
    MAX_STEP = 3000.0

    def __init__(self, pid: int, spec: dict[str, Any]) -> None:
        self.pid = pid
        self.lo, self.hi, self.zmax = spec["lo"], spec["hi"], spec["zmax"]
        self.mem = open(f"/proc/{pid}/mem", "rb", buffering=0)
        self.groups: list[list[int]] = []

    def close(self) -> None:
        self.mem.close()

    def _read(self, address: int, length: int) -> bytes:
        self.mem.seek(address)
        return self.mem.read(length)

    def _seed(self) -> tuple[Any, Any]:
        """Candidate addresses and values of every plausible float triple."""
        addresses, values = [], []
        for start, length in writable_regions(self.pid):
            try:
                raw = self._read(start, length)
            except (OSError, ValueError, OverflowError):
                continue
            usable = len(raw) // 4 * 4
            if usable < 12:
                continue
            floats = np.frombuffer(raw[:usable], dtype="<f4")
            x, y, z = floats[:-2], floats[1:-1], floats[2:]
            with np.errstate(invalid="ignore"):
                mask = ((np.abs(x) >= self.lo) & (np.abs(x) <= self.hi)
                        & (np.abs(y) >= self.lo) & (np.abs(y) <= self.hi)
                        & (np.abs(z) <= self.zmax))
            index = np.nonzero(mask)[0]
            if index.size:
                addresses.append(start + index.astype(np.uint64) * 4)
                values.append(np.stack([x[index], y[index], z[index]], axis=1))
        if not addresses:
            return np.zeros(0, dtype=np.uint64), np.zeros((0, 3), dtype=np.float32)
        return np.concatenate(addresses), np.concatenate(values)

    def _sample(self, addresses: Any) -> Any:
        """Re-read each address's triple; unreadable ones become NaN."""
        out = np.full((addresses.size, 3), np.nan, dtype=np.float32)
        if not addresses.size:
            return out
        regions = writable_regions(self.pid)
        starts = np.array([start for start, _ in regions], dtype=np.uint64)
        ends = np.array([start + length for start, length in regions], dtype=np.uint64)
        which = np.searchsorted(starts, addresses, side="right") - 1
        for region_index in np.unique(which):
            if region_index < 0:
                continue
            members = np.nonzero(which == region_index)[0]
            low = int(addresses[members].min())
            high = min(int(addresses[members].max()) + 12, int(ends[region_index]))
            try:
                raw = self._read(low, high - low)
            except (OSError, ValueError, OverflowError):
                continue
            offsets = (addresses[members].astype(np.int64) - low)
            fit = offsets + 12 <= len(raw)
            offsets, members = offsets[fit], members[fit]
            buffer = np.frombuffer(raw, dtype=np.uint8)
            for axis in range(3):
                positions = offsets + axis * 4
                chunk = np.stack([buffer[positions + i] for i in range(4)], axis=1)
                out[members, axis] = np.ascontiguousarray(chunk).view("<f4")[:, 0]
        return out

    def scan_layout(self, px: float, py: float, pz: float) -> list[tuple[int, int]]:
        """Grid cells (LAYOUT_CM) holding world-space points near the player.

        Loaded levels keep the positions of thousands of static objects in memory, and
        together they trace streets and building edges."""
        found: set[tuple[int, int]] = set()
        for start, length in writable_regions(self.pid):
            try:
                raw = self._read(start, length)
            except (OSError, ValueError, OverflowError):
                continue
            usable = len(raw) // 4 * 4
            if usable < 12:
                continue
            floats = np.frombuffer(raw[:usable], dtype="<f4")
            x, y, z = floats[:-2], floats[1:-1], floats[2:]
            with np.errstate(invalid="ignore"):
                near = ((np.abs(x - px) < LAYOUT_RADIUS_CM) & (np.abs(y - py) < LAYOUT_RADIUS_CM)
                        & (np.abs(z - pz) < LAYOUT_HEIGHT_CM))
                # Skip the player's own (many) copies and anything that is not a whole number
                # of centimetres apart from the grid noise of random floats.
                near &= (np.hypot((x - px).astype(np.float64), (y - py).astype(np.float64)) > 300)
            index = np.nonzero(near)[0]
            if index.size == 0 or index.size > 400_000:
                continue
            cx = np.floor(x[index] / LAYOUT_CM).astype(np.int64)
            cy = np.floor(y[index] / LAYOUT_CM).astype(np.int64)
            for pair in set(zip(cx.tolist(), cy.tolist())):
                found.add(pair)
        return sorted(found)

    def locate(self, on_progress=None, cancelled=lambda: False) -> list[int]:
        """Return addresses of copies of the player position, or [] when not found."""
        addresses, previous = self._seed()
        if not addresses.size:
            return []
        moved = np.zeros(addresses.size, dtype=np.int16)
        first = previous.copy()
        alive = np.ones(addresses.size, dtype=bool)
        for step in range(self.PASSES):
            if cancelled():
                return []
            if on_progress:
                on_progress(step + 1, self.PASSES)
            time.sleep(self.INTERVAL)
            current = self._sample(addresses[alive]) if alive.all() else None
            if current is None:
                full = np.full((addresses.size, 3), np.nan, dtype=np.float32)
                full[alive] = self._sample(addresses[alive])
                current = full
            with np.errstate(invalid="ignore"):
                delta = np.hypot((current[:, 0] - previous[:, 0]).astype(np.float64),
                                 (current[:, 1] - previous[:, 1]).astype(np.float64))
                sane = (np.isfinite(current).all(axis=1) & (np.abs(current[:, 0]) >= self.lo)
                        & (np.abs(current[:, 1]) >= self.lo))
                alive &= sane & (delta < self.MAX_STEP)
                moved += (alive & (delta > 0.5)).astype(np.int16)
            previous = np.where(alive[:, None], current, previous)
            if not alive.any():
                return []
        travelled = np.hypot((previous[:, 0] - first[:, 0]).astype(np.float64),
                             (previous[:, 1] - first[:, 1]).astype(np.float64))
        keep = alive & (moved >= self.PASSES - 1) & (travelled > 200)
        if not keep.any():
            return []
        chosen = addresses[keep]
        final = previous[keep]
        # A triple that starts one float late (y, z, next) shadows the real (x, y, z) one
        # four bytes earlier; drop any candidate whose x equals the previous candidate's y.
        by_address = {int(a): v for a, v in zip(chosen.tolist(), final.tolist())}
        kept = [(address, v) for address, v in by_address.items()
                if not ((before := by_address.get(address - 4)) is not None
                        and abs(before[1] - v[0]) < 0.01)]
        if not kept:
            return []
        # Copies update on slightly different frames, so cluster by proximity: the player
        # is the place where the most moving copies agree.
        cell = 150.0
        cells: dict[tuple[int, int], list[int]] = {}
        for index, (_, v) in enumerate(kept):
            cells.setdefault((math.floor(v[0] / cell), math.floor(v[1] / cell)), []).append(index)

        def block(key: tuple[int, int]) -> list[int]:
            return [i for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                    for i in cells.get((key[0] + dx, key[1] + dy), [])]

        best = max(cells, key=lambda key: len(block(key)))
        members = block(best)
        self.groups = [[kept[i][0] for i in members]]
        return sorted(kept[i][0] for i in members)[:16]


def read_triples(mem, addresses: list[int], spec: dict[str, Any]) -> dict[int, tuple[float, float, float]]:
    """Valid position triples at each tracked address."""
    out: dict[int, tuple[float, float, float]] = {}
    for address in addresses:
        try:
            mem.seek(address)
            x, y, z = struct.unpack("<fff", mem.read(12))
        except (OSError, ValueError, struct.error, OverflowError):
            continue
        if not all(math.isfinite(v) for v in (x, y, z)):
            continue
        if not (spec["lo"] <= abs(x) <= spec["hi"] and spec["lo"] <= abs(y) <= spec["hi"]
                and abs(z) <= spec["zmax"]):
            continue
        out[address] = (x, y, z)
    return out


def consensus(triples: dict[int, tuple[float, float, float]]) -> tuple[float, float, float] | None:
    votes: dict[tuple[int, int], list[tuple[float, float, float]]] = {}
    for x, y, z in triples.values():
        votes.setdefault((round(x / 3), round(y / 3)), []).append((x, y, z))
    if not votes:
        return None
    return max(votes.values(), key=len)[0]


def read_position(mem, addresses: list[int], spec: dict[str, Any]) -> tuple[float, float, float] | None:
    """Consensus position from tracked copies; None when none are valid any more."""
    return consensus(read_triples(mem, addresses, spec))


STALE_SECONDS = 20.0


class Freshness:
    """Ignores copies that stop changing while others still move (stale duplicates)."""

    def __init__(self) -> None:
        self.values: dict[int, tuple[float, float, float]] = {}
        self.changed: dict[int, float] = {}

    def pick(self, triples: dict[int, tuple[float, float, float]], now: float,
             near: tuple[float, float, float] | None) -> tuple[float, float, float] | None:
        for address, value in triples.items():
            if self.values.get(address) != value:
                self.changed[address] = now
            self.values[address] = value
        live = {a: v for a, v in triples.items() if now - self.changed.get(a, now) <= STALE_SECONDS}
        if live and len(live) < len(triples):
            triples = live
        elif near is not None:
            # Player is idle: stay with the copies that still agree with the last position.
            close = {a: v for a, v in triples.items()
                     if math.hypot(v[0] - near[0], v[1] - near[1]) < 300}
            triples = close or triples
        return consensus(triples)


# ------------------------------------------------------------------------ tracker

class Tracker:
    """Background worker; idle (and not touching game memory) unless the phone is polling."""

    def __init__(self, running_app_ids=None) -> None:
        self._running_app_ids = running_app_ids or (lambda: [])
        self._lock = threading.Lock()
        self._last_touch = 0.0
        self._thread: threading.Thread | None = None
        self._stores: dict[str, MapStore] = {}
        self.app_id = ""
        self.status = "idle"
        self.detail = ""
        self.position: tuple[float, float, float] | None = None
        self.heading = 0.0
        self.position_time = 0.0
        self.jumps = 0
        self._found: dict[int, list[int]] = {}

    def store(self, app_id: str) -> MapStore:
        with self._lock:
            found = self._stores.get(app_id)
            if found is None:
                found = MapStore(app_id)
                found.load()
                self._stores[app_id] = found
            return found

    def touch(self) -> None:
        self._last_touch = time.monotonic()
        if self._thread is None or not self._thread.is_alive():
            self._thread = threading.Thread(target=self._run, name="map-tracker", daemon=True)
            self._thread.start()

    def _active(self) -> bool:
        return time.monotonic() - self._last_touch < ACTIVE_SECONDS

    def _set(self, status: str, detail: str = "") -> None:
        self.status, self.detail = status, detail

    def _run(self) -> None:
        while self._active():
            try:
                self._session()
            except Exception as error:  # the worker must never die silently
                self._set("error", type(error).__name__)
                time.sleep(2)
        for store in list(self._stores.values()):
            store.save()
        self.position = None
        self._set("idle")

    def _session(self) -> None:
        if np is None:
            self._set("unsupported", "Install python3-numpy on the PC to enable the live map.")
            time.sleep(2)
            return
        app_id = next((a for a in self._running_app_ids() if a in GAMES), "")
        if not app_id:
            self.app_id = ""
            self.position = None
            self._set("no_game", "Start a supported game.")
            time.sleep(1.5)
            return
        spec = GAMES[app_id]
        pid = find_pid(spec["exe"])
        if pid is None:
            self._set("no_game", "Waiting for the game process.")
            time.sleep(1.5)
            return
        self.app_id = app_id
        store = self.store(app_id)
        try:
            locator = Locator(pid, spec)
        except OSError:
            self._set("error", "Cannot read the game's memory.")
            time.sleep(3)
            return
        if LAYOUT_ENABLED:
            threading.Thread(target=self._layout_loop, args=(pid, spec, store), daemon=True).start()
        try:
            self._follow(locator, spec, store)
        finally:
            locator.close()
            store.save()

    def _layout_loop(self, pid: int, spec: dict[str, Any], store: MapStore) -> None:
        try:
            scanner = Locator(pid, spec)
        except OSError:
            return
        last_at = (None, None)
        last_time = 0.0
        try:
            while self._active() and Path(f"/proc/{pid}").exists():
                position = self.position
                now = time.monotonic()
                if position and self.app_id == store.app_id and self.status == "tracking":
                    moved = (last_at[0] is None or math.hypot(position[0] - last_at[0],
                                                            position[1] - last_at[1]) > LAYOUT_MOVE_CM)
                    if moved or now - last_time > LAYOUT_EVERY_SECONDS:
                        for cx, cy in scanner.scan_layout(*position):
                            store.add_layout(cx, cy)
                        last_at, last_time = (position[0], position[1]), time.monotonic()
                time.sleep(1.0)
        except Exception:  # never let the scan thread take the bridge down
            pass
        finally:
            scanner.close()

    def _follow(self, locator: Locator, spec: dict[str, Any], store: MapStore) -> None:
        # Reuse addresses from an earlier visit to this same game process; they are
        # re-validated below, so a stale set just falls back to a fresh search.
        addresses = list(self._found.get(locator.pid, []))
        last = None
        anchor = None
        fresh = Freshness()
        while self._active():
            if not addresses:
                self._set("locating", "Move your character around so the map can find you.")
                addresses = locator.locate(
                    on_progress=lambda step, total: self._set(
                        "locating", f"Move your character around ({step}/{total})"),
                    cancelled=lambda: not self._active())
                if not addresses:
                    if not Path(f"/proc/{locator.pid}").exists():
                        return
                    time.sleep(1.0)
                    continue
                self._found[locator.pid] = list(addresses)
                self._set("tracking")
                last = None
                fresh = Freshness()
            position = fresh.pick(read_triples(locator.mem, addresses, spec), time.monotonic(),
                                  self.position)
            if position is None:
                addresses = []
                self._found.pop(locator.pid, None)
                self.position = None
                continue
            now = time.monotonic()
            x, y, _ = position
            self._set("tracking")
            if last is not None:
                distance = math.hypot(x - last[0], y - last[1])
                if distance > JUMP_CM:
                    self.jumps += 1
                    store.stamp(x, y)
                    last = (x, y)
                    anchor = None
                elif distance >= 30:
                    store.walk(last[0], last[1], x, y)
                    last = (x, y)
                    # Heading only from sustained travel; per-tick steps are noisy and flip.
                    if anchor is None:
                        anchor = last
                    elif math.hypot(x - anchor[0], y - anchor[1]) >= HEADING_CM:
                        target = math.atan2(y - anchor[1], x - anchor[0])
                        current = math.radians(self.heading)
                        blend = 0.7
                        self.heading = math.degrees(math.atan2(
                            (1 - blend) * math.sin(current) + blend * math.sin(target),
                            (1 - blend) * math.cos(current) + blend * math.cos(target)))
                        anchor = last
            else:
                store.stamp(x, y)
                last = (x, y)
            self.position = position
            self.position_time = now
            if store.dirty and int(now) % 30 == 0:
                store.save()
            time.sleep(0.1)

    def state(self, app_id: str, since: int, generation: int, layout_since: int = 0) -> dict[str, Any]:
        self.touch()
        app_id = app_id if app_id in GAMES else (self.app_id or next(iter(GAMES)))
        store = self.store(app_id)
        reset = generation != store.generation
        if reset:
            since = 0
            layout_since = 0
        cells, cursor = store.since(max(0, since))
        layout, layout_cursor = (store.layout_since(max(0, layout_since))
                                 if LAYOUT_ENABLED else ([], layout_since))
        payload: dict[str, Any] = {
            "status": self.status, "detail": self.detail, "app_id": app_id,
            "game": GAMES[app_id]["name"], "cell_cm": CELL_CM,
            "generation": store.generation, "reset": reset,
            "cells": cells, "next": cursor, "total": len(store.order),
            "layout": layout, "layout_next": layout_cursor, "layout_cm": LAYOUT_CM,
            "layout_total": len(store.layout_order),
            "supported": sorted(GAMES),
        }
        position = self.position
        if position and self.app_id == app_id:
            payload.update({"x": round(position[0], 1), "y": round(position[1], 1),
                            "z": round(position[2], 1), "heading": round(self.heading, 1)})
        return payload


def pack_base64(store: MapStore) -> str:
    return base64.b64encode(encode_pack(store.pack())).decode()


def safe_app_id(value: str) -> str:
    return value if re.fullmatch(r"\d{1,10}", value or "") and value in GAMES else ""
