"""Goku: GeckoLib model, one texture per form, a glow map for Ultra Instinct, with preview renders.

Run from the repo root:  python tools/goku/make_goku.py

Design (the user's ask: a Goku Stand that levels up, Base -> Super Saiyan -> Super Saiyan Blue, with Ultra Instinct
as a temporary form; only the Stand goes Super Saiyan). Heavy inspiration from the user's references (a Minecraft
Super Saiyan skin, Minecraft's Dragon Ball art, Roblox Goku renders of Base, Blue and Ultra Instinct) and notes from
a search (the boots' yellow border and red laces, Ultra Instinct's gi torn off to the belt and at the knees):
  * Player sized and player shaped (8x8x8 head, 8x12x4 body, 4x12x4 limbs), drawn at the player's 0.9375 like
    every humanoid Stand. Arm and leg bones as King Crimson's.
  * The hair is the silhouette: a few huge spikes, long and curved (each two bones, a root half and a tip half
    turned further), about two and a half head-widths across. Base: black, two big spikes up, three sweeping out on
    its right and two on its left, spikes down the back, and five pointed bangs over the forehead. Super Saiyan and
    Blue (`hair_super`): standing straight up in a tall fan, a spiky hairline, one lock on the forehead. Ultra
    Instinct (`hair_ui`): silver with a lavender tint, swept up and back. Each spike tapers in fine steps (thinner
    than a texel), cel-shaded by which way each face looks, a wedge of shine on its lit faces, darker at the roots;
    the ledges between steps are darkened by as much as the game's light brightens them, so a spike reads smooth.
  * The face: pixel art at 4 texels a pixel, mirror-symmetric: thick eyebrows in a V, big white eyes with a thick
    upper lid and small pupils, a nose shadow, a small frown. The pupils and eyebrows take the form's colours.
  * The gi, drawn like the anime: two tones of orange with dark ink folds; a deep V of the blue undershirt (its
    muscle lines showing through), the left panel crossed over the right with a collar band along its edge; the
    undershirt's short sleeves showing under the orange over the shoulders; the kanji (Go) in a white circle with a
    black ring on the left of the chest and, bigger, on the back. Bare muscular arms with inked lines, big blue
    wristbands. The blue belt tied in a round knot in front, its two long ends hanging to the knees (bones, so they
    can sway). The top hangs a little below the belt (two front panels and a back one, bones hung from the waist).
    Baggy trousers with ink folds, bloused over blue boots with a yellow border and red laces.
  * One texture per form, all the same layout: goku.png (Base), goku_super_saiyan.png (gold hair, teal eyes),
    goku_blue.png (blue hair, blue eyes), goku_ultra_instinct.png (silver hair and eyes; shirtless and muscular: the
    gi top torn off down to a ragged strip at the belt, the sleeves and emblems gone (see-through), the panels below
    the belt ragged, the trousers torn at the knees).
  * Glow (StandGlowLayer) goes by the Stand's tier: only S-tier glows, so only Ultra Instinct has a glow map (its
    silver hair faintly, its eyes fully).
  * Texture: 2 texels per model pixel, 4 on the face, finer on the two emblems so the kanji reads. Painted by 3D
    position and mirror-symmetric (|x|) but what Goku's gi has on one side only (the crossed front, the chest
    emblem) and the hair's shape.

No animation file yet: it isn't a Stand in the game yet (the user asked for the models first).

Outputs:
  src/main/resources/assets/craftingrequiem/geo/entity/goku.geo.json
  src/main/resources/assets/craftingrequiem/textures/entity/goku.png, goku_super_saiyan.png, goku_blue.png,
    goku_ultra_instinct.png, goku_ultra_instinct_glowmask.png
  previews/goku/forms.png      (each form: front, 3/4, side, back)
  previews/goku/heads.png      (each form's head, large: front, 3/4, side)
  previews/goku/stance.png     (each form in a guard)
  previews/goku/details.png    (the chest, the back emblem, the belt's knot and ends, a boot, an arm)
  previews/goku/glow.png       (Ultra Instinct in daylight, then the dark)
  previews/goku/compare.png    (beside King Crimson, same scale)
  previews/goku/texture.png    (the Base texture sheet, enlarged)

Coordinates are Bedrock/Blockbench pixels: feet at y=0, the front faces -Z, the character's right side is -X.
"""
import json
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.spatial.transform import Rotation

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

NAME = "goku"
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
GEO_OUT = os.path.join(ASSETS, "geo", "entity", NAME + ".geo.json")
TEX_DIR = os.path.join(ASSETS, "textures", "entity")
PREVIEW_DIR = os.path.join(ROOT, "previews", NAME)
DENSITY = 2          # texels per model pixel
HD = 4               # the face
EMBLEM_HD = 12       # the chest emblem (2.6 px across: 31 texels, so the kanji reads)
BACK_EMBLEM_HD = 8   # the back emblem (4.6 px across)
TEX_SIZES = ((256, 256), (512, 256), (512, 512), (1024, 512))  # the smallest that fits is used
FONT_BOLD = "C:/Windows/Fonts/YuGothB.ttc"
KANJI = "\u609f"     # Go, as on the gi

# (form, texture file, the hair bone it shows, label)
FORMS = [
    ("base", "goku", "hair_base", "Base"),
    ("super_saiyan", "goku_super_saiyan", "hair_super", "Super Saiyan"),
    ("blue", "goku_blue", "hair_super", "Super Saiyan Blue"),
    ("ultra_instinct", "goku_ultra_instinct", "hair_ui", "Ultra Instinct"),
]
HAIR_BONES = ("hair_base", "hair_super", "hair_ui")
GLOWING_FORMS = ("ultra_instinct",)  # S tier: the only form that glows
SHIRTLESS = ("ultra_instinct",)      # the gi top torn off, nothing under it
TORN_SHIRT = ("super_saiyan",)       # the gi top gone, the blue undershirt left, torn (the user's Namek picture)
NO_GI_TOP = SHIRTLESS + TORN_SHIRT
WHIS_GI = ("blue",)                  # Whis's symbol, no undershirt: bare chest in the V (the user's picture)
FORM = "base"                        # the form being painted (painters read it)

# ------------------------------------------------------------------ measurements
V_BOTTOM = 18.2      # the bottom of the gi's V opening
LAPEL_SLOPE = 0.44   # the overlapping edge: |x| per px of height (from the left of the neck to the right hip)
BAND = 0.55          # the collar band along the lapel's edge
EMBLEM = (2.6, 20.5, 1.3)        # the chest emblem: x (the wearer's left), y, radius; on the chest muscle
BACK_EMBLEM = (0.0, 19.0, 2.3)
BELT = (11.4, 13.1)              # the belt: bottom, top
FLAP_TOP, FLAP_FRONT, FLAP_BACK = 11.5, 9.5, 9.3  # the gi top below the belt: hung from here down to its hem
LEG_MID = 1.9        # |x| of the middle of each leg
INK_W = 0.27         # half the width of an ink line (a texel is 0.5 px)

# ------------------------------------------------------------------ palette
SKIN_LIGHT = (255, 232, 204)
SKIN = (252, 208, 170)
SKIN_SHADE = (226, 160, 122)
SKIN_DEEP = (186, 118, 88)
SKIN_INK = (100, 50, 38)
GI_LIGHT = (255, 176, 82)
GI = (252, 138, 34)
GI_SHADE = (212, 92, 26)
GI_DEEP = (158, 58, 20)
GI_INK = (70, 26, 12)
BLUE_LIGHT = (86, 124, 222)
BLUE = (40, 76, 184)
BLUE_SHADE = (26, 50, 136)
BLUE_DEEP = (14, 28, 84)
BLUE_INK = (8, 12, 38)
TRIM = (244, 204, 70)
TRIM_SHADE = (198, 152, 40)
LACE = (212, 42, 40)
LACE_SHADE = (146, 24, 30)
SOLE = (30, 24, 40)
EMBLEM_WHITE = (250, 248, 240)
INK = (20, 16, 20)
EYE_WHITE = (252, 252, 252)
EYE_LINE = (24, 16, 22)
MOUTH = (120, 54, 46)

# per form: hair (deep, dark, mid, light, shine), the pupils
HAIR = {
    "base": ((4, 4, 6), (14, 14, 18), (28, 28, 34), (48, 48, 58), (66, 68, 82)),   # black (the user's model)
    "super_saiyan": ((196, 118, 12), (236, 168, 22), (255, 212, 44), (255, 238, 112), (255, 253, 212)),
    "blue": ((10, 52, 134), (24, 96, 192), (50, 150, 222), (112, 198, 242), (196, 238, 255)),
    "ultra_instinct": ((112, 104, 150), (158, 152, 196), (204, 200, 232), (234, 232, 250), (255, 255, 255)),
}
PUPIL = {"base": (10, 8, 14), "super_saiyan": (28, 168, 146), "blue": (44, 150, 232),
         "ultra_instinct": (150, 150, 184)}
HAIR_GLOW = 0.35     # Ultra Instinct's silver hair, faintly
SHINE_GLOW = 0.6     # its shine
EYE_GLOW = 1.0       # its eyes


def jitter(colour, key, amount=3):
    """Tiny deterministic brightness noise, like hand-shaded skins."""
    h = zlib.crc32(repr(key).encode()) % (2 * amount + 1) - amount
    return tuple(max(0, min(255, ch + h)) for ch in colour)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def saw(u, period, amp):
    """A triangle wave, 0..amp."""
    f = (u / period) % 1.0
    return amp * (1.0 - abs(2.0 * f - 1.0))


def k(name, face, x, y, z):
    return (name, face, round(x * 8), round(y * 8), round(z * 8))


def seg_dist(p, a, b):
    (px, py), (ax, ay), (bx, by) = p, a, b
    dx, dy = bx - ax, by - ay
    length = dx * dx + dy * dy
    t = 0.0 if length == 0 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / length))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def on_lines(p, lines, w=INK_W):
    """Is p on one of the polylines (an ink line about a texel wide)?"""
    return any(seg_dist(p, a, b) < w for line in lines for a, b in zip(line, line[1:]))


# ------------------------------------------------------------------ the glow map
class Lit(tuple):
    """A texel colour that glows this much (0..1) in the glow map."""

    def __new__(cls, colour, glow):
        texel = super().__new__(cls, colour)
        texel.glow = glow
        return texel


def glowing(colour, glow):
    """The colour, glowing in the forms that glow."""
    return Lit(colour, glow) if FORM in GLOWING_FORMS else colour


def glow_of(colour):
    return colour.glow if isinstance(colour, Lit) else 0.0


# ------------------------------------------------------------------ geometry helpers
def cube(painter, origin, size, hd=None, inflate=0.0, **data):
    """A cube in Bedrock pixels, painted by painter(face, x, y, z, cube) -> colour or None (see-through).
    hd maps a face to a finer texel density; data is anything its painter needs."""
    return {"painter": painter, "origin": list(origin), "size": list(size), "hd": hd or {}, "inflate": inflate,
            "data": data}


FACES = ("front", "right", "left", "back", "top", "bottom")
FACE_JSON = {"front": "north", "right": "east", "left": "west", "back": "south", "top": "up", "bottom": "down"}
SWAP_SIDE = {"right": "left", "left": "right"}
LOCAL_NORMAL = {"front": (0, 0, -1), "back": (0, 0, 1), "right": (-1, 0, 0), "left": (1, 0, 0), "top": (0, 1, 0),
                "bottom": (0, -1, 0)}


def mirror_x(c):
    """The left-side twin of a right-side cube (same painter: painters use |x|)."""
    (ox, oy, oz), (sx, sy, sz) = c["origin"], c["size"]
    hd = {SWAP_SIDE.get(f, f): d for f, d in c["hd"].items()}
    return cube(c["painter"], [-(ox + sx), oy, oz], [sx, sy, sz], hd, c["inflate"], **c["data"])


def both(c):
    return [c, mirror_x(c)]


def face_size(c, face):
    sx, sy, sz = c["size"]
    return {"front": (sx, sy), "back": (sx, sy), "right": (sz, sy), "left": (sz, sy),
            "top": (sx, sz), "bottom": (sx, sz)}[face]


def surface_point(c, face, s, t):
    """Bedrock-space point for face-local (s, t) px, using GeckoLib's per-face UV orientation (front: left column =
    the character's right (x min); top: top row = back; bottom: top row = front)."""
    (ox, oy, oz), (sx, sy, sz) = c["origin"], c["size"]
    x0, x1, y0, y1, z0, z1 = ox, ox + sx, oy, oy + sy, oz, oz + sz
    return {
        "front": (x0 + s, y1 - t, z0),
        "back": (x1 - s, y1 - t, z1),
        "right": (x0, y1 - t, z1 - s),
        "left": (x1, y1 - t, z0 + s),
        "top": (x0 + s, y1, z1 - t),
        "bottom": (x0 + s, y0, z0 + t),
    }[face]


