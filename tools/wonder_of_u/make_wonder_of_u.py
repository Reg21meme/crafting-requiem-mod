"""Wonder of U: GeckoLib model, texture and glow map, with preview renders.

Run from the repo root:  python tools/wonder_of_u/make_wonder_of_u.py

Design (from the user's reference pictures: the colour page, the manga panels, the figure, the back view, the
All Star Battle R art, and a close side view and a back-of-head panel of the head)
  * Satoru Akefu's shape: a tall old man in a dark maroon suit, a bowler hat, a mustard scarf, purple gloves
    (four red diamonds on each fist's knuckles, one a finger, the user's ask), red ring bands round each lower
    sleeve (the colour page), brown loafers on cream soles, and a walking cane in the left hand. Player sized and player shaped (8x8x8 head, 8x12x4 body,
    4x12x4 limbs), drawn at the player's 0.9375 like every humanoid Stand.
  * Its head is a round column (stepped circles of boxes) of thin red rings, round like tubes, round a blue-violet
    core that shows between them, all the way up the back to the brim. In front, between two gold plates: three of
    the rings run across the face as thin bars, a big red chin block under them, blue-violet above them. Each gold
    plate is two strips folded round a front corner of the column (bones of their own): the narrow inner strip
    turned a little toward the side, a round red eye on its top right under the brim, hanging over its inner edge;
    the wide outer strip turned well round toward the side, so from the side the near plate looks big and the far
    one is a sliver, and from behind the plate shows past the side piece (the side and back pictures). The script
    places each plate (its inner edge and depth) so both strips stand just clear of the rings; the right plate is
    wider. Red side pieces just behind the plates, at bar height: short drums with a groove round them and, on the
    end, a rounded rim round a sunken disc with a vertical slit.
  * The bowler: a rounded crown with a deep maroon band and a small bow on its left, the brim rolled up at the sides.
  * The scarf: a thick wrap round the neck over the shoulders, a knot at the throat, a long end hanging down the
    right of the chest and a shorter one on the left; mustard yellow printed with little outlined dashes.
  * The suit: the jacket buttoned up to the scarf, pinched in at the waist where its two brooches are (a red gem
    in a gold sunburst), then flaring out to the hips in three panels (two front, parting in a V, and one back with a
    vent), each its own bone hung from the waist, so animations can swing them with the legs. Trousers with a
    crease, breaking over the shoes: loafers with a stitched apron and a strap, on a thick cream sole and heel.
  * The cane: all red (the colour page and the panel from above), a slim shaft with a gold ferrule, its top bent
    into a handle the left fist closes round: the handle runs through the fist from the index finger to the little
    finger, the shaft comes down from its front end (in front of the index finger) and its back end turns down a
    little behind the little finger (the user's ask: held the right way, after a tan hook over the fist). It is its
    own bone (the handle's pieces its children), a child of the left hand, its pivot where the handle bends into the
    shaft, tipped a little forward and out so its tip stands beside the left shoe.
  * S-tier, so it glows (StandGlowLayer): the eyes and the brooch gems fully, the gold plates and sunbursts at
    0.4, the rings' lit upper halves faintly.
  * Texture: 2 texels per model pixel, 4 on the faces that need detail (the scarf's print, the plates, the eyes,
    the rings' sides, the side pieces, the brooches), per-face UVs, painted by 3D position like the other Stands' scripts. Everything
    is mirror-symmetric (painted with |x|) but the reference's asymmetric parts (the cane, the scarf's ends, the
    plates' widths).

No animation file yet: it isn't a Stand in the game yet (the user asked for the model). The rest pose stands
straight; previews/wonder_of_u/pose.png shows it in the reference's pose, leaning on the cane.

Outputs:
  src/main/resources/assets/craftingrequiem/geo/entity/wonder_of_u.geo.json
  src/main/resources/assets/craftingrequiem/textures/entity/wonder_of_u.png
  src/main/resources/assets/craftingrequiem/textures/entity/wonder_of_u_glowmask.png
  previews/wonder_of_u/views.png     (front, 3/4, both sides, back 3/4, back)
  previews/wonder_of_u/head.png      (the head and hat, large: front, as in the side and back pictures, back,
                                      its left 3/4, from below)
  previews/wonder_of_u/details.png   (the cane in the fist, a brooch, the scarf's knot, the loafers)
  previews/wonder_of_u/pose.png      (the reference's pose: leaning on the cane)
  previews/wonder_of_u/glow.png      (daylight, then the dark)
  previews/wonder_of_u/compare.png   (beside King Crimson, same scale)
  previews/wonder_of_u/texture.png   (the texture sheet, enlarged)

Coordinates are Bedrock/Blockbench pixels: feet at y=0, the front faces -Z, the character's right side is -X.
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

NAME = "wonder_of_u"
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
GEO_OUT = os.path.join(ASSETS, "geo", "entity", NAME + ".geo.json")
TEX_OUT = os.path.join(ASSETS, "textures", "entity", NAME + ".png")
GLOW_OUT = os.path.join(ASSETS, "textures", "entity", NAME + "_glowmask.png")
PREVIEW_DIR = os.path.join(ROOT, "previews", NAME)
ANIM_OUT = os.path.join(ASSETS, "animations", "entity", NAME + ".animation.json")
DENSITY = 2   # texels per model pixel
HD = 4        # faces with fine detail
TEX_SIZES = ((256, 256), (512, 256), (512, 512))  # the smallest that fits is used

# ------------------------------------------------------------------ measurements
BRIM_Y = 30.25                 # the underside of the hat's brim: the hat sits low, over the top of the head
SCARF_TOP = 24.75              # the scarf's top: the face starts above it
# The head is a round column (each round thing a stepped circle of ROUND_STEPS boxes): thin red rings, round like
# tubes, wrap a blue-violet core that shows between them (the side and back references).
ROUND_STEPS = 4
CORE_R, RING_R = 3.45, 3.9
# the rings, bottom to top: (bottom, height, all the way round?). Two at the chin's height (the chin covers them in
# front), the three thin bars across the face, then two round the sides and back up to the brim (the eyes are in
# front there).
RINGS = ((24.85, 0.6, True), (25.75, 0.65, True), (26.85, 0.4, True), (27.53, 0.4, True), (28.21, 0.4, True),
         (28.89, 0.42, False), (29.59, 0.46, False))
RING_OPEN_Z = -2.0             # the upper rings' sides end here, behind the gold plates
CHIN = (24.8, 26.55, 1.45, -3.95)  # the chin, a big red block between the plates: bottom, top, half-width, front
CHIN_BULGE = 0.15              # its middle bulges out further, the edges round it stepped back
# The gold plates: each is two strips folded round a front corner of the round head. The narrow inner one turns a
# little toward the side and has the eye on its top; the wide outer one turns well round toward the side, so from
# the side the near plate looks big and the far one is a sliver (the side reference).
PLATE_TURN = (22.0, 62.0)      # how far each strip turns from facing forward (degrees)
PLATE_WIDTHS = {"right": (1.2, 2.0), "left": (1.1, 1.8)}  # (inner, outer) strip: the right plate wider
PLATE_THICK = 0.4
PLATE_GAP = 0.22               # between both strips' backs and the rings (this places each plate: its inner edge
                               # and its depth), so they stand proud of the face
PLATE_BOTTOMS = (23.95, 23.7)  # (inner, outer): they run down past the chin, the outer strip the longer
EYE_IN, EYE_Y, EYE_R = 0.45, 29.38, 0.86  # the round red eyes, on top of the inner strips, over their inner edges
EYE_OUT = 0.28                 # how far the eyes stand out of the plates
SIDE_Y, SIDE_R, SIDE_GROOVE_R = 28.3, 1.15, 0.92  # the red side pieces: short drums out of the sides of the head,
SIDE_FROM = 3.1                # just behind the plates; their base starts inside the rings ...
SIDE_DEPTHS = (1.05, 0.12, 0.3)   # ... (base, groove, rim): out past the plates, so they show from the front
BROOCH_X, BROOCH_Y = 2.0, 14.0
SUN_R, GEM_R = 1.75, 1.0
SUN_RAYS = 10
ARM_RINGS = (15.05, 15.85, 16.65)  # the red ring bands round each lower sleeve: their bottoms (forearm's frame)
ARM_RING_H, ARM_RING_OUT = 0.6, 0.4  # each one's height, and how far it stands out of the sleeve
KNUCKLE_DIAMONDS = (-1.5, -0.5, 0.5, 1.5)  # the red diamonds on the back of each fist, one a finger (z)
DIAMOND_Y, DIAMOND_W, DIAMOND_H = 13.0, 0.36, 0.72  # their middle's height, half-width and half-height
SKIRT_TOP = 12.15              # the suit jacket flares out below the waist ...
SKIRT_FRONT, SKIRT_BACK = 9.6, 9.4  # ... and ends at the hips (its hem, in front and behind)
SKIRT_V = 0.42                 # how fast the front opening widens toward the hem (|x| per px down)
HANDLE_Y = 13.5               # the cane's handle, through the middle of the left fist from front to back
CANE_GRIP = (6.0, HANDLE_Y, -2.6)  # the cane bone's pivot: where the handle bends down into the shaft, in front of
                                   # the fist (on the handle's line, so turning the cane about z keeps it in the fist)
CANE_TILT = [-3, 0, -7]        # tipped a little forward and out (its tip beside the left shoe)

# ------------------------------------------------------------------ palette
COAT_LIGHT = (116, 46, 60)
COAT = (86, 30, 43)
COAT_SHADE = (62, 20, 32)
COAT_DEEP = (42, 12, 22)
COAT_LINE = (26, 7, 14)
VEST = (50, 16, 27)
TROUSER = (74, 25, 38)
HAT_LIGHT = (78, 40, 50)
HAT = (48, 24, 32)
HAT_SHADE = (33, 15, 22)
HAT_DEEP = (20, 8, 13)
HATBAND = (92, 24, 40)
HATBAND_DARK = (60, 14, 28)
RING_LIGHT = (236, 118, 102)
RING = (204, 62, 60)
RING_SHADE = (154, 36, 46)
RING_DEEP = (98, 20, 34)
PURPLE_LIGHT = (146, 98, 214)
PURPLE = (112, 68, 184)
PURPLE_DARK = (56, 32, 110)
PLATE_LIGHT = (255, 216, 108)
PLATE = (244, 178, 62)
PLATE_SHADE = (222, 134, 44)
PLATE_RIM = (176, 84, 30)
PLATE_DARK = (108, 48, 22)
GOLD_LIGHT = (255, 232, 132)
GOLD = (242, 194, 68)
GOLD_SHADE = (198, 142, 40)
GOLD_DARK = (138, 92, 24)
SCARF_LIGHT = (240, 214, 124)
SCARF = (214, 180, 82)
SCARF_SHADE = (172, 138, 54)
SCARF_DEEP = (124, 96, 36)
SCARF_DASH = (112, 80, 28)
GLOVE_LIGHT = (156, 124, 222)
GLOVE = (116, 84, 190)
GLOVE_SHADE = (84, 56, 150)
GLOVE_DARK = (52, 32, 102)
SHOE_LIGHT = (204, 150, 100)
SHOE = (160, 106, 66)
SHOE_SHADE = (118, 76, 46)
SHOE_DARK = (74, 44, 26)
SOLE_LIGHT = (240, 228, 196)
SOLE = (226, 208, 170)
SOLE_SHADE = (184, 162, 124)
CANE_LIGHT = (198, 86, 80)
CANE = (150, 48, 52)
CANE_SHADE = (106, 30, 40)
CANE_DARK = (70, 18, 28)
GEM_LIGHT = (255, 214, 220)
GEM = (236, 72, 100)
GEM_SHADE = (176, 36, 70)
GEM_DEEP = (112, 18, 48)
EYE_SPARK = (255, 196, 186)
EYE_RED = (236, 40, 46)
EYE_RIM = (140, 14, 30)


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
class Lit(tuple):
    """A texel colour that glows this much (0..1) in the glow map."""

    def __new__(cls, colour, glow):
        texel = super().__new__(cls, colour)
        texel.glow = glow
        return texel


def lit(colour, glow=1.0):
    return None if colour is None else Lit(colour, glow)


def glow_of(colour):
    return colour.glow if isinstance(colour, Lit) else 0.0


GEM_GLOW = 1.0     # the brooches' gems
EYE_GLOW = 1.0     # the two round red eyes
GOLD_GLOW = 0.4    # the face's gold plates and the sunbursts round the gems
RING_GLOW = 0.2    # the lit upper half of the head's rings: its head is faintly lit in the dark


# ------------------------------------------------------------------ geometry helpers
def cube(painter, origin, size, hd=None, inflate=0.0, **data):
    """A cube in Bedrock pixels, painted by painter(face, x, y, z, cube) -> colour or None (see-through).
    hd maps a face to a finer texel density; data is anything its painter needs."""
    return {"painter": painter, "origin": list(origin), "size": list(size), "hd": hd or {}, "inflate": inflate,
            "data": data}


FACES = ("front", "right", "left", "back", "top", "bottom")
FACE_JSON = {"front": "north", "right": "east", "left": "west", "back": "south", "top": "up", "bottom": "down"}
SWAP_SIDE = {"right": "left", "left": "right"}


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
    """Bedrock-space point for face-local (s, t) px, using GeckoLib's per-face UV orientation (as in the other
    Stands' scripts: front: left column = the character's right (x min); top: top row = back; bottom: top row =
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


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


def outer(face, x):
    """Is this the side face that looks away from the body's middle line?"""
    return face == ("right" if x < 0 else "left")


def inner(face, x):
    return face == ("left" if x < 0 else "right")


def face_ab(face, x, y, z):
    """Two coordinates across a face: (across, up) on the sides, (x, z) on the top and bottom."""
    if face in ("front", "back"):
        return x, y
    if face in ("right", "left"):
        return z, y
    return x, z


def k(name, face, x, y, z):
    return (name, face, round(x * 4), round(y * 4), round(z * 4))


def circle_slabs(r):
    """Half-sizes (w, h) of centred rectangles, on a quarter-pixel grid, whose union is a stepped circle of
    radius r (as King Crimson's script builds Epitaph)."""
    widths = []
    for i in range(int(round(r * 4))):
        mid = (i + 0.5) / 4
        widths.append(round(math.sqrt(max(0.0, r * r - mid * mid)) * 4) / 4)
    slabs = []
    for i, w in enumerate(widths):
        if w > 0 and (i + 1 == len(widths) or widths[i + 1] < w):
            slabs.append((w, (i + 1) / 4))
    return slabs


