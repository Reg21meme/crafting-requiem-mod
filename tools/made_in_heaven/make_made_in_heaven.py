"""Made in Heaven: GeckoLib model, texture, (still) animations and preview renders.

Run from the repo root:  python tools/made_in_heaven/make_made_in_heaven.py

Design (from the anime's reference art)
  * The front half of a white horse (head, neck, chest and only its two front legs; the body ends in a rounded
    rump, no hind legs) with a muscular humanoid torso rising from its back, holding the red reins.
  * The horse: tall pointed ears, a gold gear-framed clock on its forehead, gold side plates (blinkers) with clock
    dials, a gold knob on top, red eyes, a red bridle, a dark breast collar and girth band, gold hooves (one front
    leg lifted and bent back, showing its gold shoe), teal marks on its shoulders and a blue clock dial on each hip.
  * The horse's body ends where the rider's back does (the user's ask: its butt, where the gold tube joins it, in
    line with the rider's back, a clean bevelled end with no steps), and the clocks sit on its hips, at that end.
  * The rider: a dark capsule helmet wrapped in crossed green cords, a gold gear dial over the eyes, gold ear discs,
    lips; small clock dials on its shoulders and forearms, gold fingertips; a fan of feathers round its neck and
    shoulders (mint at the base, white, then pink to magenta tips); a segmented gold tube arcing from its upper back
    up, back and down into the horse's butt, joining the rider's back to the horse's.
  * Blocky like a Minecraft mob. The rider is player sized (8x8x8 head, 8x12x4 torso, 4-wide arms) and the horse's
    back is at about half the player's height (the user's note); the renderer uses the player's 0.9375 scale.
  * Its pose is built into the model (bone rotations in the geo): no animation moves anything yet (the user asked
    for the model alone), so every animation in the file holds still.
  * Texture: 2 texels per model pixel, 4 on the faces with dials, per-face UVs, painted by 3D position (like King
    Crimson's script), mirror-symmetric. Round dials and feather tips are cut out with see-through texels.

Coordinates are Bedrock/Blockbench pixels: feet at y=0, the front faces -Z (north), the character's right side is
-X. Everything is built round the rider's torso at z=0, then moved back Z_SHIFT so the horse's head doesn't poke
through its owner (the Stand floats behind their right shoulder).
"""
import json
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image
from scipy.spatial.transform import Rotation

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

NAME = "made_in_heaven"
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
GEO_OUT = os.path.join(ASSETS, "geo", "entity", NAME + ".geo.json")
TEX_OUT = os.path.join(ASSETS, "textures", "entity", NAME + ".png")
GLOW_OUT = os.path.join(ASSETS, "textures", "entity", NAME + "_glowmask.png")  # StandGlowLayer: S-tier Stands glow
ANIM_OUT = os.path.join(ASSETS, "animations", "entity", NAME + ".animation.json")
PREVIEW_DIR = os.path.join(ROOT, "previews", NAME)
DENSITY = 2        # texels per model pixel
HD = 4             # faces with a clock dial or the rider's face
HEAD_PIVOT = (0.0, 21.0, -12.25)  # the horse's poll, where its head meets the neck
HEAD_TILT = 50     # degrees the horse's head is tipped nose-down from level
TEX_W, TEX_H = 512, 512
Z_SHIFT = 10       # px the whole model sits back from the Stand's origin
BUTT_Z = 2.5       # the back of the horse's body: in line with the rider's back (z=2), plus its bevel
ROOT_PIVOT = (0.0, 6.0, 2.0)  # what the whole Stand tilts round in its moves: low on the hindquarters
TUBE_END_Z = BUTT_Z + 0.3

# ------------------------------------------------------------------ palette
BODY_LIGHT = (242, 248, 255)
BODY = (218, 230, 248)
BODY_SHADE = (184, 200, 234)
BODY_DEEP = (144, 162, 212)
BODY_LINE = (100, 116, 178)
GOLD_LIGHT = (255, 232, 130)
GOLD = (236, 186, 58)
GOLD_SHADE = (196, 138, 34)
GOLD_DARK = (132, 86, 22)
RED_LIGHT = (222, 78, 100)
RED = (180, 38, 66)
RED_DARK = (120, 20, 46)
DIAL_FACE = (236, 248, 252)
DIAL_FACE_SHADE = (196, 226, 238)
DIAL_TICK = (40, 92, 140)
DIAL_BLUE = (74, 158, 210)
DIAL_BLUE_DARK = (34, 92, 150)
TEAL = (64, 184, 190)
TEAL_DARK = (30, 120, 134)
HELMET_LIGHT = (96, 104, 122)
HELMET = (56, 62, 76)
HELMET_DARK = (32, 36, 48)
CORD_LIGHT = (168, 226, 140)
CORD = (112, 190, 104)
CORD_DARK = (58, 124, 70)
FEATHER_BASE = (196, 238, 226)
FEATHER_WHITE = (246, 244, 252)
FEATHER_PINK = (242, 156, 226)
FEATHER_TIP = (200, 74, 190)
FEATHER_SHAFT = (214, 206, 230)
EYE_RED = (236, 56, 52)
EYE_RED_LIGHT = (255, 150, 128)
EYE_RED_DARK = (150, 20, 30)
EAR_INNER = (92, 104, 156)
NOSTRIL = (96, 108, 160)
LIPS = (176, 184, 226)
LIPS_DARK = (118, 128, 186)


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


# ------------------------------------------------------------------ the glow map
# An S-tier Stand glows (StandGlowLayer draws the glow map over it full-bright): every clock dial, the red eyes, the
# feathers' pink-magenta tips and the gold tube glow fully (the user's picks); the blue-white skin glows faintly.
SKIN_GLOW = 0.3


class Lit(tuple):
    """A texel colour that glows this much (0..1) in the glow map."""

    def __new__(cls, colour, glow):
        texel = super().__new__(cls, colour)
        texel.glow = glow
        return texel


def lit(colour, glow=1.0):
    return None if colour is None else Lit(colour, glow)


def skin_like(colour):
    """The blue-white skin and its shading (blue the strongest, not too dark): glows faintly."""
    r, g, b = colour[:3]
    return b >= 200 and r >= 130 and b >= g >= r - 10


def glow_of(colour):
    if isinstance(colour, Lit):
        return colour.glow
    return SKIN_GLOW if skin_like(colour) else 0.0


# ------------------------------------------------------------------ geometry helpers
def cube(painter, origin, size, hd=None, inflate=0.0):
    """A cube in Bedrock pixels, painted by painter(face, x, y, z, cube) -> colour or None (see-through).
    hd maps a face to a finer texel density."""
    return {"painter": painter, "origin": list(origin), "size": list(size), "hd": hd or {}, "inflate": inflate}


def mirror_x(c):
    """The left-side twin of a right-side cube (same painter: painters use |x|)."""
    (ox, oy, oz), (sx, sy, sz) = c["origin"], c["size"]
    hd = {SWAP_SIDE.get(f, f): d for f, d in c["hd"].items()}
    return cube(c["painter"], [-(ox + sx), oy, oz], [sx, sy, sz], hd, c["inflate"])


def both(c):
    return [c, mirror_x(c)]


FACES = ("front", "right", "left", "back", "top", "bottom")
FACE_JSON = {"front": "north", "right": "east", "left": "west", "back": "south", "top": "up", "bottom": "down"}
SWAP_SIDE = {"right": "left", "left": "right"}


def face_size(c, face):
    sx, sy, sz = c["size"]
    return {"front": (sx, sy), "back": (sx, sy), "right": (sz, sy), "left": (sz, sy),
            "top": (sx, sz), "bottom": (sx, sz)}[face]


def surface_point(c, face, s, t):
    """Bedrock-space point for face-local (s, t) px, using GeckoLib's per-face UV orientation (as in King
    Crimson's script: front: left column = the character's right (x min); top: top row = back; bottom: top row =
    front)."""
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


def face_centre(c, face):
    """The middle of a face, and its (horizontal, vertical) half sizes in its own plane."""
    x0, x1, y0, y1, z0, z1 = box(c)
    return ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


# ------------------------------------------------------------------ rotated bones
def solve_rotation(direction, normal):
    """The bone rotation (degrees, as written in the geo) that turns the bone's local +Z toward `direction` and
    its local +Y toward `normal` (both Bedrock space). GeckoLib flips X and applies (-rx, -ry, +rz) as Z*Y*X
    (geo_preview), so in its space R = Rz(rz) Ry(-ry) Rx(-rx) maps e_z to F*direction and e_y to F*normal."""
    d = unit(direction)
    n = np.asarray(normal, float)
    n = unit(n - np.dot(n, d) * d)
    flip = np.array([-1.0, 1.0, 1.0])
    z_axis, y_axis = d * flip, n * flip
    x_axis = np.cross(y_axis, z_axis)
    a, b, c = Rotation.from_matrix(np.column_stack([x_axis, y_axis, z_axis])).as_euler("ZYX", degrees=True)
    return [round(-c, 4), round(-b, 4), round(a, 4)]


def world_point(bones, name, local):
    """Where a point given in a bone's own (unrotated) Bedrock coordinates ends up, in Bedrock space."""
    m = geo_preview._bone_matrices(bones, {})[name]
    v = m @ np.array([-local[0] / 16.0, local[1] / 16.0, local[2] / 16.0, 1.0])
    return np.array([-v[0] * 16.0, v[1] * 16.0, v[2] * 16.0])


def segment(name, start, end, width, thickness, painter, normal=(0, 1, 0), overlap=0.0, hd=None, parent="root"):
    """A bone holding one straight piece from `start` to `end` (Bedrock px): its cube runs along the bone's local
    +Z, `width` across (local X) and `thickness` deep (local Y, turned toward `normal`). `parent` must not be rotated
    at rest (its rest pose is the root's): pivots are absolute, so it is only who it moves with."""
    start, end = np.asarray(start, float), np.asarray(end, float)
    length = float(np.linalg.norm(end - start)) + overlap
    rotation = solve_rotation(end - start, normal)
    px, py, pz = (round(v, 4) for v in start)
    c = cube(painter, [px - width / 2, py - thickness / 2, pz - overlap / 2], [width, thickness, length], hd)
    c["segment"] = {"length": length, "width": width, "start_z": pz - overlap / 2}
    return {"name": name, "parent": parent, "pivot": [px, py, pz], "rotation": rotation, "cubes": [c]}


# ------------------------------------------------------------------ painters: shared
def body_tone(y, key, face):
    """The blue-white body, shaded by height over the whole model (so the rider and the horse match where they
    meet): the legs and belly are shadier, everything above the horse's back full colour; tops catch the light."""
    colour = mix(BODY_SHADE, BODY, smooth((y - 2.0) / 14.0))
    if face == "top":
        colour = mix(colour, BODY_LIGHT, 0.5)
    elif face == "bottom":
        colour = mix(colour, BODY_DEEP, 0.45)
    return jitter(colour, key)


