"""Omamori concepts: a lucky charm for each Stand. Ideas only: nothing here is in the game.

Each charm is shown from both sides: the front has the Stand's symbol, the back a four-kanji blessing.
Pixel art like the mod's other pictures: a side is 64x96 texels, drawn 3x in the sheet. King Crimson's
front is the Epitaph face from the HUD and Made in Heaven's the racing clock's dial, both read from the
game's own textures.

    python tools/omamori/make_omamori_concepts.py

writes previews/omamori/concepts.png (all of them) and previews/omamori/<stand>.png (one each, 6x).
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
TEXTURES = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures")
OUT_DIR = os.path.join(ROOT, "previews", "omamori")
FONT_BOLD = "C:/Windows/Fonts/YuGothB.ttc"
FONT = "C:/Windows/Fonts/YuGothM.ttc"

W, H = 64, 96           # one side, in texels
MID = (W - 1) / 2       # 31.5: x and W-1-x mirror each other
SCALE = 3               # in the sheet
SOLO_SCALE = 6          # in the one-Stand pictures

# The pouch: flat bottom, the top corners cut off, a cord knotted on top.
TOP, SHOULDER = 16, 7
LEFT, RIGHT, BOTTOM = 5, 58, 93

# The back's paper label and its four kanji.
LABEL = (19, 28, 44, 91)
KANJI_SIZE = 14
KANJI_STEP = 15


def mirrored(x):
    """x folded onto the left half, so a pattern drawn from it is mirror-symmetric."""
    return x if x <= MID else W - 1 - x


def hexc(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def shade(c, f):
    """Darker (f < 1) or lighter (f > 1) version of a colour."""
    if f <= 1:
        return tuple(int(v * f) for v in c[:3]) + (c[3],)
    return tuple(int(v + (255 - v) * (f - 1)) for v in c[:3]) + (c[3],)


# --- the pouch's shape ------------------------------------------------------------------------------

def pouch_mask():
    m = Image.new("L", (W, H), 0)
    ImageDraw.Draw(m).polygon(
        [(LEFT + SHOULDER, TOP), (RIGHT - SHOULDER, TOP), (RIGHT, TOP + SHOULDER), (RIGHT, BOTTOM),
         (LEFT, BOTTOM), (LEFT, TOP + SHOULDER)], fill=255)
    return np.array(m) > 0


def erode(a, n):
    for _ in range(n):
        b = a.copy()
        b[1:, :] &= a[:-1, :]
        b[:-1, :] &= a[1:, :]
        b[:, 1:] &= a[:, :-1]
        b[:, :-1] &= a[:, 1:]
        a = b
    return a


MASK = pouch_mask()
OUTLINE = MASK & ~erode(MASK, 1)
TRIM = erode(MASK, 1) & ~erode(MASK, 3)
INNER = erode(MASK, 3)


# --- backgrounds ------------------------------------------------------------------------------------

def lattice(base, line, size, offset=0):
    def bg(x, y):
        i = mirrored(x)
        return line if (i + y + offset) % size == 0 or (i - y + offset) % size == 0 else base
    return bg


def diamond_checks(a, b, size):
    def bg(x, y):
        i = mirrored(x) + 0.5
        return a if (math.floor((i + y) / size) + math.floor((i - y) / size)) % 2 == 0 else b
    return bg


def dotted(base, dot, spots):
    """A base colour with small marks at mirrored spots: spots maps (x, y) on the left half to a colour."""
    def bg(x, y):
        return spots.get((mirrored(x), y), base)
    return bg


def scattered(shape, step_x, step_y, colour, seed, jitter=1):
    """shape: a list of (dx, dy) pixels; repeated on a staggered grid over the left half, mirrored."""
    rnd = random.Random(seed)
    spots = {}
    for row, y0 in enumerate(range(TOP + 4, BOTTOM, step_y)):
        for x0 in range(LEFT + 3 + (step_x // 2 if row % 2 else 0), 32, step_x):
            jx, jy = rnd.randint(-jitter, jitter), rnd.randint(-jitter, jitter)
            for dx, dy in shape:
                x, y = x0 + jx + dx, y0 + jy + dy
                if x <= MID:
                    spots[(x, y)] = colour
    return spots


STAR_SMALL = [(0, -1), (-1, 0), (0, 0), (1, 0), (0, 1)]
HEART = [(-1, 0), (0, 0), (2, 0), (3, 0), (-1, 1), (0, 1), (1, 1), (2, 1), (3, 1), (0, 2), (1, 2), (2, 2),
         (1, 3)]
DOT = [(0, 0), (1, 0), (0, 1), (1, 1)]
FLOWER = [(0, -1), (-1, 0), (1, 0), (0, 1)]


# --- the cord ---------------------------------------------------------------------------------------

def cord(img, colour, front):
    d = ImageDraw.Draw(img)
    dark = shade(colour, 0.6)
    # the loop it hangs from
    d.arc((25, 0, 38, 15), 180, 360, fill=dark, width=3)
    d.arc((25, 0, 38, 15), 180, 360, fill=colour, width=2)
    d.line((26, 7, 27, TOP), fill=colour, width=2)
    d.line((37, 7, 36, TOP), fill=colour, width=2)
    if front:
        # a knot with a loop on each side
        for box in ((19, TOP - 3, 28, TOP + 4), (35, TOP - 3, 44, TOP + 4)):
            d.ellipse(box, outline=dark, width=3)
            d.ellipse(box, outline=colour, width=2)
        d.rounded_rectangle((27, TOP - 3, 36, TOP + 4), radius=3, fill=dark)
        d.rounded_rectangle((28, TOP - 2, 35, TOP + 3), radius=2, fill=colour)
        d.line((30, TOP - 2, 33, TOP - 2), fill=shade(colour, 1.35))   # lit from above
        # the two ends hanging down
        for x in (29, 34):
            d.line((x, TOP + 4, x, TOP + 9), fill=colour, width=1)
            d.point((x, TOP + 10), fill=dark)
    else:
        # tied across in an X
        for a, b in (((25, TOP - 4), (38, TOP + 6)), ((38, TOP - 4), (25, TOP + 6))):
            d.line(a + b, fill=dark, width=3)
            d.line(a + b, fill=colour, width=2)
        d.rectangle((30, TOP - 1, 33, TOP + 2), fill=colour)


# --- the back's label -------------------------------------------------------------------------------

def label(layer, s):
    d = ImageDraw.Draw(layer)
    d.fontmode = "1"   # no smoothing: whole texels, like the rest
    x0, y0, x1, y1 = LABEL
    d.rectangle((x0, y0, x1, y1), fill=s.label, outline=s.label_edge)
    d.rectangle((x0 + 2, y0 + 2, x1 - 2, y1 - 2), outline=shade(s.label, 0.82))
    font = ImageFont.truetype(FONT_BOLD, KANJI_SIZE)
    top = (y0 + y1 + 1) / 2 - KANJI_STEP * len(s.kanji) / 2
    for k, ch in enumerate(s.kanji):
        d.text((MID + 0.5, top + KANJI_STEP * (k + 0.5) + 0.5), ch, font=font, fill=s.ink, anchor="mm")


# --- the fronts -------------------------------------------------------------------------------------

def in_ellipse(x, y, cx, cy, rx, ry):
    return ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1


def outline_layer(layer, colour):
    """A one-texel outline round everything drawn on the layer so far."""
    a = np.array(layer)[:, :, 3] > 0
    grown = a.copy()
    grown[1:, :] |= a[:-1, :]
    grown[:-1, :] |= a[1:, :]
    grown[:, 1:] |= a[:, :-1]
    grown[:, :-1] |= a[:, 1:]
    px = layer.load()
    for y, x in zip(*np.nonzero(grown & ~a)):
        px[int(x), int(y)] = colour


def umbrella(layer):
    """Wonder of U: a red paper umbrella the rain doesn't get through."""
    px = layer.load()
    cx, cy, rx, ry = MID, 46, 21, 14
    red, rib = hexc("#b8323a"), hexc("#ecd9b4")
    for y in range(cy - ry, cy + 1):
        half = rx * math.sqrt(max(0.0, 1 - ((y - cy) / ry) ** 2))
        for x in range(W):
            if half <= 0 or abs(x - cx) > half:
                continue
            u = (x - cx) / half
            c = red if abs(u) < 0.72 else shade(red, 0.78)
            if y < cy - ry + 5:
                c = shade(c, 1.12)
            if any(abs((u - k / 3) * half) < 0.5 for k in (-2, -1, 1, 2)) or abs(x - cx) < 0.6:
                c = rib
            if y == cy:
                c = shade(red, 0.6)
            px[x, y] = c
    brown = hexc("#7a5230")
    d = ImageDraw.Draw(layer)
    d.rectangle((31, cy - ry - 3, 32, cy - ry), fill=shade(brown, 0.8))
    d.rectangle((31, cy + 1, 32, 76), fill=brown)
    d.arc((25, 71, 33, 81), 0, 180, fill=brown, width=2)
    outline_layer(layer, hexc("#14162b"))
    # drops splashing off the top
    for x, y in ((18, 36), (23, 31), (40, 31), (45, 36), (31, 27), (13, 42), (50, 42)):
        px[x, y] = hexc("#cfd7f2")


