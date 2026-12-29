"""The sounds that play all through Made in Heaven's Accelerated World (C, 10 s) and Universe Reset (V, 12 s), made to
loop without a seam, and a preview of all of C and all of V as their user would hear them.

  C  clip #22 of the candidates page, quieter (the user's ask: "if we make 22 quieter it can work during c")
  V  clip #24, from its start, without its last part (the user's ask: "remove the last part that doesn't match the
     start ... the last 20% ish"). It turns darker as it goes, so it brightens again each time round: one swoosh.
     It goes round once a day of the racing sky (the user's ask: "1 day is one swoosh"): once from V's start to the
     first sunrise, then from each sunrise to the next, each time sped up or slowed down (the game's pitch, 0.5 to 2)
     to last the day, and cut off at the next sunrise when it can't go fast enough.

Each loop is the steady part of its clip: after it swells up, before it changes or fades. The end of that part is
the spot (in the range the clip allows) whose sound is most like the loop's start, by its spectrum and level; then the
sound just past the end fades into the loop's start (a crossfade), so playing it again and again it runs straight on.

The previews (for the candidates page; nothing goes in the game yet) put the user's other picks round them:
  all of C  #6 as it starts (cut to 2.5 s like every effect), the loop under the 10 s, #2 as it ends
  all of V  #5 as it starts (cut to 2.5 s), the loop once a day under the 12 s (V started at noon, at the default
            settings), the clock's cracks (the game's own, at the 6 stages), #53 (the reset) with the clock
            shattering (#44, the game's own) at the end

In the game (client/AbilityLoopSounds) C's loop plays round and round under the racing clock; V's goes round once a
day the way the previews do it, timed by each player's own sky.

Run from the repo root:  python tools/sounds/make_loop_sounds.py
Writes previews/sounds/candidates/made/loop_<c|v>.ogg (one time round) and all_<c|v>.ogg, and the loops into the game
as made_in_heaven.world_loop1 and reset_loop1 (merging their sounds.json entries, keeping every other).
"""
from pathlib import Path

import numpy as np
import soundfile as sf

import import_user_sounds as imp

SR = imp.SR
SFX = imp.INBOX / imp.SFX
OUT = imp.PREVIEW_DIR / "candidates" / "made"
GAME = imp.ASSETS / "sounds" / "made_in_heaven"
MATCH = 0.2        # seconds compared at the start and at each possible end
FADE_IN = 0.5      # seconds the loop fades in over as the ability starts (the start effect covers it)
FADE_OUT = 0.3     # and out over as it ends

# (clip, where it is in the SFX file, where the loop starts (seconds into the clip), the range its end is looked for
# in, the crossfade (seconds), its loudness). #24's end is kept before its last part (louder from 2 s), as the user
# asked, with a longer crossfade for the change from its dark end to its bright start.
LOOPS = {
    "c": ("#22", (76.64, 79.68), 0.85, (2.0, 2.5), 0.15, imp.EFFECT_LUFS - 8.0),
    "v": ("#24", (81.35, 84.17), 0.2, (1.8, 1.95), 0.3, imp.EFFECT_LUFS - 4.0),
}
DAY = 24000           # day ticks
V_TICKS = 240         # universeResetDurationTicks
V_TOP_SPEED = 2400    # universeResetTimeSpeed: day ticks a tick by the end, rising from 1 (UniverseReset)
V_STARTS_AT = 6000    # the time of day V starts at in the preview: noon
PITCHES = (0.5, 2.0)  # how far the game can slow down or speed up a sound
CUT_FADE = 0.03       # seconds a time round fades out over when the next sunrise cuts it off
GAME_NAMES = {"c": ("made_in_heaven.world_loop", "world_loop1"), "v": ("made_in_heaven.reset_loop", "reset_loop1")}
CRACK_AT = [0.30, 0.45, 0.58, 0.70, 0.81, 0.91]  # RacingClockPayload.CRACK_AT


def bands(x):
    """Level in dB in third-octave bands from 80 Hz to 16 kHz."""
    spectrum = np.abs(np.fft.rfft(x * np.hanning(len(x)))) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    edges = 80 * 2 ** (np.arange(0, 22) / 3)
    return np.array([10 * np.log10(spectrum[(f >= a) & (f < b)].sum() + 1e-12) for a, b in zip(edges, edges[1:])])


def find_end(clip, start, lo, hi):
    """The end (seconds into the clip) whose next MATCH seconds sound most like the loop's start."""
    n = int(MATCH * SR)
    want = bands(clip[int(start * SR):int(start * SR) + n])
    best, best_at = None, None
    for at in np.arange(lo, hi, 0.005):
        s = int(at * SR)
        if s + n > len(clip):
            break
        diff = bands(clip[s:s + n]) - want
        score = np.mean(np.abs(diff - diff.mean())) + 0.5 * abs(diff.mean())  # shape, then level
        if best is None or score < best:
            best, best_at = score, at
    return best_at, best


def make_loop(key):
    """(the loop, where it starts and ends in its clip, how well the ends matched)."""
    name, (a, b), start, (lo, hi), crossfade, lufs = LOOPS[key]
    clip = imp.load_mono(SFX)[int(a * SR):int(b * SR)]
    end, score = find_end(clip, start, lo, hi)
    s, e, c = int(start * SR), int(end * SR), int(crossfade * SR)
    loop = clip[s:e].copy()
    after = clip[e:e + c]
    ramp = np.linspace(0, 1, c)
    rho = np.dot(loop[:c], after) / (np.linalg.norm(loop[:c]) * np.linalg.norm(after) + 1e-12)
    fade_in = np.sin(0.5 * np.pi * ramp)
    fade_out = np.cos(0.5 * np.pi * ramp)
    # keeps the power steady however alike the two are: a^2 + b^2 + 2ab*rho = 1
    norm = np.sqrt(fade_in ** 2 + fade_out ** 2 + 2 * fade_in * fade_out * rho)
    loop[:c] = (loop[:c] * fade_in + after * fade_out) / norm
    loop = loop * 10 ** ((lufs - imp.loudness(np.tile(loop, 3))) / 20)
    return np.clip(loop, -imp.PEAK_CEILING, imp.PEAK_CEILING), (start, end), score


