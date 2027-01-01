#!/usr/bin/env python3
"""Musely theme dev kit.

  theme_kit.py new <id> "<Name>" [--colors-only]   scaffold a theme folder
  theme_kit.py icons <id>                          (re)generate starter icons from the palette
  theme_kit.py check [<id> ...]                    validate themes (default: all); exit 1 on errors
  theme_kit.py preview <id> [-o out.png]           render a preview sheet
  theme_kit.py push <id>                           copy a theme onto a USB-connected phone (adb)

Themes live in android/app/src/main/assets/themes/<id>/ (theme.json, optional icons.txt).
See docs/themes.md. Needs Pillow for `preview` only.
"""
import argparse
import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
THEMES = ROOT / "android/app/src/main/assets/themes"
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import gen_theme_icons as gen  # noqa: E402

HEX = re.compile(r"^#[0-9A-Fa-f]{6}$")
COLOR_KEYS = ["bgDeep", "bg", "card", "accent", "text"]
ICON_NAMES = list(gen.ICONS)
SPRITE_SIZE = 10
# Names and marks we do not accept in art, to keep themes original and safe to ship.
BLOCKED_WORDS = ["official", "logo", "trademark"]


def luminance(value):
    def channel(c):
        c /= 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4

    r, g, b = gen.hex_rgb(value)
    return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)


def contrast(a, b):
    hi, lo = sorted((luminance(a), luminance(b)), reverse=True)
    return (hi + 0.05) / (lo + 0.05)


def parse_icons(text):
    icons, name, rows = {}, None, []
    for raw in text.splitlines() + [""]:
        line = raw.strip()
        if line.startswith("@") or not line or line.startswith("#"):
            if name and rows:
                icons[name] = rows
            rows = []
            name = line[1:] if line.startswith("@") else None
        elif name:
            rows.append(line)
    return icons


def check_theme(folder):
    """Returns (errors, warnings) for one theme folder."""
    errors, warnings = [], []
    path = folder / "theme.json"
    if not path.is_file():
        return [f"{folder.name}: missing theme.json"], warnings
    try:
        theme = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        return [f"{folder.name}: theme.json is not valid JSON ({exc})"], warnings
    tag = folder.name

    if theme.get("id") != folder.name:
        errors.append(f"{tag}: \"id\" must equal the folder name")
    if not re.fullmatch(r"[a-z0-9-]{1,32}", str(theme.get("id", ""))):
        errors.append(f"{tag}: \"id\" must be 1-32 chars of a-z, 0-9 or '-'")
    name = theme.get("name")
    if not isinstance(name, str) or not 1 <= len(name) <= 24:
        errors.append(f"{tag}: \"name\" must be 1-24 characters")
    elif any(w in name.lower() for w in BLOCKED_WORDS):
        errors.append(f"{tag}: \"name\" must not claim to be official or a logo")

    colors = theme.get("colors", {})
    for key in COLOR_KEYS:
        if not HEX.match(str(colors.get(key, ""))):
            errors.append(f"{tag}: colors.{key} must be #RRGGBB")
    if not errors:
        if contrast(colors["text"], colors["bg"]) < 4.5:
            errors.append(f"{tag}: text on bg contrast {contrast(colors['text'], colors['bg']):.1f}"
                          " is below 4.5 (hard to read)")
        if contrast(colors["text"], colors["card"]) < 4.5:
            errors.append(f"{tag}: text on card contrast is below 4.5")
        if contrast(colors["accent"], colors["bg"]) < 3:
            errors.append(f"{tag}: accent on bg contrast is below 3 (buttons would vanish)")
        if luminance(colors["bgDeep"]) > luminance(colors["card"]):
            warnings.append(f"{tag}: bgDeep is lighter than card; dark themes look best "
                            "with bgDeep < bg < card")

    sprite = theme.get("sprite")
    icons_file = folder / "icons.txt"
    if sprite is None:
        if icons_file.exists():
            warnings.append(f"{tag}: icons.txt is ignored without a \"sprite\"")
    else:
        cols = sprite.get("colors", [])
        if len(cols) != 4 or not all(HEX.match(str(c)) for c in cols):
            errors.append(f"{tag}: sprite.colors needs exactly 4 #RRGGBB values")
        art = sprite.get("art", [])
        if len(art) != SPRITE_SIZE or any(len(r) != SPRITE_SIZE for r in art):
            errors.append(f"sprite.art must be {SPRITE_SIZE} rows of {SPRITE_SIZE} characters"
                          .replace("sprite", f"{tag}: sprite", 1))
        elif any(ch not in ".1234" for r in art for ch in r):
            errors.append(f"{tag}: sprite.art may only use . 1 2 3 4")
        elif not any(ch != "." for r in art for ch in r):
            errors.append(f"{tag}: sprite.art is empty")
        if icons_file.is_file():
            icons = parse_icons(icons_file.read_text(encoding="utf-8"))
            for icon, rows in icons.items():
                if icon not in ICON_NAMES:
                    warnings.append(f"{tag}: icons.txt has unknown icon @{icon} (ignored)")
                if len(rows) != gen.N or any(len(r) != gen.N for r in rows):
                    errors.append(f"{tag}: @{icon} must be {gen.N}x{gen.N}")
                elif any(ch not in ".123456789" for r in rows for ch in r):
                    errors.append(f"{tag}: @{icon} may only use . and 1-9")
                elif not any(ch != "." for r in rows for ch in r):
                    errors.append(f"{tag}: @{icon} is empty")
            missing = [n for n in ICON_NAMES if n not in icons]
            if missing:
                warnings.append(f"{tag}: icons.txt lacks {', '.join(missing)} "
                                "(those fall back to line icons)")
        else:
            warnings.append(f"{tag}: no icons.txt; tabs and buttons keep the line icons "
                            f"(run: tools/theme_kit.py icons {tag})")
    for extra in folder.iterdir():
        if extra.name not in ("theme.json", "icons.txt", "README.md", "preview.png"):
            errors.append(f"{tag}: unexpected file {extra.name} (allowed: theme.json, icons.txt, "
                          "README.md, preview.png)")
    return errors, warnings


