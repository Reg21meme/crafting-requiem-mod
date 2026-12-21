"""King Crimson: GeckoLib model, texture, animations (idle, summon, unsummon) and preview renders.

Run from the repo root:  python tools/king_crimson/make_king_crimson.py

Design
  * Player-sized and player-shaped (8x8 head, 8x12x4 body, 4x12x4 limbs); the renderer uses the
    player's 0.9375 scale. 3D armour and a sculpted head sit on top of that base.
  * Texture is double density (2 texels per model pixel) with per-face UVs, so round shapes work:
    round eyes with pupils, gritted teeth, round studs, the round Epitaph dome on the forehead.
  * Everything is mirror-symmetric. Left-side parts are painted as exact mirrors of the right side,
    and centred parts (head, torso) use |x| so both halves match pixel for pixel.

Outputs:
  src/main/resources/assets/craftingrequiem/geo/entity/king_crimson.geo.json
  src/main/resources/assets/craftingrequiem/textures/entity/king_crimson.png
  src/main/resources/assets/craftingrequiem/animations/entity/king_crimson.animation.json
  previews/king_crimson/views.png    (front / 3-4 / side / back / back 3-4)
  previews/king_crimson/head.png     (the head, large, from four angles)
  previews/king_crimson/idle.png     (idle animation frames)
  previews/king_crimson/summon.png   (summon and unsummon animation frames)
  previews/king_crimson/texture.png  (the texture sheet, enlarged)

Coordinates are Bedrock/Blockbench pixels: feet at y=0, the front faces -Z (north),
the character's right side is -X (like the vanilla humanoid). 16 px = 1 block.
"""
import json
import math
import os
import sys
import zlib

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

NAME = "king_crimson"
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
GEO_OUT = os.path.join(ASSETS, "geo", "entity", NAME + ".geo.json")
TEX_OUT = os.path.join(ASSETS, "textures", "entity", NAME + ".png")
ANIM_OUT = os.path.join(ASSETS, "animations", "entity", NAME + ".animation.json")
PREVIEW_DIR = os.path.join(ROOT, "previews", NAME)
DENSITY = 2          # texels per model pixel
FACE_DENSITY = 4     # the two faces (King Crimson's and Epitaph's) are drawn finer
EPI_R = 1.75                 # Epitaph's round pink face: radius
EPI_RIM_R = 2.0              # the grey ring around it: outer radius
EPI_RIM_DEPTH = 0.75         # how far the grey ring stands out from the face
EPI_CY = 32.5 - EPI_RIM_R    # centre height: the ring's top is flush with the top of the head
EPI_Z = -4.0                 # the face's front surface, which Epitaph sits on
# dome layers (radius, how far out from the face): a thin rim, then a raised top big enough that
# the eyes and mouth all sit on the same level (no step cuts through them)
EPI_DOME = ((EPI_R, 1.0), (1.6, 1.5))
ABS_H = 1.5                                              # height of each abdomen ring
ABS_BANDS = ((16.75, 2.5), (15.0, 2.25), (13.25, 2.0))  # (bottom y, front bulge half-width)
ABS_TOP = ABS_BANDS[0][0] + ABS_H
ABS_ARCH = ((2.0, ABS_TOP, 0.5), (1.25, ABS_TOP + 0.5, 0.5))  # arched top: (w, bottom y, h)
TEX_W, TEX_H = 256, 256

# ------------------------------------------------------------------ palette
CRIMSON_LIGHT = (234, 88, 124)
CRIMSON = (208, 50, 90)
CRIMSON_DARK = (162, 32, 70)
CRIMSON_DEEP = (116, 22, 54)
LATTICE_LIGHT = (255, 252, 254)
LATTICE = (236, 228, 238)
ARMOR_LIGHT = (252, 252, 255)
ARMOR_WHITE = (228, 226, 238)
ARMOR_SHADE = (194, 190, 208)
ARMOR_GREY = (156, 152, 172)
ARMOR_DARK = (112, 106, 128)
ARMOR_LINE = (74, 68, 90)
NECK = (82, 76, 98)
NECK_DARK = (54, 48, 66)
FACE = (246, 244, 252)
FACE_LIGHT = (255, 255, 255)
FACE_SHADE = (210, 206, 224)
FACE_MID = (156, 150, 174)
FACE_DARK = (40, 30, 50)
EYE_GREEN_LIGHT = (176, 255, 130)
EYE_GREEN = (112, 226, 82)
EYE_GREEN_DARK = (42, 148, 54)
PUPIL = (18, 26, 22)
GLINT = (250, 255, 250)
TEETH = (250, 250, 250)
TEETH_SHADE = (196, 196, 206)
SKIN = (240, 236, 246)
SKIN_SHADE = (204, 198, 218)
NAIL_GREEN = (104, 214, 96)
SOLE_GREEN = (76, 186, 98)
EPITAPH_LIGHT = (255, 196, 216)
EPITAPH_PINK = (238, 146, 178)
EPITAPH_SHADE = (198, 100, 140)
EPITAPH_DARK = (150, 64, 104)
EPITAPH_EYE = (74, 196, 84)
EPITAPH_EYE_LID = (22, 88, 36)
EPITAPH_MOUTH = (96, 30, 64)
EPITAPH_RIM_LIGHT = (170, 162, 186)
EPITAPH_RIM = (136, 128, 152)
EPITAPH_RIM_SHADE = (104, 96, 122)
EPITAPH_RIM_DARK = (78, 70, 96)


def jitter(colour, key, amount=4):
    """Tiny deterministic brightness noise, like hand-shaded skins."""
    h = zlib.crc32(repr(key).encode()) % (2 * amount + 1) - amount
    return tuple(max(0, min(255, ch + h)) for ch in colour)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


# ------------------------------------------------------------------ geometry
# Cubes in Bedrock pixels. "paint" picks the painter; "mirror" paints a left-side part as the
# exact mirror image of its right-side twin (painters always see right-side coordinates).
def cube(paint, origin, size, inflate=0.0, mirror=False, hd=None):
    """hd maps a face to a higher texel density, for the face plate that needs fine detail."""
    return {"paint": paint, "origin": origin, "size": size, "inflate": inflate, "mirror": mirror,
            "hd": hd or {}}


def mx(x0, sx, mirror):
    """x origin of a cube spanning [x0, x0+sx] on the right side, mirrored for the left side."""
    return x0 if not mirror else -(x0 + sx)


def px(x, mirror):
    return x if not mirror else -x


def arm_bones(side, mirror):
    """Upper arm (shoulder pivot) -> forearm (elbow pivot) -> hand (wrist pivot).
    Small inset joint cubes hide the gap when a joint bends."""
    return [
        {"name": f"{side}_arm", "parent": "body", "pivot": [px(-5, mirror), 22, 0], "cubes": [
            cube("arm", [mx(-8, 4, mirror), 18, -2], [4, 6, 4], mirror=mirror),
            cube("pad", [mx(-9.5, 5.5, mirror), 21, -3.25], [5.5, 3, 6.5], mirror=mirror),
            cube("pad_top", [mx(-9, 4.5, mirror), 24, -2.75], [4.5, 1, 5.5], mirror=mirror),
            cube("pad_cap", [mx(-8.25, 3, mirror), 25, -2], [3, 0.5, 4], mirror=mirror),
        ]},
        {"name": f"{side}_forearm", "parent": f"{side}_arm", "pivot": [px(-6, mirror), 18, 0], "cubes": [
            cube("arm", [mx(-8, 4, mirror), 15, -2], [4, 3, 4], mirror=mirror),
            cube("joint", [mx(-7.9, 3.8, mirror), 17.5, -1.9], [3.8, 1, 3.8], mirror=mirror),
            cube("bracer", [mx(-8.5, 5, mirror), 15, -2.5], [5, 2.5, 5], mirror=mirror),
        ]},
        {"name": f"{side}_hand", "parent": f"{side}_forearm", "pivot": [px(-6, mirror), 15, 0], "cubes": [
            cube("arm", [mx(-8, 4, mirror), 12, -2], [4, 3, 4], mirror=mirror),
            cube("wrist", [mx(-7.9, 3.8, mirror), 14.5, -1.9], [3.8, 1, 3.8], mirror=mirror),
        ]},
    ]


