"""Crafting Requiem's icon (its logo on CurseForge): candidates to pick from.

Every candidate is a 512x512 PNG built from the mod's own art: the Stands' models (rendered by geo_preview exactly as
the game draws them, glowing parts and all), the Stand Disc's chrome, Epitaph's face and the racing clock from the HUD.
Nothing is copied from the anime or the manga: the symbols are the mod's.

Run from the repo root:  python tools/logo/make_logo.py [keys, e.g. AC or 135]
Writes previews/logo/icon_<key>_<name>.png, and compare.png (A-F) and compare_arrow.png (1-5, the Stand Arrow between
a C and an R): each candidate at the sizes CurseForge shows it, on dark and light pages. The user's pick (PICKED) is
also written to curseforge/icon.png, the only icon kept in the repo.
Needs Pillow + numpy, and the Windows fonts (Yu Gothic Bold for the menacing ゴ).
"""
import json
import math
import os
import sys
import tempfile

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
for tool in ("common", "stand_disc", "racing_clock", "epitaph_hud"):
    sys.path.insert(0, os.path.join(ROOT, "tools", tool))
import geo_preview  # noqa: E402
import make_epitaph_hud as epitaph  # noqa: E402
import make_racing_clock as clock  # noqa: E402
import make_stand_disc as disc_art  # noqa: E402

ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
OUT = os.path.join(ROOT, "previews", "logo")
ICON = os.path.join(ROOT, "curseforge", "icon.png")
PICKED = "3"  # the user's pick: the Stand Arrow in an inventory slot, with gold letters
S = 512  # the icon's size (CurseForge wants a square of at least 400)
SS = 2  # the Stands are rendered this many times bigger and averaged down
KEY = (255, 0, 255)
GO_FONT = "C:/Windows/Fonts/YuGothB.ttc"

# the mod's colours (ModColors and the art scripts)
KC_CRIMSON = (200, 36, 74)
KC_CRIMSON_DARK = (120, 14, 40)
KC_LATTICE = (238, 224, 230)
EPITAPH_PULSE = (208, 16, 48)
EPITAPH_RING_LEFT = (255, 51, 85)
EPITAPH_RING_EDGE = (168, 20, 48)
EPITAPH_RING_GONE = (48, 8, 16)
SPACE = (3, 1, 7)
NEBULA = (38, 16, 74)
NEBULA_RED = (58, 10, 44)
STAR_PINK = (255, 140, 204)
STAR_BLUE = (153, 179, 255)
MIH_MINT = (196, 238, 226)
MIH_SKY = (214, 241, 255)
FEATHER_PINK = (236, 120, 214)
GOLD_LIGHT, GOLD, GOLD_SHADE, GOLD_DARK = clock.GOLD_LIGHT, clock.GOLD, clock.GOLD_SHADE, clock.GOLD_DARK
MENACE = (170, 74, 220)
MENACE_DARK = (34, 6, 48)
INK = (10, 6, 16)


# ---------------------------------------------------------------- layers: float arrays (rgb 0..255, alpha 0..1)
def layer(colour=(0, 0, 0), alpha=0.0, size=S):
    out = np.zeros((size, size, 4), np.float32)
    out[..., :3] = colour
    out[..., 3] = alpha
    return out


def over(dst, src, opacity=1.0):
    """src over dst (straight alpha), in place."""
    a = src[..., 3:4] * opacity
    out_a = a + dst[..., 3:4] * (1 - a)
    rgb = (src[..., :3] * a + dst[..., :3] * dst[..., 3:4] * (1 - a)) / np.maximum(out_a, 1e-6)
    dst[..., :3] = rgb
    dst[..., 3:4] = out_a
    return dst


def tinted(alpha, colour):
    out = layer(colour, size=alpha.shape[0])
    out[..., 3] = alpha
    return out


def from_image(img):
    a = np.asarray(img.convert("RGBA")).astype(np.float32)
    a[..., 3] /= 255.0
    return a


def to_image(arr):
    out = arr.copy()
    out[..., 3] *= 255.0
    return Image.fromarray(np.clip(out, 0, 255).round().astype(np.uint8), "RGBA")


def blurred(alpha, radius):
    img = Image.fromarray(np.clip(alpha * 255, 0, 255).astype(np.uint8), "L")
    return np.asarray(img.filter(ImageFilter.GaussianBlur(radius))).astype(np.float32) / 255.0


def dilated(alpha, px):
    img = Image.fromarray(np.clip(alpha * 255, 0, 255).astype(np.uint8), "L")
    return np.asarray(img.filter(ImageFilter.MaxFilter(2 * px + 1))).astype(np.float32) / 255.0


def glow(dst, src, radius, colour, strength=1.0):
    """A soft glow of `colour` round src's shape, drawn into dst (under src, which is drawn later)."""
    return over(dst, tinted(np.clip(blurred(src[..., 3], radius) * strength, 0, 1), colour))


def outline(dst, src, px, colour, opacity=1.0):
    return over(dst, tinted(dilated(src[..., 3], px), colour), opacity)


def grid(size=S):
    y, x = np.mgrid[0:size, 0:size].astype(np.float32)
    return x + 0.5, y + 0.5


def radial(c_in, c_out, centre=(S / 2, S / 2), radius=S * 0.72, power=1.0):
    x, y = grid()
    t = np.clip(np.hypot(x - centre[0], y - centre[1]) / radius, 0, 1) ** power
    out = layer(alpha=1.0)
    out[..., :3] = np.array(c_in, np.float32) * (1 - t[..., None]) + np.array(c_out, np.float32) * t[..., None]
    return out


def noise(seed, cells, size=S):
    """Smooth value noise in 0..1: random cells, smoothly scaled up."""
    rng = np.random.default_rng(seed)
    small = Image.fromarray((rng.random((cells, cells)) * 255).astype(np.uint8), "L")
    return np.asarray(small.resize((size, size), Image.BICUBIC)).astype(np.float32) / 255.0


def vignette(dst, colour, strength, inner=0.55):
    x, y = grid()
    r = np.hypot(x - S / 2, y - S / 2) / (S / 2)
    a = np.clip((r - inner) / (1.42 - inner), 0, 1) ** 1.6 * strength
    return over(dst, tinted(a, colour))