def muscle_tone(face, y, y0, y1, key, light=0.4, dark=0.45):
    """A raised muscle: its upper part catches the light, its lower edge is in shadow."""
    colour = body_tone(y, key, face)
    if face in ("front", "back", "right", "left"):
        t = (y - y0) / max(0.1, y1 - y0)
        if t > 0.45:
            colour = mix(colour, BODY_LIGHT, light * smooth((t - 0.45) / 0.55))
        else:
            colour = mix(colour, BODY_SHADE, dark * smooth((0.45 - t) / 0.45))
    return colour


def gold_tone(face, key, t=0.5):
    colour = mix(GOLD_SHADE, GOLD_LIGHT, t)
    if face == "top":
        colour = mix(colour, GOLD_LIGHT, 0.5)
    elif face == "bottom":
        colour = GOLD_DARK
    return jitter(colour, key, 4)


def k(name, face, x, y, z):
    return (name, face, round(x * 4), round(y * 4), round(z * 4))


def dial_colour(u, v, r_out, style, key):
    """A clock dial (glowing, see Lit), as _dial_colour paints it."""
    return lit(_dial_colour(u, v, r_out, style, key))


def _dial_colour(u, v, r_out, style, key):
    """A clock dial centred at (0, 0) of radius r_out, at face-local (u, v) px (v up). None outside it.
    style: "gear" (a gold cog round a pale face), "ring" (a gold rim and a blue ring), "small" (a tiny dial)."""
    r = math.hypot(u, v)
    angle = math.atan2(v, u)
    if style == "gear":
        tooth = r_out * (0.86 if math.cos(10 * angle) < 0 else 1.0)
        if r > tooth:
            return None
        if r > r_out * 0.66:
            return jitter(GOLD_LIGHT if v > 0.35 * r_out else GOLD if v > -0.4 * r_out else GOLD_SHADE, key, 4)
        if r > r_out * 0.58:
            return GOLD_DARK
    elif style == "ring":
        if r > r_out:
            return None
        if r > r_out * 0.88:
            return jitter(GOLD if v > 0 else GOLD_SHADE, key, 4)
        if r > r_out * 0.66:
            return jitter(DIAL_BLUE if v > -0.2 * r_out else DIAL_BLUE_DARK, key, 4)
    else:  # small
        if r > r_out:
            return None
        if r > r_out * 0.72:
            return jitter(GOLD, key, 4)
        return DIAL_BLUE if r > r_out * 0.35 else DIAL_FACE
    inner = r_out * (0.58 if style == "gear" else 0.66)
    # the face: twelve ticks, a spiral like the anime's, a gold hand pointing up, a gold hub
    if r < inner * 0.16:
        return GOLD
    hand = abs(u) < max(0.18, inner * 0.07) and 0 < v < inner * 0.72
    if hand:
        return GOLD_SHADE
    for tick in range(12):
        ta = tick * math.pi / 6
        tu, tv = math.cos(ta) * inner * 0.82, math.sin(ta) * inner * 0.82
        if math.hypot(u - tu, v - tv) < max(0.22, inner * 0.09):
            return DIAL_TICK
    spiral = (r / inner * 3.0 - angle / (2 * math.pi)) % 1.0
    if style == "gear" and r < inner * 0.6 and spiral < 0.16:
        return DIAL_BLUE
    return jitter(mix(DIAL_FACE_SHADE, DIAL_FACE, 0.5 + 0.5 * v / inner), key, 2)


def plate_dial(c, face, x, y, z, style, out_face):
    """Paints a dial on a plate cube's `out_face`; its other faces (the plate's thin edges) are see-through, so the
    dial is round."""
    if face != out_face:
        return None
    cx, cy, cz = face_centre(c, face)
    x0, x1, y0, y1, z0, z1 = box(c)
    if face in ("front", "back"):
        u, v, r_out = (cx - x if face == "front" else x - cx), y - cy, min(x1 - x0, y1 - y0) / 2
        u = -u
    elif face in ("right", "left"):
        u, v, r_out = z - cz, y - cy, min(z1 - z0, y1 - y0) / 2
    else:
        u, v, r_out = x - cx, cz - z, min(x1 - x0, z1 - z0) / 2
    return dial_colour(u, v, r_out, style, k(style, face, x, y, z))


# ------------------------------------------------------------------ painters: the horse
HARNESS_W = 0.45  # half the width of the red straps
RING = (-6.3, 12.3)  # (z, y) of the gold ring on each side, where the breast collar meets the strap to the withers


def strap_z(y):
    """Where the strap from the ring up to the withers crosses height y (it leans back as it rises)."""
    return RING[0] + (y - RING[1]) * 0.4


def harness_colour(face, x, y, z, key):
    """The red breast collar (like the reins): a U round the front of the chest, along each side to a gold ring,
    then a strap up and over the withers in front of the rider. None off the harness."""
    if face in ("right", "left") and abs(x) > 4.4:
        r = math.hypot(z - RING[0], y - RING[1])
        if r < 0.62:
            return GOLD_DARK if r < 0.3 else jitter(GOLD_LIGHT if y > RING[1] else GOLD, key, 4)
    on = None
    if face == "front" and z < -9.2:
        on = abs(y - (10.6 + 0.08 * x * x))
    elif face in ("right", "left") and z < RING[0]:
        on = abs(y - RING[1])
    elif face in ("right", "left", "top") and y > RING[1] - 0.1 and z > RING[0] - 0.6:
        on = abs(z - strap_z(y)) / 1.08  # measured across the leaning strap
    if on is None or on > HARNESS_W:
        return None
    return RED_DARK if on > HARNESS_W - 0.14 else jitter(RED_LIGHT if face == "top" else RED, key, 4)


def paint_horse(face, x, y, z, c):
    key = k("horse", face, x, y, z)
    strap = harness_colour(face, x, y, z, key)
    if strap:
        return strap
    colour = body_tone(y, key, face)
    if face in ("right", "left"):
        if 14.0 < y < 15.6 and z > -5.2:
            colour = mix(colour, BODY_LIGHT, 0.3)       # the round barrel catches the light along its top
        if y < 9.4:
            colour = mix(colour, BODY_SHADE, 0.35)      # and curves away underneath
        # muscle lines: the back of the shoulder, the belly, the haunch round the hip clock
        if 8.6 < y < 14.6 and abs(z - (-4.3 - 0.1 * (y - 11.4) ** 2)) < 0.2:
            return mix(colour, BODY_LINE, 0.35)
        if -4.6 < z < 1.6 and abs(y - (9.1 + 0.03 * (z + 1.5) ** 2)) < 0.16:
            return mix(colour, BODY_LINE, 0.25)
        if -3.3 < z and abs(math.hypot(z + 0.45, y - 12.05) - 3.15) < 0.2 and y < 11.0:
            return mix(colour, BODY_LINE, 0.35)
    if face == "front" and z < -9.6:
        if abs(x) < 0.3:
            return mix(colour, BODY_LINE, 0.4)          # between the chest muscles
        colour = muscle_tone(face, y, 8.25, 14.75, key, 0.3, 0.35)
    return colour


def paint_shoulder(face, x, y, z, c):
    """The horse's shoulder muscle, standing out on each side of the chest."""
    key = k("shoulder", face, x, y, z)
    strap = harness_colour(face, x, y, z, key)
    if strap:
        return strap
    colour = muscle_tone(face, y, 9.0, 15.0, key, 0.35, 0.4)
    if face in ("right", "left") and abs(math.hypot(z + 7.2, y - 9.0) - 3.6) < 0.2 and y > 9.4:
        return mix(colour, BODY_LINE, 0.3)              # the shoulder's rounded front
    return colour


def paint_neck(face, x, y, z, c):
    key = k("neck", face, x, y, z)
    colour = body_tone(y, key, face)
    if face in ("right", "left") and abs((y - 15) - 0.8 * (z + 8.0)) < 0.2:
        colour = mix(colour, BODY_LINE, 0.3)  # the neck muscle
    return colour


def paint_leg(face, x, y, z, c):
    key = k("leg", face, x, y, z)
    colour = body_tone(y, key, face)
    x0, x1, y0, y1, z0, z1 = box(c)
    if face in ("right", "left") and abs(z - (z0 + z1) / 2) < 0.15 and y > 5:
        colour = mix(colour, BODY_LINE, 0.3)  # the tendon line
    return colour


def paint_knee(face, x, y, z, c):
    key = k("knee", face, x, y, z)
    x0, x1, y0, y1, z0, z1 = box(c)
    if face == "front" and abs(x - (x0 + x1) / 2) < 0.75 and abs(y - (y0 + y1) / 2) < 0.45:
        return mix(body_tone(y, key, face), BODY_DEEP, 0.55)  # the knee's soft shadow
    return body_tone(y, key, face)


def paint_hoof(face, x, y, z, c):
    """A gold hoof; its sole is a gold horseshoe round a dark frog."""
    key = k("hoof", face, x, y, z)
    x0, x1, y0, y1, z0, z1 = box(c)
    if face == "bottom":
        u, v = (x - (x0 + x1) / 2) / ((x1 - x0) / 2), (z - (z0 + z1) / 2) / ((z1 - z0) / 2)
        r = math.hypot(u, v)
        if r > 0.92:
            return GOLD_SHADE
        if r > 0.5 and not (v > 0.45 and abs(u) < 0.45):  # the shoe is open at the heel (back)
            nail = abs(r - 0.71) < 0.08 and abs(math.atan2(v, u) % (math.pi / 3) - math.pi / 6) < 0.18
            return GOLD_DARK if nail else jitter(GOLD_LIGHT, key, 4)
        return jitter(BODY_DEEP if r < 0.5 else GOLD_DARK, key)
    if face == "top":
        return gold_tone(face, key)
    t = (y - y0) / max(0.1, y1 - y0)
    if t > 0.82:
        return GOLD_LIGHT  # the rim at the top of the hoof
    return gold_tone(face, key, 0.2 + 0.6 * t)


def paint_head(face, x, y, z, c):
    """The horse's head, in its own (level, nose toward -Z) frame: red eyes, the red bridle, nostrils, mouth, the
    round jowl. The bone tilts it nose-down."""
    key = k("head", face, x, y, z)
    ax = abs(x)
    colour = body_tone(y, key, face)
    sides = face in ("right", "left")
    # red eyes on the sides of the skull, in front of the gold blinkers
    if sides and -16.65 < z < -15.8 and 19.55 < y < 20.75:
        if 20.0 < y < 20.45 and z < -16.0:
            return lit(EYE_RED_LIGHT)
        return lit(EYE_RED if y > 19.8 else EYE_RED_DARK)
    # the bridle: noseband round the face, crownpiece behind the ears, cheek straps between them (red, dark edges)
    noseband = face not in ("front", "back") and -18.05 < z < -17.45 and z > -19.0
    crown = face != "bottom" and -13.35 < z < -12.75 and (face == "top" or y > 19.0)
    cheek_t = (z + 17.25) / (-13.05 + 17.25)
    cheek = sides and 0 < cheek_t < 1 and abs(y - (17.6 + cheek_t * 3.9)) < 0.3
    if noseband or crown or cheek:
        edge = (noseband and abs(z + 17.75) > 0.18) or (crown and abs(z + 13.05) > 0.18)
        return RED_DARK if edge else jitter(RED_LIGHT if face == "top" else RED, key, 4)
    # nostrils on the end of the nose, the mouth along its sides
    if face == "front" and z < -20.15 and 18.2 < y < 19.3 and 0.4 < ax < 1.35:
        return NOSTRIL
    if sides and abs(y - 17.0) < 0.13 and z < -17.3:
        return BODY_LINE
    if face == "top" and ax < 0.15 and z < -16.9:
        return mix(colour, BODY_SHADE, 0.6)            # the bridge of the nose
    if sides and abs(math.hypot(z + 14.1, y - 17.8) - 1.5) < 0.2:
        return mix(colour, BODY_LINE, 0.35)            # the jowl's round edge
    if face == "bottom":
        return mix(colour, BODY_DEEP, 0.3)
    return colour


