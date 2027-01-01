#!/usr/bin/env python3
"""Generate starter 24x24 icon sets (themes/<id>/icons.txt) for every theme that has a sprite.

Usage: python3 tools/gen_theme_icons.py [repo-root]. Prefer `tools/theme_kit.py icons <id>`.
Slots: 1-4 are the theme sprite colours; 5/6 light/dark of 1, 7/8 light/dark of 2, 9 highlight.
Shapes are drawn inset by one pixel, then an outline and bevel are added automatically.
"""
import math
import sys

N = 24


class Canvas:
    def __init__(self):
        self.g = [["."] * N for _ in range(N)]

    def put(self, x, y, ch):
        if 0 <= x < N and 0 <= y < N:
            self.g[y][x] = ch

    def rect(self, x0, y0, x1, y1, ch):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, ch)

    def circle(self, cx, cy, r, ch):
        for y in range(N):
            for x in range(N):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    self.put(x, y, ch)

    def poly(self, pts, ch):
        for y in range(N):
            for x in range(N):
                inside = False
                j = len(pts) - 1
                for i in range(len(pts)):
                    xi, yi = pts[i]
                    xj, yj = pts[j]
                    if (yi > y + .5) != (yj > y + .5) and \
                            x + .5 < (xj - xi) * (y + .5 - yi) / (yj - yi) + xi:
                        inside = not inside
                    j = i
                if inside:
                    self.put(x, y, ch)

    def line(self, pts, ch, thick=1):
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            steps = max(abs(x1 - x0), abs(y1 - y0)) or 1
            for s in range(steps + 1):
                x = round(x0 + (x1 - x0) * s / steps)
                y = round(y0 + (y1 - y0) * s / steps)
                for dx in range(thick):
                    for dy in range(thick):
                        self.put(x + dx, y + dy, ch)

    def finish(self, bevel="12"):
        src = [row[:] for row in self.g]
        out = [row[:] for row in self.g]

        def filled(x, y):
            return 0 <= x < N and 0 <= y < N and src[y][x] != "."

        for y in range(N):
            for x in range(N):
                ch = src[y][x]
                if ch in bevel:
                    hi = {"1": "5", "2": "7", "3": "9"}[ch]
                    lo = {"1": "6", "2": "8", "3": "2"}[ch]
                    if not filled(x, y - 1) or src[y - 1][x] != ch and src[y - 1][x] in "4.":
                        out[y][x] = hi
                    elif not filled(x, y + 1) or src[y + 1][x] != ch and src[y + 1][x] in "4.":
                        out[y][x] = lo
                elif ch == ".":
                    if any(filled(x + dx, y + dy) for dx, dy in
                           ((1, 0), (-1, 0), (0, 1), (0, -1))):
                        out[y][x] = "4"
        self.g = out
        return ["".join(r) for r in self.g]


def house():
    c = Canvas()
    c.poly([(2, 10), (6, 4), (17, 4), (21, 10)], "1")
    c.rect(3, 10, 20, 20, "1")
    c.rect(6, 6, 17, 7, "2")
    c.rect(10, 13, 13, 20, "4")
    c.rect(11, 14, 12, 20, "2")
    c.rect(11, 15, 12, 16, "3")
    for x0 in (5, 16):
        c.rect(x0, 12, x0 + 2, 15, "4")
        c.rect(x0 + 1, 13, x0 + 1, 14, "3")
    c.rect(3, 18, 20, 18, "6")
    return c.finish()


def gamepad():
    c = Canvas()
    c.rect(3, 7, 20, 16, "1")
    c.poly([(2, 9), (4, 7), (4, 17), (2, 19)], "1")
    c.poly([(21, 9), (19, 7), (19, 17), (21, 19)], "1")
    c.rect(2, 10, 5, 19, "1")
    c.rect(18, 10, 21, 19, "1")
    c.rect(5, 11, 9, 12, "2")
    c.rect(6, 9, 8, 14, "2")
    c.rect(11, 10, 12, 11, "3")
    c.rect(14, 9, 15, 10, "3")
    c.rect(17, 11, 18, 12, "3")
    c.rect(14, 13, 15, 14, "3")
    c.rect(11, 13, 12, 13, "4")
    return c.finish()


def users():
    c = Canvas()
    for cx in (6, 17):
        c.circle(cx, 8, 4, "1")
        c.rect(cx - 3, 7, cx + 3, 9, "3")
        c.rect(cx - 2, 7, cx - 2, 7, "9")
        c.poly([(cx - 4, 20), (cx - 4, 14), (cx + 4, 14), (cx + 4, 20)], "1")
        c.rect(cx - 1, 15, cx + 1, 18, "2")
    return c.finish()


def notebook():
    c = Canvas()
    c.rect(4, 2, 19, 21, "1")
    c.rect(6, 4, 17, 17, "4")
    for i, y in enumerate(range(6, 16, 3)):
        c.rect(7, y, 15 - (i % 2) * 4, y, "3")
        c.rect(7, y + 1, 10, y + 1, "2")
    c.rect(10, 19, 13, 20, "2")
    return c.finish()