def bezier(control, steps):
    p = [np.asarray(c, float) for c in control]
    out = []
    for s in range(steps + 1):
        t = s / steps
        out.append((1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t ** 2 * p[2] + t ** 3 * p[3])
    return out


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


def world_point(bones, name, local, pose=None):
    """Where a point given in a bone's own (unrotated) Bedrock coordinates ends up, in Bedrock space."""
    m = geo_preview._bone_matrices(bones, pose or {})[name]
    v = m @ np.array([-local[0] / 16.0, local[1] / 16.0, local[2] / 16.0, 1.0])
    return np.array([-v[0] * 16.0, v[1] * 16.0, v[2] * 16.0])


def segment(name, start, end, width, thickness, painter, normal=(0, 1, 0), overlap=0.0, hd=None, parent="root"):
    """A bone holding one straight piece from `start` to `end` (Bedrock px, in the parent's own unrotated frame): its
    cube runs along the bone's local +Z, `width` across (local X) and `thickness` deep (local Y, turned toward
    `normal`). Painters see local coordinates: c["data"] has the piece's length and where it starts."""
    start, end = np.asarray(start, float), np.asarray(end, float)
    length = float(np.linalg.norm(end - start)) + overlap
    rotation = solve_rotation(end - start, normal)
    px, py, pz = (round(v, 4) for v in start)
    c = cube(painter, [px - width / 2, py - thickness / 2, pz - overlap / 2], [width, thickness, length], hd,
             length=length, start_z=pz - overlap / 2, mid_x=px)
    return {"name": name, "parent": parent, "pivot": [px, py, pz], "rotation": rotation, "cubes": [c]}


def along(c, z):
    return z - c["data"]["start_z"]


# ------------------------------------------------------------------ painters: the suit
def coat_tone(face, x, y, z, key, base=COAT):
    """The maroon wool of the suit: lit from above (lower down darker)."""
    colour = mix(COAT_SHADE, base, smooth((y - 3.0) / 18.0))
    if face == "top":
        colour = mix(colour, COAT_LIGHT, 0.4)
    elif face == "bottom":
        colour = mix(colour, COAT_DEEP, 0.6)
    elif face in ("right", "left"):
        colour = mix(colour, COAT_SHADE, 0.12)
    return jitter(colour, key, 2)


def stud(dx, dy, r):
    return dx * dx + dy * dy < r * r


def paint_torso(face, x, y, z, c):
    """The suit jacket over the chest and back, buttoned up to the scarf: its front edge down the middle, darts down
    the chest, pinched in at the waist (where the brooches are); at the back a centre seam. (Lines here are at
    least a texel wide, or a diagonal breaks up into dots.)"""
    key = k("torso", face, x, y, z)
    ax = abs(x)
    if face == "top":
        return None  # inside the scarf
    if face == "bottom":
        return COAT_DEEP
    colour = coat_tone(face, x, y, z, key)
    waist = smooth(1.0 - abs(y - BROOCH_Y) / 2.5)                    # 1 at the waist, 0 2.5 px away
    if face == "front":
        if ax < 0.25:
            return COAT_LINE                                         # the jacket's front edge
        if ax < 0.75:
            colour = mix(colour, COAT_LIGHT, 0.15)                   # the overlapping edge catches the light
        if abs(ax - 2.75) < 0.25 and y > BROOCH_Y + 1.9:
            colour = mix(colour, COAT_SHADE, 0.45)                   # the darts
        if ax > 3.4:
            colour = mix(colour, COAT_SHADE, 0.3 + 0.25 * waist)     # pinched in at the waist
    elif face == "back":
        if ax < 0.25 and y < 23.0:
            return mix(colour, COAT_LINE, 0.6)                       # the centre seam
        if abs(ax - 2.75) < 0.25 and 13.0 < y < 20.0:
            colour = mix(colour, COAT_SHADE, 0.35)
        if 18.0 < y < 22.0 and 1.0 < ax < 3.2:
            colour = mix(colour, COAT_LIGHT, 0.12)                   # the shoulder blades under the wool
        if ax > 3.4:
            colour = mix(colour, COAT_SHADE, 0.3 + 0.25 * waist)
    else:
        if abs(z) < 0.25:
            return mix(colour, COAT_LINE, 0.4)                       # the side seam
        colour = mix(colour, COAT_SHADE, 0.25 * waist)
    return colour


def skirt_cut(c, x, y):
    """The front opening: the jacket's front panels part in a V from the waist to the hem."""
    return c["data"]["part"] == "front" and abs(x) < 0.05 + (SKIRT_TOP - y) * SKIRT_V


def paint_skirt(face, x, y, z, c):
    """The jacket below the waist, flaring a little to the hips: a stitched hem, the front opening in a V and, at the
    back, the centre vent. The insides are the dark lining."""
    key = k("skirt", face, x, y, z)
    ax = abs(x)
    part = c["data"]["part"]
    x0, x1, y0, y1, z0, z1 = box(c)
    if skirt_cut(c, x, y):
        return None
    if face == "top":
        return COAT_DEEP
    if face == "bottom":
        return COAT_LINE
    if part == "front" and face == "back" or part == "side" and inner(face, x) or part == "back" and face == "front":
        return jitter(COAT_DEEP, key, 2)                             # the lining, against the legs
    if part == "front" and inner(face, x):
        return COAT_DEEP
    colour = coat_tone(face, x, y, z, key)
    if y < y0 + 0.45:
        colour = mix(colour, COAT_DEEP, 0.45)                        # the hem
    elif abs(y - (y0 + 0.6)) < 0.1 and math.floor(face_ab(face, x, y, z)[0] * 4) % 2 == 0:
        colour = mix(colour, COAT_LINE, 0.5)                         # its stitching
    if part == "front" and face == "front":
        if ax < 0.55 + (SKIRT_TOP - y) * SKIRT_V:
            return mix(colour, COAT_LINE, 0.5)                       # the edge of the opening
        if abs((ax - 1.9) % 2.3 - 1.15) < 0.25 and y < SKIRT_TOP - 0.9:
            colour = mix(colour, COAT_SHADE, 0.4)                    # folds as it flares
        if ax > 3.6:
            colour = mix(colour, COAT_SHADE, 0.25)
    elif part == "side" and outer(face, x):
        if abs(z) < 0.25:
            return mix(colour, COAT_LINE, 0.4)
    elif part == "back" and face == "back":
        if ax < 0.25 and y < SKIRT_TOP - 0.6:
            return mix(colour, COAT_LINE, 0.4)                       # the vent: a seam, like the sides'
        if ax < 0.75 and y < SKIRT_TOP - 0.6:
            colour = mix(colour, COAT_SHADE, 0.15)                   # its overlap's shadow
        if abs((ax - 2.3) % 2.3 - 1.15) < 0.25 and y < SKIRT_TOP - 0.9:
            colour = mix(colour, COAT_SHADE, 0.4)
    return colour


def paint_sleeve(face, x, y, z, c):
    """The coat's sleeves: wrinkles at the elbow, the inside of the arm in shadow."""
    key = k("sleeve", face, x, y, z)
    if face == "top":
        return None if y > 23.9 else COAT_DEEP   # the upper arm's top is inside the shoulder
    if face == "bottom":
        return COAT_DEEP
    colour = coat_tone(face, x, y, z, key)
    if inner(face, x):
        colour = mix(colour, COAT_SHADE, 0.25)
    if face == "front" or inner(face, x):
        a = abs(face_ab(face, x, y, z)[0] - (-6.0 if face == "front" and x < 0 else 6.0 if face == "front" else 0.0))
        for wy, reach in ((18.25, 1.25), (19.0, 0.75)):
            if wy - 0.25 < y < wy + 0.25 and a < reach:
                colour = mix(colour, COAT_LINE, 0.4)                 # elbow wrinkles
    return colour


def paint_shoulder(face, x, y, z, c):
    """The coat's shoulder, a little padded: the seam where the sleeve is set in."""
    key = k("shoulder", face, x, y, z)
    if inner(face, x):
        return None  # inside the torso
    if face == "bottom":
        return COAT_DEEP
    colour = coat_tone(face, x, y, z, key)
    if face == "top":
        return mix(colour, COAT_LIGHT, 0.2)
    if y < 22.55:
        return mix(colour, COAT_LINE, 0.45)                          # the sleeve's seam
    return mix(colour, COAT_LIGHT, 0.12) if y > 23.7 else colour


def paint_arm_ring(face, x, y, z, c):
    """A red ring band round the lower sleeve, like the head's rings: lit along its top, in shadow underneath, the
    lit half glowing faintly."""
    key = k("arm_ring", face, x, y, z)
    y0 = c["origin"][1]
    if face == "top":
        return lit(jitter(mix(RING, RING_LIGHT, 0.35), key, 3), RING_GLOW)
    if face == "bottom":
        return RING_DEEP
    t = (y - y0) / c["size"][1]
    colour = mix(RING, RING_LIGHT, 0.55) if t > 0.6 else RING if t > 0.3 else RING_SHADE
    if face == "back":
        colour = mix(colour, RING_SHADE, 0.3)
    elif face != "front":
        colour = mix(colour, RING_SHADE, 0.12)
    return lit(jitter(colour, key, 3), RING_GLOW if t > 0.3 else 0.0)


def paint_brooch_sun(face, x, y, z, c):
    """A brooch's gold sunburst: sharp rays round the gem's setting."""
    if face != "front":
        return None
    u, v = x - math.copysign(BROOCH_X, x), y - BROOCH_Y
    r = math.hypot(u, v)
    t = (math.atan2(v, u) * SUN_RAYS / (2 * math.pi) + 0.5) % 1.0
    tooth = SUN_R * (0.6 + 0.4 * (1 - 2 * abs(t - 0.5)) ** 1.5)
    if r > tooth:
        return None
    key = k("sun", face, x, y, z)
    if r > tooth - 0.22 or GEM_R < r < GEM_R + 0.22:
        return lit(GOLD_DARK if r > tooth - 0.22 else GOLD_SHADE, GOLD_GLOW)
    colour = GOLD_LIGHT if v > 0.25 and u < 0.4 else GOLD if v > -0.6 else GOLD_SHADE
    return lit(jitter(colour, key, 4), GOLD_GLOW)


def paint_gem(face, x, y, z, c):
    """A brooch's round red gem, domed: a bright spark at its upper left, darker toward its rim."""
    if face == "back":
        return None
    if face != "front":
        return lit(GEM_SHADE if face != "top" else GEM, GEM_GLOW)
    u, v = x - math.copysign(BROOCH_X, x), y - BROOCH_Y
    r = math.hypot(u, v)
    if math.hypot(u + 0.32, v - 0.36) < 0.2:
        colour = GEM_LIGHT
    elif r > 0.82:
        colour = GEM_DEEP if v < 0 else GEM_SHADE
    elif r < 0.5 and v > -0.2:
        colour = mix(GEM, GEM_LIGHT, 0.3)
    elif v < -0.35 and u > 0:
        colour = GEM_SHADE
    else:
        colour = GEM
    return lit(colour, GEM_GLOW)


# ------------------------------------------------------------------ painters: the scarf
def scarf_print(a, b, colour):
    """The scarf's print at HD: little outlined dashes in staggered rows (a across, b up, in px)."""
    ti, tj = math.floor(a * HD), math.floor(b * HD)
    row = tj // 7
    li, lj = (ti + 5 * (row % 2)) % 10, tj % 7
    if li > 4 or lj > 2:
        return colour
    if li in (0, 4) and lj in (0, 2):
        return colour                                                # rounded corners
    if 1 <= li <= 3 and lj == 1:
        return mix(colour, SCARF_LIGHT, 0.35)
    return mix(colour, SCARF_DASH, 0.7)


def scarf_fold(a, b, colour, depth=0.28):
    """Soft folds of the wrapped cloth."""
    return mix(colour, SCARF_SHADE, depth * (0.5 + 0.5 * math.sin(a * 2.3 + b * 1.1)))


def paint_scarf(face, x, y, z, c):
    """The scarf's thick wrap round the neck (and the roll under it): folds, lighter on top, the print on its sides."""
    key = k("scarf", face, x, y, z)
    part = c["data"]["part"]
    x0, x1, y0, y1, z0, z1 = box(c)
    if face == "top":
        return None if part == "roll" else jitter(mix(SCARF, SCARF_LIGHT, 0.35), key, 3)
    if face == "bottom":
        return SCARF_DEEP
    a, b = face_ab(face, abs(x), y, z)
    colour = mix(SCARF_SHADE, SCARF, 0.35 + 0.65 * smooth((y - y0) / (y1 - y0)))
    if part == "roll":
        colour = mix(colour, SCARF_SHADE, 0.3)
    if face == "back":
        colour = mix(colour, SCARF_SHADE, 0.15)
    colour = scarf_fold(a, b, colour)
    if y > y1 - 0.3:
        colour = mix(colour, SCARF_LIGHT, 0.4)
    elif y < y0 + 0.3:
        colour = mix(colour, SCARF_DEEP, 0.4)
    return jitter(scarf_print(a, b, colour), key, 3)


def paint_knot(face, x, y, z, c):
    """The knot at the throat: the cloth twisted across it."""
    key = k("knot", face, x, y, z)
    if face in ("top", "back"):
        return None if face == "back" else SCARF_LIGHT
    if face == "bottom":
        return SCARF_DEEP
    colour = scarf_fold(x, y, SCARF, 0.2)
    if face == "front" and abs((y - 0.6 * x) - 21.9) < 0.14:
        return SCARF_DEEP                                            # the twist
    if face != "front":
        colour = mix(colour, SCARF_SHADE, 0.35)
    return jitter(scarf_print(x, y, colour), key, 3)


def paint_scarf_end(face, x, y, z, c):
    """A hanging end of the scarf (a segment: its outside is the local top face). Its tip is cut to a point."""
    key = k("scarf_end", face, x, y, z)
    half = c["size"][0] / 2
    across = x - c["data"]["mid_x"]
    s = along(c, z)
    length = c["data"]["length"]
    cut = length - 1.1 * (abs(across) / half) ** 1.3           # the pointed tip
    if face in ("front", "back"):
        return None                                                  # the knot hides one end; the other is cut
    if s > cut:
        return None
    if face in ("right", "left"):
        return SCARF_DEEP if s > cut - 0.3 else SCARF_SHADE
    if face == "bottom":
        return SCARF_DEEP
    colour = scarf_fold(across * 1.5, s, SCARF, 0.3)
    if s > cut - 0.3 or abs(across) > half - 0.25:
        colour = mix(colour, SCARF_SHADE, 0.5)                       # its edges curl under
    return jitter(scarf_print(across + 4.0, -s, colour), key, 3)


# ------------------------------------------------------------------ painters: hands, legs, shoes
def paint_glove(face, x, y, z, c):
    """A purple glove in a fist: three stitched seams on its back (the outside), the curled fingers on the inside,
    knuckles along the bottom."""
    key = k("glove", face, x, y, z)
    colour = mix(GLOVE_SHADE, GLOVE, smooth((y - 12.0) / 2.5))
    if face == "top":
        return GLOVE_SHADE
    if face == "bottom":
        if abs((z + 2.0) % 1.0 - 0.5) > 0.4:
            return GLOVE_DARK                                        # between the knuckles
        return jitter(GLOVE, key, 3)
    if outer(face, x):
        for dz in KNUCKLE_DIAMONDS:                                  # a red diamond on each finger's joint
            u, v = (z - dz) / DIAMOND_W, (y - DIAMOND_Y) / DIAMOND_H
            d = abs(u) + abs(v)
            if d <= 1.0:
                if d > 0.86:
                    return RING_DEEP                                 # its edge
                facet = (RING_LIGHT if u < 0 else mix(RING, RING_LIGHT, 0.45)) if v > 0 else \
                    (RING if u < 0 else RING_SHADE)                  # four facets, lit from the top left
                return lit(facet, RING_GLOW)
        if y > 13.5 and any(abs(z - sz) < 0.1 for sz in (-1.0, 0.0, 1.0)):
            return mix(colour, GLOVE_DARK, 0.65)                     # the back's three seams, between the fingers
        if y < 12.55:
            return mix(colour, GLOVE_LIGHT, 0.35)                    # the knuckles
    elif inner(face, x):
        if abs((z + 2.0) % 1.0) < 0.12 and y < 14.0:
            return GLOVE_DARK                                        # four curled fingers
        if abs(y - 14.05) < 0.12:
            return mix(colour, GLOVE_DARK, 0.6)
        colour = mix(colour, GLOVE_LIGHT, 0.15)
    elif face == "front":
        if abs(y - 13.4) < 0.1:
            return mix(colour, GLOVE_DARK, 0.5)                      # the index finger's joint
    return jitter(colour, key, 3)


def paint_glove_cuff(face, x, y, z, c):
    """The glove's flared cuff under the sleeve, with a short slit on the inside of the wrist."""
    if face in ("top", "bottom"):
        return GLOVE_DARK
    if inner(face, x) and abs(z) < 0.12:
        return GLOVE_DARK
    return GLOVE_LIGHT if c["origin"][1] + c["size"][1] - y < 0.3 else GLOVE_SHADE


def paint_thumb(face, x, y, z, c):
    if face == "bottom":
        return GLOVE_SHADE
    return GLOVE_LIGHT if face in ("top", "front") else GLOVE


def paint_trouser(face, x, y, z, c):
    """The suit's trousers: a pressed crease down the front, a break over the shoe."""
    key = k("trouser", face, x, y, z)
    ax = abs(x)
    if face == "bottom":
        return COAT_DEEP
    colour = coat_tone(face, x, y, z, key, TROUSER)
    if face == "top":
        return mix(colour, COAT_DEEP, 0.5)
    if face == "front" and abs(ax - 1.9) < 0.15:
        return mix(colour, COAT_LIGHT, 0.4)                          # the crease
    if face == "back" and abs(ax - 1.9) < 0.12:
        colour = mix(colour, COAT_LIGHT, 0.15)
    if face in ("front", "right", "left") and (2.5 < y < 3.0 or 3.5 < y < 4.0 and face == "front"):
        colour = mix(colour, COAT_SHADE, 0.45)                       # the break over the shoe
    if inner(face, x):
        colour = mix(colour, COAT_SHADE, 0.3)
    return colour


def paint_hem(face, x, y, z, c):
    if face == "top":
        return COAT_DEEP
    if face == "bottom":
        return None  # on the shoe
    key = k("hem", face, x, y, z)
    return mix(coat_tone(face, x, y, z, key, TROUSER), COAT_SHADE, 0.25)


SHOE_MID = 2.05  # |x| of the middle of each shoe


def paint_shoe(face, x, y, z, c):
    """A brown loafer's upper: the stitched apron over the top of the foot (a moccasin toe), a strap across it, a
    dark welt where it meets the cream sole, the heel counter; the arch shows dark underneath."""
    key = k("shoe", face, x, y, z)
    lx = abs(x) - SHOE_MID                                           # across the shoe from its middle
    if face == "bottom":
        return SHOE_DARK                                             # seen in the arch, between sole and heel
    if face == "top":
        if z > -2.05:
            return SHOE_SHADE                                        # under the trouser
        if abs(lx) < 1.45 and -2.6 < z:
            if abs(lx) < 0.35:
                return SHOE_DARK                                     # the strap's slot
            return mix(SHOE, SHOE_SHADE, 0.45)                       # the strap across the apron
        if 0.95 < abs(lx) < 1.45:
            return SHOE_DARK if math.floor(z * 4) % 2 == 0 else mix(SHOE, SHOE_DARK, 0.5)  # the apron's stitching
        if abs(lx) < 0.95:
            return jitter(mix(SHOE, SHOE_LIGHT, 0.55), key, 3)       # the raised apron
        return jitter(SHOE, key, 3)
    if y < 0.75:
        return SHOE_DARK                                             # the welt
    colour = mix(SHOE_SHADE, SHOE, smooth((y - 0.75) / 0.9))
    if face in ("right", "left"):
        if z > 1.1:
            colour = mix(colour, SHOE_SHADE, 0.3)                    # the heel counter
        if z < -2.4:
            colour = mix(colour, SHOE_LIGHT, 0.35)
    elif face == "back":
        colour = mix(colour, SHOE_SHADE, 0.2)
        if abs(lx) < 0.25:
            return SHOE_DARK                                         # the back seam
    elif face == "front":
        colour = mix(colour, SHOE_LIGHT, 0.35)
    return jitter(colour, key, 3)


def paint_toe(face, x, y, z, c):
    """The loafer's round toe: the apron's stitching carries on round it, its front polished."""
    key = k("toe", face, x, y, z)
    lx = abs(x) - SHOE_MID
    if face == "bottom" or y < 0.75 and face != "top":
        return SHOE_DARK
    if face == "top":
        if 0.95 < abs(lx) < 1.45:
            return SHOE_DARK if math.floor(x * 4) % 2 == 0 else mix(SHOE, SHOE_DARK, 0.5)
        return jitter(mix(SHOE, SHOE_LIGHT, 0.55 if abs(lx) < 0.95 else 0.2), key, 3)
    if face == "front":
        return jitter(mix(SHOE, SHOE_LIGHT, 0.5 if y > 1.0 else 0.2), key, 3)
    return jitter(SHOE, key, 3)


def paint_sole(face, x, y, z, c):
    """The thick cream sole and heel, darker along their bottom edge."""
    key = k("sole", face, x, y, z)
    if face == "top":
        return SOLE_LIGHT
    if face == "bottom":
        return SOLE_SHADE
    if y < c["origin"][1] + 0.2:
        return SOLE_SHADE
    if c["data"]["part"] == "heel" and face == "front" or c["data"]["part"] == "sole" and face == "back":
        return mix(SOLE, SOLE_SHADE, 0.5)                            # facing the arch
    return jitter(SOLE, key, 2)


# ------------------------------------------------------------------ the head's shapes
def round_boxes(r, shrink=0.0):
    """Half-sizes (w, h) of ROUND_STEPS centred boxes whose union is a stepped circle of radius r (corners on the
    quarter-pixel grid, less `shrink`)."""
    out = []
    for i in range(ROUND_STEPS):
        a = math.radians((i + 0.5) * 90 / ROUND_STEPS)
        out.append((round(r * math.cos(a) * 4) / 4 - shrink, round(r * math.sin(a) * 4) / 4 - shrink))
    return out


CORE_BOXES = round_boxes(CORE_R, 0.1)  # shrunk a little, so no face of the core lies in a ring's
RING_BOXES = round_boxes(RING_R)


def ring_rects(whole):
    """A ring's boxes as (x0, x1, z0, z1): all the way round, or round the sides and back only."""
    rects = []
    for w, h in RING_BOXES:
        z0 = -h if whole else max(-h, RING_OPEN_Z)
        rects.append((-w, w, z0, h))
    return rects


def chin_rects():
    """The chin's body and the bulge on its front, as ((x0, x1, z0, z1), y0, y1)."""
    y0, y1, w, front = CHIN
    return [((-w, w, front, -3.15), y0, y1),
            ((-w + 0.25, w - 0.25, front - CHIN_BULGE, front + 0.05), y0 + 0.15, y1 - 0.15)]


def in_rect(x, z, rect, margin=1e-4):
    x0, x1, z0, z1 = rect
    return x0 + margin < x < x1 - margin and z0 + margin < z < z1 - margin


def in_core(x, z):
    return any(abs(x) < w and abs(z) < h for w, h in CORE_BOXES)


# ------------------------------------------------------------------ painters: the head
def paint_core(face, x, y, z, c):
    """The blue-violet core inside the column of rings: it shows between them, and in front between the eyes."""
    if face == "top":
        return None  # inside the hat
    if face == "bottom":
        return PURPLE_DARK
    if face not in ("top", "bottom") and any(in_rect(x, z, (-w, w, -h, h)) for w, h in CORE_BOXES):
        return None  # inside another of the core's boxes
    key = k("core", face, x, y, z)
    colour = mix(PURPLE, PURPLE_DARK, 0.25)
    if face == "front" and y > 28.6:
        colour = mix(PURPLE, PURPLE_DARK, 0.15 + 0.55 * smooth((y - 28.7) / 1.4))  # between the eyes: the brim's shadow
    elif face == "back":
        colour = mix(colour, PURPLE_DARK, 0.25)
    if y > BRIM_Y - 0.5:
        colour = mix(colour, PURPLE_DARK, 0.5)
    return jitter(colour, key, 3)


def paint_ring(face, x, y, z, c):
    """One thin red ring of the head, round like a tube: lit along its top, in shadow underneath; the lit half
    glows faintly. Faces inside another of its boxes, or inside the core, are left out."""
    d = c["data"]
    y0, y1 = d["y"]
    rects, mine = d["rects"], d["index"]
    if face == "top" and y1 >= BRIM_Y - 0.01:
        return None  # against the brim
    if face in ("top", "bottom"):
        if in_core(x, z) or any(in_rect(x, z, r, -1e-4) for j, r in enumerate(rects) if j < mine):
            return None  # the core's, or an earlier box's (the same plane: only one of them may draw it)
    elif any(in_rect(x, z, r) for j, r in enumerate(rects) if j != mine):
        return None
    key = k("ring", face, x, y, z)
    if face == "top":
        colour, glow = mix(RING, RING_LIGHT, 0.35), RING_GLOW
    elif face == "bottom":
        colour, glow = RING_DEEP, 0.0
    else:
        t = (y - y0) / (y1 - y0)
        colour = mix(RING, RING_LIGHT, 0.55) if t > 0.6 else RING if t > 0.3 else RING_SHADE
        glow = RING_GLOW if t > 0.3 else 0.0
        if face == "back":
            colour = mix(colour, RING_SHADE, 0.3)
        elif face != "front":
            colour = mix(colour, RING_SHADE, 0.12)
    if y > BRIM_Y - 0.6:
        colour = mix(colour, RING_DEEP, 0.4)                         # the brim's shadow
    return lit(jitter(colour, key, 3), glow)


def paint_chin(face, x, y, z, c):
    """The chin: a big red block between the gold plates, its bulging front lit, its top in shadow."""
    part = c["data"]["part"]
    x0, x1, y0, y1, z0, z1 = box(c)
    if face == "back":
        return None  # inside the head
    key = k("chin", face, x, y, z)
    if face == "bottom":
        return RING_DEEP
    if face == "top":
        return jitter(mix(RING_SHADE, RING, 0.45), key, 3)
    if face != "front":
        return jitter(RING_SHADE if y < y0 + 0.4 else mix(RING_SHADE, RING, 0.5), key, 3)
    t = (y - y0) / (y1 - y0)
    colour = mix(RING, RING_LIGHT, 0.4) if t > 0.3 else mix(RING, RING_SHADE, 0.35)
    if part == "body":
        colour = mix(colour, RING_SHADE, 0.35)                       # the stepped edge round the bulge
    elif abs(x) > x1 - 0.3:
        colour = mix(colour, RING_SHADE, 0.25)
    return jitter(colour, key, 3)


def paint_plate(face, x, y, z, c):
    """One strip of a gold plate (painted in its bone's own frame, as if facing forward): a yellow face with a
    lighter streak, an orange edge and a dark rim, its bottom end rounded; dark where the two strips fold."""
    d = c["data"]
    lo, hi, bottom = d["lo"], d["hi"], d["bottom"]
    hw = (hi - lo) / 2
    u = abs(x) - (lo + hi) / 2                                       # across the strip, + toward the outside
    cy = bottom + hw
    if face in ("top", "bottom"):
        return None  # the brim covers its top; its bottom is rounded off
    if face in ("right", "left"):
        if y < cy:
            return None
        fold = (d["part"] == "inner") == outer(face, x)              # the two faces in the fold between the strips
        return lit(PLATE_DARK if fold or y > BRIM_Y - 0.5 else PLATE_RIM, GOLD_GLOW)
    if y < cy:
        r = math.hypot(u, y - cy)
        if r > hw:
            return None
        edge = hw - r
    else:
        edge = hw - abs(u)
    if face == "back":
        return lit(PLATE_DARK, GOLD_GLOW)
    key = k("plate", face, x, y, z)
    streak = 0.0 if d["part"] == "inner" else 0.2                    # the outer strip's is toward its outside
    if edge < 0.17:
        colour = PLATE_RIM
    elif edge < 0.38:
        colour = PLATE_SHADE
    elif abs(u - streak) < 0.22 and y > cy:
        colour = jitter(PLATE_LIGHT, key, 3)
    else:
        colour = jitter(PLATE, key, 3)
    if y > BRIM_Y - 0.6:
        colour = mix(colour, PLATE_RIM, 0.5)                         # the brim's shadow
    return lit(colour, GOLD_GLOW)


def paint_eye(face, x, y, z, c):
    """A round red eye on top of an inner plate strip, standing out of it: a dark red rim, a bright spark at its
    upper left. They glow."""
    if face == "back":
        return lit(EYE_RIM, EYE_GLOW)  # seen only where it hangs over the strip's inner edge
    if face != "front":
        return lit(RING_SHADE if face != "bottom" else RING_DEEP, EYE_GLOW)
    u, v = x - c["data"]["eye"], y - EYE_Y
    r = math.hypot(u, v)
    if math.hypot(u + 0.22, v - 0.24) < 0.15:
        colour = EYE_SPARK
    elif r > EYE_R - 0.18:
        colour = EYE_RIM
    elif r < 0.36 and v > -0.12:
        colour = mix(EYE_RED, EYE_SPARK, 0.25)
    elif v < -0.28:
        colour = mix(EYE_RED, EYE_RIM, 0.35)
    else:
        colour = EYE_RED
    return lit(colour, EYE_GLOW)


def paint_side(face, x, y, z, c):
    """A red side piece: a short drum out of the side of the head, a groove round it, and on its end a rounded rim
    round a sunken disc (set a little toward the back) with a vertical slit."""
    part = c["data"]["part"]
    if inner(face, x):
        return None  # against the head, or the layer before it
    sz = c["data"]["centre"][1]
    u, v = z - sz, y - SIDE_Y
    key = k("side", face, x, y, z)
    if not outer(face, x):                                           # round its curved side: lit from above
        if part == "groove" or face == "bottom":
            return RING_DEEP
        return jitter(mix(RING, RING_LIGHT, 0.45) if face == "top" else RING if v > -0.3 else RING_SHADE, key, 3)
    if part == "groove":
        return None  # covered by the rim
    if part == "base":
        return RING_SHADE                                            # the ledge round the groove
    r = math.hypot(u, v)
    r2 = math.hypot(u - 0.12, v)
    if r2 < 0.6:
        if abs(u - 0.12) < 0.09 and abs(v) < 0.44:
            return RING_DEEP                                         # the slit
        return jitter(mix(RING, RING_SHADE, 0.35) if v < -0.1 else RING, key, 3)
    if r2 < 0.72:
        return RING_DEEP if v < 0.1 else RING_SHADE                  # the sunken disc's edge
    if r > SIDE_R - 0.16:
        return RING_SHADE
    return jitter(mix(RING, RING_LIGHT, 0.55) if v > 0.2 and u < 0.2 else RING, key, 3)


# ------------------------------------------------------------------ painters: the hat
def hat_tone(face, y, key):
    colour = mix(HAT_SHADE, HAT, smooth((y - 31.0) / 4.0))
    if face == "top":
        colour = mix(colour, HAT_LIGHT, 0.45)
    elif face == "bottom":
        colour = HAT_DEEP
    elif face == "back":
        colour = mix(colour, HAT_SHADE, 0.2)
    return jitter(colour, key, 3)


def paint_brim(face, x, y, z, c):
    """The bowler's brim: a bound edge, darker where the crown shades it, dark underneath."""
    key = k("brim", face, x, y, z)
    x0, x1, _, _, z0, z1 = box(c)
    if face == "bottom":
        return jitter(HAT_DEEP, key, 2)
    if face == "top":
        edge = min(x - x0, x1 - x, z - z0, z1 - z)
        if edge < 0.3:
            return HAT_LIGHT                                         # the binding
        return mix(hat_tone(face, y, key), HAT_SHADE, 0.5 * smooth((1.6 - edge) / 1.2))
    return HAT_LIGHT if y > c["origin"][1] + 0.35 else HAT_SHADE


def paint_crown(face, x, y, z, c):
    """The bowler's rounded crown, with a deep maroon band and a small bow on its left."""
    key = k("crown", face, x, y, z)
    part = c["data"]["part"]
    if face == "bottom":
        return None  # on the brim, or on the layer below
    colour = hat_tone(face, y, key)
    if part == "crown" and face != "top":
        band_top = c["origin"][1] + 0.8
        if y < band_top:
            if y > band_top - 0.15:
                return HATBAND_DARK
            band = jitter(HATBAND, key, 2)
            if face == "left" and x > 0 and 0.6 < z < 2.6:           # the bow, on the band's left side
                return mix(HATBAND, HAT_LIGHT, 0.45) if abs(z - 1.6) > 0.35 else HATBAND_DARK
            return band
        if face == "front" and -2.6 < x < -1.0:
            colour = mix(colour, HAT_LIGHT, 0.3)                     # the felt's sheen
    return colour


# ------------------------------------------------------------------ painters: the cane
def paint_cane(face, x, y, z, c):
    """The cane's slim red-brown shaft: lit down one side like a round stick, a streaky grain."""
    if face == "top":
        return None  # in the fist
    if face == "bottom":
        return CANE_DARK
    key = ("cane", face, round(y * 1.5))                             # streaks along it
    lead = face_ab(face, x, y, z)[0] < (c["origin"][0] + c["size"][0] / 2 if face in ("front", "back") else 0.0)
    colour = {"front": CANE, "right": CANE_SHADE, "left": CANE_LIGHT, "back": CANE_DARK}[face]
    if lead and face == "front":
        colour = mix(colour, CANE_LIGHT, 0.5)
    return jitter(colour, key, 6)


def paint_ferrule(face, x, y, z, c):
    if face == "bottom":
        return GOLD_DARK
    return GOLD_SHADE if face in ("back", "right") else GOLD


def paint_handle(face, x, y, z, c):
    """The cane's red handle, the same wood as the shaft (a segment: local top is the outside of the bend)."""
    key = k("handle", face, x, y, z)
    if face in ("front", "back"):
        return CANE_SHADE
    colour = {"top": mix(CANE, CANE_LIGHT, 0.5), "bottom": CANE_SHADE, "right": CANE, "left": CANE}[face]
    return jitter(colour, key, 4)


# ------------------------------------------------------------------ the model
def arm_bones(side, sign):
    """Upper arm (shoulder pivot) -> forearm (elbow) -> hand (wrist), as King Crimson's: the coat's sleeve and
    shoulder, a turned cuff, a purple gloved fist with its thumb."""
    def m(cubes):
        return cubes if sign < 0 else [mirror_x(c) for c in cubes]
    return [
        {"name": f"{side}_arm", "parent": "body", "pivot": [5 * sign, 22, 0], "cubes": m([
            cube(paint_sleeve, [-8, 18, -2], [4, 6, 4]),
            cube(paint_shoulder, [-8.3, 22.25, -2.3], [4.6, 2.0, 4.6]),
        ])},
        {"name": f"{side}_forearm", "parent": f"{side}_arm", "pivot": [6 * sign, 18, 0], "cubes": m([
            cube(paint_sleeve, [-8, 15, -2], [4, 3, 4]),
        ] + [cube(paint_arm_ring, [-8 - ARM_RING_OUT, y0, -2 - ARM_RING_OUT],
                  [4 + 2 * ARM_RING_OUT, ARM_RING_H, 4 + 2 * ARM_RING_OUT], hd={"front": HD, "back": HD, "right": HD})
             for y0 in ARM_RINGS])},
        {"name": f"{side}_hand", "parent": f"{side}_forearm", "pivot": [6 * sign, 15, 0], "cubes": m([
            cube(paint_glove, [-8, 12, -2], [4, 3, 4], hd={"right": 8}),  # its back: the diamonds
            cube(paint_glove_cuff, [-8.15, 14.2, -2.15], [4.3, 0.9, 4.3]),
            cube(paint_thumb, [-4.7, 12.7, -2.55], [0.95, 1.35, 0.8]),
        ])},
    ]


def leg_bones(side, sign):
    """Thigh (hip pivot) -> shin (knee): the suit's trousers, a break over the brown loafer on its cream sole and
    heel (the arch between them open)."""
    def m(cubes):
        return cubes if sign < 0 else [mirror_x(c) for c in cubes]
    return [
        {"name": f"{side}_leg", "parent": "root", "pivot": [1.9 * sign, 12, 0], "cubes": m([
            cube(paint_trouser, [-3.9, 6, -2], [4, 6, 4]),
        ])},
        {"name": f"{side}_shin", "parent": f"{side}_leg", "pivot": [1.9 * sign, 6, 0], "cubes": m([
            cube(paint_trouser, [-3.9, 0.5, -2], [4, 5.5, 4]),
            cube(paint_hem, [-4.0, 1.75, -2.1], [4.2, 0.85, 4.2]),
            cube(paint_shoe, [-4.15, 0.5, -3.4], [4.2, 1.35, 5.6]),
            cube(paint_toe, [-3.85, 0.5, -3.95], [3.6, 1.0, 0.6]),
            cube(paint_sole, [-4.25, 0, -4.05], [4.35, 0.5, 4.1], part="sole"),
            cube(paint_sole, [-4.2, 0, 0.8], [4.3, 0.55, 1.5], part="heel"),
        ])},
    ]


def disc_slabs(painter, centre, r, x_from, depth, axis, part, hd_face):
    """A stepped round disc: on the front (axis "z": centre (x, y), standing out toward -z from z=x_from) or on a
    side (axis "x": centre (y, z), standing out toward -x from x=x_from)."""
    out = []
    for w, h in circle_slabs(r):
        if axis == "z":
            cx, cy = centre
            out.append(cube(painter, [cx - w, cy - h, x_from - depth], [2 * w, 2 * h, depth], {hd_face: HD},
                            part=part, centre=centre))
        else:
            cy, cz = centre
            out.append(cube(painter, [x_from - depth, cy - h, cz - w], [depth, 2 * h, 2 * w], {hd_face: HD},
                            part=part, centre=centre))
    return out


# ------------------------------------------------------------------ the gold plates' places
def head_obstacles():
    """The column's and the chin's boxes, as (x0, x1, z0, z1): what the plates must stand clear of."""
    rects = [(-w, w, -h, h) for w, h in CORE_BOXES]
    for _, _, whole in RINGS:
        rects += ring_rects(whole)
    return rects + [r for r, _, _ in chin_rects()]


def outline_points(rects, step=0.05):
    pts = []
    for x0, x1, z0, z1 in rects:
        for a in np.arange(x0, x1 + 1e-9, step):
            pts += [(a, z0), (a, z1)]
        for b in np.arange(z0, z1 + 1e-9, step):
            pts += [(x0, b), (x1, b)]
    return np.array(pts)


def plate_strips(side, place):
    """Each strip of a plate whose inner back corner is at place = (|x|, z): (back inner corner, across, out of its
    face, width), in the head's x/z."""
    s = -1 if side == "right" else 1
    strips, start = [], np.array([s * place[0], place[1]])
    for turn, width in zip(PLATE_TURN, PLATE_WIDTHS[side]):
        a = math.radians(turn)
        across, out = np.array([s * math.cos(a), math.sin(a)]), np.array([s * math.sin(a), -math.cos(a)])
        strips.append((start, across, out, width))
        start = start + width * across
    return strips


def clearance(strip, pts):
    """How far behind the strip's back the nearest of the head's outline points is (over the strip's width)."""
    start, across, out, width = strip
    d = pts - start
    lateral = d @ across
    near = (lateral > -0.02) & (lateral < width + 0.02)
    return float(-(d[near] @ out).max()) if near.any() else math.inf


def place_plate(side, pts):
    """Where a plate's inner back corner goes, (|x|, z), so that both strips stand PLATE_GAP clear of the head: the
    fold between them where the two strips' lines round the head meet."""
    def inner_z(x):
        z1 = -3.0
        for _ in range(60):
            strip = plate_strips(side, (x, z1))[0]
            need = (PLATE_GAP - clearance(strip, pts)) / -strip[2][1]
            z1 -= need
            if abs(need) < 1e-6:
                break
        return z1

    lo, hi = 0.8, 3.0                                                # the outer strip clears more the further out
    for _ in range(40):
        x = (lo + hi) / 2
        if clearance(plate_strips(side, (x, inner_z(x)))[1], pts) < PLATE_GAP:
            lo = x
        else:
            hi = x
    return round(hi, 3), round(inner_z(hi), 3)


def plate_bones(side, place):
    """A plate: its inner strip (with the eye) a bone turned round its inner back corner, its outer strip a child
    bone turned further round the fold between them."""
    s = -1 if side == "right" else 1
    x1, z1 = place
    w1, w2 = PLATE_WIDTHS[side]
    t = PLATE_THICK

    def strip(lo, hi, bottom, part):
        return cube(paint_plate, [min(s * lo, s * hi), bottom, z1 - t], [hi - lo, BRIM_Y - bottom, t], {"front": HD},
                    part=part, lo=lo, hi=hi, bottom=bottom)

    inner_cubes = [strip(x1, x1 + w1, PLATE_BOTTOMS[0], "inner")]
    eye_x = s * (x1 + EYE_IN)
    front = z1 - t
    for r, z_out, back in ((EYE_R, front - EYE_OUT, z1 - 0.05), (0.48, front - EYE_OUT - 0.1, z1 - 0.1)):
        for w, h in circle_slabs(r):
            inner_cubes.append(cube(paint_eye, [eye_x - w, EYE_Y - h, z_out], [2 * w, 2 * h, back - z_out],
                                    {"front": HD}, eye=eye_x))
    a1, a2 = PLATE_TURN
    return [
        {"name": f"{side}_plate", "parent": "head", "pivot": [s * x1, 27.0, z1], "rotation": [0, -s * a1, 0],
         "cubes": inner_cubes},
        {"name": f"{side}_plate_outer", "parent": f"{side}_plate", "pivot": [s * (x1 + w1), 27.0, z1],
         "rotation": [0, -s * (a2 - a1), 0],
         "cubes": [strip(x1 + w1, x1 + w1 + w2, PLATE_BOTTOMS[1], "outer")]},
    ]


def plate_places():
    pts = outline_points(head_obstacles())
    return {side: place_plate(side, pts) for side in ("right", "left")}


def side_piece_z(places):
    """The side pieces sit just behind the plates' outer ends (the further back of the two)."""
    ends = []
    for side, place in places.items():
        start, across, _, width = plate_strips(side, place)[-1]
        ends.append((start + width * across)[1])
    return round(max(ends) + SIDE_R + 0.12, 3)


def build_bones():
    bones = [{"name": "root", "pivot": [0, 0, 0], "cubes": []}]

    # ---- the body: the coat over the torso, two brooches at the waist
    body = [cube(paint_torso, [-4, 12, -2], [8, 12, 4])]
    for sign in (-1, 1):
        cx = BROOCH_X * sign
        body.append(cube(paint_brooch_sun, [cx - SUN_R, BROOCH_Y - SUN_R, -2.25], [2 * SUN_R, 2 * SUN_R, 0.25],
                         {"front": HD}))
        for r, depth in ((GEM_R, 0.35), (0.65, 0.6)):
            for w, h in circle_slabs(r):
                body.append(cube(paint_gem, [cx - w, BROOCH_Y - h, -2.25 - depth], [2 * w, 2 * h, depth],
                                 {"front": HD}))
    bones.append({"name": "body", "parent": "root", "pivot": [0, 12, 0], "cubes": body})

    # ---- the jacket below the waist: two front panels (each wrapping round the outside of its thigh) and a back
    # panel, hung from the waist and flaring out to the hips, so the legs have room
    for side, sign in (("right", -1), ("left", 1)):
        panel = [cube(paint_skirt, [-4.35, SKIRT_FRONT, -2.6], [4.3, SKIRT_TOP - SKIRT_FRONT, 0.5], part="front"),
                 cube(paint_skirt, [-4.45, SKIRT_FRONT, -2.6], [0.5, SKIRT_TOP - SKIRT_FRONT, 5.2], part="side")]
        if sign > 0:
            panel = [mirror_x(c) for c in panel]
        bones.append({"name": f"{side}_coat", "parent": "body", "pivot": [2.2 * sign, SKIRT_TOP, -2.35],
                      "rotation": [-6, 0, -5 * sign], "cubes": panel})
    bones.append({"name": "coat_back", "parent": "body", "pivot": [0, SKIRT_TOP, 2.35], "rotation": [6, 0, 0],
                  "cubes": [cube(paint_skirt, [-4.45, SKIRT_BACK, 2.1], [8.9, SKIRT_TOP - SKIRT_BACK, 0.5],
                                 part="back")]})

    # ---- the scarf: a thick wrap over the shoulders, a roll under it, the knot, and its two ends
    bones.append({"name": "scarf", "parent": "body", "pivot": [0, 23, 0], "cubes": [
        cube(paint_scarf, [-4.75, 21.75, -3.25], [9.5, 3.0, 6.5],
             {"front": HD, "back": HD, "right": HD, "left": HD}, part="wrap"),
        cube(paint_scarf, [-4.45, 21.0, -2.95], [8.9, 0.75, 5.9],
             {"front": HD, "back": HD, "right": HD, "left": HD}, part="roll"),
        cube(paint_knot, [-1.4, 20.4, -3.95], [2.8, 2.8, 0.75], {"front": HD, "right": HD, "left": HD}),
    ]})
    bones.append(segment("scarf_end_right", (-1.55, 21.0, -3.35), (-2.45, 16.0, -2.75), 3.0, 0.55, paint_scarf_end,
                         normal=(0, 0, -1), hd={"top": HD}, parent="scarf"))
    bones.append(segment("scarf_end_left", (1.45, 20.9, -3.35), (2.25, 18.1, -2.85), 2.4, 0.55, paint_scarf_end,
                         normal=(0, 0, -1), hd={"top": HD}, parent="scarf"))

    # ---- the head: a round column of thin red rings round a blue-violet core; in front the face: the three bars
    # across it, the chin under them, a gold plate folded round each front corner (bones of their own) with a round
    # red eye on its top; red side pieces just behind the plates
    head = [cube(paint_core, [-w, SCARF_TOP + 0.05, -h], [2 * w, 31.5 - SCARF_TOP - 0.05, 2 * h])
            for w, h in CORE_BOXES]
    head.append(cube(paint_core, [-2.5, 23.8, -2.5], [5.0, SCARF_TOP + 0.25 - 23.8, 5.0], part="neck"))  # in the scarf
    for y0, h, whole in RINGS:
        rects = ring_rects(whole)
        for i, (x0, x1, z0, z1) in enumerate(rects):
            head.append(cube(paint_ring, [x0, y0, z0], [x1 - x0, h, z1 - z0],
                             {"front": HD, "back": HD, "right": HD, "left": HD}, y=(y0, y0 + h), rects=rects, index=i))
    for part, ((x0, x1, z0, z1), y0, y1) in zip(("body", "bulge"), chin_rects()):
        head.append(cube(paint_chin, [x0, y0, z0], [x1 - x0, y1 - y0, z1 - z0], {"front": HD}, part=part))
    places = plate_places()
    side_z = side_piece_z(places)
    side, x_from = [], -SIDE_FROM
    for r, depth, part in zip((SIDE_R, SIDE_GROOVE_R, SIDE_R), SIDE_DEPTHS, ("base", "groove", "rim")):
        side += disc_slabs(paint_side, (SIDE_Y, side_z), r, x_from, depth, "x", part, "right")
        x_from -= depth
    head += side + [mirror_x(c) for c in side]
    bones.append({"name": "head", "parent": "body", "pivot": [0, 24, 0], "cubes": head})
    for side_name, place in places.items():
        bones += plate_bones(side_name, place)

    # ---- the bowler (its own bone, so it can be tipped)
    bones.append({"name": "hat", "parent": "head", "pivot": [0, BRIM_Y, 0], "cubes": [
        cube(paint_brim, [-6.25, BRIM_Y, -6.25], [12.5, 0.75, 12.5], part="brim"),
        *both(cube(paint_brim, [-6.55, BRIM_Y + 0.4, -5.25], [0.8, 0.85, 10.5], part="curl")),  # rolled up at the sides
        cube(paint_crown, [-4.4, BRIM_Y + 0.75, -4.4], [8.8, 3.0, 8.8], part="crown"),
        cube(paint_crown, [-3.95, BRIM_Y + 3.75, -3.95], [7.9, 0.7, 7.9], part="dome"),
        cube(paint_crown, [-3.2, BRIM_Y + 4.45, -3.2], [6.4, 0.5, 6.4], part="dome"),
        cube(paint_crown, [-2.1, BRIM_Y + 4.95, -2.1], [4.2, 0.3, 4.2], part="dome"),
    ]})

    bones += arm_bones("right", -1) + arm_bones("left", 1)

    # ---- the cane, in the left fist: a bone of its own, tipped forward and out; its handle pieces are its children
    gx, gy, gz = CANE_GRIP
    bones.append({"name": "cane", "parent": "left_hand", "pivot": [gx, gy, gz], "rotation": list(CANE_TILT), "cubes": [
        cube(paint_cane, [gx - 0.375, -0.2, gz - 0.375], [0.75, gy - 0.8 + 0.2, 0.75]),
        cube(paint_ferrule, [gx - 0.45, -0.2, gz - 0.45], [0.9, 0.85, 0.9]),
    ]})
    # the handle: bent over from the shaft's top into the fist, straight through it, its end turned down behind the
    # little finger
    bend = bezier([(gx, gy - 1.0, gz), (gx, gy, gz), (gx, gy, gz), (gx, gy, gz + 1.1)], 4)
    tail = bezier([(gx, gy, 2.0), (gx, gy, 2.75), (gx, gy - 0.15, 3.05), (gx, gy - 0.75, 3.0)], 4)
    handle = bend + tail
    for i in range(len(handle) - 1):
        bones.append(segment(f"cane_crook_{i}", handle[i], handle[i + 1], 0.75, 0.75, paint_handle,
                             normal=(1, 0, 0), overlap=0.3, parent="cane"))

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
    regions.sort(key=lambda r: -len(r[2]))
    for width, height in TEX_SIZES:
        packed = pack(regions, width, height)
        if packed:
            break
    else:
        raise AssertionError("texture is full")
    places, used = packed
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    pixels, glow_pixels = img.load(), glow.load()
    for (c, face, rows), (x, y) in zip(regions, places):
        for r, row in enumerate(rows):
            for col, colour in enumerate(row):
                if colour is not None:
                    pixels[x + col, y + r] = tuple(colour) + (255,)
                    strength = glow_of(colour)
                    if strength > 0:
                        glow_pixels[x + col, y + r] = tuple(colour) + (round(255 * strength),)
        c["uv"][FACE_JSON[face]] = {"uv": [x, y], "uv_size": [len(rows[0]), len(rows)]}
    print(f"texture {width}x{height}: {len(regions)} faces, {used} of {height} rows used")
    return img, glow


def build_geo(bones, tex):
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
                "texture_width": tex.width,
                "texture_height": tex.height,
                "visible_bounds_width": 3,
                "visible_bounds_height": 3.5,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": out_bones,
        }],
    }


