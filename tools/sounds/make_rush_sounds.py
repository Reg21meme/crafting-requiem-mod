"""Accelerated Rush (Z): one short swish per dash, so all 9 can be heard (the user's ask: "9 sounds u can hear that are
fast and short"; their pick is version B, the end of clip #54, then #55, then #56 of the candidates page).

Each of the three swishes is cut from its start in the user's sound effects file, TAKE seconds long (a dash comes
every 0.1 s, so it only just runs into the next one), shaped to swell and die away, and the three take turns:
dash 1 plays swish 1, dash 2 swish 2, dash 3 swish 3, dash 4 swish 1 again, ... In the game each dash will play its
own (AcceleratedRush), so the sound keeps time with the dashes whatever their count and spacing.

Two ways to hear it, for the user to pick:
  plain   every swish at its own pitch
  rising  each dash a little higher than the last (RISE semitones over the whole rush): the rush speeding up

Run from the repo root:  python tools/sounds/make_rush_sounds.py
Writes previews/sounds/candidates/made/rush_<way>.ogg (the whole rush as the game would play it) and
rush_swish<1..3>.ogg (each swish on its own).
"""
from fractions import Fraction
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

import import_user_sounds as imp

SFX = imp.INBOX / "made_in_heaven" / "Made In Heaven Moments SFX Only.mp3"
OUT = imp.PREVIEW_DIR / "candidates" / "made"
DASHES = 9
DASH_EVERY = 0.1   # seconds: AcceleratedRush, acceleratedRushDashTicks (2 ticks)
TAKE = 0.11        # seconds each swish lasts
RISE_TIME = 0.035  # seconds it swells over; then it dies away over the rest of TAKE
RISE = 4.0        # semitones the rising way climbs from the first dash to the last

# (where each swish starts in the SFX file: its onset, found by its level, just before it)
SWISHES = [
    ("the end of #54", 153.87),
    ("#55", 155.595),
    ("#56", 156.295),
]
WAYS = {
    "plain": "Every swish at its own pitch.",
    "rising": f"Each dash a little higher than the last ({RISE:g} semitones over the rush): it speeds up.",
}


def swell(n_rise, n_fall):
    """A swish's shape: up over n_rise samples, then down over n_fall (half-cosines)."""
    up = 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, n_rise))
    down = 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n_fall))
    return np.concatenate([up, down])


def swishes():
    """The three swishes, each shaped to swell and die away within its dash (the sounds in the file are steady over a
    tenth of a second: cut straight, nine of them ran into one hiss), at the same level (their average power)."""
    out = []
    for _, at in SWISHES:
        n_rise, n_fall = int(RISE_TIME * imp.SR), int((TAKE - RISE_TIME) * imp.SR)
        x = imp.load_mono(SFX)[int(at * imp.SR):int(at * imp.SR) + n_rise + n_fall].copy()
        x *= swell(n_rise, n_fall)
        out.append(x / np.sqrt(np.mean(x ** 2)))
    return out


def pitched(x, semitones):
    """Higher and shorter, as the game's pitch does it."""
    if abs(semitones) < 1e-6:
        return x
    ratio = Fraction(2 ** (-semitones / 12)).limit_denominator(200)
    return resample_poly(x, ratio.numerator, ratio.denominator)


def pitch_of(dash, way, dashes=DASHES):
    """Semitones dash `dash` (from 0) is raised by."""
    return RISE * dash / max(dashes - 1, 1) if way == "rising" else 0.0


def rush(takes, way, dashes=DASHES):
    """The whole rush: swish (dash % 3) at each dash."""
    step = int(DASH_EVERY * imp.SR)
    out = np.zeros((dashes - 1) * step + len(takes[0]) + 1)
    for i in range(dashes):
        take = pitched(takes[i % len(takes)], pitch_of(i, way, dashes))
        out[i * step:i * step + len(take)] += take
    return out


def levelled(takes):
    """One gain for every swish, so the plain rush is at the effects' loudness, peaks limited."""
    gain = 10 ** ((imp.EFFECT_LUFS - imp.loudness(rush(takes, "plain"))) / 20)
    return [np.clip(imp.limit(t * gain)[0], -imp.PEAK_CEILING, imp.PEAK_CEILING) for t in takes]


def write(path, x):
    sf.write(path, x.astype(np.float32), imp.SR, format="OGG", subtype="VORBIS",
             compression_level=imp.VORBIS_COMPRESSION)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("rush_*.ogg"):
        old.unlink()
    takes = levelled(swishes())
    for i, take in enumerate(takes, 1):
        write(OUT / f"rush_swish{i}.ogg", take)
    for way in WAYS:
        whole = rush(takes, way)
        write(OUT / f"rush_{way}.ogg", whole)
        print(f"{way}: {len(whole) / imp.SR:.2f}s at {imp.loudness(whole):.1f} LUFS")
    print("wrote", Path(OUT).relative_to(imp.ROOT))


if __name__ == "__main__":
    main()