def leg_bones(side, mirror):
    """Thigh (hip pivot) -> shin (knee pivot)."""
    return [
        {"name": f"{side}_leg", "parent": "root", "pivot": [px(-1.9, mirror), 12, 0], "cubes": [
            cube("leg", [mx(-3.9, 4, mirror), 6, -2], [4, 6, 4], mirror=mirror),
        ]},
        {"name": f"{side}_shin", "parent": f"{side}_leg", "pivot": [px(-1.9, mirror), 6, 0], "cubes": [
            cube("leg", [mx(-3.9, 4, mirror), 0, -2], [4, 6, 4], mirror=mirror),
            cube("joint", [mx(-3.8, 3.8, mirror), 5.5, -1.9], [3.8, 1, 3.8], mirror=mirror),
            cube("knee", [mx(-3.4, 3, mirror), 5.5, -2.5], [3, 2.5, 0.5], mirror=mirror),
            cube("knee_point", [mx(-2.4, 1, mirror), 6, -3], [1, 1.5, 0.5], mirror=mirror),
            cube("boot", [mx(-4.15, 4.5, mirror), 0, -3.25], [4.5, 3, 5.5], mirror=mirror),
        ]},
    ]


def circle_slabs(r):
    """Half-sizes (w, h) of centred rectangles, on a quarter-pixel grid, whose union is a
    stepped circle of radius r."""
    widths = []
    for k in range(int(round(r * 4))):
        mid = (k + 0.5) / 4
        widths.append(round(math.sqrt(max(0.0, r * r - mid * mid)) * 4) / 4)
    slabs = []
    for k, w in enumerate(widths):
        if w > 0 and (k + 1 == len(widths) or widths[k + 1] < w):
            slabs.append((w, (k + 1) / 4))
    return slabs


def epitaph_cubes():
    """Epitaph on the forehead: a round pink face set straight onto King Crimson's head, inside
    a grey ring, doming out toward the viewer. The pink is a thin round rim with a raised round
    top on it that holds the whole face, so the eyes and mouth are all on one level. Everything
    reaches back to the face inside the hood, so there is no gap behind it."""
    cubes = [cube("epitaph_rim", [-w, EPI_CY - h, EPI_Z - EPI_RIM_DEPTH], [2 * w, 2 * h, EPI_RIM_DEPTH],
                  hd={"front": FACE_DENSITY}) for w, h in circle_slabs(EPI_RIM_R)]
    for r, depth in EPI_DOME:
        for w, h in circle_slabs(r):
            cubes.append(cube("epitaph_face", [-w, EPI_CY - h, EPI_Z - depth],
                              [2 * w, 2 * h, depth], hd={"front": FACE_DENSITY}))
    return cubes


EPI_TOP_Z = EPI_Z - EPI_DOME[-1][1]   # the front of the dome's raised top, where the face is painted
EPI_PUPIL = 1 / FACE_DENSITY          # a pupil is one texel of Epitaph's face
EPI_PUPIL_DEPTH = 0.1                 # how far it stands out in front of the face (no z-fighting)


def epitaph_pupil_bones():
    """Epitaph's pupils, each a bone of its own so the game can move them (StandModel makes them
    dart about while Epitaph is open). At rest they sit low and inward in the eyes; the eyes are
    painted green all round them, one texel each way, and down, so the pupils never leave the eye."""
    bones = []
    for side, mirror in (("right", False), ("left", True)):
        x0 = mx(-0.75, EPI_PUPIL, mirror)
        y0 = EPI_CY + 0.25
        bones.append({"name": f"epitaph_pupil_{side}", "parent": "head",
                      "pivot": [x0 + EPI_PUPIL / 2, y0 + EPI_PUPIL / 2, EPI_TOP_Z], "cubes": [
                          cube("epitaph_pupil", [x0, y0, EPI_TOP_Z - EPI_PUPIL_DEPTH],
                               [EPI_PUPIL, EPI_PUPIL, EPI_PUPIL_DEPTH], mirror=mirror)]})
    return bones


def under_epitaph(x, y):
    """True just below Epitaph's bottom edge, where it casts a shadow on the face."""
    slabs = circle_slabs(EPI_RIM_R)
    if any(abs(x) < w and EPI_CY - h <= y for w, h in slabs):
        return False  # behind Epitaph
    return any(abs(x) < w and EPI_CY - h - 0.25 <= y for w, h in slabs)


def abs_cubes():
    """Segmented abdomen: three white rings all the way round the waist, each with a bulge at
    the front that narrows toward the belt; the top segment's front is arched like a ribcage."""
    cubes = []
    for y0, w in ABS_BANDS:
        cubes.append(cube("abs", [-4.25, y0, -2.25], [8.5, ABS_H, 4.5]))
        cubes.append(cube("abs_bulge", [-w, y0 + 0.25, -2.75], [2 * w, ABS_H - 0.25, 0.5]))
    for w, y0, h in ABS_ARCH:
        cubes.append(cube("abs_bulge", [-w, y0, -2.75], [2 * w, h, 0.75]))
    return cubes


BONES = [
    {"name": "root", "pivot": [0, 0, 0], "cubes": []},
    {"name": "body", "parent": "root", "pivot": [0, 12, 0], "cubes": [
        cube("torso", [-4, 12, -2], [8, 12, 4]),
        *abs_cubes(),
        cube("belt", [-4.5, 11, -2.5], [9, 2, 5]),
    ]},
    {"name": "head", "parent": "body", "pivot": [0, 24, 0], "cubes": [
        cube("skull", [-4, 24, -4], [8, 8, 8], hd={"front": FACE_DENSITY}),
        cube("hood", [-4, 24, -4], [8, 8, 8], inflate=0.5),
        *epitaph_cubes(),
    ]},
    *epitaph_pupil_bones(),
    *arm_bones("right", False),
    *arm_bones("left", True),
    *leg_bones("right", False),
    *leg_bones("left", True),
]

FACES = ("front", "right", "left", "back", "top", "bottom")
FACE_JSON = {"front": "north", "right": "east", "left": "west", "back": "south", "top": "up", "bottom": "down"}
SWAP_SIDE = {"right": "left", "left": "right"}


def face_size(c, face):
    sx, sy, sz = c["size"]
    return {"front": (sx, sy), "back": (sx, sy), "right": (sz, sy), "left": (sz, sy),
            "top": (sx, sz), "bottom": (sx, sz)}[face]


def bounds(c):
    """Canonical (right-side) bounds of a cube: x0, x1, y0, y1, z0, z1."""
    (ox, oy, oz), (sx, sy, sz) = c["origin"], c["size"]
    x0, x1 = ox, ox + sx
    if c["mirror"]:
        x0, x1 = -x1, -x0
    return x0, x1, oy, oy + sy, oz, oz + sz


def surface_point(c, face, s, t):
    """Bedrock-space point for face-local (s, t) px, using GeckoLib's per-face UV orientation:
    front: left col = character's right (x min); sides/back wrap continuously; top: top row = back;
    bottom: top row = front."""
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


# ------------------------------------------------------------------ pattern helpers
LIMB_PERIOD = 16 / 3   # limbs wrap all the way round (16 px), so the period must divide 16


def lattice(u, y, period=6.0, phase=0.0, key=None):
    """King Crimson's white diamond lattice on crimson. u runs around the part, y is height.

    Lines are 1 px wide (2 texels), brighter where they cross, with a thin shadow under each line.
    """
    a = (u + y + phase) % period
    b = (u - y + phase) % period
    on_a, on_b = a < 1.0, b < 1.0
    if on_a and on_b:
        return LATTICE_LIGHT
    if on_a or on_b:
        return LATTICE
    if a >= period - 0.5 or 1.0 <= b < 1.5:
        return CRIMSON_DARK
    return jitter(CRIMSON, key, 3)


def limb_u(face, x, z, b):
    """Distance around a limb: front (from the inner edge) -> outer side -> back -> inner side."""
    x0, x1, _, _, z0, z1 = b
    w, d = x1 - x0, z1 - z0
    # right-side limbs: the outer side is x0 ("right" face), the inner side is x1 ("left" face)
    if face == "front":
        return x1 - x
    if face == "right":
        return w + (z - z0)
    if face == "back":
        return w + d + (x - x0)
    if face == "left":
        return 2 * w + d + (z1 - z)
    return x1 - x


def torso_u(face, x, z):
    """Distance around the torso, mirror-symmetric about the spine (x = 0)."""
    ax = abs(x)
    if face == "front":
        return ax
    if face in ("left", "right"):
        return 4 + (z + 2)
    return 8 + (4 - ax)


def stud(dx, dy, r=0.45):
    return dx * dx + dy * dy < r * r