def seam_jump(loop):
    """How much the level changes (dB, over 20 ms) where the loop goes round, against its usual change."""
    f = int(0.02 * SR)
    twice = np.tile(loop, 2)
    n = len(twice) // f
    db = 20 * np.log10(np.sqrt(np.mean(twice[:n * f].reshape(n, f) ** 2, axis=1)) + 1e-12)
    steps = np.abs(np.diff(db))
    at = len(loop) // f
    return steps[at - 1:at + 1].max(), np.median(steps)


def effect(start, end):
    """An effect as the game's import makes it: cut out, trimmed, at most 2.5 s, at the effects' loudness."""
    return imp.process(SFX, imp.EFFECT_LUFS, None, imp.EFFECT_MAX, imp.section(start, end))[1]


def game_sound(name):
    x, _ = sf.read(GAME / f"{name}.ogg")
    return x


def under(loop, seconds):
    """The loop played round and round for `seconds`, fading in and out."""
    n = int(seconds * SR)
    x = np.tile(loop, n // len(loop) + 1)[:n]
    i, o = int(FADE_IN * SR), int(FADE_OUT * SR)
    x[:i] *= np.linspace(0, 1, i)
    x[-o:] *= np.linspace(1, 0, o)
    return x


def sunrises(start=V_STARTS_AT, ticks=V_TICKS, top=V_TOP_SPEED):
    """Seconds into V of each sunrise the racing sky passes before the reset, as UniverseReset speeds it up."""
    time, out = start, []
    for n in range(ticks):
        speed = round(1 + (top - 1) * min(1.0, (n + 1) / ticks))
        before, time = time, time + speed
        if time // DAY > before // DAY:
            out.append((n + (time // DAY * DAY - before) / speed) / 20)
    return out


def sped(x, pitch):
    """x played `pitch` times as fast (and as high), like the game's pitch."""
    return np.interp(np.arange(0, len(x) - 1, pitch), np.arange(len(x)), x)


def once_a_day(loop, seconds=V_TICKS / 20):
    """The loop once from V's start to the first sunrise, then from each sunrise to the next: [(start, pitch)]
    printed, and the sound."""
    length = len(loop) / SR
    starts = [0.0] + sunrises()
    ends = starts[1:] + [seconds]
    out = np.zeros(int(seconds * SR))
    rounds = []
    for start, end in zip(starts, ends):
        pitch = float(np.clip(length / (end - start), *PITCHES))
        x = sped(loop, pitch)
        room = int((end - start + CUT_FADE) * SR)
        if len(x) > room:
            x = x[:room].copy()
            n = int(CUT_FADE * SR)
            x[-n:] *= np.linspace(1, 0, n)
        s = int(start * SR)
        out[s:s + len(x)] += x[:len(out) - s]
        rounds.append((start, pitch))
    i, o = int(FADE_IN * SR), int(FADE_OUT * SR)
    out[:i] *= np.linspace(0, 1, i)
    out[-o:] *= np.linspace(1, 0, o)
    return rounds, out


def mix(seconds, *parts):
    out = np.zeros(int(seconds * SR))
    for at, x in parts:
        s = int(at * SR)
        out[s:s + len(x)] += x[:len(out) - s]
    return np.clip(imp.limit(out)[0], -imp.PEAK_CEILING, imp.PEAK_CEILING)


def write(path, x):
    sf.write(path, x.astype(np.float32), SR, format="OGG", subtype="VORBIS", compression_level=imp.VORBIS_COMPRESSION)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    loops = {}
    for key, (name, *_) in LOOPS.items():
        loop, (start, end), score = make_loop(key)
        jump, usual = seam_jump(loop)
        loops[key] = loop
        write(OUT / f"loop_{key}.ogg", loop)
        print(f"{key.upper()} loop: {name} from {start:.2f}s to {end:.2f}s into it ({len(loop) / SR:.2f}s), "
              f"ends matched within {score:.1f} dB; the seam moves {jump:.1f} dB (usually {usual:.1f})")
    write(OUT / "all_c.ogg", mix(12.6, (0.0, under(loops["c"], 10.0)), (0.0, effect(27.69, 31.86)),
                                 (10.0, effect(5.43, 8.03))))
    cracks = [(12.0 * at, game_sound(f"clock_crack{1 + i % 2}")) for i, at in enumerate(CRACK_AT)]
    rounds, daily = once_a_day(loops["v"])
    print("V's rounds (start s, pitch):", ", ".join(f"{a:.2f} x{p:.2f}" for a, p in rounds))
    write(OUT / "all_v.ogg", mix(15.0, (0.0, daily), (0.0, effect(18.47, 27.75)), *cracks,
                                 (12.0, effect(150.14, 152.87)), (12.0, game_sound("clock_shatter1"))))
    print("wrote", Path(OUT).relative_to(imp.ROOT))
    for key, (group, name) in GAME_NAMES.items():
        write(GAME / f"{name}.ogg", loops[key])
        imp.merge_sounds_json([imp.Import(group, "made_in_heaven", LOOPS[key][-1], [(None, name)])])
    print("wrote", ", ".join(name for _, name in GAME_NAMES.values()), "into the game")


if __name__ == "__main__":
    main()