def paint_ear(face, x, y, z, c):
    key = k("ear", face, x, y, z)
    x0, x1, y0, y1, z0, z1 = box(c)
    if face == "front" and abs(x - (x0 + x1) / 2) < (x1 - x0) * 0.28 and y0 + 0.3 < y < y1 - 0.2:
        return jitter(EAR_INNER, key)
    return body_tone(y, key, face)


def paint_gold(face, x, y, z, c):
    x0, x1, y0, y1, z0, z1 = box(c)
    t = (y - y0) / max(0.1, y1 - y0)
    return gold_tone(face, k("gold", face, x, y, z), 0.25 + 0.6 * t)


def paint_bit(face, x, y, z, c):
    return paint_gold(face, x, y, z, c)


def paint_forehead_dial(face, x, y, z, c):
    return plate_dial(c, face, x, y, z, "gear", "top")  # on top of the level head: its forehead once tilted


def paint_blinker(face, x, y, z, c):
    """A gold side plate with a clock dial on its outer face."""
    out = "right" if x < 0 else "left"
    if face == out:
        x0, x1, y0, y1, z0, z1 = box(c)
        u, v = z - (z0 + z1) / 2, y - (y0 + y1) / 2
        if abs(u) > (z1 - z0) / 2 - 0.3 or abs(v) > (y1 - y0) / 2 - 0.3:
            return GOLD_SHADE  # the plate's raised border
        dial = dial_colour(u, v, min(z1 - z0, y1 - y0) / 2 - 0.45, "ring", k("blinker", face, x, y, z))
        return dial if dial is not None else gold_tone(face, k("blinker", face, x, y, z), 0.7)
    return paint_gold(face, x, y, z, c)


def paint_rump_dial(face, x, y, z, c):
    return plate_dial(c, face, x, y, z, "ring", "right" if x < 0 else "left")


# ------------------------------------------------------------------ painters: the rider
def paint_torso(face, x, y, z, c):
    """The torso under its muscles (pecs, abs, lats and shoulder blades are their own blocks): the shadows between
    them, the obliques and serratus, the spine."""
    key = k("torso", face, x, y, z)
    ax = abs(x)
    colour = body_tone(y, key, face)
    line = None
    if face == "front":
        if ax < 3.95 and 20.9 < y < 25.6:
            line = 0.55 if ax < 0.2 or y < 21.15 else None  # between and under the pecs
        elif ax < 2.15 and 17.0 < y < 21.0:
            line = 0.5                                   # between the abs
        elif ax > 2.15 and y < 21.0:
            if abs(ax - (2.3 + (y - 15.0) * 0.1)) < 0.15:
                line = 0.4                               # the edge of the abs
            elif ax > 2.9 and y > 18.4 and (y - 18.4 + (ax - 2.9) * 0.6) % 0.85 < 0.17:
                line = 0.3                               # the serratus under the arms
            elif ax > 3.4:
                colour = mix(colour, BODY_SHADE, 0.25)   # the obliques turn away
        elif 25.6 < y and 0.6 < ax < 3.6 and abs(y - (25.95 + (ax - 0.6) * 0.12)) < 0.13:
            line = 0.3                                   # collarbones
    elif face == "back":
        if ax < 0.17 and 15.5 < y < 26:
            line = 0.5                                   # the spine
        elif abs(ax - 0.9) < 0.15 and 15.5 < y < 20.5:
            line = 0.3                                   # the lower back
    elif face in ("right", "left") and 15.5 < y < 19.5 and abs(z - 0.6 * (y - 18)) < 0.15:
        line = 0.3
    return mix(colour, BODY_LINE, line) if line else colour


def paint_pec(face, x, y, z, c):
    """A chest muscle: lit across the top, in shadow along its lower edge and outer corner."""
    key = k("pec", face, x, y, z)
    colour = muscle_tone(face, y, 21.1, 25.5, key, 0.45, 0.55)
    if face == "front" and abs(x) > 2.9 and y < 22.6:
        colour = mix(colour, BODY_SHADE, 0.35)
    if face == "bottom":
        return mix(colour, BODY_LINE, 0.35)
    return colour


def paint_ab(face, x, y, z, c):
    x0, x1, y0, y1, z0, z1 = box(c)
    colour = muscle_tone(face, y, y0, y1, k("ab", face, x, y, z), 0.45, 0.4)
    return mix(colour, BODY_LINE, 0.3) if face == "bottom" else colour


def paint_lat(face, x, y, z, c):
    """The lats, widening the upper back (a V from the waist up)."""
    key = k("lat", face, x, y, z)
    colour = muscle_tone(face, y, 19.5, 25.25, key, 0.3, 0.45)
    if face in ("right", "left") and abs(z - (0.2 + (y - 22.0) * 0.35)) < 0.15:
        colour = mix(colour, BODY_LINE, 0.3)
    return colour


def paint_blade(face, x, y, z, c):
    """A shoulder blade's muscles on the back."""
    x0, x1, y0, y1, z0, z1 = box(c)
    return muscle_tone(face, y, y0, y1, k("blade", face, x, y, z), 0.35, 0.45)


def paint_biceps(face, x, y, z, c):
    """The biceps (front) and triceps (back) on the upper arm, in the arm's own frame."""
    x0, x1, y0, y1, z0, z1 = box(c)
    key = k("biceps", face, x, y, z)
    colour = muscle_tone(face, y, y0, y1, key, 0.45, 0.4)
    if face in ("front", "back") and abs(x - (x0 + x1) / 2) > (x1 - x0) * 0.36:
        colour = mix(colour, BODY_SHADE, 0.3)
    return colour


def paint_arm(face, x, y, z, c):
    """Arms: muscle lines; a small clock dial on the outside of each forearm."""
    key = k("arm", face, x, y, z)
    ax = abs(x)
    colour = body_tone(y, key, face)
    outer = face == ("right" if x < 0 else "left")
    if outer:
        if math.hypot(z, y - 19.0) < 1.0:
            return dial_colour(z, y - 19.0, 1.0, "small", key)
    if face == "front" and abs(ax - 6.0) < 0.15 and 17.5 < y < 26:
        return mix(colour, BODY_LINE, 0.3)
    if face in ("right", "left") and abs(y - 21.0) < 0.15:
        return mix(colour, BODY_SHADE, 0.7)  # the elbow
    return colour


def paint_deltoid(face, x, y, z, c):
    """The shoulder cap: a small clock dial on its outside, a teal mark on top (both in the anime)."""
    key = k("deltoid", face, x, y, z)
    colour = body_tone(y, key, face)
    if face == ("right" if x < 0 else "left") and math.hypot(z, y - 25.5) < 1.25:
        return dial_colour(z, y - 25.5, 1.25, "small", key)
    if face == "top":
        x0, x1 = box(c)[0], box(c)[1]
        r = math.hypot(z, abs(x) - abs((x0 + x1) / 2))
        if r < 0.8:
            return TEAL if r < 0.55 else TEAL_DARK
    return colour


def paint_hand(face, x, y, z, c):
    """A fist: lighter, knuckle lines, gold fingertips on its front."""
    key = k("hand", face, x, y, z)
    x0, x1, y0, y1, z0, z1 = box(c)
    colour = mix(body_tone(y, key, face), BODY_LIGHT, 0.3)
    if face == "front":
        rel = (x - x0) / (x1 - x0)
        finger = int(rel * 4)
        fx = x0 + (finger + 0.5) * (x1 - x0) / 4
        if abs(y - (y0 + 0.7)) < 0.4 and abs(x - fx) < 0.32:
            return GOLD_LIGHT if y > y0 + 0.75 else GOLD
        if abs(((rel * 4) % 1.0) - 0.0) < 0.08 and y < y1 - 0.8:
            return mix(colour, BODY_LINE, 0.35)
        if abs(y - (y1 - 0.8)) < 0.12:
            return mix(colour, BODY_LINE, 0.35)
    return colour


def helmet(face, x, y, z, key):
    """The dark capsule helmet, wrapped in crossed green cords."""
    a = (y * 0.9 + (z if face in ("right", "left") else x if face in ("front", "back") else z) * 0.75) % 2.6
    b = (y * 0.9 - (z if face in ("right", "left") else x if face in ("front", "back") else z) * 0.75) % 2.6
    if face == "top":
        a, b = (x * 0.75 + z * 0.75) % 2.6, (x * 0.75 - z * 0.75) % 2.6
    if a < 0.36 or b < 0.36:
        return jitter(CORD_LIGHT if min(a, b) < 0.14 else CORD if min(a, b) < 0.26 else CORD_DARK, key, 3)
    shine = face in ("front", "top") or (face in ("right", "left") and z < -1)
    return jitter(HELMET_LIGHT if face == "top" and abs(x + 1.2) < 0.6 else HELMET if shine else HELMET_DARK, key, 3)


HELMET_EDGE = 32.4  # the top of the gold ear discs: the helmet comes down to them and stops


def helmet_edge(face, z):
    """How low the helmet comes, by face: at the sides down to the ear discs (rising toward the front, over the
    temples), at the back the same, at the front just above the gold dial."""
    if face == "front":
        return 34.3
    if face in ("right", "left"):
        return HELMET_EDGE + max(0.0, -1.6 - z) * 0.75
    return HELMET_EDGE


def paint_skull(face, x, y, z, c):
    """The rider's head: the helmet (dark, crossed green cords) over the top; below it the bare blue-white head,
    the face with lips (the gold dial on its own plate covers the eyes)."""
    key = k("skull", face, x, y, z)
    ax = abs(x)
    if face == "top":
        return helmet(face, x, y, z, key)
    if face == "bottom":
        return jitter(BODY_SHADE, key)
    edge = helmet_edge(face, z)
    if y > edge + 0.3:
        return helmet(face, x, y, z, key)
    if y > edge:
        return jitter(CORD_DARK, key, 3)               # the helmet's rim
    bare = mix(BODY_SHADE, BODY_LIGHT, smooth((y - 27) / 6))
    if face == "front":
        if 28.15 < y < 29.05 and ax < 1.15 - 0.4 * max(0, abs(y - 28.6) - 0.1):
            return LIPS_DARK if abs(y - 28.6) < 0.1 else LIPS
        if ax > 2.9:
            bare = mix(bare, BODY_SHADE, 0.4)          # the cheeks turn away
        if abs(y - 27.6) < 0.25 and ax < 1.6:
            bare = mix(bare, BODY_SHADE, 0.45)         # the chin's shadow
    elif face in ("right", "left"):
        if abs(z - (-3.0 + (y - 27.0) * 0.25)) < 0.15 and y < 30.5:
            bare = mix(bare, BODY_LINE, 0.3)           # the jaw line
    else:
        bare = mix(bare, BODY_SHADE, 0.25)
    return jitter(bare, key)


