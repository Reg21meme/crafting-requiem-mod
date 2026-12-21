"""Epitaph on the user's screen (client/EpitaphOverlay) and the Bleeding effect icon.

Run from the repo root:  python tools/epitaph_hud/make_epitaph_hud.py

Epitaph is the face on King Crimson's forehead. While it is open, a bigger copy sits at the top of the
screen, its eyes looking around: a round pink face set in a grey metal ring. It looks mad without eyebrows:
round green eyes with a dark lid shadow inside them that slopes down toward the middle, creases between
them, and bared, clenched teeth in a frown.

Pixel art, 40x40: the game draws one texel per GUI unit with no smoothing, so the pixels stay square and
crisp at every GUI scale. The face comes in three layers, so the game can move the pupils:
  face.png      everything, with plain green eyes (no pupils)
  pupil.png     one pupil, a 2x2 block (the game draws two, where the eyes look)
  face_top.png  the face again, with see-through eye holes: drawn over the pupils, it keeps them inside
                the eyes (out of the lid shadow) and puts the shadow's edge and the eye's shine over them
The pupils jump whole pixels: PUPIL_OFFSETS below lists where they go for each look, and EpitaphOverlay
uses the same numbers (EYE_X, EYE_Y, PUPIL_OFFSETS).

Also:
  vignette.png  white with alpha rising toward the screen edges (the game tints it red and pulses it)
  textures/mob_effect/bleeding.png  the Bleeding effect icon (18x18 pixel art, a drop of blood)

Previews in previews/epitaph_hud/.
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures")
OUT_DIR = os.path.join(ASSETS, "gui", "epitaph")
ICON_OUT = os.path.join(ASSETS, "mob_effect", "bleeding.png")
PREVIEW_DIR = os.path.join(ROOT, "previews", "epitaph_hud")

SIZE = 40           # the face picture, in texels (= GUI units on the screen)
C = SIZE / 2        # its middle, on a pixel corner, so the left half mirrors the right exactly

# ---- the layout (EpitaphOverlay uses the same numbers)
EYE_X = 8           # eye centres (pixel corners): this far either side of the middle...
EYE_Y = 17          # ...and this far down
EYE_R = 5.1         # 10 px across
FACE_R = 16         # the pink face inside the ring
PUPIL = 2           # a pupil is a 2x2 block
# Where each pupil's centre goes for each look, in whole pixels from its eye's centre, for the eye on the
# viewer's left (x to the viewer's right, y down). The other eye is the mirror image. Both pupils go up
# against the lid shadow when it looks up; it slopes down toward the middle, so the inner one is 2 pixels lower.
PUPIL_OFFSETS = {
    "glare": (1, 2),        # low and inward
    "up_left": (-2, -2),
    "up_right": (2, 0),
    "down_right": (2, 3),
    "down_left": (-2, 3),
}
MIRRORED = {"glare": "glare", "up_left": "up_right", "up_right": "up_left",
            "down_right": "down_left", "down_left": "down_right"}

# ---- palette (the forehead face's colours, from tools/king_crimson, with more steps)
PINK_LIGHT = (255, 206, 222)
PINK = (238, 146, 178)
PINK_SHADE = (198, 100, 140)
PINK_DARK = (150, 64, 104)
CREASE = (160, 66, 108)
OUTLINE = (58, 14, 36)
EYE_LIGHT = (150, 236, 120)
EYE = (74, 196, 84)
EYE_DARK = (40, 140, 58)
LID = (26, 92, 42)          # the lid shadow inside the eye (lighter than the pupils, so they stand out on it)
LID_DEEP = (14, 58, 26)
PUPIL_COLOUR = (12, 18, 14)
TEETH = (246, 242, 234)
TEETH_SHADE = (196, 184, 190)
MOUTH_DARK = (40, 8, 24)
RIM_HI = (232, 228, 242)
RIM_LIGHT = (184, 176, 200)
RIM = (136, 128, 152)
RIM_SHADE = (104, 96, 122)
RIM_DARK = (70, 62, 88)
RIM_OUTLINE = (34, 26, 44)
GLINT = (255, 255, 255)

LIGHT = np.array([0.0, -0.62, 0.78])  # from above, toward the viewer (straight above: the face stays symmetric)
LIGHT = LIGHT / np.linalg.norm(LIGHT)


# ------------------------------------------------------------------ the face (pixel art)
def eyes():
    """(centre x, centre y, which way the middle of the face is), the viewer's left eye first."""
    return [(C - EYE_X, EYE_Y, +1), (C + EYE_X, EYE_Y, -1)]


