"""Joseph's Glove: a plain leather glove. In the main hand it counts as an empty hand, so the Stand takes the clicks,
and it is drawn worn on the hand (no item held) rather than held (the user's ask).

Run from the repo root:  python tools/joseph_glove/make_joseph_glove.py
Writes:
  textures/item/joseph_glove.png        the 16x16 icon
  textures/entity/joseph_glove.png      the glove worn, in the player skin's layout (wide arms; _slim for slim ones),
                                        drawn by client/JosephGloveClient as one more layer over the arm
  models/item/joseph_glove.json         item/generated, but nothing in the hand: it is worn, not held
  previews/joseph_glove/preview.png   the 16x16 icon, the hand in first person (drawn like the game's empty hand),
                                      the arm close up, Steve and Alex wearing it
Needs Pillow + numpy, and the game's resources jar (build/moddev/artifacts, made by any Gradle build) for Steve's and
Alex's skins.

The glove is painted in the player skin's sleeve regions (right sleeve at 40,32; left at 48,48), wide (4 px) and slim
(3 px) arms: the game will draw it as one more layer over the arm, a little bigger than a sleeve, so it sits on top of
any skin. Its colours are vanilla leather's own (item/leather.png), so it reads as Minecraft leather.
"""
import io
import json
import math
import os
import sys
import zipfile

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
import geo_preview  # noqa: E402

PREVIEW_DIR = os.path.join(ROOT, "previews", "joseph_glove")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
RESOURCES_JAR = os.path.join(ROOT, "build", "moddev", "artifacts",
                             "neoforge-21.1.268-client-extra-aka-minecraft-resources.jar")

# vanilla leather (item/leather.png), darkest to lightest
OUTLINE = (61, 28, 16)
DARK = (84, 39, 22)
MID_DARK = (137, 59, 37)
MID = (158, 73, 42)
LIGHT = (198, 92, 53)
HIGHLIGHT = (215, 107, 67)
PALETTE = {".": None, "K": OUTLINE, "D": DARK, "M": MID_DARK, "N": MID, "L": LIGHT, "H": HIGHLIGHT}

# ---------------------------------------------------------------- the icon (16x16, the back of a right hand)
ICONS = {
    # a plain glove to the wrist, four fingers and a thumb, a rolled cuff
    "a": [
        "................",
        "......KK........",
        "....KKLNKKK.....",
        "...KLNKLNKNK....",
        "...KLNKLNKNKK...",
        "...KLNKLNKNKNK..",
        "...KLNKLNKNKNK..",
        "KK.KLNKLNKNKNK..",
        "KLKKLNNLNNNNNK..",
        "KLHKLNNNNNNNMK..",
        ".KLHLNNNNNNNMK..",
        "..KLLNNNNNNMMK..",
        "...KDDDDDDDDK...",
        "...KHLLLLLLLK...",
        "...KMNNNNNNMK...",
        "...KKKKKKKKKK...",
    ],
}


def icon(variant):
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(ICONS[variant]):
        assert len(row) == 16, "icon %s row %d is %d wide" % (variant, y, len(row))
        for x, ch in enumerate(row):
            if PALETTE[ch] is not None:
                image.putpixel((x, y), PALETTE[ch] + (255,))
    return image


# ---------------------------------------------------------------- the glove on the arm (skin layout)
# Rows down a 12-row arm face: 0 is the shoulder, 11 the end of the hand; the hand is the last 4. The glove covers
# those: the cuff at the wrist, then the back of the hand, the knuckles and the fingers, and the fingertips (the down
# face). Its leather is a little scuffed (a fixed pattern, lighter and darker texels), so it looks worn in.
VARIANTS = {"a": {"name": "Joseph's Glove: a plain leather glove, to the wrist"}}
CUFF, KNUCKLES, FINGERS = 8, 10, 11


def faces(u, v, w, h, d):
    """Box UV faces (x, y, width, height), as Minecraft lays them out: side1 is the -X side, front is -Z."""
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "side1": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "side2": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}