# ------------------------------------------------------------------ head painters
OPEN_RX, OPEN_RY, OPEN_Y = 2.95, 3.7, 27.3


def face_opening(x, y):
    return (x / OPEN_RX) ** 2 + ((y - OPEN_Y) / OPEN_RY) ** 2


# King Crimson's face, hand drawn at FACE_DENSITY texels per pixel. Each row is the character's
# right half, from the outer edge (|x| = 3) in to the centre line; the left half is its mirror.
# Rows run from y = 31 (under the Epitaph) down to the chin at y = 24, a quarter pixel each.
# White face, no eyebrows, small rectangular green eyes with black pupils, no nose, and a small
# frowning mouth of clenched teeth (arched on top, corners down).
FACE_ROWS = [
    "s...........",  # 31.0  forehead (Epitaph sits here; its shadow is added in paint_skull)
    "s...........",
    "s...........",
    "s...........",  # 30.0
    "s...........",
    "s...........",
    "s...........",
    "s...........",  # 29.0
    "s...........",
    "s...........",
    "s...........",
    ".ddddddd....",  # 28.0  top of the eye frame (no eyebrows)
    ".deeeeed....",  #       rectangular eyes in a dark frame
    ".dggkkgd....",
    ".dGGkkGd....",  #       black pupils
    ".ddddddd....",  # 27.0
    "..sssss.....",
    ".s..........",
    ".s..........",
    "..s.....dddd",  # 26.0  frown: the top of the mouth arches up in the middle
    "..s...ddTTdT",
    "..s..ddTTTdT",  #       upper teeth
    ".....ddddddd",  # 25.0  bite line
    ".....dtTTdTT",  #       lower teeth
    ".....ddddddd",
    "....ss......",  #       shadow under the drooping corners
    "............",
    "......ssssss",  # 24.0  chin
]
FACE_KEY = {".": FACE, "l": FACE_LIGHT, "s": FACE_SHADE, "m": FACE_MID, "d": FACE_DARK,
            "g": EYE_GREEN, "G": EYE_GREEN_LIGHT, "e": EYE_GREEN_DARK, "k": PUPIL, "w": GLINT,
            "T": TEETH, "t": TEETH_SHADE}
assert all(len(r) == 12 for r in FACE_ROWS) and len(FACE_ROWS) == 28


def paint_skull(face, x, y, z, b, key):
    """The face inside the hood, drawn from FACE_ROWS; it fades to shade toward the hood."""
    if face != "front":
        return NECK_DARK if face == "bottom" else CRIMSON_DEEP
    col = min(11, max(0, math.floor((3.0 - abs(x)) * FACE_DENSITY)))
    row = min(27, max(0, math.floor((31.0 - y) * FACE_DENSITY)))
    ch = FACE_ROWS[row][col]
    if ch == ".":
        if face_opening(x, y) > 0.85 or under_epitaph(x, y):
            return FACE_SHADE
        return jitter(FACE, key, 2)
    return FACE_KEY[ch]


def head_u(face, x, z):
    """Distance around the head, mirror-symmetric about the centre line (x = 0)."""
    ax = abs(x)
    if face == "front":
        return ax
    if face in ("left", "right"):
        return 4 + (z + 4)
    return 12 + (4 - ax)


def paint_hood(face, x, y, z, b, key):
    """The crimson hood around the head: open, rounded face hole in front, and the same white
    diamond lattice as the body all over it."""
    if face == "bottom":
        return None
    if face == "front":
        e = face_opening(x, y)
        if e < 1.0:
            return None  # the face shows through
        if e < 1.3:
            return CRIMSON_LIGHT  # lit rim around the face hole
    if face == "top":
        # over the top the lattice carries on from the front (z = -4) to the back (z = 4)
        return lattice(abs(x), 32 - (z + 4), phase=3, key=key)
    if y < 24.75:
        return CRIMSON_DARK  # shadow along the bottom edge
    return lattice(head_u(face, x, z), y, phase=3, key=key)


def paint_epitaph_rim(face, x, y, z, b, key):
    """The grey ring around Epitaph's pink face, darker at its outer edge."""
    if face == "back":
        return None  # flat against the face behind it
    if face == "top":
        return EPITAPH_RIM_LIGHT
    if face == "bottom":
        return EPITAPH_RIM_DARK
    if face != "front":
        return EPITAPH_RIM_SHADE
    return EPITAPH_RIM_SHADE if math.hypot(x, y - EPI_CY) > EPI_RIM_R - 0.25 else EPITAPH_RIM


# Epitaph's round face at FACE_DENSITY, radius EPI_R. Each row is the right half, outer edge
# first; the left half is its mirror. Rows run top to bottom, a quarter pixel each. It looks mad
# without eyebrows: round eyes shadowed by a lid that slopes down toward the middle, and bared
# clenched teeth in a frown.
# Everything stays inside the raised top of the dome, so no step cuts through the face.
EPITAPH_FACE = [
    "SSSPLLL",  # top
    "SPPPPLL",
    "PPPPPPP",
    "PPPEEPP",  #       round eyes; a dark lid shadow inside each one slopes down toward
    "PPGGEEP",  #       the middle, so it glares without eyebrows
    "PPGGGGP",  #       the small pupils (low and inward) are their own bones, in front of
    "PPPGGGP",  #       the face, so they can look around (epitaph_pupils)
    "PPPPPPP",  #       centre
    "PPPPDDD",  #       frown: the mouth arches up in the middle
    "PPPDTDT",  #       bared, clenched teeth
    "PPDTTDT",
    "PPDDDDD",
    "SPPPPPP",
    "SSPPPPP",  # bottom
]
EPITAPH_FACE_KEY = {"P": EPITAPH_PINK, "L": EPITAPH_LIGHT, "S": EPITAPH_SHADE, "D": EPITAPH_MOUTH,
                    "G": EPITAPH_EYE, "E": EPITAPH_EYE_LID, "K": PUPIL, "T": TEETH}
assert all(len(r) == 7 for r in EPITAPH_FACE) and len(EPITAPH_FACE) == 14


def paint_epitaph_face(face, x, y, z, b, key):
    """Epitaph's round pink face, domed: the face is drawn on the front of every layer (by x
    and y, so it lines up), the stepped sides are shaded pink."""
    if face == "back":
        return None  # flat against the layer or face behind it
    if face == "top":
        return EPITAPH_LIGHT
    if face == "bottom":
        return EPITAPH_DARK
    if face != "front":
        return EPITAPH_SHADE
    r = math.hypot(x, y - EPI_CY)
    col = min(6, max(0, math.floor((EPI_R - abs(x)) * FACE_DENSITY)))
    row = min(13, max(0, math.floor((EPI_CY + EPI_R - y) * FACE_DENSITY)))
    ch = EPITAPH_FACE[row][col]
    if ch == "P" and r > EPI_R - 0.3:
        return EPITAPH_SHADE  # darker rim so the dome reads as round
    return EPITAPH_FACE_KEY[ch]


def paint_epitaph_pupil(face, x, y, z, b, key):
    return None if face == "back" else PUPIL


# ------------------------------------------------------------------ body painters
def paint_torso(face, x, y, z, b, key):
    if face == "top":
        return NECK if abs(x) < 2.5 else ARMOR_SHADE
    if face == "bottom":
        return CRIMSON_DEEP
    if y > 23.5:
        # dark neck ring with two studs at the front
        if face == "front" and stud(abs(x) - 1.75, y - 23.75, 0.3):
            return LATTICE_LIGHT
        return NECK
    if y < 13.0:
        return CRIMSON_DEEP  # under the belt
    if y < ABS_TOP:
        return ARMOR_LINE    # dark grooves between the abdomen rings
    return lattice(torso_u(face, x, z), y, phase=3, key=key)


def paint_abs(face, x, y, z, b, key):
    """One abdomen ring, wrapped all the way round: lit top edge, shaded bottom edge, a crease
    down the middle front and back, and darker on the sides where it turns away."""
    _, _, y0, y1, _, _ = b
    if face == "top":
        return ARMOR_WHITE
    if face == "bottom":
        return ARMOR_LINE
    if y > y1 - 0.5:
        return ARMOR_LIGHT if face != "right" and face != "left" else ARMOR_WHITE
    if y < y0 + 0.5:
        return ARMOR_GREY
    if face in ("front", "back") and abs(x) < 0.25:
        return ARMOR_GREY      # centre crease
    if face in ("left", "right"):
        return ARMOR_SHADE
    return jitter(ARMOR_WHITE, key, 2)