def wou_bg(x, y):
    base, drop = hexc("#262a52"), hexc("#7f8bc0")
    sheltered = abs(x - MID) < 22 and y > 46
    if not sheltered:
        # rain falling to the lower left in short streaks
        k = (x + y // 2)
        if k % 7 == 0 and (y + 3 * (k // 7)) % 9 < 4:
            return drop
    return base


def epitaph(layer):
    """King Crimson: the Epitaph face, the same as on the HUD, glaring."""
    tex = os.path.join(TEXTURES, "gui", "epitaph")
    face = Image.open(os.path.join(tex, "face.png")).convert("RGBA")
    pupil = Image.open(os.path.join(tex, "pupil.png")).convert("RGBA")
    top = Image.open(os.path.join(tex, "face_top.png")).convert("RGBA")
    pic = face.copy()
    pic.alpha_composite(pupil, (12, 18))   # the glare: low and inward (make_epitaph_hud's PUPIL_OFFSETS)
    pic.alpha_composite(pupil, (26, 18))
    pic.alpha_composite(top)
    layer.alpha_composite(pic, (12, 36))


def clock(layer):
    """Made in Heaven: the racing clock's dial, its hands at ten past ten."""
    dial = Image.open(os.path.join(TEXTURES, "gui", "racing_clock", "dial.png")).convert("RGBA")
    pic = dial.copy()
    d = ImageDraw.Draw(pic)
    c = (19.5, 19.5)
    ink = hexc("#2b2433")
    for turns, length, colour in ((10 / 12, 8, ink), (2 / 12, 12, ink), (0.55, 13, hexc("#c8283c"))):
        a = turns * 2 * math.pi
        d.line((c[0], c[1], c[0] + length * math.sin(a), c[1] - length * math.cos(a)), fill=colour)
    d.rectangle((19, 19, 20, 20), fill=hexc("#d6b04c"))
    layer.alpha_composite(pic, (12, 36))


def mih_bg(x, y):
    bands = ["#bdf2df", "#cff4ea", "#e3f3f7", "#ecebf8", "#f4dcef", "#f6c3df"]
    t = (y - TOP) / (BOTTOM - TOP)
    k = min(len(bands) - 1, int(t * len(bands)))
    i = mirrored(x)
    if (i * 7 + y * 3) % 23 == 0 and (i + y) % 4 == 0:
        return hexc("#ffffff")
    return hexc(bands[k])


def star(layer):
    """Star Platinum: the Joestar star, bevelled, with speed lines."""
    px = layer.load()
    cx, cy, r_out, r_in = MID, 56, 18, 7.5
    light, dark = hexc("#f6d35c"), hexc("#d29a22")
    for y in range(H):
        for x in range(W):
            dx, dy = x - cx, y - cy
            r = math.hypot(dx, dy)
            a = math.atan2(dx, -dy) % (2 * math.pi)     # 0 = straight up, clockwise
            sector = ((a + math.pi / 5) % (2 * math.pi / 5)) / (2 * math.pi / 5)   # 0..1 across a point, tip at 0.5
            t = abs(sector - 0.5) * 2                     # 0 at a point's tip, 1 at an inner corner
            p_tip = (r_out, 0.0)
            ang = t * math.pi / 5
            p_in = (r_in * math.cos(math.pi / 5), r_in * math.sin(math.pi / 5))
            # where the ray at angle ang meets the edge from the tip to the inner corner
            ex, ey = p_in[0] - p_tip[0], p_in[1] - p_tip[1]
            denom = math.cos(ang) * ey - math.sin(ang) * ex
            edge = (p_tip[0] * ey - p_tip[1] * ex) / denom if denom else r_out
            if r <= edge:
                px[x, y] = light if sector < 0.5 else dark
    outline_layer(layer, hexc("#5a3a08"))


def sp_bg(x, y):
    base, line = hexc("#33246a"), hexc("#43318a")
    dx, dy = x - MID, y - 56
    a = math.atan2(dy, dx)
    if math.hypot(dx, dy) > 21 and int((a + math.pi) / (2 * math.pi) * 40) % 3 == 0:
        return line
    return SP_STARS.get((mirrored(x), y), base)


SP_STARS = scattered(STAR_SMALL, 9, 9, hexc("#f2c94c"), seed=4)


def road_roller(layer):
    """The World: the road roller."""
    d = ImageDraw.Draw(layer)
    yellow, ydark = hexc("#f2c230"), hexc("#c48f12")
    ink = hexc("#2a2010")
    # body and the frame over the drum
    d.rectangle((20, 52, 52, 64), fill=yellow)
    d.rectangle((20, 61, 52, 64), fill=ydark)
    d.rectangle((11, 51, 27, 56), fill=yellow)
    d.rectangle((11, 55, 27, 56), fill=ydark)
    # cab
    d.rectangle((36, 35, 51, 52), fill=yellow)
    d.rectangle((34, 32, 53, 35), fill=ydark)
    d.rectangle((39, 38, 48, 47), fill=hexc("#a8d8ea"))
    d.line((39, 38, 42, 38), fill=hexc("#e6f6fb"))
    # exhaust
    d.rectangle((28, 42, 30, 52), fill=hexc("#4a4a4a"))
    d.rectangle((27, 41, 31, 42), fill=hexc("#2e2e2e"))
    # the big front drum and the back wheel
    d.ellipse((10, 56, 28, 74), fill=hexc("#5a5a5a"))
    d.ellipse((13, 59, 25, 71), fill=hexc("#777777"))
    d.ellipse((17, 63, 21, 67), fill=hexc("#3c3c3c"))
    d.ellipse((39, 61, 53, 75), fill=hexc("#2a2a2a"))
    d.ellipse((43, 65, 49, 71), fill=hexc("#9a9a9a"))
    d.point((46, 68), fill=hexc("#3c3c3c"))
    outline_layer(layer, ink)


TW_HEARTS = scattered(HEART, 10, 10, hexc("#e8c547"), seed=7, jitter=0)


def tw_bg(x, y):
    return TW_HEARTS.get((mirrored(x), y), hexc("#1f4a32"))


def ladybug(layer):
    """Gold Experience: Giorno's ladybug brooch."""
    px = layer.load()
    gold, light, dark = hexc("#e9b93a"), hexc("#f7dc7a"), hexc("#b5821c")
    ink = hexc("#3a2414")
    cx, cy = MID, 58
    for y in range(H):
        for x in range(W):
            if in_ellipse(x, y, cx, cy, 14.5, 16):
                c = gold
                if in_ellipse(x, y, cx, cy - 6, 9, 7) and abs(x - cx) > 3:
                    c = light
                if not in_ellipse(x, y, cx, cy + 1, 12.5, 14):
                    c = dark
                if abs(x - cx) < 1 and y > cy - 12:
                    c = ink
                for sx, sy, r in ((7, -6, 2.6), (9, 3, 2.6), (5, 10, 2.2)):
                    if math.hypot(abs(x - cx) - sx, y - (cy + sy)) < r:
                        c = ink
                px[x, y] = c
            elif in_ellipse(x, y, cx, cy - 15, 8, 5.5) and y < cy - 12:
                px[x, y] = ink
    for x in (27, 36):
        px[x, cy - 17] = hexc("#f4efe6")
    outline_layer(layer, ink)


GE_FLOWERS = scattered(FLOWER, 9, 10, hexc("#fbe8f0"), seed=11)
GE_LEAVES = scattered([(0, 0), (1, 0), (1, -1)], 9, 10, hexc("#5fae5b"), seed=12, jitter=2)


def ge_bg(x, y):
    i = mirrored(x)
    if (i, y) in GE_FLOWERS:
        return GE_FLOWERS[(i, y)]
    if (i, y) in GE_LEAVES:
        return GE_LEAVES[(i, y)]
    return hexc("#d65a92")


def hand(layer):
    """The Hand: its right hand, raised, with the strip of space it just erased."""
    d = ImageDraw.Draw(layer)
    skin, shade_c = hexc("#cfe6f2"), hexc("#8fb8d0")
    # palm-forward right hand: little finger on the viewer's left, thumb on the right
    fingers = [(22, 41), (27, 36), (32, 34), (37, 37)]
    for x0, top in fingers:
        d.rounded_rectangle((x0, top, x0 + 3, 56), radius=1, fill=skin)
        d.line((x0 + 3, top + 2, x0 + 3, 56), fill=shade_c)
    d.rounded_rectangle((22, 50, 40, 70), radius=3, fill=skin)
    d.polygon([(39, 54), (44, 47), (47, 49), (42, 60), (39, 62)], fill=skin)
    d.line((40, 59, 44, 51), fill=shade_c)
    d.rectangle((23, 70, 39, 76), fill=shade_c)
    d.line((25, 58, 37, 62), fill=shade_c)       # a palm crease
    outline_layer(layer, hexc("#0f1c30"))


def hand_bg(x, y):
    base, stripe = hexc("#1d3557"), hexc("#2c4a75")
    void, edge = hexc("#070a14"), hexc("#a8dadc")
    band = (x - MID) * 0.9 + (y - 58)
    if abs(band) < 6:
        return void
    if abs(band) < 7:
        return edge
    return stripe if (x + y) % 6 < 2 else base


def zipper(layer):
    """Sticky Fingers: a zipper, half open."""
    px = layer.load()
    d = ImageDraw.Draw(layer)
    tape, gold, gdark = hexc("#d9dde8"), hexc("#e3bd4a"), hexc("#a87f1c")
    ink = hexc("#0d1530")
    # closed above the slider
    d.rectangle((26, 22, 37, 52), fill=tape)
    for k, y in enumerate(range(23, 52, 2)):
        if k % 2 == 0:
            d.rectangle((28, y, 31, y + 1), fill=gold)
            px[28, y + 1] = gdark
        else:
            d.rectangle((32, y, 35, y + 1), fill=gold)
            px[35, y + 1] = gdark
    # open below it: the two sides part, showing what's inside
    for y in range(57, 90):
        spread = (y - 57) * 0.33
        left, right = 31 - spread, 32 + spread
        for x in range(W):
            if left - 1.5 < x < right + 1.5:
                px[x, y] = hexc("#0a0f1f")
            if left - 6 <= x <= left - 2 or right + 2 <= x <= right + 6:
                px[x, y] = tape
            if left - 2 <= x <= left or right <= x <= right + 2:
                px[x, y] = gold if y % 2 else gdark
    for x, y in ((31, 72), (33, 80), (30, 85)):
        px[x, y] = hexc("#f4f0ff")
    # the slider and its pull
    d.rounded_rectangle((26, 50, 37, 58), radius=2, fill=gold)
    d.line((27, 51, 36, 51), fill=hexc("#f4dc8a"))
    d.rounded_rectangle((29, 57, 34, 70), radius=2, fill=gold)
    d.rectangle((31, 65, 32, 67), fill=gdark)
    outline_layer(layer, ink)


SF_DOTS = scattered(DOT, 8, 8, hexc("#eef1f6"), seed=3, jitter=0)


def sf_bg(x, y):
    return SF_DOTS.get((mirrored(x), y), hexc("#1f2d52"))


def crest(layer):
    """D4C: a stars-and-stripes shield."""
    px = layer.load()
    blue, red, white = hexc("#23408e"), hexc("#c8283c"), hexc("#f5f5f5")
    gold = hexc("#d4a93a")
    for y in range(34, 82):
        for x in range(W):
            i = mirrored(x)
            if y <= 62:
                inside = i >= 16
            else:
                # the sides curve in to a point at the bottom
                t = (y - 62) / (81 - 62)
                inside = abs(x - MID) <= 15.5 * math.sqrt(max(0.0, 1 - t * t))
            if not inside:
                continue
            edge = i == 16 if y <= 62 else False
            if y <= 35 or edge:
                c = gold
            elif y <= 49:
                c = blue
            else:
                c = red if (i - 16) // 3 % 2 == 0 else white
            px[x, y] = c
    for x, y in ((22, 40), (27, 44), (31, 39), (21, 46), (26, 38)):
        for dx, dy in STAR_SMALL:
            for xx in (x + dx, W - 1 - (x + dx)):
                px[xx, y + dy] = white
    outline_layer(layer, hexc("#1a1030"))


D4C_STARS = scattered(STAR_SMALL, 9, 9, hexc("#2b4f9e"), seed=21)


def d4c_bg(x, y):
    return D4C_STARS.get((mirrored(x), y), hexc("#f0b8cc"))


def capsules(layer):
    """Purple Haze: the virus capsules on its fists."""
    d = ImageDraw.Draw(layer)
    glass, fluid, shell = hexc("#d8f5e0"), hexc("#b5e04a"), hexc("#c04fa0")
    for x0, x1, top in ((14, 22, 46), (27, 36, 40), (41, 49, 46)):
        bottom = top + 24
        mid = (top + bottom) // 2
        d.rounded_rectangle((x0, top, x1, bottom), radius=4, fill=shell)
        d.rounded_rectangle((x0, top, x1, mid + 2), radius=4, fill=glass)
        d.rectangle((x0, mid - 1, x1, mid), fill=glass)
        d.rectangle((x0 + 1, mid - 7, x1 - 1, mid), fill=fluid)
        d.line((x0 + 2, top + 3, x0 + 2, mid - 2), fill=hexc("#ffffff"))
        d.line((x0, mid + 1, x1, mid + 1), fill=hexc("#7a2a6a"))
        d.line((x1 - 1, mid + 3, x1 - 1, bottom - 3), fill=shade(shell, 0.75))
    outline_layer(layer, hexc("#1e0b30"))


def ph_bg(x, y):
    return diamond_checks(hexc("#5b2d8a"), hexc("#4a2373"), 5)(x, y)


# --- the Stands -------------------------------------------------------------------------------------

class Charm:
    def __init__(self, key, name, kanji, romaji, meaning, bg, front, trim, edge, cord, label, ink,
                 label_edge=None, back_bg=None):
        self.key, self.name, self.kanji, self.romaji, self.meaning = key, name, kanji, romaji, meaning
        self.bg, self.front, self.back_bg = bg, front, back_bg or bg
        self.trim, self.edge, self.cord = hexc(trim), hexc(edge), hexc(cord)
        self.label, self.ink = hexc(label), hexc(ink)
        self.label_edge = hexc(label_edge) if label_edge else self.trim


CHARMS = [
    Charm("wonder_of_u", "Wonder of U", "厄除御守", "yakuyoke omamori", "wards off misfortune (the one in the game)",
          wou_bg, umbrella, "#b5bccf", "#14162b", "#c0392b", "#ece4cf", "#262a52"),
    Charm("king_crimson", "King Crimson", "絶頂祈願", "zetchō kigan", "to stay at the top",
          lattice(hexc("#a3122a"), hexc("#f1e9e4"), 8, 4), epitaph, "#efe6e0", "#3a0610", "#ee92b2",
          "#f6efe8", "#a3122a"),
    Charm("made_in_heaven", "Made in Heaven", "天国成就", "tengoku jōju", "Heaven, reached",
          mih_bg, clock, "#d6b04c", "#5e4a1c", "#6fd6b5", "#fdfcff", "#b0307a"),
    Charm("star_platinum", "Star Platinum", "必勝祈願", "hisshō kigan", "certain victory",
          sp_bg, star, "#e0b43e", "#1a1038", "#f2c94c", "#f2c94c", "#33246a", "#fff0b8"),
    Charm("the_world", "The World", "世界制覇", "sekai seiha", "ruling the world",
          tw_bg, road_roller, "#c9a227", "#0f2418", "#2f7d4a", "#f2c230", "#1f4a32", "#fff2b0"),
    Charm("gold_experience", "Gold Experience", "大願成就", "taigan jōju", "a great dream come true",
          ge_bg, ladybug, "#e9b93a", "#5a1636", "#5fae5b", "#f7e3a0", "#7a1f4f"),
    Charm("the_hand", "The Hand", "縁切祈願", "enkiri kigan", "cutting ties",
          hand_bg, hand, "#a8dadc", "#0b1526", "#457b9d", "#e4f2f6", "#1d3557"),
    Charm("sticky_fingers", "Sticky Fingers", "縁結御守", "enmusubi omamori", "tying bonds",
          sf_bg, zipper, "#e3bd4a", "#0d1530", "#e3bd4a", "#f4f4f6", "#1f2d52"),
    Charm("d4c", "D4C", "国家安泰", "kokka antai", "a nation at peace",
          d4c_bg, crest, "#23408e", "#0e1a3c", "#c8283c", "#fbfbfd", "#23408e"),
    Charm("purple_haze", "Purple Haze", "無病息災", "mubyō sokusai", "good health (it's Purple Haze)",
          ph_bg, capsules, "#9bd34a", "#1e0b30", "#9bd34a", "#dff5c0", "#4a2373"),
]


def draw_side(s, front):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    bg = s.bg if front else s.back_bg
    for y in range(H):
        for x in range(W):
            if INNER[y, x]:
                px[x, y] = bg(x, y)
            elif TRIM[y, x]:
                px[x, y] = shade(s.trim, 1.25) if OUTLINE[y - 1, x] else s.trim   # lit along the top
            elif OUTLINE[y, x]:
                px[x, y] = s.edge
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    if front:
        s.front(layer)
    else:
        label(layer, s)
    a = np.array(layer)
    a[:, :, 3] = np.where(INNER, a[:, :, 3], 0)
    img.alpha_composite(Image.fromarray(a))
    cord(img, s.cord, front)
    return img


def pair(s, scale):
    front, back = draw_side(s, True), draw_side(s, False)
    gap = 4
    pic = Image.new("RGBA", (W * 2 + gap, H), (0, 0, 0, 0))
    pic.alpha_composite(front, (0, 0))
    pic.alpha_composite(back, (W + gap, 0))
    return pic.resize((pic.width * scale, pic.height * scale), Image.NEAREST)


PAPER = (236, 230, 218, 255)
INK = (40, 32, 30, 255)
SOFT_INK = (110, 98, 90, 255)


def caption(d, x, y, s, size):
    d.text((x, y), s.name, font=ImageFont.truetype(FONT_BOLD, size), fill=INK, anchor="mt")
    d.text((x, y + size + 6), f"{s.kanji}  {s.romaji}", font=ImageFont.truetype(FONT_BOLD, int(size * 0.8)),
           fill=INK, anchor="mt")
    d.text((x, y + size * 2 + 8), s.meaning, font=ImageFont.truetype(FONT, int(size * 0.72)),
           fill=SOFT_INK, anchor="mt")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    cols, cell_pad, top = 5, 44, 80
    pw, ph = (W * 2 + 4) * SCALE, H * SCALE
    cell_w, cell_h = pw + cell_pad, ph + 110
    rows = math.ceil(len(CHARMS) / cols)
    sheet = Image.new("RGBA", (cols * cell_w + cell_pad, top + rows * cell_h + 20), PAPER)
    d = ImageDraw.Draw(sheet)
    d.text((sheet.width / 2, 28), "Omamori concepts: front (the Stand) and back (the blessing)",
           font=ImageFont.truetype(FONT_BOLD, 30), fill=INK, anchor="mt")
    for n, s in enumerate(CHARMS):
        cx = cell_pad + (n % cols) * cell_w
        cy = top + (n // cols) * cell_h
        sheet.alpha_composite(pair(s, SCALE), (cx, cy))
        caption(d, cx + pw / 2, cy + ph + 14, s, 22)

        solo = pair(s, SOLO_SCALE)
        page = Image.new("RGBA", (solo.width + 80, solo.height + 150), PAPER)
        page.alpha_composite(solo, (40, 30))
        caption(ImageDraw.Draw(page), page.width / 2, solo.height + 50, s, 30)
        page.convert("RGB").save(os.path.join(OUT_DIR, s.key + ".png"))
    sheet.convert("RGB").save(os.path.join(OUT_DIR, "concepts.png"))
    print("wrote", os.path.join(OUT_DIR, "concepts.png"))


if __name__ == "__main__":
    main()