def speed_lines(dst, centre, count, colour, alpha, seed, inner=0.0, spread=(0.004, 0.02)):
    """Thin wedges out from `centre` (manga speed lines)."""
    rng = np.random.default_rng(seed)
    mask = Image.new("L", (S * SS, S * SS), 0)
    d = ImageDraw.Draw(mask)
    cx, cy = centre[0] * SS, centre[1] * SS
    far = S * SS * 2
    for _ in range(count):
        a = rng.uniform(0, 2 * math.pi)
        w = rng.uniform(*spread)
        start = inner * SS * rng.uniform(0.8, 1.4)
        pts = [(cx + math.cos(a) * start, cy + math.sin(a) * start),
               (cx + math.cos(a - w) * far, cy + math.sin(a - w) * far),
               (cx + math.cos(a + w) * far, cy + math.sin(a + w) * far)]
        d.polygon(pts, fill=int(255 * rng.uniform(0.4, 1.0)))
    m = np.asarray(mask.resize((S, S), Image.BOX)).astype(np.float32) / 255.0
    return over(dst, tinted(m * alpha, colour))


def starfield(dst, seed, count, colours):
    """Pixel stars: a dot, some with a cross."""
    rng = np.random.default_rng(seed)
    for _ in range(count):
        x, y = rng.integers(0, S, 2)
        c = colours[rng.integers(len(colours))]
        big = rng.random() < 0.18
        b = rng.uniform(0.35, 1.0)
        k = 4 if big else 2
        star = layer()
        star[y:y + k, x:x + k] = (*c, b)
        if big:
            star[y - k:y + 2 * k, x:x + k] = (*c, b * 0.6)
            star[y:y + k, x - k:x + 2 * k] = (*c, b * 0.6)
            star[y:y + k, x:x + k] = (255, 255, 255, b)
        over(dst, star)
    return dst


LATTICE_WIDE, LATTICE_TALL = 17.0, 12.0  # King Crimson's texture: its diamonds, in texels


def lattice(texel=8, shift=(0.0, 0.0), crimson=KC_CRIMSON, dark=KC_CRIMSON_DARK, line=KC_LATTICE):
    """King Crimson's diamond lattice as its texture has it, in big pixels: white lines two texels wide on the
    diagonals, the crimson diamonds between them lighter in the middle."""
    n = S // texel + 2
    j, i = np.mgrid[0:n, 0:n].astype(np.float32)
    u = (i + 0.5 + shift[0]) / LATTICE_WIDE + (j + 0.5 + shift[1]) / LATTICE_TALL
    v = (i + 0.5 + shift[0]) / LATTICE_WIDE - (j + 0.5 + shift[1]) / LATTICE_TALL
    du, dv = np.abs(u - np.round(u)), np.abs(v - np.round(v))
    near = np.minimum(du, dv) * LATTICE_WIDE  # texels across, to the nearest line
    small = np.zeros((n, n, 3), np.float32)
    depth = np.clip(near / (LATTICE_WIDE / 4), 0, 1)
    small[:] = np.array(dark, np.float32) + (np.array(crimson, np.float32) - np.array(dark, np.float32)) \
        * np.clip(0.45 + depth[..., None] * 0.8, 0, 1)
    small[near < 1.0] = line
    img = Image.fromarray(small.astype(np.uint8), "RGB").resize((n * texel, n * texel), Image.NEAREST)
    return from_image(img.crop((texel // 2, texel // 2, texel // 2 + S, texel // 2 + S)))


def pixel_art(img, scale, centre):
    """A small pixel picture scaled up by whole pixels (no smoothing), its middle at `centre`."""
    big = img.resize((img.width * scale, img.height * scale), Image.NEAREST)
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    out.paste(big, (round(centre[0] - big.width / 2), round(centre[1] - big.height / 2)))
    return from_image(out)


# ---------------------------------------------------------------- the Stands
def head_box(geo, pose, yaw, pitch):
    """The head bone's projected box (blocks, x right, y up) as geo_preview.render places it."""
    bones, tw, th = geo_preview.load_geo(geo)
    mats = geo_preview._bone_matrices(bones, pose)
    view = (geo_preview._rx(math.radians(-pitch)) @ geo_preview._ry(math.radians(-yaw))
            @ geo_preview._ry(math.radians(180.0)))
    pts = []
    for b in bones:
        if b["name"] == "head":
            for cube in b.get("cubes", []):
                for verts, _ in geo_preview._cube_quads(cube, tw, th):
                    pts.extend((np.c_[verts, np.ones(4)] @ (view @ mats[b["name"]]).T)[:, :2])
    pts = np.array(pts)
    return pts[:, 0].min(), pts[:, 0].max(), pts[:, 1].min(), pts[:, 1].max()


def figure(name, head_px, head_at, yaw=0.0, pitch=0.0, anim="idle", t=0.0, light=1.25):
    """The Stand rendered so its head is `head_px` tall on the icon with its middle at `head_at` (x, y)."""
    geo = os.path.join(ASSETS, "geo", "entity", name + ".geo.json")
    tex = os.path.join(ASSETS, "textures", "entity", name + ".png")
    glow_map = os.path.join(ASSETS, "textures", "entity", name + "_glowmask.png")
    anims = json.load(open(os.path.join(ASSETS, "animations", "entity", name + ".animation.json")))["animations"]
    pose = disc_art.sample(anims[f"animation.{name}.{anim}"], t)
    return rendered(geo, tex, glow_map if os.path.exists(glow_map) else None, pose, head_px, head_at, yaw, pitch,
                    light)


def rendered(geo, tex, glow_map, pose, head_px, head_at, yaw, pitch, light):
    """A model rendered so its head bone is `head_px` tall on the icon with its middle at `head_at` (x, y)."""
    x0, x1, y0, y1 = head_box(geo, pose, yaw, pitch)
    ppb = head_px / (y1 - y0)
    W = 2 * S * SS
    img = geo_preview.render(geo, tex, yaw, pose, px_per_block=ppb * SS, size=(W, W), background=KEY,
                             focus_y=(y0 + y1) / 2, glow_path=glow_map, light=light, view_pitch=pitch)
    a = np.asarray(img).astype(np.float32)
    keyed = np.all(a == KEY, axis=2)
    rgba = np.dstack([a, np.where(keyed, 0, 255)]).astype(np.uint8)
    hx = W / 2 + (x0 + x1) / 2 * ppb * SS
    left, top = round(hx - head_at[0] * SS), round(W / 2 - head_at[1] * SS)
    big = Image.fromarray(rgba, "RGBA").crop((left, top, left + S * SS, top + S * SS))
    # averaged down with premultiplied alpha, so the keyed background adds no colour to the edges
    arr = np.asarray(big).astype(np.float32)
    pre = arr[..., :3] * arr[..., 3:4] / 255.0
    pre = pre.reshape(S, SS, S, SS, 3).mean(axis=(1, 3))
    alpha = (arr[..., 3] / 255.0).reshape(S, SS, S, SS).mean(axis=(1, 3))
    out = layer()
    out[..., :3] = pre / np.maximum(alpha[..., None], 1e-6)
    out[..., 3] = alpha
    return out


USER_COLOUR = (78, 48, 88)


def user_figure(head_px, head_at, yaw=0.0, pitch=0.0):
    """A Stand user: a player's boxes (8x8x8 head, 8x12x4 body, 4x12x4 limbs) in one dark colour, the arms a little
    out from the body."""
    boxes = {"head": ((0, 24, 0), (-4, 24, -4), (8, 8, 8)), "body": ((0, 24, 0), (-4, 12, -2), (8, 12, 4)),
             "right_arm": ((-5, 22, 0), (-8, 12, -2), (4, 12, 4)), "left_arm": ((5, 22, 0), (4, 12, -2), (4, 12, 4)),
             "right_leg": ((-2, 12, 0), (-4, 0, -2), (4, 12, 4)), "left_leg": ((2, 12, 0), (0, 0, -2), (4, 12, 4))}
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.stand_user", "texture_width": 64, "texture_height": 64},
        "bones": [{"name": n, "pivot": list(pv), "cubes": [{"origin": list(o), "size": list(sz), "uv": [0, 0]}]}
                  for n, (pv, o, sz) in boxes.items()]}]}
    pose = {"right_arm": {"rotation": [0, 0, -8]}, "left_arm": {"rotation": [0, 0, 8]}}
    with tempfile.TemporaryDirectory() as tmp:
        geo_path, tex_path = os.path.join(tmp, "user.geo.json"), os.path.join(tmp, "user.png")
        with open(geo_path, "w") as f:
            json.dump(geo, f)
        Image.new("RGBA", (64, 64), USER_COLOUR + (255,)).save(tex_path)
        return rendered(geo_path, tex_path, None, pose, head_px, head_at, yaw, pitch, 1.0)