def paint_abs_bulge(face, x, y, z, b, key):
    """The rounded front of an abdomen ring: bright in the middle, shaded toward its edges."""
    x0, x1, y0, y1, _, _ = b
    if face == "back":
        return None  # hidden against the ring behind it
    if face == "top":
        return ARMOR_LIGHT
    if face == "bottom":
        return ARMOR_GREY
    if face in ("left", "right"):
        return ARMOR_SHADE
    if abs(x) < 0.25:
        return ARMOR_GREY      # centre crease
    if y > y1 - 0.5:
        return ARMOR_LIGHT
    if abs(x) > x1 - 0.5:
        return ARMOR_SHADE     # rounds off toward the sides
    return jitter(ARMOR_WHITE, key, 2)


def paint_belt(face, x, y, z, b, key):
    ax = abs(x)
    if face == "top":
        return ARMOR_GREY
    if face == "bottom":
        return ARMOR_LINE
    if y < 11.5:
        return ARMOR_LINE
    if face == "front" and ax < 1.25:
        if ax > 1.0 or y > 12.5:
            return ARMOR_DARK  # buckle outline
        return ARMOR_LIGHT
    if y > 12.5:
        return ARMOR_SHADE
    if face == "front" and stud(ax - 2.75, y - 12.0, 0.35):
        return ARMOR_LIGHT
    return ARMOR_GREY


# ------------------------------------------------------------------ arm painters (right side)
def paint_arm(face, x, y, z, b, key):
    if face == "top":
        return CRIMSON_DEEP
    if face == "bottom":
        # fingertips from below: green nails along the front half
        return NAIL_GREEN if z < 0 else SKIN_SHADE
    if y > 20.5:
        return CRIMSON_DEEP  # shadow under the shoulder pad
    if y < 15.0:  # white hand
        if y < 12.5:
            return NAIL_GREEN if face != "back" else SKIN_SHADE
        if face == "front":
            # finger gaps
            fx = (x - b[0]) % 1.0
            if y < 14.0 and fx < 0.25:
                return SKIN_SHADE
        if 14.0 < y < 14.5:
            return SKIN_SHADE  # knuckle line
        return SKIN
    if y < 17.5:
        return ARMOR_DARK  # under the bracer
    return lattice(limb_u(face, x, z, b), y, period=LIMB_PERIOD, phase=1, key=key)


def paint_joint(face, x, y, z, b, key):
    return CRIMSON_DEEP


def paint_wrist(face, x, y, z, b, key):
    return SKIN_SHADE


def paint_bracer(face, x, y, z, b, key):
    if face in ("top", "bottom"):
        return ARMOR_GREY
    if y > 17.0:
        return ARMOR_WHITE
    if y < 15.5:
        return ARMOR_LINE
    if face == "right" and stud(z, y - 16.25, 0.4):
        return ARMOR_LIGHT  # rivet on the outer side
    return ARMOR_GREY


def paint_pad(face, x, y, z, b, key):
    """Big shoulder pad: bright top, white band, rivet, dark rim at the bottom edge."""
    x0, x1, y0, y1, z0, z1 = b
    if face == "top":
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        edge = max(abs(x - cx) / ((x1 - x0) / 2), abs(z - cz) / ((z1 - z0) / 2))
        return ARMOR_SHADE if edge > 0.8 else ARMOR_WHITE
    if face == "bottom":
        return ARMOR_LINE
    if y < y0 + 0.5:
        return ARMOR_LINE
    if y < y0 + 1.0:
        return ARMOR_GREY
    if face in ("front", "back") and stud(x - (x0 + x1) / 2, y - (y0 + 1.75), 0.45):
        return ARMOR_GREY
    if face == "right" and stud(z - (z0 + z1) / 2, y - (y0 + 1.75), 0.45):
        return ARMOR_GREY
    return ARMOR_LIGHT if y > y1 - 0.5 else jitter(ARMOR_WHITE, key, 2)


def paint_pad_top(face, x, y, z, b, key):
    if face == "top":
        return ARMOR_LIGHT
    return ARMOR_WHITE


def paint_pad_cap(face, x, y, z, b, key):
    return ARMOR_LIGHT if face == "top" else ARMOR_WHITE


# ------------------------------------------------------------------ leg painters (right side)
def paint_leg(face, x, y, z, b, key):
    if face == "top":
        return CRIMSON_DEEP
    if face == "bottom":
        return SOLE_GREEN
    if y > 11.0:
        return CRIMSON_DEEP  # under the belt
    if y < 3.0:
        return ARMOR_GREY    # inside the boot
    return lattice(limb_u(face, x, z, b), y, period=LIMB_PERIOD, phase=2, key=key)


def paint_knee(face, x, y, z, b, key):
    x0, x1, y0, y1, _, _ = b
    if face != "front":
        return ARMOR_GREY
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    # diamond-shaped guard; outside the diamond is dark trim
    dd = abs(x - cx) / 1.5 + abs(y - cy) / 1.25
    if dd > 1.0:
        return ARMOR_DARK
    return ARMOR_LIGHT if y > cy else ARMOR_WHITE


def paint_knee_point(face, x, y, z, b, key):
    return ARMOR_LIGHT if face in ("front", "top") else ARMOR_SHADE


def paint_boot(face, x, y, z, b, key):
    if face == "bottom":
        return SOLE_GREEN
    if face == "top":
        return ARMOR_WHITE
    if y < 0.75:
        return SOLE_GREEN
    if y > 2.5:
        return ARMOR_GREY   # cuff
    if face == "front" and y > 1.5:
        return ARMOR_LIGHT  # toe cap highlight
    return jitter(ARMOR_WHITE, key, 2)


PAINTERS = {
    "skull": paint_skull, "hood": paint_hood,
    "epitaph_face": paint_epitaph_face, "epitaph_rim": paint_epitaph_rim, "epitaph_pupil": paint_epitaph_pupil,
    "torso": paint_torso, "abs": paint_abs, "abs_bulge": paint_abs_bulge, "belt": paint_belt,
    "arm": paint_arm, "joint": paint_joint, "wrist": paint_wrist, "bracer": paint_bracer, "pad": paint_pad, "pad_top": paint_pad_top, "pad_cap": paint_pad_cap,
    "leg": paint_leg, "knee": paint_knee, "knee_point": paint_knee_point, "boot": paint_boot,
}


# ------------------------------------------------------------------ texture + UVs
def paint_face(c, face):
    """Returns a texel grid (rows of colours or None) for one face."""
    fw, fh = face_size(c, face)
    d = c["hd"].get(face, DENSITY)
    tw, th = max(1, math.ceil(fw * d - 1e-9)), max(1, math.ceil(fh * d - 1e-9))
    painter = PAINTERS[c["paint"]]
    b = bounds(c)
    canon_face = SWAP_SIDE.get(face, face) if c["mirror"] else face
    rows = []
    for tr in range(th):
        row = []
        for tc in range(tw):
            s, t = (tc + 0.5) / tw * fw, (tr + 0.5) / th * fh
            x, y, z = surface_point(c, face, s, t)
            if c["mirror"]:
                x = -x
            key = (c["paint"], canon_face, round(x * 4), round(y * 4), round(z * 4))
            row.append(painter(canon_face, x, y, z, b, key))
        rows.append(row)
    return rows


def build_texture_and_uvs():
    regions = []
    for bone in BONES:
        for c in bone["cubes"]:
            c["uv"] = {}
            for face in FACES:
                rows = paint_face(c, face)
                if all(px is None for row in rows for px in row):
                    continue  # fully transparent: leave the face out of the model
                regions.append((c, face, rows))
    # shelf-pack, tallest first
    regions.sort(key=lambda r: -len(r[2]))
    img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    px = img.load()
    x = y = shelf = 0
    for c, face, rows in regions:
        th, tw = len(rows), len(rows[0])
        if x + tw > TEX_W:
            x, y, shelf = 0, y + shelf, 0
        assert y + th <= TEX_H, "texture is full"
        for r, row in enumerate(rows):
            for col, colour in enumerate(row):
                if colour is not None:
                    px[x + col, y + r] = tuple(colour) + (255,)
        c["uv"][FACE_JSON[face]] = {"uv": [x, y], "uv_size": [tw, th]}
        x += tw
        shelf = max(shelf, th)
    return img