def box(c):
    (ox, oy, oz), (sx, sy, sz) = c["origin"], c["size"]
    return ox, ox + sx, oy, oy + sy, oz, oz + sz


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


def outer(face, x):
    """Is this the side face that looks away from the body's middle line?"""
    return face == ("right" if x < 0 else "left")


def inner(face, x):
    return face == ("left" if x < 0 else "right")


# ------------------------------------------------------------------ rotated bones (as Made in Heaven's script)
def solve_rotation(direction, normal):
    """The bone rotation (degrees, as written in the geo) that turns the bone's local +Z toward `direction` and its
    local +Y toward `normal` (both Bedrock space)."""
    d = unit(direction)
    n = np.asarray(normal, float)
    n = unit(n - np.dot(n, d) * d)
    flip = np.array([-1.0, 1.0, 1.0])
    z_axis, y_axis = d * flip, n * flip
    x_axis = np.cross(y_axis, z_axis)
    a, b, c = Rotation.from_matrix(np.column_stack([x_axis, y_axis, z_axis])).as_euler("ZYX", degrees=True)
    return [round(-c, 4), round(-b, 4), round(a, 4)]


def local_axes(direction, normal):
    """Where a bone turned by solve_rotation(direction, normal) puts its local X, Y and Z (Bedrock space)."""
    d = unit(direction)
    n = np.asarray(normal, float)
    n = unit(n - np.dot(n, d) * d)
    return np.cross(n, d), n, d


def world_point(bones, name, local, pose=None):
    """Where a point given in a bone's own (unrotated) Bedrock coordinates ends up, in Bedrock space."""
    m = geo_preview._bone_matrices(bones, pose or {})[name]
    v = m @ np.array([-local[0] / 16.0, local[1] / 16.0, local[2] / 16.0, 1.0])
    return np.array([-v[0] * 16.0, v[1] * 16.0, v[2] * 16.0])


def strap(name, start, end, widths, thickness, painter, normal=(0, 0, -1), parent="root"):
    """A bone holding a strap from `start` to `end` (Bedrock px, the parent's unrotated frame) along its local +Z:
    one cube per width in `widths` (equal lengths, widening or narrowing down it), `thickness` deep (local Y, turned
    toward `normal`). Painters see local coordinates: c["data"] has its length and where it starts."""
    start, end = np.asarray(start, float), np.asarray(end, float)
    length = float(np.linalg.norm(end - start))
    px, py, pz = (round(v, 4) for v in start)
    cubes = []
    for i, w in enumerate(widths):
        z0 = pz + length * i / len(widths) - (0.05 if i else 0.0)
        z1 = pz + length * (i + 1) / len(widths)
        cubes.append(cube(painter, [px - w / 2, py - thickness / 2, z0], [w, thickness, z1 - z0], length=length,
                          start_z=pz, mid_x=px, half=w / 2))
    return {"name": name, "parent": parent, "pivot": [px, py, pz], "rotation": solve_rotation(end - start, normal),
            "cubes": cubes}


def spike(name, parent, root, direction, length, width, thick, normal=(0, 0, -1), taper=(1.0, 0.14),
          t_range=(0.0, 1.0), part="tip", thick_taper=None, step=0.4, shine=True):
    """A bone holding one piece of a spike of hair from `root` along `direction`: boxes along the bone's local +Z
    (one every 0.4 px, so the ledges between them are thinner than a texel), their width and thickness going from
    taper[0] to taper[1] of `width` and `thick` (local X, and local Y turned toward `normal`; thick_taper, if given,
    for the thickness). t_range is where this piece is along the whole spike (the painter darkens the roots)."""
    root = np.asarray(root, float)
    px, py, pz = (round(v, 4) for v in root)
    axes = local_axes(direction, normal)
    steps = max(4, round(length / step))
    cubes = []
    tt = thick_taper or taper
    for i in range(steps):
        f = i / (steps - 1)
        w = width * (taper[0] + (taper[1] - taper[0]) * f)
        t = thick * (tt[0] + (tt[1] - tt[0]) * f)
        z0 = pz + length * i / steps - (0.1 if i else 0.0)
        z1 = pz + length * (i + 1) / steps
        cubes.append(cube(paint_hair, [px - w / 2, py - t / 2, z0], [w, t, z1 - z0], length=length, start_z=pz,
                          t_range=t_range, mid=(px, py), half=(w / 2, t / 2), axes=axes, shine=shine))
    return {"name": name, "parent": parent, "pivot": [px, py, pz], "rotation": solve_rotation(direction, normal),
            "cubes": cubes, "part": part, "tip": root + unit(direction) * length}


LEDGE_DARK = 0.75   # a spike whose step ledges the game lights less than this keeps most of its thickness
LEDGE_MAX = 0.04    # ... so a ledge across its broad face is at most this wide (px)
SMALL_SPIKE = 4.5   # shorter than this: a lock


def curved_spike(name, parent, root, d1, d2, length, width, thick, normal=(0, 0, -1), split=0.5, tip=0.12):
    """A spike that bends: its root half along d1 (tapering to the middle), its tip half along d2 from where the
    root half ends (tapering to a point). Two bones, so animations can make the hair flow.
    The ledges between its steps face the tip. On a spike pointing down, back or out, the game lights them much
    less than the faces round them, and no texture can brighten a yellow or white enough to make up for it, so
    they would stripe it: such a spike tapers in width only, nearly, so the ledges across its broad face are
    too thin to see and the rest stand edge-on at its sides."""
    l1 = length * split
    mid = np.asarray(root, float) + unit(d1) * l1
    f_mid = 1.0 - (1.0 - tip) * split
    thick_tip = tip
    if min(mc_shade(unit(d1)), mc_shade(unit(d2))) < LEDGE_DARK:
        thick_tip = max(tip, 1.0 - LEDGE_MAX / 0.2 * length / thick / 2.0)
    t_mid = 1.0 - (1.0 - thick_tip) * split
    small = length < SMALL_SPIKE   # a lock: finer steps (its ledges half as wide) and no shine (it made a "+")
    more = {"step": 0.2, "shine": False} if small else {}
    root_half = spike(name + "a", parent, root, d1, l1 + 0.3, width, thick, normal, (1.0, f_mid), (0.0, split),
                      part="root", thick_taper=(1.0, t_mid), **more)
    tip_half = spike(name + "b", parent, mid, d2, length - l1, width * f_mid, thick * t_mid, normal,
                     (1.0, tip / f_mid), (split, 1.0), thick_taper=(1.0, thick_tip / t_mid), **more)
    return [root_half, tip_half]


# ------------------------------------------------------------------ painters: hair
HAIR_LIGHT = unit((0.0, 1.0, 0.5))  # cel-shaded as if lit from above and from whichever side, front or back, the
# face looks: the back the same as the front (lit from in front only, every blade facing back came out in the dark
# tones, another colour; the user saw it)
ENTITY_LIGHTS = [unit(v) for v in ((0.2, 1.0, -0.7), (-0.2, 1.0, 0.7))]


def mc_shade(normal):
    """How bright Minecraft's two fixed entity lights make a face looking this way (Bedrock space; the same for an
    entity turned round, since the two lights mirror each other)."""
    n = np.array([normal[0], normal[1], -normal[2]])
    return min(1.0, 0.4 + sum(0.6 * max(0.0, float(np.dot(n, light))) for light in ENTITY_LIGHTS))


SHINE_FROM, SHINE_TO, SHINE_WIDTH = 0.08, 0.47, 0.3   # ends before the bend (at 0.5)   # the streak: from, to (share of the spike), widest


def shade_by(colour, scale):
    """The colour darkened or brightened by `scale`, brightened only as far as its brightest channel can go, so a
    yellow stays yellow instead of washing out to white."""
    if scale > 1.0:
        scale = min(scale, 255.0 / max(1, max(colour)))
    return tuple(max(0, min(255, round(ch * scale))) for ch in colour)


def hair_colour(normal, t, key, streak=None, scale=1.0):
    """Hair in the form's colours by which way the face looks: light, mid, dark or deep; darker at the roots
    (inside the hair). streak: where across a broad face this is (-1..1), for the shine: a streak down its middle,
    pointed at both ends, on the lit faces only. scale brightens or darkens the result."""
    deep, dark, mid, light, shine = HAIR[FORM]
    lum = float(np.dot((normal[0], normal[1], abs(normal[2])), HAIR_LIGHT))
    # blended, not banded: the two halves of a bent spike face a little differently, and bands split them
    stops = ((-0.8, deep), (-0.3, dark), (0.15, mid), (0.6, light))
    colour = stops[0][1] if lum <= stops[0][0] else stops[-1][1]
    for (l0, c0), (l1, c1) in zip(stops, stops[1:]):
        if l0 < lum <= l1:
            colour = mix(c0, c1, (lum - l0) / (l1 - l0))
    glow = HAIR_GLOW
    if t < 0.18:
        colour = mix(colour, deep, 0.55 * (1 - t / 0.18))
    width = 0.0
    if streak is not None and lum > 0.1 and normal[2] < 0.25 and SHINE_FROM < t < SHINE_TO:
        width = SHINE_WIDTH * math.sin(math.pi * (t - SHINE_FROM) / (SHINE_TO - SHINE_FROM))
    if abs(streak or 0.0) < width:
        colour, glow = shine, SHINE_GLOW
    else:
        colour = jitter(colour, key, 2)
    if scale != 1.0:
        colour = shade_by(colour, scale)
    return glowing(colour, glow)


def paint_hair(face, x, y, z, c):
    """A piece of a spike: shaded by which way each face looks once the bone is turned, the roots darker, a streak
    of shine down its broad lit face."""
    d = c["data"]
    xa, ya, za = d["axes"]
    lx, ly, lz = LOCAL_NORMAL[face]
    normal = lx * xa + ly * ya + lz * za
    t0, t1 = d["t_range"]
    t = t0 + (t1 - t0) * max(0.0, min(1.0, (z - d["start_z"]) / d["length"]))
    ax, ay = (x - d["mid"][0]) / max(d["half"][0], 1e-6), (y - d["mid"][1]) / max(d["half"][1], 1e-6)
    scale = 1.0
    if face in ("front", "back"):
        # a ledge between two steps: coloured like the face it borders, and darkened (or lightened) by as much as
        # the game's light brightens it over that face, so the steps don't stripe the spike
        ledge = normal
        if abs(ax) > abs(ay):
            face, normal = ("right", -xa) if ax < 0 else ("left", xa)
        else:
            face, normal = ("bottom", -ya) if ay < 0 else ("top", ya)
        scale = mc_shade(normal) / mc_shade(ledge)
    streak = ax if face in ("top", "bottom") and scale == 1.0 and d["shine"] else None  # the broad faces (local Y toward
    # `normal`), not the ledges: at the bend the root half's last ledge stands out whole and made a bar
    return hair_colour(normal, t, k("hair", face, x, y, z), streak, scale)


def paint_hair_cap(face, x, y, z, c):
    """The hair that covers the top, back and sides of the head, under the spikes: darker, the mass the spikes grow
    out of."""
    return hair_colour(np.asarray(LOCAL_NORMAL[face], float), 0.06, k("cap", face, x, y, z))


