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
  5. written as OGG Vorbis (best quality) into assets/craftingrequiem/sounds/<folder>/.

Every take is its own sound event (<folder>.<name>) in sounds.json (all other entries are kept),
sharing the group's subtitle. The server picks the take (SoundTakes in the mod), so the same take
never plays twice in a row. A waveform preview per group goes to previews/sounds/, and the mix
check at the end prints how far each voice is above each effect while they play together.

The raw recordings are git-ignored, so this only runs where they exist (the user's machine).
Run from the repo root:  python tools/sounds/import_user_sounds.py
"""
import json
from dataclasses import dataclass
from functools import lru_cache
from fractions import Fraction
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.ndimage import maximum_filter1d, minimum_filter1d
from scipy.signal import butter, fftconvolve, istft, lfilter, resample_poly, sosfilt, stft, welch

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
VORBIS_COMPRESSION = 0.0  # libsndfile's scale: 0 = best quality (~230 kbps mono). Its default (~130 kbps) adds
                          # audible grit to noisy sounds such as whooshes, and the files stay small either way


@dataclass
class Import:
    group: str            # the takes' shared name and subtitle, e.g. "king_crimson.summon_voice"
    folder: str           # assets/<ns>/sounds/<folder>/; each take's event is "<folder>.<name>"
    lufs: float           # every take of the group is set to this loudness...
    takes: list           # [(file in audio/, output name[, variation]), ...]; a variation makes a new
                          # (files are sorted by Stand: "king_crimson/..." is audio/king_crimson/...)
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


def without_end(fraction):
    """Drops the last `fraction` of a recording, e.g. a click left at the end of a badly cut file.

    It runs before the silence trim, so the take still ends on its own tail and fade.
    """
    def cut(x):
        return x[:int(len(x) * (1 - fraction))]
    return cut


def section(start, end, fade_in=0.01, fade_out=0.06):
    """Just `start`..`end` seconds of a long recording (such as the user's file of sound effects, SFX), with short
    fades so a cut inside a sound doesn't click. It runs before the silence trim, which then trims its quiet ends."""
    def cut(x):
        y = x[int(start * SR):int(end * SR)].copy()
        n_in, n_out = int(fade_in * SR), int(fade_out * SR)
        y[:n_in] *= np.linspace(0, 1, n_in)
        y[-n_out:] *= 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n_out))
        return y
    return cut


def without_start(seconds):
    """Drops the first `seconds` of a recording, e.g. a faint lead-in the silence trim keeps.

    It runs before the silence trim, so the take still starts with the usual lead-in and fade.
    """
    def cut(x):
        return x[int(seconds * SR):]
    return cut


def louder_from(seconds, db, ramp=0.2):
    """Everything after `seconds` (in the recording) `db` louder, rising over `ramp` seconds.

    Loudness is set over the start of a take (its window), so this lifts a later part against it.
    """
    def lift(x):
        t = np.arange(len(x)) / SR
        rise = np.clip((t - seconds) / ramp, 0, 1)
        return x * (1 + (10 ** (db / 20) - 1) * (0.5 - 0.5 * np.cos(np.pi * rise)))
    return lift


def looped(at, back, crossfade=0.06):
    """Plays to `at` seconds, then jumps back `back` seconds and plays on to the end: the part in between
    plays twice, so the take is `back` seconds longer and nothing is cut.

    Pick a spot where the sound matches itself `back` seconds earlier, so the crossfaded seam can't be heard.
    """
    def loop(x):
        b, a, h = int(at * SR), int((at - back) * SR), int(crossfade * SR / 2)
        fade = np.linspace(0, 1, 2 * h)
        seam = x[b - h:b + h] * (1 - fade) + x[a - h:a + h] * fade
        return np.concatenate([x[:b - h], seam, x[a + h:]])
    return loop


# Clean-up for rough recordings (low-bitrate MP3s, cut hard at both ends). Combine steps with then().

def then(*steps):
    """Runs several variations one after the other."""
    def run(x):
        for step in steps:
            x = step(x)
        return x
    return run


def soften_grit(x):
    """About -6 dB above 8 kHz (a gentle shelf, not a cut): tames a low-bitrate MP3's sizzle."""
    return x - 0.5 * sosfilt(butter(2, 8000, btype="highpass", fs=SR, output="sos"), x)


