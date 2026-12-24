"""Makes candidates for the racing clock's glass cracking (Universe Reset, V: the clock on its user's screen cracks a
bit more at each of 6 stages as the race speeds up). The user asked for these to be made, not picked from their file,
and to sound like clip #44 of the candidates page, the clock shattering at the reset: so every option is made from
#44 itself, its hit (at 129.645 s in the SFX file) and the bright noise it trails off into, shortened, re-pitched and
re-shaped into cracks.

  a  hit        #44's hit, cut short
  b  small      the hit higher and shorter: a smaller crack, for the first stages
  c  spreading  the hit, then a run of ticks out of its tail: the crack running across the glass
  d  forming    two little ticks, then the hit: the glass giving way
  e  deep       the hit lower and longer: a bigger crack, for the last stages
  f  double     two cracks in quick succession, the second a little higher

The user picked C and D: they go into the game as made_in_heaven.clock_crack1 and 2 (PICKED), alternating stage by
stage (UniverseReset plays one to the user as each stage of cracks shows).

Run from the repo root:  python tools/sounds/make_crack_sounds.py
Writes previews/sounds/candidates/made/crack_<option>.ogg (at the effects' loudness, like the game's),
previews/sounds/crack_sounds.png (each one's waveform and spectrogram, with #44's hit for comparison) and the picked
ones into assets/craftingrequiem/sounds/made_in_heaven/ (merging their sounds.json entries, keeping every other).
"""
from fractions import Fraction

import numpy as np
import soundfile as sf
from scipy.signal import butter, resample_poly, sosfilt

import import_user_sounds as imp

SR = imp.SR
SFX = imp.INBOX / "made_in_heaven" / "Made In Heaven Moments SFX Only.mp3"
OUT = imp.PREVIEW_DIR / "candidates" / "made"
GROUP = "made_in_heaven.clock_crack"
PICKED = [("c", "clock_crack1"), ("d", "clock_crack2")]  # the user's picks: (option, take's name in the game)
HIT = 129.640      # seconds in the SFX file: just before #44's hit
TAIL = (129.72, 130.60)  # the bright noise it trails off into
CRACK_LUFS = imp.EFFECT_LUFS
MAX_LIMITING = 3.0  # dB: a crack is all peak; past this it stays a little quieter rather than lose its snap


def source():
    return imp.load_mono(SFX)


def pitched(x, semitones):
    """Higher (shorter) or lower (longer), like a smaller or bigger piece of glass."""
    ratio = Fraction(2 ** (-semitones / 12)).limit_denominator(64)
    return resample_poly(x, ratio.numerator, ratio.denominator)


def shaped(x, length, tau, fade_in=0.002):
    """The first `length` seconds, dying away with time constant `tau`."""
    x = x[:int(length * SR)].copy()
    t = np.arange(len(x)) / SR
    n = int(fade_in * SR)
    x[:n] *= np.linspace(0, 1, n)
    return x * np.exp(-t / tau) * np.minimum(1.0, (length - t) / 0.02)


def hit(semitones=0.0, length=0.3, tau=0.08):
    raw = source()[int(HIT * SR):int((HIT + 2 * length + 0.1) * SR)]
    return shaped(pitched(raw, semitones), length, tau)


def ticks(rng, count, start, span, amp, semitones=3.0):
    """Short grains of #44's tail, high-passed and dying fast: ticks with its sound."""
    tail = source()[int(TAIL[0] * SR):int(TAIL[1] * SR)]
    sos = butter(2, 2500, btype="highpass", fs=SR, output="sos")
    out = np.zeros(int((start + span + 0.06) * SR))
    for i, at in enumerate(start + span * np.sort(rng.beta(1.5, 2.2, count))):
        grain_at = rng.integers(0, len(tail) - int(0.05 * SR))
        grain = shaped(pitched(sosfilt(sos, tail[grain_at:grain_at + int(0.05 * SR)]), semitones),
                       0.03, rng.uniform(0.004, 0.009), 0.0005)
        grain *= amp * rng.uniform(0.4, 1.0) * (1 - 0.5 * i / count) / (np.abs(grain).max() + 1e-9)
        s = int(at * SR)
        out[s:s + len(grain)] += grain[:len(out) - s]
    return out


def place(*parts):
    """[(seconds, sound)] added together."""
    out = np.zeros(max(int(at * SR) + len(x) for at, x in parts))
    for at, x in parts:
        out[int(at * SR):int(at * SR) + len(x)] += x
    return out