# ------------------------------------------------------------------ painters: the head
# Goku's face, hand drawn at HD texels per pixel. Each row is the character's right half, from the outer edge
# (|x| = 4) in to the centre line; the left half is its mirror. Rows run from y = 32 (under the hair) down to the
# chin at y = 24, a quarter pixel each. Thick eyebrows in a V, big white eyes (a thick upper lid, small pupils), a
# nose shadow, a small frown, the jaw narrowing to the chin.
FACE_ROWS = [
    "hhhhhhhhhhhhhhhh",  # 32.0  in the hair's shadow
    "hhhhhhhhhhhhhhhh",
    "hhhhhhhhhhhhhhhh",
    "hhhhhhhhhhhhhhhh",  # 31.0
    "SSSSSSSSSSSSSSSS",
    "ssssssssssssssss",
    "s...............",
    "s...............",  # 30.0
    "s.bbb...........",  #       eyebrows: the outer ends high ...
    "s.bbbbbb........",
    "s..bbbbbbbb.....",
    "s.....bbbbbbbb..",  # 29.0
    "s........bbbbb..",  #       ... the inner ends low, near the nose
    "s.ddddddddd.....",  #       the upper lid, thick, from a point at the outer corner ...
    "s..ddddddddddd..",  #       ... sloping down to a point at the inner corner: sharp eyes (the user's ask)
    "s...dwwwwkkwdd..",  # 28.0  small pupils under the lid
    "s....dwwwkkwd...",
    "s......ddddd....",  #       the lower lid, short
    "s...............",
    "s...............",  # 27.0
    "s...............",
    "s..............n",  #       the nose's shadow
    "s.............nn",
    "s...............",  # 26.0
    "ss..............",
    "ss...........mmm",  #       a small frown
    "ss..........m...",
    "sss.............",  # 25.0
    "Sss.............",
    "SSss............",  #       the jaw narrowing to the chin
    "SSSsss..........",
    "SSSSssssss....ss",  # 24.0  under the chin
]
assert all(len(r) == 16 for r in FACE_ROWS) and len(FACE_ROWS) == 32, [len(r) for r in FACE_ROWS]
# Base Goku's own look (the user's picture: not a grin): thick brows angled down toward the nose, big eyes under a
# heavy upper lid with big pupils (a glint in each), the faint blush strokes on his cheeks, a small closed smile.
# The forms keep the serious face above.
BASE_FACE_ROWS = [
    "hhhhhhhhhhhhhhhh",  # 32.0  in the hair's shadow
    "hhhhhhhhhhhhhhhh",
    "hhhhhhhhhhhhhhhh",
    "hhhhhhhhhhhhhhhh",  # 31.0
    "SSSSSSSSSSSSSSSS",
    "ssssssssssssssss",
    "s...............",
    "s...............",  # 30.0
    "s...............",
    "s...............",  #       (the bangs hang down to about here)
    "s.bbbbb.........",  #       eyebrows: the outer ends high ...
    "s...bbbbbbbb....",
    "s.......bbbbbb..",  # 29.0  ... the inner ends low, near the nose
    "s...............",
    "s.dddddddddd....",  #       a heavy upper lid
    "s.ddwwwkkkdd....",
    "s.dwwwwekkwd....",  # 28.0  big pupils with a glint, looking ahead
    "s..dwwwkkkwd....",
    "s...ddwwwwd.....",  #       rounded underneath
    "s.....dddd......",
    "s...pp.pp.......",  # 27.0  the blush: two short strokes
    "s..pp.pp.......n",  #       the nose's shadow
    "s.............nn",
    "s...............",
    "ss..........m...",  # 26.0  a small closed smile, its corners up
    "ss...........mmm",
    "ss..............",
    "sss.............",  # 25.0
    "Sss.............",
    "SSss............",  #       the jaw narrowing to the chin
    "SSSsss..........",
    "SSSSssssss....ss",  # 24.0  under the chin
]
assert all(len(r) == 16 for r in BASE_FACE_ROWS) and len(BASE_FACE_ROWS) == 32
_TOP = ["hhhhhhhhhhhhhhhh"] * 4 + ["SSSSSSSSSSSSSSSS", "ssssssssssssssss"] + ["s..............."] * 4
_JAW = ["Sss.............", "SSss............", "SSSsss..........", "SSSSssssss....ss"]
# Each face: rows from y 32 down to 24, a quarter pixel each; a row is the character's right half, outer edge to
# the middle (mirrored for the left), or (right, left), both written from the outer edge in, for a face that isn't
# mirror-symmetric. t = the inside of an open mouth, u = the tongue, T = teeth. The pupils aren't in the rows: they
# are drawn over the whites (w) where "pupil" says (the right eye's texels, col from the outer edge, row), moved by
# a look, so the eyes can look left and right, the lids cutting a pupil off where it meets them.
# From the user's pictures of Goku happy (the model sheets): big whites under a thick black upper line, small dot
# pupils, brows arching up, an open D-shaped smile with the tongue showing, the eyes shut in a ^ when he laughs.
_SHARP_EYE = [
    "s.dddddddddd....",  #       a thick line from a point at the outer corner ...
    "s.ddddddddddd...",  #       ... to a point at the inner corner
    "s..dwwwwwwwwd...",
    "s...dwwwwwwd....",
    "s.....dddddd....",  #       the lower lid
]
_WIDE_EYE = _SHARP_EYE[:3] + ["s..dwwwwwwwwd..."] * 2 + ["s...dwwwwwwd....", "s.....dddddd...."]  # 4 rows of
# white: a dot pupil floats in the middle, off the lids, as on the user's sheets
_ANGLED_BROWS = ["s.bbbbb.........", "s..bbbbbbbbb....", "s.......bbbbbb.."]
_ARCHED_BROWS = ["s....bbbbbbbb...", "s..bbbbbbbbbbb..", "s.bb............"]
_DOT = [(8, 0), (9, 0), (8, 1), (9, 1)]   # a small dot pupil, from the eye's first row of white


def _pupil(first_white_row):
    return [(c, first_white_row + r) for c, r in _DOT]


BASE_FACE_CANDIDATES = {
    "1 smile": {"pupil": _pupil(17), "rows": _TOP + ["s..............."] + _ANGLED_BROWS + ["s..............."]
                + _SHARP_EYE + [
        "s...............",  # 27.0
        "s..............n",  #       the nose
        "s.............nn",
        "s...............",
        "ss.........m....",  # 26.0  a closed smile, its corners up
        "ss..........mmmm",
        "ss..............",
        "sss.............",
    ] + _JAW},
    "2 open smile": {"pupil": _pupil(17), "rows": _TOP + _ARCHED_BROWS + ["s..............."] + _WIDE_EYE + [
        "s..pp.pp.......n",  #       the blush, the nose
        "s.............nn",
        "s.........m.....",  # 26.25 an open smile
        "ss.........mmmmm",
        "ss.........mtttt",
        "ss..........mtuu",
        "sss..........mmm",
    ] + _JAW},
    "3 laugh": {"pupil": _pupil(17), "rows": _TOP + _ARCHED_BROWS + ["s..............."] + [
        "s..dddddddddd...",  # 28.5  wide open
        "s.dddddddddddd..",
        "s..dwwwwwwwwwd..",
        "s..dwwwwwwwwwd..",
        "s..dwwwwwwwwwd..",
        "s...dwwwwwwwd...",
        "s....ddddddd....",
        "s.............nn",  #       the nose
        "s........m......",  # 26.5  laughing, the mouth wide open
        "ss........mmmmmm",
        "ss........mttttt",
        "ss........mttttt",
        "ss.........mtuuu",
        "sss.........mmmm",
    ] + _JAW},
    "4 eyes shut": {"pupil": [], "rows": _TOP + _ARCHED_BROWS + ["s..............."] * 3 + [
        "s....ddddddd....",  # 28.0  shut in a ^
        "s..ddd.....ddd..",
        "s.dd.........d..",
        "s...............",
        "s..pp.pp........",
        "s..............n",
        "s.............nn",
        "s.........m.....",  # 26.25
        "ss.........mmmmm",
        "ss.........mtttt",
        "ss..........mtuu",
        "sss..........mmm",
    ] + _JAW},
    "5 grin": {"pupil": _pupil(17), "rows": _TOP + ["s..............."] + _ANGLED_BROWS + ["s..............."]
               + _SHARP_EYE + [
        "s...............",  # 27.0
        "s..............n",
        "s.............nn",
        "s.........m.....",  # 26.25 a grin, its corners up, teeth together
        "ss.........mmmmm",
        "ss.........mTTTT",
        "ss..........mmmm",
        "sss.............",
    ] + _JAW},
}
for _name, _face in BASE_FACE_CANDIDATES.items():
    assert len(_face["rows"]) == 32, (_name, len(_face["rows"]))
    for _r in _face["rows"]:
        assert all(len(h) == 16 for h in (_r if isinstance(_r, tuple) else (_r,))), (_name, _r)
    for _c, _row in _face["pupil"]:
        assert _face["rows"][_row][_c] == "w", ("a pupil off the white", _name, _c, _row)


def compose_face(face, look=(0, 0)):
    """A candidate's rows with its pupils drawn in, moved by look (texels: + to the viewer's right, + down); each
    row a (right, left) pair. A pupil texel only lands on white: the lids cut it off."""
    out = [[list(r[0]), list(r[1])] if isinstance(r, tuple) else [list(r), list(r)] for r in face["rows"]]
    dx, dy = look
    for c, r in face["pupil"]:
        for half, sx in ((0, dx), (1, -dx)):        # the left half runs from the outer edge in, the other way
            cc, rr = c + sx, r + dy
            if 0 <= rr < 32 and 0 <= cc < 16 and out[rr][half][cc] == "w":
                out[rr][half][cc] = "k"
    return [("".join(a), "".join(b)) for a, b in out]


BASE_FACE_FORMS = ("base",)
BLUSH = (240, 178, 156)
MOUTH_INSIDE = (86, 28, 30)
TONGUE = (214, 100, 96)
TEETH = (246, 242, 232)


def face_texel(ch, key):
    deep, dark, mid, light, shine = HAIR[FORM]
    if ch == ".":
        return jitter(SKIN, key, 2)
    if ch == "h":
        return deep                                              # in the hair's shadow
    if ch == "b":
        return mix(dark, deep, 0.5) if FORM == "base" else mix(dark, deep, 0.35)
    return {"s": SKIN_SHADE, "S": SKIN_DEEP, "d": EYE_LINE, "n": SKIN_DEEP, "m": MOUTH, "p": BLUSH,
            "e": EYE_WHITE, "t": MOUTH_INSIDE, "u": TONGUE, "T": TEETH,
            "w": glowing(EYE_WHITE, EYE_GLOW), "k": glowing(PUPIL[FORM], EYE_GLOW)}[ch]


def paint_skull(face, x, y, z, c):
    """The face in front (FACE_ROWS, or BASE_FACE_ROWS for Base); skin at the sides in front of the ears, hair colour where the hair covers."""
    key = k("skull", face, x, y, z)
    if face == "front":
        col = min(15, max(0, math.floor((4.0 - abs(x)) * HD)))
        row = min(31, max(0, math.floor((32.0 - y) * HD)))
        rows = BASE_FACE_ROWS if FORM in BASE_FACE_FORMS else FACE_ROWS
        r = rows[row]
        if isinstance(r, tuple):
            r = r[0] if x < 0 else r[1]
        return face_texel(r[col], key)
    if face in ("top", "back"):
        return HAIR[FORM][0]
    if face == "bottom":
        return SKIN_DEEP
    if y > 28.4 or z > 1.2:
        return HAIR[FORM][0]
    colour = mix(SKIN_SHADE, SKIN, smooth((y - 24.0) / 3.0))
    return jitter(mix(colour, SKIN_SHADE, 0.3 if z > -2.5 else 0.0), key, 2)


def paint_ear(face, x, y, z, c):
    key = k("ear", face, x, y, z)
    if outer(face, x):
        x0, x1, y0, y1, z0, z1 = box(c)
        if 0.35 < y - y0 < (y1 - y0) - 0.35 and 0.35 < z - z0 < (z1 - z0) - 0.35:
            return SKIN_DEEP                                   # the inside of the ear
        return jitter(SKIN, key, 2)
    return {"top": SKIN_LIGHT, "bottom": SKIN_DEEP}.get(face, SKIN_SHADE)


# ------------------------------------------------------------------ painters: the gi
# Ink lines, as polylines in face coordinates: (|x|, y) on the front and back (mirror-symmetric), (z, y) on the sides.
GI_FRONT_FOLDS = [
    [(3.75, 21.2), (3.0, 19.7), (2.75, 17.9)],                  # from the armpits
    [(1.4, 15.0), (2.2, 13.4)],                                 # gathered above the belt
]
GI_BACK_FOLDS = [
    [(3.7, 20.0), (3.1, 17.0), (2.1, 14.4)],
]
GI_SIDE_FOLDS = [[(-0.9, 22.8), (0.2, 18.5), (0.9, 14.0)]]
GI_FOLD = (176, 66, 22)   # a crease: the cloth's own deep shade, not black
UNDERSHIRT_LINES = [[(0.25, 20.3), (1.0, 20.0), (1.6, 20.3)], [(0.5, 23.05), (1.6, 23.35)]]  # pecs, collarbones
BARE_FRONT_INK = [
    [(0.3, 19.7), (1.4, 19.2), (2.6, 19.35), (3.4, 20.0), (3.75, 20.8)],   # under the pecs
    [(0.55, 23.25), (2.0, 23.55), (3.3, 23.3)],                              # the collarbones
    [(0.25, 17.3), (1.5, 17.35)], [(0.25, 15.8), (1.55, 15.85)],            # the abs, in rows
    [(1.75, 18.7), (1.85, 16.0), (1.75, 14.0)],                              # the abs' outer edge
    [(2.55, 18.4), (3.05, 16.2), (2.7, 14.2)],                               # the obliques
    [(3.15, 18.6), (3.7, 18.3)], [(3.1, 17.8), (3.7, 17.5)],                 # the serratus
]
BARE_BACK_INK = [
    [(0.9, 22.7), (2.4, 22.2), (3.0, 20.8), (2.5, 19.6), (1.3, 19.7)],      # the shoulder blades
    [(3.65, 19.4), (3.0, 16.6), (2.2, 14.6)],                               # the lats
    [(0.6, 23.6), (2.6, 23.0)],                                              # the traps
]
BARE_SIDE_INK = [[(-1.2, 21.5), (0.4, 19.0), (0.8, 15.5)]]