def paint_dome(face, x, y, z, c):
    if face == "bottom":
        return None
    return helmet(face, x, y, z, k("dome", face, x, y, z))


def paint_face_dial(face, x, y, z, c):
    return plate_dial(c, face, x, y, z, "gear", "front")


def paint_ear_disc(face, x, y, z, c):
    out = "right" if x < 0 else "left"
    if face == out:
        x0, x1, y0, y1, z0, z1 = box(c)
        u, v = z - (z0 + z1) / 2, y - (y0 + y1) / 2
        r = math.hypot(u, v)
        if r > 1.5:
            return GOLD_SHADE
        return GOLD_DARK if abs(r - 0.9) < 0.15 else jitter(GOLD_LIGHT if v > 0 else GOLD, k("disc", face, x, y, z), 4)
    return paint_gold(face, x, y, z, c)


# ------------------------------------------------------------------ painters: feathers, tube, reins
def paint_feather(face, x, y, z, c):
    """A feather (_paint_feather). It glows faintly like the skin, rising to full glow over its pink-magenta tip."""
    colour = _paint_feather(face, x, y, z, c)
    if colour is None:
        return None
    seg = c["segment"]
    t = (z - seg["start_z"]) / seg["length"]
    return lit(colour, SKIN_GLOW + (1.0 - SKIN_GLOW) * smooth((t - 0.5) / 0.3))


def _paint_feather(face, x, y, z, c):
    """One feather: mint at the base, white, then pink to a magenta tip; a shaft down the middle, barbs, a
    rounded tip and ragged edges (see-through). Local +Z runs base to tip, X across, Y through it."""
    seg = c["segment"]
    t = (z - seg["start_z"]) / seg["length"]
    across = (x - (c["origin"][0] + seg["width"] / 2)) / (seg["width"] / 2)
    half = 0.55 + 0.45 * smooth(t / 0.12) if t < 0.12 else 1.0
    if t > 0.72:
        half = math.sqrt(max(0.0, 1 - ((t - 0.72) / 0.28) ** 2))
    key = k("feather", face, x, y, z)
    if face in ("front", "back"):   # the base and the tip ends
        return None if face == "back" else jitter(FEATHER_BASE, key)
    if face in ("right", "left"):   # the thin edges
        return None if t > 0.72 or zlib.crc32(repr(key).encode()) % 5 == 0 else jitter(mix(FEATHER_BASE, FEATHER_PINK, t), key)
    if abs(across) > half or (abs(across) > half - 0.18 and zlib.crc32(repr(key).encode()) % 3 == 0):
        return None
    if t < 0.32:
        colour = mix(FEATHER_BASE, FEATHER_WHITE, t / 0.32)
    elif t < 0.6:
        colour = mix(FEATHER_WHITE, FEATHER_PINK, (t - 0.32) / 0.28)
    else:
        colour = mix(FEATHER_PINK, FEATHER_TIP, (t - 0.6) / 0.4)
    if abs(across) < 0.16 and t < 0.9:
        return mix(colour, FEATHER_SHAFT, 0.6)
    barb = ((t * seg["length"] * 1.6 - abs(across) * 1.1) % 1.0)
    if barb < 0.28:
        colour = mix(colour, (150, 120, 170), 0.14)
    if face == "bottom":
        colour = mix(colour, (120, 100, 140), 0.12)  # the back of the feather, a little darker
    return jitter(colour, key, 3)


def paint_tube(face, x, y, z, c):
    """The gold tube: ribbed along its length; it glows (the user's ask)."""
    return lit(_paint_tube(face, x, y, z, c))


def _paint_tube(face, x, y, z, c):
    seg = c["segment"]
    along = z - seg["start_z"]
    key = k("tube", face, x, y, z)
    if face in ("front", "back"):
        return gold_tone(face, key, 0.5)
    rib = along % 0.75
    if rib < 0.2:
        return GOLD_DARK
    shade = {"top": 0.95, "right": 0.6, "left": 0.6, "bottom": 0.2}[face]
    return gold_tone("side", key, shade - (0.25 if rib > 0.6 else 0.0))


def paint_rein(face, x, y, z, c):
    key = k("rein", face, x, y, z)
    return jitter(RED_LIGHT if face == "top" else RED if face in ("right", "left") else RED_DARK, key, 4)


def paint_fitting(face, x, y, z, c):
    """A round gold fitting where the tube meets the body; it glows with the tube."""
    return lit(_paint_fitting(face, x, y, z, c))


