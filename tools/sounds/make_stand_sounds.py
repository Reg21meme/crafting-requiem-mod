"""Synthesizes the Stand combat sound effects.

  king_crimson.chop       King Crimson's chop: fast hand-blade swipes (whooshes, not punches), 3 takes
  king_crimson.chop_hit   the chop landing: a crisp slap, 2 takes
  stand.block             shared by every Stand: the guard going up
  stand.block_hit         shared: a hit absorbed by the guard, 2 takes
  stand.guard_break       shared: a block breaker smashing through the guard

Every take is its own sound event ("<group><n>", e.g. king_crimson.chop2) sharing the group's subtitle;
the mod's SoundTakes picks one, never the same twice in a row. Writes mono OGG Vorbis into
assets/craftingrequiem/sounds/<folder>/, merges the events into sounds.json (keeping every other
entry), and draws waveforms + spectrograms into previews/sounds/.

Run from the repo root:  python tools/sounds/make_stand_sounds.py
"""
import json
from pathlib import Path

import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parents[2]
NAMESPACE = "craftingrequiem"
ASSETS = ROOT / "src/main/resources/assets" / NAMESPACE
SOUNDS_JSON = ASSETS / "sounds.json"
PREVIEW_DIR = ROOT / "previews" / "sounds"

SR = 44100
FADE_IN = 0.002   # seconds; no clicks at the start
FADE_OUT = 0.012  # seconds; no clicks at the end


# ---------------------------------------------------------------- DSP helpers

def times(duration):
    return np.arange(int(round(duration * SR))) / SR


def svf(x, cutoff, q=0.707, mode="band"):
    """Zero-delay state-variable filter (stable at any cutoff, which may vary per sample).

    mode: "low", "band" (unity gain at the centre) or "high".
    """
    cutoff = np.broadcast_to(np.asarray(cutoff, dtype=float), x.shape)
    g = np.tan(np.pi * np.clip(cutoff, 20.0, SR * 0.45) / SR)
    k = 1.0 / q
    a1 = 1.0 / (1.0 + g * (g + k))
    a2 = g * a1
    a3 = g * a2
    out = np.empty(len(x))
    ic1 = ic2 = 0.0
    for i, (xi, b1, b2, b3) in enumerate(zip(x.tolist(), a1.tolist(), a2.tolist(), a3.tolist())):
        v3 = xi - ic2
        v1 = b1 * ic1 + b2 * v3
        v2 = ic2 + b2 * ic1 + b3 * v3
        ic1 = 2.0 * v1 - ic1
        ic2 = 2.0 * v2 - ic2
        if mode == "low":
            out[i] = v2
        elif mode == "band":
            out[i] = k * v1
        else:
            out[i] = xi - k * v1 - v2
    return out


def swell(t, peak, sharpness):
    """A bump that rises to 1 at `peak` and then dies away (a gamma curve)."""
    u = np.maximum(t, 0.0) / peak
    return u ** sharpness * np.exp(sharpness * (1.0 - u))


def decay(t, tau, start=0.0):
    """Instant attack at `start`, exponential decay with time constant `tau`."""
    return np.where(t >= start, np.exp(-np.maximum(t - start, 0.0) / tau), 0.0)


def glide(t, f_start, f_end, time):
    """Frequency that glides exponentially from f_start to f_end over `time`, then holds."""
    u = np.clip(t / time, 0.0, 1.0)
    return f_start * (f_end / f_start) ** u


def tone(t, freq):
    """Sine whose frequency may change per sample (phase is integrated)."""
    freq = np.broadcast_to(np.asarray(freq, dtype=float), t.shape)
    return np.sin(2 * np.pi * np.cumsum(freq) / SR)


def finish(x, peak):
    """Fade the ends and scale so the loudest sample is `peak`."""
    x = x - np.mean(x)
    n_in, n_out = int(FADE_IN * SR), int(FADE_OUT * SR)
    x[:n_in] *= np.linspace(0, 1, n_in)
    x[-n_out:] *= np.linspace(1, 0, n_out)
    return x * (peak / np.max(np.abs(x)))


# ---------------------------------------------------------------- the sounds