def lid_line(x, ex, ey, inward):
    """The lid shadow's lower edge: slopes down toward the middle of the face (the glare)."""
    return ey - 2.0 + 0.5 * (x - ex) * inward


def in_eye(px, py, ex, ey):
    return math.hypot(px - ex, py - ey) < EYE_R


def eye_at(px, py):
    for ex, ey, inward in eyes():
        if math.hypot(px - ex, py - ey) < EYE_R + 1.0:
            return ex, ey, inward
    return None


def is_open(i, j):
    """Whether pixel (i, j) is the eye's open green part (where the pupils show)."""
    px, py = i + 0.5, j + 0.5
    for ex, ey, inward in eyes():
        if in_eye(px, py, ex, ey) and py > lid_line(px, ex, ey, inward):
            return True
    return False


def mouth(px):
    """(top, bottom) of the frowning mouth's opening at x, or None outside it: it arches up in the middle."""
    half = 7.0
    u = (px - C) / half
    if abs(u) >= 1:
        return None
    top = 25.0 + 3.5 * u * u
    height = 4.6 * (1 - u * u) ** 0.5
    return top, top + height


def face_pixel(i, j):
    """The face picture's colour at pixel (i, j) (RGB), or None where it is see-through."""
    px, py = i + 0.5, j + 0.5
    dx, dy = px - C, py - C
    r = math.hypot(dx, dy)
    if r >= 20:
        return None
    if r >= 19 or FACE_R <= r < FACE_R + 1:
        return RIM_OUTLINE
    if r >= FACE_R + 1:
        # the metal ring: a rounded band lit from above
        u = (r - FACE_R - 1) / (19 - FACE_R - 1)
        phi = (u - 0.5) * math.pi * 0.9
        n = np.array([dx / r * math.sin(phi), dy / r * math.sin(phi), math.cos(phi)])
        d = float(n @ LIGHT)
        return RIM_HI if d > 0.93 else RIM_LIGHT if d > 0.72 else RIM if d > 0.45 else RIM_SHADE if d > 0.2 else RIM_DARK

    # --- the pink dome
    k = min(r / FACE_R, 0.999)
    n = np.array([dx / FACE_R * 0.9, dy / FACE_R * 0.9, math.sqrt(1 - k * k) * 1.4 + 0.3])
    d = float(n / np.linalg.norm(n) @ LIGHT)
    tone = 3 if d > 0.965 else 2 if d > 0.5 else 1 if d > 0.28 else 0
    if r >= FACE_R - 1 and (dx * LIGHT[0] + dy * LIGHT[1]) / r > 0.25:
        tone = max(0, tone - 1)  # the ring's shadow, on the side toward the light
    skin = (PINK_DARK, PINK_SHADE, PINK, PINK_LIGHT)[tone]

    # --- the eyes: a dark outline, the lid shadow above the slope, green below, lighter low down
    eye = eye_at(px, py)
    if eye is not None:
        ex, ey, inward = eye
        if in_eye(px, py, ex, ey):
            line = lid_line(px, ex, ey, inward)
            if py < line:
                return LID_DEEP if py < line - 2 else LID
            if abs(px - ex) > 3.6:
                return EYE_DARK  # the eye's sides
            if py > ey + 3:
                return EYE_LIGHT if abs(px - ex) < 2.5 else EYE
            return EYE
        return OUTLINE  # the ring of pixels just outside the eye

    # --- creases rising from the inner end of each lid toward the middle of the forehead
    for side in (-1, 1):
        for cx, cy in ((C + side * 1.5, 12.5), (C + side * 1.5, 11.5), (C + side * 0.5, 10.5)):
            if abs(px - cx) < 0.5 and abs(py - cy) < 0.5:
                return CREASE

    # --- the mouth: bared, clenched teeth in a frown, with a dark outline
    m = mouth(px)
    if m is not None and m[0] < py < m[1]:
        top, bottom = m
        col = math.floor(abs(px - C))  # 0 = the two middle columns
        if col % 3 == 1:
            return MOUTH_DARK  # the gaps between the teeth
        middle = (top + bottom) / 2
        if abs(py - middle) < 0.5:
            return MOUTH_DARK  # the bite
        if col >= 6:
            return MOUTH_DARK  # the corners
        return TEETH if py < middle else TEETH_SHADE
    if near_mouth(px, py):
        return OUTLINE
    # lines down from the mouth's corners, and the chin pushed up under it
    for side in (-1, 1):
        if (abs(px - (C + side * 7.5)) < 0.5 and 28 < py < 30) or (abs(px - (C + side * 8.5)) < 0.5 and 29 < py < 31):
            return CREASE
    return skin