# ------------------------------------------------------------------ checks
def cane_tip(bones, pose=None):
    gx, _, gz = CANE_GRIP
    return world_point(bones, "cane", [gx, -0.2, gz], pose)


def crook_end(bones, pose=None):
    last = [b for b in bones if b["name"].startswith("cane_crook_")][-1]
    c = last["cubes"][0]
    return world_point(bones, last["name"], [last["pivot"][0], last["pivot"][1],
                                             c["data"]["start_z"] + c["data"]["length"]], pose)


def check(bones):
    """The cane stands on the ground beside the left shoe, its handle comes out behind the fist's little finger, every right
    limb bone has its left twin."""
    tip = cane_tip(bones)
    assert -0.6 < tip[1] < 0.6, ("the cane's tip isn't on the ground", tip)
    assert tip[0] > 4.5, ("the cane's tip is in the left shoe", tip)
    end = crook_end(bones)
    assert end[2] > 2.4 and 11.5 < end[1] < 13.2, ("the handle doesn't come out behind the little finger", end)
    print(f"cane tip at {np.round(tip, 2)}, the handle ends at {np.round(end, 2)}")
    pts = outline_points(head_obstacles())
    for side, place in plate_places().items():
        s = -1 if side == "right" else 1
        strips = plate_strips(side, place)
        start, across, _, width = strips[-1]
        want = start + width * across
        got = world_point(bones, f"{side}_plate_outer", [s * (place[0] + sum(PLATE_WIDTHS[side])), 27.0, place[1]])
        assert abs(got[0] - want[0]) < 0.01 and abs(got[2] - want[1]) < 0.01, ("a plate turns the wrong way", side,
                                                                              got, want)
        gaps = [clearance(st, pts) for st in strips]
        assert min(gaps) > PLATE_GAP - 0.01, ("a plate is in the head", side, gaps)
        print(f"{side} plate: inner corner {place}, outer end at ({got[0]:.2f}, {got[2]:.2f}), "
              f"gaps {[round(g, 3) for g in gaps]}")
    names = {b["name"] for b in bones}
    for b in bones:
        if b["name"].startswith("right_"):
            assert b["name"].replace("right_", "left_") in names, ("no left twin for", b["name"])
    print("checks passed")