def activity():
    c = Canvas()
    c.rect(2, 4, 21, 19, "1")
    c.rect(4, 6, 19, 17, "4")
    c.line([(5, 12), (8, 12), (10, 7), (13, 16), (15, 10), (16, 12), (18, 12)], "3", 1)
    c.rect(4, 17, 19, 17, "2")
    return c.finish()


def keyboard():
    c = Canvas()
    c.rect(2, 6, 21, 18, "1")
    for y in (8, 11):
        for x in range(4, 19, 3):
            c.rect(x, y, x + 1, y + 1, "4")
    c.rect(5, 14, 17, 15, "4")
    c.rect(6, 14, 16, 14, "2")
    return c.finish()


def layers():
    c = Canvas()
    for i, (ch, oy) in enumerate((("3", 13), ("2", 9), ("1", 5))):
        c.poly([(2, oy + 3), (12, oy - 2), (21, oy + 3), (12, oy + 8)], ch)
    return c.finish(bevel="123")


def camera():
    c = Canvas()
    c.rect(2, 8, 21, 19, "1")
    c.rect(8, 5, 15, 7, "1")
    c.circle(12, 13, 5, "4")
    c.circle(12, 13, 4, "2")
    c.circle(12, 13, 2, "3")
    c.put(11, 12, "9")
    c.rect(18, 10, 19, 11, "3")
    return c.finish()


def book():
    c = Canvas()
    c.poly([(2, 5), (11, 7), (11, 20), (2, 18)], "1")
    c.poly([(21, 5), (12, 7), (12, 20), (21, 18)], "1")
    c.poly([(4, 7), (10, 8), (10, 17), (4, 16)], "2")
    c.poly([(19, 7), (13, 8), (13, 17), (19, 16)], "2")
    for y in (10, 12, 14):
        c.line([(5, y), (9, y + 1)], "8")
        c.line([(18, y), (14, y + 1)], "8")
    return c.finish(bevel="1")


def rewind():
    c = Canvas()
    c.poly([(11, 5), (11, 19), (2, 12)], "2")
    c.poly([(21, 5), (21, 19), (12, 12)], "3")
    return c.finish(bevel="23")


def gauge():
    c = Canvas()
    c.circle(12, 12, 10, "1")
    c.circle(12, 12, 7, "4")
    for a in range(-210, 31, 30):
        x = round(12 + 8 * math.cos(math.radians(a)))
        y = round(12 + 8 * math.sin(math.radians(a)))
        c.put(x, y, "2")
    c.line([(12, 12), (17, 7)], "3", 1)
    c.circle(12, 12, 2, "2")
    return c.finish()


def smartphone():
    c = Canvas()
    c.rect(6, 2, 17, 21, "1")
    c.rect(7, 4, 16, 17, "4")
    c.rect(8, 5, 15, 16, "3")
    c.rect(8, 5, 15, 7, "9")
    c.rect(10, 19, 13, 20, "2")
    return c.finish()


ICONS = dict(house=house, gamepad=gamepad, users=users, notebook=notebook, activity=activity,
             keyboard=keyboard, layers=layers, camera=camera, book=book, rewind=rewind,
             gauge=gauge, smartphone=smartphone)

def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hex_rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def palette(base):
    """Maps slot characters 1-9 to RGB from the four theme sprite colours (#RRGGBB strings)."""
    rgb = [hex_rgb(v) for v in base]
    white, black = (255, 255, 255), (0, 0, 0)
    return {"1": rgb[0], "2": rgb[1], "3": rgb[2], "4": rgb[3],
            "5": mix(rgb[0], white, .38), "6": mix(rgb[0], black, .35),
            "7": mix(rgb[1], white, .38), "8": mix(rgb[1], black, .35),
            "9": (245, 250, 235)}


def icons_for(theme_id):
    """Per-theme hand-drawn shapes from tools/theme_art/<id>.py (ICONS dict), else the defaults."""
    if theme_id:
        import importlib
        try:
            module = importlib.import_module("theme_art." + theme_id.replace("-", "_"))
        except ModuleNotFoundError:
            return ICONS
        return {**ICONS, **module.ICONS}
    return ICONS


def icons_text(name, theme_id=None):
    lines = ["# " + name + " icons. 24x24; slots 1-4 theme sprite colours, 5/6 light/dark of 1, "
             "7/8 light/dark of 2, 9 highlight, . transparent."]
    for icon, fn in icons_for(theme_id).items():
        lines += ["", "@" + icon] + fn()
    return "\n".join(lines) + "\n"


def main():
    sys.path.insert(0, str(__import__("pathlib").Path(__file__).resolve().parent))
    import json
    import pathlib
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    for path in sorted((root / "android/app/src/main/assets/themes").glob("*/theme.json")):
        theme = json.loads(path.read_text(encoding="utf-8"))
        if "sprite" in theme:
            (path.parent / "icons.txt").write_text(icons_text(theme["name"], theme["id"]), encoding="utf-8")
            print("wrote", path.parent / "icons.txt")


if __name__ == "__main__":
    main()