def gi_tone(face, y, key, base=GI):
    """The orange cloth: lit from above, a little darker lower down and on the sides."""
    colour = mix(mix(base, GI_SHADE, 0.35), base, smooth((y - 2.0) / 14.0))
    if face == "top":
        colour = mix(colour, GI_LIGHT, 0.35)
    elif face == "bottom":
        colour = mix(colour, GI_DEEP, 0.6)
    elif face in ("right", "left"):
        colour = mix(colour, GI_SHADE, 0.3)
    return jitter(colour, key, 2)


def lapel_x(y):
    """Where the gi's overlapping edge is at height y: from the left of the neck (x 2.55 at y 24) through the
    bottom of the V (x 0 at V_BOTTOM) down across to the right hip."""
    return (y - V_BOTTOM) * LAPEL_SLOPE


def torn_edge(u):
    """The top of what is left of the gi above the belt (Ultra Instinct): a ragged edge."""
    return 13.0 + saw(u + 0.3, 0.9, 0.55) + saw(u * 1.7 + 0.1, 0.5, 0.25)


def paint_torso(face, x, y, z, c):
    """The gi top: the blue undershirt in the V (its muscles showing through), a collar band along both edges of the
    V (the overlapping one on down to the right hip, with a fold shadow under it), ink folds and their shadows. Ultra
    Instinct: bare and muscular, a ragged strip of the gi left at the belt."""
    key = k("torso", face, x, y, z)
    if FORM in TORN_SHIRT:
        return paint_torn_shirt(face, x, y, z, key)
    if face == "bottom":
        return GI_DEEP
    ax = abs(x)
    u = x if face in ("front", "back") else z
    if FORM in SHIRTLESS:
        edge = torn_edge(u)
        if face == "top":
            return SKIN_LIGHT
        if y < edge:
            return GI_INK if y > edge - 0.3 else gi_tone(face, y, key)
        colour = {"front": SKIN, "back": mix(SKIN, SKIN_SHADE, 0.2)}.get(face, mix(SKIN, SKIN_SHADE, 0.3))
        if face == "front":
            if on_lines((ax, y), BARE_FRONT_INK):
                return SKIN_DEEP
            if ax < 0.26 and 14.0 < y < 23.0:
                return mix(SKIN_SHADE, SKIN_DEEP, 0.5)            # the middle line
            if 19.7 < y < 22.8 and 0.4 < ax < 3.4:
                colour = mix(colour, SKIN_LIGHT, 0.45)            # the pecs, lit
            elif 14.2 < y < 18.6 and 0.3 < ax < 1.7:
                colour = mix(colour, SKIN_LIGHT, 0.3)             # the abs
        elif face == "back":
            if on_lines((ax, y), BARE_BACK_INK):
                return SKIN_DEEP
            if ax < 0.26 and 14.0 < y < 23.5:
                return SKIN_DEEP                                  # the spine
            if 20.0 < y < 22.6 and 1.0 < ax < 2.8:
                colour = mix(colour, SKIN_LIGHT, 0.3)
        else:
            if on_lines((z, y), BARE_SIDE_INK):
                return SKIN_DEEP
        if face in ("front", "back") and ax > 3.35:
            colour = mix(colour, SKIN_SHADE, 0.5)
        return jitter(colour, key, 2)
    colour = gi_tone(face, y, key)
    if face == "top":
        return colour
    if face == "front":
        edge = lapel_x(y)
        if y > V_BOTTOM and -edge < x < edge:
            if x > edge - 0.26 or x < -edge + 0.26:
                return INK                                       # the collar's inner edge
            if FORM in WHIS_GI:                                  # no undershirt: his bare chest
                if on_lines((ax, y), UNDERSHIRT_LINES):
                    return mix(SKIN_SHADE, SKIN_DEEP, 0.4)
                skin = mix(SKIN_SHADE, SKIN, smooth((23.6 - y) / 1.5))
                if 20.3 < y < 22.6 and 0.3 < ax < 1.6:
                    skin = mix(skin, SKIN_LIGHT, 0.35)
                return jitter(skin, key, 2)
            if on_lines((ax, y), UNDERSHIRT_LINES):
                return BLUE_DEEP
            blue = mix(BLUE_SHADE, BLUE, smooth((23.6 - y) / 1.5))  # in the collar's shadow at the top
            if 20.3 < y < 22.6 and 0.3 < ax < 1.6:
                blue = mix(blue, BLUE_LIGHT, 0.35)                # the pecs under the shirt
            return jitter(blue, key, 2)
        on_band = edge <= x < edge + BAND + 0.25 or (y > V_BOTTOM and -edge - BAND - 0.25 < x <= -edge)
        if on_band:
            if x >= edge + BAND - 0.25 or (y > V_BOTTOM and x <= -edge - BAND + 0.25):
                return GI_INK                                    # the collar's outer edge
            return mix(colour, GI_LIGHT, 0.35)
        if y <= V_BOTTOM and edge - 0.55 < x < edge:
            return mix(colour, GI_DEEP, 0.55)                    # the shadow under the overlapping panel
        if on_lines((ax, y), GI_FRONT_FOLDS):
            return GI_FOLD
        if 17.9 < y < 21.2 and ax > 2.75 + (y - 17.9) / 3.3:
            colour = mix(colour, GI_SHADE, 0.7)                  # outside the folds from the armpits
        elif y < 17.9 and ax > 2.75 + (17.9 - y) * 0.2:
            colour = mix(colour, GI_SHADE, 0.7)
        if y < 13.7:
            colour = mix(colour, GI_SHADE, 0.4)                  # bunched up over the belt
    elif face == "back":
        if on_lines((ax, y), GI_BACK_FOLDS):
            return GI_FOLD
        if ax > 3.3 or (y < 20.0 and ax > 3.1 - (20.0 - y) * 0.17):
            colour = mix(colour, GI_SHADE, 0.7)
        if y < 13.7:
            colour = mix(colour, GI_SHADE, 0.4)
    else:
        if on_lines((z, y), GI_SIDE_FOLDS):
            return GI_FOLD
        if z > 0.5:
            colour = mix(colour, GI_SHADE, 0.5)
    return colour


PEC = (0.15, 3.9, 19.1, 23.0, 0.5)   # the chest muscles: |x| from, to; y from, to; how far out
PEC_FRONT = -2.0 - PEC[4]


def muscle_shade(colour, face, y, y0, y1, top=1.16, low=0.72):
    """A raised muscle over what the body there shows (cloth or skin): lit across its top, in shadow along its
    lower edge and under it."""
    if colour is None:
        return None
    if face == "top":
        return shade_by(colour, top)
    if face == "bottom":
        return shade_by(colour, 0.62)
    t = (y - y0) / max(0.1, y1 - y0)
    f = 1 + (top - 1) * smooth((t - 0.5) / 0.5) if t > 0.5 else 1 - (1 - low) * smooth((0.5 - t) / 0.5)
    if face not in ("front", "back"):
        f *= 0.9
    return shade_by(colour, f)


def on_surface(face, y, c):
    """The height to look the body's own pattern up at: a top or bottom face's own edge."""
    x0, x1, y0, y1, z0, z1 = box(c)
    return min(y, y1 - 0.01) if face == "top" else max(y, y0 + 0.01) if face == "bottom" else y


def paint_chest_muscle(face, x, y, z, c):
    """The pecs (every form, the gi bulging over them), the abs and the shoulder blades (where the gi top is off):
    the torso's own pattern at that spot, shaded as a raised muscle."""
    x0, x1, y0, y1, z0, z1 = box(c)
    side = c["data"]["side"]
    if c["data"].get("bare_only") and FORM not in NO_GI_TOP:
        return None
    colour = paint_torso(side, x, on_surface(face, y, c), -2.0 if side == "front" else 2.0, c)
    return muscle_shade(colour, face, y, y0, y1)


def paint_arm_muscle(face, x, y, z, c):
    """The deltoids (where the gi's sleeve caps are off), biceps and triceps: the arm's own pattern, raised. Under
    Base's undersleeve there is no room: the muscle stops at its hem."""
    x0, x1, y0, y1, z0, z1 = box(c)
    if c["data"].get("bare_only") and FORM not in NO_GI_TOP:
        return None
    if FORM not in NO_GI_TOP + WHIS_GI and y > 20.1:
        return None
    colour = paint_arm(face, x, on_surface(face, y, c), z, c)
    return muscle_shade(colour, face, y, y0, y1)


# Super Saiyan's torn undershirt (the user's Namek picture): a wide torn neck, holes (face, centre u, y, rx, ry;
# u = x on the front and back, z on the sides; a side hole is on the character's right, x < 0).
SHIRT_HOLES = [("front", -2.2, 19.3, 1.4, 1.1), ("front", 1.7, 15.2, 1.1, 0.85), ("back", 1.3, 18.6, 1.5, 1.2),
               ("back", -2.0, 15.0, 1.05, 0.8), ("right", 0.2, 17.2, 1.0, 1.3)]


def torn_neck(x):
    """The torn undershirt's neck, on the front: a wide ragged scoop."""
    return 21.0 + 0.13 * x * x + saw(x * 1.4 + 0.2, 0.6, 0.3)


def paint_torn_shirt(face, x, y, z, key):
    """The blue undershirt alone, tight over the muscles, torn: a wide ragged neck, holes with skin showing."""
    ax = abs(x)
    if face == "top":
        return BLUE_SHADE if ax > 1.6 else SKIN_SHADE          # the shoulders; the neck through its torn collar
    if face == "bottom":
        return BLUE_DEEP
    u = x if face in ("front", "back") else z
    side_ok = {"right": x < 0, "left": x > 0}.get(face, True)
    hole = max((ragged_hole(u - hu, y - hy, rx, ry, hy) for f, hu, hy, rx, ry in SHIRT_HOLES
                if f == face and side_ok), default=0.0)
    if face == "front":
        neck = torn_neck(x)
        if y > neck + 0.3:
            hole = 1.0
        elif y > neck:
            hole = max(hole, 0.5)
    if hole == 1.0:
        skin = mix(SKIN, SKIN_SHADE, 0.25 if face != "front" else 0.0)
        if face == "front" and y > 22.6 and on_lines((ax, y), [[(0.5, 23.15), (1.9, 23.45)]]):
            skin = mix(SKIN_SHADE, SKIN_DEEP, 0.4)             # a collarbone
        return jitter(skin, key, 2)
    if hole == 0.5:
        return BLUE_INK
    colour = mix(BLUE_SHADE, BLUE, smooth((y - 12.5) / 8.0))
    if face == "front":
        if 19.6 < y < 22.2 and 0.4 < ax < 3.3:
            colour = mix(colour, BLUE_LIGHT, 0.3)              # the pecs under it
        elif 14.2 < y < 18.8 and ax < 1.7:
            colour = mix(colour, BLUE_LIGHT, 0.15)             # the abs
        if on_lines((ax, y), [[(0.3, 19.5), (1.6, 19.2), (3.0, 19.5)]]):
            return BLUE_SHADE                                  # under the pecs
        if ax > 3.3:
            colour = mix(colour, BLUE_SHADE, 0.5)
    elif face == "back":
        colour = mix(colour, BLUE_SHADE, 0.3)
    else:
        colour = mix(colour, BLUE_SHADE, 0.45)
    return jitter(colour, key, 2)


def whis_mask(texels):
    """Whis's symbol, as on Goku's gi in Super: a thick ring with a curled stem rising from its top, in whole
    texels, filling most of a square `texels` wide."""
    n = texels
    out = np.zeros((n, n), bool)
    stem = [(0.6, 0.34), (0.61, 0.16), (0.52, 0.06), (0.38, 0.06), (0.3, 0.14)]
    for r in range(n):
        for c in range(n):
            px, py = (c + 0.5) / n, (r + 0.5) / n
            d = math.hypot(px - 0.5, py - 0.6)
            out[r, c] = 0.19 < d < 0.36 or seg_path(px, py, stem) < 0.055
    return out


def seg_path(px, py, pts):
    return min(seg_dist((px, py), a, b) for a, b in zip(pts, pts[1:]))


def emblem_mask(texels):
    """The kanji drawn in whole texels (no smoothing), centred in a square `texels` wide, small enough to sit in
    the circle."""
    size = int(round(texels * 0.6))
    font = ImageFont.truetype(FONT_BOLD, size)
    img = Image.new("L", (texels, texels), 0)
    d = ImageDraw.Draw(img)
    d.fontmode = "1"
    d.text((texels / 2, texels / 2 + texels * 0.02), KANJI, font=font, fill=255, anchor="mm")
    return np.asarray(img) > 127


_MASKS = {}


