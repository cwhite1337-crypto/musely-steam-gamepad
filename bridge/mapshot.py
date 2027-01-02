"""Local in-game map pictures: capture the game's map screen, keep only the street
layer, and line it up with live world positions.

Everything stays on this PC (and is streamed to the paired phone). Nothing here is
meant to be shared or uploaded; the images are derived from the game's own art."""
from __future__ import annotations

import io
import json
import math
import os
import subprocess
import tempfile
import threading
import time
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image, ImageFilter

DATA_DIR = Path(os.environ.get("MUSELY_DATA_DIR", Path.home() / ".local" / "share" / "musely-gamepad"))

# Map panel as fractions of the captured screen (FF7 Remake's map menu).
PANEL = (0.346, 0.150, 0.886, 0.895)
MIN_PIXELS = 25.0
MIN_WORLD_CM = 800.0
MAX_SHOTS_PER_GROUP = 12
MARKER_MIN_AREA = 80
MARKER_MAX_AREA = 900
TRAIL_POINTS = 600
NEAR_TRAIL_CM = 15000.0


def analyze(image: Image.Image) -> dict[str, Any] | None:
    """Street layer and player marker of a captured map screen, or None if it is not one."""
    width, height = image.size
    left, top = int(PANEL[0] * width), int(PANEL[1] * height)
    right, bottom = int(PANEL[2] * width), int(PANEL[3] * height)
    rgb = np.asarray(image.convert("RGB").crop((left, top, right, bottom))).astype(np.int16)
    red, green, blue = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    bright = (red > 110) & (green > 190) & (blue > 205)
    street = ((blue >= 85) & (blue <= 150) & (green >= 48) & (green <= 95)
              & (red <= 48) & (blue > green + 20))
    # Opening drops thin grid lines, crosshairs and text; streets are wide.
    opened = Image.fromarray((street * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(5)) \
        .filter(ImageFilter.MaxFilter(5))
    street = drop_specks(strip_backdrop(np.asarray(opened) > 127))
    if street.mean() < 0.01 or street.mean() > 0.6:
        return None
    found = find_marker(bright)
    if found is None:
        return None
    marker = found
    layer = street.copy()
    # Repaint under the marker (it hides the street) when the surroundings are street.
    yy, xx = np.ogrid[:layer.shape[0], :layer.shape[1]]
    distance = (xx - marker[0]) ** 2 + (yy - marker[1]) ** 2
    ring = (distance >= 38 ** 2) & (distance < 50 ** 2)
    if ring.any() and layer[ring].mean() > 0.3:
        layer |= distance < 38 ** 2
    return {"street": layer, "marker": marker, "size": (layer.shape[1], layer.shape[0]),
            "rgb": rgb.astype(np.uint8)}


def find_marker(bright: np.ndarray) -> tuple[float, float] | None:
    """Centre of the player's chevron: the largest solid bright blob (text is thin strokes)."""
    height, width = bright.shape
    seen = np.zeros_like(bright)
    best: tuple[int, float, float] | None = None
    for sy, sx in zip(*np.nonzero(bright)):
        if seen[sy, sx]:
            continue
        seen[sy, sx] = True
        stack, ys, xs = [(sy, sx)], [], []
        while stack:
            cy, cx = stack.pop()
            ys.append(cy)
            xs.append(cx)
            for ny in (cy - 1, cy, cy + 1):
                for nx in (cx - 1, cx, cx + 1):
                    if 0 <= ny < height and 0 <= nx < width and bright[ny, nx] and not seen[ny, nx]:
                        seen[ny, nx] = True
                        stack.append((ny, nx))
        size = len(ys)
        if size < MARKER_MIN_AREA or size > MARKER_MAX_AREA:
            continue
        if max(ys) - min(ys) > 50 or max(xs) - min(xs) > 50:
            continue
        if best is None or size > best[0]:
            best = (size, float(np.mean(xs)), float(np.mean(ys)))
    return None if best is None else (best[1], best[2])


def strip_backdrop(mask: np.ndarray) -> np.ndarray:
    """Erase the lit backdrop band hanging from the top edge of the panel.

    It shows up as short vertical runs starting at row 0; real streets that reach the
    edge are long runs and stay."""
    limit = int(mask.shape[0] * 0.2)
    cleaned = mask.copy()
    for column in np.nonzero(mask[0])[0]:
        run = np.argmin(mask[:, column]) if not mask[:, column].all() else mask.shape[0]
        if run <= limit:
            cleaned[:run, column] = False
    return cleaned


def drop_specks(mask: np.ndarray, minimum: int = 2500) -> np.ndarray:
    """Keep only connected pieces big enough to be streets (drops UI crumbs)."""
    step = 4
    height, width = mask.shape
    small = mask[:height // step * step, :width // step * step]
    small = small.reshape(height // step, step, width // step, step).all(axis=(1, 3))
    seen = np.zeros(small.shape, dtype=bool)
    keep = np.zeros(small.shape, dtype=bool)
    for sy, sx in zip(*np.nonzero(small)):
        if seen[sy, sx]:
            continue
        seen[sy, sx] = True
        stack, members = [(sy, sx)], []
        while stack:
            cy, cx = stack.pop()
            members.append((cy, cx))
            for ny, nx in ((cy + 1, cx), (cy - 1, cx), (cy, cx + 1), (cy, cx - 1)):
                if 0 <= ny < small.shape[0] and 0 <= nx < small.shape[1] and small[ny, nx] and not seen[ny, nx]:
                    seen[ny, nx] = True
                    stack.append((ny, nx))
        if len(members) * step * step >= minimum:
            for cy, cx in members:
                keep[cy, cx] = True
    full = np.repeat(np.repeat(keep, step, axis=0), step, axis=1)
    cleaned = np.zeros_like(mask)
    cleaned[:full.shape[0], :full.shape[1]] = full
    return cleaned & mask


def _fit_one(samples: list[dict[str, Any]], mirror_width: float | None) -> dict[str, float] | None:
    """Similarity from world to pixels; mirror_width mirrors the picture horizontally first."""
    def marker(sample: dict[str, Any]) -> complex:
        px, py = sample["marker"]
        return complex(mirror_width - px if mirror_width else px, py)

    best = None
    for first in samples:
        for second in samples:
            wa = complex(first["world"][1], -first["world"][0])
            wb = complex(second["world"][1], -second["world"][0])
            dw, dp = wb - wa, marker(second) - marker(first)
            if abs(dw) < MIN_WORLD_CM or abs(dp) < MIN_PIXELS:
                continue
            if best is None or abs(dw) > best[0]:
                best = (abs(dw), dw, dp, wa, marker(first))
    if best is None:
        return None
    _, dw, dp, wa, pa = best
    a = dp / dw
    # The map is axis aligned with the world in this game; snap small errors.
    angle = math.degrees(math.atan2(a.imag, a.real))
    snapped = round(angle / 90.0) * 90.0
    if abs(angle - snapped) < 12.0:
        a = abs(a) * complex(math.cos(math.radians(snapped)), math.sin(math.radians(snapped)))
    b = pa - a * wa
    residual = max(abs(a * complex(s["world"][1], -s["world"][0]) + b - marker(s)) for s in samples)
    return {"ar": a.real, "ai": a.imag, "br": b.real, "bi": b.imag,
            "residual": residual, "scale_px_per_m": abs(a) * 100.0}


def _trail_score(transform: dict[str, float], layer: np.ndarray, trail: list[tuple[float, float]]) -> float:
    """Share of walked places that land on street pixels."""
    if not trail:
        return 0.0
    height, width = layer.shape
    hits = 0
    for x, y in trail:
        px, py = to_pixels(transform, x, y)
        if 0 <= px < width and 0 <= py < height and layer[int(py), int(px)]:
            hits += 1
    return hits / len(trail)


def fit(samples: list[dict[str, Any]], width: float | None = None, layer: np.ndarray | None = None,
        trail: list[tuple[float, float]] | None = None) -> dict[str, float] | None:
    """Similarity map from world (x, y) in cm to picture pixels.

    Unreal is left-handed: with +X up and +Y right, screen pixels are
    p = a * w + b with w = (y, -x) as a complex number. Two samples cannot tell a mirrored
    map from a plain one, so when the picture and the walked trail are known the choice
    is made by which one puts the trail on the streets ("mirror": true flips the picture)."""
    plain = _fit_one(samples, None)
    if plain is None:
        return None
    plain["mirror"] = False
    if not width or layer is None or not trail:
        return plain
    mirrored = _fit_one(samples, width)
    if mirrored is None:
        return plain
    mirrored["mirror"] = True
    score_plain = _trail_score(plain, layer, trail)
    score_mirrored = _trail_score(mirrored, layer[:, ::-1], trail)
    plain["trail_score"], mirrored["trail_score"] = score_plain, score_mirrored
    # Only leave the default when the mirrored fit is clearly better.
    return mirrored if score_mirrored > score_plain + 0.1 else plain


def to_pixels(transform: dict[str, float], x: float, y: float) -> tuple[float, float]:
    p = complex(transform["ar"], transform["ai"]) * complex(y, -x) + complex(transform["br"], transform["bi"])
    return p.real, p.imag


def strength_of(info: dict[str, Any]) -> np.ndarray:
    return (np.clip((info["rgb"][..., 2].astype(np.float32) - 60) / 90.0, 0.35, 1.0) * 255).astype(np.uint8)


def render_layers(mask: np.ndarray, strength: np.ndarray) -> bytes:
    """Street layer as a soft cyan-on-transparent picture, recoloured for the app."""
    level = strength.astype(np.float32) / 255.0
    out = np.zeros(mask.shape + (4,), dtype=np.uint8)
    out[..., 0] = 90
    out[..., 1] = (150 + 90 * level).astype(np.uint8)
    out[..., 2] = 255
    out[..., 3] = np.where(mask, (110 + 120 * level).astype(np.uint8), 0)
    buffer = io.BytesIO()
    Image.fromarray(out, "RGBA").save(buffer, "PNG", optimize=True)
    return buffer.getvalue()


REGISTER_STEP = 4
REGISTER_MIN_AGREEMENT = 0.55
REGISTER_MIN_OVERLAP = 0.2


def register(base: np.ndarray, new: np.ndarray) -> tuple[int, int] | None:
    """Pixel shift (dx, dy) that lays `new` over `base`, or None when they do not overlap.

    The game's map re-centres on the player, so two captures of the same city differ by
    a pure translation; find it from where the street shapes agree."""
    step = REGISTER_STEP

    def shrink(mask: np.ndarray) -> np.ndarray:
        height, width = mask.shape[0] // step * step, mask.shape[1] // step * step
        return mask[:height, :width].reshape(height // step, step, width // step, step) \
            .mean(axis=(1, 3)).astype(np.float32)

    a, b = shrink(base), shrink(new)
    if a.sum() < 20 or b.sum() < 20:
        return None
    rows = a.shape[0] + b.shape[0]
    cols = a.shape[1] + b.shape[1]
    corr = np.fft.irfft2(np.fft.rfft2(a, (rows, cols)) * np.conj(np.fft.rfft2(b, (rows, cols))),
                         (rows, cols))
    best = np.unravel_index(int(np.argmax(corr)), corr.shape)
    dy = int(best[0]) if best[0] < a.shape[0] else int(best[0]) - rows
    dx = int(best[1]) if best[1] < a.shape[1] else int(best[1]) - cols
    # Overlap window in base coordinates.
    y0, y1 = max(0, dy), min(a.shape[0], dy + b.shape[0])
    x0, x1 = max(0, dx), min(a.shape[1], dx + b.shape[1])
    if y1 <= y0 or x1 <= x0:
        return None
    base_part = a[y0:y1, x0:x1]
    new_part = b[y0 - dy:y1 - dy, x0 - dx:x1 - dx]
    agreement = float(np.minimum(base_part, new_part).sum()) / max(float(max(base_part.sum(), new_part.sum())), 1.0)
    overlap = (y1 - y0) * (x1 - x0) / float(b.shape[0] * b.shape[1])
    if agreement < REGISTER_MIN_AGREEMENT or overlap < REGISTER_MIN_OVERLAP:
        return None
    return dx * step, dy * step


class Shots:
    """Captured map pictures merged into one picture per area, for one game."""

    def __init__(self, app_id: str) -> None:
        self.app_id = app_id
        self.dir = DATA_DIR / "maps" / app_id / "shots"
        self.index = self.dir / "index.json"
        self.lock = threading.Lock()
        self.groups: list[dict[str, Any]] = []
        self._load()

    def _load(self) -> None:
        try:
            self.groups = json.loads(self.index.read_text())["groups"]
        except (OSError, ValueError, KeyError):
            self.groups = []

    def _save(self) -> None:
        self.dir.mkdir(parents=True, exist_ok=True)
        temp = self.index.with_suffix(".tmp")
        temp.write_text(json.dumps({"groups": self.groups}))
        temp.replace(self.index)

    def _layers(self, group_id: str) -> tuple[np.ndarray, np.ndarray] | None:
        try:
            with np.load(self.dir / f"{group_id}.npz") as data:
                return data["mask"], data["strength"]
        except (OSError, ValueError, KeyError):
            return None

    def add(self, info: dict[str, Any], world: tuple[float, float, float], heading: float,
            trail: list[tuple[float, float]] | None = None) -> dict[str, Any]:
        mask, strength = info["street"], strength_of(info)
        marker = [float(info["marker"][0]), float(info["marker"][1])]
        sample = {"world": [round(world[0], 1), round(world[1], 1), round(world[2], 1)],
                  "heading": round(heading, 1), "time": int(time.time())}
        with self.lock:
            group, shift = None, (0, 0)
            for candidate in self.groups:
                layers = self._layers(candidate["id"])
                found = register(layers[0], mask) if layers else None
                if found is not None:
                    group, shift, base = candidate, found, layers
                    break
            created = group is None
            if created:
                group = {"id": f"v{int(time.time())}", "size": [mask.shape[1], mask.shape[0]],
                         "samples": [], "transform": None, "updated": 0}
                self.groups.append(group)
                base = (np.zeros_like(mask), np.zeros_like(strength))
                shift = (0, 0)
            # Grow the merged picture so the new capture fits, shifting older points with it.
            dx, dy = shift
            left, top = min(0, dx), min(0, dy)
            width = max(base[0].shape[1], dx + mask.shape[1]) - left
            height = max(base[0].shape[0], dy + mask.shape[0]) - top
            merged_mask = np.zeros((height, width), dtype=bool)
            merged_strength = np.zeros((height, width), dtype=np.uint8)
            merged_mask[-top:-top + base[0].shape[0], -left:-left + base[0].shape[1]] = base[0]
            merged_strength[-top:-top + base[0].shape[0], -left:-left + base[0].shape[1]] = base[1]
            y0, x0 = dy - top, dx - left
            merged_mask[y0:y0 + mask.shape[0], x0:x0 + mask.shape[1]] |= mask
            region = merged_strength[y0:y0 + mask.shape[0], x0:x0 + mask.shape[1]]
            np.maximum(region, np.where(mask, strength, 0), out=region)
            for old in group["samples"]:
                old["marker"] = [round(old["marker"][0] - left, 1), round(old["marker"][1] - top, 1)]
            sample["marker"] = [round(marker[0] + dx - left, 1), round(marker[1] + dy - top, 1)]
            group["samples"] = (group["samples"] + [sample])[-MAX_SHOTS_PER_GROUP:]
            group["size"] = [width, height]
            self.dir.mkdir(parents=True, exist_ok=True)
            np.savez_compressed(self.dir / f"{group['id']}.npz", mask=merged_mask, strength=merged_strength)
            near = [t for t in (trail or [])
                    if any(math.hypot(t[0] - sm["world"][0], t[1] - sm["world"][1]) < NEAR_TRAIL_CM
                           for sm in group["samples"])]
            if len(near) > TRAIL_POINTS:
                near = near[::len(near) // TRAIL_POINTS + 1]
            group["transform"] = fit(group["samples"], width, merged_mask, near)
            group["updated"] = int(time.time() * 1000)
            self._save()
        return {"group": group["id"], "new_view": created, "calibrated": group["transform"] is not None,
                "samples": len(group["samples"]), "registered": not created}

    def listing(self) -> list[dict[str, Any]]:
        with self.lock:
            return [{"id": g["id"], "size": g["size"], "transform": g["transform"],
                     "samples": len(g["samples"]), "updated": g["updated"]} for g in self.groups]

    def image(self, group_id: str) -> bytes | None:
        if not group_id.replace("v", "").isdigit():
            return None
        layers = self._layers(group_id)
        if layers is None:
            return None
        mask, strength = layers
        group = next((g for g in self.groups if g["id"] == group_id), None)
        if group and (group.get("transform") or {}).get("mirror"):
            mask, strength = mask[:, ::-1], strength[:, ::-1]
        return render_layers(mask, strength)

    def clear(self) -> None:
        with self.lock:
            for group in self.groups:
                try:
                    (self.dir / f"{group['id']}.npz").unlink()
                except OSError:
                    pass
            self.groups = []
            self._save()


def screenshot() -> Image.Image:
    """Grab the screen without touching the game (KDE Spectacle, Wayland or X11)."""
    env = dict(os.environ)
    env.setdefault("XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}")
    if "WAYLAND_DISPLAY" not in env and "DISPLAY" not in env:
        env["WAYLAND_DISPLAY"] = "wayland-0"
    with tempfile.TemporaryDirectory() as folder:
        target = Path(folder) / "screen.png"
        subprocess.run(["spectacle", "-b", "-n", "-f", "-o", str(target)], env=env,
                       check=True, timeout=20, capture_output=True)
        image = Image.open(target)
        image.load()
    return image
