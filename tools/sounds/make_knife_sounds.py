"""Synthesizes Made in Heaven's Knife Throw sounds: the takes the user picked from the candidates page.

  made_in_heaven.knife_throw  the knives leaving the hand: option A, a quick wrist flick (2 takes, alternating)
  made_in_heaven.knife_hit    a knife going into a mob or player: options A (stab), C (slice) and D (squelch),
                              one take each

A knife sticking in a block makes that block's own hit sound (ThrownKnife.onHitBlock, the user's ask), so there is
no landing sound here.

Each take is made exactly as the user heard it: the same seeds, brought to the level of the game's own trident sounds
(the hit; the throw to the effects' -18 LUFS) with at most MAX_LIMITING dB of peak limiting, encoded at the best Vorbis
quality (the default adds grit to noisy sounds). Writes mono OGG Vorbis into assets/craftingrequiem/sounds/
made_in_heaven/, merges the events into sounds.json (keeping every other entry) and draws previews/sounds/
knife_sounds.png.

Run from the repo root:  python tools/sounds/make_knife_sounds.py
"""
import numpy as np
import soundfile as sf

import import_user_sounds as imp
from make_stand_sounds import (ASSETS, PREVIEW_DIR, SR, decay, finish, glide, merge_sounds_json, svf, swell, takes,
                               times, tone)

MAX_LIMITING = 3.0  # dB: a very peaky sound stays a little quieter rather than lose its snap
THROW_LUFS = -18.0  # the effects' level (there is no game sound to match)
HIT_LUFS = -21.0    # the game's trident pierce, which the hit replaces


def noise(rng, n):
    return rng.standard_normal(n)


def ring(t, partials, tau, start=0.0, detune=1.004):
    """Inharmonic metal ring: (freq, amp) partials, each two detuned copies beating, dying with tau."""
    out = np.zeros(len(t))
    for freq, amp in partials:
        out += amp * 0.5 * (tone(t, freq) + tone(t, freq * detune))
    return out * decay(t, tau, start) * (1 - decay(t, 0.0015, start))


def thump(t, f0, f1, tau, at=0.0):
    return tone(t, glide(t, f0, f1, 0.05)) * decay(t, tau, at)


def swish(seed, peak=0.06, f_peak=2600.0, length=0.26):
    """A fast flick of the wrist: band-passed air rising to `f_peak` as the hand passes, then falling."""
    rng = np.random.default_rng(seed)
    t = times(length)
    env = swell(t, peak, 3.2)
    centre = f_peak * (0.3 + 0.7 * env)
    body = svf(noise(rng, len(t)), centre, q=1.6) * env
    air = svf(noise(rng, len(t)), 6000.0, mode="high") * env ** 2 * 0.12
    return body + air


def throw_swish(seed):
    """One quick wrist flick (option A)."""
    return swish(seed, 0.055, 2600.0, 0.3)


def hit_stab(seed):
    """A sharp tick as the point goes in, a wet knock and a low thump (option A)."""
    rng = np.random.default_rng(seed)
    t = times(0.3)
    tick = svf(noise(rng, len(t)), 4200.0, mode="high") * decay(t, 0.002) * 0.7
    knock = svf(noise(rng, len(t)), 1200.0 + 150 * (seed % 3), q=1.4) * decay(t, 0.018)
    low = thump(t, 120.0, 62.0, 0.045) * 0.55
    return tick + knock + low


def hit_slice(seed):
    """A cutting "shk": a quick downward scrape of steel, then a small thump (option C)."""
    rng = np.random.default_rng(seed)
    t = times(0.3)
    scrape = svf(noise(rng, len(t)), glide(t, 5500.0, 1500.0, 0.05), q=2.5) * decay(t, 0.03) * (1 - decay(t, 0.003))
    edge = ring(t, ((2900, 0.10), (4300, 0.07)), 0.03)
    low = thump(t, 110.0, 60.0, 0.04, at=0.008) * 0.45
    return scrape + edge + low


def hit_squelch(seed):
    """Wetter: a knock with a short gurgle of little wet bursts after it (option D)."""
    rng = np.random.default_rng(seed)
    t = times(0.36)
    knock = svf(noise(rng, len(t)), 1000.0, q=1.2) * decay(t, 0.02)
    low = thump(t, 105.0, 55.0, 0.05) * 0.5
    wet = np.zeros(len(t))
    for at in np.sort(rng.uniform(0.012, 0.11, 6)):
        wet += svf(noise(rng, len(t)), rng.uniform(900, 2000), q=3.0) * decay(t, 0.008, at) * 0.45 * np.exp(-at / 0.08)
    return knock + low + wet


def level(x, lufs):
    """To `lufs`, peaks limited by at most MAX_LIMITING."""
    x = finish(x, imp.PEAK_CEILING)
    target = min(lufs, imp.loudness(x) + MAX_LIMITING)
    x = x * 10 ** ((target - imp.loudness(x)) / 20)
    x, _ = imp.limit(x)
    return x


def seed(option, take):
    """The seed the candidates page used for an option's take."""
    return take * 11 + ord(option)


def build():
    return {
        "made_in_heaven.knife_throw": [level(throw_swish(seed("a", 1)), THROW_LUFS),
                                       level(throw_swish(seed("a", 2)), THROW_LUFS)],
        "made_in_heaven.knife_hit": [level(hit_stab(seed("a", 1)), HIT_LUFS),
                                     level(hit_slice(seed("c", 1)), HIT_LUFS),
                                     level(hit_squelch(seed("d", 1)), HIT_LUFS)],
    }


def write_sounds(groups):
    for _, _, folder, name, samples in takes(groups):
        (ASSETS / "sounds" / folder).mkdir(parents=True, exist_ok=True)
        sf.write(ASSETS / "sounds" / folder / f"{name}.ogg", samples.astype(np.float32), SR,
                 format="OGG", subtype="VORBIS", compression_level=imp.VORBIS_COMPRESSION)


def write_preview(groups):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    rows = [(event, samples) for _, event, _, _, samples in takes(groups)]
    fig, axes = plt.subplots(len(rows), 2, figsize=(12, 1.9 * len(rows)), gridspec_kw={"width_ratios": [1, 2]})
    for (name, samples), (wave_ax, spec_ax) in zip(rows, axes):
        t = np.arange(len(samples)) / SR
        wave_ax.plot(t, samples, linewidth=0.5, color="black")
        wave_ax.set_xlim(0, 0.4)
        wave_ax.set_ylim(-1, 1)
        wave_ax.set_ylabel(name, rotation=0, ha="right", va="center")
        power, _, _, image = spec_ax.specgram(samples, NFFT=512, Fs=SR, noverlap=448, cmap="magma")
        top = 10 * np.log10(power.max())
        image.set_clim(top - 70, top)
        spec_ax.set_xlim(0, 0.4)
        spec_ax.set_ylim(0, 12000)
    axes[-1][0].set_xlabel("seconds")
    axes[-1][1].set_xlabel("seconds (spectrogram, 0-12 kHz)")
    fig.tight_layout()
    fig.savefig(PREVIEW_DIR / "knife_sounds.png", dpi=90)
    plt.close(fig)


def main():
    groups = build()
    write_sounds(groups)
    merge_sounds_json(groups)
    write_preview(groups)
    for _, event, folder, name, samples in takes(groups):
        print(f"{event:30s} {folder}/{name}.ogg  {len(samples) / SR:.2f}s  {imp.loudness(samples):6.1f} LUFS"
              f"  peak {np.abs(samples).max():.2f}")


if __name__ == "__main__":
    main()