def _paint_fitting(face, x, y, z, c):
    x0, x1, y0, y1, z0, z1 = box(c)
    sizes = sorted(((x1 - x0), (y1 - y0), (z1 - z0)))
    thin = min(range(3), key=lambda i: (x1 - x0, y1 - y0, z1 - z0)[i])
    flat_faces = {0: ("right", "left"), 1: ("top", "bottom"), 2: ("front", "back")}[thin]
    if face not in flat_faces:
        return paint_gold(face, x, y, z, c)
    cx, cy, cz = (x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2
    u, v = {0: (z - cz, y - cy), 1: (x - cx, z - cz), 2: (x - cx, y - cy)}[thin]
    r = math.hypot(u, v)
    radius = sizes[1] / 2
    if r > radius:
        return None
    key = k("fitting", face, x, y, z)
    if r > radius * 0.8:
        return GOLD_SHADE
    return GOLD_DARK if abs(r - radius * 0.45) < 0.15 else jitter(GOLD_LIGHT if v > 0 else GOLD, key, 4)


# ------------------------------------------------------------------ the model
def leg_cubes(side):
    """A horse's front leg on the right (side=-1) or left (side=1): forearm, knee, cannon, hoof."""
    upper = cube(paint_leg, [0.75, 4.75, -9.25], [3.5, 4.75, 3.5])
    knee = cube(paint_knee, [0.85, 3.6, -9.15], [3.3, 1.35, 3.3])
    cannon = cube(paint_leg, [1.4, 1.5, -8.6], [2.2, 2.4, 2.2])
    fetlock = cube(paint_leg, [1.25, 1.2, -8.75], [2.5, 0.8, 2.5])
    hoof = cube(paint_hoof, [1.1, 0.0, -8.9], [2.8, 1.5, 2.8])
    parts = [upper, knee, cannon, fetlock, hoof]
    return parts if side > 0 else [mirror_x(c) for c in parts]


# the fan of feathers: (layer, z of the base, angles from upright, lengths, how far out the bases sit)
FEATHER_LAYERS = ((2.6, (8, 22, 36, 50, 64, 78), (12.0, 12.5, 12.0, 11.0, 10.0, 8.5), (1.6, 2.3, 3.0, 3.7, 4.4, 5.0)),
                  (3.4, (15, 29, 43, 57, 71), (12.5, 12.5, 11.5, 10.5, 9.0), (1.9, 2.6, 3.3, 4.0, 4.7)))
# every feather bone: (name, layer, index from the upright one out, how many in its layer)
FEATHERS = [(f"feather_{side}{layer}{i}", layer, i, len(angles))
            for layer, (_, angles, _, _) in enumerate(FEATHER_LAYERS) for side in ("r", "l") for i in range(len(angles))]


def build_bones():
    # the root turns round the horse's hindquarters, under the rider's back: rearing lifts the front
    bones = [{"name": "root", "pivot": list(ROOT_PIVOT), "cubes": []}]

    # ---- the horse: chest, barrel, hips (ending at the rider's back: no hind legs), neck; the head is its own bone
    horse = [
        cube(paint_horse, [-4.0, 7.5, -9.0], [8.0, 8.75, 4.0]),       # chest
        *both(cube(paint_horse, [-3.25, 8.25, -10.0], [3.1, 6.5, 1.0])),   # the chest's two muscles
        *both(cube(paint_shoulder, [-4.6, 9.0, -9.5], [0.7, 6.0, 4.5])),  # shoulders
        cube(paint_horse, [-4.5, 8.0, -5.0], [9.0, 8.25, 7.0]),       # barrel and hips: they end at the rider's back
        cube(paint_horse, [-3.5, 7.4, -5.0], [7.0, 0.6, 6.25]),       # belly
        cube(paint_horse, [-3.75, 8.75, 2.0], [7.5, 6.75, BUTT_Z - 2.0]),  # the butt, bevelled round its edge
        cube(paint_horse, [-3.25, 16.25, -6.5], [6.5, 0.75, 4.5]),    # withers: the neck runs on into the rider
        cube(paint_neck, [-2.75, 12.0, -11.0], [5.5, 6.0, 5.0]),      # neck
        cube(paint_neck, [-2.5, 15.0, -13.0], [5.0, 5.25, 4.5]),      # upper neck
        *both(cube(paint_rump_dial, [-4.85, 9.6, -2.9], [0.5, 4.9, 4.9], hd={"right": HD})),   # the hip clocks
    ]
    bones.append({"name": "horse", "parent": "root", "pivot": [0, 0, 0], "cubes": horse})

    # the head, built level (nose toward -Z) round the poll and tilted nose-down like a real horse's; its ears and
    # gold knob are turned back upright
    bones.append({"name": "horse_head", "parent": "horse", "pivot": list(HEAD_PIVOT), "rotation": [HEAD_TILT, 0, 0],
                  "cubes": [
        cube(paint_head, [-2.25, 16.75, -16.75], [4.5, 4.75, 4.75]),  # skull
        cube(paint_head, [-2.5, 16.25, -15.75], [5.0, 3.0, 3.25]),    # the round jowls
        cube(paint_head, [-2.0, 17.0, -19.0], [4.0, 4.25, 2.25]),     # face
        cube(paint_head, [-1.75, 16.75, -20.25], [3.5, 3.75, 1.25]),  # nose
        cube(paint_head, [-1.5, 16.25, -20.0], [3.0, 0.75, 2.5]),     # chin
        cube(paint_forehead_dial, [-1.75, 21.5, -16.5], [3.5, 0.5, 3.5], hd={"top": HD}),
        *both(cube(paint_blinker, [-2.85, 17.4, -15.6], [0.6, 3.8, 3.3], hd={"right": HD})),
        *both(cube(paint_bit, [-2.3, 17.1, -18.75], [0.5, 1.0, 1.0])),
    ]})
    for side, sign in (("right", -1), ("left", 1)):
        ear = [cube(paint_ear, [-2.1, 21.5, -13.35], [1.5, 2.5, 1.2]), cube(paint_ear, [-1.85, 24.0, -13.1], [1.0, 1.5, 0.7])]
        if sign > 0:
            ear = [mirror_x(c) for c in ear]
        bones.append({"name": f"{side}_ear", "parent": "horse_head", "pivot": [1.35 * sign, 21.5, -12.75],
                      "rotation": [-HEAD_TILT - 6, 0, 0], "cubes": ear})
    bones.append({"name": "horse_knob", "parent": "horse_head", "pivot": [0, 21.5, -12.25],
                  "rotation": [-HEAD_TILT, 0, 0], "cubes": [cube(paint_gold, [-0.7, 21.5, -12.95], [1.4, 1.6, 1.4])]})

    # the right front leg is lifted: the forearm swings forward, the cannon folds back (its shoe shows)
    right = leg_cubes(-1)
    bones.append({"name": "right_front_leg", "parent": "horse", "pivot": [-2.5, 9.0, -7.5], "rotation": [-28, 0, 0],
                  "cubes": [right[0]]})
    bones.append({"name": "right_front_shin", "parent": "right_front_leg", "pivot": [-2.5, 4.4, -7.5],
                  "rotation": [95, 0, 0], "cubes": right[1:]})
    # the left front leg stands (its own bones, so the strikes can lift it)
    left = leg_cubes(1)
    bones.append({"name": "left_front_leg", "parent": "horse", "pivot": [2.5, 9.0, -7.5], "rotation": [0, 0, 0],
                  "cubes": [left[0]]})
    bones.append({"name": "left_front_shin", "parent": "left_front_leg", "pivot": [2.5, 4.4, -7.5],
                  "rotation": [0, 0, 0], "cubes": left[1:]})

    # ---- the rider: torso from the horse's back, head, arms holding the reins
    bones.append({"name": "body", "parent": "root", "pivot": [0, 15, 0], "cubes": [
        cube(paint_torso, [-4.0, 15.0, -2.0], [8.0, 12.0, 4.0]),
        *both(cube(paint_pec, [-3.9, 21.1, -2.6], [3.75, 4.4, 0.6])),
        *[a for y0, h in ((17.15, 1.2), (18.55, 1.2), (19.95, 1.0))
          for a in both(cube(paint_ab, [-2.1, y0, -2.35], [1.95, h, 0.35]))],       # a six-pack
        *both(cube(paint_lat, [-4.45, 19.5, -1.6], [0.5, 5.75, 3.4])),
        *both(cube(paint_blade, [-3.6, 21.5, 2.0], [3.3, 3.75, 0.4])),              # shoulder blades
        cube(paint_fitting, [-1.5, 23.0, 2.0], [3.0, 3.0, 0.75]),     # where the gold tube leaves the back (centred)
    ]})
    bones.append({"name": "head", "parent": "body", "pivot": [0, 27, 0], "cubes": [
        cube(paint_skull, [-4.0, 27.0, -4.0], [8.0, 8.0, 8.0], hd={"front": HD}),
        cube(paint_dome, [-3.5, 35.0, -3.5], [7.0, 1.25, 7.0]),
        cube(paint_dome, [-2.5, 36.25, -2.5], [5.0, 0.6, 5.0]),
        cube(paint_face_dial, [-2.3, 29.75, -4.5], [4.6, 4.6, 0.5], hd={"front": HD}),
        *both(cube(paint_ear_disc, [-4.75, 29.4, -1.5], [0.75, 3.0, 3.0], hd={"right": HD})),
    ]})
    for side, sign in (("right", -1), ("left", 1)):
        arm = [cube(paint_arm, [-8.0, 21.0, -2.0], [4.0, 6.0, 4.0]),
               cube(paint_deltoid, [-8.5, 23.75, -2.5], [4.75, 3.5, 5.0]),
               cube(paint_biceps, [-7.4, 21.3, -2.45], [2.8, 3.0, 0.45]),         # biceps
               cube(paint_biceps, [-7.4, 21.5, 2.0], [2.8, 2.8, 0.4])]            # triceps
        forearm = [cube(paint_arm, [-8.0, 17.0, -2.0], [4.0, 4.25, 4.0]),
                   cube(paint_hand, [-7.75, 14.25, -1.75], [3.5, 3.0, 3.5])]
        if sign > 0:
            arm, forearm = [mirror_x(c) for c in arm], [mirror_x(c) for c in forearm]
        bones.append({"name": f"{side}_arm", "parent": "body", "pivot": [5.0 * sign, 25.0, 0],
                      "rotation": [-20, 0, -16 * sign], "cubes": arm})
        bones.append({"name": f"{side}_forearm", "parent": f"{side}_arm", "pivot": [6.0 * sign, 21.0, 0],
                      "rotation": [-50, 0, 10 * sign], "cubes": forearm})

    # ---- the reins: from each bit ring to the fist on that side
    for side, sign in (("right", -1), ("left", 1)):
        bit = world_point(bones, "horse_head", [2.05 * sign, 17.6, -18.25])
        hand = world_point(bones, f"{side}_forearm", [6.0 * sign, 15.6, -1.9])
        bones.append(segment(f"{side}_rein", bit, hand, 0.5, 0.5, paint_rein, overlap=0.6))

    # ---- the feathers: a fan round the neck and shoulders, two layers
    feathers = []
    for layer, (z_base, angles, lengths, bases) in enumerate(FEATHER_LAYERS):
        for side, sign in (("r", -1), ("l", 1)):
            for i, (angle, length, base) in enumerate(zip(angles, lengths, bases)):
                a = math.radians(angle)
                start = np.array([base * sign, 26.6 - 0.25 * i, z_base])
                direction = np.array([math.sin(a) * sign, math.cos(a), 0.32 + 0.1 * layer])
                end = start + unit(direction) * length
                feathers.append(segment(f"feather_{side}{layer}{i}", start, end, 2.4, 0.5, paint_feather,
                                        normal=(0, 0, -1), hd={"top": HD, "bottom": HD}, parent="body"))
    bones.extend(feathers)

    # ---- the gold tube: from the middle of the rider's upper back, arcing up and back, then down and forward into
    # the middle of the butt (centred, the user's ask: it was off to one side). It moves with the rider: its far end is
    # close to where the rider's torso turns, so it stays on the butt's fitting while the rider twists and leans a little.
    points = bezier([(0.0, 24.5, 2.6), (0.0, 30.0, 10.5), (0.0, 12.5, 12.5), (0.0, 12.1, TUBE_END_Z)], 9)
    for i in range(len(points) - 1):
        bones.append(segment(f"tube_{i}", points[i], points[i + 1], 1.5, 1.5, paint_tube,
                             normal=(1, 0, 0), overlap=0.5, parent="body"))
    bones.append({"name": "tube_end", "parent": "root", "pivot": [0, 0, 0], "cubes": [
        cube(paint_fitting, [-1.25, 10.6, BUTT_Z], [2.5, 3.0, 0.6])]})  # flat on the middle of the butt
    return bones


def bezier(control, steps):
    p = [np.asarray(c, float) for c in control]
    out = []
    for s in range(steps + 1):
        t = s / steps
        out.append((1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t ** 2 * p[2] + t ** 3 * p[3])
    return out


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


def build_texture_and_uvs(bones):
    regions = []
    for bone in bones:
        for c in bone["cubes"]:
            c["uv"] = {}
            for face in FACES:
                rows = paint_face(c, face)
                if all(px is None for row in rows for px in row):
                    continue  # fully see-through: leave the face out of the model
                regions.append((c, face, rows))
    regions.sort(key=lambda r: -len(r[2]))  # shelf-pack, tallest first
    img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    glow = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    pixels, glow_pixels = img.load(), glow.load()
    x = y = shelf = 0
    for c, face, rows in regions:
        th, tw = len(rows), len(rows[0])
        if x + tw > TEX_W:
            x, y, shelf = 0, y + shelf, 0
        assert y + th <= TEX_H, "texture is full"
        for r, row in enumerate(rows):
            for col, colour in enumerate(row):
                if colour is not None:
                    pixels[x + col, y + r] = tuple(colour) + (255,)
                    strength = glow_of(colour)
                    if strength > 0:
                        glow_pixels[x + col, y + r] = tuple(colour) + (round(255 * strength),)
        c["uv"][FACE_JSON[face]] = {"uv": [x, y], "uv_size": [tw, th]}
        x += tw
        shelf = max(shelf, th)
    print(f"texture: {len(regions)} faces, {y + shelf} of {TEX_H} rows used")
    return img, glow


def build_geo(bones):
    out_bones = []
    for b in bones:
        px, py, pz = b["pivot"]
        out = {"name": b["name"], "pivot": [px, py, pz + Z_SHIFT]}
        if "parent" in b:
            out["parent"] = b["parent"]
        if b.get("rotation"):
            out["rotation"] = b["rotation"]
        cubes = []
        for c in b["cubes"]:
            ox, oy, oz = c["origin"]
            cj = {"origin": [round(ox, 4), round(oy, 4), round(oz + Z_SHIFT, 4)],
                  "size": [round(v, 4) for v in c["size"]], "uv": c["uv"]}
            if c["inflate"]:
                cj["inflate"] = c["inflate"]
            if c["uv"]:
                cubes.append(cj)
        if cubes:
            out["cubes"] = cubes
        out_bones.append(out)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry." + NAME,
                "texture_width": TEX_W,
                "texture_height": TEX_H,
                "visible_bounds_width": 4,
                "visible_bounds_height": 3.5,
                "visible_bounds_offset": [0, 1.25, 0],
            },
            "bones": out_bones,
        }],
    }


# ------------------------------------------------------------------ animations
# The pose is baked into the geo, so 0 is rest: summon, idle, unsummon and block still hold it (the user asked for the
# model alone). The basic attack, Rapid Strikes (RapidStrikes.java), is a 5-strike combo: strike1..strike4 are 0.2 s
# each (one every 4 ticks) and land 0.1 s in (RapidStrikes.HIT_DELAY_TICKS); strike5, the finisher, rears up and slams
# down 0.25 s in (FINISHER_HIT_DELAY_TICKS), 0.45 s in all (StandEntity.ATTACK_TICKS). Every animation moves the same
# bones and channels (MOVING, plus the reins), so switching between them is clean.
# Rotation signs (as King Crimson's): -x swings an arm or leg forward/up, a forearm -x bends up; +z lifts the right
# arm outward (-z the left); +y turns a bone to the Stand's own right; root -x rears up (round ROOT_PIVOT); root
# position -z is forward.
ANIM_STEP = 0.0125  # the moves are fast: sample them often so the arcs stay round
STRIKE_LENGTH = 0.2
STRIKE_HIT = 0.1
FINISHER_LENGTH = 0.45
FINISHER_HIT = 0.25
MOVING = {
    "root": ("rotation", "position"),
    "horse_head": ("rotation",),
    "right_front_leg": ("rotation",), "right_front_shin": ("rotation",),
    "left_front_leg": ("rotation",), "left_front_shin": ("rotation",),
    "body": ("rotation",),
    "right_arm": ("rotation",), "right_forearm": ("rotation",),
    "left_arm": ("rotation",), "left_forearm": ("rotation",),
    "right_ear": ("rotation",), "left_ear": ("rotation",),
    **{name: ("scale",) for name, _, _, _ in FEATHERS},   # the fan opens out on the summon and folds on the unsummon
}
# the reins run from these points (Bedrock px, before Z_SHIFT, in each bone's own unrotated frame): bit to fist
REIN_BIT = {"right": (-2.05, 17.6, -18.25), "left": (2.05, 17.6, -18.25)}
REIN_HAND = {"right": (-6.0, 15.6, -1.9), "left": (6.0, 15.6, -1.9)}