def cmd_check(args):
    folders = [THEMES / i for i in args.ids] if args.ids else sorted(
        p for p in THEMES.iterdir() if p.is_dir())
    seen, bad = {}, 0
    for folder in folders:
        errors, warnings = check_theme(folder) if folder.is_dir() else (
            [f"{folder.name}: no such theme"], [])
        try:
            theme = json.loads((folder / "theme.json").read_text(encoding="utf-8"))
            key = theme.get("name", "").lower()
            if key in seen:
                errors.append(f"{folder.name}: name duplicates theme {seen[key]}")
            seen[key] = folder.name
        except (OSError, ValueError):
            pass
        for w in warnings:
            print("warning:", w)
        for e in errors:
            print("ERROR:  ", e)
        print(("FAIL " if errors else "ok   ") + folder.name)
        bad += bool(errors)
    print(f"\n{len(folders) - bad}/{len(folders)} themes OK")
    return 1 if bad else 0


def cmd_new(args):
    if not re.fullmatch(r"[a-z0-9-]{1,32}", args.id):
        sys.exit("id must be 1-32 chars of a-z, 0-9 or '-'")
    folder = THEMES / args.id
    if folder.exists():
        sys.exit(f"{folder} already exists")
    folder.mkdir(parents=True)
    theme = {
        "id": args.id, "name": args.name, "order": 1000,
        "colors": {"bgDeep": "#101418", "bg": "#18202A", "card": "#243040",
                   "accent": "#4DA3FF", "text": "#E6ECF2"},
    }
    if not args.colors_only:
        theme["sprite"] = {
            "colors": ["#4DA3FF", "#FFC83D", "#FFFFFF", "#101418"],
            "art": ["..111111..", ".11111111.", "1111111111", "1133333311", "1333333331",
                    "1333333331", "1133333311", ".11111111.", ".14111141.", "..44..44.."],
        }
    (folder / "theme.json").write_text(json.dumps(theme, indent=2, ensure_ascii=False) + "\n",
                                       encoding="utf-8")
    if not args.colors_only:
        (folder / "icons.txt").write_text(gen.icons_text(args.name, args.id), encoding="utf-8")
    print(f"Created {folder.relative_to(ROOT)}\n"
          f"Edit theme.json, then:  tools/theme_kit.py icons {args.id} && "
          f"tools/theme_kit.py check {args.id} && tools/theme_kit.py preview {args.id}")


def cmd_icons(args):
    folder = THEMES / args.id
    theme = json.loads((folder / "theme.json").read_text(encoding="utf-8"))
    if "sprite" not in theme:
        sys.exit("this theme has no \"sprite\"; add one to use icons")
    (folder / "icons.txt").write_text(gen.icons_text(theme["name"], theme["id"]), encoding="utf-8")
    print("wrote", folder / "icons.txt", "(edit the rows by hand to customise)")