def paint_emblem(face, x, y, z, c):
    """The kanji in black in a white circle with a black ring, drawn so it reads from the side it faces; on the
    Whis gi (Blue) Whis's symbol in black straight on the orange. Gone (see-through) with the gi top."""
    d = c["data"]
    if face != d["faces"] or FORM in NO_GI_TOP:
        return None
    cx, cy, r = d["centre"]
    dx, dy = x - cx, y - cy
    dist = math.hypot(dx, dy)
    if dist > r:
        return None
    if FORM in WHIS_GI:                                          # Whis's symbol straight on the gi, no circle
        n = round(2 * r * c["hd"][face])
        key = ("whis", n)
        if key not in _MASKS:
            _MASKS[key] = whis_mask(n)
        col = (x - (cx - r)) if face == "front" else ((cx + r) - x)
        col = min(n - 1, max(0, math.floor(col / (2 * r) * n)))
        row = min(n - 1, max(0, math.floor(((cy + r) - y) / (2 * r) * n)))
        return INK if _MASKS[key][row, col] else None
    if dist > r - 0.16:
        return INK
    n = round(2 * r * c["hd"][face])
    if n not in _MASKS:
        _MASKS[n] = emblem_mask(n)
    mask = _MASKS[n]
    col = (x - (cx - r)) if face == "front" else ((cx + r) - x)   # from behind the character's right is on the right
    col = min(n - 1, max(0, math.floor(col / (2 * r) * n)))
    row = min(n - 1, max(0, math.floor(((cy + r) - y) / (2 * r) * n)))
    return INK if mask[row, col] else EMBLEM_WHITE


def paint_belt(face, x, y, z, c):
    """The blue belt, wrapped twice (a line round its middle), inked top and bottom."""
    key = k("belt", face, x, y, z)
    if face == "top":
        return BLUE_SHADE
    if face == "bottom":
        return BLUE_DEEP
    y0, y1 = BELT
    if y < y0 + 0.26 or y > y1 - 0.26:
        return BLUE_INK
    colour = mix(BLUE_SHADE, BLUE, smooth((y - y0) / (y1 - y0)))
    if abs(y - (y0 + y1) / 2) < 0.2:
        colour = BLUE_DEEP
    elif y > y1 - 0.55:
        colour = mix(colour, BLUE_LIGHT, 0.45)
    if face in ("right", "left", "back"):
        colour = mix(colour, BLUE_SHADE, 0.25)
    return jitter(colour, key, 2)


def paint_knot(face, x, y, z, c):
    """The belt's round knot: lit on top, a fold through it, inked round its front."""
    key = k("knot", face, x, y, z)
    x0, x1, y0, y1, _, _ = box(c)
    if face == "front":
        if x < x0 + 0.26 or x > x1 - 0.26 or y < y0 + 0.26 or y > y1 - 0.26:
            return BLUE_INK
        if abs(x - (x0 + x1) / 2 + 0.2) < 0.15:
            return BLUE_DEEP
        return jitter(mix(BLUE, BLUE_LIGHT, 0.5 * smooth((y - y0) / (y1 - y0))), key, 2)
    return {"top": BLUE_LIGHT, "bottom": BLUE_DEEP}.get(face, BLUE_SHADE)


def paint_belt_end(face, x, y, z, c):
    """A hanging end of the belt (a strap: local coordinates; its front is the local top): inked along its edges,
    a fold down it, darker toward its end."""
    key = k("belt_end", face, x, y, z)
    d = c["data"]
    t = (z - d["start_z"]) / d["length"]
    if face == "top":
        if abs(x - d["mid_x"]) > d["half"] - 0.26 or t > 0.97:
            return BLUE_INK
        if abs(x - d["mid_x"] - 0.15) < 0.14 and t > 0.15:
            return BLUE_DEEP
        return jitter(mix(BLUE_LIGHT, BLUE_SHADE, 0.3 + 0.5 * t), key, 2)
    return BLUE_DEEP if face in ("bottom", "back") else BLUE_SHADE


def paint_flap(face, x, y, z, c):
    """The gi top below the belt, a little flared: an inked hem, the overlapping edge on the front (continuing the
    lapel's line from the chest), folds, the insides darker. Ultra Instinct: torn to a ragged strip."""
    key = k("flap", face, x, y, z)
    part = c["data"]["part"]
    hem = FLAP_BACK if part == "back" else FLAP_FRONT
    u = x if face in ("front", "back") else z
    if FORM in TORN_SHIRT:
        return None
    if FORM in SHIRTLESS:
        if face in ("bottom",):
            return None
        rag = FLAP_TOP - 0.9 - saw(u + 0.2, 0.8, 0.6)
        if y < rag:
            return None
        if y < rag + 0.26:
            return GI_INK
    if face == "bottom":
        return GI_DEEP
    if face == "top":
        return GI_SHADE
    inside = (part == "front" and face == "back") or (part == "back" and face == "front") or \
             (part == "side" and inner(face, x))
    if inside:
        return mix(GI_DEEP, GI_SHADE, 0.3)
    colour = gi_tone(face, y + 2.0, key)
    if y < hem + 0.26:
        return mix(GI_DEEP, GI_INK, 0.35)                        # the hem
    if part == "front" and face == "front" and -3.5 < x < -3.0:
        return GI_FOLD                                           # the overlapping edge
    if on_lines((abs(u), y), [[(1.4, 11.3), (1.9, 9.9)]]):
        return GI_FOLD
    return mix(colour, GI_SHADE, 0.25)


def paint_sleeve(face, x, y, z, c):
    """The gi's cap over the shoulder, inked round its edge. Gone with the gi top (Super Saiyan, Ultra Instinct)."""
    if FORM in NO_GI_TOP:
        return None
    key = k("sleeve", face, x, y, z)
    _, _, y0, _, _, _ = box(c)
    if face == "top":
        return jitter(mix(GI, GI_LIGHT, 0.45), key, 2)
    if face == "bottom":
        return GI_DEEP
    if y < y0 + 0.26:
        return GI_INK
    colour = gi_tone(face, 16.0, key)
    if inner(face, x) or face == "back":
        colour = mix(colour, GI_SHADE, 0.55)
    elif y < y0 + 0.8:
        colour = mix(colour, GI_SHADE, 0.45)
    return colour


def paint_undersleeve(face, x, y, z, c):
    """The blue undershirt's short sleeve, showing under the orange cap: inked at its hem, a fold in it. Only under
    the classic gi (Base): the Whis gi has no undershirt, and the torn one's sleeves are painted on the arm."""
    if FORM in SHIRTLESS + TORN_SHIRT + WHIS_GI:
        return None
    key = k("undersleeve", face, x, y, z)
    _, _, y0, _, _, _ = box(c)
    if face in ("top", "bottom"):
        return BLUE_DEEP
    if y < y0 + 0.26:
        return BLUE_INK
    colour = mix(BLUE_SHADE, BLUE, smooth((y - y0) / 1.2))
    if inner(face, x) or face == "back":
        colour = mix(colour, BLUE_SHADE, 0.5)
    if outer(face, x) and abs(z - 0.6) < 0.2 and y < y0 + 1.2:
        colour = BLUE_DEEP
    return jitter(colour, key, 2)


# (|x|, y) on an arm's front and back, (z, y) on its sides: the muscles' ink lines
ARM_BACK_INK = [[(5.0, 19.2), (6.0, 18.9), (7.0, 19.3)]]          # the triceps
ARM_OUTER_INK = [[(-1.4, 21.6), (0.0, 20.9), (1.4, 21.6)],       # the deltoid
                 [(0.6, 20.4), (1.0, 18.6)]]                      # between the biceps and triceps


def paint_arm(face, x, y, z, c):
    """Bare, muscular skin, the muscles' edges in shade: the deltoid (under the sleeves, bare in Ultra Instinct), the biceps and
    triceps, the forearm; lit on top and outside, shaded inside and behind."""
    key = k("arm", face, x, y, z)
    if FORM in TORN_SHIRT and y > 17.9:
        u = x if face in ("front", "back") else z
        edge = (21.0 if x < 0 else 22.8) + saw(u * 1.3 + (0.0 if x < 0 else 0.7), 0.7, 0.32)
        if face == "top" or y > edge + 0.26:
            colour = mix(BLUE_SHADE, BLUE, 0.6)
            if face == "top":
                colour = mix(colour, BLUE_LIGHT, 0.25)
            elif inner(face, x) or face == "back":
                colour = mix(colour, BLUE_SHADE, 0.5)
            return jitter(colour, key, 2)
        if y > edge:
            return BLUE_INK
    if face == "top":
        return SKIN_LIGHT
    if face == "bottom":
        return SKIN_SHADE
    ax = abs(x)
    colour = SKIN
    if face == "back":
        colour = mix(SKIN, SKIN_SHADE, 0.45)
        if on_lines((ax, y), ARM_BACK_INK):
            return mix(SKIN_SHADE, SKIN_DEEP, 0.3)
    elif inner(face, x):
        colour = mix(SKIN, SKIN_SHADE, 0.45)
    elif face == "front":
        colour = mix(SKIN_LIGHT, SKIN, smooth((20.5 - y) / 3.0))  # lit at the top, evenly (no marks: a lit
        if abs(ax - 6.0) > 1.45:                                  # block over a line read as a little face)
            colour = mix(colour, SKIN_SHADE, 0.3)                 # rounding off at its edges
    else:
        if on_lines((z, y), ARM_OUTER_INK):
            return SKIN_SHADE
        if y > 21.2:
            colour = mix(colour, SKIN_LIGHT, 0.35)                # the deltoid, lit
        if y < 18.0 and z > 0.0:
            colour = mix(colour, SKIN_SHADE, 0.3)
    return jitter(colour, key, 2)


def paint_wristband(face, x, y, z, c):
    """A big blue wristband: inked at its top (forearm part) or bottom (hand part), a light band near the top."""
    key = k("band", face, x, y, z)
    _, _, y0, y1, _, _ = box(c)
    if face == "top":
        return BLUE_LIGHT
    if face == "bottom":
        return BLUE_DEEP
    end = c["data"]["end"]
    if (end == "top" and y > y1 - 0.26) or (end == "bottom" and y < y0 + 0.26):
        return BLUE_INK
    colour = mix(BLUE_SHADE, BLUE, smooth((y - 13.3) / 3.3))
    if end == "top" and y1 - 0.8 < y < y1 - 0.3:
        colour = mix(colour, BLUE_LIGHT, 0.45)
    if inner(face, x) or face == "back":
        colour = mix(colour, BLUE_SHADE, 0.35)
    return jitter(colour, key, 2)


def paint_fist(face, x, y, z, c):
    """A fist: the fingers curled in front (ink between them), the knuckles lit; the palm side darker."""
    key = k("fist", face, x, y, z)
    ax = abs(x)
    if face == "top":
        return SKIN
    u = ax - 4.0                                                  # 0 at the inner side .. 4 at the outer
    if face == "front":
        if y < 12.35:
            return SKIN_SHADE
        if y > 13.0:
            return mix(SKIN, SKIN_LIGHT, 0.5)                     # the knuckles
        if any(abs(u - line) < 0.13 for line in (1.0, 2.0, 3.0)):
            return SKIN_INK                                       # between the fingers
        return jitter(SKIN, key, 2)
    if face == "bottom":
        if z < -1.2 and any(abs(u - line) < 0.13 for line in (1.0, 2.0, 3.0)):
            return SKIN_INK
        return SKIN_SHADE
    if face == "back":
        return jitter(mix(SKIN, SKIN_SHADE, 0.35), key, 2)
    if inner(face, x):
        if abs(y - 12.9) < 0.13 and z < -0.4:
            return SKIN_INK                                       # the curled fingers' line
        return jitter(mix(SKIN, SKIN_SHADE, 0.45), key, 2)
    return jitter(SKIN, key, 2)


def paint_thumb(face, x, y, z, c):
    if face == "top":
        return SKIN_LIGHT
    if face in ("bottom", "back"):
        return SKIN_SHADE
    return SKIN


# (a, y) on a leg's front and back, a = |x| - LEG_MID (inner side negative); (z, y) on its sides
TROUSER_FRONT_INK = [[(-1.3, 11.2), (-0.1, 9.6)], [(0.6, 10.4), (1.5, 9.0)], [(-1.2, 6.6), (0.5, 5.6)]]
TROUSER_BACK_INK = [[(-1.0, 11.0), (0.4, 9.2)], [(-0.6, 6.6), (0.9, 5.6)]]
TROUSER_SIDE_INK = [[(-1.2, 11.2), (0.6, 9.4)], [(-0.4, 7.4), (1.0, 6.2)]]


def ragged_hole(dx, dy, rx, ry, seed=0.0):
    """A torn hole round (0, 0), rx by ry, its edge ragged: 0 outside, 1 inside, 0.5 its inked edge."""
    r = math.hypot(dx / rx, dy / ry) + 0.16 * math.sin(dx * 9.0 + dy * 7.0 + seed) + 0.08 * math.sin(dx * 23.0 - dy * 17.0)
    return 1.0 if r < 0.85 else (0.5 if r < 1.05 else 0.0)


# the torn trousers: holes per leg (sign of x, centre a = |x| - LEG_MID, y, rx, ry), front faces
TROUSER_HOLES = {
    "ultra_instinct": [(-1, 0.0, 6.0, 1.25, 0.95), (1, 0.0, 6.0, 1.25, 0.95)],
    "super_saiyan": [(-1, 0.85, 6.0, 1.05, 0.9), (-1, -0.3, 3.2, 0.75, 0.6), (1, 0.9, 9.3, 0.8, 0.7),
                     (1, 0.2, 4.4, 1.15, 0.9)],   # clear of the belt's hanging ends
}