# ------------------------------------------------------------------ preview poses
def lean_pose():
    """The reference's stance (the colour page): leaning a little on the cane planted out to its left, the right
    arm hanging loose, the head tipped down and turned a little, weight on the right leg."""
    return {
        "body": {"rotation": [5, 4, 2]},
        "head": {"rotation": [10, -8, -3]},
        "right_arm": {"rotation": [-4, 0, 4]},
        "right_forearm": {"rotation": [-10, 0, 0]},
        "left_arm": {"rotation": [-14, 0, -10]},
        "left_forearm": {"rotation": [-16, 0, 0]},
        "left_hand": {"rotation": [8, 0, 0]},
        "right_leg": {"rotation": [0, 0, 3]},
        "left_leg": {"rotation": [-6, -8, -4]},
        "left_shin": {"rotation": [6, 0, 0]},
        "right_coat": {"rotation": [0, 0, 2]},
        "left_coat": {"rotation": [-5, 0, -3]},
        "scarf_end_right": {"rotation": [-4, 0, 0]},
    }


def plant_cane(bones, pose, target=(8.2, 0.0, -0.8)):
    """The cane's extra turn (x, z degrees), and as little extra bend of the left wrist (x) as it needs, in a pose
    that stands its tip on the ground as near `target` as it reaches, found by a grid search. (The cane's pivot is in
    front of the fist, where the handle bends into the shaft, so the wrist's bend raises or lowers it.)"""
    hand = pose.get("left_hand", {"rotation": [0, 0, 0]})["rotation"]
    best = None
    for hx in range(-30, 31, 3):
        for rx in range(-30, 61, 2):
            for rz in range(-30, 31, 2):
                tried = dict(pose, cane={"rotation": [rx, 0, rz]},
                             left_hand={"rotation": [hand[0] + hx, hand[1], hand[2]]})
                tip = cane_tip(bones, tried)
                miss = abs(float(tip[1]) - target[1])                # on the ground
                score = miss + 0.15 * float(np.hypot(tip[0] - target[0], tip[2] - target[2])) + 0.004 * abs(hx)
                if best is None or score < best[0]:
                    best = (score, miss, hx, rx, rz, tip)
    _, miss, hx, rx, rz, tip = best
    assert miss < 0.3 and tip[0] > 4.5, ("the cane can't reach the ground beside the shoe", miss, tip)
    return dict(pose, cane={"rotation": [rx, 0, rz]}, left_hand={"rotation": [hand[0] + hx, hand[1], hand[2]]})


