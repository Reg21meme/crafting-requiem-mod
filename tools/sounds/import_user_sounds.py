"""Turns the user's recordings in audio/ into game sounds.

For every event in IMPORTS, each take is:
  1. decoded (mp3/wav/ogg/flac) and mixed to mono: Minecraft only places mono sounds in the world,
  2. trimmed of the silence before and after it, so every take starts as soon as it is played,
  3. set to its group's loudness (measured the broadcast way: ITU-R BS.1770 integrated loudness),
     so no take is louder than another. An effect that plays under a voice is measured over only
     the part that overlaps the voice (most effects are loudest there), and set VOICE_HEADROOM
     under the voice, so the effect is clearly there but never drowns the words,
  4. kept under PEAK_CEILING by a gentle look-ahead limiter (a quiet take with sharp peaks can be
     raised without clipping),
  5. written as OGG Vorbis into assets/craftingrequiem/sounds/<folder>/.

Every take is its own sound event (<folder>.<name>) in sounds.json (all other entries are kept),
sharing the group's subtitle. The server picks the take (SoundTakes in the mod), so the same take
never plays twice in a row. A waveform preview per group goes to previews/sounds/, and the mix
check at the end prints how far each voice is above each effect while they play together.

The raw recordings are git-ignored, so this only runs where they exist (the user's machine).
Run from the repo root:  python tools/sounds/import_user_sounds.py
"""
import json
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.ndimage import minimum_filter1d
from scipy.signal import butter, lfilter, resample_poly, sosfilt

ROOT = Path(__file__).resolve().parents[2]
NAMESPACE = "craftingrequiem"
INBOX = ROOT / "audio"
ASSETS = ROOT / "src/main/resources/assets" / NAMESPACE
SOUNDS_JSON = ASSETS / "sounds.json"
PREVIEW_DIR = ROOT / "previews" / "sounds"

SR = 44100
VOICE_LUFS = -14.0       # loud and clear for a shouted line
VOICE_HEADROOM = 4.0     # dB the voice stays above an effect playing with it (a usual game mix)
EFFECT_LUFS = VOICE_LUFS - VOICE_HEADROOM
EFFECT_MAX = 2.5         # seconds: every effect longer than this is cut to it with a fade (longer drags on)
OVERLAP = 1.3            # seconds: about as long as a summon voice; effects are measured over this
PEAK_CEILING = 0.89      # -1 dBFS, leaves room for the Vorbis encoder
SILENCE_DB = -40.0       # quieter than this (relative to the take's loudest 10 ms) counts as silence
LEAD_IN = 0.015          # seconds kept before the first sound
TAIL = 0.10              # seconds kept after the last sound
FADE_IN = 0.005
FADE_OUT = 0.04
CUT_FADE = 0.4           # seconds of fade-out when a take is cut to max_seconds, so it dies away


@dataclass
class Import:
    group: str            # the takes' shared name and subtitle, e.g. "king_crimson.summon_voice"
    folder: str           # assets/<ns>/sounds/<folder>/; each take's event is "<folder>.<name>"
    lufs: float           # every take of the group is set to this loudness...
    takes: list           # [(file in audio/, output name[, variation]), ...]; a variation makes a new
                          # take from a recording (see "variations" below)
    window: float = None  # ...measured over only the first `window` seconds (None: the whole take)
    max_seconds: float = None  # a take longer than this is cut to it and fades out; shorter takes are untouched


# ---------------------------------------------------------------- variations
# Extra takes made from one recording, so a sound with a single recording can still alternate.

def varispeed(x, semitones):
    """Like a tape: a higher pitch also plays faster, a lower pitch slower."""
    f = Fraction(2 ** (semitones / 12)).limit_denominator(1000)
    return resample_poly(x, f.denominator, f.numerator)


def lowpass(x, hz):
    return sosfilt(butter(2, hz, fs=SR, output="sos"), x)


def layered(*layers):
    """Mixes (signal, gain, delay seconds) layers."""
    out = np.zeros(max(len(x) + int(delay * SR) for x, _, delay in layers))
    for x, gain, delay in layers:
        start = int(delay * SR)
        out[start:start + len(x)] += gain * x
    return out


def deeper(x):
    """2 semitones lower and a little slower: a heavier pull."""
    return varispeed(x, -2)


def higher(x):
    """2 semitones higher and a little quicker: a snappier exit."""
    return varispeed(x, +2)


def echo(x):
    """Two quick, darker echoes: trails away slightly."""
    return layered((x, 1.0, 0.0), (lowpass(x, 2500), 0.35, 0.09), (lowpass(x, 1500), 0.18, 0.18))