def soft_edges(x):
    """A 12 ms fade-in where the sound starts and a 70 ms fade-out where it ends, for a file cut hard."""
    level = np.abs(x)
    on = np.nonzero(level > level.max() * 1e-3)[0]
    start, end = on[0], on[-1] + 1
    x = x.copy()
    n_in, n_out = int(0.012 * SR), int(0.07 * SR)
    x[start:start + n_in] *= np.linspace(0, 1, n_in) ** 2
    x[end - n_out:end] *= 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, n_out))
    return x


def room_tail(x, seconds=0.7, wet=0.35):
    """A short, dark room tail (decaying filtered noise as the reverb), so a sound rings out instead of stopping dead."""
    n = int(seconds * SR)
    ir = np.random.default_rng(7).standard_normal(n) * np.exp(-6.9 * np.arange(n) / SR / seconds)
    ir = sosfilt(butter(2, 3500, fs=SR, output="sos"), ir)
    ir[:int(0.012 * SR)] = 0  # a little pre-delay
    ir /= np.sqrt(np.sum(ir ** 2))
    out = np.concatenate([x, np.zeros(n)])
    reverb = np.pad(fftconvolve(x, ir), (0, 1))[:len(out)]
    return out + wet * reverb * np.sqrt(np.mean(x ** 2) / (np.mean(reverb[:len(x)] ** 2) + 1e-12))


cleaned = then(soften_grit, soft_edges)  # add room_tail for a sound that should ring out


# Polish for a take that sounds worse than its group's best one (muddier, harsher): combine with then().

