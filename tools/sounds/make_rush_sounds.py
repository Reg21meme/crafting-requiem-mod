"""Accelerated Rush (Z): the user's two versions, each three swishes cut from their sound effects file, played back to
back with their ends cut off (the user's ask: overlapping one per dash they ran into each other and all sounded the
same), the third straight into the first again. Each swish lasts three dashes (SWISH_DASHES), so the sound keeps time
with the dashes the rush is seen making: at the default 9 dashes, one every 0.1 s (AcceleratedRush,
acceleratedRushDashTicks 2), the three swishes play once, over dashes 1-3, 4-6 and 7-9.

  a  clip #29 of the candidates page: its three swishes (peaks at 95.33, 95.89 and 96.31 s in the SFX file)
  b  the end of clip #54 (from its hit at 153.93 s), then #55, then #56

Each swish is the stretch of SWISH_DASHES dashes around its loudest part, cut straight out of the file (a short
crossfade at each end) and set to the effects' level. For the candidates page it also builds the whole rush as the game
would play it.

Run from the repo root:  python tools/sounds/make_rush_sounds.py
Writes previews/sounds/candidates/made/rush_<version>.ogg and rush_<version><1..3>.ogg.
"""
from pathlib import Path

import numpy as np
import soundfile as sf

import import_user_sounds as imp

SFX = imp.INBOX / "made_in_heaven" / "Made In Heaven Moments SFX Only.mp3"
OUT = imp.PREVIEW_DIR / "candidates" / "made"
DASHES = 9
DASH_EVERY = 0.1   # seconds: AcceleratedRush, acceleratedRushDashTicks (2 ticks)
SWISH_DASHES = 3   # each swish lasts this many dashes
SWISH = SWISH_DASHES * DASH_EVERY
EDGE = 0.012       # seconds of crossfade where one swish runs into the next

# (title, [(start, end) seconds in the SFX file of each swish: SWISH long, round its loudest part])
VERSIONS = {
    "a": ("#29's three swishes, back to back", [(95.18, 95.18 + SWISH), (95.73, 95.73 + SWISH), (96.15, 96.15 + SWISH)]),
    "b": ("the end of #54, then #55, then #56, back to back",
          [(153.90, 153.90 + SWISH), (155.57, 155.57 + SWISH), (156.29, 156.29 + SWISH)]),
}


def swishes(spans):
    """Each swish exactly SWISH long (plus the crossfade), at the effects' level."""
    out = []
    for a, b in spans:
        x = imp.load_mono(SFX)[int(a * imp.SR):int((b + EDGE) * imp.SR)].copy()
        n = int(EDGE * imp.SR)
        x[:n] *= np.linspace(0, 1, n)
        x[-n:] *= np.linspace(1, 0, n)
        x = x * 10 ** ((imp.EFFECT_LUFS - imp.loudness(x)) / 20)
        x, _ = imp.limit(x)
        out.append(np.clip(x, -imp.PEAK_CEILING, imp.PEAK_CEILING))
    return out


def rush(takes, dashes=DASHES):
    """The whole rush: swish (i // SWISH_DASHES) % 3 from dash i, for every SWISH_DASHES dashes, the last one cut at
    the end of the last dash with a short fade."""
    step = int(SWISH * imp.SR)
    count = -(-dashes // SWISH_DASHES)
    out = np.zeros(count * step + int(EDGE * imp.SR))
    for i in range(count):
        take = takes[i % len(takes)]
        out[i * step:i * step + len(take)] += take
    out = out[:int(dashes * DASH_EVERY * imp.SR)]
    n = int(0.03 * imp.SR)
    out[-n:] *= np.linspace(1, 0, n)
    return out


def build(key):
    """(the swishes, the rush)."""
    _, spans = VERSIONS[key]
    takes = swishes(spans)
    return takes, rush(takes)


def write(path, x):
    sf.write(path, x.astype(np.float32), imp.SR, format="OGG", subtype="VORBIS",
             compression_level=imp.VORBIS_COMPRESSION)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for key, (title, _) in VERSIONS.items():
        takes, whole = build(key)
        write(OUT / f"rush_{key}.ogg", whole)
        for i, take in enumerate(takes, 1):
            write(OUT / f"rush_{key}{i}.ogg", take)
        print(f"{key}: {title}: swishes {', '.join(f'{len(t) / imp.SR:.2f}s' for t in takes)}; "
              f"the rush {len(whole) / imp.SR:.2f}s at {imp.loudness(whole):.1f} LUFS")
    print("wrote", Path(OUT).relative_to(imp.ROOT))


if __name__ == "__main__":
    main()
