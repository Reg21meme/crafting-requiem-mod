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
import random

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


# ---------------------------------------------------------------- the glass breaking (Universe Reset)
# As Universe Reset races the day faster and faster, the clock's glass cracks (the user's ask: the clock should break,
# cracks across it, since it goes so fast): from a spot near 1 o'clock, a few cracks a stage, each stage jolting the
# clock, the long ones across the face first, then a web between them; at the reset it shatters along them and the
# pieces fly apart and fall. RacingClock reads cracks.png (a frame per stage) and shards.png (the piece each face texel
# belongs to: red = its number, from 1), and moves the pieces the way shard_offset does here.
CRACK_STAGES = 6
CRACK_AT = (0.30, 0.45, 0.58, 0.70, 0.81, 0.91)  # how far through V each stage shows (RacingClock's)
CRACK_SEED = 21
IMPACT = (4.6, -5.6)    # where the glass gives first, from the centre (texels; RacingClock's IMPACT_*)
RADIALS = 9
RADIAL_STEP = 1.3       # texels between a crack's bends
GROW = 9.0              # how far (texels) a crack runs on each stage
WEB = ((5.5, 3), (10.0, 5), (14.0, 6))  # web strands: how far from the impact, from which stage
WEB_CHANCE = 0.75
MIN_SHARD = 10          # smaller pieces are joined to a neighbour
MIN_ARC = 0.06          # the bezel's arcs are at least this much of a turn
CRACK = (40, 34, 44)
CRACK_ALPHA = 0.85
GLINT = (255, 255, 255)
GLINT_ALPHA = 0.8
# the shatter (RacingClock's SHATTER_*, FLING*, LIFT, GRAVITY): GUI units and ticks
SHATTER_TICKS = 28
SHATTER_FADE_FROM = 8
FLING = 0.9             # how fast a piece flies away from the impact, plus up to FLING_MORE
FLING_MORE = 1.3
LIFT = 1.3              # and up
GRAVITY = 0.3


def face_texels():
    """The face's texels (RacingClock's FACE): (column, row, x, y) for each one whose middle is within FACE_R."""
    out = []
    for j in range(SIZE):
        for i in range(SIZE):
            x, y = i + 0.5 - CENTRE, j + 0.5 - CENTRE
            if math.hypot(x, y) <= FACE_R:
                out.append((i, j, x, y))
    return out


def texel(x, y):
    return int(math.floor(x + CENTRE)), int(math.floor(y + CENTRE))


def line_texels(a, b):
    """The texels a straight line from a to b crosses (sampled finely: an 8-connected line)."""
    n = max(1, int(math.ceil(math.hypot(b[0] - a[0], b[1] - a[1]) / 0.2)))
    return [texel(a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n) for k in range(n + 1)]