IMPORTS = [
    # The user calling King Crimson out. Everyone nearby hears it (StandSounds.playVoice).
    Import("king_crimson.summon_voice", "king_crimson", VOICE_LUFS, [
        ("king_crimson_summon_voice1.mp3", "summon_voice1"),
        ("king_crimson_summon_voice2.mp3", "summon_voice2"),
        ("king_crimson_summon_voice3.mp3", "summon_voice3"),
    ]),
    # King Crimson coming out, at the same moment as the voice. Only Stand users hear it.
    Import("king_crimson.summon_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson_summon_affect1.mp3", "summon_effect1"),
        ("king_crimson_summon_affect2.mp3", "summon_effect2"),
        ("king_crimson_summon_affect3.mp3", "summon_effect3"),
        ("king_crimson_summon_affect4.mp3", "summon_effect4"),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # King Crimson going back in. Only Stand users hear it. Same level as the summon effects.
    Import("king_crimson.unsummon_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson_desummon_affect1.mp3", "unsummon_effect1"),
        ("king_crimson_desummon_affect1.mp3", "unsummon_effect2", deeper),  # the user picked these three
        ("king_crimson_desummon_affect1.mp3", "unsummon_effect3", higher),  # from rendered options
        ("king_crimson_desummon_affect1.mp3", "unsummon_effect4", echo),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
]

# (voice group, effect group) pairs that start at the same moment: checked at the end
MIX_CHECKS = [("king_crimson.summon_voice", "king_crimson.summon_effect")]


# ---------------------------------------------------------------- loudness (ITU-R BS.1770)

def _biquad_k_weighting(rate):
    """The two K-weighting filters (high shelf + high pass) designed for this sample rate."""
    # high shelf: +4 dB above ~1.5 kHz (the head's acoustic effect)
    a_gain, w0, q = 10 ** (4.0 / 40), 2 * np.pi * 1500.0 / rate, 1 / np.sqrt(2)
    alpha, cos = np.sin(w0) / (2 * q), np.cos(w0)
    shelf_b = [a_gain * ((a_gain + 1) + (a_gain - 1) * cos + 2 * np.sqrt(a_gain) * alpha),
               -2 * a_gain * ((a_gain - 1) + (a_gain + 1) * cos),
               a_gain * ((a_gain + 1) + (a_gain - 1) * cos - 2 * np.sqrt(a_gain) * alpha)]
    shelf_a = [(a_gain + 1) - (a_gain - 1) * cos + 2 * np.sqrt(a_gain) * alpha,
               2 * ((a_gain - 1) - (a_gain + 1) * cos),
               (a_gain + 1) - (a_gain - 1) * cos - 2 * np.sqrt(a_gain) * alpha]
    # high pass at 38 Hz (rumble barely counts)
    w0, q = 2 * np.pi * 38.0 / rate, 0.5
    alpha, cos = np.sin(w0) / (2 * q), np.cos(w0)
    hp_b = [(1 + cos) / 2, -(1 + cos), (1 + cos) / 2]
    hp_a = [1 + alpha, -2 * cos, 1 - alpha]
    return (shelf_b, shelf_a), (hp_b, hp_a)


def loudness(x, rate=SR):
    """Integrated loudness in LUFS of a mono signal (400 ms blocks, 75% overlap, both gates)."""
    (sb, sa), (hb, ha) = _biquad_k_weighting(rate)
    y = lfilter(hb, ha, lfilter(sb, sa, x))
    block, step = int(0.4 * rate), int(0.1 * rate)
    if len(y) < block:
        y = np.pad(y, (0, block - len(y)))
    power = np.array([np.mean(y[s:s + block] ** 2) for s in range(0, len(y) - block + 1, step)])
    level = -0.691 + 10 * np.log10(power + 1e-12)
    power = power[level > -70.0]
    relative_gate = -0.691 + 10 * np.log10(np.mean(power)) - 10.0
    power = power[-0.691 + 10 * np.log10(power) > relative_gate]
    return -0.691 + 10 * np.log10(np.mean(power))


# ---------------------------------------------------------------- processing

def load_mono(path):
    x, rate = sf.read(path, always_2d=True)
    x = x.mean(axis=1)
    if rate != SR:
        g = np.gcd(rate, SR)
        x = resample_poly(x, SR // g, rate // g)
    return x


def trim(x, max_seconds=None):
    """Cuts the silence before and after the take, keeping a short lead-in and tail.

    With max_seconds, a longer take is cut to that length and fades out over its last CUT_FADE seconds.
    """
    frame = int(0.01 * SR)
    levels = np.array([20 * np.log10(np.sqrt(np.mean(x[s:s + frame] ** 2)) + 1e-12)
                       for s in range(0, len(x) - frame + 1, frame)])
    active = np.nonzero(levels > levels.max() + SILENCE_DB)[0]
    start = max(0, active[0] * frame - int(LEAD_IN * SR))
    end = min(len(x), (active[-1] + 1) * frame + int(TAIL * SR))
    x = x[start:end].copy()
    n_in, n_out = int(FADE_IN * SR), int(FADE_OUT * SR)
    if max_seconds is not None and len(x) > max_seconds * SR:
        x = x[:int(max_seconds * SR)]
        n_out = int(CUT_FADE * SR)
    x[:n_in] *= np.linspace(0, 1, n_in)
    x[-n_out:] *= 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n_out))  # smooth (half-cosine) fade
    return x, start / SR


