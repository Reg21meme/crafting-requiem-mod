"""The Training Dummy: a hay-stuffed sparring dummy with a burlap sack head, a red-and-white target on its chest, arms
spread like a scarecrow's, standing on a wooden base. Player shaped and player sized (8x8x8 head, 8x12x4 body,
4x12x4 limbs, drawn at the player's 0.9375), so worn armor sits on it exactly as on a player.

Run from the repo root:  python tools/training_dummy/make_training_dummy.py
Writes:
  src/main/resources/assets/craftingrequiem/geo/entity/training_dummy.geo.json   (box UV; the game builds a vanilla
      humanoid model from it at load, client/GeoBoxModel, so vanilla's armor layer can dress it)
  src/main/resources/assets/craftingrequiem/textures/entity/training_dummy.png   (64x64, 1 texel per pixel, like a mob)
  src/main/resources/assets/craftingrequiem/textures/item/training_dummy.png     (16x16 item icon)
  src/main/resources/assets/craftingrequiem/models/item/training_dummy.json
  src/main/resources/assets/craftingrequiem/textures/gui/training_dummy.png      (the menu's background, vanilla style)
  previews/training_dummy/views.png, texture.png, icon.png, menu.png
Needs numpy + Pillow.

Coordinates are Bedrock/Blockbench pixels: the ground at y=0, the front faces -Z (north), the dummy's right side is
-X. Everything humanoid is 1 pixel higher than a player's (the base plate is under its feet), so its pivots are the
player's + 1 in y; the armor follows them (vanilla copies the parts' poses onto the armor model).
Only bone rotations, no cube rotations (vanilla model parts can't turn single cubes).
"""
import json
import math
import os
import random
import sys

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
GEO_OUT = os.path.join(ASSETS, "geo", "entity", "training_dummy.geo.json")
TEX_OUT = os.path.join(ASSETS, "textures", "entity", "training_dummy.png")
ICON_OUT = os.path.join(ASSETS, "textures", "item", "training_dummy.png")
ITEM_MODEL_OUT = os.path.join(ASSETS, "models", "item", "training_dummy.json")
GUI_OUT = os.path.join(ASSETS, "textures", "gui", "training_dummy.png")
PREVIEW_DIR = os.path.join(ROOT, "previews", "training_dummy")

TEX = 64
LIFT = 1  # the base plate's thickness: every humanoid part stands this much higher than a player's
ARM_SPREAD = 75  # degrees each arm is raised out to the side (90 = level); TrainingDummyRenderer.LIST_OFFSET clears it

# ---------------------------------------------------------------- colours
HAY = (200, 162, 64)
HAY_LIGHT = (228, 196, 98)
HAY_PALE = (240, 214, 128)
HAY_DARK = (158, 120, 42)
HAY_SHADOW = (122, 90, 30)
ROPE = (112, 80, 46)
ROPE_LIGHT = (146, 110, 66)
ROPE_DARK = (82, 56, 32)
BURLAP = (170, 142, 100)
BURLAP_LIGHT = (184, 156, 112)
BURLAP_DARK = (146, 118, 80)
STITCH = (66, 46, 30)
BUTTON = (34, 28, 26)
BUTTON_SHINE = (92, 84, 80)
TARGET_RED = (196, 38, 36)
TARGET_RED_DARK = (160, 26, 26)
TARGET_WHITE = (238, 232, 220)
WOOD = (150, 112, 68)
WOOD_LIGHT = (170, 130, 82)
WOOD_DARK = (104, 74, 42)
WOOD_EDGE = (86, 60, 34)