def _stft(x, size):
    return stft(x, SR, window="hann", nperseg=size, noverlap=size * 3 // 4)


def _istft(z, size, length):
    return istft(z, SR, window="hann", nperseg=size, noverlap=size * 3 // 4)[1][:length]


def de_essed(above=4500.0, threshold_db=8.0, most_db=12.0):
    """Turns down the band above `above` Hz in the moments it is more than `threshold_db` over its usual level (a
    harsh "s" or a hiss spike), by at most `most_db`; the rest of the sound is untouched."""
    def run(x):
        size = 1024
        f, _, z = _stft(x, size)
        band = np.clip((f - (above - 1000)) / 1000, 0, 1)  # eases in over 1 kHz below `above`
        high = np.sqrt(np.mean(np.abs(z[f >= above]) ** 2, axis=0)) + 1e-12
        whole = np.sqrt(np.mean(np.abs(z) ** 2, axis=0)) + 1e-12
        sounding = 20 * np.log10(whole) > 20 * np.log10(whole.max()) - 40
        usual = np.median(high[sounding])
        over = np.clip(20 * np.log10(high / usual) - threshold_db, 0, most_db)
        over = np.convolve(maximum_filter1d(over, 3), np.ones(3) / 3, mode="same")  # no gain jumps between frames
        gain = 10 ** (-np.outer(band, over) / 20)
        return _istft(z * gain, size, len(x))
    return run


def toned_like(reference, most_db=5.0, low=120.0, high=14000.0):
    """A fixed EQ moving the take's tonal balance toward another recording's (audio/`reference`): their long-term
    spectra, each smoothed over a third of an octave, compared between `low` and `high` Hz, at most `most_db` either
    way. Loudness is set afterwards, so only the balance between bands changes."""
    def run(x):
        f, mine = welch(x, SR, nperseg=4096)
        _, theirs = welch(load_mono(INBOX / reference), SR, nperseg=4096)

        def third_octaves(p):
            out = np.empty_like(p)
            for i, fc in enumerate(f):
                near = (f >= fc / 2 ** (1 / 6)) & (f <= fc * 2 ** (1 / 6))
                out[i] = p[near].mean() if near.any() else p[i]
            return out

        diff = 10 * np.log10((third_octaves(theirs) + 1e-20) / (third_octaves(mine) + 1e-20))
        inside = (f >= low) & (f <= high)
        diff = np.clip(diff - np.median(diff[inside]), -most_db, most_db)
        diff[~inside] = 0
        diff = np.convolve(diff, np.ones(9) / 9, mode="same")  # no sharp steps at the band edges
        size = 4096
        fz, _, z = _stft(x, size)
        gain = 10 ** (np.interp(fz, f, diff) / 20)
        return _istft(z * gain[:, None], size, len(x))
    return run


SFX = "made_in_heaven/Made In Heaven Moments SFX Only.mp3"  # the user's file of Made in Heaven's sound effects
PUCCI = "made_in_heaven/Enrico Pucci Every Voiced Manga Lines.mp3"  # the user's file of Pucci's lines
TORU = "wonder_of_u/ジョジョASBR Jojolion Toru & Wonder of U Manga Voice Lines.mp3"  # the user's file of Toru's lines
WOU_FX = "wonder_of_u/JJBA Wonder of U Stand Sound Profile (Fan-Made).mp3"  # the user's file of Wonder of U's effects
TORU_TAUNTS = ("wonder_of_u/Wonder of U and Toru's Taunts Victory Tag-Line Voices JoJo's Bizarre Adventure All-Star Battle R"
               ".mp3")  # the user's file of Toru's and Wonder of U's taunts and victory lines

IMPORTS = [
    # The user calling King Crimson out. Everyone nearby hears it (StandSounds.playVoice).
    Import("king_crimson.summon_voice", "king_crimson", VOICE_LUFS, [
        ("king_crimson/king_crimson_summon_voice1.mp3", "summon_voice1"),
        ("king_crimson/king_crimson_summon_voice2.mp3", "summon_voice2"),
        ("king_crimson/king_crimson_summon_voice3.mp3", "summon_voice3"),
    ]),
    # King Crimson coming out, at the same moment as the voice. Only Stand users hear it.
    Import("king_crimson.summon_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson/king_crimson_summon_affect1.mp3", "summon_effect1"),
        ("king_crimson/king_crimson_summon_affect2.mp3", "summon_effect2"),
        ("king_crimson/king_crimson_summon_affect3.mp3", "summon_effect3"),
        ("king_crimson/king_crimson_summon_affect4.mp3", "summon_effect4"),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # King Crimson going back in. Only Stand users hear it. Same level as the summon effects.
    Import("king_crimson.unsummon_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson/king_crimson_desummon_affect1.mp3", "unsummon_effect1"),
        ("king_crimson/king_crimson_desummon_affect1.mp3", "unsummon_effect2", deeper),  # the user picked these three
        ("king_crimson/king_crimson_desummon_affect1.mp3", "unsummon_effect3", higher),  # from rendered options
        ("king_crimson/king_crimson_desummon_affect1.mp3", "unsummon_effect4", echo),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # Time Skip (X). Only Stand users hear it. Same level as the other effects. Both recordings are rough
    # (low-bitrate, cut hard), so they are cleaned up: option "A" of the rendered options, the user's pick
    # (no tail). The mod plays the same take again 25% of the time (ModSounds).
    Import("king_crimson.time_skip_effect", "king_crimson", EFFECT_LUFS, [
        # take 1 ends on a stray click after the sound: drop its last 20% (silence + click) first
        ("king_crimson/king_crimson_time_skip_affect1.mp3", "time_skip_effect1", then(without_end(0.2), cleaned)),
        ("king_crimson/king_crimson_time_skip_affect2.mp3", "time_skip_effect2", cleaned),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # Time Erase (V): the long effect only the King Crimson user hears, under the shout (a summon voice)
    # that everyone hears. It lasts the whole Time Erase, so it keeps its full length (no EFFECT_MAX);
    # the mod always plays all of it, even when Time Erase ends early.
    Import("king_crimson.time_erase_user_effect", "king_crimson", EFFECT_LUFS, [
        # the user asked for the middle (after the opening sound ends at 2.8 s: the purple starry part) a
        # little louder; +4 dB keeps its peaks under the ceiling, so the limiter leaves it alone.
        # When Time Erase lasted 8.85 s, its end sweep's pink left the screen 9.35 s in, but the recording
        # stops dead at 9.07 s; so 0.325 s of the middle plays twice (at 5.70 s it matches itself 0.325 s
        # earlier: correlation 0.91 across the seam). The user then moved the end 0.5 s earlier (167 ticks),
        # so now the sound runs on about 0.5 s after the pink has gone.
        ("king_crimson/king_crimson_time_erase_affectuser.mp3", "time_erase_user_effect1",
         then(louder_from(2.7, 4.0), looped(5.70, 0.325))),
    ], window=OVERLAP),
    # Time Erase ending, for the other Stand users near it (with the pink flash on their screen). No voice
    # plays over it and it builds up to its loudest part, so it's measured over the whole take.
    Import("king_crimson.time_erase_end_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson/king_crimson_time_erase_affectotherstands.mp3", "time_erase_end_effect1"),
    ], max_seconds=EFFECT_MAX),
    # Epitaph (C): the user's line as the window opens. Everyone nearby hears it.
    Import("king_crimson.epitaph_voice", "king_crimson", VOICE_LUFS, [
        ("king_crimson/king_crimson_epitaph_voice1.mp3", "epitaph_voice1"),
    ]),
    # Epitaph's effect, under that line. Only the King Crimson user hears it. The user asked for all of it
    # (no EFFECT_MAX): it plays to its end when the window runs its course (it's shorter than the window)
    # and the mod stops it when the window closes early. The line is short (0.8 s), so the effect is
    # measured over just that much, the part under it (over OVERLAP it came out only +2 dB under it).
    Import("king_crimson.epitaph_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson/king_crimson_epitaph_affect1.mp3", "epitaph_effect1"),
        # take 2 opens with half a second of faint rustle (30 dB under the rest) before its hit at 1.30 s:
        # dropped, so every take hits the moment the window opens
        ("king_crimson/king_crimson_epitaph_affect2.mp3", "epitaph_effect2", without_start(1.28)),
        ("king_crimson/king_crimson_epitaph_affect3.mp3", "epitaph_effect3"),
    ], window=0.8),
    # Donut Punch (Z): the user's shout as Z is pressed, hit or miss. Everyone nearby hears it.
    Import("king_crimson.donut_punch_voice", "king_crimson", VOICE_LUFS, [
        ("king_crimson/king_crimson_donut_voice1.mp3", "donut_punch_voice1"),
        ("king_crimson/king_crimson_donut_voice2.mp3", "donut_punch_voice2"),
        ("king_crimson/king_crimson_donut_voice3.mp3", "donut_punch_voice3"),
    ]),
    # The punch going through, only when it hits (0.5 s into the shout). Everyone nearby hears it. Kept whole (no EFFECT_MAX): take 3
    # is two blows, the second 1.75 s in, which a 2.5 s cut would fade out half way. Measured over the
    # shortest shout (0.7 s), so even that one stays on top (the blows are loudest at the start).
    Import("king_crimson.donut_punch_effect", "king_crimson", EFFECT_LUFS, [
        ("king_crimson/king_crimson_donut_affect1.mp3", "donut_punch_effect1"),
        ("king_crimson/king_crimson_donut_affect2.mp3", "donut_punch_effect2"),
        ("king_crimson/king_crimson_donut_affect3.mp3", "donut_punch_effect3"),
    ], window=0.7),
    # The user calling Made in Heaven out. Everyone nearby hears it (StandSounds.playVoice). Take 2 came out boxier
    # (its 315-630 Hz heavy), duller in the middle, with more sizzle on top and one hiss spike 25 dB over its usual
    # highs: it is de-essed and its tone moved toward take 1's (the user asked for both takes to sound alike).
    Import("made_in_heaven.summon_voice", "made_in_heaven", VOICE_LUFS, [
        ("made_in_heaven/mih_summon_voice1.mp3", "summon_voice1"),
        ("made_in_heaven/mih_summon_voice2.mp3", "summon_voice2",
         then(de_essed(), toned_like("made_in_heaven/mih_summon_voice1.mp3"))),
    ]),
    # Made in Heaven coming out, at the same moment as the voice. Only Stand users hear it. Take 2 is clip #23 of
    # the user's sound effects file (SFX; make_candidates.py numbers the clips), the user's pick.
    Import("made_in_heaven.summon_effect", "made_in_heaven", EFFECT_LUFS, [
        ("made_in_heaven/mih_summon_affect1.mp3", "summon_effect1"),
        (SFX, "summon_effect2", section(80.44, 81.41)),
        (SFX, "summon_effect3", section(58.66, 59.05)),  # #15 without its quiet low lead-in (the user's ask)
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # Made in Heaven going back in (G again). Only Stand users hear it. Clips #37 and #45 of SFX, the user's picks.
    Import("made_in_heaven.unsummon_effect", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "unsummon_effect1", section(113.41, 114.20)),
        (SFX, "unsummon_effect2", section(131.36, 131.81)),
    ], window=OVERLAP, max_seconds=EFFECT_MAX),
    # The racing clock shattering at Universe Reset's reset (V). Only its user hears it, like the clock on their
    # screen. Clip #44 of SFX, the user's pick (ending as #45, the second unsummon take, starts). Nothing plays over
    # it, so it's measured whole.
    Import("made_in_heaven.clock_shatter", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "clock_shatter1", section(129.46, 131.38)),
    ], max_seconds=EFFECT_MAX),
    # Rapid Strikes (left click): each of the first four strikes has its own hit (RapidStrikes plays take N for
    # strike N). Everyone nearby hears them. One lands every 0.2 s, so they're measured over their first 0.4 s (the
    # shortest block BS.1770 measures). Take 1 is the start of #40 (its hit, not the swoop after it, the user's ask),
    # then #13, #14 and #55 (also the rush's second swish).
    Import("made_in_heaven.strike_hit", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "strike_hit1", section(119.40, 119.74)),
        (SFX, "strike_hit2", section(56.82, 57.60)),
        (SFX, "strike_hit3", section(57.54, 58.51)),
        (SFX, "strike_hit4", section(155.54, 155.99)),
    ], window=0.4, max_seconds=EFFECT_MAX),
    # Rapid Strikes' fifth, the slam: #31. Everyone nearby hears it.
    Import("made_in_heaven.strike_finisher", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "strike_finisher1", section(98.37, 99.02)),
    ], max_seconds=EFFECT_MAX),
    # Afterimages (its passive): a hit going through the user, as the mirage shows. Everyone nearby hears it. #12 (cut
    # before #13, strike 2's hit, starts) and #47, the user's picks, alternating.
    Import("made_in_heaven.afterimage", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "afterimage1", section(56.24, 56.85)),
        (SFX, "afterimage2", section(135.77, 136.87)),
    ], max_seconds=EFFECT_MAX),
    # Accelerated World (C) starting (#6) and ending (#2), and Universe Reset (V) starting (#5) and resetting (#53):
    # the user's picks, everyone nearby (the reset: every player, like its flash). Their loops in between are made by
    # make_loop_sounds.py. Nothing plays over them, so they're measured whole.
    Import("made_in_heaven.world_start", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "world_start1", section(27.69, 31.86)),
    ], max_seconds=EFFECT_MAX),
    Import("made_in_heaven.world_end", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "world_end1", section(5.43, 8.03)),
    ], max_seconds=EFFECT_MAX),
    Import("made_in_heaven.reset_start", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "reset_start1", section(18.47, 27.72)),
    ], max_seconds=EFFECT_MAX),
    Import("made_in_heaven.reset", "made_in_heaven", EFFECT_LUFS, [
        (SFX, "reset1", section(150.14, 152.84)),
    ], max_seconds=EFFECT_MAX),
    # Made in Heaven's user's lines, cut by the user from their recordings. Everyone nearby hears them
    # (StandSounds.playVoice). Accelerated Rush (Z) and Accelerated World (C): one of two as the key is pressed, taking
    # turns. Universe Reset (V): one as it starts, and one right after the white flash at the reset.
    Import("made_in_heaven.rush_voice", "made_in_heaven", VOICE_LUFS, [
        (PUCCI, "rush_voice1", section(261.43, 264.155)),  # 4:21.430-4:24.155 (the user's times)
        (PUCCI, "rush_voice2", section(264.3, 266.65)),  # 4:24.300-4:26.650 (the user's times)
    ]),
    Import("made_in_heaven.world_voice", "made_in_heaven", VOICE_LUFS, [
        (PUCCI, "world_voice1", section(224.091, 225.747)),  # 3:44.091-3:45.747 (the user's times)
        (PUCCI, "world_voice2", section(266.482, 268.288)),  # 4:26.482-4:28.288 (the user's times)
    ]),
    Import("made_in_heaven.reset_voice", "made_in_heaven", VOICE_LUFS, [
        (PUCCI, "reset_voice1", section(254.826, 261.656)),  # 4:14.826-4:21.656 (the user's times)
    ]),
    Import("made_in_heaven.reset_end_voice", "made_in_heaven", VOICE_LUFS, [
        (PUCCI, "reset_end_voice1", section(251.499, 254.622)),  # 4:11.499-4:14.622 (the user's times)
    ]),
    # Wonder of U's user's lines, cut by the user from their files of Toru's lines and taunts (the clip trimmer).
    # Everyone nearby hears them (StandSounds.playVoice), two of each taking turns: the summon, Rainfall (C) as it
    # starts, Flow of Calamity (V) as it starts, and as its disasters strike.
    Import("wonder_of_u.summon_voice", "wonder_of_u", VOICE_LUFS, [
        (TORU, "summon_voice1", section(233.649, 235.185)),  # 3:53.649-3:55.185 (the user's times)
        (TORU, "summon_voice2", section(260.738, 262.908)),  # 4:20.738-4:22.908 (the user's times)
    ]),
    Import("wonder_of_u.rainfall_voice", "wonder_of_u", VOICE_LUFS, [
        (TORU, "rainfall_voice1", section(235.869, 239.281)),  # 3:55.869-3:59.281 (the user's times)
        (TORU_TAUNTS, "rainfall_voice2", section(18.864, 22.730)),  # 0:18.864-0:22.730, wou_c1_voice (the user's times)
    ]),
    Import("wonder_of_u.flow_voice", "wonder_of_u", VOICE_LUFS, [
        (TORU, "flow_voice1", section(53.871, 55.322)),  # 0:53.871-0:55.322 (the user's times)
        (TORU_TAUNTS, "flow_voice2", section(78.442, 82.182)),  # 1:18.442-1:22.182, wou_v2_voice_start (the user's times)
    ]),
    Import("wonder_of_u.flow_end_voice", "wonder_of_u", VOICE_LUFS, [
        (TORU, "flow_end_voice1", section(78.605, 81.783)),  # 1:18.605-1:21.783 (the user's times)
        (TORU, "flow_end_voice2", section(263.234, 265.679)),  # 4:23.234-4:25.679 (the user's times)
    ]),
    # Akefu Step (Z): one of two, taking turns, as the user lands behind the chaser (only those who can still see them).
    Import("wonder_of_u.akefu_step_voice", "wonder_of_u", VOICE_LUFS, [
        (TORU, "akefu_step_voice1", section(195.743, 198.635)),  # 3:15.743-3:18.635, "dododododada" (the user's times)
        (TORU, "akefu_step_voice2", section(201.653, 203.563)),  # 3:21.653-3:23.563, "obladi oblada" (the user's times)
    ]),
    # Wonder of U's effects, cut by the user from their sound profile file (WOU_FX). Only Stand users hear them. Kept
    # whole (no EFFECT_MAX): the user cut each to its end. Coming out (with the summon voice) and going back in;
    # Akefu Step (Z), taking turns, as the user lands behind the chaser (only those who can still see them); Flow of
    # Calamity (V) starting (with its line) and its disasters (with their line).
    Import("wonder_of_u.summon_effect", "wonder_of_u", EFFECT_LUFS, [
        (WOU_FX, "summon_effect1", section(4.371, 6.878)),  # 0:04.371-0:06.878 (the user's times)
    ], window=OVERLAP),
    Import("wonder_of_u.unsummon_effect", "wonder_of_u", EFFECT_LUFS, [
        (WOU_FX, "unsummon_effect1", section(16.461, 17.245)),  # 0:16.461-0:17.245 (the user's times)
    ], window=OVERLAP),
    Import("wonder_of_u.akefu_step_effect", "wonder_of_u", EFFECT_LUFS, [
        (WOU_FX, "akefu_step_effect1", section(10.913, 12.217)),  # 0:10.913-0:12.217 (the user's times)
        (WOU_FX, "akefu_step_effect2", section(18.107, 20.239)),  # 0:18.107-0:20.239 (the user's times)
    ]),
    Import("wonder_of_u.flow_start_effect", "wonder_of_u", EFFECT_LUFS, [
        (WOU_FX, "flow_start_effect1", section(22.760, 25.092)),  # 0:22.760-0:25.092 (the user's times)
    ], window=OVERLAP),
    Import("wonder_of_u.flow_end_effect", "wonder_of_u", EFFECT_LUFS, [
        (WOU_FX, "flow_end_effect1", section(28.303, 32.317)),  # 0:28.303-0:32.317 (the user's times)
    ], window=OVERLAP),
]