def limit(x, ceiling=PEAK_CEILING, lookahead=0.004, release=0.08):
    """Look-ahead peak limiter: the gain dips smoothly before a peak and recovers slowly after."""
    need = np.minimum(1.0, ceiling / np.maximum(np.abs(x), 1e-12))
    n = int(lookahead * SR)
    # a min-filter of half-width n, then an n-wide box blur, never rises above `need` at a peak
    gain = minimum_filter1d(need, size=2 * n + 1, mode="nearest")
    gain = np.convolve(np.pad(gain, n, mode="edge"), np.ones(2 * n + 1) / (2 * n + 1), mode="valid")
    recover = 1.0 - np.exp(-1.0 / (release * SR))
    out = np.empty_like(gain)
    g = 1.0
    for i, target in enumerate(gain.tolist()):
        g = min(target, g + (1.0 - g) * recover)
        out[i] = g
    return x * out, 20 * np.log10(out.min())


def measured(x, window):
    return loudness(x if window is None else x[:int(window * SR)])


def process(path, lufs, window, max_seconds=None, variation=None):
    raw = load_mono(path)
    if variation is not None:
        raw = variation(raw)
    x, cut = trim(raw, max_seconds)
    before = measured(x, window)
    x = x * 10 ** ((lufs - before) / 20)
    x, reduction = limit(x)
    x = x * 10 ** ((lufs - measured(x, window)) / 20)  # the limiter lowers loudness a hair: put it back
    x = np.clip(x, -PEAK_CEILING, PEAK_CEILING)
    return raw, x, {"cut": cut, "before": before, "limited": reduction}


# ---------------------------------------------------------------- output

def merge_sounds_json(imports):
    data = json.loads(SOUNDS_JSON.read_text(encoding="utf-8")) if SOUNDS_JSON.exists() else {}
    for imp in imports:
        for _, name, *_ in imp.takes:
            data[f"{imp.folder}.{name}"] = {
                "subtitle": f"subtitles.{NAMESPACE}.{imp.group}",
                "sounds": [f"{NAMESPACE}:{imp.folder}/{name}"],
            }
    SOUNDS_JSON.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def write_preview(imp, results):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    fig, axes = plt.subplots(len(results), 2, figsize=(12, 2.0 * len(results)), sharey=True)
    axes = np.atleast_2d(axes)
    longest = max(len(raw) for _, raw, _ in results) / SR
    for (name, raw, out), (left, right) in zip(results, axes):
        left.plot(np.arange(len(raw)) / SR, raw, linewidth=0.4, color="grey")
        right.plot(np.arange(len(out)) / SR, out, linewidth=0.4, color="black")
        for ax in (left, right):
            ax.set_xlim(0, longest)
            ax.set_ylim(-1, 1)
            ax.axhline(PEAK_CEILING, color="red", linewidth=0.5)
            ax.axhline(-PEAK_CEILING, color="red", linewidth=0.5)
        left.set_ylabel(name, rotation=0, ha="right", va="center")
    axes[0][0].set_title("recording (after its variation, if any)")
    over = "" if imp.window is None else f" over the first {imp.window:g}s"
    axes[0][1].set_title(f"in game (trimmed, {imp.lufs:g} LUFS{over}, red = peak ceiling)")
    fig.tight_layout()
    fig.savefig(PREVIEW_DIR / f"{imp.group}.png", dpi=90)
    plt.close(fig)


def mix_check(written):
    """For takes that start together: how far the voice is above the effect while both play."""
    for voice_group, effect_group in MIX_CHECKS:
        print(f"mix check: {voice_group} over {effect_group} while both play (want about +{VOICE_HEADROOM:g} dB)")
        for voice_name, voice in written[voice_group]:
            gaps = []
            for effect_name, effect in written[effect_group]:
                gap = loudness(voice) - loudness(effect[:len(voice)])
                gaps.append(f"{effect_name} {gap:+.1f}")
                if gap < VOICE_HEADROOM - 1.5:
                    print(f"  WARNING: {effect_name} gets close to drowning out {voice_name} ({gap:+.1f} dB)")
            print(f"  {voice_name}: " + ", ".join(gaps))


def main():
    written = {}
    for imp in IMPORTS:
        out_dir = ASSETS / "sounds" / imp.folder
        out_dir.mkdir(parents=True, exist_ok=True)
        results = []
        for source, name, *variation in imp.takes:
            raw, x, info = process(INBOX / source, imp.lufs, imp.window, imp.max_seconds, *variation)
            target = out_dir / f"{name}.ogg"
            sf.write(target, x.astype(np.float32), SR, format="OGG", subtype="VORBIS")
            check, _ = sf.read(target)  # measure what the game will actually play
            print(f"{imp.group}  {name}: was {info['before']:6.1f} LUFS -> {measured(check, imp.window):6.1f} LUFS, "
                  f"peak {np.max(np.abs(check)):.2f}, limiter {info['limited']:5.1f} dB, "
                  f"cut {info['cut']:.2f}s of lead-in, {len(check) / SR:.2f}s long")
            results.append((name, raw, check))
        write_preview(imp, results)
        written[imp.group] = [(name, check) for name, _, check in results]
    merge_sounds_json(IMPORTS)
    mix_check(written)
    print(f"wrote {SOUNDS_JSON.relative_to(ROOT)} and previews in {PREVIEW_DIR.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
