"""Makes candidates for a basic attack that misses (the user's ask: "a small quiet whoosh sound for misses"): Made in
Heaven's Rapid Strikes only make a sound when a strike lands, so a swing at the air was silent.

Small and quiet: under a fifth of a second, MISS_DB under the strikes' hits (a strike can come every 0.2 s with the
button held, so they mustn't stand out). Each is noise shaped into a whoosh: a band of it that swells and dies away,
moving in pitch as it goes, except D, cut from the rush's own swish (#56) so it sounds like the rest of the Stand.

  a  soft     a low, soft breath of air
  b  airy     higher and thinner, shorter
  c  swipe    sweeping up as it goes, like a fist cutting the air
  d  stand's  #56 (the rush's third swish), lower and softer

The user picked A: it goes into the game as made_in_heaven.strike_miss1 (PICKED).

Run from the repo root:  python tools/sounds/make_miss_sounds.py
Writes previews/sounds/candidates/made/miss_<option>.ogg and the picked one into the game (merging its sounds.json
entry, keeping every other).
"""
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import istft, stft

import import_user_sounds as imp
import make_rush_sounds as rush

SR = imp.SR
OUT = imp.PREVIEW_DIR / "candidates" / "made"
MISS_DB = 10.0
MISS_LUFS = imp.EFFECT_LUFS - MISS_DB
FFT = 512
GROUP = "made_in_heaven.strike_miss"
PICKED = [("a", "strike_miss1")]  # the user's pick: (option, take's name in the game)

# (key, name, what)
OPTIONS_INFO = [
    ("a", "soft", "A low, soft breath of air."),
    ("b", "airy", "Higher and thinner, shorter."),
    ("c", "swipe", "Sweeping up as it goes, like a fist cutting the air."),
    ("d", "Stand's", "#56, the rush's third swish, lower and softer: it sounds like the rest of the Stand."),
]


def whoosh(seed, length, rise, start_hz, peak_hz, end_hz, width):
    """Noise in a band `width` octaves wide (at its -6 dB points), swelling over `rise` seconds and dying away by
    `length`, its middle gliding from start_hz to peak_hz at the top of the swell, then on to end_hz."""
    rng = np.random.default_rng(seed)
    n = int(length * SR)
    noise = rng.normal(size=n + FFT)
    f, t, z = stft(noise, SR, nperseg=FFT, noverlap=FFT * 3 // 4)
    t = t - FFT / 2 / SR
    shape = np.where(t < rise, 0.5 - 0.5 * np.cos(np.pi * np.clip(t / rise, 0, 1)),
                     0.5 + 0.5 * np.cos(np.pi * np.clip((t - rise) / (length - rise), 0, 1)))
    up = np.clip(t / rise, 0, 1)
    down = np.clip((t - rise) / (length - rise), 0, 1)
    middle = np.where(t < rise, start_hz * (peak_hz / start_hz) ** up, peak_hz * (end_hz / peak_hz) ** down)
    octaves = np.log2(np.maximum(f[:, None], 1.0) / middle[None, :])
    band = np.exp(-0.5 * (octaves / (width / 2.355)) ** 2)
    _, y = istft(z * band * shape[None, :], SR, nperseg=FFT, noverlap=FFT * 3 // 4)
    return y[:n]


def sounds():
    """option key -> its whoosh, before levelling."""
    stand = rush.pitched(rush.swishes()[2], -3.0)
    return {
        "a": whoosh(1, 0.17, 0.06, 500, 900, 600, 1.6),
        "b": whoosh(2, 0.12, 0.04, 2200, 3800, 3000, 1.2),
        "c": whoosh(3, 0.15, 0.08, 600, 2600, 1800, 1.3),
        "d": stand,
    }


def level(x):
    x = x - x.mean()
    x = x * 10 ** ((MISS_LUFS - imp.loudness(x)) / 20)
    return np.clip(imp.limit(x)[0], -imp.PEAK_CEILING, imp.PEAK_CEILING)


def candidates():
    """[(file stem, title, what it is, samples)] for the candidates page."""
    made = sounds()
    return [(f"miss_{key}", f"{key.upper()}: {name}", what, level(made[key])) for key, name, what in OPTIONS_INFO]


def write(path, x):
    sf.write(path, x.astype(np.float32), SR, format="OGG", subtype="VORBIS", compression_level=imp.VORBIS_COMPRESSION)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    made = candidates()
    for stem, title, _, x in made:
        write(OUT / f"{stem}.ogg", x)
        print(f"{title:12} {len(x) / SR:.2f}s  {imp.loudness(x):6.1f} LUFS  peak {20 * np.log10(np.abs(x).max()):5.1f} dBFS")
    print("wrote", Path(OUT).relative_to(imp.ROOT))
    by_key = {stem.removeprefix("miss_"): x for stem, _, _, x in made}
    for key, name in PICKED:
        write(imp.ASSETS / "sounds" / "made_in_heaven" / f"{name}.ogg", by_key[key])
    imp.merge_sounds_json([imp.Import(GROUP, "made_in_heaven", MISS_LUFS, [(None, name) for _, name in PICKED])])
    print("wrote", ", ".join(name for _, name in PICKED), "into the game")


if __name__ == "__main__":
    main()