def knee_tear(a, y):
    """Ultra Instinct's torn knees: a ragged hole over the front of each knee. 0 outside, 1 inside, 0.5 its edge."""
    r = math.hypot(a / 1.25, (y - 6.0) / 0.95) + 0.18 * math.sin(a * 9.0 + y * 5.0)
    return 1.0 if r < 0.85 else (0.5 if r < 1.05 else 0.0)


def paint_trouser(face, x, y, z, c):
    """Baggy orange trousers with inked folds, the inside of the leg darker. Super Saiyan and Ultra Instinct: torn
    (TROUSER_HOLES)."""
    key = k("trouser", face, x, y, z)
    if face == "top":
        return GI_SHADE
    if face == "bottom":
        return GI_DEEP
    a = abs(x) - LEG_MID
    if face == "front" and FORM in TROUSER_HOLES:
        tear = max((ragged_hole(a - ha, y - hy, rx, ry, hy) for sign, ha, hy, rx, ry in TROUSER_HOLES[FORM]
                    if sign * x > 0), default=0.0)
        if tear == 1.0:
            return jitter(mix(SKIN, SKIN_SHADE, 0.2), key, 2)
        if tear == 0.5:
            return GI_INK
    colour = gi_tone(face, y, key)
    if face == "front" and on_lines((a, y), TROUSER_FRONT_INK):
        return GI_FOLD
    if face == "back" and on_lines((a, y), TROUSER_BACK_INK):
        return GI_FOLD
    if face in ("right", "left") and on_lines((z, y), TROUSER_SIDE_INK):
        return GI_FOLD
    if inner(face, x) or face == "back":
        colour = mix(colour, GI_SHADE, 0.55)
    elif face == "front" and a > 0.9:
        colour = mix(colour, GI_SHADE, 0.45)
    return colour


def paint_blouse(face, x, y, z, c):
    """The trousers bloused over the boot's top: puffed, gathered, inked underneath."""
    key = k("blouse", face, x, y, z)
    _, _, y0, y1, _, _ = box(c)
    if face == "top":
        return GI_SHADE
    if face == "bottom":
        return GI_DEEP
    if y < y0 + 0.26:
        return GI_INK
    colour = gi_tone(face, y + 2.0, key)
    a = abs(x) - LEG_MID
    u = a if face in ("front", "back") else z
    if abs(((u + 0.1) % 1.15) - 0.57) < 0.14 and y < y1 - 0.3:
        return mix(colour, GI_FOLD, 0.8)                          # the gathers
    if y < y0 + 0.6 or inner(face, x) or face == "back":
        colour = mix(colour, GI_SHADE, 0.5)
    return colour


def paint_boot(face, x, y, z, c):
    """Blue boots: a yellow border round the top, red laces crossing up the front over a dark tongue, inked."""
    key = k("boot", face, x, y, z)
    if face == "top":
        return BLUE_DEEP
    if face == "bottom":
        return SOLE
    a = abs(x) - LEG_MID
    _, _, _, y1, _, _ = box(c)
    if y > y1 - 0.55:
        return TRIM if y > y1 - 0.3 else TRIM_SHADE                # the yellow border
    if y > y1 - 0.8:
        return BLUE_INK
    if face == "front" and 0.9 < y < y1 - 0.8:
        if abs(abs(a) - 0.72) < 0.14:
            return BLUE_INK                                      # the tongue's edges
        if abs(a) < 0.62:
            rung = (y - 0.9) % 0.6
            on_x = abs(abs(a) - (0.5 - rung / 0.6)) < 0.16 or abs(abs(a) - rung / 0.6 * 0.5) < 0.16
            if on_x and abs(a) < 0.55:
                return LACE if rung < 0.3 else LACE_SHADE         # the red laces crossing
            return BLUE_DEEP
    colour = mix(BLUE_SHADE, BLUE, smooth(y / 3.0))
    if face == "front" and abs(a) > 1.3:
        colour = mix(colour, BLUE_SHADE, 0.4)
    if inner(face, x) or face == "back":
        colour = mix(colour, BLUE_SHADE, 0.45)
    if y < 0.75:
        colour = mix(colour, BLUE_DEEP, 0.6)
    return jitter(colour, key, 2)


def paint_toe(face, x, y, z, c):
    key = k("toe", face, x, y, z)
    if face == "top":
        return jitter(mix(BLUE, BLUE_LIGHT, 0.45), key, 2)
    if face == "bottom":
        return SOLE
    if y > 1.6 - 0.26:
        return BLUE_INK
    return jitter(mix(BLUE_SHADE, BLUE, 0.5), key, 2)


def paint_sole(face, x, y, z, c):
    return SOLE if face != "top" else mix(SOLE, BLUE_DEEP, 0.5)


# ------------------------------------------------------------------ the hair
# (root, first direction, second direction, length, width, thickness[, normal]): roots in the head's unrotated frame
# (the head spans x -4..4, y 24..32, z -4..4). The default normal faces front, so a spike reads as a broad blade from
# the front. Character's right is -x (the viewer's left, seen from the front).
UP, BACKWARD = (0, 1, 0), (0, 0, 1)
OUT_RIGHT, OUT_LEFT = (-1, 0, 0), (1, 0, 0)
def nape(y=26.6, lengths=(2.4, 2.9, 2.6, 2.2)):
    """The jagged edge the hair ends in at the back of the neck: short points hanging down, broad side back."""
    return [((x, y, 3.9), (0.05 * x, -1.0, 0.2), (-0.02 * x, -1.0, 0.05), l, 2.6, 1.0, BACKWARD)
            for x, l in zip((-3.0, -1.0, 1.0, 3.0), lengths)]


# Base: one solid mass of broad blades (the user's 3D model, front and back), sweeping up and over to his right;
# the roots sit inside the head, so the blades grow out of the mass. At the back they point out to the sides and up
# with their broad side to the back (pointing straight back, a blade is seen end on: a blob), over a jagged nape.
BASE_HAIR = [
    # the crown: the big blade rising and curling over to his right
    ((-0.6, 31.4, 0.6), (0.05, 1.0, 0.12), (-0.75, 0.75, 0.1), 10.5, 6.0, 3.6),
    # his right: three broad blades sweeping out and up, layered
    ((-2.6, 31.0, 0.4), (-0.55, 1.0, 0.1), (-1.0, 0.42, 0.08), 11.5, 6.0, 3.3),
    ((-3.3, 29.6, 0.8), (-1.0, 0.35, 0.12), (-1.0, 0.12, 0.15), 11.0, 5.6, 3.0),
    ((-3.5, 28.0, 1.2), (-1.0, -0.15, 0.2), (-1.0, -0.38, 0.25), 8.5, 4.6, 2.6),
    # his left: shorter blades out to the side
    ((2.3, 31.2, 0.5), (0.4, 1.0, 0.1), (0.85, 0.65, 0.12), 8.5, 5.2, 3.0),
    ((3.3, 29.6, 0.9), (1.0, 0.3, 0.2), (1.0, 0.05, 0.28), 8.5, 5.0, 2.8),
    ((3.4, 28.0, 1.3), (1.0, -0.25, 0.3), (1.0, -0.5, 0.35), 6.0, 4.0, 2.4),
    # over the forehead: two rising from the hairline behind the bangs
    ((-1.4, 31.6, -2.3), (-0.3, 1.0, -0.2), (-0.65, 0.85, 0.05), 6.5, 5.0, 3.0),
    ((1.6, 31.6, -2.3), (0.3, 1.0, -0.2), (0.6, 0.85, 0.08), 5.5, 4.4, 2.8),
    # the back: broad side to the back, out to both sides and up, layered
    ((0.0, 30.6, 3.1), (-0.05, 1.0, 0.25), (-0.45, 0.9, 0.3), 8.0, 5.6, 2.8, BACKWARD),
    ((-2.0, 29.6, 3.1), (-1.0, 0.3, 0.35), (-1.0, 0.12, 0.25), 10.0, 5.4, 2.6, BACKWARD),
    ((-2.2, 27.7, 3.3), (-1.0, -0.1, 0.3), (-1.0, -0.32, 0.22), 8.0, 4.6, 2.4, BACKWARD),
    ((2.0, 29.8, 3.1), (1.0, 0.25, 0.35), (1.0, 0.05, 0.25), 8.0, 5.0, 2.6, BACKWARD),
    ((2.2, 27.8, 3.3), (1.0, -0.15, 0.3), (1.0, -0.38, 0.22), 6.5, 4.2, 2.4, BACKWARD),
    *nape(),
    # the bangs: pointed locks over the forehead, the middle one down between the eyes
    ((-3.1, 31.7, -3.9), (-0.3, -1.0, -0.3), (0.1, -1.0, -0.1), 2.6, 2.6, 1.2),
    ((-1.5, 31.9, -4.0), (-0.1, -1.0, -0.35), (0.25, -1.0, -0.1), 2.9, 2.6, 1.2),
    ((0.1, 31.9, -4.0), (0.05, -1.0, -0.35), (-0.1, -1.0, -0.1), 3.6, 2.4, 1.1),
    ((1.6, 31.9, -4.0), (0.15, -1.0, -0.35), (-0.25, -1.0, -0.1), 2.7, 2.6, 1.2),
    ((3.1, 31.7, -3.9), (0.35, -1.0, -0.3), (0.0, -1.0, -0.1), 2.4, 2.4, 1.2),
    # the sideburns: long locks at the temples, down past the eyes
    ((-4.1, 30.6, -2.5), (-0.2, -1.0, -0.15), (0.05, -1.0, 0.0), 3.8, 2.2, 1.0, OUT_RIGHT),
    ((4.1, 30.6, -2.5), (0.2, -1.0, -0.15), (-0.05, -1.0, 0.0), 3.8, 2.2, 1.0, OUT_LEFT),
]
SUPER_HAIR = [
    # standing straight up in a tall fan of broad blades
    ((0.0, 31.6, 0.2), (0.0, 1.0, 0.1), (0.0, 1.0, 0.3), 10.4, 5.8, 3.8),
    ((-2.2, 31.5, 0.3), (-0.3, 1.0, 0.1), (-0.55, 1.0, 0.25), 9.3, 5.2, 3.6),
    ((2.2, 31.5, 0.3), (0.3, 1.0, 0.1), (0.55, 1.0, 0.25), 9.3, 5.2, 3.6),
    ((-3.5, 30.8, 0.5), (-0.7, 1.0, 0.1), (-1.0, 0.8, 0.2), 8.2, 4.8, 3.2),
    ((3.5, 30.8, 0.5), (0.7, 1.0, 0.1), (1.0, 0.8, 0.2), 8.2, 4.8, 3.2),
    ((-3.7, 29.3, 0.8), (-1.0, 0.35, 0.15), (-1.0, 0.75, 0.2), 6.4, 4.2, 2.8),
    ((3.7, 29.3, 0.8), (1.0, 0.35, 0.15), (1.0, 0.75, 0.2), 6.4, 4.2, 2.8),
    # over the forehead, swept up
    ((-1.5, 31.6, -2.2), (-0.15, 1.0, -0.15), (-0.3, 1.0, 0.15), 7.0, 4.6, 3.0),
    ((1.5, 31.6, -2.2), (0.2, 1.0, -0.15), (0.35, 1.0, 0.15), 6.6, 4.6, 3.0),
    # the spiky hairline
    ((-3.0, 31.0, -3.3), (-0.3, 1.0, 0.0), (-0.55, 1.0, 0.25), 4.8, 3.4, 2.5),
    ((3.0, 31.0, -3.3), (0.3, 1.0, 0.0), (0.55, 1.0, 0.25), 4.8, 3.4, 2.5),
    ((0.0, 31.3, -3.4), (0.0, 1.0, 0.0), (0.1, 1.0, 0.25), 5.2, 3.6, 2.6),
    # the back: broad side to the back, standing up and back, layered
    ((0.0, 31.0, 3.1), (0.0, 1.0, 0.25), (0.0, 1.0, 0.45), 8.5, 5.8, 2.8, BACKWARD),
    ((-2.4, 30.4, 3.1), (-0.5, 1.0, 0.25), (-0.85, 0.85, 0.35), 7.5, 5.2, 2.6, BACKWARD),
    ((2.4, 30.4, 3.1), (0.5, 1.0, 0.25), (0.85, 0.85, 0.35), 7.5, 5.2, 2.6, BACKWARD),
    ((-2.6, 28.4, 3.3), (-1.0, 0.45, 0.25), (-1.0, 0.75, 0.25), 6.5, 4.6, 2.4, BACKWARD),
    ((2.6, 28.4, 3.3), (1.0, 0.45, 0.25), (1.0, 0.75, 0.25), 6.5, 4.6, 2.4, BACKWARD),
    *nape(lengths=(2.2, 2.6, 2.4, 2.1)),
    # the one big lock falling over the forehead
    ((-0.8, 31.9, -4.0), (-0.2, -1.0, -0.35), (0.25, -1.0, -0.1), 4.2, 2.8, 1.2),
    # the temples
    ((-4.1, 30.3, -2.5), (-0.2, -1.0, -0.15), (0.05, -1.0, 0.0), 2.4, 1.8, 1.0, OUT_RIGHT),
    ((4.1, 30.3, -2.5), (0.2, -1.0, -0.15), (-0.05, -1.0, 0.0), 2.4, 1.8, 1.0, OUT_LEFT),
]
UI_HAIR = [
    # swept up and back
    ((0.0, 31.6, 0.5), (0.0, 1.0, 0.3), (0.0, 0.75, 0.8), 8.2, 5.2, 3.6),
    ((-2.4, 31.4, 0.6), (-0.4, 1.0, 0.3), (-0.7, 0.75, 0.7), 7.4, 4.8, 3.4),
    ((2.4, 31.4, 0.6), (0.4, 1.0, 0.3), (0.7, 0.75, 0.7), 7.4, 4.8, 3.4),
    ((-3.7, 30.4, 0.8), (-0.9, 0.9, 0.3), (-1.0, 0.45, 0.6), 6.4, 4.2, 3.0),
    ((3.7, 30.4, 0.8), (0.9, 0.9, 0.3), (1.0, 0.45, 0.6), 6.4, 4.2, 3.0),
    ((-1.4, 31.5, -2.2), (-0.2, 1.0, 0.0), (-0.35, 0.8, 0.6), 6.4, 4.2, 3.0),
    ((1.4, 31.5, -2.2), (0.2, 1.0, 0.0), (0.35, 0.8, 0.6), 6.0, 4.2, 3.0),
    # the hairline
    ((-3.0, 31.0, -3.3), (-0.3, 1.0, 0.1), (-0.55, 0.8, 0.55), 4.2, 3.2, 2.4),
    ((3.0, 31.0, -3.3), (0.3, 1.0, 0.1), (0.55, 0.8, 0.55), 4.2, 3.2, 2.4),
    ((0.0, 31.3, -3.4), (0.0, 1.0, 0.1), (0.0, 0.8, 0.6), 4.6, 3.4, 2.5),
    # the back: broad side to the back, up and swept back, layered
    ((0.0, 31.0, 3.1), (0.0, 1.0, 0.35), (0.0, 0.8, 0.55), 7.5, 5.4, 2.8, BACKWARD),
    ((-2.4, 30.2, 3.1), (-0.5, 1.0, 0.35), (-0.75, 0.7, 0.5), 6.5, 5.0, 2.6, BACKWARD),
    ((2.4, 30.2, 3.1), (0.5, 1.0, 0.35), (0.75, 0.7, 0.5), 6.5, 5.0, 2.6, BACKWARD),
    ((-2.6, 28.4, 3.3), (-1.0, 0.4, 0.4), (-1.0, 0.55, 0.55), 5.5, 4.4, 2.4, BACKWARD),
    ((2.6, 28.4, 3.3), (1.0, 0.4, 0.4), (1.0, 0.55, 0.55), 5.5, 4.4, 2.4, BACKWARD),
    *nape(lengths=(2.0, 2.4, 2.2, 1.9)),
    # two short locks at the front
    ((-2.2, 31.9, -4.0), (-0.3, -1.0, -0.35), (0.05, -1.0, -0.1), 2.4, 2.2, 1.0),
    ((2.2, 31.9, -4.0), (0.35, -1.0, -0.35), (0.0, -1.0, -0.1), 2.1, 2.0, 1.0),
    # the temples
    ((-4.1, 30.3, -2.5), (-0.2, -1.0, -0.15), (0.05, -1.0, 0.0), 2.0, 1.6, 1.0, OUT_RIGHT),
    ((4.1, 30.3, -2.5), (0.2, -1.0, -0.15), (-0.05, -1.0, 0.0), 2.0, 1.6, 1.0, OUT_LEFT),
]