def build_geo():
    bones = []
    for b in BONES:
        out = {"name": b["name"], "pivot": b["pivot"]}
        if "parent" in b:
            out["parent"] = b["parent"]
        cubes = []
        for c in b["cubes"]:
            cj = {"origin": c["origin"], "size": c["size"], "uv": c["uv"]}
            if c["inflate"]:
                cj["inflate"] = c["inflate"]
            cubes.append(cj)
        if cubes:
            out["cubes"] = cubes
        bones.append(out)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry." + NAME,
                "texture_width": TEX_W,
                "texture_height": TEX_H,
                "visible_bounds_width": 3,
                "visible_bounds_height": 3.5,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": bones,
        }],
    }


# ------------------------------------------------------------------ animation
IDLE_LENGTH = 4.0  # seconds per loop
IDLE_STEPS = 16


def idle_pose(t):
    """Idle pose at time t (seconds): floating, chest out, head down in a glare, elbows and
    knees bent, hands half curled, everything breathing slightly."""
    s = math.sin(2 * math.pi * t / IDLE_LENGTH)
    s2 = math.sin(2 * math.pi * t / IDLE_LENGTH + 1.2)
    return {
        "root": {"position": [0, 1.0 + 1.0 * s, 0]},
        "body": {"rotation": [3 + 1.0 * s2, 0, 0]},
        "head": {"rotation": [6 + 1.5 * s2, 0, 0]},
        # the shoulders' position only moves in the block (rolled forward); zero here so every
        # animation moves the same channels
        "right_arm": {"rotation": [-4 + 3 * s2, 0, 8 + 2 * s], "position": [0, 0, 0]},
        "left_arm": {"rotation": [-4 - 3 * s2, 0, -8 - 2 * s], "position": [0, 0, 0]},
        "right_forearm": {"rotation": [-22 + 4 * s, 0, 0]},
        "left_forearm": {"rotation": [-22 - 4 * s, 0, 0]},
        "right_hand": {"rotation": [-12, 0, 0]},
        "left_hand": {"rotation": [-12, 0, 0]},
        "right_leg": {"rotation": [-6 + 3 * s2, 0, 2]},
        "left_leg": {"rotation": [-12 - 3 * s2, 0, -2]},
        "right_shin": {"rotation": [18 + 3 * s, 0, 0]},
        "left_shin": {"rotation": [26 - 3 * s, 0, 0]},
    }


# Summon plays once while the Stand comes out of the owner's body (StandEntity.EMERGE_TICKS = 8
# ticks = 0.4 s), then the idle loop takes over. Unsummon plays while it goes back in
# (RETRACT_TICKS = 6 ticks = 0.3 s) and holds its last frame until the Stand is gone.
SUMMON_LENGTH = 0.4
UNSUMMON_LENGTH = 0.3
ANIM_STEP = 0.05   # seconds between generated keyframes

# Rising out: chest thrown forward, head back, legs trailing; the arms stay down by its sides.
SUMMON_START = {
    "root": {"position": [0, -2.0, 0]},
    "body": {"rotation": [-14, 0, 0]},
    "head": {"rotation": [-20, 0, 0]},
    "right_arm": {"rotation": [12, 0, 4]},
    "left_arm": {"rotation": [12, 0, -4]},
    "right_forearm": {"rotation": [-6, 0, 0]},
    "left_forearm": {"rotation": [-6, 0, 0]},
    "right_hand": {"rotation": [-4, 0, 0]},
    "left_hand": {"rotation": [-4, 0, 0]},
    "right_leg": {"rotation": [12, 0, 8]},
    "left_leg": {"rotation": [12, 0, -8]},
    "right_shin": {"rotation": [20, 0, 0]},
    "left_shin": {"rotation": [20, 0, 0]},
}

# Going back in: curling up, hunched, arms pulled in across the chest, knees drawn up.
UNSUMMON_END = {
    "root": {"position": [0, 1.0, 0]},
    "body": {"rotation": [24, 0, 0]},
    "head": {"rotation": [22, 0, 0]},
    "right_arm": {"rotation": [-55, -20, -10]},
    "left_arm": {"rotation": [-55, 20, 10]},
    "right_forearm": {"rotation": [-80, 0, 0]},
    "left_forearm": {"rotation": [-80, 0, 0]},
    "right_hand": {"rotation": [-20, 0, 0]},
    "left_hand": {"rotation": [-20, 0, 0]},
    "right_leg": {"rotation": [-40, 0, 2]},
    "left_leg": {"rotation": [-40, 0, -2]},
    "right_shin": {"rotation": [70, 0, 0]},
    "left_shin": {"rotation": [70, 0, 0]},
}


def blend_pose(a, b, w):
    """a blended toward b by w. A channel only one of them has counts as zero in the other."""
    def union(x, y):
        return list(x) + [k for k in y if k not in x]
    out = {}
    for bone in union(a, b):
        ca, cb = a.get(bone, {}), b.get(bone, {})
        out[bone] = {ch: [x + (y - x) * w for x, y in zip(ca.get(ch, (0, 0, 0)), cb.get(ch, (0, 0, 0)))]
                     for ch in union(ca, cb)}
    return out


def ease_out_cubic(x):
    return 1 - (1 - x) ** 3


def ease_in_cubic(x):
    return x ** 3


def summon_pose(t):
    """Summon pose at time t (seconds): from the burst-out pose into the first idle frame."""
    return blend_pose(SUMMON_START, idle_pose(0), ease_out_cubic(min(1.0, t / SUMMON_LENGTH)))


def unsummon_pose(t):
    """Unsummon pose at time t (seconds): from the first idle frame into the curled-up pose."""
    return blend_pose(idle_pose(0), UNSUMMON_END, ease_in_cubic(min(1.0, t / UNSUMMON_LENGTH)))


# ---- basic attack combo (left click) and block (right click)
# Each swipe is 0.4 s (StandEntity.ATTACK_TICKS covers it). The strike lands at 0.15 s, when the server
# applies the hit (StandCombat.HIT_DELAY_TICKS = 3 ticks). Every pose starts and ends on the first idle
# frame, so the hand-over to and from the idle is clean. Rotation signs (from preview renders): -x swings
# an arm or leg forward/up, a forearm -x bends up; +z lifts the right arm outward (-z the left); body +y
# turns the Stand to its own right.
CHOP_LENGTH = 0.4
CHOP_STEP = 0.0125  # swipes are fast: sample them often so the arc stays round


def posed(changes, base=None):
    """The first idle frame (or `base`) with some bones changed."""
    pose = {b: {c: list(v) for c, v in ch.items()} for b, ch in (base or idle_pose(0)).items()}
    for bone, channels in changes.items():
        pose[bone].update({c: list(v) for c, v in channels.items()})
    return pose


def mirrored(pose):
    """The same pose done with the other hand: left and right swap, sideways rotations flip."""
    out = {}
    for bone, channels in pose.items():
        other = bone.replace("right_", "@").replace("left_", "right_").replace("@", "left_")
        flipped = {}
        for channel, (x, y, z) in channels.items():
            flipped[channel] = [-x, y, z] if channel == "position" else [x, -y, -z]
        out[other] = flipped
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