# ------------------------------------------------------------------ animations
# What the game plays (StandEntity): summon (0.4 s, EMERGE_TICKS), then greet once (StandType.greeting: it finishes
# tipping its hat and lowers the hand, ending on the idle's first frame), idle (loop), unsummon (0.3 s, RETRACT_TICKS,
# held), block (loop) and the basic attack's three blows (CaneStrikes, at most ATTACK_TICKS each, starting and ending
# on the idle's first frame). The idle starts from the plain stance because the game starts it over after every blow
# and every block. Every animation moves the same bones and channels (MOVING). Values are offsets from the geo's own
# rotations, as GeckoLib adds them. Rotation signs (as King Crimson's): -x swings an arm or leg forward/up, a forearm
# -x bends up, a shin +x bends the knee; +z lifts the right arm outward (-z the left); +x tips the head (and the hat)
# forward, or leans the body forward; +y turns the body toward its right (its left shoulder forward).
ANIM_STEP = 0.025
IDLE_STEP = 0.05
EVENT_EVERY = 10.0            # one idle event every 10 s, in turn: the cane taps, the hat tip (the user's ask: 6 was
IDLE_LENGTH = 2 * EVENT_EVERY  # too often)
BREATH = IDLE_LENGTH / 7      # one bob and breath, a whole number of them in the loop
CANE_TAP_AT = EVENT_EVERY / 2 - 0.7   # the cane taps, about 5 s in
HAT_TIP_AT = 1.5 * EVENT_EVERY - 1.4  # the hat tip, about 15 s in
SUMMON_LENGTH = 0.4
GREET_LENGTH = 1.6
UNSUMMON_LENGTH = 0.3
# the basic attack (CaneStrikes): each blow's length and when its hit lands (its hit delay: 3, 3 and 5 ticks)
ATTACKS = {"cane1": 0.4, "cane2": 0.4, "cane3": 0.45}
ATTACK_HITS = {"cane1": 0.15, "cane2": 0.15, "cane3": 0.25}
CANE_SHAFT = CANE_GRIP[1] + 0.2                  # grip to tip
CANE_TIP = (CANE_GRIP[0], -0.2, CANE_GRIP[2])    # the ferrule's end, in the cane's frame
MOVING = {
    "root": ("rotation", "position"),
    "body": ("rotation",), "head": ("rotation",), "hat": ("rotation", "position"),
    "right_arm": ("rotation",), "right_forearm": ("rotation",), "right_hand": ("rotation",),
    "left_arm": ("rotation",), "left_forearm": ("rotation",), "left_hand": ("rotation",), "cane": ("rotation",),
    "right_leg": ("rotation",), "right_shin": ("rotation",), "left_leg": ("rotation",), "left_shin": ("rotation",),
    "right_coat": ("rotation",), "left_coat": ("rotation",), "coat_back": ("rotation",),
    "scarf_end_right": ("rotation",), "scarf_end_left": ("rotation",),
}
BRIM_R = 6.25                                  # the brim, painted round
BRIM_GRIP = (-4.85, BRIM_Y - 0.1, -2.8)         # where the right hand takes it: from underneath, near its edge, 60
                                               # degrees round from the front (hat's frame). The shoulder is under
                                               # the 12.5 px brim, so the arm can't come round it to pinch its edge
