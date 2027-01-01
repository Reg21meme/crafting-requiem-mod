"""Stand Discs: the item that gives a Stand (sold by the Wandering Trader), and the Empty Disc that stores one.

Each is a 128 px blue chrome disc like the manga's (sharp light and dark rays fanning out from a metal hub), with DISC
in black block letters low on the left. A Stand's disc has the upper half of the Stand's own model printed on its right
side, faded into the chrome (the user picked this look, option A, from candidates). 128 px because at 64 the Stand's
head is too small to keep its face.

Run from the repo root:  python tools/stand_disc/make_stand_disc.py
Writes, for every Stand in STANDS and the empty disc:
  src/main/resources/assets/craftingrequiem/textures/item/<stand>_disc.png, empty_stand_disc.png
  src/main/resources/assets/craftingrequiem/models/item/<stand>_disc.json, empty_stand_disc.json
  previews/stand_disc/discs.png (each in inventory slots at GUI scale 2, 3 and 4, and enlarged)
A new Stand needs an entry in STANDS (how its picture is framed); StandDiscGameTest checks every Stand has its disc.
Needs Pillow + numpy.
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
TEXTURE_DIR = os.path.join(ASSETS, "textures", "item")
MODEL_DIR = os.path.join(ASSETS, "models", "item")
PREVIEW_DIR = os.path.join(ROOT, "previews", "stand_disc")

SIZE = 128
KEY = (255, 0, 255)  # the render's background, keyed out
SUPERSAMPLE = 4  # the Stand is rendered this many times bigger and averaged down: smooth, not noisy
PRINT_LIGHT = 1.3  # lit brighter than the game's entity lighting: a print, not a model in the world
PRINT_OPACITY = 0.75
FIGURE_LINE = (24, 20, 34)  # the dark line round the Stand's picture
LIGHT_FROM = -3 * math.pi / 4  # the light comes from the top left

OUTLINE = (30, 30, 46)
HUB_RINGS = [  # from the hole out, as shares of the disc's radius: (outer radius, colour): a metal eyelet
    (0.14, (60, 66, 100)),
    (0.19, (226, 232, 250)),
    (0.22, (120, 132, 180)),
    (0.26, (196, 206, 238)),
    (0.28, (40, 46, 82)),
]
HOLE = 0.11
INK = (16, 16, 26)

# ---------------------------------------------------------------- the Stands' pictures
# How each Stand is pictured: the animation pose and time, the view's yaw (+ = facing right), and where its head goes
# on the disc: its height, its middle's height above the disc's middle and how far right (shares of the disc's
# radius; the hub is 0.28). Only the upper half (the user's ask): head, neck and down to the middle of the chest,
# `cut` blocks below the head, fading out over the last CUT_FADE.
STANDS = {
    "king_crimson": dict(anim="idle", t=0.0, yaw=22, head=0.56, up=0.24, across=0.46, cut=0.40),
    "made_in_heaven": dict(anim="idle", t=0.0, yaw=18, head=0.54, up=0.24, across=0.46, cut=0.40),
    # its head bone is the column under the bowler (the hat is its own bone above it), so it is drawn smaller and lower
    "wonder_of_u": dict(anim="idle", t=0.0, yaw=20, head=0.46, up=0.10, across=0.44, cut=0.34),
}
CUT_FADE = 0.22
FADE_FROM, FADE_TO = 0.02, 0.38  # across the disc (shares of its radius right of the middle): the picture fades in


def sample(anim, t):
    """A pose from an animation at time t (linear between keyframes, like the previews)."""
    pose = {}
    for bone, chans in anim["bones"].items():
        for ch, keys in chans.items():
            if isinstance(keys, list):
                pose.setdefault(bone, {})[ch] = keys
                continue
            ts = sorted((float(k), v if isinstance(v, list) else v["vector"]) for k, v in keys.items())
            val = ts[-1][1] if t >= ts[-1][0] else ts[0][1]
            for (t0, v0), (t1, v1) in zip(ts, ts[1:]):
                if t0 <= t <= t1:
                    w = (t - t0) / (t1 - t0) if t1 > t0 else 0.0
                    val = [a + (b - a) * w for a, b in zip(v0, v1)]
                    break
            pose.setdefault(bone, {})[ch] = val
    return pose


def head_box(geo_path, pose, yaw):
    """The head bone's cubes' projected screen box, in blocks (x right, y up), as render() places them."""
    bones, tw, th = geo_preview.load_geo(geo_path)
    mats = geo_preview._bone_matrices(bones, pose)
    view = geo_preview._ry(math.radians(-yaw)) @ geo_preview._ry(math.radians(180.0))
    pts = []
    for b in bones:
        if b["name"] == "head":
            for cube in b.get("cubes", []):
                for verts, _ in geo_preview._cube_quads(cube, tw, th):
                    pts.extend((np.c_[verts, np.ones(4)] @ (view @ mats[b["name"]]).T)[:, :2])
    pts = np.array(pts)
    return pts[:, 0].min(), pts[:, 0].max(), pts[:, 1].min(), pts[:, 1].max()


def stand_picture(name, n=SIZE, ss=SUPERSAMPLE):
    """The Stand's model rendered where STANDS puts it: an RGBA image n x n (alpha = its silhouette, soft-edged), and
    for each row how much of the bust is kept (1 above the cut, fading to 0 below it)."""
    cfg = STANDS[name]
    geo = os.path.join(ASSETS, "geo", "entity", name + ".geo.json")
    tex = os.path.join(ASSETS, "textures", "entity", name + ".png")
    glow = os.path.join(ASSETS, "textures", "entity", name + "_glowmask.png")
    anims = json.load(open(os.path.join(ASSETS, "animations", "entity", name + ".animation.json")))["animations"]
    pose = sample(anims[f"animation.{name}.{cfg['anim']}"], cfg["t"])
    x0, x1, y0, y1 = head_box(geo, pose, cfg["yaw"])
    R = n / 2 - 1
    ppb = cfg["head"] * R / (y1 - y0)  # pixels per block in the final sprite
    big = n * ss
    # render() puts model x = 0 at the middle and model y = focus_y at the middle: render wider, then crop so the
    # head lands where STANDS says (its glowing parts glow)
    W = big * 3
    img = geo_preview.render(geo, tex, cfg["yaw"], pose, px_per_block=ppb * ss, size=(W, W), background=KEY,
                             focus_y=(y0 + y1) / 2, glow_path=glow if os.path.exists(glow) else None,
                             light=PRINT_LIGHT)
    hx = W / 2 + (x0 + x1) / 2 * ppb * ss
    left = int(round(hx - big / 2 - cfg["across"] * R * ss))
    top = int(round(W / 2 - big / 2 + cfg["up"] * R * ss))
    a = np.asarray(img.crop((left, top, left + big, top + big)).convert("RGB")).astype(np.float32)
    keyed = np.all(a == KEY, axis=2)
    rgba = np.dstack([a, np.where(keyed, 0, 255)]).astype(np.uint8)
    pic = Image.fromarray(rgba, "RGBA").resize((n, n), Image.BOX)  # premultiplied: keyed pixels add no colour
    # the bust: rows below the cut fade out (the head's middle is at row big / 2 - up * R * ss)
    cut_row = big / 2 - cfg["up"] * R * ss + ((y1 - y0) / 2 + cfg["cut"]) * ppb * ss
    keep = np.clip((cut_row - np.arange(big, dtype=np.float32)) / (CUT_FADE * ppb * ss), 0.0, 1.0)
    return pic, keep.reshape(n, ss).mean(axis=1)


# ---------------------------------------------------------------- the disc
def polar(n, x, y):
    c = n / 2
    dx, dy = x + 0.5 - c, y + 0.5 - c
    return math.hypot(dx, dy), math.atan2(dy, dx)


CHROME_RAMP = [(0.00, (26, 30, 62)), (0.30, (70, 84, 140)), (0.55, (130, 148, 204)), (0.80, (196, 210, 246)),
               (1.00, (246, 250, 255))]
RAYS = 30  # how many facets go round
_rng = np.random.default_rng(7)
RAY_CUTS = np.sort(_rng.uniform(-math.pi, math.pi, RAYS))
RAY_JITTER = _rng.uniform(-0.22, 0.22, RAYS)
RAY_TILT = _rng.uniform(-0.10, 0.10, RAYS)


def ramp(v, stops):
    v = min(1.0, max(0.0, v))
    for (v0, c0), (v1, c1) in zip(stops, stops[1:]):
        if v0 <= v <= v1:
            w = (v - v0) / (v1 - v0)
            return np.array(c0, np.float32) * (1 - w) + np.array(c1, np.float32) * w
    return np.array(stops[-1][1], np.float32)


def chrome(n, x, y):
    """Each facet (between two cuts round the disc) is lit by how it faces the light (top left and bottom right), a
    little off at random, shading across itself so the edges between facets are sharp; darker at the very edge."""
    R = n / 2 - 1
    r, t = polar(n, x, y)
    s = r / R
    k = int(np.searchsorted(RAY_CUTS, t)) % RAYS
    if k == 0 and t > RAY_CUTS[-1]:
        start, end = RAY_CUTS[-1], RAY_CUTS[0] + 2 * math.pi
    elif k == 0:
        start, end = RAY_CUTS[-1] - 2 * math.pi, RAY_CUTS[0]
    else:
        start, end = RAY_CUTS[k - 1], RAY_CUTS[k]
    mid = (start + end) / 2
    across = (t - start) / max(1e-6, end - start) - 0.5  # -0.5 .. 0.5 across the facet
    v = 0.52 + 0.34 * math.cos(2 * (mid - LIGHT_FROM)) + RAY_JITTER[k] + RAY_TILT[k] * across * 2
    v += 0.06 * (1 - abs(s - 0.6) / 0.4)  # a little brighter half way out
    v -= 0.18 * max(0.0, (s - 0.9) / 0.1)  # darker at the rim
    return ramp(min(v, 0.9), CHROME_RAMP)  # the brightest facets stay light blue, not white


def disc(picture=None, keep=None, n=SIZE):
    """The whole disc: the chrome, the picture printed on it (see-through, fading out toward the middle and below
    the bust's cut), DISC, the hub's rings, the hole and the outline."""
    R = n / 2 - 1
    out = np.zeros((n, n, 4), np.float32)
    pic = None if picture is None else np.asarray(picture).astype(np.float32)
    keep = np.ones(n) if keep is None else keep
    outside = None if pic is None else outside_of(pic, n)
    for y in range(n):
        for x in range(n):
            r, t = polar(n, x, y)
            if r > R + 0.5 or r <= HOLE * R + 0.25:
                continue
            c = chrome(n, x, y)
            across = (x + 0.5 - n / 2) / R
            fade = min(1.0, max(0.0, (across - FADE_FROM) / (FADE_TO - FADE_FROM)))
            a = PRINT_OPACITY * fade * fade * (3 - 2 * fade) * keep[y]
            if pic is not None and pic[y, x, 3] > 0:
                pa = a * pic[y, x, 3] / 255
                c = pic[y, x, :3] * pa + c * (1 - pa)
            if pic is not None and outside[y, x] and figure_edge(pic, x, y, n):
                c = np.array(FIGURE_LINE, np.float32) * a * 0.8 + c * (1 - a * 0.8)
            for edge, colour in HUB_RINGS:
                if r <= edge * R + 0.25:
                    c = np.array(colour, np.float32) * (1.0 + 0.10 * math.cos(t - LIGHT_FROM))
                    break
            out[y, x, :3] = np.clip(c, 0, 255)
            out[y, x, 3] = 255
    img = Image.fromarray(out.astype(np.uint8), "RGBA")
    stamp_text(img, n, "DISC")
    outline(img, n)
    return img


def outside_of(pic, n):
    """The pixels round the picture reached from the sprite's edge without crossing it: the line goes round the
    outside only, not into gaps inside it (between feathers)."""
    out = np.zeros((n, n), bool)
    stack = [(x, y) for x in range(n) for y in (0, n - 1)] + [(x, y) for y in range(n) for x in (0, n - 1)]
    while stack:
        x, y = stack.pop()
        if not (0 <= x < n and 0 <= y < n) or out[y, x] or pic[y, x, 3] >= 128:
            continue
        out[y, x] = True
        stack += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    return out


def figure_edge(pic, x, y, n):
    """A pixel just outside the picture's silhouette (4-neighbours)."""
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        nx, ny = x + dx, y + dy
        if 0 <= nx < n and 0 <= ny < n and pic[ny, nx, 3] >= 128:
            return True
    return False


def outline(img, n):
    """A dark line round the outer edge (the hole stays a clean cut)."""
    R = n / 2 - 1
    rim = []
    for y in range(n):
        for x in range(n):
            if img.getpixel((x, y))[3] == 0:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if not (0 <= nx < n and 0 <= ny < n) or img.getpixel((nx, ny))[3] == 0:
                    if polar(n, nx, ny)[0] > R * 0.5:
                        rim.append((x, y))
                    break
    for x, y in rim:
        img.putpixel((x, y), OUTLINE + (255,))


# DISC in bold block letters, 7 rows at 64 px, each pixel scaled up on bigger discs
LETTERS = {"D": ["111110", "111111", "110011", "110011", "110011", "111111", "111110"], "I": ["11"] * 7,
           "S": ["011111", "111111", "111000", "011110", "000111", "111111", "111110"],
           "C": ["011111", "111111", "111000", "110000", "111000", "111111", "011111"]}


def stamp_text(img, n, text):
    """The word low on the left of the disc, in black (the anime and manga put DISC on their discs)."""
    k = max(1, n // 64)
    R = n / 2 - 1
    x = int(n / 2 - R * 0.72)
    y0 = int(n / 2 + R * 0.33)
    for ch in text:
        glyph = LETTERS[ch]
        for gy, row in enumerate(glyph):
            for gx, bit in enumerate(row):
                if bit == "1":
                    for sy in range(k):
                        for sx in range(k):
                            img.putpixel((x + gx * k + sx, y0 + gy * k + sy), INK + (255,))
        x += (len(glyph[0]) + 1) * k


# ---------------------------------------------------------------- writing it all
def write_item(name, img):
    img.save(os.path.join(TEXTURE_DIR, name + ".png"))
    with open(os.path.join(MODEL_DIR, name + ".json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "craftingrequiem:item/" + name}}, f,
                  indent=2)
        f.write("\n")
    print("wrote", name)


def slot(item, gui_scale):
    """The sprite in a vanilla inventory slot (16 GUI units for the item) at a GUI scale."""
    size = 18 * gui_scale
    out = Image.new("RGBA", (size, size), (139, 139, 139, 255))
    d = ImageDraw.Draw(out)
    d.rectangle((0, 0, size - 1, gui_scale - 1), fill=(55, 55, 55, 255))
    d.rectangle((0, 0, gui_scale - 1, size - 1), fill=(55, 55, 55, 255))
    d.rectangle((0, size - gui_scale, size - 1, size - 1), fill=(255, 255, 255, 255))
    d.rectangle((size - gui_scale, 0, size - 1, size - 1), fill=(255, 255, 255, 255))
    out.alpha_composite(item.resize((16 * gui_scale, 16 * gui_scale), Image.BOX), (gui_scale, gui_scale))
    return out


def main():
    os.makedirs(TEXTURE_DIR, exist_ok=True)
    os.makedirs(MODEL_DIR, exist_ok=True)
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    items = []
    for name in STANDS:
        pic, keep = stand_picture(name)
        img = disc(pic, keep)
        write_item(name + "_disc", img)
        items.append((name + "_disc", img))
    empty = disc()
    write_item("empty_stand_disc", empty)
    items.append(("empty_stand_disc", empty))

    font = ImageFont.load_default(18)
    col = 420
    sheet = Image.new("RGBA", (col * len(items), 330), (30, 29, 38, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, img) in enumerate(items):
        x = i * col + 12
        d.text((x, 10), name, font=font, fill=(255, 230, 160, 255))
        y = 44
        for gs in (2, 3, 4):
            sheet.alpha_composite(slot(img, gs), (x, y))
            y += 18 * gs + 8
        sheet.alpha_composite(img.resize((256, 256), Image.NEAREST), (x + 84, 44))
    sheet.save(os.path.join(PREVIEW_DIR, "discs.png"))
    print("wrote", os.path.relpath(os.path.join(PREVIEW_DIR, "discs.png"), ROOT))


if __name__ == "__main__":
    main()