def hair_bones(name, spikes, back_bottom):
    """One hair set: a bone under the head with the hair covering the head (top, back, sides; darker, set back
    behind the spikes and the locks that make the hairline), and two bones per spike under it."""
    caps = [
        cube(paint_hair_cap, [-4.3, 31.0, -3.9], [8.6, 1.3, 8.3]),
        cube(paint_hair_cap, [-4.4, back_bottom, 3.6], [8.8, 31.2 - back_bottom, 0.8]),
        *both(cube(paint_hair_cap, [-4.45, 28.4, -3.0], [0.5, 3.2, 7.0])),
    ]
    bones = [{"name": name, "parent": "head", "pivot": [0, 24, 0], "cubes": caps}]
    for i, s in enumerate(spikes):
        root, d1, d2, length, width, thick = s[:6]
        normal = s[6] if len(s) > 6 else (0, 0, -1)
        bones += curved_spike(f"{name}_{i}", name, root, d1, d2, length, width, thick, normal)
    return bones


# ------------------------------------------------------------------ the model
def arm_bones(side, sign):
    """Upper arm (shoulder pivot) -> forearm (elbow) -> hand (wrist), as King Crimson's: the gi's orange cap over
    the shoulder and the undershirt's blue sleeve under it, bare arms, a big blue wristband, a fist with its
    thumb."""
    def m(cubes):
        return cubes if sign < 0 else [mirror_x(c) for c in cubes]
    return [
        {"name": f"{side}_arm", "parent": "body", "pivot": [5 * sign, 22, 0], "cubes": m([
            cube(paint_arm, [-8, 18, -2], [4, 6, 4]),
            cube(paint_arm_muscle, [-8.3, 21.2, -2.3], [4.6, 3.0, 4.6], bare_only=True),   # the deltoid
            cube(paint_arm_muscle, [-7.6, 18.4, -2.55], [3.2, 2.7, 0.55]),                 # the biceps
            cube(paint_arm_muscle, [-7.6, 18.6, 2.0], [3.2, 2.5, 0.45]),                   # the triceps
            cube(paint_undersleeve, [-8.2, 20.1, -2.2], [4.4, 2.0, 4.4]),
            cube(paint_sleeve, [-8.35, 21.7, -2.35], [4.7, 2.6, 4.7]),
        ])},
        {"name": f"{side}_forearm", "parent": f"{side}_arm", "pivot": [6 * sign, 18, 0], "cubes": m([
            cube(paint_arm, [-8, 15, -2], [4, 3, 4]),
            cube(paint_arm_muscle, [-8.35, 16.95, -1.9], [0.35, 1.05, 3.6]),              # the forearm, outside
            cube(paint_arm_muscle, [-7.5, 16.95, -2.35], [3.0, 1.05, 0.35]),              # ... and in front
            cube(paint_wristband, [-8.3, 15, -2.3], [4.6, 1.9, 4.6], end="top"),
        ])},
        {"name": f"{side}_hand", "parent": f"{side}_forearm", "pivot": [6 * sign, 15, 0], "cubes": m([
            cube(paint_fist, [-8, 12, -2], [4, 3, 4]),
            cube(paint_wristband, [-8.3, 13.3, -2.3], [4.6, 1.7, 4.6], end="bottom"),
            cube(paint_thumb, [-4.7, 12.6, -2.55], [0.95, 1.35, 0.8]),
        ])},
    ]


def leg_bones(side, sign):
    """Thigh (hip pivot) -> shin (knee): baggy trousers bloused over a blue boot (yellow border, red laces)."""
    def m(cubes):
        return cubes if sign < 0 else [mirror_x(c) for c in cubes]
    return [
        {"name": f"{side}_leg", "parent": "root", "pivot": [1.9 * sign, 12, 0], "cubes": m([
            cube(paint_trouser, [-3.9, 6, -2], [4, 6, 4]),
        ])},
        {"name": f"{side}_shin", "parent": f"{side}_leg", "pivot": [1.9 * sign, 6, 0], "cubes": m([
            cube(paint_trouser, [-3.9, 4, -2], [4, 2, 4]),
            cube(paint_blouse, [-4.2, 3.9, -2.3], [4.6, 1.35, 4.6]),
            cube(paint_boot, [-4.1, 0, -2.2], [4.4, 4.25, 4.4]),
            cube(paint_toe, [-3.95, 0, -2.95], [4.1, 1.6, 0.8]),
            cube(paint_sole, [-4.2, 0, -3.05], [4.6, 0.45, 5.35]),
        ])},
    ]


def build_bones():
    bones = [{"name": "root", "pivot": [0, 0, 0], "cubes": []}]

    # ---- the body: the gi top, the emblems, the belt and its round knot
    ex, ey, er = EMBLEM
    bx, by, br = BACK_EMBLEM
    y0, y1 = BELT
    bones.append({"name": "body", "parent": "root", "pivot": [0, 12, 0], "cubes": [
        cube(paint_torso, [-4, 12, -2], [8, 12, 4]),
        cube(paint_emblem, [ex - er, ey - er, PEC_FRONT - 0.12], [2 * er, 2 * er, 0.12], {"front": EMBLEM_HD},
             centre=EMBLEM, faces="front"),                       # on the chest muscle
        *both(cube(paint_chest_muscle, [-PEC[1], PEC[2], PEC_FRONT], [PEC[1] - PEC[0], PEC[3] - PEC[2], PEC[4]],
                   side="front")),
        *[a for y0, h in ((17.3, 1.2), (16.0, 1.1), (14.7, 1.1))                 # a six-pack
          for a in both(cube(paint_chest_muscle, [-1.75, y0, -2.3], [1.5, h, 0.3], side="front", bare_only=True))],
        *both(cube(paint_chest_muscle, [-3.4, 19.9, 2.0], [2.9, 3.1, 0.35], side="back", bare_only=True)),
        cube(paint_emblem, [bx - br, by - br, 2.0], [2 * br, 2 * br, 0.12], {"back": BACK_EMBLEM_HD},
             centre=BACK_EMBLEM, faces="back"),
        cube(paint_belt, [-4.3, y0, -2.3], [8.6, y1 - y0, 4.6]),
        cube(paint_knot, [-1.05, y0 - 0.35, -2.95], [2.1, 2.2, 0.7]),
        cube(paint_knot, [-0.75, y0 - 0.05, -3.25], [1.5, 1.6, 0.35]),
    ]})
    # the belt's two long ends, down to the knees, widening a little
    bones.append(strap("belt_end_right", (-0.45, y0 + 0.1, -2.95), (-1.55, 6.4, -2.8), (1.0, 1.15, 1.35), 0.35,
                       paint_belt_end, parent="body"))
    bones.append(strap("belt_end_left", (0.45, y0 + 0.1, -2.95), (1.05, 7.2, -2.8), (1.0, 1.15, 1.3), 0.35,
                       paint_belt_end, parent="body"))

    # ---- the gi top below the belt: two front panels (each wrapping round the outside of its thigh) and a back
    # one, hung from the waist and flared a little, so the legs have room
    for side, sign in (("right", -1), ("left", 1)):
        panel = [cube(paint_flap, [-4.35, FLAP_FRONT, -2.55], [4.3, FLAP_TOP - FLAP_FRONT, 0.45], part="front"),
                 cube(paint_flap, [-4.45, FLAP_FRONT, -2.55], [0.45, FLAP_TOP - FLAP_FRONT, 5.1], part="side")]
        if sign > 0:
            panel = [mirror_x(c) for c in panel]
        bones.append({"name": f"{side}_flap", "parent": "body", "pivot": [2.2 * sign, FLAP_TOP, -2.3],
                      "rotation": [-5, 0, -4 * sign], "cubes": panel})
    bones.append({"name": "back_flap", "parent": "body", "pivot": [0, FLAP_TOP, 2.3], "rotation": [5, 0, 0],
                  "cubes": [cube(paint_flap, [-4.45, FLAP_BACK, 2.1], [8.9, FLAP_TOP - FLAP_BACK, 0.45],
                                 part="back")]})

    # ---- the head: the face, the ears; the hair sets under it (the game shows the form's)
    bones.append({"name": "head", "parent": "body", "pivot": [0, 24, 0], "cubes": [
        cube(paint_skull, [-4, 24, -4], [8, 8, 8], {"front": HD}),
        *both(cube(paint_ear, [-4.5, 26.5, -0.5], [0.55, 1.9, 1.5])),
    ]})
    bones += hair_bones("hair_base", BASE_HAIR, 26.3)   # the backs end where the nape's points hang from
    bones += hair_bones("hair_super", SUPER_HAIR, 26.3)
    bones += hair_bones("hair_ui", UI_HAIR, 26.3)

    bones += arm_bones("right", -1) + arm_bones("left", 1)
    bones += leg_bones("right", -1) + leg_bones("left", 1)
    return bones