PINCH = 0.45                                   # how far the hand may close over the brim's edge
# what must stay out of the hat, as boxes (x0, x1, y0, y1, z0, z1) in their bone's own frame: the right hand (with
# its cuff and thumb) and forearm (with its cuff)
ARM_BOXES = {"right_hand": [(-8.15, -3.85, 12.0, 15.1, -2.15, 2.15), (-4.7, -3.75, 12.7, 14.05, -2.55, -1.75)],
             "right_forearm": [(-8.4, -3.6, 15.0, 18.0, -2.4, 2.4)]}
# and what they must stay out of: the crown and its dome (hat's frame), the head with its plates, eyes and side pieces
# (head's frame); the brim is a round plate they may only pinch
CROWN_BOXES = [(-4.4, 4.4, BRIM_Y + 0.75, BRIM_Y + 3.75, -4.4, 4.4), (-3.95, 3.95, BRIM_Y + 3.75, BRIM_Y + 4.45, -3.95, 3.95),
               (-3.2, 3.2, BRIM_Y + 4.45, BRIM_Y + 4.95, -3.2, 3.2), (-2.1, 2.1, BRIM_Y + 4.95, BRIM_Y + 5.25, -2.1, 2.1)]
HEAD_BOXES = [(-4.6, 4.6, 24.8, BRIM_Y, -4.75, 3.95)]


def rest_pose():
    return {bone: {ch: [0.0, 0.0, 0.0] for ch in channels} for bone, channels in MOVING.items()}


def posed(changes, base=None):
    """The rest pose (or `base`) with some bones changed."""
    pose = {b: {c: list(v) for c, v in ch.items()} for b, ch in (base or rest_pose()).items()}
    for bone, channels in changes.items():
        pose[bone].update({c: list(v) for c, v in channels.items()})
    return pose


def offset(base, changes):
    """`base` with each change added to it."""
    pose = posed({}, base)
    for bone, channels in changes.items():
        for ch, v in channels.items():
            pose[bone][ch] = [a + b for a, b in zip(pose[bone][ch], v)]
    return pose


def blend_pose(a, b, w):
    return {bone: {ch: [x + (y - x) * w for x, y in zip(a[bone][ch], b[bone][ch])] for ch in a[bone]} for bone in a}


def added(base, *poses):
    """`base` plus every pose's change from it."""
    return {b: {c: [v + sum(p[b][c][i] - v for p in poses) for i, v in enumerate(vals)] for c, vals in ch.items()}
            for b, ch in base.items()}


def timeline(keys):
    """A pose function through (time, pose) keys, eased in and out between them."""
    def pose_at(t):
        for (t0, a), (t1, b) in zip(keys, keys[1:]):
            if t <= t1:
                w = (t - t0) / (t1 - t0)
                return blend_pose(a, b, w * w * (3 - 2 * w))
        return keys[-1][1]
    return pose_at


# how far the joints an arm solve turns may go (degrees, as offsets from the geo's rest): an elbow only bends one way
# and a wrist only so far
JOINT_LIMITS = {("right_forearm", 0): (-140.0, 0.0), ("right_hand", 0): (-70.0, 70.0), ("right_hand", 1): (-70.0, 70.0),
                ("right_hand", 2): (-60.0, 60.0), ("cane", 0): (0.0, 70.0), ("cane", 2): (-20.0, 45.0)}


def solve(bones, base, variables, goals, reg=0.0005, tries=()):
    """`base` with the rotation axes in `variables` ((bone, axis) pairs) turned so each goal's point (bone, local
    point, target, weight) lands on its target; a small pull toward where they started keeps the joints natural.
    `tries` are more starting points (offsets of the variables from base's), the best result kept."""
    from scipy.optimize import minimize
    start = [base[b]["rotation"][i] for b, i in variables]

    def pose_of(v):
        pose = posed({}, base)
        for (b, i), a in zip(variables, v):
            pose[b]["rotation"][i] = float(a)
        return pose

    def cost(v):
        mats = geo_preview._bone_matrices(bones, pose_of(v))
        err = 0.0
        for bone, local, target, weight in goals:
            m = mats[bone] @ np.array([-local[0] / 16.0, local[1] / 16.0, local[2] / 16.0, 1.0])
            got = np.array([-m[0] * 16.0, m[1] * 16.0, m[2] * 16.0])
            err += weight * float(np.sum((got - np.asarray(target)) ** 2))
        bent = sum(max(0.0, a - hi) ** 2 + max(0.0, lo - a) ** 2
                   for (b, i), a in zip(variables, v) for lo, hi in [JOINT_LIMITS.get((b.replace("left_", "right_"), i),
                                                                                       (-999, 999))])
        return err + reg * sum((a - s) ** 2 for a, s in zip(v, start)) + bent
    best = None
    for guess in [start] + [[s + o for s, o in zip(start, t)] for t in tries]:
        result = minimize(cost, guess, method="Powell", options={"xtol": 1e-3, "ftol": 1e-7, "maxfev": 20000})
        if best is None or result.fun < best.fun:
            best = result
    pose = pose_of(best.x)
    for bone, local, target, _ in goals:
        miss = float(np.linalg.norm(world_point(bones, bone, local, pose) - np.asarray(target)))
        assert miss < 0.6, ("a pose can't reach its goal", bone, target, miss)
    return pose


def box_points(box, n=5):
    """Points over a box's surface (n per edge), as an (N, 3) array."""
    x0, x1, y0, y1, z0, z1 = box
    g = np.linspace(0.0, 1.0, n)
    pts = [(x, y, z) for x in np.linspace(x0, x1, n) for y in np.linspace(y0, y1, n) for z in np.linspace(z0, z1, n)
           if min(abs(x - x0), abs(x - x1)) < 1e-9 or min(abs(y - y0), abs(y - y1)) < 1e-9
           or min(abs(z - z0), abs(z - z1)) < 1e-9]
    del g
    return np.array(pts)


ARM_POINTS = {bone: np.vstack([box_points(b) for b in boxes]) for bone, boxes in ARM_BOXES.items()}
# the left arm is the right's mirror; the cane a line of points from the fist to the ferrule (it may not even touch
# the brim)
LEFT_ARM_POINTS = {bone.replace("right_", "left_"): pts * [-1, 1, 1] for bone, pts in ARM_POINTS.items()}
CANE_POINTS = np.array([[CANE_GRIP[0], y, CANE_GRIP[2]] for y in np.linspace(CANE_GRIP[1] - 1.0, -0.2, 14)])


def to_frame(mats, bone, points, frame):
    """Points given in one bone's own frame (Bedrock px), in another bone's own frame."""
    g = np.c_[-points[:, 0] / 16.0, points[:, 1] / 16.0, points[:, 2] / 16.0, np.ones(len(points))]
    local = (np.linalg.inv(mats[frame]) @ mats[bone] @ g.T).T
    return np.c_[-local[:, 0] * 16.0, local[:, 1] * 16.0, local[:, 2] * 16.0]


def depth_in_box(pts, box):
    """How deep each point is inside the box (0 outside)."""
    x0, x1, y0, y1, z0, z1 = box
    d = np.min(np.c_[pts[:, 0] - x0, x1 - pts[:, 0], pts[:, 1] - y0, y1 - pts[:, 1], pts[:, 2] - z0, z1 - pts[:, 2]],
               axis=1)
    return np.maximum(d, 0.0)


def hat_overlap(mats, parts=None):
    """How deep the right hand and forearm (or `parts`: (bone, points, pinch) each) are in the crown or the head, and
    past a pinch into the brim: the worst point's depth and the sum of the squares."""
    worst, total = 0.0, 0.0
    for bone, pts, pinch in parts or [(bone, pts, PINCH) for bone, pts in ARM_POINTS.items()]:
        in_hat = to_frame(mats, bone, pts, "hat")
        in_head = to_frame(mats, bone, pts, "head")
        depths = [depth_in_box(in_hat, box) for box in CROWN_BOXES] + [depth_in_box(in_head, box) for box in HEAD_BOXES]
        r = np.hypot(in_hat[:, 0], in_hat[:, 2])
        brim = np.minimum(np.minimum(BRIM_R - r, in_hat[:, 1] - BRIM_Y), BRIM_Y + 0.75 - in_hat[:, 1])
        depths.append(np.maximum(brim - pinch, 0.0))
        for d in depths:
            worst = max(worst, float(d.max()))
            total += float(np.sum(d ** 2))
    return worst, total


# both arms and the cane, none of which may go into the hat or the head in a blow (the fists can't even pinch the brim)
EVERYTHING = [(bone, pts, 0.0) for bone, pts in {**ARM_POINTS, **LEFT_ARM_POINTS}.items()] + [("cane", CANE_POINTS, 0.0)]


def spline(keys):
    """A pose function through (time, pose) or (time, pose, "stop") keys that moves on through each key (Catmull-Rom),
    except at the ends and at "stop" keys, where it comes to rest: a blow swings through its hit instead of stopping
    dead on every key."""
    ts = [k[0] for k in keys]
    poses = [k[1] for k in keys]
    stops = [len(k) > 2 or i in (0, len(keys) - 1) for i, k in enumerate(keys)]

    def slope(i, bone, ch, c):
        if stops[i]:
            return 0.0
        return (poses[i + 1][bone][ch][c] - poses[i - 1][bone][ch][c]) / (ts[i + 1] - ts[i - 1])

    def pose_at(t):
        t = min(max(t, ts[0]), ts[-1])
        i = max(j for j in range(len(ts) - 1) if ts[j] <= t) if t < ts[-1] else len(ts) - 2
        h = ts[i + 1] - ts[i]
        s = (t - ts[i]) / h
        h00, h10, h01, h11 = 2 * s ** 3 - 3 * s ** 2 + 1, s ** 3 - 2 * s ** 2 + s, -2 * s ** 3 + 3 * s ** 2, s ** 3 - s ** 2
        a, b = poses[i], poses[i + 1]
        return {bone: {ch: [h00 * a[bone][ch][c] + h10 * h * slope(i, bone, ch, c) + h01 * b[bone][ch][c]
                            + h11 * h * slope(i + 1, bone, ch, c) for c in range(3)] for ch in a[bone]} for bone in a}
    return pose_at


LEFT_ARM = [("left_arm", 0), ("left_arm", 1), ("left_arm", 2), ("left_forearm", 0),
            ("left_hand", 0), ("left_hand", 1), ("left_hand", 2), ("cane", 0), ("cane", 2)]  # it may turn in the fist
RIGHT_ARM = [("right_arm", 0), ("right_arm", 1), ("right_arm", 2), ("right_forearm", 0),
             ("right_hand", 0), ("right_hand", 1), ("right_hand", 2)]
RIGHT_PALM = (-6.0, 13.5, 0.0)   # where the right fist closes on something (its bone's frame)


def hold_cane(bones, base, grip, toward, arm=None, right_on=None, right_arm=None):
    """`base` with the left arm and hand turned so the fist (the cane's grip) is at `grip` and the cane points along
    `toward`, all in model pixels. `arm` is where the left arm starts from (upper arm, forearm, hand rotations). With
    `right_on`, the right fist also takes the shaft that far from the grip (starting from `right_arm`)."""
    d = np.asarray(toward, float)
    d = d / np.linalg.norm(d)
    grip = np.asarray(grip, float)
    if arm:
        base = posed({"left_arm": {"rotation": arm[0]}, "left_forearm": {"rotation": [arm[1], 0, 0]},
                      "left_hand": {"rotation": arm[2]}}, base)
    pose = solve(bones, base, LEFT_ARM, [("cane", CANE_GRIP, grip, 1.0), ("cane", CANE_TIP, grip + CANE_SHAFT * d, 0.3)],
                 reg=5e-5, tries=[t + (0, 0) for t in ARM_TRIES])
    if right_on is not None:
        if right_arm:
            pose = posed({"right_arm": {"rotation": right_arm[0]}, "right_forearm": {"rotation": [right_arm[1], 0, 0]},
                          "right_hand": {"rotation": right_arm[2]}}, pose)
        pose = solve(bones, pose, RIGHT_ARM, [("right_hand", RIGHT_PALM, grip + right_on * d, 1.0)], reg=5e-5,
                     tries=ARM_TRIES)
    return pose


# more places an arm's solve starts from (upper arm x, y, z, elbow, hand x, y, z, as offsets from the given start):
# the elbow more or less bent, the upper arm turned, the wrist turned either way
ARM_TRIES = [(0, 0, 0, -25, 0, 0, 0), (0, 0, 0, 20, 0, 0, 0), (0, 30, 0, 0, 0, 0, 0), (0, -30, 0, 0, 0, 0, 0),
             (0, 0, 0, 0, 0, 50, 0), (0, 0, 0, 0, 0, -50, 0), (0, 0, 0, 0, 40, 0, 0), (0, 0, 0, 0, -40, 0, 0),
             (-20, 0, 15, -15, 0, 0, 0), (20, 0, -15, 10, 0, 0, 0)]


