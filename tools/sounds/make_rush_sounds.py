"""Accelerated Rush (Z): the user's two versions, each three swishes cut from their sound effects file and played one
per dash, in turn (1, 2, 3, 1, 2, 3, 1, 2, 3), so the 9 dashes of a rush play each swish three times:

  a  clip #29 of the candidates page, cut into the three swishes it is (at its two dips)
  b  the end of clip #54, then #55, then #56

For the candidates page it builds each whole rush as the game would play it (a dash every DASH_EVERY seconds, as
AcceleratedRush does by default: acceleratedRushDashTicks 2) and each swish alone. The swishes are cut and levelled
by the import script's own steps (import_user_sounds.process with section()), so they are what the game would get;
each swish is set a little quieter than the effects' level so that the whole rush, with up to five of them sounding
at once, comes out at it (SWISH_LUFS, printed).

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
DASH_EVERY = 0.1  # seconds: AcceleratedRush, acceleratedRushDashTicks (2 ticks)

# (title, [(start, end) seconds in the SFX file of each swish])
VERSIONS = {
    # #29 (94.87-96.82 s) is three overlapping swishes: its 150-3000 Hz band peaks at 95.33, 95.89 and 96.31 s and
    # dips between them at 95.61 and 96.02 s
    "a": ("#29, cut into its three swishes", [(94.87, 95.63), (95.59, 96.04), (96.00, 96.82)]),
    # #54's last part starts with the hit at 153.93 s
    "b": ("the end of #54, then #55, then #56", [(153.89, 154.56), (155.54, 155.99), (156.27, 156.86)]),
}


def swishes(spans, lufs=imp.EFFECT_LUFS):
    return [imp.process(SFX, lufs, None, imp.EFFECT_MAX, imp.section(a, b, fade_out=0.08))[1] for a, b in spans]


def rush(takes):
    """The whole rush: swish i % 3 at dash i."""
    starts = [int(i * DASH_EVERY * imp.SR) for i in range(DASHES)]
    out = np.zeros(max(s + len(takes[i % len(takes)]) for i, s in enumerate(starts)))
    for i, s in enumerate(starts):
        take = takes[i % len(takes)]
        out[s:s + len(take)] += take
    return out


def build(key):
    """(the swishes at the level that makes the rush come out at the effects' level, the rush, that level)."""
    _, spans = VERSIONS[key]
    loud = rush(swishes(spans))
    lufs = imp.EFFECT_LUFS - (imp.loudness(loud) - imp.EFFECT_LUFS)
    takes = swishes(spans, lufs)
    whole, _ = imp.limit(rush(takes))
    return takes, np.clip(whole, -imp.PEAK_CEILING, imp.PEAK_CEILING), lufs


def write(path, x):
    sf.write(path, x.astype(np.float32), imp.SR, format="OGG", subtype="VORBIS",
             compression_level=imp.VORBIS_COMPRESSION)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for key, (title, _) in VERSIONS.items():
        takes, whole, lufs = build(key)
        write(OUT / f"rush_{key}.ogg", whole)
        for i, take in enumerate(takes, 1):
            write(OUT / f"rush_{key}{i}.ogg", take)
        print(f"{key}: {title}: swishes {', '.join(f'{len(t) / imp.SR:.2f}s' for t in takes)} at {lufs:.1f} LUFS each; "
              f"the rush {len(whole) / imp.SR:.2f}s at {imp.loudness(whole):.1f} LUFS")
    print("wrote", Path(OUT).relative_to(imp.ROOT))


if __name__ == "__main__":
    main()