# ------------------------------------------------------------------ texture + UVs
def paint_face(c, face):
    fw, fh = face_size(c, face)
    d = c["hd"].get(face, DENSITY)
    tw, th = max(1, math.ceil(fw * d - 1e-9)), max(1, math.ceil(fh * d - 1e-9))
    rows = []
    for tr in range(th):
        row = []
        for tc in range(tw):
            s, t = (tc + 0.5) / tw * fw, (tr + 0.5) / th * fh
            x, y, z = surface_point(c, face, s, t)
            row.append(c["painter"](face, x, y, z, c))
        rows.append(row)
    return rows


def pack(regions, width, height):
    """Shelf-packs the regions (tallest first); None if they don't fit."""
    places = []
    x = y = shelf = 0
    for c, face, rows in regions:
        th, tw = len(rows), len(rows[0])
        if x + tw > width:
            x, y, shelf = 0, y + shelf, 0
        if y + th > height:
            return None
        places.append((x, y))
        x += tw
        shelf = max(shelf, th)
    return places, y + shelf


def build_textures(bones):
    """Packs every face once and paints it for every form at the same place: one layout, a texture per form (and a
    glow map for the forms that glow). A face is in the model if any form paints some of it."""
    global FORM
    regions = []
    for bone in bones:
        for c in bone["cubes"]:
            c["uv"] = {}
            for face in FACES:
                painted = {}
                for form, *_ in FORMS:
                    FORM = form
                    painted[form] = paint_face(c, face)
                if all(px is None for rows in painted.values() for row in rows for px in row):
                    continue  # see-through in every form: leave the face out of the model
                regions.append((c, face, painted))
    regions.sort(key=lambda r: -len(r[2]["base"]))
    for width, height in TEX_SIZES:
        packed = pack([(c, f, p["base"]) for c, f, p in regions], width, height)
        if packed:
            break
    else:
        raise AssertionError("texture is full")
    places, used = packed
    textures = {}
    for form, *_ in FORMS:
        img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        pixels, glow_pixels = img.load(), glow.load()
        for (c, face, painted), (x, y) in zip(regions, places):
            rows = painted[form]
            for r, row in enumerate(rows):
                for col, colour in enumerate(row):
                    if colour is not None:
                        pixels[x + col, y + r] = tuple(colour) + (255,)
                        strength = glow_of(colour)
                        if strength > 0:
                            glow_pixels[x + col, y + r] = tuple(colour) + (round(255 * strength),)
            c["uv"][FACE_JSON[face]] = {"uv": [x, y], "uv_size": [len(rows[0]), len(rows)]}
        textures[form] = (img, glow)
    FORM = "base"
    print(f"texture {width}x{height}: {len(regions)} faces, {used} of {height} rows used")
    return textures


def build_geo(bones, width, height):
    out_bones = []
    for b in bones:
        out = {"name": b["name"], "pivot": [round(v, 4) for v in b["pivot"]]}
        if "parent" in b:
            out["parent"] = b["parent"]
        if b.get("rotation"):
            out["rotation"] = b["rotation"]
        cubes = []
        for c in b["cubes"]:
            if not c["uv"]:
                continue
            cj = {"origin": [round(v, 4) for v in c["origin"]], "size": [round(v, 4) for v in c["size"]],
                  "uv": c["uv"]}
            if c["inflate"]:
                cj["inflate"] = c["inflate"]
            cubes.append(cj)
        if cubes:
            out["cubes"] = cubes
        out_bones.append(out)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry." + NAME,
                "texture_width": width,
                "texture_height": height,
                "visible_bounds_width": 4,
                "visible_bounds_height": 3.5,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": out_bones,
        }],
    }


# ------------------------------------------------------------------ checks
def check(bones):
    """Every spike grows out of its hair set's cover of the head; every right limb bone has its left twin; the hair
    is about as wide as the references' (the Base spikes reach well out past the shoulders)."""
    names = {b["name"] for b in bones}
    for hair in HAIR_BONES:
        assert hair in names, ("no hair set", hair)
    spread = {hair: [0.0, 0.0] for hair in HAIR_BONES}
    for b in bones:
        if b.get("parent") in HAIR_BONES and b.get("part") == "root":
            x, y, z = b["pivot"]
            assert abs(x) <= 4.6 and 26.0 <= y <= 33.0 and abs(z) <= 4.6, ("a spike grows out of nothing", b["name"])
        if b.get("parent") in HAIR_BONES and b.get("part") == "tip":
            tx, ty, _ = b["tip"]
            s = spread[b["parent"]]
            s[0], s[1] = max(s[0], abs(tx)), max(s[1], ty)
        if b["name"].startswith("right_"):
            assert b["name"].replace("right_", "left_") in names, ("no left twin for", b["name"])
    assert spread["hair_base"][0] > 10.0, ("the Base hair is too narrow", spread["hair_base"])
    assert spread["hair_super"][1] > 40.0, ("the Super Saiyan hair is too short", spread["hair_super"])
    print("checks passed; hair reach (|x|, top): " +
          ", ".join(f"{h} ({s[0]:.1f}, {s[1]:.1f})" for h, s in spread.items()))


# ------------------------------------------------------------------ previews
def shown(form, pose=None):
    """A preview pose that hides every hair set but the form's (the game hides the bones)."""
    hair = next(h for f, _, h, _ in FORMS if f == form)
    out = dict(pose or {})
    for other in HAIR_BONES:
        if other != hair:
            out[other] = {"scale": [0, 0, 0]}
    return out


def guard_pose():
    """A guard: fists up in front of the chest, the left one further out, the knees a little bent."""
    return {
        "right_arm": {"rotation": [-42, 8, 10]},
        "right_forearm": {"rotation": [-62, 0, 0]},
        "left_arm": {"rotation": [-64, -8, -8]},
        "left_forearm": {"rotation": [-38, 0, 0]},
        "right_leg": {"rotation": [12, 0, 6]},
        "right_shin": {"rotation": [10, 0, 0]},
        "left_leg": {"rotation": [-14, 0, -6]},
        "left_shin": {"rotation": [8, 0, 0]},
    }


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump(data, f, indent=1)
        f.write("\n")
    print("wrote", os.path.relpath(path, ROOT))


def stack(rows):
    sheet = Image.new("RGB", (max(r.width for r in rows), sum(r.height for r in rows)))
    y = 0
    for row in rows:
        sheet.paste(row, (0, y))
        y += row.height
    return sheet


def main():
    bones = build_bones()
    check(bones)
    textures = build_textures(bones)
    width, height = textures["base"][0].size
    write_json(GEO_OUT, build_geo(bones, width, height))
    tex_paths = {}
    for form, tex_name, _, _ in FORMS:
        img, glow = textures[form]
        tex_paths[form] = os.path.join(TEX_DIR, tex_name + ".png")
        img.save(tex_paths[form])
        if form in GLOWING_FORMS:
            glow.save(os.path.join(TEX_DIR, tex_name + "_glowmask.png"))
    print("wrote", ", ".join(os.path.relpath(p, ROOT) for p in tex_paths.values()))

    os.makedirs(PREVIEW_DIR, exist_ok=True)
    render = geo_preview.render
    views = [(0, "front"), (35, "3/4"), (90, "side"), (180, "back")]
    rows = []
    for form, _, _, label in FORMS:
        images = [render(GEO_OUT, tex_paths[form], yaw, pose=shown(form), px_per_block=130, size=(330, 470))
                  for yaw, _ in views]
        rows.append(geo_preview.contact_sheet(images, [f"{label} {v}" for _, v in views]))
    stack(rows).save(os.path.join(PREVIEW_DIR, "forms.png"))

    heads = []
    for yaw in (0, 30, -70):
        images = [render(GEO_OUT, tex_paths[form], yaw, pose=shown(form), px_per_block=300, size=(360, 420),
                         focus_y=2.15) for form, *_ in FORMS]
        heads.append(geo_preview.contact_sheet(images, [label for *_, label in FORMS]))
    stack(heads).save(os.path.join(PREVIEW_DIR, "heads.png"))

    stance = [render(GEO_OUT, tex_paths[form], 25, pose=shown(form, guard_pose()), px_per_block=130,
                     size=(330, 470)) for form, *_ in FORMS]
    geo_preview.contact_sheet(stance, [label for *_, label in FORMS]).save(os.path.join(PREVIEW_DIR, "stance.png"))

    base = tex_paths["base"]
    details = [render(GEO_OUT, base, 0, pose=shown("base"), px_per_block=520, size=(360, 360), focus_y=1.25),
               render(GEO_OUT, base, 180, pose=shown("base"), px_per_block=520, size=(360, 360), focus_y=1.2),
               render(GEO_OUT, base, 20, pose=shown("base"), px_per_block=520, size=(360, 360), focus_y=0.62),
               render(GEO_OUT, base, 25, pose=shown("base"), px_per_block=650, size=(360, 360), focus_y=0.17,
                      view_pitch=-15),
               render(GEO_OUT, base, -60, pose=shown("base"), px_per_block=420, size=(360, 360), focus_y=1.15)]
    geo_preview.contact_sheet(details, ["chest", "back emblem", "belt", "boot", "arm"]).save(
        os.path.join(PREVIEW_DIR, "details.png"))

    ui = tex_paths["ultra_instinct"]
    ui_glow = os.path.join(TEX_DIR, "goku_ultra_instinct_glowmask.png")
    glow_views = [(0, "front"), (35, "3/4"), (160, "back 3/4")]
    day = [render(GEO_OUT, ui, yaw, pose=shown("ultra_instinct"), px_per_block=130, size=(330, 440))
           for yaw, _ in glow_views]
    night = [render(GEO_OUT, ui, yaw, pose=shown("ultra_instinct"), px_per_block=130, size=(330, 440),
                    glow_path=ui_glow, light=0.1, background=(8, 8, 14)) for yaw, _ in glow_views]
    stack([geo_preview.contact_sheet(day, [f"day {v}" for _, v in glow_views]),
           geo_preview.contact_sheet(night, [f"dark {v}" for _, v in glow_views])]).save(
        os.path.join(PREVIEW_DIR, "glow.png"))

    kc_geo = os.path.join(ASSETS, "geo", "entity", "king_crimson.geo.json")
    kc_tex = os.path.join(ASSETS, "textures", "entity", "king_crimson.png")
    if os.path.exists(kc_geo):
        pair = [render(kc_geo, kc_tex, 20, px_per_block=130, size=(330, 470)),
                render(GEO_OUT, base, 20, pose=shown("base"), px_per_block=130, size=(330, 470)),
                render(GEO_OUT, tex_paths["super_saiyan"], 20, pose=shown("super_saiyan"), px_per_block=130,
                       size=(330, 470))]
        geo_preview.contact_sheet(pair, ["King Crimson", "Goku", "Super Saiyan Goku"]).save(
            os.path.join(PREVIEW_DIR, "compare.png"))

    img = textures["base"][0]
    img.resize((img.width * 3, img.height * 3), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "texture.png"))

    if "--faces" in sys.argv:
        face_candidates(bones, textures)
    print("wrote previews to", os.path.relpath(PREVIEW_DIR, ROOT))


def face_candidates(bones, textures):
    """previews/goku/face_candidates.png: Base's head with each of BASE_FACE_CANDIDATES painted on, looking ahead,
    to the viewer's left and right (the pupils moved), and turned a little, for the user to pick from."""
    global FORM, BASE_FACE_ROWS
    skull = next(c for b in bones if b["name"] == "head" for c in b["cubes"] if c["painter"] is paint_skull)
    (ux, uy) = skull["uv"]["north"]["uv"]
    kept = BASE_FACE_ROWS
    FORM = "base"
    tmp = os.path.join(PREVIEW_DIR, "_candidate.png")
    views = [((0, 0), 0, "ahead"), ((-2, 0), 0, "looking left"), ((2, 0), 0, "looking right"), ((0, 0), 30, "turned")]
    rows = []
    for look, yaw, view in views:
        images, labels = [], []
        for name, face in BASE_FACE_CANDIDATES.items():
            BASE_FACE_ROWS = compose_face(face, look)
            img = textures["base"][0].copy()
            px = img.load()
            for r, row in enumerate(paint_face(skull, "front")):
                for col, colour in enumerate(row):
                    px[ux + col, uy + r] = tuple(colour) + (255,)
            img.save(tmp)
            if yaw:
                images.append(geo_preview.render(GEO_OUT, tmp, yaw, pose=shown("base"), px_per_block=300,
                                                 size=(300, 330), focus_y=1.95))
            else:
                images.append(geo_preview.render(GEO_OUT, tmp, 0, pose=shown("base"), px_per_block=420,
                                                 size=(300, 260), focus_y=1.8))
            labels.append(f"{name}, {view}")
        rows.append(geo_preview.contact_sheet(images, labels))
    BASE_FACE_ROWS = kept
    os.remove(tmp)
    stack(rows).save(os.path.join(PREVIEW_DIR, "face_candidates.png"))
    print("wrote", os.path.relpath(os.path.join(PREVIEW_DIR, "face_candidates.png"), ROOT))


if __name__ == "__main__":
    main()
