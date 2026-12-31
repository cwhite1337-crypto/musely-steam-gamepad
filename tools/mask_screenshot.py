#!/usr/bin/env python3
"""Replace personal details in 2560x1440 companion screenshots before publishing.

Masks the Steam profile pill in the header and, with --friends, the friend list.
Usage: mask_screenshot.py [--friends] in.png out.png
"""
import sys

from PIL import Image, ImageDraw, ImageFont

FONT = "/usr/share/fonts/Adwaita/AdwaitaSans-Regular.ttf"
PILL = (1400, 17, 1860, 150)
ROW_TOPS = (397, 611, 825, 1039)
ROW_LEFT, ROW_RIGHT, ROW_HEIGHT = 640, 2500, 195
FAKE_FRIENDS = ("Friend One", "Friend Two", "Friend Three", "Friend Four")


def font(size):
    return ImageFont.truetype(FONT, size)


def mask_header(image):
    draw = ImageDraw.Draw(image)
    for y in range(PILL[1] - 4, PILL[3] + 6):
        draw.line([(PILL[0] - 6, y), (PILL[2] + 6, y)], fill=image.getpixel((1385, y)))
    pill_color = (31, 57, 66)
    draw.rounded_rectangle(PILL, radius=66, fill=pill_color)
    draw.ellipse((1424, 30, 1522, 128), fill=(74, 98, 112))
    draw.ellipse((1456, 44, 1490, 78), fill=(31, 57, 66))
    draw.pieslice((1438, 82, 1508, 152), 180, 360, fill=(31, 57, 66))
    draw.text((1560, 56), "Player One", font=font(42), fill=(255, 255, 255))


def mask_friends(image):
    draw = ImageDraw.Draw(image)
    for top, name in zip(ROW_TOPS, FAKE_FRIENDS):
        card = image.getpixel((1500, top + 8))
        draw.rectangle((ROW_LEFT + 20, top + 14, ROW_RIGHT - 20, top + ROW_HEIGHT - 14), fill=card)
        draw.rectangle((665, top + 27, 805, top + 167), fill=(74, 98, 112))
        draw.ellipse((709, top + 52, 761, top + 104), fill=card)
        draw.pieslice((689, top + 108, 781, top + 200), 180, 360, fill=card)
        draw.text((855, top + 62), name, font=font(52), fill=(229, 240, 240))
        draw.ellipse((2426, top + 88, 2450, top + 112), fill=(138, 154, 164))
    draw.rectangle((660, 1275, 810, 1287), fill=(74, 98, 112))


def main():
    args = sys.argv[1:]
    friends = "--friends" in args
    paths = [arg for arg in args if arg != "--friends"]
    if len(paths) != 2:
        sys.exit(__doc__)
    image = Image.open(paths[0]).convert("RGB")
    if image.size != (2560, 1440):
        sys.exit("expected a 2560x1440 screenshot")
    mask_header(image)
    if friends:
        mask_friends(image)
    image.save(paths[1])


if __name__ == "__main__":
    main()