def peak(x):
    return np.abs(x).max() + 1e-9


# (key, name, what) of every option
OPTIONS_INFO = [
    ("a", "hit", "#44's hit, cut short."),
    ("b", "small", "The hit higher and shorter: a smaller crack, for the first stages."),
    ("c", "spreading", "The hit, then a run of ticks out of its tail: the crack running across the glass."),
    ("d", "forming", "Two little ticks, then the hit: the glass giving way."),
    ("e", "deep", "The hit lower and longer: a bigger crack, for the last stages."),
    ("f", "double", "Two cracks in quick succession, the second a little higher."),
]


def sounds():
    """option key -> its crack, before levelling."""
    rng = np.random.default_rng(44)
    return {
        "a": hit(0.0, 0.3, 0.08),
        "b": hit(5.0, 0.22, 0.05),
        "c": place((0.0, hit(0.0, 0.18, 0.05)), (0.03, ticks(rng, 9, 0.0, 0.24, 0.45 * peak(hit(0.0, 0.18, 0.05))))),
        "d": place((0.0, ticks(rng, 2, 0.0, 0.07, 0.35 * peak(hit()))), (0.1, hit(0.0, 0.28, 0.07))),
        "e": hit(-3.0, 0.45, 0.14),
        "f": place((0.0, hit(0.0, 0.12, 0.04)), (0.07, 0.8 * hit(2.0, 0.26, 0.07))),
    }


def level(x):
    """At the effects' loudness, with at most MAX_LIMITING dB of peak limiting."""
    x = x - x.mean()
    x = x * (imp.PEAK_CEILING / peak(x))
    target = min(CRACK_LUFS, imp.loudness(x) + MAX_LIMITING)
    x, _ = imp.limit(x * 10 ** ((target - imp.loudness(x)) / 20))
    return np.clip(x, -imp.PEAK_CEILING, imp.PEAK_CEILING)


def candidates():
    """[(file stem, title, what it is, samples)] for the candidates page."""
    made = sounds()
    return [(f"crack_{key}", f"{key.upper()}: {name}", what, level(made[key])) for key, name, what in OPTIONS_INFO]


def write_preview(made):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from scipy.signal import spectrogram

    shown = [("#44's hit (in the file)", source()[int(HIT * SR):int((HIT + 0.5) * SR)])] + [(t, x) for _, t, _, x in made]
    fig, axes = plt.subplots(2, len(shown), figsize=(2.6 * len(shown), 4.5))
    for i, (title, x) in enumerate(shown):
        axes[0][i].plot(np.arange(len(x)) / SR, x / peak(x), lw=0.5, color="#8fe3cf")
        axes[0][i].set_title(title, fontsize=8)
        axes[0][i].set_xlim(0, 0.5)
        f, tt, s = spectrogram(x, SR, nperseg=256, noverlap=224)
        axes[1][i].pcolormesh(tt, f / 1000, 10 * np.log10(s / peak(x) ** 2 + 1e-12), shading="auto", cmap="magma",
                              vmin=-110, vmax=-30)
        axes[1][i].set_xlim(0, 0.5)
        axes[1][i].set_ylim(0, 20)
    fig.tight_layout()
    fig.savefig(imp.PREVIEW_DIR / "crack_sounds.png", dpi=80)
    plt.close(fig)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    made = candidates()
    for stem, title, _, x in made:
        sf.write(OUT / f"{stem}.ogg", x.astype(np.float32), SR, format="OGG", subtype="VORBIS",
                 compression_level=imp.VORBIS_COMPRESSION)
        print(f"{title:14} {len(x) / SR:.2f}s  {imp.loudness(x):6.1f} LUFS  peak {20 * np.log10(peak(x)):5.1f} dBFS")
    write_preview(made)
    print("wrote", OUT.relative_to(imp.ROOT))
    by_key = {stem.removeprefix("crack_"): x for stem, _, _, x in made}
    game = imp.ASSETS / "sounds" / "made_in_heaven"
    for key, name in PICKED:
        sf.write(game / f"{name}.ogg", by_key[key].astype(np.float32), SR, format="OGG", subtype="VORBIS",
                 compression_level=imp.VORBIS_COMPRESSION)
    imp.merge_sounds_json([imp.Import(GROUP, "made_in_heaven", CRACK_LUFS, [(None, name) for _, name in PICKED])])
    print("wrote", ", ".join(name for _, name in PICKED), "into the game")


if __name__ == "__main__":
    main()
