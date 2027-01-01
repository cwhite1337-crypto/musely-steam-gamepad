"""The Witcher-inspired icon set: original dark-fantasy shapes (steel, gold, leather, lantern light).

No official logos, medallions, characters or artwork. Palette: 1 silver, 2 gold, 3 steel, 4 dark.
"""
import math

from gen_theme_icons import Canvas


def house():
    # Timber tavern with a steep shingled roof, lit window and a hanging lantern.
    c = Canvas()
    c.poly([(1, 11), (12, 2), (22, 11)], "3")
    c.poly([(4, 11), (12, 4), (19, 11)], "1")
    for y in (7, 9):
        c.rect(7 - (y - 7), y, 16 + (y - 7), y, "3")
    c.rect(4, 11, 19, 21, "2")
    c.rect(4, 15, 19, 15, "4")
    c.rect(4, 11, 4, 21, "4")
    c.rect(19, 11, 19, 21, "4")
    c.rect(9, 14, 14, 21, "4")
    c.rect(10, 15, 13, 21, "3")
    c.put(13, 18, "2")
    c.rect(5, 12, 7, 14, "1")
    c.rect(16, 12, 18, 14, "1")
    c.rect(20, 13, 21, 14, "2")
    return c.finish()


def gamepad():
    # Steel controller with gold rivets and a cross-guard d-pad.
    c = Canvas()
    c.rect(3, 7, 20, 16, "1")
    c.rect(2, 10, 5, 19, "1")
    c.rect(18, 10, 21, 19, "1")
    c.poly([(2, 9), (4, 7), (4, 10), (2, 10)], "1")
    c.poly([(21, 9), (19, 7), (19, 10), (21, 10)], "1")
    c.rect(5, 11, 9, 12, "4")
    c.rect(6, 9, 8, 14, "4")
    c.put(7, 11, "2")
    c.put(7, 12, "2")
    for x, y in ((15, 9), (17, 11), (15, 13), (13, 11)):
        c.rect(x, y, x + 1, y + 1, "2")
    c.rect(10, 13, 13, 13, "3")
    c.rect(10, 8, 13, 8, "3")
    for x in (4, 19):
        c.put(x, 15, "2")
    return c.finish()


def users():
    # Two hooded travellers.
    c = Canvas()
    for cx, hood in ((6, "3"), (17, "1")):
        c.poly([(cx - 4, 21), (cx - 3, 12), (cx, 3), (cx + 3, 12), (cx + 4, 21)], hood)
        c.rect(cx - 2, 8, cx + 2, 12, "4")
        c.rect(cx - 1, 9, cx + 1, 11, "2")
        c.put(cx, 10, "4")
        c.rect(cx - 3, 17, cx + 3, 17, "4")
        c.rect(cx - 1, 17, cx + 1, 17, "2")
    return c.finish()


def notebook():
    # Leather-bound bestiary with a gold clasp and a rune.
    c = Canvas()
    c.rect(4, 2, 19, 21, "2")
    c.rect(4, 2, 6, 21, "3")
    c.rect(8, 4, 17, 19, "4")
    c.rect(9, 5, 16, 18, "3")
    c.rect(11, 7, 14, 7, "1")
    c.rect(12, 7, 13, 15, "1")
    c.rect(10, 12, 15, 12, "1")
    c.rect(11, 16, 14, 16, "2")
    c.rect(17, 9, 20, 12, "1")
    c.rect(18, 10, 19, 11, "2")
    return c.finish()


def activity():
    # Round steel medallion with a pulse line.
    c = Canvas()
    c.circle(12, 12, 10, "1")
    c.circle(12, 12, 8, "3")
    c.circle(12, 12, 7, "4")
    c.line([(6, 12), (9, 12), (11, 7), (13, 17), (15, 12), (18, 12)], "2", 2)
    c.rect(11, 1, 12, 2, "2")
    return c.finish()


def keyboard():
    # Carved stone slab with riveted key plates.
    c = Canvas()
    c.rect(2, 6, 21, 18, "3")
    c.rect(2, 6, 21, 7, "1")
    for y in (9, 12):
        for x in range(4, 19, 3):
            c.rect(x, y, x + 1, y + 1, "4")
            c.put(x, y, "2")
    c.rect(5, 15, 17, 16, "4")
    c.rect(6, 15, 16, 15, "2")
    return c.finish()


def layers():
    # Three stacked parchments.
    c = Canvas()
    for ch, oy in (("3", 13), ("2", 9), ("1", 5)):
        c.poly([(2, oy + 3), (12, oy - 2), (21, oy + 3), (12, oy + 8)], ch)
    return c.finish(bevel="123")


def camera():
    # Camera whose lens is a gold ring with a slit cat-eye pupil.
    c = Canvas()
    c.rect(2, 8, 21, 19, "3")
    c.rect(2, 8, 21, 9, "1")
    c.rect(8, 5, 15, 7, "1")
    c.circle(12, 13, 5, "4")
    c.circle(12, 13, 4, "2")
    c.circle(12, 13, 3, "2")
    c.rect(12, 10, 12, 16, "4")
    c.rect(11, 11, 11, 15, "4")
    c.put(13, 11, "9")
    c.rect(18, 10, 19, 11, "2")
    return c.finish()


def book():
    # Open grimoire with gold-edged pages and a ribbon.
    c = Canvas()
    c.poly([(2, 5), (11, 7), (11, 20), (2, 18)], "2")
    c.poly([(21, 5), (12, 7), (12, 20), (21, 18)], "2")
    c.poly([(4, 7), (10, 8), (10, 17), (4, 16)], "1")
    c.poly([(19, 7), (13, 8), (13, 17), (19, 16)], "1")
    for y in (10, 12, 14):
        c.line([(5, y), (9, y + 1)], "3")
        c.line([(18, y), (14, y + 1)], "3")
    c.rect(11, 17, 12, 22, "4")
    return c.finish(bevel="12")


def rewind():
    # Two left-pointing blade tips.
    c = Canvas()
    c.poly([(11, 4), (11, 20), (2, 12)], "3")
    c.poly([(21, 4), (21, 20), (12, 12)], "1")
    c.rect(10, 9, 10, 15, "1")
    c.rect(20, 9, 20, 15, "3")
    return c.finish(bevel="13")


def gauge():
    # Brass alchemist's dial.
    c = Canvas()
    c.circle(12, 12, 10, "2")
    c.circle(12, 12, 7, "4")
    for a in range(-210, 31, 60):
        c.put(round(12 + 6 * math.cos(math.radians(a))),
              round(12 + 6 * math.sin(math.radians(a))), "1")
    c.line([(12, 12), (17, 7)], "1", 1)
    c.circle(12, 12, 2, "2")
    return c.finish()


def smartphone():
    # Slate with a gold frame and a silver sword on the screen.
    c = Canvas()
    c.rect(6, 2, 17, 21, "2")
    c.rect(7, 4, 16, 17, "4")
    c.rect(8, 5, 15, 16, "3")
    c.rect(11, 6, 12, 13, "1")
    c.put(11, 5, "9")
    c.rect(9, 14, 14, 14, "2")
    c.rect(11, 15, 12, 16, "2")
    c.rect(10, 19, 13, 20, "3")
    return c.finish()


ICONS = dict(house=house, gamepad=gamepad, users=users, notebook=notebook, activity=activity,
             keyboard=keyboard, layers=layers, camera=camera, book=book, rewind=rewind,
             gauge=gauge, smartphone=smartphone)