# ---------------------------------------------------------------- the model
# (name, pivot, rotation, cubes: (origin, size, uv)); box UV regions laid out so none overlap (checked below)
BONES = [
    ("head", [0, 24 + LIFT, 0], [0, 0, 0], [([-4, 24 + LIFT, -4], [8, 8, 8], [0, 0])]),
    ("hat", [0, 24 + LIFT, 0], [0, 0, 0], []),
    ("body", [0, 24 + LIFT, 0], [0, 0, 0], [
        ([-4, 12 + LIFT, -2], [8, 12, 4], [16, 16]),
        ([-6, 0, -6], [12, 1, 12], [0, 32]),  # the base plate
    ]),
    ("right_arm", [-5, 22 + LIFT, 0], [0, 0, ARM_SPREAD], [
        ([-8, 12 + LIFT, -2], [4, 12, 4], [40, 16]),
        ([-7, 10 + LIFT, -1], [2, 2, 2], [0, 46]),  # straw poking out of the wrist
    ]),
    ("left_arm", [5, 22 + LIFT, 0], [0, 0, -ARM_SPREAD], [
        ([4, 12 + LIFT, -2], [4, 12, 4], [48, 32]),
        ([5, 10 + LIFT, -1], [2, 2, 2], [8, 46]),
    ]),
    ("right_leg", [-1.9, 12 + LIFT, 0], [0, 0, 0], [([-3.9, LIFT, -2], [4, 12, 4], [0, 16])]),
    ("left_leg", [1.9, 12 + LIFT, 0], [0, 0, 0], [([-0.1, LIFT, -2], [4, 12, 4], [48, 48])]),
]


def faces(u, v, w, h, d):
    """Box UV face rectangles (x, y, width, height) in the texture, as Minecraft lays them out.
    right/left are the dummy's own right (-X) and left (+X) sides; front is -Z."""
    return {
        "up": (u + d, v, w, d),
        "down": (u + d + w, v, w, d),
        "right": (u, v + d, d, h),
        "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h),
        "back": (u + d + w + d, v + d, w, h),
    }


# ---------------------------------------------------------------- painting
img = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
used = {}


def put(x, y, colour, alpha=255):
    img.putpixel((x, y), (*colour, alpha))


def claim(region, owner):
    x0, y0, w, h = region
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            assert (x, y) not in used, f"{owner} overlaps {used[(x, y)]} at {(x, y)}"
            assert 0 <= x < TEX and 0 <= y < TEX, f"{owner} leaves the texture at {(x, y)}"
            used[(x, y)] = owner


def hay_strands(region, seed, bands=(), ends_down=False):
    """Straw running along the length (rows are height): a tone per column, with short lighter and darker streaks;
    `bands` are rows tied with rope. ends_down: the last row is the ragged end, darker."""
    x0, y0, w, h = region
    rnd = random.Random(seed)
    tones = [rnd.choice([HAY, HAY, HAY_LIGHT, HAY_DARK]) for _ in range(w)]
    for i in range(w):
        streak = rnd.randrange(h)
        for j in range(h):
            c = tones[i]
            if abs(j - streak) <= 1 and rnd.random() < 0.8:
                c = HAY_PALE if tones[i] != HAY_PALE else HAY_LIGHT
            elif rnd.random() < 0.12:
                c = HAY_SHADOW if rnd.random() < 0.4 else HAY_DARK
            put(x0 + i, y0 + j, c)
    for j in bands:
        for i in range(w):
            put(x0 + i, y0 + j, ROPE_LIGHT if (i + j) % 2 == 0 else ROPE)
        # a shadow under the band, light straw bulging over it
        if j + 1 < h:
            for i in range(w):
                put(x0 + i, y0 + j + 1, HAY_DARK if (i + j) % 3 else HAY_SHADOW)
        if j - 1 >= 0:
            for i in range(w):
                if (i + seed) % 2 == 0:
                    put(x0 + i, y0 + j - 1, HAY_LIGHT)


def straw_ends(region, seed, dark=False):
    """The cut ends of a bundle of straw: speckled dots of light and dark."""
    x0, y0, w, h = region
    rnd = random.Random(seed)
    for j in range(h):
        for i in range(w):
            r = rnd.random()
            c = HAY_SHADOW if r < 0.25 else HAY_DARK if r < 0.5 else HAY if r < 0.8 else HAY_LIGHT
            if dark and c in (HAY, HAY_LIGHT):
                c = HAY_DARK
            put(x0 + i, y0 + j, c)


def burlap(region, seed):
    x0, y0, w, h = region
    rnd = random.Random(seed)
    for j in range(h):
        for i in range(w):
            c = BURLAP_LIGHT if (i + j) % 2 == 0 else BURLAP
            if rnd.random() < 0.08:
                c = BURLAP_DARK
            put(x0 + i, y0 + j, c)