# (voice group, effect group) pairs that start at the same moment: checked at the end
# Voice takes the game plays an effect quieter under, in dB: {voice take: (effect group, dB)}. Must match the game
# (FlowOfCalamity.EFFECT_UNDER_LONG_LINE, 0.35 = -9.1 dB: the start effect's hit lands in the long line's middle).
EFFECT_UNDER = {"flow_voice2": ("wonder_of_u.flow_start_effect", -9.1)}

MIX_CHECKS = [("king_crimson.summon_voice", "king_crimson.summon_effect"),
              ("king_crimson.summon_voice", "king_crimson.time_erase_user_effect"),
              ("king_crimson.epitaph_voice", "king_crimson.epitaph_effect"),
              ("king_crimson.donut_punch_voice", "king_crimson.donut_punch_effect"),
              ("made_in_heaven.summon_voice", "made_in_heaven.summon_effect"),
              ("made_in_heaven.world_voice", "made_in_heaven.world_start"),
              ("made_in_heaven.reset_voice", "made_in_heaven.reset_start"),
              ("made_in_heaven.reset_end_voice", "made_in_heaven.reset"),
              ("wonder_of_u.summon_voice", "wonder_of_u.summon_effect"),
              ("wonder_of_u.akefu_step_voice", "wonder_of_u.akefu_step_effect"),
              ("wonder_of_u.flow_voice", "wonder_of_u.flow_start_effect"),
              ("wonder_of_u.flow_end_voice", "wonder_of_u.flow_end_effect")]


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