def crack_texels():
    """Every crack texel and the stage it shows from: {(column, row): stage}; the impact's texel."""
    rng = random.Random(CRACK_SEED)
    start = rng.uniform(0, 2 * math.pi)
    radials = []
    for i in range(RADIALS):
        aim = start + i * 2 * math.pi / RADIALS + rng.uniform(-0.22, 0.22)
        heading = aim
        points = [IMPACT]
        x, y = IMPACT
        while math.hypot(x, y) <= FACE_R + 1.5:  # past the rim, so it splits the face
            heading += rng.uniform(-0.45, 0.45) * 0.6 + (aim - heading) * 0.35
            x, y = x + RADIAL_STEP * math.cos(heading), y + RADIAL_STEP * math.sin(heading)
            points.append((x, y))
        radials.append((aim, points))
    # the longest first (the cracks across the face), two a stage, the rest on stage 4
    by_length = sorted(range(RADIALS), key=lambda k: -len(radials[k][1]))
    first_stage = {k: min(4, 1 + rank // 2) for rank, k in enumerate(by_length)}

    stages = {}

    def put(t, stage):
        stages[t] = min(stage, stages.get(t, CRACK_STAGES + 1))

    def point_stage(k, n):
        along = sum(math.dist(radials[k][1][m - 1], radials[k][1][m]) for m in range(1, n + 1))
        return min(CRACK_STAGES, first_stage[k] + int(along // GROW))

    for k, (aim, points) in enumerate(radials):
        for n in range(1, len(points)):
            for t in line_texels(points[n - 1], points[n]):
                put(t, point_stage(k, n))
    # the web: strands between neighbouring cracks, bowed outward a little
    order = sorted(range(RADIALS), key=lambda k: radials[k][0])
    for reach, stage in WEB:
        for o in range(RADIALS):
            ka, kb = order[o], order[(o + 1) % RADIALS]
            ends = []
            for k in (ka, kb):
                points = radials[k][1]
                n = next((n for n in range(len(points)) if math.dist(points[n], IMPACT) >= reach), None)
                if n is None or math.hypot(*points[n]) > FACE_R - 0.5:
                    break
                ends.append((k, n))
            if len(ends) < 2 or rng.random() > WEB_CHANCE:
                continue
            (k1, n1), (k2, n2) = ends
            a, b = radials[k1][1][n1], radials[k2][1][n2]
            mid = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
            out = math.dist(mid, IMPACT) or 1.0
            bow = rng.uniform(0.3, 1.2)
            mid = (mid[0] + (mid[0] - IMPACT[0]) / out * bow, mid[1] + (mid[1] - IMPACT[1]) / out * bow)
            strand = max(stage, point_stage(k1, n1), point_stage(k2, n2))
            for t in line_texels(a, mid) + line_texels(mid, b):
                put(t, strand)
    impact = texel(*IMPACT)
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):  # the crushed spot it starts from
        put((impact[0] + dx, impact[1] + dy), 1)
    face = {(i, j) for i, j, _, _ in face_texels()}
    # where each crack reaches the rim (turns, clockwise from 12): the bezel breaks there at the shatter
    rim = []
    for _, points in radials:
        x, y = next(p for p in points if math.hypot(*p) > FACE_R)
        rim.append((math.atan2(x, -y) / (2 * math.pi)) % 1.0)
    rim.sort()
    return {t: s for t, s in stages.items() if t in face}, impact, rim


def crack_frames(stages, impact):
    """A 40x40 picture per stage (everything cracked so far): dark lines, a white glint where it was struck."""
    frames = []
    for k in range(1, CRACK_STAGES + 1):
        img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        for (i, j), s in stages.items():
            if s <= k:
                img.putpixel((i, j), (*CRACK, round(CRACK_ALPHA * 255)))
        img.putpixel(impact, (*GLINT, round(GLINT_ALPHA * 255)))
        frames.append(img)
    return frames


def shard_map(stages):
    """{(column, row): piece} for every face texel: the regions the cracks cut the face into (4-connected), the small
    ones joined to a neighbour, each crack texel given to the piece most of its neighbours are in."""
    face = [(i, j) for i, j, _, _ in face_texels()]
    inside = set(face)
    piece = {}
    pieces = 0
    for t in face:
        if t in stages or t in piece:
            continue
        pieces += 1
        todo = [t]
        piece[t] = pieces
        while todo:
            i, j = todo.pop()
            for n in ((i + 1, j), (i - 1, j), (i, j + 1), (i, j - 1)):
                if n in inside and n not in stages and n not in piece:
                    piece[n] = pieces
                    todo.append(n)
    # crack texels to the piece most of their neighbours are in (again and again, for the ones deep in a crack)
    while len(piece) < len(face):
        given = {}
        for t in face:
            if t in piece:
                continue
            i, j = t
            near = [piece[n] for n in ((i + 1, j), (i - 1, j), (i, j + 1), (i, j - 1), (i + 1, j + 1), (i - 1, j - 1),
                                       (i + 1, j - 1), (i - 1, j + 1)) if n in piece]
            if near:
                given[t] = max(sorted(set(near)), key=near.count)
        piece.update(given)
    # small pieces into the neighbour they share the most edge with
    while True:
        size = {}
        for p in piece.values():
            size[p] = size.get(p, 0) + 1
        small = [p for p in sorted(size) if size[p] < MIN_SHARD]
        if not small:
            break
        p = small[0]
        edge = {}
        for (i, j), q in piece.items():
            if q != p:
                continue
            for n in ((i + 1, j), (i - 1, j), (i, j + 1), (i, j - 1)):
                if n in piece and piece[n] != p:
                    edge[piece[n]] = edge.get(piece[n], 0) + 1
        into = max(sorted(edge), key=edge.get)
        for t in [t for t, q in piece.items() if q == p]:
            piece[t] = into
    numbers = {p: n + 1 for n, p in enumerate(sorted(set(piece.values())))}
    return {t: numbers[p] for t, p in piece.items()}


def bezel_pieces(face_img, rim, first):
    """{(column, row): piece} for the gold bezel round the face, broken into arcs where the cracks reach the rim (the
    user's ask: the gold breaks apart with the face), cuts closer than MIN_ARC merged; numbered from `first`."""
    cuts = []
    for a in rim:
        if not cuts or a - cuts[-1] >= MIN_ARC:
            cuts.append(a)
    if len(cuts) > 1 and cuts[0] + 1.0 - cuts[-1] < MIN_ARC:
        cuts.pop()
    out = {}
    for j in range(SIZE):
        for i in range(SIZE):
            x, y = i + 0.5 - CENTRE, j + 0.5 - CENTRE
            if face_img.getpixel((i, j))[3] and math.hypot(x, y) > FACE_R:
                a = (math.atan2(x, -y) / (2 * math.pi)) % 1.0
                out[(i, j)] = first + sum(1 for c in cuts if c <= a) % len(cuts)
    return out


def shard_centres(pieces):
    sums = {}
    for (i, j), p in pieces.items():
        sx, sy, n = sums.get(p, (0.0, 0.0, 0))
        sums[p] = (sx + i + 0.5 - CENTRE, sy + j + 0.5 - CENTRE, n + 1)
    return {p: (sx / n, sy / n) for p, (sx, sy, n) in sums.items()}


def shard_offset(piece, centre, t):
    """Where a piece has got to `t` ticks after the shatter (whole GUI units): flung away from the impact and up, then
    falling (RacingClock.shardOffset)."""
    dx, dy = centre[0] - IMPACT[0], centre[1] - IMPACT[1]
    n = math.hypot(dx, dy)
    if n < 0.5:
        dx, dy, n = 0.0, -1.0, 1.0
    h = (piece * 0.6180339887 + 0.137) % 1.0
    v = FLING + FLING_MORE * h
    x = dx / n * v * t
    y = dy / n * v * t - LIFT * t + 0.5 * GRAVITY * t * t
    return math.floor(x + 0.5), math.floor(y + 0.5)


def shard_alpha(t):
    return max(0.0, min(1.0, 1.0 - (t - SHATTER_FADE_FROM) / (SHATTER_TICKS - SHATTER_FADE_FROM)))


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


def screen(face, time, speed, left, cracks=None):
    """The clock as it shows on the screen: ring, dial, hands, the glass's cracks (GUI units, 2 margin)."""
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
    if cracks is not None:
        img.alpha_composite(cracks, (c - SIZE // 2, c - SIZE // 2))
    return img


def face_colours(face, cracked, time, speed):
    """Each face texel's colour as drawn (dial, hands, cracks), straight alpha: {(column, row): (r, g, b, a)}."""
    hands = hands_layer(time, speed)
    out = {}
    for i, j, _, _ in face_texels():
        d = face.getpixel((i, j))
        colour = (d[0], d[1], d[2], d[3] / 255)
        if hands[j][i] is not None:
            colour = over(colour, hands[j][i][:3], hands[j][i][3])
        k = cracked.getpixel((i, j))
        colour = over(colour, k[:3], k[3] / 255)
        out[(i, j)] = colour
    return out


def shatter_screen(face, cracked, pieces, centres, time, t, background):
    """The clock `t` ticks after it shattered, its pieces flying apart (the face's with the hands and cracks on them,
    and the bezel's arcs), on `background` (the white flash it shatters over), 80x110 GUI units, the clock's centre at
    (40, 26)."""
    img = Image.new("RGBA", (80, 110), background)
    cx, cy = 40, 26
    colours = face_colours(face, cracked, time, 1.0)
    alpha = shard_alpha(t)
    for (i, j), p in sorted(pieces.items(), key=lambda kv: (kv[0][1], kv[0][0])):  # row by row, like RacingClock
        ox, oy = shard_offset(p, centres[p], t)
        if (i, j) in colours:
            r, g, b, a = colours[(i, j)]
        else:  # the bezel
            r, g, b, a8 = face.getpixel((i, j))
            a = a8 / 255
        put_over(img, cx - SIZE // 2 + i + ox, cy - SIZE // 2 + j + oy, (r, g, b), a * alpha)
    return img


def put_over(img, x, y, colour, alpha):
    if 0 <= x < img.width and 0 <= y < img.height and alpha > 0:
        u = img.getpixel((x, y))
        top = over((u[0], u[1], u[2], u[3] / 255), colour, alpha)
        img.putpixel((x, y), tuple(round(v) for v in top[:3]) + (round(top[3] * 255),))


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

    # the glass: a frame per stage, and the pieces it shatters into
    stages, impact, rim = crack_texels()
    frames = crack_frames(stages, impact)
    strip = Image.new("RGBA", (SIZE * CRACK_STAGES, SIZE), (0, 0, 0, 0))
    for k, frame in enumerate(frames):
        strip.paste(frame, (k * SIZE, 0))
    strip.save(os.path.join(OUT, "cracks.png"))
    print("wrote", os.path.relpath(os.path.join(OUT, "cracks.png"), ROOT))
    pieces = shard_map(stages)
    face_count = max(pieces.values())
    assert len(pieces) == len(face_texels()), "a face texel is in no piece"
    sizes = [list(pieces.values()).count(p) for p in range(1, face_count + 1)]
    assert min(sizes) >= MIN_SHARD, sizes
    bezel = bezel_pieces(face, rim, face_count + 1)
    pieces.update(bezel)
    arcs = [list(bezel.values()).count(p) for p in sorted(set(bezel.values()))]
    assert max(pieces.values()) < 256
    shards = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    for (i, j), p in pieces.items():
        shards.putpixel((i, j), (p, 0, 0, 255))
    shards.save(os.path.join(OUT, "shards.png"))
    print("wrote", os.path.relpath(os.path.join(OUT, "shards.png"), ROOT))
    counts = [sum(1 for s in stages.values() if s <= k) for k in range(1, CRACK_STAGES + 1)]
    assert all(a < b for a, b in zip(counts, counts[1:])), f"a stage adds no cracks: {counts}"
    print(f"cracks per stage {counts}; the face in {face_count} pieces of {min(sizes)}..{max(sizes)} texels, "
          f"the bezel in {len(arcs)} arcs of {min(arcs)}..{max(arcs)}")
    centres = shard_centres(pieces)

    cases = [
        ("6:00, normal", 0, 1, 1.0, 0),
        ("10:10, normal", 4166, 1, 0.9, 0),
        ("C: 600/tick", 9700, 601, 0.7, 0),
        ("C slowing: 60/tick", 13200, 60, 0.0, 0),
        ("V starting: 40/tick", 2500, 40, 0.85, 0),
        ("V: 2 crack stages", 15800, 1100, 0.5, 2),
        ("V: 4 crack stages", 19300, 1700, 0.28, 4),
        ("V near the end: all 6", 21300, 2300, 0.05, 6),
    ]
    scale = 6
    tiles = []
    for label, time, speed, left, cracked in cases:
        tile = Image.new("RGBA", ((RING_OUTER * 2 + 4) * scale, (RING_OUTER * 2 + 4) * scale + 22), (58, 92, 70, 255))
        clock = screen(face, time, speed, left, frames[cracked - 1] if cracked else None)
        tile.alpha_composite(clock.resize(((RING_OUTER * 2 + 4) * scale,) * 2, Image.NEAREST), (0, 22))
        ImageDraw.Draw(tile).text((6, 5), label, fill=(255, 255, 255, 255))
        tiles.append(tile)
    save_sheet(tiles, 4, "clock.png")

    # the shatter at the reset, over the white flash as it fades (UniverseResetClient: white 6 ticks, then 34 to go)
    tiles = []
    for t in (0, 2, 4, 7, 10, 14, 19, 26):
        flash = 1.0 if t <= 6 else max(0.0, 1 - (t - 6) / 34) ** 2
        background = mix((58, 92, 70), (255, 255, 255), flash) + (255,)
        img = shatter_screen(face, frames[-1], pieces, centres, 24000 + t, t, background)
        tile = Image.new("RGBA", (80 * 4, 110 * 4 + 22), (30, 29, 38, 255))
        tile.alpha_composite(img.resize((80 * 4, 110 * 4), Image.NEAREST), (0, 22))
        ImageDraw.Draw(tile).text((6, 5), f"shatter t={t}", fill=(255, 255, 255, 255))
        tiles.append(tile)
    save_sheet(tiles, 8, "shatter.png")


def save_sheet(tiles, columns, name):
    w, h = tiles[0].size
    sheet = Image.new("RGBA", (w * columns, h * math.ceil(len(tiles) / columns)), (30, 29, 38, 255))
    for n, tile in enumerate(tiles):
        sheet.alpha_composite(tile, ((n % columns) * w, (n // columns) * h))
    sheet.save(os.path.join(PREVIEW, name))
    print("wrote", os.path.relpath(os.path.join(PREVIEW, name), ROOT))


if __name__ == "__main__":
    main()
