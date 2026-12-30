"""Omamori: a lucky charm themed after each Stand. The ones in IN_GAME are items in the game (no use yet,
the user's ask: in the game for now); the rest are concepts.

Only words: the same four-kanji blessing on both sides, top to bottom. No pictures and no names: each
Stand shows in the cloth's pattern, the label's frame and one effect of its own (King Crimson's erased
moment, The World's stopped time, The Hand's erased strip, ...). Pixel art like the mod's other
pictures: a side is 64x96 texels, drawn 3x in the sheet.

    python tools/omamori/make_omamori.py

writes previews/omamori/concepts.png (all of them) and previews/omamori/<stand>.png (one each, 6x), and for
each in IN_GAME its item textures (textures/item/omamori/<stand>_front.png and _back.png: the charm in the
middle of a 96x96 square) and its item model (models/item/<stand>_omamori.json). The model is two flat faces
back to back, the front art facing the viewer and the back art behind it: an ordinary item model shows a
mirror image of its front on the back, which would put the kanji backwards.
"""
import json
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(ROOT, "previews", "omamori")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
TEXTURE_DIR = os.path.join(ASSETS, "textures", "item", "omamori")
MODEL_DIR = os.path.join(ASSETS, "models", "item")

# The charms that are items in the game ("<stand>_omamori", ModItems.OMAMORI), the user's pick.
IN_GAME = ["king_crimson", "the_hand", "sticky_fingers", "star_platinum"]
FONT_BOLD = "C:/Windows/Fonts/YuGothB.ttc"
FONT = "C:/Windows/Fonts/YuGothM.ttc"

W, H = 64, 96           # one side, in texels
MID = (W - 1) / 2       # 31.5: x and W-1-x mirror each other
SCALE = 3               # in the sheet
SOLO_SCALE = 6          # in the one-Stand pictures

# The pouch: flat bottom, the top corners cut off, a cord knotted on top.
TOP, SHOULDER = 16, 7
LEFT, RIGHT, BOTTOM = 5, 58, 93

FRONT_LABEL = (19, 27, 44, 90)
KANJI_SIZE = 14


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


# --- writing ----------------------------------------------------------------------------------------

def glyph(layer, ch, cx, cy, size, ink):
    """One character centred on (cx, cy), in whole texels (no smoothing)."""
    font = ImageFont.truetype(FONT_BOLD, size)
    g = Image.new("RGBA", (size * 2, size * 2), (0, 0, 0, 0))
    d = ImageDraw.Draw(g)
    d.fontmode = "1"
    d.text((size, size), ch, font=font, fill=ink, anchor="mm")
    layer.paste(g, (round(cx - size), round(cy - size)), g)


def column(layer, text, box, size, step, ink, gap=None):
    """Text down the middle of a box. gap = (after which character, how many texels) leaves a space.
    Returns the middle of the gap (or None)."""
    total = step * len(text) + (gap[1] if gap else 0)
    y = (box[1] + box[3] + 1) / 2 - total / 2
    gap_y = None
    for k, ch in enumerate(text):
        glyph(layer, ch, MID + 0.5, y + step / 2, size, ink)
        y += step
        if gap and k == gap[0]:
            gap_y = y + gap[1] / 2
            y += gap[1]
    return gap_y


# --- shared patterns --------------------------------------------------------------------------------

def scattered(shape, step_x, step_y, colour, seed, jitter=1):
    """shape: (dx, dy) pixels, repeated on a staggered grid over the left half (mirrored when drawn)."""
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


STAR = [(0, -1), (-1, 0), (0, 0), (1, 0), (0, 1)]
BIG_STAR = STAR + [(0, -2), (-2, 0), (2, 0), (0, 2)]
HEART = [(-1, 0), (0, 0), (2, 0), (3, 0), (-1, 1), (0, 1), (1, 1), (2, 1), (3, 1), (0, 2), (1, 2), (2, 2),
         (1, 3)]
DOT = [(0, 0), (1, 0), (0, 1), (1, 1)]


def stamp(px, shape, x, y, colour, both_sides=True):
    for dx, dy in shape:
        for xx in ((x + dx, W - 1 - (x + dx)) if both_sides else (x + dx,)):
            if 0 <= xx < W and 0 <= y + dy < H:
                px[xx, y + dy] = colour