def limb(uv, size, seed, bands, outer_side):
    """A hay arm or leg: strands on the sides, straw ends top and bottom."""
    w, h, d = size
    f = faces(*uv, w, h, d)
    for k, name in enumerate(("right", "front", "left", "back")):
        hay_strands(f[name], seed + 7 * k, bands)
    straw_ends(f["up"], seed + 1, dark=True)
    straw_ends(f["down"], seed + 2)
    # a little shade on the side facing the body, so the limbs read apart from the torso
    x0, y0, fw, fh = f["left" if outer_side == "right" else "right"]
    for j in range(fh):
        for i in range(fw):
            r, g, b, a = img.getpixel((x0 + i, y0 + j))
            put(x0 + i, y0 + j, (int(r * 0.88), int(g * 0.88), int(b * 0.88)))


def tuft(uv, seed):
    """Straw poking out of a wrist: its far end (the bottom row of its sides) ragged."""
    f = faces(*uv, 2, 2, 2)
    rnd = random.Random(seed)
    for name in ("right", "front", "left", "back"):
        x0, y0, fw, fh = f[name]
        for i in range(fw):
            put(x0 + i, y0, rnd.choice([HAY_LIGHT, HAY_PALE, HAY]))
            if rnd.random() < 0.7:
                put(x0 + i, y0 + 1, rnd.choice([HAY_PALE, HAY_LIGHT]))
    straw_ends(f["up"], seed + 1, dark=True)
    straw_ends(f["down"], seed + 2)


def paint_head():
    f = faces(0, 0, 8, 8, 8)
    for k, name in enumerate(("right", "front", "left", "back", "up", "down")):
        burlap(f[name], 10 + k)
    # the rope that ties the sack shut round the neck: the bottom row of every side
    for name in ("right", "front", "left", "back"):
        x0, y0, w, h = f[name]
        for i in range(w):
            put(x0 + i, y0 + h - 1, ROPE_LIGHT if i % 2 == 0 else ROPE)
            put(x0 + i, y0 + h - 2, BURLAP_DARK if i % 2 else BURLAP)  # gathered cloth above the knot
    # the knot at the back, and the stitched seam up the back and over the top
    x0, y0, w, h = f["back"]
    for j in range(h - 2):
        put(x0 + 3, y0 + j, STITCH if j % 2 == 0 else BURLAP_DARK)
        put(x0 + 4, y0 + j, BURLAP_DARK if j % 2 == 0 else STITCH)
    put(x0 + 3, y0 + h - 1, ROPE_DARK)
    put(x0 + 4, y0 + h - 1, ROPE_DARK)
    x0, y0, w, h = f["up"]
    for j in range(h):
        put(x0 + 3, y0 + j, STITCH if j % 2 == 0 else BURLAP_DARK)
        put(x0 + 4, y0 + j, BURLAP_DARK if j % 2 == 0 else STITCH)
    # the face: two button eyes and a stitched frown (mirror-symmetric: columns c and 7 - c)
    x0, y0, w, h = f["front"]
    for c in (1, 5):
        put(x0 + c, y0 + 2, BUTTON_SHINE)
        put(x0 + c + 1, y0 + 2, BUTTON)
        put(x0 + c, y0 + 3, BUTTON)
        put(x0 + c + 1, y0 + 3, BUTTON)
    for c in range(2, 6):
        put(x0 + c, y0 + 5, STITCH)
    put(x0 + 1, y0 + 6, STITCH)
    put(x0 + 6, y0 + 6, STITCH)
    for c in (2, 5):  # the cross stitches over the mouth line
        put(x0 + c, y0 + 4, BURLAP_DARK)