# The combo is three swipes, not punches: the arm stays long and sweeps a wide arc across the
# Stand's front (its owner sees it from behind, so the arc crosses their screen). A middle key keeps
# the arm on the arc instead of cutting straight from the wind-up to the end.
# Swipe 1: right hand, a falling diagonal from high behind the right shoulder to low on the left.
SWIPE1_WINDUP = posed({
    "root": {"position": [0, 0.8, 0]},
    "body": {"rotation": [-4, 32, 0]},
    "head": {"rotation": [0, -22, 0]},
    "right_arm": {"rotation": [-125, 75, 0]},
    "right_forearm": {"rotation": [-25, 0, 0]},
    "right_hand": {"rotation": [0, 0, 0]},
    "left_arm": {"rotation": [-50, 0, -10]},
    "left_forearm": {"rotation": [-70, 0, 0]},
    "right_leg": {"rotation": [6, 0, 4]},
    "left_leg": {"rotation": [-14, 0, -4]},
})
SWIPE1_MID = posed({
    "root": {"position": [0, 0.4, 0]},
    "body": {"rotation": [6, 0, 0]},
    "head": {"rotation": [4, 0, 0]},
    "right_arm": {"rotation": [-100, 10, 0]},
    "right_forearm": {"rotation": [-4, 0, 0]},
    "left_arm": {"rotation": [-20, 0, -14]},
    "left_forearm": {"rotation": [-65, 0, 0]},
    "right_leg": {"rotation": [-10, 0, 4]},
    "left_leg": {"rotation": [0, 0, -4]},
}, base=SWIPE1_WINDUP)
SWIPE1_STRIKE = posed({
    "root": {"position": [0, 0.0, 0]},
    "body": {"rotation": [12, -34, 0]},
    "head": {"rotation": [8, 26, 0]},
    "right_arm": {"rotation": [-72, -55, 0]},
    "right_forearm": {"rotation": [0, 0, 0]},
    "right_hand": {"rotation": [0, 0, 0]},
    "left_arm": {"rotation": [12, 0, -20]},
    "left_forearm": {"rotation": [-60, 0, 0]},
    "right_leg": {"rotation": [-24, 0, 4]},
    "left_leg": {"rotation": [10, 0, -4]},
    "right_shin": {"rotation": [30, 0, 0]},
    "left_shin": {"rotation": [16, 0, 0]},
}, base=SWIPE1_WINDUP)
SWIPE1_FOLLOW = posed({
    "body": {"rotation": [14, -40, 0]},
    "head": {"rotation": [8, 30, 0]},
    "right_arm": {"rotation": [-64, -72, 0]},
}, base=SWIPE1_STRIKE)
# The strike pose is reached at SWIPE_HIT, when the server lands the hit (StandCombat.HIT_DELAY_TICKS).
SWIPE_HIT = 0.15
chop1_pose = timeline([(0.0, idle_pose(0)), (0.09, SWIPE1_WINDUP), (0.12, SWIPE1_MID), (SWIPE_HIT, SWIPE1_STRIKE),
                       (0.24, SWIPE1_FOLLOW), (CHOP_LENGTH, idle_pose(0))])

# Swipe 2: the same swipe with the left hand (its mirror image), so the arcs alternate.
chop2_pose = timeline([(0.0, idle_pose(0)), (0.09, mirrored(SWIPE1_WINDUP)), (0.12, mirrored(SWIPE1_MID)),
                       (SWIPE_HIT, mirrored(SWIPE1_STRIKE)), (0.24, mirrored(SWIPE1_FOLLOW)),
                       (CHOP_LENGTH, idle_pose(0))])

# Swipe 3, the finisher: both arms crossed in front of the chest, then flung out to the sides in an X.
# The right arm crosses a little higher than the left so they don't pass through each other.
SWIPE3_WINDUP = posed({
    "root": {"position": [0, 1.6, 0]},
    "body": {"rotation": [-10, 0, 0]},
    "head": {"rotation": [-4, 0, 0]},
    "right_arm": {"rotation": [-112, -42, 0]},
    "left_arm": {"rotation": [-98, 42, 0]},
    "right_forearm": {"rotation": [-62, 0, 0]},
    "left_forearm": {"rotation": [-62, 0, 0]},
    "right_hand": {"rotation": [0, 0, 0]},
    "left_hand": {"rotation": [0, 0, 0]},
    "right_leg": {"rotation": [-4, 0, 3]},
    "left_leg": {"rotation": [-4, 0, -3]},
    "right_shin": {"rotation": [10, 0, 0]},
    "left_shin": {"rotation": [10, 0, 0]},
})
SWIPE3_MID = posed({
    "root": {"position": [0, 0.6, 0]},
    "body": {"rotation": [4, 0, 0]},
    "right_arm": {"rotation": [-96, 8, 0]},
    "left_arm": {"rotation": [-96, -8, 0]},
    "right_forearm": {"rotation": [-10, 0, 0]},
    "left_forearm": {"rotation": [-10, 0, 0]},
}, base=SWIPE3_WINDUP)
SWIPE3_STRIKE = posed({
    "root": {"position": [0, -0.6, 0]},
    "body": {"rotation": [16, 0, 0]},
    "head": {"rotation": [10, 0, 0]},
    "right_arm": {"rotation": [-78, 70, 0]},
    "left_arm": {"rotation": [-78, -70, 0]},
    "right_forearm": {"rotation": [0, 0, 0]},
    "left_forearm": {"rotation": [0, 0, 0]},
    "right_leg": {"rotation": [-8, 0, 12]},
    "left_leg": {"rotation": [-8, 0, -12]},
    "right_shin": {"rotation": [24, 0, 0]},
    "left_shin": {"rotation": [24, 0, 0]},
})
SWIPE3_FOLLOW = posed({
    "right_arm": {"rotation": [-66, 86, 0]},
    "left_arm": {"rotation": [-66, -86, 0]},
}, base=SWIPE3_STRIKE)
chop3_pose = timeline([(0.0, idle_pose(0)), (0.1, SWIPE3_WINDUP), (0.125, SWIPE3_MID), (SWIPE_HIT, SWIPE3_STRIKE),
                       (0.25, SWIPE3_FOLLOW), (CHOP_LENGTH, idle_pose(0))])

# ---- Donut Punch (Z): a 0.5 s wind-up, then an underhand blow: the right fist swings from low behind the
# hip, forward and up, in through the chest and out of the back (not a straight jab).
# The fist goes in at DONUT_HIT, when the server lands it (the config's donutPunchWindupTicks, 10 = 0.5 s).
# The Stand stays out in front for StandEntity.ATTACK_HOLD_TICKS (1.2 s), so the whole move fits in that.
DONUT_LENGTH = 0.95
DONUT_HIT = 0.5
# Crouched and coiled: hunched forward and turned to its own right, the right arm hanging back low behind
# the hip, the left arm out in front; knees bent deep. The head keeps glaring up at the target.
DONUT_WINDUP = posed({
    "root": {"position": [0, -1.2, 0.8]},
    "body": {"rotation": [16, 34, 0]},
    "head": {"rotation": [-14, -28, 0]},
    "right_arm": {"rotation": [48, 10, 14]},
    "right_forearm": {"rotation": [-18, 0, 0]},
    "right_hand": {"rotation": [-10, 0, 0]},
    "left_arm": {"rotation": [-48, -12, -10]},
    "left_forearm": {"rotation": [-50, 0, 0]},
    "left_hand": {"rotation": [0, 0, 0]},
    "right_leg": {"rotation": [-24, 0, 6]},
    "left_leg": {"rotation": [-40, 0, -6]},
    "right_shin": {"rotation": [44, 0, 0]},
    "left_shin": {"rotation": [50, 0, 0]},
})
# Wound tighter just before it goes: lower, turned further, the arm further back.
DONUT_COIL = posed({
    "root": {"position": [0, -1.6, 1.2]},
    "body": {"rotation": [20, 40, 0]},
    "head": {"rotation": [-18, -34, 0]},
    "right_arm": {"rotation": [58, 12, 16]},
}, base=DONUT_WINDUP)
# Half way: the arm sweeps past low in front (this key keeps the fist on the underhand arc), the body
# starting to rise and turn back.
DONUT_SWING = posed({
    "root": {"position": [0, -0.8, -1.2]},
    "body": {"rotation": [10, 5, 0]},
    "head": {"rotation": [-12, -5, 0]},
    "right_arm": {"rotation": [-30, 14, 4]},
    "right_forearm": {"rotation": [-10, 0, 0]},
    "left_arm": {"rotation": [-10, 0, -14]},
    "left_forearm": {"rotation": [-60, 0, 0]},
}, base=DONUT_COIL)
# In: risen out of the crouch and lunging, chest out, body whipped round to its left; the right arm
# straight, forward and up (turned back to the right, so it goes in straight ahead); the left arm yanked back.
DONUT_STRIKE = posed({
    "root": {"position": [0, 0.6, -3.0]},
    "body": {"rotation": [-6, -22, 0]},
    "head": {"rotation": [-12, 16, 0]},
    "right_arm": {"rotation": [-112, 22, 0]},
    "right_forearm": {"rotation": [0, 0, 0]},
    "right_hand": {"rotation": [0, 0, 0]},
    "left_arm": {"rotation": [30, 0, -16]},
    "left_forearm": {"rotation": [-80, 0, 0]},
    "left_hand": {"rotation": [-10, 0, 0]},
    "right_leg": {"rotation": [26, 0, 6]},
    "left_leg": {"rotation": [-34, 0, -6]},
    "right_shin": {"rotation": [12, 0, 0]},
    "left_shin": {"rotation": [34, 0, 0]},
})
# Held through the body for a moment, driven a little further up and in.
DONUT_THROUGH = posed({
    "root": {"position": [0, 0.8, -3.4]},
    "body": {"rotation": [-8, -26, 0]},
    "right_arm": {"rotation": [-120, 24, 0]},
}, base=DONUT_STRIKE)
donut_punch_pose = timeline([(0.0, idle_pose(0)), (0.3, DONUT_WINDUP), (0.42, DONUT_COIL), (0.47, DONUT_SWING),
                             (DONUT_HIT, DONUT_STRIKE), (0.66, DONUT_THROUGH), (DONUT_LENGTH, idle_pose(0))])