def inset(box, n, top=None):
    return (box[0] + n, box[1] + (n if top is None else top), box[2] - n, box[3] - n)


def plain_label(d, box, s, inner_line=True):
    """Draws the label; like every label style, returns the space left inside it for the writing."""
    d.rectangle(box, fill=s.paper, outline=s.frame)
    if inner_line:
        d.rectangle(inset(box, 2), outline=shade(s.paper, 0.82))
    return inset(box, 2)


# --- the cord ---------------------------------------------------------------------------------------

def cord(img, colour, front):
    d = ImageDraw.Draw(img)
    dark = shade(colour, 0.6)
    d.arc((25, 0, 38, 15), 180, 360, fill=dark, width=3)
    d.arc((25, 0, 38, 15), 180, 360, fill=colour, width=2)
    d.line((26, 7, 27, TOP), fill=colour, width=2)
    d.line((37, 7, 36, TOP), fill=colour, width=2)
    if front:
        for box in ((19, TOP - 3, 28, TOP + 4), (35, TOP - 3, 44, TOP + 4)):
            d.ellipse(box, outline=dark, width=3)
            d.ellipse(box, outline=colour, width=2)
        d.rounded_rectangle((27, TOP - 3, 36, TOP + 4), radius=3, fill=dark)
        d.rounded_rectangle((28, TOP - 2, 35, TOP + 3), radius=2, fill=colour)
        d.line((30, TOP - 2, 33, TOP - 2), fill=shade(colour, 1.35))
        for x in (29, 34):
            d.line((x, TOP + 4, x, TOP + 9), fill=colour, width=1)
            d.point((x, TOP + 10), fill=dark)
    else:
        for a, b in (((25, TOP - 4), (38, TOP + 6)), ((38, TOP - 4), (25, TOP + 6))):
            d.line(a + b, fill=dark, width=3)
            d.line(a + b, fill=colour, width=2)
        d.rectangle((30, TOP - 1, 33, TOP + 2), fill=colour)


# --- Wonder of U: rain, puddles, and a label bad luck got to -----------------------------------------

WOU_RIPPLES = set()
for _cx, _cy in ((11, 84), (52, 72), (12, 56), (51, 44), (10, 33)):
    for _y in range(_cy - 2, _cy + 3):
        for _x in range(_cx - 5, _cx + 6):
            if abs(((_x - _cx) / 3.6) ** 2 + ((_y - _cy) / 1.3) ** 2 - 1) < 0.3:
                WOU_RIPPLES.add((_x, _y))