def blocky_user(head_top, head_px, centre_x, colour=INK, rim=None):
    """A Stand user's blocky silhouette, from the front: an 8x8 head over an 8x12 body and 4-wide arms, down past
    the bottom of the icon (player proportions; a texel is head_px / 8)."""
    k = head_px / 8.0
    m = Image.new("L", (S * SS, S * SS), 0)
    d = ImageDraw.Draw(m)

    def box(x0, y0, x1, y1):
        d.rectangle([(centre_x + x0 * k) * SS, (head_top + y0 * k) * SS,
                     (centre_x + x1 * k) * SS - 1, (head_top + y1 * k) * SS - 1], fill=255)
    box(-4, 0, 4, 8)      # head
    box(-4, 8, 4, 20)     # body
    box(-8, 8, -4, 20)    # arms
    box(4, 8, 8, 20)
    box(-4, 20, 4, 40)    # legs
    a = np.asarray(m.resize((S, S), Image.BOX)).astype(np.float32) / 255.0
    out = tinted(a, colour)
    if rim is not None:  # a thin light along its top and left edges, from the Stand behind it
        shifted = np.zeros_like(a)
        shifted[3:, 3:] = a[:-3, :-3]
        edge = np.clip(a - shifted, 0, 1)
        over(out, tinted(edge * 0.9, rim))
    return out


def printed(fig, opacity):
    out = fig.copy()
    out[..., 3] *= opacity
    return out


# ---------------------------------------------------------------- the Stand Disc
def chrome_disc(centre, radius, hub=True):
    """The Stand Disc's chrome (the item's own facets, ramp and light, smooth at this size), hub and hole."""
    x, y = grid()
    dx, dy = x - centre[0], y - centre[1]
    r, t = np.hypot(dx, dy), np.arctan2(dy, dx)
    s = r / radius
    cuts = disc_art.RAY_CUTS
    k = np.searchsorted(cuts, t) % disc_art.RAYS
    start = np.where(k == 0, np.where(t > cuts[-1], cuts[-1], cuts[-1] - 2 * math.pi), cuts[k - 1])
    end = np.where(k == 0, np.where(t > cuts[-1], cuts[0] + 2 * math.pi, cuts[0]), cuts[k])
    mid = (start + end) / 2
    across = (t - start) / np.maximum(1e-6, end - start) - 0.5
    v = 0.52 + 0.34 * np.cos(2 * (mid - disc_art.LIGHT_FROM)) + disc_art.RAY_JITTER[k] + disc_art.RAY_TILT[k] * across * 2
    v += 0.06 * (1 - np.abs(s - 0.6) / 0.4)
    v -= 0.18 * np.clip((s - 0.9) / 0.1, 0, None)
    v = np.clip(np.minimum(v, 0.9), 0, 1)
    stops = [p for p, _ in disc_art.CHROME_RAMP]
    out = layer()
    for ch in range(3):
        out[..., ch] = np.interp(v, stops, [c[ch] for _, c in disc_art.CHROME_RAMP])
    out[..., 3] = np.clip(radius + 0.5 - r, 0, 1)
    if hub:
        light = 1.0 + 0.10 * np.cos(t - disc_art.LIGHT_FROM)
        for edge, colour in reversed(disc_art.HUB_RINGS):
            inside = r <= edge * radius
            out[inside, :3] = np.array(colour, np.float32) * light[inside, None]
        out[..., 3] *= np.clip(r - disc_art.HOLE * radius + 0.5, 0, 1)
    # the dark line round the edge
    rim = np.clip(1 - np.abs(r - (radius - 1.5)) / 2.0, 0, 1)
    out[..., :3] = out[..., :3] * (1 - rim[..., None]) + np.array(disc_art.OUTLINE, np.float32) * rim[..., None]
    return out


def disc_with_busts(centre, radius, busts):
    """The disc with each Stand's bust printed on it, faded in away from the hub and out below the chest."""
    d = chrome_disc(centre, radius)
    x, y = grid()
    r = np.hypot(x - centre[0], y - centre[1])
    for fig, cut_y in busts:
        fade = np.clip((r / radius - 0.29) / 0.11, 0, 1) * np.clip((cut_y - y) / (radius * 0.22), 0, 1)
        fade *= (r < radius - 3)
        p = fig.copy()
        p[..., 3] *= fade
        shade = np.zeros_like(p[..., 3])
        shade[8:, 6:] = p[:-8, :-6, 3]
        over(d, tinted(blurred(shade, 7) * 0.55, (16, 18, 40)))
        # a dark line round the picture, like the item's
        line = tinted(np.clip(dilated(fig[..., 3], 3) - fig[..., 3], 0, 1) * 0.9 * fade, disc_art.FIGURE_LINE)
        over(d, line)
        over(d, p)
    # the hub stays on top
    hub = chrome_disc(centre, radius)
    hub[..., 3] *= r <= disc_art.HUB_RINGS[-1][0] * radius + 1
    return over(d, hub)