def near_mouth(px, py):
    """The mouth's outline: next to its opening (sideways, up, down or diagonally)."""
    for ddx in (-1, 0, 1):
        for ddy in (-1, 0, 1):
            m = mouth(px + ddx)
            if m is not None and m[0] < py + ddy < m[1]:
                return True
    return False


def build_face():
    """(face, face_top): RGBA images of the whole face, and of the face with see-through eye holes."""
    face = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    top = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    for j in range(SIZE):
        for i in range(SIZE):
            c = face_pixel(i, j)
            if c is None:
                continue
            face.putpixel((i, j), c + (255,))
            if not is_open(i, j):
                top.putpixel((i, j), c + (255,))
                continue
    # the eye's shine, one pixel high on the outer side of each (mirrored), over the pupil if it is there
    for ex, ey, inward in eyes():
        i = int(ex - inward * 3.5 - 0.5)
        j = first_open_row(i) + 1
        top.putpixel((i, j), GLINT + (230,))
    return face, top


def first_open_row(i):
    for j in range(SIZE):
        if is_open(i, j):
            return j
    raise ValueError(f"column {i} has no open eye pixels")


def build_pupil():
    return Image.new("RGBA", (PUPIL, PUPIL), PUPIL_COLOUR + (255,))


def pupil_offset(eye_index, look):
    """Where the pupil's centre goes for a look, from the centre of eye 0 (the viewer's left) or 1."""
    if eye_index == 0:
        return PUPIL_OFFSETS[look]
    ox, oy = PUPIL_OFFSETS[MIRRORED[look]]
    return -ox, oy


def pupil_spot(eye_index, look):
    """Top-left pixel of the pupil of eye 0 (the viewer's left) or 1 for a look."""
    return moving_pupil_spot(eye_index, look, look, 1.0)


def eased(t):
    """EpitaphGaze's easing: slow at both ends."""
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


def moving_pupil_spot(eye_index, start, end, progress):
    """Top-left pixel of a pupil on its way from one look to another (progress already eased), as EpitaphOverlay
    draws it: the whole pixel nearest the point on the line between the two spots (Java's Math.round)."""
    ex, ey, _ = eyes()[eye_index]
    (fx, fy), (tx, ty) = pupil_offset(eye_index, start), pupil_offset(eye_index, end)
    ox = math.floor(fx + (tx - fx) * progress + 0.5)
    oy = math.floor(fy + (ty - fy) * progress + 0.5)
    return int(ex + ox - PUPIL / 2), int(ey + oy - PUPIL / 2)


def returning_pupil_spot(eye_index, start, end, progress, back):
    """Top-left pixel of a pupil going back to the centre (the glare) after Epitaph closed early, from where it was
    on its way from start to end (EpitaphGaze.Gaze.lerp with back > 0; both already eased)."""
    ex, ey, _ = eyes()[eye_index]
    (fx, fy), (tx, ty) = pupil_offset(eye_index, start), pupil_offset(eye_index, end)
    gx, gy = pupil_offset(eye_index, "glare")
    on_x, on_y = fx + (tx - fx) * progress, fy + (ty - fy) * progress
    ox = math.floor(on_x + (gx - on_x) * back + 0.5)
    oy = math.floor(on_y + (gy - on_y) * back + 0.5)
    return int(ex + ox - PUPIL / 2), int(ey + oy - PUPIL / 2)


def visible_pixels(spot):
    x0, y0 = spot
    return sum(is_open(i, j) for i in range(x0, x0 + PUPIL) for j in range(y0, y0 + PUPIL))