def wear(x, y):
    """A fixed scuff pattern: -1 darker, +1 lighter, 0 as it is."""
    h = (x * 73856093 ^ y * 19349663) & 0xFF
    return -1 if h < 28 else 1 if h > 236 else 0


def paint_glove(image, u, v, w, variant):
    """The glove on one arm's sleeve region at (u, v), the arm w wide (4, or 3 for slim)."""
    for name, (fx, fy, fw, fh) in faces(u, v, w, 12, 4).items():
        if name in ("up", "down"):
            continue
        for col in range(fw):
            for row in range(CUFF, 12):
                if row == CUFF:
                    colour = LIGHT if (col + u) % 3 else HIGHLIGHT  # the cuff, rolled over, a stitch now and then
                elif row == CUFF + 1:
                    colour = MID_DARK  # the cuff's shadow on the hand
                elif row == KNUCKLES and name in ("side1", "back"):
                    colour = LIGHT if col % 2 == 0 else MID  # knuckles, on the back of the hand
                elif row == FINGERS and name in ("front", "side2"):
                    colour = MID_DARK if col % 2 else MID  # fingers curled in, a crease between each
                else:
                    colour = MID
                    shade = wear(fx + col, fy + row)
                    colour = MID_DARK if shade < 0 else LIGHT if shade > 0 else MID
                image.putpixel((fx + col, fy + row), colour + (255,))
    fx, fy, fw, fh = faces(u, v, w, 12, 4)["down"]
    for col in range(fw):
        for row in range(fh):
            edge = col in (0, fw - 1) or row in (0, fh - 1)
            image.putpixel((fx + col, fy + row), (MID_DARK if edge else MID) + (255,))


def glove_layer(variant, slim):
    """A 64x64 skin-layout texture with the glove on both sleeves (the right arm's and the left's), empty elsewhere."""
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    w = 3 if slim else 4
    paint_glove(image, 40, 32, w, variant)
    paint_glove(image, 48, 48, w, variant)
    return image


# ---------------------------------------------------------------- previews
def skin(slim):
    with zipfile.ZipFile(RESOURCES_JAR) as jar:
        path = "assets/minecraft/textures/entity/player/%s.png" % ("slim/alex" if slim else "wide/steve")
        return Image.open(io.BytesIO(jar.read(path))).convert("RGBA")


def atlas(slim, variant):
    """The skin on top (64x64) and the glove's own layer under it (64x64): the glove is its own texture in the game,
    drawn over whatever skin (and sleeve) the player has."""
    image = Image.new("RGBA", (64, 128), (0, 0, 0, 0))
    image.paste(skin(slim), (0, 0))
    image.paste(glove_layer(variant, slim), (0, 64))
    return image


GLOVE_GROW = 0.35  # a sleeve is 0.25; client/JosephGloveClient.GROW must match


def player_geo(slim):
    """A player in GeckoLib's format (box UV, like the game's PlayerModel): body, arms with their sleeves, and the glove
    as one more cube over each arm, a little bigger than a sleeve, on the glove's texture (the atlas's lower half)."""
    w = 3 if slim else 4
    arm = lambda x: [x, 12, -2]  # noqa: E731

    def limb(name, pivot, origin, size, uv, sleeve_uv, glove_uv=None):
        cubes = [{"origin": origin, "size": size, "uv": uv},
                 {"origin": origin, "size": size, "uv": sleeve_uv, "inflate": 0.25}]
        if glove_uv:
            cubes.append({"origin": origin, "size": size, "uv": glove_uv, "inflate": GLOVE_GROW})
        return {"name": name, "pivot": pivot, "cubes": cubes}

    bones = [
        {"name": "head", "pivot": [0, 24, 0], "cubes": [
            {"origin": [-4, 24, -4], "size": [8, 8, 8], "uv": [0, 0]},
            {"origin": [-4, 24, -4], "size": [8, 8, 8], "uv": [32, 0], "inflate": 0.5}]},
        {"name": "body", "pivot": [0, 24, 0], "cubes": [
            {"origin": [-4, 12, -2], "size": [8, 12, 4], "uv": [16, 16]},
            {"origin": [-4, 12, -2], "size": [8, 12, 4], "uv": [16, 32], "inflate": 0.25}]},
        limb("right_arm", [-5, 22, 0], arm(-4 - w), [w, 12, 4], [40, 16], [40, 32], [40, 96]),
        limb("left_arm", [5, 22, 0], arm(4), [w, 12, 4], [32, 48], [48, 48]),
        limb("right_leg", [-1.9, 12, 0], [-3.9, 0, -2], [4, 12, 4], [0, 16], [0, 32]),
        limb("left_leg", [1.9, 12, 0], [-0.1, 0, -2], [4, 12, 4], [16, 48], [0, 48]),
    ]
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.preview", "texture_width": 64, "texture_height": 128},
        "bones": bones}]}