def rest_pose():
    return {bone: {ch: [1.0, 1.0, 1.0] if ch == "scale" else [0.0, 0.0, 0.0] for ch in channels}
            for bone, channels in MOVING.items()}


def posed(changes, base=None):
    """The rest pose (or `base`) with some bones changed."""
    pose = {b: {c: list(v) for c, v in ch.items()} for b, ch in (base or rest_pose()).items()}
    for bone, channels in changes.items():
        pose[bone].update({c: list(v) for c, v in channels.items()})
    return pose


def blend_pose(a, b, w):
    return {bone: {ch: [x + (y - x) * w for x, y in zip(a[bone][ch], b[bone][ch])] for ch in a[bone]} for bone in a}


def mirrored(pose):
    """The same move to the other side: left and right swap, sideways turns and moves flip."""
    out = {}
    for bone, channels in pose.items():
        other = bone.replace("right_", "@").replace("left_", "right_").replace("@", "left_")
        other = other.replace("feather_r", "@").replace("feather_l", "feather_r").replace("@", "feather_l")
        out[other] = {ch: ([-x, y, z] if ch == "position" else [x, y, z] if ch == "scale" else [x, -y, -z])
                      for ch, (x, y, z) in channels.items()}
    return out


def timeline(keys):
    """A pose function through (time, pose) keys, eased in and out between them."""
    def pose_at(t):
        for (t0, a), (t1, b) in zip(keys, keys[1:]):
            if t <= t1:
                w = (t - t0) / (t1 - t0)
                return blend_pose(a, b, w * w * (3 - 2 * w))
        return keys[-1][1]
    return pose_at


# ---- strike 1: a right jab. It cocks back to its right, then lunges and turns to its left, rolling that way, the
# right fist straight out ahead and the horse's head dipping as its lifted hoof stamps.
JAB_WIND = posed({
    "root": {"rotation": [-3, 8, -3], "position": [0, 0.5, 1.5]},
    "horse_head": {"rotation": [-6, 0, 0]},
    "right_front_leg": {"rotation": [-10, 0, 0]},
    "body": {"rotation": [-4, 16, 0]},
    "right_arm": {"rotation": [12, 10, 4]},
    "right_forearm": {"rotation": [-30, 0, 0]},
})
JAB_HIT = posed({
    "root": {"rotation": [5, -6, 8], "position": [0, 0.6, -4]},
    "horse_head": {"rotation": [12, 0, 0]},
    "right_front_leg": {"rotation": [20, 0, 0]},
    "right_front_shin": {"rotation": [-60, 0, 0]},
    "left_front_leg": {"rotation": [-8, 0, 0]},
    "body": {"rotation": [10, -14, 0]},
    "right_arm": {"rotation": [-70, 12, -16]},
    "right_forearm": {"rotation": [46, 0, 10]},
    "left_arm": {"rotation": [16, 0, 0]},
    "left_forearm": {"rotation": [-10, 0, 0]},
})
JAB_FOLLOW = blend_pose(JAB_HIT, rest_pose(), 0.3)
strike1_pose = timeline([(0.0, rest_pose()), (0.04, JAB_WIND), (STRIKE_HIT, JAB_HIT), (0.14, JAB_FOLLOW),
                         (STRIKE_LENGTH, rest_pose())])

# ---- strike 2: the same jab with the left fist, turning and rolling the other way.
strike2_pose = timeline([(0.0, rest_pose()), (0.04, mirrored(JAB_WIND)), (STRIKE_HIT, mirrored(JAB_HIT)),
                         (0.14, mirrored(JAB_FOLLOW)), (STRIKE_LENGTH, rest_pose())])

# ---- strike 3: the horse strikes. It rears a little with both front legs up, then pitches forward and stamps the
# right hoof down straight ahead, rolling to its right; the rider hauls on the reins and leans in.
STAMP_WIND = posed({
    "root": {"rotation": [-14, 6, -4], "position": [0, 1, 1]},
    "horse_head": {"rotation": [-15, 0, 0]},
    "right_front_leg": {"rotation": [-55, 0, 0]},
    "right_front_shin": {"rotation": [-30, 0, 0]},
    "left_front_leg": {"rotation": [-45, 0, 0]},
    "left_front_shin": {"rotation": [70, 0, 0]},
    "body": {"rotation": [-8, 10, 0]},
    "right_arm": {"rotation": [8, 0, 0]},
    "left_arm": {"rotation": [8, 0, 0]},
    "right_forearm": {"rotation": [-15, 0, 0]},
    "left_forearm": {"rotation": [-15, 0, 0]},
})
STAMP_HIT = posed({
    "root": {"rotation": [7, -4, -7], "position": [0, 1.2, -3.5]},
    "horse_head": {"rotation": [14, 0, 0]},
    "right_front_leg": {"rotation": [22, 0, 0]},
    "right_front_shin": {"rotation": [-90, 0, 0]},
    "left_front_leg": {"rotation": [-50, 0, 0]},
    "left_front_shin": {"rotation": [80, 0, 0]},
    "body": {"rotation": [12, -8, 0]},
    "right_arm": {"rotation": [14, 0, 6]},
    "left_arm": {"rotation": [14, 0, -6]},
    "right_forearm": {"rotation": [-25, 0, 0]},
    "left_forearm": {"rotation": [-25, 0, 0]},
})
strike3_pose = timeline([(0.0, rest_pose()), (0.05, STAMP_WIND), (STRIKE_HIT, STAMP_HIT),
                         (0.14, blend_pose(STAMP_HIT, rest_pose(), 0.3)), (STRIKE_LENGTH, rest_pose())])

# ---- strike 4: a spinning backhand. The whole centaur turns to its left with the right arm across its chest, then
# whips round to its right, the arm flung out straight, tilting that way.
BACKHAND_WIND = posed({
    "root": {"rotation": [-2, -22, 5], "position": [0, 0.5, 0.5]},
    "horse_head": {"rotation": [0, -14, 0]},
    "left_front_leg": {"rotation": [-20, 0, 0]},
    "left_front_shin": {"rotation": [30, 0, 0]},
    "body": {"rotation": [0, -24, 0]},
    "right_arm": {"rotation": [-55, -50, -16]},
    "right_forearm": {"rotation": [-20, 0, 10]},
    "left_arm": {"rotation": [10, 0, 0]},
})
BACKHAND_HIT = posed({
    "root": {"rotation": [4, 16, -8], "position": [0, 0.4, -3]},
    "horse_head": {"rotation": [8, 12, 0]},
    "right_front_leg": {"rotation": [15, 0, 0]},
    "right_front_shin": {"rotation": [-70, 0, 0]},
    "left_front_leg": {"rotation": [-30, 0, 0]},
    "left_front_shin": {"rotation": [50, 0, 0]},
    "body": {"rotation": [8, 18, 0]},
    "right_arm": {"rotation": [-72, 22, 10]},
    "right_forearm": {"rotation": [46, 0, 10]},
    "left_arm": {"rotation": [12, 0, -6]},
})
BACKHAND_FOLLOW = posed({
    "root": {"rotation": [3, 20, -6], "position": [0, 0.3, -2.5]},
    "body": {"rotation": [6, 24, 0]},
    "right_arm": {"rotation": [-66, 34, 16]},
}, base=BACKHAND_HIT)
strike4_pose = timeline([(0.0, rest_pose()), (0.05, BACKHAND_WIND), (STRIKE_HIT, BACKHAND_HIT),
                         (0.14, BACKHAND_FOLLOW), (STRIKE_LENGTH, rest_pose())])

# ---- strike 5, the finisher: it rears up high, both front legs pawing and both fists raised together over the
# rider's head, then slams down: hooves stamping, fists hammering down ahead, the whole body pitched forward.
REAR = posed({
    "root": {"rotation": [-28, 0, 0], "position": [0, 1.5, 1]},
    "horse_head": {"rotation": [-20, 0, 0]},
    "right_front_leg": {"rotation": [-70, 0, 0]},
    "right_front_shin": {"rotation": [-40, 0, 0]},
    "left_front_leg": {"rotation": [-80, 0, 0]},
    "left_front_shin": {"rotation": [75, 0, 0]},
    "body": {"rotation": [12, 0, 0]},
    "right_arm": {"rotation": [-110, 0, -24]},
    "right_forearm": {"rotation": [-10, 0, 10]},
})
REAR = posed({"left_arm": mirrored(REAR)["left_arm"], "left_forearm": mirrored(REAR)["left_forearm"]}, base=REAR)
REAR_PEAK = posed({"root": {"rotation": [-32, 0, 0], "position": [0, 2, 1.5]}}, base=REAR)
SLAM = posed({
    "root": {"rotation": [14, 0, 0], "position": [0, 1.4, -5]},
    "horse_head": {"rotation": [18, 0, 0]},
    "right_front_leg": {"rotation": [18, 0, 0]},
    "right_front_shin": {"rotation": [-95, 0, 0]},
    "left_front_leg": {"rotation": [-10, 0, 0]},
    "left_front_shin": {"rotation": [0, 0, 0]},
    "body": {"rotation": [24, 0, 0]},
    "right_arm": {"rotation": [-50, 0, -24]},
    "right_forearm": {"rotation": [48, 0, 10]},
})
SLAM = posed({"left_arm": mirrored(SLAM)["left_arm"], "left_forearm": mirrored(SLAM)["left_forearm"]}, base=SLAM)
SLAM_HOLD = posed({"root": {"rotation": [12, 0, 0], "position": [0, 1.2, -4.5]}}, base=SLAM)
strike5_pose = timeline([(0.0, rest_pose()), (0.14, REAR), (0.2, REAR_PEAK), (FINISHER_HIT, SLAM),
                         (0.33, SLAM_HOLD), (FINISHER_LENGTH, rest_pose())])

# ---- idle: it floats with a slow bob, rocking a little as it rises; the rider breathes (leaning back and lifting
# the arms a touch) and the horse nods. On top of that, one idle event every EVENT_EVERY seconds, each in its turn
# (the user's ask: spaced out, one every 6 s): the right ear flicks, it paws with its lifted hoof, the left ear flicks.
# It starts and ends on the rest pose (every offset is 0 at t=0), which is where the strikes start and end.
BREATH = 3.0       # one bob and breath
EVENT_EVERY = 6.0
IDLE_LENGTH = 3 * EVENT_EVERY
IDLE_STEP = 0.025
PAW_UP = posed({"right_front_leg": {"rotation": [-18, 0, 0]}, "right_front_shin": {"rotation": [-38, 0, 0]},
                "horse_head": {"rotation": [-3, 0, 0]}})