def solve_hat(bones, base, target, starts=((-100, 20, 25, -50), (-115, 30, 15, -40), (-90, 35, 45, -55),
                                           (-80, 45, 60, -30))):
    """`base` with the right arm turned so the hand touches `target` (hat's frame) without going into the hat or the
    head (hat_overlap), the head leaning in a little. Tried from a few natural arm poses (upper arm x, y, z and the
    elbow, as offsets from base; the hand starts straight), keeping the best: the joints pulled lightly toward the
    first, so it stays natural."""
    from scipy.optimize import minimize
    variables = [("right_arm", 0), ("right_arm", 1), ("right_arm", 2), ("right_forearm", 0),
                 ("right_hand", 0), ("right_hand", 1), ("right_hand", 2), ("head", 0), ("head", 2)]  # the head leans in
    here = [base[b]["rotation"][i] for b, i in variables]
    guesses = [[h + o for h, o in zip(here, list(s) + [0, 0, 0, 0, 0])] for s in starts] if starts else [here]
    ref = guesses[0]

    def pose_of(v):
        pose = posed({}, base)
        for (b, i), a in zip(variables, v):
            pose[b]["rotation"][i] = float(a)
        return pose

    def parts(v):
        mats = geo_preview._bone_matrices(bones, pose_of(v))
        hand = to_frame(mats, "right_hand", ARM_POINTS["right_hand"], "hat")
        return float(np.min(np.linalg.norm(hand - np.asarray(target), axis=1))), hat_overlap(mats)

    def cost(v):
        reach, (_, overlap) = parts(v)
        natural = 2e-5 * sum((a - r) ** 2 for a, r in zip(v[:7], ref[:7]))
        lean = 0.02 * ((v[7] - here[7]) ** 2 + (v[8] - here[8]) ** 2)    # the head only leans in a little
        return reach ** 2 + 60.0 * overlap + natural + lean
    best = None
    for guess in guesses:
        x = guess
        for _ in range(3):                               # Powell again from where it stopped, until it settles
            result = minimize(cost, x, method="Powell", options={"xtol": 1e-3, "ftol": 1e-9, "maxfev": 30000})
            settled = abs(cost(x) - result.fun) < 1e-7
            x = result.x
            if settled:
                break
        if best is None or cost(x) < cost(best):
            best = x
    reach, (worst, _) = parts(best)
    assert reach < 0.3 and worst < 0.1, ("the hand can't take the brim cleanly", target, reach, worst)
    return pose_of(best)


def build_poses(bones):
    """Every pose function, built on the stance: the reference's lean on the cane (its tip where it would stand on
    the ground, though the Stand floats)."""
    stance = posed(plant_cane(bones, lean_pose()))

    # ---- idle: it floats with a slow bob and breathes (the chest lifting, the arms with it), the head looks slowly
    # round, the scarf's ends and the coat's tails sway a beat behind. On top of that, one event every EVENT_EVERY
    # seconds, in turn: it lifts the cane and taps it down twice, looking down at it, then it tips its hat with the
    # right hand. The hand comes up outside the brim (approach), takes its front-right edge (grab) and follows it as
    # the hat tips forward and lifts (tip), all solved so the hand and forearm stay out of the crown and the head, only
    # pinching the brim (the user's ask: the hand went through the hat).
    nod = offset(stance, {"head": {"rotation": [4, -6, -6]}})
    grab = solve_hat(bones, nod, BRIM_GRIP)
    tipped_hat = offset(grab, {"head": {"rotation": [5, 0, 0]}, "hat": {"rotation": [14, 0, 5], "position": [0, 0.5, 0]}})
    tip = solve_hat(bones, tipped_hat, BRIM_GRIP, starts=None)
    out = np.array([BRIM_GRIP[0], 0.0, BRIM_GRIP[2]]) / math.hypot(BRIM_GRIP[0], BRIM_GRIP[2])
    approach = solve_hat(bones, blend_pose(stance, grab, 0.7), np.asarray(BRIM_GRIP) + 2.2 * out + [0, -2.6, 0],
                         starts=None)
    T = HAT_TIP_AT
    hat_tip = timeline([(0.0, stance), (T, stance), (T + 0.55, approach), (T + 0.95, grab), (T + 1.2, tip),
                        (T + 1.65, tip), (T + 1.9, grab), (T + 2.2, approach), (T + 2.75, stance), (IDLE_LENGTH, stance)])
    looking = offset(stance, {"head": {"rotation": [8, 4, 0]}})
    lifted = offset(looking, {"left_arm": {"rotation": [-8, 0, 0]}, "left_forearm": {"rotation": [-26, 0, 0]},
                              "cane": {"rotation": [-16, 0, 0]}})
    half = blend_pose(looking, lifted, 0.5)
    cane_tap = timeline([(0.0, stance), (CANE_TAP_AT, stance), (CANE_TAP_AT + 0.4, lifted), (CANE_TAP_AT + 0.55, looking),
                         (CANE_TAP_AT + 0.72, half), (CANE_TAP_AT + 0.87, looking), (CANE_TAP_AT + 1.4, stance),
                         (IDLE_LENGTH, stance)])

    def free(t):
        """How much the head and the right arm breathe and look round: not while the hand is up at the hat (they
        would move the fist into it)."""
        def ease(x):
            x = max(0.0, min(1.0, x))
            return x * x * (3 - 2 * x)
        return 1.0 - ease((t - T) / 0.55) * ease((T + 2.75 - t) / 0.55)

    def idle(t):
        a = 2 * math.pi * t / BREATH
        s1, c1, s2 = math.sin(a), (1 - math.cos(a)) / 2, math.sin(2 * a)
        slow = math.sin(2 * math.pi * t / IDLE_LENGTH)
        sway = math.sin(a - 0.9)
        f = free(t)
        breathing = offset(stance, {
            "root": {"rotation": [0, 0, 0.6 * s2], "position": [0, 0.7 * s1, 0]},
            "body": {"rotation": [-1.2 * s1, 1.2 * slow, 0]},
            "head": {"rotation": [-1.5 * s1 * f, 6 * slow * f, 1.5 * slow * f]},
            "right_arm": {"rotation": [-1.5 * s1 * f, 0, 1.2 * c1 * f]},
            "right_forearm": {"rotation": [-2 * s1 * f, 0, 0]},
            "left_arm": {"rotation": [-1 * s1, 0, -0.5 * c1]},
            "right_leg": {"rotation": [1.5 * sway, 0, 0]},
            "left_leg": {"rotation": [-1.2 * sway, 0, 0]},
            "right_coat": {"rotation": [1.5 * sway, 0, 0]},
            "left_coat": {"rotation": [1.5 * sway, 0, 0]},
            "coat_back": {"rotation": [-1.5 * sway, 0, 0]},
            "scarf_end_right": {"rotation": [3 * sway, 0, 1.5 * math.sin(a - 1.6)]},
            "scarf_end_left": {"rotation": [3 * math.sin(a - 1.2), 0, -1.5 * math.sin(a - 1.9)]},
        })
        return added(stance, breathing, hat_tip(t), cane_tap(t))

    # ---- summon: it comes out like any Stand, standing as it always does (the user's ask: nothing special, no
    # bending down), and raises its right hand to tip its hat; the greet, played once after it, holds the tip, lets go
    # and lowers the hand into the idle.
    summon = timeline([(0.0, stance), (0.14, approach), (0.27, grab), (SUMMON_LENGTH, tip)])
    greet = timeline([(0.0, tip), (0.45, tip), (0.7, grab), (1.0, approach), (GREET_LENGTH, idle(0.0))])

    # ---- the basic attack, Cane Strikes: three blows with the cane, each from the idle's first frame back to it, the
    # hit where ATTACK_HITS says. The fists and the cane are solved (hold_cane); the arms and the cane stay out of
    # the hat all through (checked below).
    rest = idle(0.0)
    # 1: a cut from its upper left down across to its right: wound up by the left of its head, the cane over its left
    # shoulder, then swung through the front at chest height (the hit) and on, low, across its body
    wind1 = offset(rest, {"body": {"rotation": [-4, -16, 0]}, "head": {"rotation": [-8, 10, 0]},
                          "right_arm": {"rotation": [-18, 0, 8]}, "root": {"rotation": [0, -6, 0]},
                          "left_leg": {"rotation": [-4, 0, 0]}, "scarf_end_right": {"rotation": [-6, 0, 4]}})
    wind1 = hold_cane(bones, wind1, (10.0, 23.5, -1.5), (0.4, 0.65, 0.65), arm=([-150, 0, -40], -50, [0, 0, 0]))
    cut1 = offset(rest, {"body": {"rotation": [6, 10, 0]}, "head": {"rotation": [-10, -6, 0]},
                         "right_arm": {"rotation": [16, 0, 14]}, "root": {"rotation": [0, 6, 0]},
                         "right_coat": {"rotation": [-4, 0, 0]}, "left_coat": {"rotation": [-6, 0, 0]}})
    cut1 = hold_cane(bones, cut1, (2.0, 19.5, -9.0), (-0.72, -0.08, -0.69), arm=([-80, 0, 10], -30, [0, 0, 0]))
    through1 = offset(rest, {"body": {"rotation": [8, 20, 0]}, "head": {"rotation": [-6, -14, 0]},
                             "right_arm": {"rotation": [20, 0, 18]}, "root": {"rotation": [0, 10, 0]},
                             "right_coat": {"rotation": [-4, 0, 0]}, "left_coat": {"rotation": [-8, 0, 0]},
                             "scarf_end_right": {"rotation": [6, 0, -4]}})
    through1 = hold_cane(bones, through1, (1.8, 15.5, -6.5), (-0.75, -0.45, -0.3), arm=([-60, 0, 30], -20, [0, 0, 0]))
    cane1 = spline([(0.0, rest), (0.09, wind1), (ATTACK_HITS["cane1"], cut1), (0.24, through1, "stop"),
                    (ATTACKS["cane1"], rest)])

    # 2: a fencer's thrust: it draws the cane back at its left hip, level, the right hand up behind it, then lunges,
    # the left foot forward, and drives the ferrule straight ahead (the hit), holds, and draws back
    draw2 = offset(rest, {"body": {"rotation": [-2, -14, 0]}, "head": {"rotation": [-10, 12, 0]},
                          "right_arm": {"rotation": [20, 0, 55]}, "right_forearm": {"rotation": [-70, 0, 0]},
                          "root": {"rotation": [0, -8, 0], "position": [0, 0, 0.6]}})
    draw2 = hold_cane(bones, draw2, (7.5, 16.5, 2.0), (-0.08, 0.06, -1.0), arm=([10, 0, -20], -60, [0, 0, 0]))
    thrust2 = offset(rest, {"body": {"rotation": [10, 14, 0]}, "head": {"rotation": [-16, -12, 0]},
                            "right_arm": {"rotation": [28, 0, 60]}, "right_forearm": {"rotation": [-65, 0, 0]},
                            "root": {"rotation": [0, 8, 0], "position": [0, -0.6, -1.6]},
                            "left_leg": {"rotation": [-24, 0, 0]}, "left_shin": {"rotation": [18, 0, 0]},
                            "right_leg": {"rotation": [16, 0, 0]},
                            "left_coat": {"rotation": [-16, 0, 0]}, "right_coat": {"rotation": [8, 0, 0]},
                            "coat_back": {"rotation": [10, 0, 0]},
                            "scarf_end_right": {"rotation": [10, 0, 0]}, "scarf_end_left": {"rotation": [10, 0, 0]}})
    thrust2 = hold_cane(bones, thrust2, (3.5, 19.0, -10.5), (-0.1, 0.02, -1.0), arm=([-85, 0, 5], -10, [0, 0, 0]))
    cane2 = spline([(0.0, rest), (0.08, draw2), (ATTACK_HITS["cane2"], thrust2, "stop"), (0.22, thrust2, "stop"),
                    (ATTACKS["cane2"], rest)])

    # 3, the finisher: a two-handed swing like a batter's, the right hand above the left on the shaft: wound up by its
    # right shoulder, the cane pointing up and back, then swung round through the front at chest height (the hit),
    # the whole body turning with it, and on toward its left shoulder, the right hand letting go as a batter's does
    load3 = offset(rest, {"body": {"rotation": [-2, 24, 0]}, "head": {"rotation": [-10, -20, 0]},
                          "root": {"rotation": [0, 10, 0], "position": [0, 0.5, 0.4]},
                          "right_leg": {"rotation": [-6, 0, 0]}, "left_leg": {"rotation": [6, 0, 0]},
                          "scarf_end_right": {"rotation": [-6, 0, 6]}})
    load3 = hold_cane(bones, load3, (-4.0, 19.0, -3.0), (-0.45, 0.6, 0.66), arm=([-70, 0, 40], -70, [0, 0, 0]),
                      right_on=2.4, right_arm=([-40, 0, 20], -90, [0, 0, 0]))
    swing3 = offset(rest, {"body": {"rotation": [8, -12, 0]}, "head": {"rotation": [-16, 10, 0]},
                           "root": {"rotation": [0, -4, 0], "position": [0, -0.8, -1.2]},
                           "right_leg": {"rotation": [8, 0, 0]}, "left_leg": {"rotation": [-18, 0, 0]},
                           "left_shin": {"rotation": [14, 0, 0]},
                           "right_coat": {"rotation": [6, 0, 0]}, "left_coat": {"rotation": [-12, 0, 0]},
                           "hat": {"rotation": [-5, 0, 0], "position": [0, 0.35, 0]}})
    swing3 = hold_cane(bones, swing3, (-0.5, 18.5, -5.5), (0.45, 0.0, -0.9), arm=([-80, 0, 20], -50, [0, 0, 0]),
                       right_on=2.2, right_arm=([-80, 0, -20], -40, [0, 0, 0]))
    after3 = offset(rest, {"body": {"rotation": [6, -30, 0]}, "head": {"rotation": [-10, 16, 0]},
                           "right_arm": {"rotation": [-45, 0, -25]}, "right_forearm": {"rotation": [-35, 0, 0]},
                           "root": {"rotation": [0, -12, 0], "position": [0, -0.4, -0.8]},
                           "right_leg": {"rotation": [10, 0, 0]}, "left_leg": {"rotation": [-10, 0, 0]},
                           "right_coat": {"rotation": [4, 0, 0]}, "left_coat": {"rotation": [-6, 0, 0]},
                           "scarf_end_right": {"rotation": [8, 0, -6]}, "scarf_end_left": {"rotation": [6, 0, -4]}})
    after3 = hold_cane(bones, after3, (4.5, 20.0, -5.0), (0.8, 0.3, 0.35), arm=([-60, 0, -10], -60, [0, 0, 0]))
    cane3 = spline([(0.0, rest), (0.14, load3), (ATTACK_HITS["cane3"], swing3), (0.33, after3, "stop"),
                    (ATTACKS["cane3"], rest)])
    attacks = {"cane1": cane1, "cane2": cane2, "cane3": cane3}

    # ---- unsummon (held at the end): it bows, the right hand across its chest, the hat tipped, and sinks back in.
    bowed = offset(stance, {
        "root": {"rotation": [18, 0, 0], "position": [0, -4.5, -1]},
        "body": {"rotation": [16, 0, 0]}, "head": {"rotation": [10, 0, 0]},
        "hat": {"rotation": [6, 0, 0], "position": [0, 0.3, 0]},
        "right_arm": {"rotation": [-42, 18, -28]}, "right_forearm": {"rotation": [-55, 0, 0]},
        "left_arm": {"rotation": [6, 0, 4]},
        "right_leg": {"rotation": [-14, 0, 0]}, "right_shin": {"rotation": [22, 0, 0]},
        "left_leg": {"rotation": [-10, 0, 0]}, "left_shin": {"rotation": [18, 0, 0]},
        "right_coat": {"rotation": [-8, 0, 0]}, "left_coat": {"rotation": [-8, 0, 0]},
        "scarf_end_right": {"rotation": [-10, 0, 0]}, "scarf_end_left": {"rotation": [-10, 0, 0]},
    })

    def unsummon(t):
        x = min(1.0, t / UNSUMMON_LENGTH)
        return blend_pose(stance, bowed, x * x * (3 - 2 * x))

    # ---- block: the cane held across its front at the neck in both fists, the left at the grip, the right on the
    # shaft; leaning into it a little, the head down behind it, feet apart. The fists and the cane are solved.
    guard_base = offset(stance, {"body": {"rotation": [1, -4, -2]}, "head": {"rotation": [-4, 8, 3]},
                                 "right_leg": {"rotation": [-4, 0, 3]}, "left_leg": {"rotation": [4, 8, 1]},
                                 "left_shin": {"rotation": [-6, 0, 0]}})
    grip = np.array([3.2, 21.6, -8.0])
    shaft = CANE_GRIP[1] + 0.2                      # grip to tip
    # the left fist and the cane together: the cane's pivot is where its handle bends into the shaft, in front of
    # the fist, so the fist's turn decides where the shaft goes
    guard = hold_cane(bones, guard_base, grip, [-shaft, -0.4, 0.3], arm=([-80, 0, 10], -40, [0, 0, 0]))
    on_shaft = grip + np.array([-shaft * 0.72, -0.3, 0.2])
    guard = solve(bones, posed({"right_arm": {"rotation": [-80, 0, -10]}, "right_forearm": {"rotation": [-40, 0, 0]}},
                               guard),
                  [("right_arm", 0), ("right_arm", 1), ("right_arm", 2), ("right_forearm", 0), ("right_hand", 0)],
                  [("right_hand", (-6.0, 13.5, 0.0), on_shaft, 1.0)])
    # the hand stays out of the hat all through the tip (between the solved keys too)
    worst = (-1.0, "")
    for when in [T - 0.1 + k * 0.025 for k in range(round(3.0 / 0.025) + 1)]:
        worst = max(worst, (hat_overlap(geo_preview._bone_matrices(bones, idle(when)))[0], f"idle {when:.3f} s"))
    for name, fn, length in (("summon", summon, SUMMON_LENGTH), ("greet", greet, GREET_LENGTH)):
        for k in range(round(length / 0.025) + 1):
            when = length * k / round(length / 0.025)
            worst = max(worst, (hat_overlap(geo_preview._bone_matrices(bones, fn(when)))[0], f"{name} {when:.3f} s"))
    assert worst[0] < 0.15, ("the hand goes into the hat during the tip", worst)
    print(f"hat tip: the hand stays out of the hat (deepest {worst[0]:.2f} px, {worst[1]})")
    # and the arms and the cane stay out of the hat and the head all through every blow
    for name, fn in attacks.items():
        worst = (-1.0, 0.0)
        for k in range(round(ATTACKS[name] / 0.0125) + 1):
            when = k * 0.0125
            worst = max(worst, (hat_overlap(geo_preview._bone_matrices(bones, fn(when)), EVERYTHING)[0], when))
        assert worst[0] < 0.15, (name + ": an arm or the cane goes into the hat or the head", worst)
        print(f"{name}: the arms and the cane stay out of the hat (deepest {worst[0]:.2f} px, at {worst[1]:.4f} s)")
    return {"stance": stance, "idle": idle, "summon": summon, "greet": greet, "unsummon": unsummon, "block": guard,
            "attacks": attacks}