# ---------------------------------------------------------------- the menacing ゴ
def go(size, angle, at, fill=MENACE, dark=MENACE_DARK):
    """One ゴ (the manga's menacing sound), filled light to dark, with a thick dark edge and a drop."""
    font = ImageFont.truetype(GO_FONT, size)
    pad = size // 2
    w = size + 2 * pad
    mask = Image.new("L", (w, w), 0)
    ImageDraw.Draw(mask).text((pad, pad), "ゴ", font=font, fill=255)
    edge = Image.new("L", (w, w), 0)
    ImageDraw.Draw(edge).text((pad, pad), "ゴ", font=font, fill=255, stroke_width=max(2, size // 14), stroke_fill=255)
    m = np.asarray(mask).astype(np.float32) / 255.0
    e = np.asarray(edge).astype(np.float32) / 255.0
    yy = np.linspace(0, 1, w)[:, None]
    glyph = np.zeros((w, w, 4), np.float32)
    light = np.array(fill, np.float32) * 1.25
    glyph[..., :3] = np.clip(light * (1 - yy[..., None]) + np.array(fill, np.float32) * 0.7 * yy[..., None], 0, 255)
    glyph[..., 3] = m
    drop = np.zeros_like(glyph)
    off = max(2, size // 16)
    drop[off:, off:, :3] = dark
    drop[off:, off:, 3] = e[:-off, :-off]
    base = np.zeros_like(glyph)
    base[..., :3] = dark
    base[..., 3] = e
    out = np.zeros_like(glyph)
    over(out, drop)
    over(out, base)
    over(out, glyph)
    img = to_image(out).rotate(angle, resample=Image.BICUBIC, expand=False)
    canvas = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    canvas.paste(img, (round(at[0] - w / 2), round(at[1] - w / 2)), img)
    return from_image(canvas)


# ---------------------------------------------------------------- block letters (for the name)
LETTERS = dict(disc_art.LETTERS)
LETTERS.update({
    "R": ["111110", "111111", "110011", "111110", "111100", "110110", "110011"],
    "A": ["011110", "111111", "110011", "111111", "111111", "110011", "110011"],
    "F": ["111111", "111111", "110000", "111110", "111110", "110000", "110000"],
    "T": ["111111", "111111", "001100", "001100", "001100", "001100", "001100"],
    "N": ["110011", "111011", "111111", "110111", "110011", "110011", "110011"],
    "G": ["011111", "111111", "110000", "110111", "110011", "111111", "011111"],
    "E": ["111111", "111111", "110000", "111110", "110000", "111111", "111111"],
    "Q": ["011110", "111111", "110011", "110011", "110111", "111110", "011111"],
    "U": ["110011", "110011", "110011", "110011", "110011", "111111", "011110"],
    "M": ["1100011", "1110111", "1111111", "1101011", "1100011", "1100011", "1100011"],
})


def word(text, k, top, ramp_stops, side, edge=INK, depth=None):
    """The word in block letters, k px a letter pixel, centred across the icon: each letter pixel coloured down a
    ramp, with a darker side below and to the right (blocks seen a little from above) and a dark edge round it all."""
    depth = depth or max(2, k // 3)
    cols = sum(len(LETTERS[c][0]) + 1 for c in text) - 1
    left = round(S / 2 - cols * k / 2)
    face = np.zeros((S, S), np.float32)
    x = left
    for c in text:
        g = LETTERS[c]
        for gy, row in enumerate(g):
            for gx, bit in enumerate(row):
                if bit == "1":
                    face[top + gy * k: top + (gy + 1) * k, x + gx * k: x + (gx + 1) * k] = 1
        x += (len(g[0]) + 1) * k
    extruded = face.copy()
    for d in range(1, depth + 1):
        extruded[d:, d:] = np.maximum(extruded[d:, d:], face[:-d, :-d])
    out = tinted(dilated(extruded, max(2, k // 4)), edge)
    over(out, tinted(extruded, side))
    yy = np.clip((np.arange(S, dtype=np.float32) - top) / (7 * k), 0, 1)
    col = layer()
    stops = [p for p, _ in ramp_stops]
    for ch in range(3):
        col[..., ch] = np.interp(yy, stops, [c[ch] for _, c in ramp_stops])[:, None]
    # a bright top edge on each letter pixel row that starts a stroke
    top_edge = face.copy()
    top_edge[max(1, k // 5):] = face[max(1, k // 5):] * (1 - face[:-max(1, k // 5)])
    col[..., 3] = face
    over(out, col)
    over(out, tinted(top_edge * 0.6, (255, 255, 255)))
    return out


# ---------------------------------------------------------------- the candidates
def candidate_disc():
    """A: the Stand Disc, King Crimson and Made in Heaven printed on either side of its hub."""
    out = radial((40, 46, 98), (8, 8, 22), power=1.1)
    speed_lines(out, (S / 2, S / 2), 70, (170, 190, 255), 0.10, seed=3, inner=200)
    starfield(out, 11, 60, [(200, 214, 255), (255, 255, 255)])
    c, R = (S / 2, S / 2), 232
    shadow = tinted(blurred((np.hypot(*(np.array(grid()) - np.array(c)[:, None, None])) < R).astype(np.float32), 14),
                    (0, 0, 0))
    over(out, shadow, 0.8)
    kc = figure("king_crimson", 132, (146, 194), yaw=28)
    mih = figure("made_in_heaven", 118, (364, 200), yaw=-26)
    over(out, disc_with_busts(c, R, [(kc, 400), (mih, 340)]))
    return out


def candidate_menacing():
    """B: King Crimson looming behind its user, the menacing ゴ round them."""
    out = radial((96, 18, 58), (12, 3, 14), centre=(S / 2, S * 0.38), radius=S * 0.8)
    speed_lines(out, (S / 2, S * 0.36), 90, (255, 80, 120), 0.12, seed=5, inner=60)
    kc = figure("king_crimson", 124, (256, 104), yaw=10, pitch=14, anim="time_erase", t=0.55, light=1.2)
    glow(out, kc, 18, (255, 46, 107), 1.6)
    outline(out, kc, 3, INK)
    over(out, kc)
    user = user_figure(84, (256, 404), yaw=-14, pitch=14)
    glow(out, user, 10, (255, 70, 120), 2.2)
    outline(out, user, 2, INK)
    over(out, user)
    for size, angle, at in ((92, 12, (440, 262)), (76, 8, (468, 372)), (62, 4, (452, 466)),
                            (92, -12, (72, 262)), (76, -8, (44, 372)), (62, -4, (60, 466))):
        over(out, go(size, angle, at))
    vignette(out, (0, 0, 0), 0.7)
    return out


def candidate_clock():
    """C: the racing clock shattering (Universe Reset) in King Crimson's erased-time space."""
    out = layer(SPACE, 1.0)
    neb = noise(4, 6) * 0.6 + noise(9, 14) * 0.4
    over(out, tinted(np.clip(neb * 1.4 - 0.25, 0, 1), NEBULA))
    over(out, tinted(np.clip(noise(21, 5) * 1.6 - 0.7, 0, 1), NEBULA_RED))
    starfield(out, 2, 110, [STAR_PINK, STAR_BLUE, (255, 255, 255)])
    halo = radial((120, 200, 255), (0, 0, 0), radius=S * 0.5)
    halo[..., 3] = np.clip(1 - np.hypot(*(np.array(grid()) - S / 2)) / (S * 0.5), 0, 1) ** 2 * 0.55
    over(out, halo)
    art = pixel_art(breaking_clock(), 8, (S / 2, S / 2))
    glow(out, art, 12, (0, 0, 0), 1.0)
    over(out, art)
    return out


def breaking_clock(left=0.62, time=4675.0, speed=12.0, cracked=4, flying=2, arcs=1, t=2.2):
    """The racing clock (64 texels square) as Universe Reset breaks it: its ring running down, the hands at 10:40 (the
    second hand a blur), the glass cracked `cracked` stages, and the `flying` face pieces and `arcs` bezel arcs nearest
    where it first cracked flung out from there, leaving a hole."""
    face = clock.dial()
    stages, impact, rim = clock.crack_texels()
    frames = clock.crack_frames(stages, impact)
    pieces = clock.shard_map(stages)
    first_arc = max(pieces.values()) + 1
    pieces.update(clock.bezel_pieces(face, rim, first_arc))
    centres = clock.shard_centres(pieces)
    nearest = sorted(centres, key=lambda p: math.hypot(centres[p][0] - clock.IMPACT[0],
                                                       centres[p][1] - clock.IMPACT[1]))
    gone = [p for p in nearest if p < first_arc][:flying] + [p for p in nearest if p >= first_arc][:arcs]
    n = 64
    c = n // 2
    whole = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    for x, y, angle, edge in clock.ring_pixels():
        colour = (clock.RING_EDGE if edge else clock.RING_LEFT) if angle < left else clock.RING_GONE
        whole.putpixel((c + x, c + y), colour)
    shards = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    colours = clock.face_colours(face, frames[cracked - 1], time, speed)
    for (i, j), p in sorted(pieces.items(), key=lambda kv: (kv[0][1], kv[0][0])):
        if (i, j) in colours:
            r, g, b, a = colours[(i, j)]
        else:
            r, g, b, a8 = face.getpixel((i, j))
            a = a8 / 255
        x, y = c - clock.SIZE // 2 + i, c - clock.SIZE // 2 + j
        if p in gone:
            dx, dy = centres[p][0] - clock.IMPACT[0], centres[p][1] - clock.IMPACT[1]
            dist = math.hypot(dx, dy) or 1.0
            v = (clock.FLING + clock.FLING_MORE * ((p * 0.6180339887 + 0.137) % 1.0)) * t
            clock.put_over(shards, x + math.floor(dx / dist * v + 0.5),
                           y + math.floor(dy / dist * v - clock.LIFT * t * 0.4 + 0.5), (r, g, b), a)
        else:
            clock.put_over(whole, x, y, (r, g, b), a)
    # where they were is a hole (the space behind shows); the flying pieces get a dark edge, so they read when small
    out = from_image(whole)
    s = from_image(shards)
    solid = (s[..., 3] > 0.5).astype(np.float32)
    edged = tinted(np.clip(dilated(solid, 1) - solid, 0, 1), (12, 6, 20))
    over(edged, s)
    over(out, edged)
    return to_image(out)


def candidate_faceoff():
    """D: King Crimson and Made in Heaven face to face across a jagged split."""
    x, y = grid()
    seam = (x + y) - S + 14 * np.sin(x / 23.0) * np.sign(np.sin(x / 9.0))
    kc_side = (seam < 0).astype(np.float32)
    out = lattice(texel=8, shift=(5, 2))
    vignette(out, (40, 0, 12), 0.6, inner=0.2)
    sky = radial((236, 248, 255), (140, 176, 222), centre=(S * 0.78, S * 0.74), radius=S * 0.8)
    speed_lines(sky, (S * 0.72, S * 0.70), 60, (255, 255, 255), 0.35, seed=8, inner=40)
    sky[..., 3] = 1 - kc_side
    over(out, sky)
    kc = figure("king_crimson", 176, (158, 146), yaw=22, pitch=6)
    kc[..., 3] *= np.clip((370 - grid()[1]) / 70, 0, 1)  # a bust: its hands stay out of the corner
    mih = figure("made_in_heaven", 172, (366, 322), yaw=-24, pitch=6)
    for fig, side in ((kc, kc_side), (mih, 1 - kc_side)):
        f = fig.copy()
        f[..., 3] *= np.clip(blurred(side, 1.5) * 1.6, 0, 1)
        outline(out, f, 3, INK)
        over(out, f)
    line = np.clip(1 - np.abs(seam) / 4.0, 0, 1)
    over(out, tinted(blurred(line, 6) * 0.9, (255, 255, 255)))
    over(out, tinted(line, (255, 255, 255)))
    return out


def candidate_epitaph():
    """E: Epitaph's face from the HUD in its ring, on King Crimson's lattice."""
    out = lattice(texel=8)
    vignette(out, EPITAPH_PULSE, 0.85, inner=0.35)
    vignette(out, (20, 0, 6), 0.5, inner=0.7)
    face = Image.open(os.path.join(ASSETS, "textures", "gui", "epitaph", "face.png")).convert("RGBA")
    pupil = Image.open(os.path.join(ASSETS, "textures", "gui", "epitaph", "pupil.png")).convert("RGBA")
    top = Image.open(os.path.join(ASSETS, "textures", "gui", "epitaph", "face_top.png")).convert("RGBA")
    n = 52
    pic = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    o = (n - epitaph.SIZE) // 2
    for x, y, angle, edge in clock.ring_pixels():
        colour = (EPITAPH_RING_EDGE if edge else EPITAPH_RING_LEFT) if angle < 0.875 else EPITAPH_RING_GONE
        pic.putpixel((n // 2 + x, n // 2 + y), colour + (255,))
    pic.alpha_composite(face, (o, o))
    for eye in (0, 1):
        px, py = epitaph.pupil_spot(eye, "glare")
        pic.alpha_composite(pupil, (o + px, o + py))
    pic.alpha_composite(top, (o, o))
    art = pixel_art(pic, 9, (S / 2, S / 2))
    glow(out, art, 16, (0, 0, 0), 1.3)
    over(out, art)
    return out


def candidate_title():
    """F: the name in block letters under the Stand Disc."""
    out = radial((54, 20, 70), (8, 4, 14), centre=(S / 2, S * 0.36), radius=S * 0.8)
    speed_lines(out, (S / 2, S * 0.36), 70, (210, 170, 255), 0.10, seed=6, inner=150)
    starfield(out, 17, 50, [STAR_PINK, STAR_BLUE])
    c, R = (S / 2, 196), 168
    kc = figure("king_crimson", 88, (186, 150), yaw=28)
    mih = figure("made_in_heaven", 76, (334, 156), yaw=-26)
    d = disc_with_busts(c, R, [(kc, 300), (mih, 252)])
    glow(out, d, 14, (0, 0, 0), 1.2)
    over(out, d)
    chrome_ramp = [(0.0, (250, 252, 255)), (0.5, (196, 210, 246)), (1.0, (118, 134, 196))]
    gold_ramp = [(0.0, GOLD_LIGHT), (0.55, GOLD), (1.0, GOLD_SHADE)]
    over(out, word("CRAFTING", 8, 352, chrome_ramp, (54, 62, 112)))
    over(out, word("REQUIEM", 10, 418, gold_ramp, GOLD_DARK))
    return out


# ---------------------------------------------------------------- the Stand Arrow monogram: C, the arrow, R
# Pixel art on a T x T grid of texels, each drawn PX pixels wide: a golden arrowhead with barbs and a scarab on it, a
# collar, a wooden shaft and white fletching, standing between a big block-letter C and R (Crafting Requiem).
T = 64
PX = S // T
ARROW_OUTLINE = (52, 30, 8)
BRONZE, BRONZE_LIGHT, BRONZE_DARK = (176, 110, 26), (240, 184, 72), (92, 54, 10)
WOOD, WOOD_LIGHT, WOOD_DARK = (124, 80, 46), (168, 114, 66), (80, 50, 28)
FEATHER, FEATHER_SHADE = (246, 242, 238), (204, 198, 208)
HEAD_LENGTH, HEAD_HALF = 22.0, 9.5  # texels
FLETCH = 15.0  # how far up the shaft the fletching reaches

# the letters' looks: a ramp down each letter (top to bottom) and the colour of its side
CRIMSON_LETTER = ([(0.0, (255, 132, 160)), (0.5, (220, 44, 84)), (1.0, (140, 16, 48))], (84, 6, 28))
SKY_LETTER = ([(0.0, (255, 255, 255)), (0.5, (214, 234, 252)), (1.0, (146, 176, 218))], (62, 78, 128))
GOLD_LETTER = ([(0.0, GOLD_LIGHT), (0.55, GOLD), (1.0, GOLD_SHADE)], GOLD_DARK)
WHITE_LETTER = ([(0.0, (255, 255, 255)), (1.0, (214, 212, 222))], (92, 88, 104))
NAVY_LETTER = ([(0.0, (118, 138, 214)), (0.5, (66, 78, 156)), (1.0, (36, 40, 94))], (16, 18, 48))


def mixed(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def arrow_art(tail, tip, feather_tip=None):
    """The Stand Arrow as texels, from `tail` to `tip` (texel coordinates, any angle), lit from the top left."""
    out = np.zeros((T, T, 4), np.float32)
    tail, tip = np.array(tail, np.float32), np.array(tip, np.float32)
    length = float(np.linalg.norm(tip - tail))
    d = (tip - tail) / length
    n = np.array([-d[1], d[0]])  # across: + is to the arrow's right as it points
    j, i = np.mgrid[0:T, 0:T].astype(np.float32)
    px, py = i + 0.5 - tail[0], j + 0.5 - tail[1]
    a = px * d[0] + py * d[1]
    c = px * n[0] + py * n[1]
    ac = np.abs(c)
    lit = (c * (n[0] + n[1])) < 0  # the side facing the top left

    def paint(mask, colour):
        out[mask, :3] = colour
        out[mask, 3] = 1.0

    # the fletching: a vane each side, swept back (its front edge slopes down and out, its back edge out past the
    # nock), the lit one lighter, a few slanted barb lines, the outer edge coloured when asked
    out_c = ac - 1.0
    vane = (ac > 1.0) & (out_c <= 3.2) & (a <= FLETCH - out_c * 1.7) & (a >= 2.0 - out_c * 0.6)
    barb = np.floor(a + out_c * 0.9) % 4 == 0
    tip_colour = FEATHER if feather_tip is None else feather_tip
    for side, base in ((lit, FEATHER), (~lit, FEATHER_SHADE)):
        paint(vane & side, base)
        paint(vane & side & (out_c > 2.0), tip_colour if side is lit else mixed(tip_colour, (0, 0, 0), 0.15))
        paint(vane & side & barb, mixed(base, (90, 84, 100), 0.25))
    # the shaft and its nock
    collar_at = length - HEAD_LENGTH - 3.0
    shaft = (a >= 0) & (a < collar_at) & (ac <= 1.0)
    paint(shaft, WOOD)
    paint(shaft & lit, WOOD_LIGHT)
    paint(shaft & (a < 1.5), WOOD_DARK)
    # the collar
    collar = (a >= collar_at) & (a < collar_at + 3.0) & (ac <= 2.2)
    paint(collar, GOLD_SHADE)
    paint(collar & (np.abs(a - collar_at - 1.5) < 0.6), GOLD_LIGHT)
    # the head: a leaf-shaped blade with two barbs, a ridge down its middle, its edges bevelled
    t = (length - a) / HEAD_LENGTH
    edge = np.where(t < 0.55, HEAD_HALF * np.clip(t / 0.55, 0, 1) ** 0.8,
                    HEAD_HALF * (1 - 0.15 * (t - 0.55) / 0.45))
    head = (t >= 0) & (t <= 1) & (ac <= edge)
    notch = (t > 0.72) & (ac > 2.2) & (ac < 2.2 + (0.72 * HEAD_HALF - 2.2) * (t - 0.72) / 0.28)
    head &= ~notch
    paint(head, GOLD)
    paint(head & lit, mixed(GOLD, GOLD_LIGHT, 0.55))
    paint(head & ~lit, mixed(GOLD, GOLD_SHADE, 0.6))
    paint(head & (edge - ac < 1.2) & lit, GOLD_SHADE)
    paint(head & (edge - ac < 1.2) & ~lit, GOLD_DARK)
    paint(head & (ac < 0.75), GOLD_LIGHT)
    # the scarab on the blade: legs reaching out to its edges, a shell split down the middle with a shine on its lit
    # half, a band behind the head, and a head with two little jaws toward the tip
    ba = a - (length - 0.5 * HEAD_LENGTH)
    shell = ((ba + 0.6) / 4.2) ** 2 + (c / 3.6) ** 2 <= 1.0
    thorax = (np.abs(ba - 4.0) < 0.9) & (ac <= 2.6)
    bhead = ((ba - 5.6) / 1.2) ** 2 + (c / 1.7) ** 2 <= 1.0
    jaws = (np.abs(ba - 7.0) < 0.6) & (ac >= 0.5) & (ac <= 1.6)
    legs = np.zeros_like(shell)
    for off in (-3.0, 0.0, 3.0):
        legs |= (np.abs(ba - off - (ac - 3.0) * 0.7) < 0.55) & (ac >= 2.8) & (ac <= edge - 0.8)
    paint(legs & head, BRONZE_DARK)
    paint(shell, BRONZE)
    paint(shell & lit, mixed(BRONZE, BRONZE_LIGHT, 0.5))
    paint(shell & lit & (((ba + 0.6) / 4.2) ** 2 + ((c + 1.6) / 1.3) ** 2 <= 0.5), BRONZE_LIGHT)
    paint(shell & (ac < 0.5), BRONZE_DARK)
    paint(thorax, GOLD_LIGHT)
    paint(thorax & ~lit, GOLD)
    paint((bhead | jaws) & head, BRONZE_DARK)
    # a dark line round the whole arrow
    solid = out[..., 3]
    line = np.clip(dilated(solid, 1) - solid, 0, 1)
    framed = tinted(line, ARROW_OUTLINE)
    return over(framed, out)


def letter_art(ch, k, at, look, outline=INK):
    """A block letter (LETTERS, each of its pixels k texels) with its top left at `at`: coloured down its ramp, a
    side one texel down and right, a light top edge on each stroke and a dark line round it."""
    ramp_stops, side = look
    g = LETTERS[ch]
    face = np.zeros((T, T), np.float32)
    x0, y0 = at
    for gy, row in enumerate(g):
        for gx, bit in enumerate(row):
            if bit == "1":
                face[y0 + gy * k: y0 + (gy + 1) * k, x0 + gx * k: x0 + (gx + 1) * k] = 1
    deep = face.copy()
    deep[1:, 1:] = np.maximum(deep[1:, 1:], face[:-1, :-1])
    out = tinted(dilated(deep, 1), outline)
    over(out, tinted(deep, side))
    rows = np.clip((np.arange(T, dtype=np.float32) + 0.5 - y0) / (len(g) * k), 0, 1)
    col = np.zeros((T, T, 4), np.float32)
    stops = [p for p, _ in ramp_stops]
    for ch_ in range(3):
        col[..., ch_] = np.interp(rows, stops, [cc[ch_] for _, cc in ramp_stops])[:, None]
    col[..., 3] = face
    over(out, col)
    top = face.copy()
    top[1:] = face[1:] * (1 - face[:-1])
    return over(out, tinted(top * 0.7, (255, 255, 255)))


def monogram(c_look, r_look, diagonal=False, feather_tip=None, outline=INK):
    """C, the arrow and R as texels: the arrow standing up between the letters, or across from bottom left to top
    right with C above it on the left and R below it on the right."""
    art = np.zeros((T, T, 4), np.float32)
    if diagonal:
        over(art, letter_art("C", 3, (4, 6), c_look, outline))
        over(art, letter_art("R", 3, (40, 36), r_look, outline))
        over(art, arrow_art((9.0, 55.0), (55.0, 9.0), feather_tip))
    else:
        over(art, letter_art("C", 3, (4, 29), c_look, outline))
        over(art, letter_art("R", 3, (41, 29), r_look, outline))
        over(art, arrow_art((32.0, 61.0), (32.0, 3.0), feather_tip))
    return art


def placed(art):
    return pixel_art(to_image(art), PX, (S / 2, S / 2))


def arrow_gold():
    """1: gold arrow, a crimson C (King Crimson) and a sky white R (Made in Heaven), on dark purple."""
    out = radial((60, 22, 78), (8, 4, 14), centre=(S / 2, S * 0.42), radius=S * 0.78)
    speed_lines(out, (S / 2, S * 0.3), 80, (220, 170, 255), 0.10, seed=12, inner=90)
    starfield(out, 31, 40, [STAR_PINK, STAR_BLUE])
    art = placed(monogram(CRIMSON_LETTER, SKY_LETTER))
    glow(out, art, 12, (0, 0, 0), 1.2)
    return over(out, art)


def arrow_requiem():
    """2: the arrow shining gold in Time Erase's space, C and R in gold."""
    out = layer(SPACE, 1.0)
    over(out, tinted(np.clip((noise(4, 6) * 0.6 + noise(9, 14) * 0.4) * 1.4 - 0.25, 0, 1), NEBULA))
    over(out, tinted(np.clip(noise(21, 5) * 1.6 - 0.7, 0, 1), NEBULA_RED))
    starfield(out, 2, 110, [STAR_PINK, STAR_BLUE, (255, 255, 255)])
    head = (S / 2, 14 * PX)
    x, y = grid()
    angle = np.arctan2(y - head[1], x - head[0])
    r = np.hypot(x - head[0], y - head[1])
    rays = (np.cos(angle * 14) > 0.35).astype(np.float32) * np.clip(1 - r / (S * 0.75), 0, 1) ** 1.5
    over(out, tinted(blurred(rays, 1.5) * 0.35, (255, 214, 110)))
    over(out, tinted(np.clip(1 - r / (S * 0.42), 0, 1) ** 2 * 0.7, (255, 200, 90)))
    art = placed(monogram(GOLD_LETTER, GOLD_LETTER))
    glow(out, art, 10, (255, 190, 70), 0.9)
    outline(out, art, 2, (20, 8, 4), 0.8)
    return over(out, art)


def arrow_item():
    """3: like a Minecraft item in an inventory slot: the arrow across, like the game's own arrow, C and R gold (the
    user's pick: this one, with gold letters)."""
    g = np.zeros((T, T, 3), np.float32)
    g[:] = (198, 198, 198)
    g[:2, :], g[:, :2] = (255, 255, 255), (255, 255, 255)
    g[-2:, :], g[:, -2:] = (85, 85, 85), (85, 85, 85)
    g[3:-3, 3:-3] = (139, 139, 139)
    g[3:5, 3:-3], g[3:-3, 3:5] = (55, 55, 55), (55, 55, 55)
    g[-5:-3, 5:-3], g[5:-3, -5:-3] = (255, 255, 255), (255, 255, 255)
    out = from_image(Image.fromarray(g.astype(np.uint8), "RGB").resize((S, S), Image.NEAREST))
    art = placed(monogram(GOLD_LETTER, GOLD_LETTER, diagonal=True, outline=(40, 40, 48)))
    shadow = np.zeros_like(art)
    shadow[PX:, PX:] = art[:-PX, :-PX]
    over(out, tinted(shadow[..., 3], (63, 63, 63)), 0.8)
    return over(out, art)


def arrow_crimson():
    """4: on King Crimson's lattice, its red pulse round the edges, C and R white."""
    out = lattice(texel=8, shift=(2, 4))
    vignette(out, EPITAPH_PULSE, 0.85, inner=0.35)
    vignette(out, (20, 0, 6), 0.5, inner=0.7)
    art = placed(monogram(WHITE_LETTER, WHITE_LETTER))
    glow(out, art, 18, (10, 0, 4), 1.5)
    return over(out, art)


def feather_fan(out, centre, count, length, width, seed):
    """Made in Heaven's fan: feathers out from `centre` over the top half, mint at the root to pink and magenta at the
    tips, each with a pale shaft."""
    rng = np.random.default_rng(seed)
    x, y = grid()
    r = np.hypot(x - centre[0], y - centre[1])
    stops = [(0.0, MIH_MINT), (0.45, (250, 250, 252)), (0.75, FEATHER_PINK), (1.0, (188, 52, 160))]
    colour = layer()
    for ch in range(3):
        colour[..., ch] = np.interp(r / length, [p for p, _ in stops], [cc[ch] for _, cc in stops])
    for k in range(count):
        ang = math.radians(-172 + 164 * k / (count - 1) + rng.uniform(-3, 3))
        ln = length * rng.uniform(0.86, 1.0)
        dx, dy = math.cos(ang), math.sin(ang)
        nx, ny = -dy, dx
        pts = []
        for s in np.linspace(0, 1, 24):
            w = width * math.sin(math.pi * min(1.0, s * 1.15)) ** 0.7 * (1 - 0.3 * s)
            pts.append((centre[0] + dx * ln * s + nx * w, centre[1] + dy * ln * s + ny * w))
        for s in np.linspace(1, 0, 24):
            w = width * math.sin(math.pi * min(1.0, s * 1.15)) ** 0.7 * (1 - 0.3 * s)
            pts.append((centre[0] + dx * ln * s - nx * w, centre[1] + dy * ln * s - ny * w))
        m = Image.new("L", (S * SS, S * SS), 0)
        ImageDraw.Draw(m).polygon([(px * SS, py * SS) for px, py in pts], fill=255)
        mask = np.asarray(m.resize((S, S), Image.BOX)).astype(np.float32) / 255.0
        f = colour.copy()
        f[..., 3] = mask
        outline(out, f, 2, (150, 120, 170), 0.8)
        over(out, f)
        sh = Image.new("L", (S * SS, S * SS), 0)
        ImageDraw.Draw(sh).line([(centre[0] * SS, centre[1] * SS),
                                 ((centre[0] + dx * ln * 0.92) * SS, (centre[1] + dy * ln * 0.92) * SS)],
                                fill=200, width=2 * SS)
        over(out, tinted(np.asarray(sh.resize((S, S), Image.BOX)).astype(np.float32) / 255.0 * 0.8,
                         (255, 255, 255)))
    return out


def arrow_heaven():
    """5: Made in Heaven's sky and its fan of feathers behind the arrow (its fletching tipped pink), C and R navy."""
    out = radial((248, 252, 255), (150, 186, 230), centre=(S / 2, S * 0.4), radius=S * 0.8)
    speed_lines(out, (S / 2, S * 0.45), 70, (255, 255, 255), 0.5, seed=14, inner=60)
    feather_fan(out, (S / 2, S * 0.5), 15, S * 0.56, 34, seed=5)
    over(out, tinted(np.clip(1 - np.hypot(*(np.array(grid()) - np.array([S / 2, S * 0.5])[:, None, None]))
                             / (S * 0.36), 0, 1) ** 1.5 * 0.55, (255, 255, 255)))
    art = placed(monogram(NAVY_LETTER, NAVY_LETTER, feather_tip=FEATHER_PINK))
    glow(out, art, 10, (40, 50, 110), 0.7)
    return over(out, art)


# the candidates, by key: the first set, and the Stand Arrow monogram's five
CANDIDATES = {
    "A": ("disc", candidate_disc),
    "B": ("menacing", candidate_menacing),
    "C": ("clock", candidate_clock),
    "D": ("faceoff", candidate_faceoff),
    "E": ("epitaph", candidate_epitaph),
    "F": ("title", candidate_title),
    "1": ("arrow_gold", arrow_gold),
    "2": ("arrow_requiem", arrow_requiem),
    "3": ("arrow_item", arrow_item),
    "4": ("arrow_crimson", arrow_crimson),
    "5": ("arrow_heaven", arrow_heaven),
}
SHEETS = {"compare.png": "ABCDEF", "compare_arrow.png": "12345"}


def compare(images):
    """Every candidate big, then at the sizes CurseForge shows it (its page, search results, the app's list), on a
    dark and a light page."""
    font = ImageFont.load_default(20)
    small = ImageFont.load_default(13)
    sizes = (128, 64, 40)
    col = 300
    sheet = Image.new("RGBA", (col * len(images), 300 + 2 * 150), (24, 24, 28, 255))
    d = ImageDraw.Draw(sheet)
    for n, (letter, name, img) in enumerate(images):
        x = n * col + 22
        d.text((x, 8), f"{letter}: {name}", font=font, fill=(255, 230, 160, 255))
        sheet.alpha_composite(img.resize((256, 256), Image.LANCZOS), (x, 36))
        for row, page in enumerate(((24, 24, 28), (242, 242, 245))):
            y0 = 300 + row * 150
            d.rectangle((n * col, y0, (n + 1) * col - 1, y0 + 149), fill=page + (255,))
            xx = x
            for s in sizes:
                sheet.alpha_composite(img.resize((s, s), Image.LANCZOS), (xx, y0 + 10))
                xx += s + 10
            if n == 0:
                d.text((4, y0 + 135), "128 / 64 / 40 px", font=small,
                       fill=(140, 140, 150, 255) if row == 0 else (90, 90, 100, 255))
    return sheet


def main():
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1].upper() if len(sys.argv) > 1 else "".join(CANDIDATES)
    for letter, (name, make) in CANDIDATES.items():
        if letter not in only:
            continue
        img = to_image(make())
        img.save(os.path.join(OUT, f"icon_{letter}_{name}.png"), optimize=True)
        print("wrote", f"icon_{letter}_{name}.png")
        if letter == PICKED:
            img.save(ICON, optimize=True)
            print("wrote", os.path.relpath(ICON, ROOT))
    for sheet, keys in SHEETS.items():
        if not any(k in only for k in keys):
            continue
        images = []
        for key in keys:
            name = CANDIDATES[key][0]
            path = os.path.join(OUT, f"icon_{key}_{name}.png")
            if os.path.exists(path):
                images.append((key, name, Image.open(path).convert("RGBA")))
        compare(images).save(os.path.join(OUT, sheet))
        print("wrote", sheet)


if __name__ == "__main__":
    main()
