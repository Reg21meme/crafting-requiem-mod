"""The clock on the screen of whoever uses Made in Heaven's Accelerated World (C) or Universe Reset (V).

An old-school analog clock (the user's ask: "a faster clock ... kinda like Epitaph, like an old school hand clock"),
pixel art like Epitaph's face: one texel per GUI unit, drawn at whole GUI units with no smoothing, at the top centre of
the screen inside a ring of pixels that runs down with the time left.

Writes:
  src/main/resources/assets/craftingrequiem/textures/gui/racing_clock/dial.png  (40x40: bezel, face, hour marks)
  previews/racing_clock/clock.png                                                (the clock at several speeds, 6x)

The hands are not in the picture: client/RacingClock.java draws them pixel by pixel from the time the user's sky shows
(hour, minute, and a red second hand), and when a hand turns too fast to see it leaves a fading fan behind it, then a
whole blurred disc. This script draws them the same way for the preview, so the HAND_*, BLUR_* and RING_* numbers here
must match RacingClock's.

Run: python tools/racing_clock/make_racing_clock.py
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures", "gui", "racing_clock")
PREVIEW = os.path.join(ROOT, "previews", "racing_clock")

SIZE = 40          # texels; the centre is the corner between the middle four
CENTRE = SIZE / 2

# the dial
BEZEL_OUT = 19.6   # radii, in texels from the centre
BEZEL_EDGE = 18.8
BEZEL_IN = 16.9
FACE_R = 16.0
MARK_OUT = 15.2
MARK_IN = 12.8     # the other hours
MARK_IN_QUARTER = 11.6  # 12, 3, 6 and 9: longer and wider
MARK_HALF = 0.55
MARK_HALF_QUARTER = 1.0

GOLD_LIGHT = (255, 232, 130)
GOLD = (236, 186, 58)
GOLD_SHADE = (196, 138, 34)
GOLD_DARK = (132, 86, 22)
IVORY = (246, 238, 214)
IVORY_SHADE = (214, 198, 160)
MARK = (44, 36, 42)

# the hands (RacingClock's HOUR/MINUTE/SECOND): length, half width, tail behind the centre (texels)
HANDS = {
    "hour": (8.5, 1.0, 0.0),
    "minute": (12.5, 0.6, 0.0),
    "second": (14.5, 0.5, 3.5),
}
HAND = (30, 26, 34)
SECOND_HAND = (206, 40, 52)
CAP_RADIUS = 1.0
CAP = GOLD
CAP_LIGHT = GOLD_LIGHT
# a hand leaves a fan over the turn it made in the last BLUR_TICKS ticks; past a whole turn it is a disc
BLUR_TICKS = 0.5
BLUR_ALPHA = {"hour": 0.5, "minute": 0.5, "second": 0.3}
DISC_FROM = 0.6    # turns per blur where a fan starts evening out into a disc
# day ticks per turn of each hand: 12 hours, 1 hour, 1 minute (a day is 24000 ticks, from 6:00)
PERIOD = {"hour": 12000.0, "minute": 1000.0, "second": 1000.0 / 60.0}

# the ring of time left round the dial (Epitaph's numbers)
RING_INNER = 21
RING_OUTER = 24
RING_SEGMENTS = 16
RING_GAP = 1.0
RING_LEFT = (156, 217, 255, 255)
RING_EDGE = (74, 143, 200, 255)
RING_GONE = (16, 40, 56, 102)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def dial():
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for j in range(SIZE):
        for i in range(SIZE):
            x, y = i + 0.5 - CENTRE, j + 0.5 - CENTRE
            r = math.hypot(x, y)
            if r > BEZEL_OUT:
                continue
            light = (-x - y) / (r * math.sqrt(2)) if r > 0 else 0.0  # lit from the top left
            if r > BEZEL_EDGE:
                c = GOLD_DARK
            elif r > BEZEL_IN:
                c = mix(GOLD_SHADE, GOLD_LIGHT, (light + 1) / 2) if light > -0.2 else mix(GOLD_SHADE, GOLD, (light + 1) / 0.8)
            elif r > FACE_R:
                c = mix(GOLD_DARK, GOLD_SHADE, (1 - light) / 2)  # the inner lip: a recess, lit from the other side
            else:
                c = IVORY
                if r > 13.0:  # shaded toward the rim, more under the bezel's top left
                    c = mix(c, IVORY_SHADE, (r - 13.0) / 3.0 * (0.45 + 0.35 * max(0.0, light)))
                for h in range(12):
                    a = math.radians(h * 30)
                    dx, dy = math.sin(a), -math.cos(a)
                    along = x * dx + y * dy
                    across = abs(x * dy - y * dx)
                    quarter = h % 3 == 0
                    if (MARK_IN_QUARTER if quarter else MARK_IN) <= along <= MARK_OUT \
                            and across <= (MARK_HALF_QUARTER if quarter else MARK_HALF):
                        c = MARK
            px[i, j] = (*c, 255)
    return img


# ---------------------------------------------------------------- the hands, as RacingClock draws them
def segment_distance(x, y, dx, dy, start, end):
    along = max(start, min(end, x * dx + y * dy))
    return math.hypot(x - along * dx, y - along * dy)


def solid_alpha(sweep):
    """A hand turning fast is no longer crisp: whole below a fifth of a turn per blur, gone from a whole turn (only its
    blur is left)."""
    return max(0.0, min(1.0, 1.0 - (sweep - 0.2) / 0.8))


def blur_alpha(behind, sweep, alpha):
    """How much of a hand's blur covers a spot `behind` (turns, 0..1) the hand, for a sweep of `sweep` turns: a fan
    fading toward where the hand was BLUR_TICKS ago; from DISC_FROM of a turn it evens out into a disc, which gets
    fainter the faster the hand spins (spread over more turns)."""
    if sweep <= 0.0:
        return 0.0
    if sweep >= 1.0:
        return alpha * 0.5 / math.sqrt(sweep)
    fan = max(0.0, 1.0 - behind / sweep)
    even = max(0.0, min(1.0, (sweep - DISC_FROM) / (1.0 - DISC_FROM)))
    return alpha * (fan * (1 - even) + 0.5 * even)


def over(dst, colour, alpha):
    """Paint `colour` at `alpha` over dst (r, g, b, a; straight alpha)."""
    if alpha <= 0.0:
        return dst
    r, g, b, a = dst
    out_a = alpha + a * (1 - alpha)
    if out_a <= 0.0:
        return dst
    mixed = [(c * alpha + d * a * (1 - alpha)) / out_a for c, d in zip(colour, (r, g, b))]
    return (*mixed, out_a)


def hands_layer(time, speed):
    """The hands at `time` (day ticks), turning `speed` day ticks a tick: one RGBA pixel per texel (or None)."""
    out = [[None] * SIZE for _ in range(SIZE)]
    hands = []
    for name in ("hour", "minute", "second"):
        turn = ((time + 6000.0) / PERIOD[name]) % 1.0 if name == "hour" else (time / PERIOD[name]) % 1.0
        sweep = speed * BLUR_TICKS / PERIOD[name]
        hands.append((name, turn, sweep))
    for j in range(SIZE):
        for i in range(SIZE):
            x, y = i + 0.5 - CENTRE, j + 0.5 - CENTRE
            r = math.hypot(x, y)
            if r > FACE_R:
                continue
            angle = (math.atan2(x, -y) / (2 * math.pi)) % 1.0
            colour = (0.0, 0.0, 0.0, 0.0)
            for name, turn, sweep in hands:
                length, half, tail = HANDS[name]
                tint = SECOND_HAND if name == "second" else HAND
                if 1.0 <= r <= length:
                    colour = over(colour, tint, blur_alpha((turn - angle) % 1.0, sweep, BLUR_ALPHA[name]))
                dx, dy = math.sin(turn * 2 * math.pi), -math.cos(turn * 2 * math.pi)
                if segment_distance(x, y, dx, dy, -tail, length) <= half:
                    colour = over(colour, tint, solid_alpha(sweep))
            if r <= CAP_RADIUS:
                colour = (*(CAP_LIGHT if x < 0 and y < 0 else CAP), 1.0)
            if colour[3] > 0.0:
                out[j][i] = colour
    return out


def ring_pixels():
    pixels = []
    for y in range(-RING_OUTER, RING_OUTER):
        for x in range(-RING_OUTER, RING_OUTER):
            px, py = x + 0.5, y + 0.5
            r = math.hypot(px, py)
            if r < RING_INNER or r >= RING_OUTER:
                continue
            angle = (math.atan2(px, -py) / (2 * math.pi)) % 1.0
            into = angle * RING_SEGMENTS - math.floor(angle * RING_SEGMENTS)
            if into * (2 * math.pi * r / RING_SEGMENTS) < RING_GAP:
                continue
            pixels.append((x, y, angle, r < RING_INNER + 1 or r >= RING_OUTER - 1))
    return pixels


def screen(face, time, speed, left):
    """The clock as it shows on the screen: ring, dial, hands (GUI units, 2 margin)."""
    size = RING_OUTER * 2 + 4
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c = size // 2
    for x, y, angle, edge in ring_pixels():
        img.putpixel((c + x, c + y), (RING_EDGE if edge else RING_LEFT) if angle < left else RING_GONE)
    img.alpha_composite(face, (c - SIZE // 2, c - SIZE // 2))
    hands = hands_layer(time, speed)
    for j in range(SIZE):
        for i in range(SIZE):
            if hands[j][i] is not None:
                r, g, b, a = hands[j][i]
                under = img.getpixel((c - SIZE // 2 + i, c - SIZE // 2 + j))
                top = over((under[0], under[1], under[2], under[3] / 255), (r, g, b), a)
                img.putpixel((c - SIZE // 2 + i, c - SIZE // 2 + j),
                             tuple(round(v) for v in top[:3]) + (round(top[3] * 255),))
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    face = dial()
    face.save(os.path.join(OUT, "dial.png"))
    print("wrote", os.path.relpath(os.path.join(OUT, "dial.png"), ROOT))

    # symmetric: the picture is its own mirror image left to right (the bezel's light aside, which comes from the left)
    marks = np.array(face)[:, :, :3]
    is_mark = np.all(marks == MARK, axis=2)
    assert (is_mark == is_mark[:, ::-1]).all() and (is_mark == is_mark[::-1, :]).all(), "the hour marks aren't symmetric"

    cases = [
        ("6:00, normal", 0, 1, 1.0),
        ("10:10, normal", 4166, 1, 0.9),
        ("C: 600/tick", 9700, 601, 0.7),
        ("C settling: 60/tick", 13200, 60, 0.0),
        ("V starting: 40/tick", 2500, 40, 0.85),
        ("V: 600/tick", 15800, 600, 0.5),
        ("V near the end: 2400", 21300, 2400, 0.1),
        ("after the reset: 6:00", 24000, 1, 0.0),
    ]
    scale = 6
    tiles = []
    for label, time, speed, left in cases:
        tile = Image.new("RGBA", ((RING_OUTER * 2 + 4) * scale, (RING_OUTER * 2 + 4) * scale + 22), (58, 92, 70, 255))
        clock = screen(face, time, speed, left).resize(((RING_OUTER * 2 + 4) * scale,) * 2, Image.NEAREST)
        tile.alpha_composite(clock, (0, 22))
        ImageDraw.Draw(tile).text((6, 5), label, fill=(255, 255, 255, 255))
        tiles.append(tile)
    columns = 4
    w, h = tiles[0].size
    sheet = Image.new("RGBA", (w * columns, h * math.ceil(len(tiles) / columns)), (30, 29, 38, 255))
    for n, tile in enumerate(tiles):
        sheet.alpha_composite(tile, ((n % columns) * w, (n // columns) * h))
    sheet.save(os.path.join(PREVIEW, "clock.png"))
    print("wrote", os.path.relpath(os.path.join(PREVIEW, "clock.png"), ROOT))


if __name__ == "__main__":
    main()