# ---- Time Skip (X): the user blinks a few blocks; King Crimson streaks after them, stretched out like
# something moving too fast (pitched forward, arms and legs swept back), then floats back to the idle.
# It stays at its usual spot behind the shoulder (it doesn't step out in front).
TIME_SKIP_LENGTH = 0.5
TIME_SKIP_STREAK = posed({
    "root": {"position": [0, 0.6, -0.8]},
    "body": {"rotation": [30, 0, 0]},
    "head": {"rotation": [-18, 0, 0]},
    "right_arm": {"rotation": [54, 0, 12]},
    "left_arm": {"rotation": [54, 0, -12]},
    "right_forearm": {"rotation": [-8, 0, 0]},
    "left_forearm": {"rotation": [-8, 0, 0]},
    "right_hand": {"rotation": [10, 0, 0]},
    "left_hand": {"rotation": [10, 0, 0]},
    "right_leg": {"rotation": [34, 0, 4]},
    "left_leg": {"rotation": [20, 0, -4]},
    "right_shin": {"rotation": [36, 0, 0]},
    "left_shin": {"rotation": [24, 0, 0]},
})
# Easing out of it: still stretched, less so.
TIME_SKIP_SETTLE = posed({
    "root": {"position": [0, 0.8, -0.4]},
    "body": {"rotation": [16, 0, 0]},
    "head": {"rotation": [-6, 0, 0]},
    "right_arm": {"rotation": [26, 0, 10]},
    "left_arm": {"rotation": [26, 0, -10]},
    "right_leg": {"rotation": [14, 0, 3]},
    "left_leg": {"rotation": [4, 0, -3]},
}, base=TIME_SKIP_STREAK)
time_skip_pose = timeline([(0.0, idle_pose(0)), (0.06, TIME_SKIP_STREAK), (0.2, TIME_SKIP_SETTLE),
                           (TIME_SKIP_LENGTH, idle_pose(0))])

# ---- Epitaph (C): King Crimson leans in so the face on its forehead glares straight ahead, and rises a
# little, tense: arms held out from its sides, hands bent back with the fingers flared. Held a moment, then
# back to the idle (the forehead's eyes keep looking around after that). The lean is mostly the body's (from
# the waist): the head only tips a little past the idle, since tipping it far on its own lifts the back of the
# head off the body and shows its dark underside, which is what the owner sees from behind (the user saw that
# as a glitch in the head when Epitaph started).
EPITAPH_LENGTH = 0.9
EPITAPH_FOCUS = posed({
    "root": {"position": [0, 1.8, 0]},
    "body": {"rotation": [16, 0, 0]},
    "head": {"rotation": [12, 0, 0]},
    "right_arm": {"rotation": [-16, 0, 28]},
    "left_arm": {"rotation": [-16, 0, -28]},
    "right_forearm": {"rotation": [-36, 0, 0]},
    "left_forearm": {"rotation": [-36, 0, 0]},
    "right_hand": {"rotation": [34, 0, 0]},
    "left_hand": {"rotation": [34, 0, 0]},
    "right_leg": {"rotation": [-10, 0, 5]},
    "left_leg": {"rotation": [-16, 0, -5]},
})
EPITAPH_HOLD = posed({
    "root": {"position": [0, 2.0, 0]},
    "body": {"rotation": [17, 0, 0]},
    "head": {"rotation": [13, 0, 0]},
    "right_arm": {"rotation": [-18, 0, 31]},
    "left_arm": {"rotation": [-18, 0, -31]},
}, base=EPITAPH_FOCUS)
epitaph_pose = timeline([(0.0, idle_pose(0)), (0.18, EPITAPH_FOCUS), (0.55, EPITAPH_HOLD),
                         (EPITAPH_LENGTH, idle_pose(0))])

# ---- Time Erase (V): "King Crimson!": it draws in (arms crossed low, hunched), then throws its arms out
# wide to the sides, chest out and head back, rising, holds that while the world goes, and settles.
TIME_ERASE_LENGTH = 1.1
TIME_ERASE_GATHER = posed({
    "root": {"position": [0, -0.4, 0]},
    "body": {"rotation": [14, 0, 0]},
    "head": {"rotation": [12, 0, 0]},
    "right_arm": {"rotation": [-62, -38, 0]},
    "left_arm": {"rotation": [-58, 38, 0]},
    "right_forearm": {"rotation": [-56, 0, 0]},
    "left_forearm": {"rotation": [-56, 0, 0]},
    "right_hand": {"rotation": [-20, 0, 0]},
    "left_hand": {"rotation": [-20, 0, 0]},
    "right_leg": {"rotation": [-14, 0, 3]},
    "left_leg": {"rotation": [-14, 0, -3]},
    "right_shin": {"rotation": [30, 0, 0]},
    "left_shin": {"rotation": [30, 0, 0]},
})
TIME_ERASE_SPREAD = posed({
    "root": {"position": [0, 2.4, 0]},
    "body": {"rotation": [-14, 0, 0]},
    "head": {"rotation": [-22, 0, 0]},
    "right_arm": {"rotation": [-14, 0, 104]},
    "left_arm": {"rotation": [-14, 0, -104]},
    "right_forearm": {"rotation": [-8, 0, 0]},
    "left_forearm": {"rotation": [-8, 0, 0]},
    "right_hand": {"rotation": [14, 0, 0]},
    "left_hand": {"rotation": [14, 0, 0]},
    "right_leg": {"rotation": [-2, 0, 12]},
    "left_leg": {"rotation": [-2, 0, -12]},
    "right_shin": {"rotation": [8, 0, 0]},
    "left_shin": {"rotation": [8, 0, 0]},
})
TIME_ERASE_HELD = posed({
    "root": {"position": [0, 2.7, 0]},
    "body": {"rotation": [-16, 0, 0]},
    "head": {"rotation": [-25, 0, 0]},
    "right_arm": {"rotation": [-16, 0, 108]},
    "left_arm": {"rotation": [-16, 0, -108]},
}, base=TIME_ERASE_SPREAD)
time_erase_pose = timeline([(0.0, idle_pose(0)), (0.14, TIME_ERASE_GATHER), (0.32, TIME_ERASE_SPREAD),
                            (0.75, TIME_ERASE_HELD), (TIME_ERASE_LENGTH, idle_pose(0))])

# Block: forearms crossed in an X out in front of the face (not against it), elbows forward, head
# straight up behind them, legs braced. The game stops the head following the owner's look while the
# Stand guards (StandModel), so it never tips into the arms. Loops.
BLOCK_LENGTH = 2.0
BLOCK_STEPS = 8


def block_pose(t):
    s = math.sin(2 * math.pi * t / BLOCK_LENGTH)
    return posed({
        "root": {"position": [0, 0.3 + 0.3 * s, 0]},
        "body": {"rotation": [6 + 1 * s, 0, 0]},
        "head": {"rotation": [0, 0, 0]},
        # The arm is short (4 px upper arm, 3 px forearm, 3 px hand), so the shoulders roll forward
        # 4 px (and a little up and in) to fit the crossed forearms in front of the face.
        "right_arm": {"rotation": [-95 + 1.5 * s, -15, 0], "position": [0.5, 1, -4]},
        "left_arm": {"rotation": [-92 - 1.5 * s, 15, 0], "position": [-0.5, 1, -4]},
        "right_forearm": {"rotation": [-75, -60, 0]},  # forearms tipped inward: they cross in an X
        "left_forearm": {"rotation": [-78, 60, 0]},
        "right_hand": {"rotation": [-10, 0, 0]},
        "left_hand": {"rotation": [-10, 0, 0]},
        "right_leg": {"rotation": [-18, 0, 4]},
        "left_leg": {"rotation": [8, 0, -4]},
        "right_shin": {"rotation": [26, 0, 0]},
        "left_shin": {"rotation": [18, 0, 0]},
    })


def time_key(t):
    """Keyframe time as written in the file: "0.05", "0.0125", "1.0" (exact enough for fine steps)."""
    text = f"{t:.4f}".rstrip("0")
    return text + "0" if text.endswith(".") else text