def paint_torso():
    w, h, d = 8, 12, 4
    f = faces(16, 16, w, h, d)
    bands = (0, 10)  # round the shoulders and the waist
    for k, name in enumerate(("right", "front", "left", "back")):
        hay_strands(f[name], 30 + 7 * k, bands)
    straw_ends(f["up"], 31, dark=True)
    straw_ends(f["down"], 32, dark=True)
    # the target, centred on the chest: rings by distance from its middle, 8 texels across
    x0, y0, fw, fh = f["front"]
    top = 1
    for j in range(8):
        for i in range(8):
            r = math.hypot(i - 3.5, j - 3.5)
            if r > 4.2:
                continue  # its corners stay hay, so it reads round
            ring = 0 if r < 1.3 else 1 if r < 2.2 else 2 if r < 3.1 else 3
            c = TARGET_RED if ring % 2 == 0 else TARGET_WHITE
            if ring == 3 and j >= 5:
                c = TARGET_RED_DARK  # its bottom in shadow
            put(x0 + i, y0 + top + j, c)


def paint_base():
    f = faces(0, 32, 12, 1, 12)
    x0, y0, w, h = f["up"]
    rnd = random.Random(50)
    for j in range(h):
        for i in range(w):
            plank = i // 4
            c = WOOD_LIGHT if plank % 2 == 0 else WOOD
            if i % 4 == 3:
                c = WOOD_DARK  # the gaps between planks
            elif rnd.random() < 0.1:
                c = WOOD_DARK
            if j in (0, h - 1) or i in (0, w - 1):
                c = WOOD_EDGE
            put(x0 + i, y0 + j, c)
    x0, y0, w, h = f["down"]
    for j in range(h):
        for i in range(w):
            put(x0 + i, y0 + j, WOOD_DARK)
    for name in ("right", "front", "left", "back"):
        x0, y0, w, h = f[name]
        for i in range(w):
            put(x0 + i, y0, WOOD_EDGE if i % 4 == 3 else WOOD_DARK)


def paint():
    for name, _, _, cubes in BONES:
        for origin, size, uv in cubes:
            w, h, d = (math.floor(s) for s in size)
            claim((uv[0], uv[1], 2 * (d + w), d + h), name)
    paint_head()
    paint_torso()
    paint_base()
    limb((40, 16), (4, 12, 4), 60, (1, 9), "right")
    limb((48, 32), (4, 12, 4), 60, (1, 9), "left")  # same seed: the left arm mirrors the right
    limb((0, 16), (4, 12, 4), 70, (4, 10), "right")
    limb((48, 48), (4, 12, 4), 70, (4, 10), "left")
    tuft((0, 46), 80)
    tuft((8, 46), 80)
    mirror_left_limbs()


def mirror_left_limbs():
    """Left limbs are painted as mirrors of the right ones: their front and back flipped, right and left swapped."""
    for (ru, rv), (lu, lv) in (((40, 16), (48, 32)), ((0, 16), (48, 48))):
        rf, lf = faces(ru, rv, 4, 12, 4), faces(lu, lv, 4, 12, 4)
        pairs = (("front", "front"), ("back", "back"), ("right", "left"), ("left", "right"), ("up", "up"), ("down", "down"))
        for src, dst in pairs:
            sx, sy, w, h = rf[src]
            dx, dy, _, _ = lf[dst]
            for j in range(h):
                for i in range(w):
                    img.putpixel((dx + (w - 1 - i), dy + j), img.getpixel((sx + i, sy + j)))


def write_geo():
    bones = []
    for name, pivot, rotation, cubes in BONES:
        bone = {"name": name, "pivot": pivot}
        if any(rotation):
            bone["rotation"] = rotation
        if cubes:
            bone["cubes"] = [{"origin": o, "size": s, "uv": uv} for o, s, uv in cubes]
        bones.append(bone)
    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.training_dummy",
                "texture_width": TEX,
                "texture_height": TEX,
                "visible_bounds_width": 3,
                "visible_bounds_height": 2.5,
                "visible_bounds_offset": [0, 1, 0],
            },
            "bones": bones,
        }],
    }
    os.makedirs(os.path.dirname(GEO_OUT), exist_ok=True)
    with open(GEO_OUT, "w") as f:
        json.dump(geo, f, indent=2)
        f.write("\n")


