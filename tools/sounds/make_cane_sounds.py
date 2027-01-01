"""Synthesizes Wonder of U's Cane Strikes sounds (the user's ask: "you can create your own sound effects").

  wonder_of_u.cane_swing     a thin cane whipping through the air, a whistle on top of the rush (3 takes)
  wonder_of_u.cane_hit       the cane landing: a hard wooden rap, a slap and a short thud (3 takes)
  wonder_of_u.cane_finisher  the two-handed swing landing: a heavier, lower crack with a deep thud (2 takes)

A cane is a thin rod of hardwood, so its hits ring at a free bar's modes (1 : 2.76 : 5.40) for a few hundredths of
a second, much higher and shorter than a fist's thump; the swing is thinner and higher than King Crimson's chop. Each
take has its own seed, tuning and timing, so they alternate without sounding the same. Levels: the swing at the
effects' -18 LUFS, the hits at -23 (between King Crimson's chop and Made in Heaven's strikes), the finisher at
-21.5: what every take of each reaches, so they match. At most MAX_LIMITING dB of peak limiting, best Vorbis quality. Writes mono OGG Vorbis into
assets/craftingrequiem/sounds/wonder_of_u/, merges the events into sounds.json (keeping every other entry) and draws
previews/sounds/cane_sounds.png.

Run from the repo root:  python tools/sounds/make_cane_sounds.py
"""
import numpy as np
import soundfile as sf

import import_user_sounds as imp
from make_stand_sounds import ASSETS, PREVIEW_DIR, SR, decay, glide, merge_sounds_json, svf, swell, takes, times, tone
from make_knife_sounds import level

SWING_LUFS = -18.0
HIT_LUFS = -23.0
FINISHER_LUFS = -21.5
BAR_MODES = (1.0, 2.756, 5.404)   # a free bar's first three bending modes


def noise(rng, n):
    return rng.standard_normal(n)


def wood(t, f0, tau, amps=(1.0, 0.55, 0.3), at=0.0):
    """A hardwood rod struck: its bar modes, the higher ones dying faster."""
    out = np.zeros(len(t))
    for ratio, amp in zip(BAR_MODES, amps):
        out += amp * tone(t, f0 * ratio) * decay(t, tau / ratio ** 0.7, at)
    return out * (1 - decay(t, 0.0008, at))


def cane_swing(seed, peak_time, f_peak, whistle):
    """A thin rod whipping past: narrow band-passed air rising fast to `f_peak` and falling away, with a faint
    whistle (a narrow resonance riding the same sweep) that gives it its "vwip"."""
    rng = np.random.default_rng(seed)
    t = times(peak_time * 3.2)
    env = swell(t, peak_time, 3.6)
    rising = t < peak_time
    low = f_peak * 0.35
    centre = np.where(rising, low + (f_peak - low) * env, f_peak * 0.5 + f_peak * 0.5 * env)
    body = svf(noise(rng, len(t)), centre, q=2.2) * env
    tip = svf(noise(rng, len(t)), centre * whistle, q=9.0) * env ** 1.8 * 0.55
    air = svf(noise(rng, len(t)), 7000.0, mode="high") * env ** 2.4 * 0.1
    return body + tip + air


def cane_hit(seed, f0, thud_hz):
    """The cane landing: a sharp crack, the wood's ring, a slap on cloth and flesh and a short low thud."""
    rng = np.random.default_rng(seed)
    t = times(0.28)
    crack = svf(noise(rng, len(t)), 3500.0, mode="high") * decay(t, 0.0018) * 0.4
    ring = wood(t, f0, 0.02) * 0.5
    slap = svf(noise(rng, len(t)), 1300.0 + 200 * (seed % 3), q=1.3) * decay(t, 0.014, 0.001) * 0.8
    thud = tone(t, glide(t, thud_hz, thud_hz * 0.55, 0.04)) * decay(t, 0.03, 0.002) * 0.45
    return crack + ring + slap + thud


def cane_finisher(seed, f0, thud_hz):
    """The big swing landing: a louder crack that splinters into a few little ones, a lower, longer ring, a heavy
    slap and a deep thud."""
    rng = np.random.default_rng(seed)
    t = times(0.5)
    crack = svf(noise(rng, len(t)), 2800.0, mode="high") * decay(t, 0.003) * 0.55
    for at in np.sort(rng.uniform(0.004, 0.03, 3)):
        crack += svf(noise(rng, len(t)), rng.uniform(2500, 4500), q=2.0) * decay(t, 0.004, at) * 0.35
    ring = wood(t, f0, 0.032, amps=(1.0, 0.6, 0.35)) * 0.55
    slap = svf(noise(rng, len(t)), 950.0, q=1.1) * decay(t, 0.024, 0.001) * 0.9
    thud = tone(t, glide(t, thud_hz, thud_hz * 0.45, 0.06)) * decay(t, 0.075, 0.003) * 0.8
    rumble = svf(noise(rng, len(t)), 180.0, q=0.8, mode="low") * decay(t, 0.06, 0.004) * 0.5
    return crack + ring + slap + thud + rumble


def build():
    return {
        "wonder_of_u.cane_swing": [level(cane_swing(1101, 0.055, 3400.0, 1.9), SWING_LUFS),
                                   level(cane_swing(1202, 0.062, 3000.0, 2.1), SWING_LUFS),
                                   level(cane_swing(1303, 0.050, 3800.0, 1.8), SWING_LUFS)],
        "wonder_of_u.cane_hit": [level(cane_hit(2101, 640.0, 170.0), HIT_LUFS),
                                 level(cane_hit(2202, 700.0, 155.0), HIT_LUFS),
                                 level(cane_hit(2303, 590.0, 185.0), HIT_LUFS)],
        "wonder_of_u.cane_finisher": [level(cane_finisher(3101, 470.0, 110.0), FINISHER_LUFS),
                                      level(cane_finisher(3202, 430.0, 100.0), FINISHER_LUFS)],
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
        wave_ax.set_xlim(0, 0.5)
        wave_ax.set_ylim(-1, 1)
        wave_ax.set_ylabel(name, rotation=0, ha="right", va="center")
        power, _, _, image = spec_ax.specgram(samples, NFFT=512, Fs=SR, noverlap=448, cmap="magma")
        top = 10 * np.log10(power.max())
        image.set_clim(top - 70, top)
        spec_ax.set_xlim(0, 0.5)
        spec_ax.set_ylim(0, 12000)
    axes[-1][0].set_xlabel("seconds")
    axes[-1][1].set_xlabel("seconds (spectrogram, 0-12 kHz)")
    fig.tight_layout()
    fig.savefig(PREVIEW_DIR / "cane_sounds.png", dpi=80)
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