def keyframes(pose_fn, length, steps):
    bones = {}
    for k in range(steps + 1):
        t = length * k / steps
        for bone, channels in pose_fn(t).items():
            for channel, value in channels.items():
                bones.setdefault(bone, {}).setdefault(channel, {})[time_key(t)] = [round(v, 3) for v in value]
    return bones


def build_animation():
    """Every animation moves the same bones and channels, so switching between them is clean
    (the Java side also adds the owner's look direction on top of the head bone)."""
    return {
        "format_version": "1.8.0",
        "animations": {
            "animation." + NAME + ".idle": {
                "loop": True, "animation_length": IDLE_LENGTH,
                "bones": keyframes(idle_pose, IDLE_LENGTH, IDLE_STEPS)},
            "animation." + NAME + ".summon": {
                "loop": False, "animation_length": SUMMON_LENGTH,
                "bones": keyframes(summon_pose, SUMMON_LENGTH, round(SUMMON_LENGTH / ANIM_STEP))},
            "animation." + NAME + ".unsummon": {
                "loop": "hold_on_last_frame", "animation_length": UNSUMMON_LENGTH,
                "bones": keyframes(unsummon_pose, UNSUMMON_LENGTH, round(UNSUMMON_LENGTH / ANIM_STEP))},
            "animation." + NAME + ".block": {
                "loop": True, "animation_length": BLOCK_LENGTH,
                "bones": keyframes(block_pose, BLOCK_LENGTH, BLOCK_STEPS)},
            **{"animation." + NAME + "." + name: {
                "loop": False, "animation_length": CHOP_LENGTH,
                "bones": keyframes(fn, CHOP_LENGTH, round(CHOP_LENGTH / CHOP_STEP))}
               for name, fn in (("chop1", chop1_pose), ("chop2", chop2_pose), ("chop3", chop3_pose))},
            # abilities (StandAbility.animation): the game plays "animation.king_crimson.<name>"
            **{"animation." + NAME + "." + name: {
                "loop": False, "animation_length": length,
                "bones": keyframes(fn, length, round(length / CHOP_STEP))}
               for name, fn, length in (("donut_punch", donut_punch_pose, DONUT_LENGTH),
                                        ("time_skip", time_skip_pose, TIME_SKIP_LENGTH),
                                        ("epitaph", epitaph_pose, EPITAPH_LENGTH),
                                        ("time_erase", time_erase_pose, TIME_ERASE_LENGTH))},
        },
    }


# ------------------------------------------------------------------ main
def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump(data, f, indent=1)
        f.write("\n")
    print("wrote", os.path.relpath(path, ROOT))


def main():
    tex = build_texture_and_uvs()
    write_json(GEO_OUT, build_geo())
    write_json(ANIM_OUT, build_animation())
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)
    tex.save(TEX_OUT)
    print("wrote", os.path.relpath(TEX_OUT, ROOT))

    os.makedirs(PREVIEW_DIR, exist_ok=True)
    for old in ("closeup.png", "texture_x8.png", "texture_x6.png"):
        if os.path.exists(os.path.join(PREVIEW_DIR, old)):
            os.remove(os.path.join(PREVIEW_DIR, old))
    views = [(0, "front"), (35, "3/4"), (90, "side"), (180, "back"), (215, "back 3/4")]
    rest = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=170, size=(300, 420)) for yaw, _ in views]
    geo_preview.contact_sheet(rest, [label for _, label in views]).save(os.path.join(PREVIEW_DIR, "views.png"))

    heads = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=560, size=(400, 420), focus_y=1.78)
             for yaw in (0, 30, 70, 180)]
    geo_preview.contact_sheet(heads, ["head front", "30 deg", "70 deg", "back"]).save(os.path.join(PREVIEW_DIR, "head.png"))

    # Epitaph looking around (StandModel moves the pupils up to a texel sideways and down)
    looks = (("glare", 0, 0), ("one way", EPI_PUPIL, 0), ("other way", -EPI_PUPIL, 0),
             ("down", 0, -EPI_PUPIL), ("down and in", EPI_PUPIL * 0.7, -EPI_PUPIL * 0.7))
    frames = []
    for _, dx, dy in looks:
        pose = {f"epitaph_pupil_{side}": {"position": [dx, dy, 0]} for side in ("right", "left")}
        frames.append(geo_preview.render(GEO_OUT, TEX_OUT, 0, pose=pose, px_per_block=1600, size=(300, 260),
                                         focus_y=(EPI_CY + 0.3) / 16))
    geo_preview.contact_sheet(frames, [f"epitaph {label}" for label, _, _ in looks]).save(
        os.path.join(PREVIEW_DIR, "epitaph_look.png"))

    frames, labels = [], []
    for t in (0.0, 1.0, 2.0, 3.0):
        frames.append(geo_preview.render(GEO_OUT, TEX_OUT, 25, pose=idle_pose(t), px_per_block=170, size=(300, 440)))
        labels.append(f"idle t={t:.0f}s")
    geo_preview.contact_sheet(frames, labels).save(os.path.join(PREVIEW_DIR, "idle.png"))

    frames, labels = [], []
    for name, fn, times in (("summon", summon_pose, (0.0, 0.1, 0.2, 0.4)),
                            ("unsummon", unsummon_pose, (0.1, 0.2, 0.3))):
        for t in times:
            frames.append(geo_preview.render(GEO_OUT, TEX_OUT, 25, pose=fn(t), px_per_block=150, size=(300, 440)))
            labels.append(f"{name} t={t:.1f}s")
    geo_preview.contact_sheet(frames, labels).save(os.path.join(PREVIEW_DIR, "summon.png"))

    times = (0.0, 0.09, 0.12, 0.15, 0.24, 0.4)
    for name, fn in (("chop1", chop1_pose), ("chop2", chop2_pose), ("chop3", chop3_pose)):
        rows = []
        for yaw, view in ((180, "behind (owner's view)"), (20, "front")):
            frames = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=fn(t), px_per_block=110, size=(300, 400))
                      for t in times]
            rows.append(geo_preview.contact_sheet(frames, [f"{name} {view} t={t:.2f}s" for t in times]))
        sheet = Image.new("RGBA", (rows[0].width, rows[0].height * 2))
        sheet.paste(rows[0], (0, 0))
        sheet.paste(rows[1], (0, rows[0].height))
        sheet.save(os.path.join(PREVIEW_DIR, f"{name}.png"))
    times = (0.3, 0.42, 0.47, DONUT_HIT, 0.66, 0.8)
    rows = []
    for yaw, view in ((180, "behind (owner's view)"), (20, "front"), (90, "side")):
        frames = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=donut_punch_pose(t), px_per_block=110, size=(300, 400))
                  for t in times]
        rows.append(geo_preview.contact_sheet(frames, [f"donut {view} t={t:.2f}s" for t in times]))
    sheet = Image.new("RGBA", (rows[0].width, rows[0].height * len(rows)))
    for i, row in enumerate(rows):
        sheet.paste(row, (0, row.height * i))
    sheet.save(os.path.join(PREVIEW_DIR, "donut_punch.png"))
    for name, fn, times in (("time_skip", time_skip_pose, (0.0, 0.06, 0.13, 0.2, 0.35, TIME_SKIP_LENGTH)),
                            ("epitaph", epitaph_pose, (0.0, 0.1, 0.18, 0.4, 0.55, 0.75)),
                            ("time_erase", time_erase_pose, (0.14, 0.24, 0.32, 0.55, 0.75, 0.95))):
        rows = []
        for yaw, view in ((180, "behind (owner's view)"), (20, "front"), (90, "side")):
            frames = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=fn(t), px_per_block=110, size=(300, 400))
                      for t in times]
            rows.append(geo_preview.contact_sheet(frames, [f"{name} {view} t={t:.2f}s" for t in times]))
        sheet = Image.new("RGBA", (rows[0].width, rows[0].height * len(rows)))
        for i, row in enumerate(rows):
            sheet.paste(row, (0, row.height * i))
        sheet.save(os.path.join(PREVIEW_DIR, f"{name}.png"))
    frames = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, pose=block_pose(0.5), px_per_block=150, size=(300, 440))
              for yaw in (0, 35, 90, 270, 180)]
    geo_preview.contact_sheet(frames, ["block front", "3/4", "left side", "right side", "back (what you see)"]).save(
        os.path.join(PREVIEW_DIR, "block.png"))
    tex.resize((TEX_W * 3, TEX_H * 3), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "texture.png"))
    print("wrote previews to", os.path.relpath(PREVIEW_DIR, ROOT))


if __name__ == "__main__":
    main()