def check_pupils():
    """Every pupil pixel of every look is inside its eye's open part (none lost under the lid or the rim)."""
    for look in PUPIL_OFFSETS:
        for eye_index in (0, 1):
            x0, y0 = pupil_spot(eye_index, look)
            for i in range(x0, x0 + PUPIL):
                for j in range(y0, y0 + PUPIL):
                    assert is_open(i, j), f"{look}: eye {eye_index}'s pupil pixel ({i}, {j}) is not in the open eye"
    # on the way from any look to any other, a pupil may slip partly under the lid, but never out of sight
    worst = PUPIL * PUPIL
    for start in PUPIL_OFFSETS:
        for end in PUPIL_OFFSETS:
            for step in range(101):
                for eye_index in (0, 1):
                    seen = visible_pixels(moving_pupil_spot(eye_index, start, end, eased(step / 100)))
                    assert seen >= 2, f"{start} -> {end}: eye {eye_index}'s pupil is out of sight at {step}%"
                    worst = min(worst, seen)
    print(f"pupils on the move: at least {worst} of {PUPIL * PUPIL} pixels in sight")
    # closed early, anywhere on any move: on the way back to the centre they stay in sight too
    worst_back = PUPIL * PUPIL
    for start in PUPIL_OFFSETS:
        for end in PUPIL_OFFSETS:
            for step in range(11):
                for back in range(21):
                    for eye_index in (0, 1):
                        spot = returning_pupil_spot(eye_index, start, end, eased(step / 10), eased(back / 20))
                        seen = visible_pixels(spot)
                        assert seen >= 2, f"{start} -> {end} closed at {step * 10}%: eye {eye_index}'s pupil is out of sight"
                        worst_back = min(worst_back, seen)
    print(f"pupils going back to the centre after an early close: at least {worst_back} of {PUPIL * PUPIL} pixels in sight")
    # mirror symmetry of the face itself
    face, _ = build_face()
    a = np.asarray(face)
    assert (a == a[:, ::-1]).all(), "the face is not mirror-symmetric"


# ------------------------------------------------------------------ the timer ring (drawn by the game)
# EpitaphOverlay draws a ring of pixels round the face (one GUI unit each), lit for the time left; the
# previews draw it the same way. Its numbers are EpitaphOverlay's RING_* constants.
RING_INNER = 21
RING_OUTER = 24
RING_SEGMENTS = 16
RING_GAP = 1.0      # pixels of gap at the start of each segment
RING_LEFT = (0xFF, 0x33, 0x55, 255)
RING_EDGE = (0xA8, 0x14, 0x30, 255)
RING_GONE = (0x30, 0x08, 0x10, 0x66)


def ring_pixels():
    """(x, y, angle 0..1 clockwise from the top, edge) for each pixel of the ring, from the face's centre."""
    out = []
    for y in range(-RING_OUTER, RING_OUTER):
        for x in range(-RING_OUTER, RING_OUTER):
            px, py = x + 0.5, y + 0.5
            r = math.hypot(px, py)
            if not RING_INNER <= r < RING_OUTER:
                continue
            a = (math.atan2(px, -py) / (2 * math.pi)) % 1.0
            if (a * RING_SEGMENTS % 1.0) * (2 * math.pi * r / RING_SEGMENTS) < RING_GAP:
                continue
            out.append((x, y, a, r < RING_INNER + 1 or r >= RING_OUTER - 1))
    return out


def draw_ring(img, cx, cy, left, scale):
    d = ImageDraw.Draw(img)
    for x, y, a, edge in ring_pixels():
        c = (RING_EDGE if edge else RING_LEFT) if a < left else RING_GONE
        x0, y0 = (cx + x) * scale, (cy + y) * scale
        d.rectangle([x0, y0, x0 + scale - 1, y0 + scale - 1], fill=c)