def time_key(t):
    """Keyframe time as written in the file: "0.05", "0.0125", "1.0"."""
    text = f"{t:.4f}".rstrip("0")
    return text + "0" if text.endswith(".") else text


# how far (degrees, pixels) a keyframe may be off the straight line between its neighbours and still be dropped:
# GeckoLib draws straight lines between keyframes, so the motion is the same, and the file is a lot smaller
THIN = {"rotation": 0.05, "position": 0.01}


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


def keyframes(pose_fn, length, step=ANIM_STEP):
    bones = {}
    steps = max(1, round(length / step))
    for k in range(steps + 1):
        t = length * k / steps
        for bone, channels in pose_fn(t).items():
            for channel, value in channels.items():
                bones.setdefault(bone, {}).setdefault(channel, {})[time_key(t)] = [round(v, 3) for v in value]
    for channels in bones.values():   # a channel that never moves is one keyframe
        for channel, frames in channels.items():
            values = list(frames.values())
            channels[channel] = {"0.0": values[0]} if all(v == values[0] for v in values) \
                else thinned(frames, THIN[channel])
    return bones


def build_animation(poses):
    def same(a, b, what):
        worst = max(abs(x - y) for bone in a for ch in a[bone] for x, y in zip(a[bone][ch], b[bone][ch]))
        assert worst < 1e-6, (what, worst)
    same(poses["summon"](SUMMON_LENGTH), poses["greet"](0.0), "the summon doesn't end on the greet's first frame")
    same(poses["greet"](GREET_LENGTH), poses["idle"](0.0), "the greet doesn't end on the idle's first frame")
    same(poses["idle"](IDLE_LENGTH), poses["idle"](0.0), "the idle doesn't loop")
    same(poses["unsummon"](0.0), poses["stance"], "the unsummon doesn't start from the stance")
    for name, fn in poses["attacks"].items():
        same(fn(0.0), poses["idle"](0.0), name + " doesn't start on the idle's first frame")
        same(fn(ATTACKS[name]), poses["idle"](0.0), name + " doesn't end on the idle's first frame")
    block = poses["block"]
    animations = {
        "animation." + NAME + ".summon": {"loop": False, "animation_length": SUMMON_LENGTH,
                                         "bones": keyframes(poses["summon"], SUMMON_LENGTH)},
        "animation." + NAME + ".greet": {"loop": False, "animation_length": GREET_LENGTH,
                                        "bones": keyframes(poses["greet"], GREET_LENGTH)},
        "animation." + NAME + ".idle": {"loop": True, "animation_length": IDLE_LENGTH,
                                       "bones": keyframes(poses["idle"], IDLE_LENGTH, IDLE_STEP)},
        "animation." + NAME + ".unsummon": {"loop": "hold_on_last_frame", "animation_length": UNSUMMON_LENGTH,
                                           "bones": keyframes(poses["unsummon"], UNSUMMON_LENGTH)},
        "animation." + NAME + ".block": {"loop": True, "animation_length": 1.0,
                                        "bones": keyframes(lambda t: block, 1.0, 1.0)},
    }
    for name, fn in poses["attacks"].items():
        animations["animation." + NAME + "." + name] = {"loop": False, "animation_length": ATTACKS[name],
                                                        "bones": keyframes(fn, ATTACKS[name], 0.0125)}
    return {"format_version": "1.8.0", "animations": animations}


# ------------------------------------------------------------------ main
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
    tex, glow = build_texture_and_uvs(bones)
    geo = build_geo(bones, tex)
    write_json(GEO_OUT, geo)
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)
    tex.save(TEX_OUT)
    glow.save(GLOW_OUT)
    print("wrote", os.path.relpath(TEX_OUT, ROOT), "and", os.path.relpath(GLOW_OUT, ROOT))

    os.makedirs(PREVIEW_DIR, exist_ok=True)
    render = geo_preview.render
    views = [(0, "front"), (35, "3/4"), (90, "side (its left)"), (-90, "side (its right)"), (160, "back 3/4"),
             (180, "back")]
    images = [render(GEO_OUT, TEX_OUT, yaw, px_per_block=170, size=(300, 440)) for yaw, _ in views]
    geo_preview.contact_sheet(images, [label for _, label in views]).save(os.path.join(PREVIEW_DIR, "views.png"))

    head_views = [((0, 0), "head front"), ((-57, 8), "like the side picture"), ((-105, 4), "like the back picture"),
                  ((180, 0), "back"), ((25, 0), "its left 3/4"), ((-20, 20), "from below")]
    heads = [render(GEO_OUT, TEX_OUT, yaw, px_per_block=520, size=(400, 440), focus_y=1.8, view_pitch=pitch)
             for (yaw, pitch), _ in head_views]
    geo_preview.contact_sheet(heads, [label for _, label in head_views]).save(os.path.join(PREVIEW_DIR, "head.png"))

    details = [render(GEO_OUT, TEX_OUT, 75, px_per_block=600, size=(360, 400), focus_y=0.8),
               render(GEO_OUT, TEX_OUT, 25, px_per_block=900, size=(360, 400), focus_y=0.9),
               render(GEO_OUT, TEX_OUT, 15, px_per_block=700, size=(360, 400), focus_y=1.36),
               render(GEO_OUT, TEX_OUT, 35, px_per_block=650, size=(360, 400), focus_y=0.12, view_pitch=-25)]
    geo_preview.contact_sheet(details, ["the cane in the fist", "a brooch", "the scarf", "the shoes"]).save(
        os.path.join(PREVIEW_DIR, "details.png"))

    pose = plant_cane(bones, lean_pose())
    tip = cane_tip(bones, pose)
    print(f"posed: the cane's tip at {np.round(tip, 2)}")
    posed = [render(GEO_OUT, TEX_OUT, yaw, pose=pose, px_per_block=170, size=(300, 440)) for yaw in (0, 30, 90, 200)]
    geo_preview.contact_sheet(posed, ["leaning on the cane", "3/4", "side", "back"]).save(
        os.path.join(PREVIEW_DIR, "pose.png"))

    glow_views = [(0, "front"), (35, "3/4"), (160, "back 3/4")]
    day = [render(GEO_OUT, TEX_OUT, yaw, px_per_block=150, size=(300, 400)) for yaw, _ in glow_views]
    night = [render(GEO_OUT, TEX_OUT, yaw, px_per_block=150, size=(300, 400), glow_path=GLOW_OUT, light=0.1,
                    background=(8, 8, 14)) for yaw, _ in glow_views]
    stack([geo_preview.contact_sheet(day, [f"day {label}" for _, label in glow_views]),
           geo_preview.contact_sheet(night, [f"dark {label}" for _, label in glow_views])]).save(
        os.path.join(PREVIEW_DIR, "glow.png"))

    kc_geo = os.path.join(ASSETS, "geo", "entity", "king_crimson.geo.json")
    kc_tex = os.path.join(ASSETS, "textures", "entity", "king_crimson.png")
    if os.path.exists(kc_geo):
        pair = [render(kc_geo, kc_tex, 20, px_per_block=150, size=(300, 400)),
                render(GEO_OUT, TEX_OUT, 20, px_per_block=150, size=(300, 400))]
        geo_preview.contact_sheet(pair, ["King Crimson", "Wonder of U"]).save(os.path.join(PREVIEW_DIR, "compare.png"))

    tex.resize((tex.width * 3, tex.height * 3), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "texture.png"))

    poses = build_poses(bones)
    write_json(ANIM_OUT, build_animation(poses))

    def sheet(frames, yaws):
        rows = []
        for yaw in yaws:
            images = [render(GEO_OUT, TEX_OUT, yaw, pose=pose, px_per_block=150, size=(260, 400)) for pose, _ in frames]
            rows.append(geo_preview.contact_sheet(images, [f"{label} ({yaw})" for _, label in frames]))
        return stack(rows)
    idle = poses["idle"]
    T = HAT_TIP_AT
    sheet([(idle(0.0), "idle 0 s"), (idle(CANE_TAP_AT + 0.4), "lifts the cane"), (idle(CANE_TAP_AT + 0.55), "taps it"),
           (idle(T + 0.55), "hand coming up"), (idle(T + 1.4), "tips the hat"), (idle(T + 2.2), "lowers the hand")],
          (25, -40)).save(os.path.join(PREVIEW_DIR, "idle.png"))
    tip_frames = [(idle(T + 0.55), "coming up"), (idle(T + 0.95), "takes the brim"), (idle(T + 1.4), "tips it"),
                  (idle(T + 1.9), "lets go")]
    rows = []
    for yaw in (0, -45, -90, -150):
        images = [render(GEO_OUT, TEX_OUT, yaw, pose=pose, px_per_block=380, size=(300, 300), focus_y=1.75)
                  for pose, _ in tip_frames]
        rows.append(geo_preview.contact_sheet(images, [f"{label} ({yaw})" for _, label in tip_frames]))
    stack(rows).save(os.path.join(PREVIEW_DIR, "hat_tip.png"))
    summon, unsummon = poses["summon"], poses["unsummon"]
    greet = poses["greet"]
    sheet([(summon(t), f"summon {t:.2f} s") for t in (0.0, 0.1, 0.2, 0.3, 0.4)]
          + [(greet(t), f"greet {t:.2f} s") for t in (0.6, 1.0, GREET_LENGTH)], (25,)).save(
        os.path.join(PREVIEW_DIR, "summon.png"))
    for name, fn in poses["attacks"].items():
        hit = ATTACK_HITS[name]
        times = sorted({0.0, round(hit * 0.55, 3), round(hit * 0.8, 3), hit, round(hit + 0.06, 3),
                        round(hit + 0.13, 3), round((hit + 0.13 + ATTACKS[name]) / 2, 3)})
        sheet([(fn(t), f"{t:.3f} s" + (" HIT" if t == hit else "")) for t in times], (20, -50, 110, 180)).save(
            os.path.join(PREVIEW_DIR, name + ".png"))
    sheet([(unsummon(t), f"unsummon {t:.2f} s") for t in (0.0, 0.1, 0.2, 0.3)], (25,)).save(
        os.path.join(PREVIEW_DIR, "unsummon.png"))
    block = [render(GEO_OUT, TEX_OUT, yaw, pose=poses["block"], px_per_block=150, size=(260, 400))
             for yaw in (0, 35, -40, 90)]
    geo_preview.contact_sheet(block, ["block front", "3/4", "its right 3/4", "side"]).save(
        os.path.join(PREVIEW_DIR, "block.png"))
    print("wrote previews to", os.path.relpath(PREVIEW_DIR, ROOT))


if __name__ == "__main__":
    main()