# ---------------------------------------------------------------- the item icon
def icon():
    """A little front view of the dummy: sack head, spread arms, the target on its chest, its base."""
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))

    def p(x, y, c):
        out.putpixel((x, y), (*c, 255))

    for y in range(1, 6):  # the sack head
        for x in range(5, 11):
            if (y == 1 and x in (5, 10)):
                continue
            p(x, y, BURLAP_LIGHT if (x + y) % 2 else BURLAP)
    for x in (6, 9):
        p(x, 3, BUTTON)
    p(7, 4, STITCH)
    p(8, 4, STITCH)
    for x in range(6, 10):
        p(x, 6, ROPE if x % 2 else ROPE_LIGHT)  # the rope at the neck
    for x in range(1, 15):  # the arms, a little lower at the ends
        y = 7 if 3 <= x <= 12 else 8
        p(x, y, HAY_LIGHT if x % 3 else HAY)
        p(x, y + 1, HAY_DARK if x % 2 else HAY)
    for x in (1, 14):
        p(x, 10, HAY_PALE)  # straw at the hands
    for y in range(7, 13):  # the body
        for x in range(5, 11):
            p(x, y, HAY if (x + y) % 3 else HAY_LIGHT)
    for y in range(7, 13):  # the target
        for x in range(5, 11):
            r = math.hypot(x - 7.5, y - 9.5)
            if r < 3.0:
                p(x, y, TARGET_RED if r < 0.9 or 1.8 <= r else TARGET_WHITE)
    for x in range(5, 11):
        p(x, 12, ROPE if x % 2 else ROPE_LIGHT)  # the waist band
    for y in (13, 14):  # the legs
        for x in (6, 7, 8, 9):
            p(x, y, HAY_DARK if x in (6, 9) else HAY)
    for x in range(3, 13):  # the base
        p(x, 15, WOOD if x % 4 else WOOD_DARK)
    # a dark outline, so it reads on any slot colour
    edge = [(x, y) for y in range(16) for x in range(16) if out.getpixel((x, y))[3] == 0
            and any(0 <= x + dx < 16 and 0 <= y + dy < 16 and out.getpixel((x + dx, y + dy))[3] == 255
                    and out.getpixel((x + dx, y + dy))[:3] != (40, 30, 22)
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    for x, y in edge:
        out.putpixel((x, y), (40, 30, 22, 255))
    return out


# ---------------------------------------------------------------- the menu background
# Vanilla's container look: a light grey panel with a white top-left bevel and a dark bottom-right one, a black
# outline with rounded corners, 18x18 slots that are dark at the top left and white at the bottom right.
# TrainingDummyScreen's numbers must match these.
GUI_W, GUI_H = 176, 184
PANEL = (198, 198, 198)
PANEL_LIGHT = (255, 255, 255)
PANEL_SHADOW = (85, 85, 85)
OUTLINE = (0, 0, 0)
SLOT = (139, 139, 139)
SLOT_DARK = (55, 55, 55)
ARMOR_X, ARMOR_Y = 8, 8          # the four armor slots, top to bottom (item positions; frames 1 px out)
PREVIEW_BOX = (26, 8, 49, 70)    # where the dummy is drawn: x, y, width, height (inside its frame)
INVENTORY_Y = 102                # the player's inventory rows; the hotbar 4 px below them
HOTBAR_Y = INVENTORY_Y + 58


def gui():
    out = Image.new("RGBA", (256, 256), (0, 0, 0, 0))

    def p(x, y, c):
        out.putpixel((x, y), (*c, 255))

    w, h = GUI_W, GUI_H
    for y in range(h):
        for x in range(w):
            p(x, y, PANEL)
    # outline, inset at the corners like vanilla's
    for x in range(2, w - 3):
        p(x, 0, OUTLINE)
        p(x + 1, h - 1, OUTLINE)
    for y in range(2, h - 3):
        p(0, y, OUTLINE)
        p(w - 1, y + 1, OUTLINE)
    for x, y in ((1, 1), (w - 3, 1), (w - 2, 2), (1, h - 3), (2, h - 2), (w - 2, h - 2)):
        p(x, y, OUTLINE)
    # bevels: two pixels white along the top and left, two dark along the bottom and right
    for x in range(2, w - 3):
        p(x, 1, PANEL_LIGHT)
        p(x, 2, PANEL_LIGHT)
    for y in range(2, h - 3):
        p(1, y, PANEL_LIGHT)
        p(2, y, PANEL_LIGHT)
    p(3, 3, PANEL_LIGHT)
    for x in range(3, w - 2):
        p(x, h - 2, PANEL_SHADOW)
        p(x, h - 3, PANEL_SHADOW)
    for y in range(3, h - 2):
        p(w - 2, y, PANEL_SHADOW)
        p(w - 3, y, PANEL_SHADOW)
    p(w - 4, h - 4, PANEL_SHADOW)
    # the corners left over are transparent
    for x, y in ((0, 0), (1, 0), (0, 1), (w - 1, 0), (w - 2, 0), (w - 1, 1), (w - 1, 2), (w - 3, 0),
                 (0, h - 1), (0, h - 2), (1, h - 1), (0, h - 3), (w - 1, h - 1), (w - 2, h - 1), (w - 1, h - 2)):
        out.putpixel((x, y), (0, 0, 0, 0))

    def slot(x, y):  # (x, y) = where the item goes; the frame is 1 px round it
        for j in range(18):
            for i in range(18):
                c = SLOT
                if i == 0 or j == 0:
                    c = SLOT_DARK
                if i == 17 or j == 17:
                    c = PANEL_LIGHT
                if (i, j) in ((17, 0), (0, 17)):
                    c = SLOT
                p(x - 1 + i, y - 1 + j, c)

    for k in range(4):
        slot(ARMOR_X, ARMOR_Y + 18 * k)
    for row in range(3):
        for col in range(9):
            slot(8 + 18 * col, INVENTORY_Y + 18 * row)
    for col in range(9):
        slot(8 + 18 * col, HOTBAR_Y)
    # the dummy's window: black inside, framed like a slot
    bx, by, bw, bh = PREVIEW_BOX
    for j in range(-1, bh + 1):
        for i in range(-1, bw + 1):
            c = (0, 0, 0)
            if i == -1 or j == -1:
                c = SLOT_DARK
            if i == bw or j == bh:
                c = PANEL_LIGHT
            p(bx + i, by + j, c)
    return out


def previews():
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    views = [(0, "front"), (35, "three quarter"), (90, "side"), (180, "back")]
    images = [geo_preview.render(GEO_OUT, TEX_OUT, yaw, px_per_block=110, size=(330, 300)) for yaw, _ in views]
    geo_preview.contact_sheet(images, [label for _, label in views]).save(os.path.join(PREVIEW_DIR, "views.png"))
    img.resize((TEX * 8, TEX * 8), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "texture.png"))
    icon_img = Image.open(ICON_OUT)
    board = Image.new("RGBA", (16 * 16 * 2 + 16, 16 * 16), (139, 139, 139, 255))
    big = icon_img.resize((256, 256), Image.NEAREST)
    board.alpha_composite(big, (0, 0))
    dark = Image.new("RGBA", (256, 256), (30, 30, 36, 255))
    dark.alpha_composite(big)
    board.alpha_composite(dark, (272, 0))
    board.save(os.path.join(PREVIEW_DIR, "icon.png"))
    menu = Image.open(GUI_OUT).crop((0, 0, GUI_W, GUI_H))
    bg = Image.new("RGBA", menu.size, (40, 40, 48, 255))
    bg.alpha_composite(menu)
    bg.resize((GUI_W * 3, GUI_H * 3), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "menu.png"))


def main():
    paint()
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)
    img.save(TEX_OUT)
    write_geo()
    os.makedirs(os.path.dirname(ICON_OUT), exist_ok=True)
    icon().save(ICON_OUT)
    os.makedirs(os.path.dirname(ITEM_MODEL_OUT), exist_ok=True)
    with open(ITEM_MODEL_OUT, "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "craftingrequiem:item/training_dummy"}},
                  f, indent=2)
        f.write("\n")
    os.makedirs(os.path.dirname(GUI_OUT), exist_ok=True)
    gui().save(GUI_OUT)
    previews()
    print("wrote", os.path.relpath(GEO_OUT, ROOT), os.path.relpath(TEX_OUT, ROOT), os.path.relpath(ICON_OUT, ROOT),
          os.path.relpath(GUI_OUT, ROOT))


if __name__ == "__main__":
    main()