def wou_fabric(x, y):
    if (x, y) in WOU_RIPPLES:
        return hexc("#5c6699")
    k = x + y // 2
    if k % 7 == 0 and (y + 3 * (k // 7)) % 9 < 4:
        return hexc("#7f8bc0")
    return hexc("#262a52")


def wou_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    plain_label(d, box, s)
    px = layer.load()
    x0, y0, x1, y1 = box
    if front:
        # a corner torn off
        for y in range(y0, y0 + 7):
            for x in range(x1 - 6, x1 + 1):
                k = (x1 - x) + (y - y0)
                if k < 5:
                    px[x, y] = (0, 0, 0, 0)
                elif k == 5:
                    px[x, y] = shade(s.paper, 0.7)
    else:
        # a water stain
        for y in range(y1 - 12, y1 - 2):
            for x in range(x0 + 2, x0 + 12):
                if ((x - x0 - 6) / 4.2) ** 2 + ((y - y1 + 7) / 3.2) ** 2 < 1:
                    px[x, y] = shade(px[x, y], 0.9)
    # drops splashing off its top edge
    for x, dy in ((21, 1), (25, 2), (31, 1), (38, 2), (42, 1)):
        if x < x1 - 6 or not front:
            px[x, y0 - dy] = hexc("#cfd7f2")
    return inset(box, 2)


# --- King Crimson: its lattice, and a moment erased right through it ----------------------------------

def kc_fabric(x, y):
    i = mirrored(x)
    if (i + y + 4) % 8 == 0 or (i - y + 4) % 8 == 0:
        return hexc("#f1e9e4")
    return hexc("#a3122a")


def erased_band(img, y_mid, half, seed):
    """Time Erase's purple space, starry, its edges jagged and pink like the sweep."""
    rnd = random.Random(seed)
    px = img.load()
    for x in range(W):
        top = round(y_mid - half) + rnd.choice((-1, 0, 0, 1))
        bottom = round(y_mid + half) + rnd.choice((-1, 0, 0, 1))
        for y in range(top, bottom + 1):
            if not MASK[y, x] or OUTLINE[y, x]:
                continue
            if y in (top, bottom):
                c = hexc("#ff4fa0")
            elif y in (top + 1, bottom - 1):
                c = hexc("#5a1f86")
            else:
                c = hexc("#efe0ff") if rnd.random() < 0.07 else hexc("#1c0b33")
            px[x, y] = c


def kc_post(img, s, front):
    erased_band(img, s.gap_y, 3.0, seed=5 if front else 6)


# --- Made in Heaven: a sky running past, the trim marked like a clock --------------------------------

MIH_STREAKS = {}
_rnd = random.Random(9)
for _ in range(26):
    _y = _rnd.randint(TOP + 3, BOTTOM - 3)
    _x0 = _rnd.randint(LEFT, RIGHT - 6)
    _length = _rnd.randint(4, 10)
    for _k in range(_length):
        MIH_STREAKS[(_x0 + _k, _y)] = _k / _length     # 0 at the faint tail, 1 at the head


def mih_fabric(x, y):
    bands = ["#bdf2df", "#cff4ea", "#e3f3f7", "#ecebf8", "#f4dcef", "#f6c3df"]
    base = hexc(bands[min(len(bands) - 1, int((y - TOP) / (BOTTOM - TOP) * len(bands)))])
    if (x, y) in MIH_STREAKS:
        return shade(base, 1.25 + 0.6 * MIH_STREAKS[(x, y)])
    return base


def mih_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    plain_label(d, box, s, inner_line=False)
    d.rectangle((box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1), outline=s.frame)
    mark = shade(s.frame, 0.55)
    x0, y0, x1, y1 = box
    xm, ym = (x0 + x1) // 2, (y0 + y1) // 2
    # twelve, three, six and nine on its frame
    d.rectangle((xm, y0, xm + 1, y0 + 2), fill=mark)
    d.rectangle((xm, y1 - 2, xm + 1, y1), fill=mark)
    d.rectangle((x0, ym, x0 + 2, ym + 1), fill=mark)
    d.rectangle((x1 - 2, ym, x1, ym + 1), fill=mark)
    return inset(box, 2)


def mih_post(img, s, front):
    px = img.load()
    mark = shade(s.trim, 0.55)
    for y in range(H):
        for x in range(W):
            if not TRIM[y, x]:
                continue
            side = x <= LEFT + 2 or x >= RIGHT - 2
            if (side and y > TOP + SHOULDER + 2 and y % 6 == 0) or (y >= BOTTOM - 2 and mirrored(x) % 6 == 2):
                px[x, y] = mark


# --- Star Platinum: a starry night, a gold label with a star at each corner --------------------------

SP_STARS = scattered(STAR, 11, 11, hexc("#f6d35c"), seed=4)


def sp_fabric(x, y):
    spot = SP_STARS.get((mirrored(x), y))
    if spot:
        return spot
    dx, dy = x - MID, y - 58
    if int((math.atan2(dy, dx) + math.pi) / (2 * math.pi) * 48) % 3 == 0:
        return hexc("#906ad6")      # the rush's speed lines
    return hexc("#7d55c7")


def sp_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    plain_label(d, box, s, inner_line=False)
    d.rectangle((box[0] + 2, box[1] + 2, box[2] - 2, box[3] - 2), outline=s.ink)
    px = layer.load()
    for x, y in ((box[0], box[1]), (box[0], box[3])):
        stamp(px, BIG_STAR, x, y, hexc("#fff3c0"))
        stamp(px, [(0, 0)], x, y, hexc("#d29a22"))
    return inset(box, 2)


# --- The World: gold with its green hearts, and time stopped in a bubble spreading from the middle ---

TW_HEARTS = scattered(HEART, 10, 10, hexc("#2f8a4e"), seed=7, jitter=0)


def tw_fabric(x, y):
    i = mirrored(x)
    return TW_HEARTS.get((i, y)) or (hexc("#f0cc55") if (i + y) % 4 == 0 else hexc("#e8c040"))


def tw_post(img, s, front):
    """Time stopping: on the front a bubble starts to spread from the middle, a bright ring at its edge;
    on the back it has taken everything. Inside it the world is a black-and-white negative, tinted cold."""
    a = np.array(img).astype(float)
    yy, xx = np.mgrid[0:H, 0:W]
    r = np.hypot(xx - MID, (yy - 58) * 0.8) / 15 if front else np.zeros((H, W))
    solid = a[:, :, 3] > 0
    inside = solid & (r < 1)
    lum = 255 - (0.3 * a[:, :, 0] + 0.59 * a[:, :, 1] + 0.11 * a[:, :, 2])
    for ch, tint in enumerate((0.88, 0.92, 1.0)):
        a[:, :, ch] = np.where(inside, np.clip(lum * tint + 12, 0, 255), a[:, :, ch])
    ring = solid & MASK & (r >= 1) & (r < 1 + 1.2 / 15)
    a[ring, :3] = (240, 236, 255)
    img.paste(Image.fromarray(a.astype(np.uint8)))


# --- Gold Experience: a vine growing up both sides, flowering ---------------------------------------

GE_VINE = {}
for _y in range(TOP + 9, BOTTOM - 2):
    _x = 10 + round(1.4 * math.sin(_y / 3.2))
    GE_VINE[(_x, _y)] = hexc("#3f8f45")
    if _y % 7 == 0:
        _side = 1 if (_y // 7) % 2 else -1
        for _dx, _dy in ((1, -1), (2, -1), (2, -2)):
            GE_VINE[(_x + _dx * _side, _y + _dy)] = hexc("#6cc26a")
    if _y % 14 == 3:
        for _dx, _dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
            GE_VINE[(_x + _dx, _y + _dy)] = hexc("#fff4f8")
        GE_VINE[(_x, _y)] = hexc("#f2c94c")
_R, _D = hexc("#c8322a"), hexc("#2a140c")
LADYBUG = {(1, 0): _D, (2, 0): _D, (3, 0): _D,
           (0, 1): _R, (1, 1): _R, (2, 1): _D, (3, 1): _R, (4, 1): _R,
           (0, 2): _R, (1, 2): _D, (2, 2): _D, (3, 2): _D, (4, 2): _R,
           (0, 3): _R, (1, 3): _R, (2, 3): _D, (3, 3): _R, (4, 3): _R,
           (1, 4): _R, (2, 4): _R, (3, 4): _R}
GE_BUGS = {}
for _ax, _ay in [(15, _y) for _y in range(24, 88, 12)] + [(22, 21)]:
    for (_dx, _dy), _c in LADYBUG.items():
        GE_BUGS[(_ax + _dx - 2, _ay + _dy - 2)] = _c


def ge_fabric(x, y):
    i = mirrored(x)
    return (GE_VINE.get((i, y)) or GE_BUGS.get((i, y))
            or (hexc("#f0c656") if (i + y) % 4 == 0 else hexc("#e8b53a")))


# --- The Hand: stripes, and a strip of everything scraped clean away --------------------------------

def hand_fabric(x, y):
    return hexc("#2c4a75") if (x + y) % 6 < 2 else hexc("#1d3557")


def hand_post(img, s, front):
    px = img.load()
    y_mid = s.gap_y
    for y in range(H):
        for x in range(W):
            if not MASK[y, x] or OUTLINE[y, x]:
                continue
            band = (y - y_mid) + (x - MID) * 0.22
            if abs(band) < 2.6:
                px[x, y] = hexc("#04060c")
            elif abs(band) < 3.6:
                px[x, y] = hexc("#a8dadc")


# --- Sticky Fingers: polka dots, and a label zipped all round ----------------------------------------

SF_DOTS = scattered(DOT, 8, 8, hexc("#eef1f6"), seed=3, jitter=0)


def sf_fabric(x, y):
    return SF_DOTS.get((mirrored(x), y), hexc("#1f2d52"))


def sf_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=s.paper)
    gold, dark = hexc("#e3bd4a"), hexc("#8a6514")
    px = layer.load()
    # two rows of teeth all round, meshing
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            ring = min(x - x0, x1 - x, y - y0, y1 - y)
            if ring > 2:
                continue
            along = x + y
            if ring == 2:
                px[x, y] = s.frame
            elif ring == 1:
                px[x, y] = gold if along % 2 == 0 else dark
            else:
                px[x, y] = dark if along % 2 == 0 else gold
    # the slider at the top right, its pull hanging
    d.rectangle((x1 - 6, y0 - 1, x1 - 1, y0 + 3), fill=gold, outline=dark)
    d.rectangle((x1 - 5, y0 + 4, x1 - 2, y0 + 9), fill=gold, outline=dark)
    d.point((x1 - 4, y0 + 7), fill=dark)
    return inset(box, 3)


# --- D4C: stars, a flag for a frame, and another one of it just beside it ----------------------------

D4C_STARS = scattered(STAR, 9, 9, hexc("#f7f7f7"), seed=21)


def d4c_fabric(x, y):
    return D4C_STARS.get((mirrored(x), y), hexc("#1f3a7a"))


def d4c_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    x0, y0, x1, y1 = box
    # the other one, from the world next door
    d.rectangle((x0 + 3, y0 + 3, x1 + 3, y1 + 2), fill=hexc("#9fb6e6"), outline=hexc("#5d79b8"))
    px = layer.load()
    blue, red, white = hexc("#23408e"), hexc("#c8283c"), hexc("#f5f5f5")
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            ring = min(x - x0, x1 - x, y - y0, y1 - y)
            if y - y0 < 5:
                c = white if (x - x0) % 4 == 2 and (y - y0) == 2 else blue
            elif ring <= 2:
                c = red if ((y - y0) // 2) % 2 == 0 else white
            else:
                c = s.paper
            px[x, y] = c
    return inset(box, 3, top=6)


# --- Purple Haze: checks, virus dripping from the top, a hazard line round the label ----------------

PH_DRIPS = {}
for _x, _length in ((8, 9), (12, 5), (16, 13), (22, 4), (27, 7)):
    for _y in range(TOP + 3, TOP + 3 + _length):
        PH_DRIPS[(_x, _y)] = hexc("#9bd34a")
        PH_DRIPS[(_x + 1, _y)] = hexc("#7ab32e")
    _end = TOP + 3 + _length
    for _dx, _dy in ((-1, 0), (0, 0), (1, 0), (2, 0), (0, 1), (1, 1)):
        PH_DRIPS[(_x + _dx, _end + _dy)] = hexc("#b5e04a") if (_dx, _dy) == (0, 0) else hexc("#9bd34a")


def ph_fabric(x, y):
    i = mirrored(x) + 0.5
    if (math.floor((i + y) / 5) + math.floor((i - y) / 5)) % 2 == 0:
        return hexc("#5b2d8a")
    return hexc("#4a2373")


def ph_label(layer, box, s, front):
    d = ImageDraw.Draw(layer)
    plain_label(d, box, s)
    px = layer.load()
    x0, y0, x1, y1 = box[0] - 2, box[1] - 2, box[2] + 2, box[3] + 2
    for y in range(y0, min(H, y1 + 1)):
        for x in range(x0, x1 + 1):
            if min(x - x0, x1 - x, y - y0, y1 - y) == 0:
                px[x, y] = hexc("#b5e04a") if ((x + y) // 2) % 2 == 0 else hexc("#14081f")
    return inset(box, 2)


def ph_post(img, s, front):
    px = img.load()
    for (x, y), c in PH_DRIPS.items():
        for xx in (x, W - 1 - x):
            if INNER[y, xx]:
                px[xx, y] = c


# --- the Stands -------------------------------------------------------------------------------------

class Charm:
    def __init__(self, key, name, blessing, romaji, meaning, fabric, trim, edge, cord, paper, ink,
                 frame=None, label=None, post=None, gap=None):
        self.key, self.name, self.blessing, self.romaji, self.meaning = key, name, blessing, romaji, meaning
        self.fabric = fabric
        self.trim, self.edge, self.cord = hexc(trim), hexc(edge), hexc(cord)
        self.paper, self.ink = hexc(paper), hexc(ink)
        self.frame = hexc(frame) if frame else self.trim
        self.label = label or (lambda layer, box, s, front: plain_label(ImageDraw.Draw(layer), box, s))
        self.post = post
        self.gap = gap
        self.gap_y = None


CHARMS = [
    Charm("wonder_of_u", "Wonder of U", "厄除御守", "yakuyoke omamori", "wards off misfortune (the one in the game)",
          wou_fabric, "#b5bccf", "#14162b", "#c0392b", "#ece4cf", "#262a52",
          label=wou_label),
    Charm("king_crimson", "King Crimson", "絶頂祈願", "zetchō kigan", "to stay at the top",
          kc_fabric, "#efe6e0", "#3a0610", "#ee92b2", "#f6efe8", "#a3122a",
          frame="#a3122a", post=kc_post, gap=(1, 8)),
    Charm("made_in_heaven", "Made in Heaven", "天国成就", "tengoku jōju", "Heaven, reached",
          mih_fabric, "#d6b04c", "#5e4a1c", "#6fd6b5", "#fdfcff", "#b0307a",
          label=mih_label, post=mih_post),
    Charm("star_platinum", "Star Platinum", "必勝祈願", "hisshō kigan", "certain victory",
          sp_fabric, "#e0b43e", "#2a1650", "#c0392b", "#f2c94c", "#4a2a8a",
          frame="#fff0b8", label=sp_label),
    Charm("the_world", "The World", "世界制覇", "sekai seiha", "ruling the world",
          tw_fabric, "#2a6e44", "#0f2418", "#2f8a4e", "#fbf3d6", "#1f4a32",
          post=tw_post),
    Charm("gold_experience", "Gold Experience", "大願成就", "taigan jōju", "a great dream come true",
          ge_fabric, "#b5821c", "#4a2a08", "#3f8f45", "#fff6dc", "#7a3a10"),
    Charm("the_hand", "The Hand", "縁切祈願", "enkiri kigan", "cutting ties",
          hand_fabric, "#a8dadc", "#0b1526", "#457b9d", "#e4f2f6", "#1d3557",
          post=hand_post, gap=(1, 10)),
    Charm("sticky_fingers", "Sticky Fingers", "縁結御守", "enmusubi omamori", "tying bonds",
          sf_fabric, "#e3bd4a", "#0d1530", "#e3bd4a", "#f4f4f6", "#1f2d52",
          frame="#1f2d52", label=sf_label),
    Charm("d4c", "D4C", "国家安泰", "kokka antai", "a nation at peace",
          d4c_fabric, "#e9e9ef", "#0e1a3c", "#c8283c", "#fbfbfd", "#23408e", label=d4c_label),
    Charm("purple_haze", "Purple Haze", "無病息災", "mubyō sokusai", "good health (it's Purple Haze)",
          ph_fabric, "#9bd34a", "#1e0b30", "#9bd34a", "#dff5c0", "#4a2373",
          label=ph_label, post=ph_post),
]


def draw_side(s, front):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    for y in range(H):
        for x in range(W):
            if INNER[y, x]:
                px[x, y] = s.fabric(x, y)
            elif TRIM[y, x]:
                px[x, y] = shade(s.trim, 1.25) if OUTLINE[y - 1, x] else s.trim   # lit along the top
            elif OUTLINE[y, x]:
                px[x, y] = s.edge
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    area = s.label(layer, FRONT_LABEL, s, front)
    room = area[3] - area[1] + 1 - (s.gap[1] if s.gap else 0)
    step = min(15, room / len(s.blessing))
    s.gap_y = column(layer, s.blessing, area, min(KANJI_SIZE, int(step)), step, s.ink, s.gap)
    a = np.array(layer)
    a[:, :, 3] = np.where(INNER, a[:, :, 3], 0)
    img.alpha_composite(Image.fromarray(a))
    cord(img, s.cord, front)
    if s.post:
        s.post(img, s, front)
    return img


def pair(s, scale):
    front, back = draw_side(s, True), draw_side(s, False)
    gap = 4
    pic = Image.new("RGBA", (W * 2 + gap, H), (0, 0, 0, 0))
    pic.alpha_composite(front, (0, 0))
    pic.alpha_composite(back, (W + gap, 0))
    return pic.resize((pic.width * scale, pic.height * scale), Image.NEAREST)


# Vanilla's item/generated display transforms (held, dropped, in a frame, on the head), so the charm is held
# like any flat item. Its own planes are 0.1 px thick (item/generated's layer is 1 px).
DISPLAY = {
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
}
ITEM_SIZE = 96


def item_texture(side):
    pic = Image.new("RGBA", (ITEM_SIZE, ITEM_SIZE), (0, 0, 0, 0))
    pic.alpha_composite(side, ((ITEM_SIZE - W) // 2, (ITEM_SIZE - H) // 2))
    return pic


def write_item(s):
    os.makedirs(TEXTURE_DIR, exist_ok=True)
    for side, front in (("front", True), ("back", False)):
        item_texture(draw_side(s, front)).save(os.path.join(TEXTURE_DIR, f"{s.key}_{side}.png"))
    tex = f"craftingrequiem:item/omamori/{s.key}"
    model = {
        "gui_light": "front",
        "textures": {"front": tex + "_front", "back": tex + "_back", "particle": tex + "_front"},
        "elements": [{
            "from": [0, 0, 7.95], "to": [16, 16, 8.05],
            "faces": {
                # south faces the viewer (as item/generated's layer does); a north face's uv reads the right
                # way round from behind
                "south": {"uv": [0, 0, 16, 16], "texture": "#front"},
                "north": {"uv": [0, 0, 16, 16], "texture": "#back"},
            },
        }],
        "display": DISPLAY,
    }
    with open(os.path.join(MODEL_DIR, f"{s.key}_omamori.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(model, f, indent=2)
        f.write("\n")


PAPER = (236, 230, 218, 255)
INK = (40, 32, 30, 255)
SOFT_INK = (110, 98, 90, 255)


def caption(d, x, y, s, size):
    small = int(size * 0.72)
    bold, regular = ImageFont.truetype(FONT_BOLD, small), ImageFont.truetype(FONT, small)
    d.text((x, y), s.name, font=ImageFont.truetype(FONT_BOLD, size), fill=INK, anchor="mt")
    d.text((x, y + size + 6), f"{s.blessing}  {s.romaji}", font=bold, fill=INK, anchor="mt")
    d.text((x, y + size + small + 10), s.meaning, font=regular, fill=SOFT_INK, anchor="mt")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    cols, cell_pad, top = 5, 44, 80
    pw, ph = (W * 2 + 4) * SCALE, H * SCALE
    cell_w, cell_h = pw + cell_pad, ph + 100
    rows = math.ceil(len(CHARMS) / cols)
    sheet = Image.new("RGBA", (cols * cell_w + cell_pad, top + rows * cell_h + 10), PAPER)
    d = ImageDraw.Draw(sheet)
    d.text((sheet.width / 2, 28), "Omamori concepts: the blessing on both sides",
           font=ImageFont.truetype(FONT_BOLD, 30), fill=INK, anchor="mt")
    for n, s in enumerate(CHARMS):
        cx = cell_pad + (n % cols) * cell_w
        cy = top + (n // cols) * cell_h
        sheet.alpha_composite(pair(s, SCALE), (cx, cy))
        caption(d, cx + pw / 2, cy + ph + 12, s, 22)

        solo = pair(s, SOLO_SCALE)
        page = Image.new("RGBA", (solo.width + 80, solo.height + 140), PAPER)
        page.alpha_composite(solo, (40, 30))
        caption(ImageDraw.Draw(page), page.width / 2, solo.height + 50, s, 30)
        page.convert("RGB").save(os.path.join(OUT_DIR, s.key + ".png"))
    sheet.convert("RGB").save(os.path.join(OUT_DIR, "concepts.png"))
    print("wrote", os.path.join(OUT_DIR, "concepts.png"))
    keys = {s.key for s in CHARMS}
    for key in IN_GAME:
        assert key in keys, key
    for s in CHARMS:
        if s.key in IN_GAME:
            write_item(s)
            print("wrote", s.key + "_omamori")


if __name__ == "__main__":
    main()