PAW_DOWN = posed({"right_front_leg": {"rotation": [14, 0, 0]}, "right_front_shin": {"rotation": [-12, 0, 0]},
                  "horse_head": {"rotation": [6, 0, 0]}})
PAW_AT = EVENT_EVERY + 1.5
PAW = timeline([(0.0, rest_pose()), (PAW_AT, rest_pose()), (PAW_AT + 0.25, PAW_UP), (PAW_AT + 0.45, PAW_DOWN),
                (PAW_AT + 0.8, rest_pose()), (IDLE_LENGTH, rest_pose())])
EAR_FLICK = posed({"right_ear": {"rotation": [-14, 28, 0]}})
RIGHT_EAR_AT = 1.5
LEFT_EAR_AT = 2 * EVENT_EVERY + 1.5
EARS = timeline([(0.0, rest_pose()), (RIGHT_EAR_AT, rest_pose()), (RIGHT_EAR_AT + 0.1, EAR_FLICK),
                 (RIGHT_EAR_AT + 0.35, rest_pose()), (LEFT_EAR_AT, rest_pose()),
                 (LEFT_EAR_AT + 0.1, mirrored(EAR_FLICK) | {"right_ear": rest_pose()["right_ear"]}),
                 (LEFT_EAR_AT + 0.35, rest_pose()), (IDLE_LENGTH, rest_pose())])


def added(*poses):
    """Rest plus every pose's change from rest."""
    rest = rest_pose()
    return {b: {c: [r + sum(p[b][c][i] - r for p in poses) for i, r in enumerate(v)] for c, v in ch.items()}
            for b, ch in rest.items()}


def idle_pose(t):
    a = 2 * math.pi * t / BREATH
    s1, c1, s2 = math.sin(a), (1 - math.cos(a)) / 2, math.sin(2 * a)
    breathing = posed({
        "root": {"rotation": [-1.5 * s1, 0, 0.8 * s2], "position": [0, 0.8 * s1, 0]},
        "horse_head": {"rotation": [-3 * s1, 3 * s2, 0]},
        "left_front_leg": {"rotation": [3 * s1, 0, 0]},
        "left_front_shin": {"rotation": [4 * c1, 0, 0]},
        "body": {"rotation": [-1.5 * s1, 1.5 * s2, 0]},
        "right_arm": {"rotation": [-2 * s1, 0, 1.5 * c1]},
        "left_arm": {"rotation": [-2 * s1, 0, -1.5 * c1]},
        "right_forearm": {"rotation": [-3 * s1, 0, 0]},
        "left_forearm": {"rotation": [-3 * s1, 0, 0]},
    })
    return added(breathing, PAW(t), EARS(t))


def feathers_scaled(pose, scale_of):
    """`pose` with each feather at scale_of(layer, index, count)."""
    out = {b: {c: list(v) for c, v in ch.items()} for b, ch in pose.items()}
    for name, layer, i, count in FEATHERS:
        s = scale_of(layer, i, count)
        out[name]["scale"] = [s, s, s]
    return out


def back_out(x):
    """0 to 1, overshooting a little before it settles."""
    x = max(0.0, min(1.0, x)) - 1
    return 1 + x * x * (2.6 * x + 1.6)


# ---- summon (0.4 s, StandEntity.EMERGE_TICKS): it bursts out rearing, low and back, both forelegs pawing high, head
# thrown up, ears pinned, the rider's fists raised (the reins follow); it drops onto its front hooves, pitching forward
# past the rest pose, and settles. The feathers fan out from nothing, the upright ones first, overshooting a little.
SUMMON_LENGTH = 0.4
SUMMON_START = posed({
    "root": {"rotation": [-26, 0, 0], "position": [0, -2, 2]},
    "horse_head": {"rotation": [-22, 0, 0]},
    "right_front_leg": {"rotation": [-50, 0, 0]},
    "right_front_shin": {"rotation": [-55, 0, 0]},
    "left_front_leg": {"rotation": [-75, 0, 0]},
    "left_front_shin": {"rotation": [85, 0, 0]},
    "body": {"rotation": [16, 0, 0]},
    "right_arm": {"rotation": [-55, 0, 30]},
    "right_forearm": {"rotation": [-15, 0, 0]},
    "right_ear": {"rotation": [-25, 0, 0]},
})
SUMMON_START = posed({b: mirrored(SUMMON_START)[b] for b in ("left_arm", "left_forearm", "left_ear")}, base=SUMMON_START)
SUMMON_LAND = posed({
    "root": {"rotation": [6, 0, 0], "position": [0, -0.6, -1]},
    "horse_head": {"rotation": [10, 0, 0]},
    "right_front_leg": {"rotation": [8, 0, 0]},
    "right_front_shin": {"rotation": [-20, 0, 0]},
    "left_front_leg": {"rotation": [4, 0, 0]},
    "body": {"rotation": [6, 0, 0]},
    "right_arm": {"rotation": [6, 0, 0]},
    "left_arm": {"rotation": [6, 0, 0]},
})
summon_body = timeline([(0.0, SUMMON_START), (0.2, SUMMON_LAND), (SUMMON_LENGTH, rest_pose())])


def summon_pose(t):
    def fan(layer, i, count):
        start = 0.04 + 0.025 * i + 0.015 * layer
        return 0.05 + 0.95 * back_out((t - start) / (SUMMON_LENGTH - 0.18))
    return feathers_scaled(summon_body(t), fan)


# ---- unsummon (0.3 s, StandEntity.RETRACT_TICKS, held at the end): it tucks both forelegs up like a jumping horse
# and dives forward and down into its user, the horse's head tucked, the rider crouched over the neck with the fists
# drawn in; the feathers fold away, the outer ones first.
UNSUMMON_LENGTH = 0.3
UNSUMMON_END = posed({
    "root": {"rotation": [16, 0, 0], "position": [0, -1.5, -3]},
    "horse_head": {"rotation": [22, 0, 0]},
    "right_front_leg": {"rotation": [-40, 0, 0]},
    "right_front_shin": {"rotation": [30, 0, 0]},
    "left_front_leg": {"rotation": [-65, 0, 0]},
    "left_front_shin": {"rotation": [115, 0, 0]},
    "body": {"rotation": [26, 0, 0]},
    "right_arm": {"rotation": [-35, -15, -8]},
    "right_forearm": {"rotation": [-40, 0, 0]},
    "right_ear": {"rotation": [-25, 0, 0]},
})
UNSUMMON_END = posed({b: mirrored(UNSUMMON_END)[b] for b in ("left_arm", "left_forearm", "left_ear")}, base=UNSUMMON_END)


def unsummon_pose(t):
    x = min(1.0, t / UNSUMMON_LENGTH)
    body = blend_pose(rest_pose(), UNSUMMON_END, x * x * (3 - 2 * x) if x < 0.5 else 1 - (1 - x) ** 3 * 4)

    def fold(layer, i, count):
        start = 0.02 * (count - 1 - i) + 0.01 * (1 - layer)
        y = max(0.0, min(1.0, (t - start) / (UNSUMMON_LENGTH - 0.11)))
        return 1 - 0.88 * y * y
    return feathers_scaled(body, fold)


STRIKES = (("strike1", strike1_pose, STRIKE_LENGTH), ("strike2", strike2_pose, STRIKE_LENGTH),
           ("strike3", strike3_pose, STRIKE_LENGTH), ("strike4", strike4_pose, STRIKE_LENGTH),
           ("strike5", strike5_pose, FINISHER_LENGTH))


class Reins:
    """The reins follow the fists: for a pose, each rein bone is moved to its bit, turned toward its fist and
    stretched to reach it (scale along its length), so they never come loose however the rider swings."""

    def __init__(self, geo_bones):
        self.bones = geo_bones
        self.by_name = {b["name"]: b for b in geo_bones}
        mats = geo_preview._bone_matrices(geo_bones, {})
        self.rest_length = {side: float(np.linalg.norm(np.subtract(*self.ends(mats, side)[::-1])))
                            for side in ("right", "left")}
        self.previous = {}

    @staticmethod
    def ends(mats, side):
        """The bit and the fist, in the root bone's frame (GeckoLib's space, blocks)."""
        root_inv = np.linalg.inv(mats["root"])

        def at(bone, p):
            v = mats[bone] @ np.array([-p[0] / 16.0, p[1] / 16.0, (p[2] + Z_SHIFT) / 16.0, 1.0])
            return (root_inv @ v)[:3]
        return at("horse_head", REIN_BIT[side]), at(f"{side}_forearm", REIN_HAND[side])

    def start(self):
        """A new animation: angles carry on from rest."""
        self.previous = {}

    def follow(self, pose):
        mats = geo_preview._bone_matrices(self.bones, pose)
        out = {b: {c: list(v) for c, v in ch.items()} for b, ch in pose.items()}
        for side in ("right", "left"):
            bit, hand = self.ends(mats, side)
            bone = self.by_name[f"{side}_rein"]
            px, py, pz = bone["pivot"]
            moved = bit - np.array([-px / 16.0, py / 16.0, pz / 16.0])
            d = hand - bit
            length = float(np.linalg.norm(d))
            brx, bry, brz = bone["rotation"]
            # GeckoLib turns by Rz(rz) Ry(ry) Rx(rx) with rx = -(brx + x), ry = -(bry + y), rz = brz (+ 0): local +Z must
            # end up along d, so Ry Rx e_z = Rz(-rz) d = (sin ry cos rx, -sin rx, cos ry cos rx)
            u = geo_preview._rz(-math.radians(brz))[:3, :3] @ (d / length)
            rx = math.asin(max(-1.0, min(1.0, -u[1])))
            ry = math.atan2(u[0], u[2])
            prev = self.previous.get(side, (0.0, 0.0))
            best = None
            for cx, cy in ((rx, ry), (math.pi - rx, ry + math.pi)):
                x, y = -math.degrees(cx) - brx, -math.degrees(cy) - bry
                x = prev[0] + (x - prev[0] + 180) % 360 - 180   # nearest to the last sample, so it never spins
                y = prev[1] + (y - prev[1] + 180) % 360 - 180
                if best is None or abs(x - prev[0]) + abs(y - prev[1]) < abs(best[0] - prev[0]) + abs(best[1] - prev[1]):
                    best = (x, y)
            self.previous[side] = best
            out[f"{side}_rein"] = {"rotation": [best[0], best[1], 0.0],
                                   "position": [-moved[0] * 16, moved[1] * 16, moved[2] * 16],
                                   "scale": [1.0, 1.0, length / self.rest_length[side]]}
        return out


def time_key(t):
    """Keyframe time as written in the file: "0.05", "0.0125", "1.0"."""
    text = f"{t:.4f}".rstrip("0")
    return text + "0" if text.endswith(".") else text