def chop(seed, peak_time, f_peak):
    """A fast swipe: band-passed air whose pitch rises as the hand passes and falls after."""
    rng = np.random.default_rng(seed)
    t = times(peak_time * 3.6)
    env = swell(t, peak_time, 3.0)
    rising = t < peak_time
    f_start, f_end = f_peak * 0.22, f_peak * 0.38
    centre = np.where(rising, f_start + (f_peak - f_start) * env, f_end + (f_peak - f_end) * env)

    body = svf(rng.standard_normal(len(t)), centre, q=1.4) * env
    edge = svf(rng.standard_normal(len(t)), centre * 1.6, q=4.0) * env ** 1.6 * 0.3
    air = svf(rng.standard_normal(len(t)), 5500.0, mode="high") * env ** 2.2 * 0.08
    weight = svf(rng.standard_normal(len(t)), 260.0, q=0.9, mode="low") * env * 0.9
    return finish(body + edge + air + weight, 0.80)


def chop_hit(seed, thump_hz):
    """The chop landing: a sharp crack, a fleshy slap and a short low thump. Lighter than a punch."""
    rng = np.random.default_rng(seed)
    t = times(0.26)
    crack = svf(rng.standard_normal(len(t)), 2600.0, mode="high") * decay(t, 0.0025)
    slap = svf(rng.standard_normal(len(t)), 1150.0, q=1.2) * decay(t, 0.022) * 1.1
    smack = svf(rng.standard_normal(len(t)), 2300.0, q=2.0) * decay(t, 0.012) * 0.6
    thump = tone(t, glide(t, thump_hz, thump_hz * 0.5, 0.04)) * decay(t, 0.028) * 0.4
    snap_tail = svf(rng.standard_normal(len(t)), glide(t, 3000.0, 900.0, 0.08), q=1.0) * decay(t, 0.03, 0.004) * 0.25
    return finish(crack + slap + smack + thump + snap_tail, 0.89)


def block(seed):
    """Guard up: a short soft "fwup" of arms snapping into place."""
    rng = np.random.default_rng(seed)
    t = times(0.22)
    env = swell(t, 0.035, 2.2)
    rush = svf(rng.standard_normal(len(t)), 380.0 + 1100.0 * env, q=0.9, mode="low") * env
    thump = tone(t, glide(t, 100.0, 70.0, 0.05)) * decay(t, 0.04, 0.03) * 0.5
    rustle = svf(rng.standard_normal(len(t)), 2400.0, q=1.5) * swell(t, 0.03, 4.0) * 0.12
    return finish(rush + thump + rustle, 0.60)


def block_hit(seed, ring_scale):
    """A hit absorbed by the guard: a deadened thud and knock, with a faint ring of deflection."""
    rng = np.random.default_rng(seed)
    t = times(0.42)
    thud = tone(t, glide(t, 125.0, 68.0, 0.07)) * decay(t, 0.06)
    knock = svf(rng.standard_normal(len(t)), 720.0, q=1.5) * decay(t, 0.012) * 0.8
    crack = svf(rng.standard_normal(len(t)), 3200.0, mode="high") * decay(t, 0.0015) * 0.3
    ring = np.zeros(len(t))
    for freq, amp in ((560, 0.20), (1340, 0.13), (2230, 0.08), (3170, 0.05)):
        f = freq * ring_scale
        # two slightly detuned copies beat against each other: a shimmer, not a bell
        ring += amp * (tone(t, f) + tone(t, f * 1.006)) * 0.5
    ring *= decay(t, 0.09) * (1 - decay(t, 0.002))
    return finish(thud + knock + crack + ring, 0.89)


