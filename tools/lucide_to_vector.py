#!/usr/bin/env python3
"""Convert Lucide SVG icons into Android VectorDrawable XML.

Usage: lucide_to_vector.py <lucide icons dir> <output res/drawable dir> name...

Lucide is ISC licensed; see third_party/LUCIDE-LICENSE.txt.
Icons are written as ic_<name>.xml (dashes become underscores).
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

NS = "{http://www.w3.org/2000/svg}"


def num(value: str) -> str:
    text = f"{float(value):.4f}".rstrip("0").rstrip(".")
    return text or "0"


def shape_to_path(element: ET.Element) -> str | None:
    tag = element.tag.replace(NS, "")
    a = element.attrib
    if tag == "path":
        return a["d"]
    if tag == "line":
        return f"M{a['x1']} {a['y1']}L{a['x2']} {a['y2']}"
    if tag in ("polyline", "polygon"):
        points = a["points"].replace(",", " ").split()
        pairs = [f"{points[i]} {points[i + 1]}" for i in range(0, len(points), 2)]
        return "M" + "L".join(pairs) + ("z" if tag == "polygon" else "")
    if tag == "circle":
        cx, cy, r = float(a["cx"]), float(a["cy"]), float(a["r"])
        return (f"M{num(str(cx - r))} {num(str(cy))}"
                f"a{num(str(r))} {num(str(r))} 0 1 0 {num(str(2 * r))} 0"
                f"a{num(str(r))} {num(str(r))} 0 1 0 {num(str(-2 * r))} 0z")
    if tag == "ellipse":
        cx, cy = float(a["cx"]), float(a["cy"])
        rx, ry = float(a["rx"]), float(a["ry"])
        return (f"M{num(str(cx - rx))} {num(str(cy))}"
                f"a{num(str(rx))} {num(str(ry))} 0 1 0 {num(str(2 * rx))} 0"
                f"a{num(str(rx))} {num(str(ry))} 0 1 0 {num(str(-2 * rx))} 0z")
    if tag == "rect":
        x, y = float(a.get("x", 0)), float(a.get("y", 0))
        w, h = float(a["width"]), float(a["height"])
        rx = float(a.get("rx", a.get("ry", 0)))
        ry = float(a.get("ry", rx))
        if rx == 0 and ry == 0:
            return f"M{num(str(x))} {num(str(y))}h{num(str(w))}v{num(str(h))}h{num(str(-w))}z"
        rx, ry = min(rx, w / 2), min(ry, h / 2)
        f = lambda v: num(str(v))
        return (f"M{f(x + rx)} {f(y)}h{f(w - 2 * rx)}a{f(rx)} {f(ry)} 0 0 1 {f(rx)} {f(ry)}"
                f"v{f(h - 2 * ry)}a{f(rx)} {f(ry)} 0 0 1 {f(-rx)} {f(ry)}"
                f"h{f(-(w - 2 * rx))}a{f(rx)} {f(ry)} 0 0 1 {f(-rx)} {f(-ry)}"
                f"v{f(-(h - 2 * ry))}a{f(rx)} {f(ry)} 0 0 1 {f(rx)} {f(-ry)}z")
    return None


def convert(svg_file: Path) -> str:
    root = ET.parse(svg_file).getroot()
    paths = []
    for element in root.iter():
        if element is root:
            continue
        data = shape_to_path(element)
        if data is None:
            continue
        paths.append(
            '    <path\n'
            '        android:pathData="' + " ".join(data.split()) + '"\n'
            '        android:strokeColor="#FFFFFFFF"\n'
            '        android:strokeWidth="2"\n'
            '        android:strokeLineCap="round"\n'
            '        android:strokeLineJoin="round" />')
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Lucide icon (ISC license), converted by tools/lucide_to_vector.py -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n'
        '    android:height="24dp"\n'
        '    android:viewportWidth="24"\n'
        '    android:viewportHeight="24">\n' + "\n".join(paths) + "\n</vector>\n")


def main() -> int:
    if len(sys.argv) < 4:
        print(__doc__)
        return 2
    source, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[3:]:
        (out / f"ic_{name.replace('-', '_')}.xml").write_text(convert(source / f"{name}.svg"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