def keyframes(pose_fn, length, reins, step=ANIM_STEP):
    reins.start()
    bones = {}
    steps = max(1, round(length / step))
    for k in range(steps + 1):
        t = length * k / steps
        for bone, channels in reins.follow(pose_fn(t)).items():
            for channel, value in channels.items():
                bones.setdefault(bone, {}).setdefault(channel, {})[time_key(t)] = [round(v, 3) for v in value]
    for channels in bones.values():   # a channel that never moves is one keyframe
        for channel, frames in channels.items():
            values = list(frames.values())
            if all(v == values[0] for v in values):
                channels[channel] = {"0.0": values[0]}
            else:
                channels[channel] = thinned(frames, THIN[channel])
    return bones


# how far (degrees, pixels, scale) a keyframe may be off the straight line between its neighbours and still be dropped:
# GeckoLib draws straight lines between keyframes, so the motion is the same, and the file is a lot smaller
THIN = {"rotation": 0.05, "position": 0.01, "scale": 0.002}


def thinned(frames, tolerance):
    """The keyframes without the ones a straight line between the kept ones on either side gives back."""
    times = list(frames)
    ts = [float(t) for t in times]
    vs = [frames[t] for t in times]

    def on_line(a, m, b):
        w = (ts[m] - ts[a]) / (ts[b] - ts[a])
        return all(abs(vs[m][c] - (vs[a][c] + (vs[b][c] - vs[a][c]) * w)) <= tolerance for c in range(len(vs[m])))

    keep = [0]
    a = 0
    while a < len(times) - 1:
        b = a + 2
        while b < len(times) and all(on_line(a, m, b) for m in range(a + 1, b)):
            b += 1
        a = b - 1
        keep.append(a)
    return {times[k]: vs[k] for k in keep}


def still(length, loop, reins):
    reins.start()
    bones = {}
    for bone, channels in reins.follow(rest_pose()).items():
        for channel, value in channels.items():
            bones.setdefault(bone, {})[channel] = {"0.0": [round(v, 3) for v in value]}
    return {"loop": loop, "animation_length": length, "bones": bones}


def build_animation(geo_bones):
    """The four the game needs (StandEntity): summon, idle, unsummon and block (still), and the five strikes."""
    reins = Reins(geo_bones)
    rest = reins.follow(rest_pose())
    off = max(abs(v - (1.0 if ch == "scale" else 0.0)) for side in ("right", "left")
              for ch, vals in rest[f"{side}_rein"].items() for v in vals)
    assert off < 0.05, ("the reins don't rest where the model has them", rest["right_rein"], rest["left_rein"])

    def at_rest(pose, what):
        r = rest_pose()
        worst = max(abs(a - b) for bone in r for ch in r[bone] for a, b in zip(pose[bone][ch], r[bone][ch]))
        assert worst < 1e-6, (what, "is not the rest pose", worst)
    at_rest(idle_pose(0.0), "the idle's first frame")
    at_rest(idle_pose(IDLE_LENGTH), "the idle's last frame")
    at_rest(summon_pose(SUMMON_LENGTH), "the summon's last frame")
    at_rest(unsummon_pose(0.0), "the unsummon's first frame")
    return {
        "format_version": "1.8.0",
        "animations": {
            "animation." + NAME + ".summon": {"loop": False, "animation_length": SUMMON_LENGTH,
                                             "bones": keyframes(summon_pose, SUMMON_LENGTH, reins, 0.025)},
            "animation." + NAME + ".idle": {"loop": True, "animation_length": IDLE_LENGTH,
                                           "bones": keyframes(idle_pose, IDLE_LENGTH, reins, IDLE_STEP)},
            "animation." + NAME + ".unsummon": {"loop": "hold_on_last_frame", "animation_length": UNSUMMON_LENGTH,
                                               "bones": keyframes(unsummon_pose, UNSUMMON_LENGTH, reins, 0.025)},
            "animation." + NAME + ".block": still(1.0, True, reins),
            **{"animation." + NAME + "." + name: {"loop": False, "animation_length": length,
                                                  "bones": keyframes(fn, length, reins)}
               for name, fn, length in STRIKES},
        },
    }, reins


# ------------------------------------------------------------------ checks + main
def check(bones):
    """The reins end at the fists, every rotated piece points where it should, the model is symmetric."""
    for side, sign in (("right", -1), ("left", 1)):
        hand = world_point(bones, f"{side}_forearm", [6.0 * sign, 15.6, -1.9])
        rein = next(b for b in bones if b["name"] == f"{side}_rein")
        seg = rein["cubes"][0]["segment"]
        end = world_point(bones, rein["name"], [rein["pivot"][0], rein["pivot"][1], seg["start_z"] + seg["length"]])
        assert np.linalg.norm(end - hand) < 0.6, (side, "rein misses the hand", end, hand)
        print(f"{side} fist at {np.round(hand, 2)}, rein ends {np.linalg.norm(end - hand):.2f} px from it")
    for b in bones:
        c = b["cubes"][0] if b["cubes"] else None
        if c is None or "segment" not in c:
            continue
        seg = c["segment"]
        tip = world_point(bones, b["name"], [b["pivot"][0], b["pivot"][1], seg["start_z"] + seg["length"]])
        assert tip[1] > -1, (b["name"], tip)
    last = [b for b in bones if b["name"].startswith("tube_") and b["name"][5:].isdigit()][-1]
    seg = last["cubes"][0]["segment"]
    tube_end = world_point(bones, last["name"], [last["pivot"][0], last["pivot"][1], seg["start_z"] + seg["length"]])
    assert abs(tube_end[2] - BUTT_Z) < 0.75 and 9.0 < tube_end[1] < 15.0, ("the tube misses the butt", tube_end)
    print(f"the tube ends at {np.round(tube_end, 2)}, on the butt (z={BUTT_Z})")
    names = {b["name"] for b in bones}
    for b in bones:
        if b["name"].startswith("feather_r") or b["name"].startswith("right") and "front" not in b["name"]:
            twin = b["name"].replace("feather_r", "feather_l").replace("right", "left")
            assert twin in names, ("no mirror twin for", b["name"])
    print("checks passed: reins reach the fists, every piece has its mirror twin")


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump(data, f, indent=1)
        f.write("\n")
    print("wrote", os.path.relpath(path, ROOT))


def main():
    bones = build_bones()
    check(bones)
    tex, glow = build_texture_and_uvs(bones)
    geo = build_geo(bones)
    write_json(GEO_OUT, geo)
    animation, reins = build_animation(geo["minecraft:geometry"][0]["bones"])
    write_json(ANIM_OUT, animation)
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)
    tex.save(TEX_OUT)
    print("wrote", os.path.relpath(TEX_OUT, ROOT))
    glow.save(GLOW_OUT)
    print("wrote", os.path.relpath(GLOW_OUT, ROOT))

    os.makedirs(PREVIEW_DIR, exist_ok=True)
    views = [(0, "front"), (35, "3/4"), (90, "side (its left)"), (-90, "side (its right)"), (160, "back 3/4"),
             (215, "back")]
    images = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=120, size=(380, 340)) for yaw, _ in views]
    geo_preview.contact_sheet(images[:3], [label for _, label in views[:3]]).save(os.path.join(PREVIEW_DIR, "views.png"))
    geo_preview.contact_sheet(images[3:], [label for _, label in views[3:]]).save(os.path.join(PREVIEW_DIR, "views_back.png"))
    heads = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=420, size=(420, 420), focus_y=1.95)
             for yaw in (0, 35, 90)]
    geo_preview.contact_sheet(heads, ["rider front", "3/4", "side"]).save(os.path.join(PREVIEW_DIR, "rider.png"))
    horse = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=420, size=(420, 420), focus_y=1.15)
             for yaw in (0, 40, 90)]
    geo_preview.contact_sheet(horse, ["horse head front", "3/4", "side"]).save(os.path.join(PREVIEW_DIR, "horse_head.png"))
    # the glow: in daylight, then in the dark (light 0: Minecraft's darkest, with the glow map drawn full-bright)
    glow_views = [(0, "front"), (35, "3/4"), (160, "back 3/4")]
    day = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=120, size=(380, 340)) for yaw, _ in glow_views]
    night = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=120, size=(380, 340), glow_path=GLOW_OUT,
                                light=0.1, background=(8, 8, 14)) for yaw, _ in glow_views]
    rows = [geo_preview.contact_sheet(day, [f"day {label}" for _, label in glow_views]),
            geo_preview.contact_sheet(night, [f"dark {label}" for _, label in glow_views])]
    sheet = Image.new("RGB", (rows[0].width, rows[0].height * 2))
    for i, row in enumerate(rows):
        sheet.paste(row, (0, row.height * i))
    sheet.save(os.path.join(PREVIEW_DIR, "glow.png"))
    big = tex.resize((TEX_W * 2, TEX_H * 2), Image.NEAREST)
    big.save(os.path.join(PREVIEW_DIR, "texture.png"))

    # the strikes, from behind (the owner's view), the side and the front, at a few moments each
    for name, fn, length in STRIKES:
        times = (0.0, 0.04, 0.07, STRIKE_HIT, 0.14, STRIKE_LENGTH) if length == STRIKE_LENGTH \
            else (0.07, 0.14, 0.2, FINISHER_HIT, 0.33, FINISHER_LENGTH)
        rows = []
        for yaw, view in ((180, "behind"), (90, "side"), (25, "front")):
            frames = []
            for t in times:
                reins.start()
                frames.append(geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=reins.follow(fn(t)), px_per_block=110,
                                                 size=(330, 330)))
            rows.append(geo_preview.contact_sheet(frames, [f"{name} {view} t={t:.2f}s" for t in times]))
        sheet = Image.new("RGB", (rows[0].width, rows[0].height * len(rows)))
        for i, row in enumerate(rows):
            sheet.paste(row, (0, row.height * i))
        sheet.save(os.path.join(PREVIEW_DIR, f"{name}.png"))
    # summon, unsummon and the idle, from behind, the side and the front
    for name, fn, times in (
            ("summon", summon_pose, (0.0, 0.08, 0.16, 0.2, 0.28, SUMMON_LENGTH)),
            ("unsummon", unsummon_pose, (0.0, 0.06, 0.12, 0.18, 0.24, UNSUMMON_LENGTH)),
            ("idle", idle_pose, (0.0, RIGHT_EAR_AT + 0.1, PAW_AT + 0.25, PAW_AT + 0.45, LEFT_EAR_AT + 0.1, 16.0))):
        rows = []
        for yaw, view in ((180, "behind"), (90, "side"), (25, "front")):
            frames = []
            for t in times:
                reins.start()
                frames.append(geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=reins.follow(fn(t)), px_per_block=110,
                                                 size=(330, 330)))
            rows.append(geo_preview.contact_sheet(frames, [f"{name} {view} t={t:.2f}s" for t in times]))
        sheet = Image.new("RGB", (rows[0].width, rows[0].height * len(rows)))
        for i, row in enumerate(rows):
            sheet.paste(row, (0, row.height * i))
        sheet.save(os.path.join(PREVIEW_DIR, f"{name}.png"))
    print("wrote previews in", os.path.relpath(PREVIEW_DIR, ROOT))


if __name__ == "__main__":
    main()