def third_person(variant, slim, yaw, px, size, focus=None, pitch=0.0, pose=None, arm_only=False):
    tmp = os.path.join(PREVIEW_DIR, "_tmp")
    os.makedirs(tmp, exist_ok=True)
    geo_path = os.path.join(tmp, "player.geo.json")
    tex_path = os.path.join(tmp, "player.png")
    with open(geo_path, "w") as f:
        geo = player_geo(slim)
        if arm_only:
            bones = geo["minecraft:geometry"][0]["bones"]
            bones[:] = [b for b in bones if b["name"] == "right_arm"]
        json.dump(geo, f)
    atlas(slim, variant).save(tex_path)
    return geo_preview.render(geo_path, tex_path, yaw, pose=pose, px_per_block=px, size=size, focus_y=focus,
                              view_pitch=pitch)


# ---- first person: the game's own empty hand (ItemInHandRenderer.renderPlayerArm, at rest, no swing), drawn with
# vanilla ModelPart's cube layout and the hand's 70-degree perspective
def _rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1.0]])


def _ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1.0]])


def _rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1.0]])


def _t(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def hand_matrix(slim):
    d = math.radians
    m = (_t(0.64000005, -0.6, -0.71999997) @ _ry(d(45)) @ _t(-1, 3.6, 3.5) @ _rz(d(120)) @ _rx(d(200))
         @ _ry(d(-135)) @ _t(5.6, 0, 0))
    # the arm's ModelPart: PlayerModel puts the right arm at (-5, 2, 0) (slim 2.5); its only turn at rest is the idle
    # bob's z (0.1 rad at age 0); renderHand sets xRot to 0
    return m @ _t(-5 / 16, (2.5 if slim else 2) / 16, 0) @ _rz(0.1)


def model_cube(u, v, x, y, z, w, h, d, grow):
    """Vanilla ModelPart.Cube's faces: (corners in pixels, texel rect (u0, v0, u1, v1) with corner 0 at (u1, v0),
    1 at (u0, v0), 2 at (u0, v1), 3 at (u1, v1))."""
    x0, y0, z0 = x - grow, y - grow, z - grow
    x1, y1, z1 = x + w + grow, y + h + grow, z + d + grow
    p = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
    us = [u, u + d, u + d + w, u + d + w + w, u + d + w + d, u + d + w + d + w]
    vs = [v, v + d, v + d + h]
    return [
        ([p[5], p[4], p[0], p[1]], (us[1], vs[0], us[2], vs[1])),  # down
        ([p[2], p[3], p[7], p[6]], (us[2], vs[1], us[3], vs[0])),  # up
        ([p[0], p[4], p[7], p[3]], (us[0], vs[1], us[1], vs[2])),  # west (-x, the right arm's outside)
        ([p[1], p[0], p[3], p[2]], (us[1], vs[1], us[2], vs[2])),  # north (-z, front)
        ([p[5], p[1], p[2], p[6]], (us[2], vs[1], us[4], vs[2])),  # east (+x)
        ([p[4], p[5], p[6], p[7]], (us[4], vs[1], us[5], vs[2])),  # south (+z, back)
    ]


def first_person(variant, slim, size=(480, 270), zoom=2):
    """The screen at zoom x the panel's size, cropped to its bottom-right part, where the hand is."""
    W, H = size[0] * zoom, size[1] * zoom
    S = 2  # drawn at twice the size, then halved
    W2, H2 = W * S, H * S
    tex = np.asarray(atlas(slim, variant), dtype=np.float32)
    # a plain sky over grass, so it reads as the game's screen
    colour = np.zeros((H2, W2, 3), np.float32)
    rows = np.linspace(0, 1, H2)[:, None]
    colour[:] = (np.array([120, 167, 255]) * (1 - rows) + np.array([192, 216, 255]) * rows)[:, None, :]
    colour[int(H2 * 0.62):] = (91, 135, 49)
    zbuf = np.full((H2, W2), -1e9, np.float32)
    m = hand_matrix(slim)
    f = 1 / math.tan(math.radians(70) / 2)
    aspect = W / H
    light = np.array([0.2, 1.0, 0.4])
    light /= np.linalg.norm(light)
    w = 3 if slim else 4
    x0 = -2 if slim else -3
    cubes = [((40, 16), 0.0), ((40, 32), 0.25), ((40, 96), GLOVE_GROW)]
    for (u, v), grow in cubes:
        for corners, (u0, v0, u1, v1) in model_cube(u, v, x0, -2, -2, w, 12, 4, grow):
            c = np.array(corners, float) / 16.0
            c = (np.c_[c, np.ones(4)] @ m.T)[:, :3]
            n = np.cross(c[1] - c[0], c[3] - c[0])
            if np.linalg.norm(n) == 0:
                continue
            n /= np.linalg.norm(n)
            if np.dot(n, -c.mean(axis=0)) < 0:
                n = -n
            shade = min(1.0, 0.55 + 0.5 * max(0.0, float(np.dot(n, light))))
            # split the face into its texels, so the texture stays straight in perspective
            cols, rows_ = int(round(abs(u1 - u0))), int(round(abs(v1 - v0)))
            for i in range(cols):
                for j in range(rows_):
                    a, b = i / cols, (i + 1) / cols
                    e, g = j / rows_, (j + 1) / rows_

                    def at(s, t):  # s from corner 1 toward 0 (u0 -> u1), t from corner 1 toward 2 (v0 -> v1)
                        top = c[1] + (c[0] - c[1]) * s
                        bottom = c[2] + (c[3] - c[2]) * s
                        return top + (bottom - top) * t
                    quad = [at(b, e), at(a, e), at(a, g), at(b, g)]
                    tu = u0 + (u1 - u0) * (a + b) / 2
                    tv = v0 + (v1 - v0) * (e + g) / 2
                    ui = int(math.floor(tu))
                    vi = int(math.floor(tv))
                    texel = tex[min(vi, tex.shape[0] - 1), min(ui, tex.shape[1] - 1)]
                    if texel[3] < 128:
                        continue
                    q = np.array(quad)
                    sx = (f / aspect * q[:, 0] / -q[:, 2] + 1) / 2 * W2
                    sy = (1 - f * q[:, 1] / -q[:, 2]) / 2 * H2
                    depth = q[:, 2] + grow * 0.001  # an outer layer wins where two meet
                    for tri in ((0, 1, 2), (0, 2, 3)):
                        _fill(colour, zbuf, sx[list(tri)], sy[list(tri)], depth[list(tri)], texel[:3] * shade)
    image = Image.fromarray(np.clip(colour, 0, 255).astype(np.uint8), "RGB").resize((W, H), Image.LANCZOS)
    return image.crop((W - size[0] - W // 16, H - size[1], W - W // 16, H))


def _fill(colour, zbuf, xs, ys, zs, rgb):
    H, W = zbuf.shape
    minx, maxx = int(max(0, math.floor(xs.min()))), int(min(W - 1, math.ceil(xs.max())))
    miny, maxy = int(max(0, math.floor(ys.min()))), int(min(H - 1, math.ceil(ys.max())))
    if minx > maxx or miny > maxy:
        return
    gx, gy = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
    x0, x1, x2 = xs
    y0, y1, y2 = ys
    den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
    if abs(den) < 1e-12:
        return
    w0 = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / den
    w1 = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / den
    w2 = 1 - w0 - w1
    inside = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
    z = w0 * zs[0] + w1 * zs[1] + w2 * zs[2]
    region = zbuf[miny:maxy + 1, minx:maxx + 1]
    ok = inside & (z > region)
    region[ok] = z[ok]
    colour[miny:maxy + 1, minx:maxx + 1][ok] = rgb


def panel(image, size, background):
    out = Image.new("RGB", size, background)
    out.paste(image, ((size[0] - image.width) // 2, (size[1] - image.height) // 2))
    return out


def hand_close_up(variant, slim, yaw, size=(240, 270)):
    """The gloved right arm alone, close up, centred."""
    image = third_person(variant, slim, yaw, px=300, size=(700, 700), focus=1.1, arm_only=True)
    background = (46, 44, 56)
    pixels = np.asarray(image)
    mask = np.any(np.abs(pixels.astype(int) - background) > 2, axis=2)
    ys, xs = np.nonzero(mask)
    box = image.crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    return panel(box, size, background)


def titled(sheet, title):
    bar = Image.new("RGB", (sheet.width, 28), (30, 29, 38))
    ImageDraw.Draw(bar).text((10, 8), title, fill=(235, 235, 235))
    out = Image.new("RGB", (sheet.width, sheet.height + 28))
    out.paste(bar, (0, 0))
    out.paste(sheet, (0, 28))
    return out


def previews():
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    rows = []
    for variant, spec in VARIANTS.items():
        big = Image.new("RGBA", (240, 270), (139, 139, 139, 255))
        big.alpha_composite(icon(variant).resize((176, 176), Image.NEAREST), (32, 16))
        big.alpha_composite(icon(variant), (40, 222))
        big.alpha_composite(icon(variant).resize((32, 32), Image.NEAREST), (72, 214))
        top = [big.convert("RGB"), first_person(variant, False), first_person(variant, True)]
        rows.append(titled(geo_preview.contact_sheet(
            top, ["icon (16x, 1x, 2x)", "first person, wide arm (Steve)", "first person, slim arm (Alex)"]),
            spec["name"]))
        bottom = [hand_close_up(variant, False, 20), hand_close_up(variant, False, 90),
                  hand_close_up(variant, False, 200),
                  third_person(variant, False, 20, px=120, size=(240, 270)),
                  third_person(variant, True, 20, px=120, size=(240, 270))]
        rows.append(geo_preview.contact_sheet(bottom, ["arm, front", "arm, outside", "arm, back",
                                                       "Steve", "Alex"]))
    out = Image.new("RGB", (max(r.width for r in rows), sum(r.height for r in rows)), (30, 29, 38))
    y = 0
    for row in rows:
        out.paste(row, (0, y))
        y += row.height
    out.save(os.path.join(PREVIEW_DIR, "preview.png"))
    tmp = os.path.join(PREVIEW_DIR, "_tmp")
    if os.path.isdir(tmp):
        for name in os.listdir(tmp):
            os.remove(os.path.join(tmp, name))
        os.rmdir(tmp)
    print("wrote", os.path.relpath(os.path.join(PREVIEW_DIR, "preview.png"), ROOT))


def write_assets():
    icon("a").save(os.path.join(ASSETS, "textures", "item", "joseph_glove.png"))
    glove_layer("a", False).save(os.path.join(ASSETS, "textures", "entity", "joseph_glove.png"))
    glove_layer("a", True).save(os.path.join(ASSETS, "textures", "entity", "joseph_glove_slim.png"))
    hidden = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]}
    model = {"parent": "minecraft:item/generated",
             "textures": {"layer0": "craftingrequiem:item/joseph_glove"},
             # worn, not held: nothing in the hand (the glove is drawn on the arm)
             "display": {name: hidden for name in ("thirdperson_righthand", "thirdperson_lefthand",
                                                   "firstperson_righthand", "firstperson_lefthand")}}
    with open(os.path.join(ASSETS, "models", "item", "joseph_glove.json"), "w", newline="\n") as f:
        json.dump(model, f, indent=2)
        f.write("\n")
    print("wrote the icon, the worn textures (wide and slim) and the item model")


if __name__ == "__main__":
    write_assets()
    previews()