@lru_cache(maxsize=4)
def load_mono(path):
    """The recording, mono at SR (cached: several takes come out of one long file; nothing changes it in place)."""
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
        if voice_group not in written and effect_group not in written:
            continue
        for group in (voice_group, effect_group):
            if group not in written:  # not imported this time: its files as they are
                imp = next(i for i in IMPORTS if i.group == group)
                written[group] = [(name, sf.read(ASSETS / "sounds" / imp.folder / f"{name}.ogg")[0])
                                  for _, name, *_ in imp.takes]
        print(f"mix check: {voice_group} over {effect_group} while both play (want about +{VOICE_HEADROOM:g} dB)")
        for voice_name, voice in written[voice_group]:
            gaps = []
            under = EFFECT_UNDER.get(voice_name)
            duck = under[1] if under and under[0] == effect_group else 0.0
            for effect_name, effect in written[effect_group]:
                gap = loudness(voice) - loudness(effect[:len(voice)]) - duck
                gaps.append(f"{effect_name} {gap:+.1f}")
                if gap < VOICE_HEADROOM - 1.5:
                    print(f"  WARNING: {effect_name} gets close to drowning out {voice_name} ({gap:+.1f} dB)")
            print(f"  {voice_name}: " + ", ".join(gaps))


def main():
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--only", help="comma-separated groups to import (default: all); the others' files are left "
                                       "alone (a rerun re-encodes a file with new bytes even when it sounds the same)")
    args = parser.parse_args()
    imports = IMPORTS if not args.only else [imp for imp in IMPORTS if imp.group in args.only.split(",")]
    assert imports, f"no group named {args.only}"
    written = {}
    for imp in imports:
        out_dir = ASSETS / "sounds" / imp.folder
        out_dir.mkdir(parents=True, exist_ok=True)
        results = []
        for source, name, *variation in imp.takes:
            raw, x, info = process(INBOX / source, imp.lufs, imp.window, imp.max_seconds, *variation)
            target = out_dir / f"{name}.ogg"
            sf.write(target, x.astype(np.float32), SR, format="OGG", subtype="VORBIS",
                     compression_level=VORBIS_COMPRESSION)
            check, _ = sf.read(target)  # measure what the game will actually play
            print(f"{imp.group}  {name}: was {info['before']:6.1f} LUFS -> {measured(check, imp.window):6.1f} LUFS, "
                  f"peak {np.max(np.abs(check)):.2f}, limiter {info['limited']:5.1f} dB, "
                  f"cut {info['cut']:.2f}s of lead-in, {len(check) / SR:.2f}s long")
            results.append((name, raw, check))
        write_preview(imp, results)
        written[imp.group] = [(name, check) for name, _, check in results]
    merge_sounds_json(imports)
    mix_check(written)
    print(f"wrote {SOUNDS_JSON.relative_to(ROOT)} and previews in {PREVIEW_DIR.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