# ------------------------------------------------------------------ the screen-edge vignette
def smooth(edge0, edge1, v):
    t = np.clip((v - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def build_vignette(size=256):
    c = (np.arange(size) + 0.5) / size * 2 - 1
    x, y = np.meshgrid(c, c)
    d = np.sqrt((np.abs(x) ** 3 + np.abs(y) ** 3)) ** (2 / 3) / 1.0  # a rounded rectangle
    a = smooth(0.6, 1.18, d) ** 1.4
    # uneven, like blood vessels pressing in from the edges
    ang = np.arctan2(y, x)
    wobble = 0.82 + 0.18 * np.sin(ang * 7 + 1.3) * np.sin(ang * 13 + 0.4)
    a = np.clip(a * wobble, 0, 1)
    img = np.zeros((size, size, 4), dtype=np.uint8)
    img[..., :3] = 255
    img[..., 3] = np.round(a * 255).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


# ------------------------------------------------------------------ Bleeding icon (pixel art)
def build_bleeding_icon():
    w = h = 18
    fill = [[None] * w for _ in range(h)]

    def in_drop(px, py, cx=8.5, cy=11.0, r=5.2, tip=1.5):
        if py >= cy:
            return math.hypot(px - cx, py - cy) <= r
        t = (py - tip) / (cy - tip)
        if t < 0:
            return False
        return abs(px - cx) <= r * t ** 0.85

    def in_small(px, py):  # a second, smaller drop falling beside it
        return math.hypot(px - 14.5, py - 5.5) <= 1.6

    for j in range(h):
        for i in range(w):
            px, py = i + 0.5, j + 0.5
            if in_drop(px, py):
                shade = (px - 8.5) * 0.5 + (py - 11) * 0.6  # lit from the top left
                c = (206, 22, 36) if shade < 0 else (168, 12, 28) if shade < 2.5 else (122, 6, 20)
                fill[j][i] = c
            elif in_small(px, py):
                fill[j][i] = (176, 14, 30)
    # highlight
    for i, j in ((6, 9), (6, 10), (7, 8), (6, 11)):
        fill[j][i] = (255, 132, 132)
    fill[5][14] = (236, 80, 90)
    # dark outline round everything
    out = [[None] * w for _ in range(h)]
    for j in range(h):
        for i in range(w):
            if fill[j][i] is not None:
                out[j][i] = fill[j][i]
                continue
            near = any(0 <= j + dj < h and 0 <= i + di < w and fill[j + dj][i + di] is not None
                       for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if near:
                out[j][i] = (52, 0, 8)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for j in range(h):
        for i in range(w):
            if out[j][i] is not None:
                img.putpixel((i, j), out[j][i] + (255,))
    return img




# ------------------------------------------------------------------ previews
LOOKS = ("glare", "up_left", "up_right", "down_right", "down_left")
MOVE_TICKS = 6  # EpitaphGaze.MOVE_TICKS: the eyes glide from one look to the next over this many ticks


def composite(face, pupil, top, look, start=None, progress=1.0):
    """The face as the game draws it, with the eyes looking one way (or on their way there from start)."""
    img = face.copy()
    for eye_index in (0, 1):
        img.alpha_composite(pupil, moving_pupil_spot(eye_index, start or look, look, progress))
    img.alpha_composite(top)
    return img


def glide_preview(face, pupil, top):
    """The eyes moving from one look to the next, a frame per tick (EpitaphGaze.MOVE_TICKS), the eyes only."""
    # the first move, some in the middle, and the last: back to the centre for the end of the window
    moves = (("glare", "up_right"), ("up_right", "down_left"), ("down_left", "up_left"), ("up_left", "down_right"),
             ("down_right", "up_right"), ("up_right", "glare"))
    scale = 8
    crop = (4, 9, 36, 25)
    fw, fh = (crop[2] - crop[0]) * scale, (crop[3] - crop[1]) * scale
    sheet = Image.new("RGBA", (130 + (MOVE_TICKS + 1) * (fw + 8), len(moves) * (fh + 24) + 24), (46, 44, 56, 255))
    d = ImageDraw.Draw(sheet)
    for tick in range(MOVE_TICKS + 1):
        d.text((130 + tick * (fw + 8), 6), f"tick {tick}", fill=(230, 230, 230, 255))
    for row, (start, end) in enumerate(moves):
        y = 24 + row * (fh + 24)
        d.text((8, y + fh // 2 - 6), f"{start} ->\n{end}".replace("_", " "), fill=(230, 230, 230, 255))
        for tick in range(MOVE_TICKS + 1):
            frame = composite(face, pupil, top, end, start, eased(tick / MOVE_TICKS)).crop(crop)
            sheet.alpha_composite(frame.resize((fw, fh), Image.NEAREST), (130 + tick * (fw + 8), y))
    return sheet


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(os.path.dirname(ICON_OUT), exist_ok=True)
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    check_pupils()
    face_img, top_img = build_face()
    pupil_img = build_pupil()
    vignette = build_vignette()
    icon = build_bleeding_icon()
    for name, img in (("face", face_img), ("face_top", top_img), ("pupil", pupil_img), ("vignette", vignette)):
        path = os.path.join(OUT_DIR, name + ".png")
        img.save(path)
        print("wrote", os.path.relpath(path, ROOT))
    icon.save(ICON_OUT)
    print("wrote", os.path.relpath(ICON_OUT, ROOT))

    # the face looking each way, large, pixels kept square
    scale = 10
    tiles = []
    for look in LOOKS:
        bg = Image.new("RGBA", (SIZE * scale + 20, SIZE * scale + 40), (46, 44, 56, 255))
        bg.alpha_composite(composite(face_img, pupil_img, top_img, look).resize((SIZE * scale,) * 2, Image.NEAREST), (10, 30))
        ImageDraw.Draw(bg).text((10, 8), look.replace("_", " "), fill=(230, 230, 230, 255))
        tiles.append(bg)
    sheet = Image.new("RGBA", (tiles[0].width * 3, tiles[0].height * 2), (46, 44, 56, 255))
    for i, t in enumerate(tiles):
        sheet.paste(t, ((i % 3) * t.width, (i // 3) * t.height))
    # the last tile: the layers
    layers = Image.new("RGBA", (tiles[0].width, tiles[0].height), (46, 44, 56, 255))
    small = scale * 3 // 4
    for n, img in enumerate((face_img, top_img)):
        layers.alpha_composite(img.resize((SIZE * small // 2,) * 2, Image.NEAREST), (10 + n * (SIZE * small // 2 + 10), 30))
    layers.alpha_composite(pupil_img.resize((PUPIL * small,) * 2, Image.NEAREST), (10, 60 + SIZE * small // 2))
    ImageDraw.Draw(layers).text((10, 8), "face / face_top / pupil", fill=(230, 230, 230, 255))
    sheet.paste(layers, (2 * tiles[0].width, tiles[0].height))
    sheet.save(os.path.join(PREVIEW_DIR, "face.png"))
    glide_preview(face_img, pupil_img, top_img).save(os.path.join(PREVIEW_DIR, "glide.png"))

    # on a game screenshot, at GUI scale 3 (a 1280x720 window), as EpitaphOverlay draws it
    shot_path = os.path.join(ROOT, "run", "screenshots", "tour_01_before.png")
    screen = (Image.open(shot_path).convert("RGBA").resize((1280, 720)) if os.path.exists(shot_path)
              else Image.new("RGBA", (1280, 720), (90, 130, 170, 255)))
    gui = 3
    pulse_rgb = (0xD0, 0x10, 0x30)
    for pulse, look, left, name in ((0.3, "up_left", 0.7, "screen_low_pulse"), (0.52, "down_right", 0.35, "screen_high_pulse")):
        s = screen.copy()
        tint = Image.new("RGBA", vignette.size, pulse_rgb + (255,))
        tint.putalpha(vignette.getchannel("A").point(lambda v: round(v * pulse)))
        s.alpha_composite(tint.resize(s.size, Image.BILINEAR))
        gui_w = 1280 // gui
        fx, fy = round(gui_w / 2 - C), TOP_GAP + RING_OUTER - int(C)
        ring = Image.new("RGBA", s.size, (0, 0, 0, 0))
        draw_ring(ring, fx + int(C), fy + int(C), left, gui)
        s.alpha_composite(ring)
        f = composite(face_img, pupil_img, top_img, look).resize((SIZE * gui,) * 2, Image.NEAREST)
        s.alpha_composite(f, (fx * gui, fy * gui))
        s.save(os.path.join(PREVIEW_DIR, name + ".png"))

    icon.resize((18 * 12, 18 * 12), Image.NEAREST).save(os.path.join(PREVIEW_DIR, "bleeding_icon.png"))
    stale = os.path.join(PREVIEW_DIR, "layers.png")  # the smooth face's layer sheet; now part of face.png
    if os.path.exists(stale):
        os.remove(stale)
    print("wrote previews to", os.path.relpath(PREVIEW_DIR, ROOT))


TOP_GAP = 4  # GUI units above the ring (EpitaphOverlay.TOP_GAP)


if __name__ == "__main__":
    main()