def guard_break(seed):
    """A block breaker smashing the guard: heavy thump, crackling shatter and a falling sweep."""
    rng = np.random.default_rng(seed)
    t = times(0.78)
    thump = np.tanh(2.2 * tone(t, glide(t, 115.0, 38.0, 0.22))) * decay(t, 0.12)
    crack = svf(rng.standard_normal(len(t)), 2200.0, mode="high") * decay(t, 0.004) * 1.1

    crackle = np.zeros(len(t))
    for start in np.sort(rng.uniform(0.008, 0.19, 9)):
        burst = svf(rng.standard_normal(len(t)), rng.uniform(2200, 5200), q=2.0)
        crackle += burst * decay(t, 0.003, start) * (0.75 * np.exp(-start / 0.12))

    sweep_env = np.minimum(t / 0.02, 1.0) * np.exp(-np.maximum(t - 0.02, 0.0) / 0.18)
    sweep =svf(rng.standard_normal(len(t)), glide(t, 3400.0, 320.0, 0.5), q=1.2) * sweep_env * 0.85

    ring = np.zeros(len(t))
    for freq, amp in ((310, 0.14), (745, 0.10), (1290, 0.07), (1985, 0.05)):
        ring += amp * tone(t, glide(t, freq, freq * 0.93, 0.6))
    ring *= decay(t, 0.28) * (1 - decay(t, 0.003))
    return finish(thump + crack + crackle + sweep + ring, 0.89)


# group ("<folder>.<name>") -> its takes; take n is the event "<group>n" and the file "<folder>/<name>n.ogg"
def build():
    return {
        "king_crimson.chop": [chop(101, 0.060, 2400.0), chop(202, 0.068, 2100.0), chop(303, 0.054, 2700.0)],
        "king_crimson.chop_hit": [chop_hit(404, 230.0), chop_hit(505, 200.0)],
        "stand.block": [block(606)],
        "stand.block_hit": [block_hit(707, 1.0), block_hit(808, 1.08)],
        "stand.guard_break": [guard_break(909)],
    }


def takes(groups):
    """(group, event, folder, file name, samples) for every take."""
    for group, samples in groups.items():
        folder, name = group.split(".", 1)
        for n, take in enumerate(samples, start=1):
            yield group, f"{group}{n}", folder, f"{name}{n}", take


# ---------------------------------------------------------------- output

def write_sounds(groups):
    for _, _, folder, name, samples in takes(groups):
        (ASSETS / "sounds" / folder).mkdir(parents=True, exist_ok=True)
        sf.write(ASSETS / "sounds" / folder / f"{name}.ogg", samples.astype(np.float32), SR,
                 format="OGG", subtype="VORBIS")


def merge_sounds_json(groups):
    """Adds or replaces only this script's events; everything else in sounds.json is kept."""
    data = json.loads(SOUNDS_JSON.read_text(encoding="utf-8")) if SOUNDS_JSON.exists() else {}
    for group, event, folder, name, _ in takes(groups):
        data[event] = {
            "subtitle": f"subtitles.{NAMESPACE}.{group}",
            "sounds": [f"{NAMESPACE}:{folder}/{name}"],
        }
    SOUNDS_JSON.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def write_preview(events):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    rows = [(event, samples) for _, event, _, _, samples in takes(events)]
    fig, axes = plt.subplots(len(rows), 2, figsize=(12, 1.9 * len(rows)), gridspec_kw={"width_ratios": [1, 2]})
    for (name, samples), (wave_ax, spec_ax) in zip(rows, axes):
        t = np.arange(len(samples)) / SR
        wave_ax.plot(t, samples, linewidth=0.5, color="black")
        wave_ax.set_xlim(0, 0.8)
        wave_ax.set_ylim(-1, 1)
        wave_ax.set_ylabel(name, rotation=0, ha="right", va="center")
        power, _, _, image = spec_ax.specgram(samples, NFFT=512, Fs=SR, noverlap=448, cmap="magma")
        top = 10 * np.log10(power.max())
        image.set_clim(top - 70, top)
        spec_ax.set_xlim(0, 0.8)
        spec_ax.set_ylim(0, 9000)
    axes[-1][0].set_xlabel("seconds")
    axes[-1][1].set_xlabel("seconds (spectrogram, 0-9 kHz)")
    fig.tight_layout()
    fig.savefig(PREVIEW_DIR / "stand_sounds.png", dpi=90)
    plt.close(fig)


def main():
    events = build()
    write_sounds(events)
    merge_sounds_json(events)
    write_preview(events)
    for _, event, folder, name, samples in takes(events):
        rms = 20 * np.log10(np.sqrt(np.mean(samples ** 2)))
        print(f"{event:24s} {folder}/{name}.ogg  {len(samples) / SR:.2f}s  rms {rms:6.1f} dBFS")
    print(f"wrote {SOUNDS_JSON.relative_to(ROOT)} and {PREVIEW_DIR.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