def cmd_preview(args):
    from PIL import Image, ImageDraw
    folder = THEMES / args.id
    theme = json.loads((folder / "theme.json").read_text(encoding="utf-8"))
    col = {k: gen.hex_rgb(v) for k, v in theme["colors"].items()}
    scale, pad = 6, 12
    cell = gen.N * scale + pad
    width, height = cell * 6 + pad, 330 + (cell * 2 + pad if "sprite" in theme else 0)
    img = Image.new("RGB", (width, height), col["bg"])
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, width, 56], fill=col["bgDeep"])
    d.text((pad, 10), theme["name"].upper(), fill=col["text"])
    d.rounded_rectangle([width - 150, 12, width - pad, 44], 6, fill=col["accent"])
    d.text((width - 120, 22), "GAMEPLAY", fill=col["bgDeep"])
    y = 72
    for i in range(3):
        x = pad + i * 210
        d.rounded_rectangle([x, y, x + 196, y + 86], 8, fill=col["card"])
        d.text((x + 12, y + 14), ["ACHIEVEMENTS", "GALLERY", "CLIPS"][i], fill=col["text"])
        d.text((x + 12, y + 40), "Sample detail text", fill=mix_rgb(col["text"], col["bg"], .42))
    y += 104
    d.rounded_rectangle([pad, y, 300, y + 40], 6, fill=mix_rgb(col["card"], col["accent"], .45))
    d.text((pad + 14, y + 14), "ACTIVE TAB", fill=(255, 255, 255))
    d.rounded_rectangle([320, y, 600, y + 40], 6, fill=col["card"])
    d.text((334, y + 14), "Inactive tab", fill=mix_rgb(col["text"], col["bg"], .42))
    y += 56
    for i, key in enumerate(COLOR_KEYS):
        x = pad + i * 110
        d.rectangle([x, y, x + 100, y + 30], fill=col[key], outline=(255, 255, 255))
        d.text((x + 4, y + 34), f"{key} {theme['colors'][key]}", fill=col["text"])
    if "sprite" in theme:
        pal = gen.palette(theme["sprite"]["colors"])
        y = 330
        for i, name in enumerate(gen.ICONS):
            path = folder / "icons.txt"
            icons = parse_icons(path.read_text(encoding="utf-8")) if path.is_file() else {}
            rows = icons.get(name, [])
            ox, oy = pad + (i % 6) * cell, y + (i // 6) * cell
            d.rounded_rectangle([ox - 4, oy - 4, ox + gen.N * scale + 4, oy + gen.N * scale + 4],
                                6, fill=col["card"])
            for yy, row in enumerate(rows):
                for xx, ch in enumerate(row):
                    if ch in pal:
                        d.rectangle([ox + xx * scale, oy + yy * scale,
                                     ox + xx * scale + scale - 1, oy + yy * scale + scale - 1],
                                    fill=pal[ch])
    out = pathlib.Path(args.output or f"/tmp/{args.id}_preview.png")
    img.save(out)
    print("wrote", out)


def mix_rgb(a, b, t):
    return gen.mix(a, b, t)


def cmd_push(args):
    folder = THEMES / args.id
    errors, _ = check_theme(folder)
    if errors:
        sys.exit("\n".join(errors) + "\nFix the errors first.")
    dest = f"/sdcard/Android/data/com.musely.gamepad/files/themes/{args.id}"
    subprocess.run(["adb", "shell", "mkdir", "-p", dest], check=True)
    for f in ("theme.json", "icons.txt"):
        if (folder / f).is_file():
            subprocess.run(["adb", "push", str(folder / f), f"{dest}/{f}"], check=True)
    print("Pushed. Fully close and reopen Musely, then pick it in Options > Theme.")


def main():
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("new")
    p.add_argument("id")
    p.add_argument("name")
    p.add_argument("--colors-only", action="store_true")
    p.set_defaults(fn=cmd_new)
    p = sub.add_parser("icons")
    p.add_argument("id")
    p.set_defaults(fn=cmd_icons)
    p = sub.add_parser("check")
    p.add_argument("ids", nargs="*")
    p.set_defaults(fn=cmd_check)
    p = sub.add_parser("preview")
    p.add_argument("id")
    p.add_argument("-o", "--output")
    p.set_defaults(fn=cmd_preview)
    p = sub.add_parser("push")
    p.add_argument("id")
    p.set_defaults(fn=cmd_push)
    args = parser.parse_args()
    sys.exit(args.fn(args) or 0)


if __name__ == "__main__":
    main()
