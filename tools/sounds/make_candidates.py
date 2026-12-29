"""Cuts a long file of sound effects into clips and builds a page for picking which clip goes where.

The page is previews/sounds/candidates.html. Each sound slot a Stand still needs (unsummon, the strikes, ...) gets the
3-7 clips that suit it best, and every clip not in a slot goes in Leftovers at the bottom, so nothing is lost.
Clicking a clip plays it. Pick buttons build a list at the bottom to copy and paste back.

How it listens: the file is cut at its pauses, and long stretches with no pause are split at their quietest moments
(pieces of at most MAX_LEN). CLAP (a model that rates how well a sound matches a sentence) scores every clip against a
few descriptions of each slot, and a slot also prefers clips about as long as it needs.

Run from the repo root:
    python tools/sounds/make_candidates.py ["audio/made_in_heaven/Made In Heaven Moments SFX Only.mp3"] [--open]
    [--page-only]   rebuilds the page and the made sounds, keeping the clips and slots of the last full run (no model)

Writes previews/sounds/candidates/clips/NN.ogg (each at the game's effect loudness, so they compare fairly),
previews/sounds/candidates/candidates.json (each clip's start and end in the source, to cut it again for the game),
previews/sounds/candidates/sheet.png (a spectrogram per clip) and previews/sounds/candidates.html.
Needs torch, transformers, soundfile, numpy, scipy, matplotlib. CLAP downloads on first use and runs on the GPU if
there is one.
"""
import argparse
import html
import json
import os
import sys
import webbrowser
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

sys.path.insert(0, str(Path(__file__).resolve().parent))
from import_user_sounds import EFFECT_LUFS, PEAK_CEILING, SR, limit, load_mono, loudness  # noqa: E402
from listen import CLAP_MODEL, embedding  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "audio" / "made_in_heaven" / "Made In Heaven Moments SFX Only.mp3"
OUT_DIR = ROOT / "previews" / "sounds" / "candidates"
PAGE = ROOT / "previews" / "sounds" / "candidates.html"

FRAME = 0.01        # seconds per level measurement
SILENCE_DB = -65.0  # quieter than this, under the file's loudest 10 ms, is silence (tails count)
MIN_GAP = 0.20      # seconds of pause that split two sounds
DIP_DB = 24.0       # inside a sound: this far under its own loudest, for DIP_GAP, also splits it
DIP_GAP = 0.06
MAX_LEN = 5.0       # seconds: a longer piece is split into even parts, each at a quiet moment
MIN_PIECE = 0.3     # seconds: a shorter piece from a split joins its neighbour
RISE_DB = 9.0       # a split needs a new sound after it: this much louder ...
RISE_WITHIN = 0.5   # ... within this many seconds
MIN_SOUND = 0.08    # seconds: shorter bits are dropped
PAD = 0.03          # seconds kept on each side
FADE = 0.008        # seconds of fade at each end of a clip

MIN_CANDIDATES = 3
MAX_CANDIDATES = 7
MAX_SLOTS_PER_CLIP = 2
GOOD_SCORE = 0.6    # a slot takes clips past its third only while they score at least this
TWIN = 0.95         # clips whose CLAP embeddings are this alike are noted as sounding like each other

# Made in Heaven's sound slots that have nothing yet: (key, title, when it plays, who hears it, seconds it suits,
# CLAP descriptions). A clip's match for a slot is its best description's.
SLOTS = [
    ("unsummon", "Unsummon (G again)",
     "Made in Heaven dives back into you (a 0.3 s move). Like King Crimson's unsummon effect.",
     "Stand users", (0.3, 2.5),
     ["a magical whoosh fading away", "a sound vanishing quickly", "a soft rushing wind fading out",
      "a short reversed whoosh"]),
    ("strike", "Rapid Strikes, the 4th hit (left click)",
     "The 4th strike's own hit (strikes 1-3 are picked: see Chosen). A hit every 0.2 s, so short and snappy.",
     "Everyone near", (0.05, 0.6),
     ["a fast punch hitting a body", "a quick hard impact", "a sharp hit sound effect", "a fast slap"]),
    ("finisher", "Rapid Strikes, the 5th: the slam",
     "It rears up and hammers down: 3 hearts, knocks back, breaks a guard.",
     "Everyone near", (0.2, 2.0),
     ["a heavy punch with a deep boom", "a powerful slam impact", "a huge hit with a bass thump",
      "a heavy body blow"]),
    ("rush", "Accelerated Rush (Z)",
     "9 dashes of white light in 0.9 s, back where you started. One sound for the whole rush, or one per dash.",
     "Everyone near", (0.3, 2.0),
     ["a very fast whoosh of light", "a laser zooming past", "a fast streak of air going by",
      "several fast whooshes in a row"]),
    ("mirage", "Afterimages (passive)",
     "A hit goes through you and the light blue copy appears where it would have landed.",
     "Everyone near", (0.1, 1.2),
     ["a quick whoosh dodge", "a fast blur of movement", "a short swish", "a shimmering whoosh"]),
    ("world_start", "Accelerated World (C) starts",
     "Time speeds up around you for 10 s: the sky races, you run at 7.5x.",
     "Everyone near", (0.5, 3.0),
     ["time speeding up", "a magical power activating", "a rising whoosh building up", "a clock speeding up"]),
    ("world_loop", "During Accelerated World (C)",
     "Under the 10 s: the racing clock, time rushing past. Could loop.",
     "The user", (1.0, 8.0),
     ["a clock ticking very fast", "rapid mechanical ticking", "a ticking watch", "wind rushing past fast"]),
    ("world_end", "Accelerated World (C) ends",
     "The racing sky slows down and lands back on the real time.",
     "Everyone near", (0.5, 3.0),
     ["a sound slowing down", "a whoosh winding down", "a machine powering down", "time slowing down"]),
    ("reset_start", "Universe Reset (V) starts",
     "12 s of the whole world's time racing, everyone near nearly frozen.",
     "Everyone near", (0.5, 3.5),
     ["a powerful magical activation", "a deep rumble building up", "a cosmic whoosh",
      "an ominous low drone rising"]),
    ("reset_loop", "During Universe Reset (V)",
     "Under the 12 s: time racing faster and faster up to the reset.",
     "Everyone near", (2.0, 12.0),
     ["a rising rumble getting faster", "wind rushing faster and faster", "a clock ticking faster and faster",
      "a deep drone building to a climax"]),
    ("reset", "The reset (end of V)",
     "The stored hits land, a white flash, sunrise of a new day.",
     "Every player", (0.5, 4.0),
     ["a huge bright flash boom", "an explosion of light with a shimmer", "a deep cinematic impact",
      "a heavenly shimmering chime"]),
    ("crack", "The clock's glass cracks (during V)",
     "6 times as the race speeds up, the racing clock's glass cracks a bit more.",
     "The user", (0.1, 1.0),
     ["glass cracking", "ice cracking", "a crack spreading across glass", "a sharp crack"]),
    ("shatter", "The clock shatters (the reset)",
     "The racing clock breaks into pieces over the white flash.",
     "The user", (0.3, 2.5),
     ["glass shattering", "a window breaking into pieces", "breaking glass falling", "a clock breaking apart"]),
]


SHORT = {"unsummon": "unsummon", "strike": "strike", "finisher": "slam", "rush": "rush", "mirage": "mirage",
         "world_start": "C start", "world_loop": "during C", "world_end": "C end", "reset_start": "V start",
         "reset_loop": "during V", "reset": "the reset", "crack": "crack", "shatter": "shatter"}


# What the user has chosen (in the game now): shown at the top, played from the game's own files, with the clips
# they came from. (title, what, clip numbers, sound files under assets/craftingrequiem/sounds/)
CHOSEN = [
    ("Summon effect, take 2", "Made in Heaven coming out; it alternates with your first recording.", [23],
     ["made_in_heaven/summon_effect2"]),
    ("Unsummon (G again)", "Made in Heaven going back in. Stand users hear it; the two alternate.", [37, 45],
     ["made_in_heaven/unsummon_effect1", "made_in_heaven/unsummon_effect2"]),
    ("The clock shatters (the reset)", "The racing clock breaking at Universe Reset's reset. Its user hears it.", [44],
     ["made_in_heaven/clock_shatter1"]),
    ("Summon effect, take 3", "#15 without its quiet low start.", [15], ["made_in_heaven/summon_effect3"]),
    ("Rapid Strikes, hits 1-3", "Strike 1: the start of #40 (its hit, not the swoop after it); strike 2: #13; "
     "strike 3: #14. Strike 4 plays #40's again until #55 goes in (below).", [40, 13, 14],
     ["made_in_heaven/strike_hit1", "made_in_heaven/strike_hit2", "made_in_heaven/strike_hit3"]),
    ("Rapid Strikes, the slam (the 5th)", "#31.", [31], ["made_in_heaven/strike_finisher1"]),
    ("The clock's glass cracks (during V)", "Your picks C and D, made from #44's hit, alternating at the 6 stages.", [],
     ["made_in_heaven/clock_crack1", "made_in_heaven/clock_crack2"]),
]
# Picked, not in the game yet: (title, what, clip numbers, made previews in candidates/made/ as (file stem, label)).
NEXT = [
    ("Afterimages (passive)", "A hit goes through you: #12 and #47, taking turns. Everyone near hears it.", [12, 47],
     []),
    ("Rapid Strikes, the 4th hit", "#55 (it is also the rush's second swish).", [55], []),
    ("Accelerated World (C) starts", "#6, cut to 2.5 s like every effect.", [6], []),
    ("During Accelerated World (C)", "#22, 8 dB quieter, going round and round under the 10 s (once round is 1.6 s). "
     "All of C: #6 as it starts, the loop, #2 as it ends.", [22], [("loop_c", "the loop, once round"),
                                                                   ("all_c", "all of C, as you'd hear it")]),
    ("Accelerated World (C) ends", "#2.", [2], []),
    ("Universe Reset (V) starts", "#5, cut to 2.5 s (the loop plays on under the rest of V).", [5], []),
    ("The reset (end of V)", "#53, with the clock shattering (#44) over it for V's user.", [53], []),
]
# Every slot that had clips for candidates has its sound: no candidates any more.
DECIDED = {"unsummon", "shatter", "finisher", "crack", "strike", "mirage", "world_start", "world_loop", "world_end",
           "reset_start", "reset_loop", "reset"}
# Slots whose candidates are made, not cut, by another script: they show those instead of clips, and the clips
# they're made from aren't anyone's candidates.
MADE = {"rush"}
RUSH_SOURCES = {"b": [54, 55, 56]}  # make_rush_sounds.SWISHES' clips: the user's version B
MADE_DIR = OUT_DIR / "made"
GAME_SOUNDS = ROOT / "src" / "main" / "resources" / "assets" / "craftingrequiem" / "sounds"


# ---------------------------------------------------------------- cutting

def levels(x, rate):
    frame = int(FRAME * rate)
    n = len(x) // frame
    return 20 * np.log10(np.sqrt(np.mean(x[:n * frame].reshape(n, frame) ** 2, axis=1)) + 1e-12)


def runs(on):
    """(start, end) frame ranges where `on` is true."""
    edges = np.diff(np.concatenate([[0], on.astype(np.int8), [0]]))
    return list(zip(np.nonzero(edges == 1)[0], np.nonzero(edges == -1)[0]))


def split_quiet(db, a, b, threshold, gap):
    """The sounds in frames a..b: the stretches between pauses (under `threshold` for at least `gap` seconds)."""
    out = []
    for c, d in runs(db[a:b] > threshold):
        if out and (a + c - out[-1][1]) * FRAME < gap:
            out[-1] = (out[-1][0], a + d)
        else:
            out.append((a + c, a + d))
    return out


def rises_after(smooth, at, end):
    """Whether a new sound starts soon after frame `at`: within RISE_WITHIN it gets RISE_DB louder than there. A fading
    tail never does, so it isn't cut off from its sound."""
    after = smooth[at:min(end, at + int(RISE_WITHIN / FRAME))]
    return len(after) > 0 and after.max() >= smooth[at] + RISE_DB


def split_dips(db, a, b):
    """Splits frames a..b at every dip DIP_DB under its loudest that lasts DIP_GAP and that a new sound follows, at the
    dip's quietest frame, so the sound before keeps its tail."""
    smooth = np.convolve(db, np.ones(3) / 3, mode="same")
    cuts = [a]
    for c, d in runs(db[a:b] < db[a:b].max() - DIP_DB):
        if (d - c) * FRAME >= DIP_GAP and c > 0 and a + d < b:
            at = a + c + int(np.argmin(smooth[a + c:a + d]))
            if rises_after(smooth, at, b):
                cuts.append(at)
    cuts.append(b)
    return merge_short([(c, d) for c, d in zip(cuts, cuts[1:]) if d > c])


def split_long(db, a, b):
    """Splits a piece longer than MAX_LEN into even parts, each cut at the quietest moment near where it would fall
    that a new sound follows (none: it stays whole, like one long fade)."""
    parts = int(np.ceil((b - a) * FRAME / MAX_LEN))
    if parts <= 1:
        return [(a, b)]
    smooth = np.convolve(db, np.ones(5) / 5, mode="same")
    size = (b - a) / parts
    cuts = [a]
    for k in range(1, parts):
        lo, hi = int(a + (k - 0.3) * size), int(a + (k + 0.3) * size)
        for at in lo + np.argsort(smooth[lo:hi]):
            if rises_after(smooth, at, b):
                cuts.append(int(at))
                break
    cuts.append(b)
    return merge_short(list(zip(cuts, cuts[1:])))


def merge_short(pieces):
    """A piece shorter than MIN_PIECE joins the one before it (the first joins the next)."""
    out = []
    for c, d in pieces:
        if out and ((d - c) * FRAME < MIN_PIECE or (out[-1][1] - out[-1][0]) * FRAME < MIN_PIECE):
            out[-1] = (out[-1][0], d)
        else:
            out.append((c, d))
    return out


def cut(x, rate):
    """(start, end) seconds of every clip."""
    db = levels(x, rate)
    clips = []
    for a, b in split_quiet(db, 0, len(db), db.max() + SILENCE_DB, MIN_GAP):
        for c, d in split_dips(db, a, b):
            clips.extend(split_long(db, c, d))
    length = len(x) / rate
    return [(max(0.0, a * FRAME - PAD), min(length, b * FRAME + PAD)) for a, b in clips if (b - a) * FRAME >= MIN_SOUND]


def clip_audio(x, a, b):
    seg = x[int(a * SR):int(b * SR)].copy()
    n = min(int(FADE * SR), len(seg) // 4)
    if n:
        seg[:n] *= np.linspace(0, 1, n)
        seg[-n:] *= np.linspace(1, 0, n)
    gain = EFFECT_LUFS - loudness(seg)
    seg, _ = limit(seg * 10 ** (gain / 20))
    return np.clip(seg, -PEAK_CEILING, PEAK_CEILING)


# ---------------------------------------------------------------- listening

def clap_scores(clips48):
    """clip x description cosine similarities, the descriptions' slot index and each clip's own embedding."""
    import torch
    from transformers import ClapModel, ClapProcessor

    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = ClapModel.from_pretrained(CLAP_MODEL).to(device).eval()
    processor = ClapProcessor.from_pretrained(CLAP_MODEL)
    texts, owner = [], []
    for i, slot in enumerate(SLOTS):
        texts += slot[5]
        owner += [i] * len(slot[5])
    with torch.no_grad():
        t = embedding(model.get_text_features(**processor(text=texts, return_tensors="pt", padding=True).to(device)))
        t = t / t.norm(dim=-1, keepdim=True)
        sims, audio = [], []
        for seg in clips48:
            try:
                a_in = processor(audio=[seg], sampling_rate=48000, return_tensors="pt")
            except TypeError:
                a_in = processor(audios=[seg], sampling_rate=48000, return_tensors="pt")
            a = embedding(model.get_audio_features(**{k: v.to(device) for k, v in a_in.items()}))
            a = a / a.norm(dim=-1, keepdim=True)
            sims.append((a @ t.T)[0].cpu().numpy())
            audio.append(a[0].cpu().numpy())
    return np.array(sims), np.array(owner), np.array(audio)


def slot_scores(sims, owner, lengths):
    """clip x slot: how well each clip suits each slot, comparable between slots."""
    best = np.stack([sims[:, owner == i].max(axis=1) for i in range(len(SLOTS))], axis=1)
    z = (best - best.mean(axis=0)) / (best.std(axis=0) + 1e-9)  # per slot: which clips suit it most
    z = z - 0.5 * z.mean(axis=1, keepdims=True)                   # per clip: what it suits more than the rest
    for i, slot in enumerate(SLOTS):
        low, high = slot[4]
        off = np.where(lengths < low, np.log2(low / lengths), np.where(lengths > high, np.log2(lengths / high), 0))
        z[:, i] -= 0.6 * off
    return z


def assign(scores, taken=()):
    """slot index -> clip indices, best first; every clip in at most MAX_SLOTS_PER_CLIP slots. Decided and made slots
    get none, and the clips in `taken` (indices: chosen, or made into something) go in no slot."""
    picked = {i: [] for i in range(len(SLOTS))}
    uses = np.zeros(scores.shape[0], dtype=int)
    for c in taken:
        uses[c] = MAX_SLOTS_PER_CLIP
    for i, slot in enumerate(SLOTS):
        if slot[0] in DECIDED | MADE:
            picked[i] = [None] * MAX_CANDIDATES  # full: nothing more goes in
    order = sorted(((scores[c, s], s, c) for c in range(scores.shape[0]) for s in range(len(SLOTS))), reverse=True)
    for need_good in (True, False):
        for score, s, c in order:
            if uses[c] >= MAX_SLOTS_PER_CLIP or c in picked[s] or len(picked[s]) >= MAX_CANDIDATES:
                continue
            if need_good and score < GOOD_SCORE:
                continue
            if not need_good and len(picked[s]) >= MIN_CANDIDATES:
                continue
            picked[s].append(c)
            uses[c] += 1
    for s in picked:
        picked[s] = sorted((c for c in picked[s] if c is not None), key=lambda c: -scores[c, s])
    return picked


# ---------------------------------------------------------------- output

def sheet(clips, x, out):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from scipy.signal import spectrogram

    cols = 8
    rows = (len(clips) + cols - 1) // cols
    fig, axes = plt.subplots(rows, cols, figsize=(cols * 2.4, rows * 1.9))
    for ax in axes.flat:
        ax.axis("off")
    for ax, clip in zip(axes.flat, clips):
        seg = x[int(clip["start"] * SR):int(clip["end"] * SR)]
        f, t, s = spectrogram(seg, SR, nperseg=512, noverlap=384)
        ax.pcolormesh(t, f / 1000, 10 * np.log10(s + 1e-12), shading="auto", cmap="magma", vmin=-110, vmax=-30)
        ax.set_ylim(0, 16)
        ax.set_title(f'#{clip["n"]} {clip["length"]:.2f}s {clip["top"][0]}', fontsize=8)
    fig.tight_layout()
    fig.savefig(out, dpi=80)
    plt.close(fig)


def waveform_svg(seg, bars=60):
    chunks = np.array_split(np.abs(seg), bars)
    peaks = np.array([c.max() if len(c) else 0 for c in chunks])
    peaks = peaks / max(peaks.max(), 1e-9)
    rects = "".join(f'<rect x="{i * 3}" y="{20 - 19 * p:.1f}" width="2" height="{max(38 * p, 1):.1f}" rx="1"/>'
                    for i, p in enumerate(peaks))
    return f'<svg viewBox="0 0 {bars * 3} 40" preserveAspectRatio="none">{rects}</svg>'


def stamp(seconds):
    return f"{int(seconds // 60)}:{seconds % 60:05.2f}"


def tile(cid, label, src, length, wave, slot_key, extra="", pick=True, wide=False):
    """A playable card; with `pick`, a Pick button that picks `cid` for `slot_key`."""
    button = '<button class="pick" title="use this here">Pick</button>' if pick else ""
    return (f'<div class="clip{" wide" if wide else ""}" data-id="{html.escape(cid)}" data-slot="{slot_key}">'
            f'<button class="play" data-src="{html.escape(src)}">'
            f'<span class="num">{html.escape(label)}</span><span class="len">{length:.2f}s</span>{wave}'
            f'<span class="progress"></span></button>{extra.replace("{{PICK}}", button)}</div>')


def card(clip, slot_key, wave, pick=True):
    """A clip from the file."""
    hears = ", ".join(SHORT[k] for k in clip["top"])
    if clip["twins"]:
        hears += " · sounds like " + ", ".join(f"#{n}" for n in clip["twins"])
    extra = (f'<div class="under"><span class="at" title="where it is in your file">at {stamp(clip["start"])}</span>'
             '{{PICK}}</div>'
             f'<div class="hears" title="what the listening model thinks it suits most">{html.escape(hears)}</div>')
    return tile(f'#{clip["n"]}', f'#{clip["n"]}', f'candidates/clips/{clip["n"]:02d}.ogg', clip["length"], wave,
                slot_key, extra, pick).replace('class="clip', f'data-n="{clip["n"]}" class="clip', 1)


def sound_tile(path, label, slot_key, cid=None, note="", wide=False):
    """A sound file (made, or the game's own); with `cid`, it can be picked as that."""
    x, rate = sf.read(path)
    src = Path(os.path.relpath(path, PAGE.parent)).as_posix()
    extra = f'<div class="under"><span class="at">{html.escape(note)}</span>{{{{PICK}}}}</div>'
    return tile(cid or label, label, src, len(x) / rate, waveform_svg(x), slot_key, extra, cid is not None, wide)


def slot_block(key, title, what, who, fits, inner, none=True):
    button = f'<button class="none" data-slot="{key}">Nothing fits</button>' if none else ""
    return f"""
    <section class="slot" data-slot="{key}">
      <header><div><h3>{html.escape(title)}</h3><p>{what}</p></div>
        <div class="meta"><span class="who">{html.escape(who)}</span>{fits}{button}</div></header>
      {inner}
    </section>"""


def chosen_block(clips, waves):
    rows = []
    for title, what, numbers, files in CHOSEN:
        game = "".join(sound_tile(GAME_SOUNDS / f"{f}.ogg", f"in game: {f.split('/')[-1]}", "") for f in files)
        source = "".join(card(clips[n - 1], "", waves[n - 1], pick=False) for n in numbers)
        rows.append(f"""
    <section class="slot chosen"><header><div><h3>{html.escape(title)}</h3><p>{html.escape(what)}</p></div>
      <div class="meta"><span class="who">in the game now</span></div></header>
      <div class="clips">{game}{source}</div></section>""")
    return "<h2>Chosen</h2><p class=\"note\">Your picks, in the game now: the game's own files, then the clips they came from.</p>" + "".join(rows)


def next_block(clips, waves):
    rows = []
    for title, what, numbers, made in NEXT:
        made_tiles = "".join(sound_tile(MADE_DIR / f"{stem}.ogg", label, "", wide=stem.startswith("all_"))
                             for stem, label in made)
        source = "".join(card(clips[n - 1], "", waves[n - 1], pick=False) for n in numbers)
        rows.append(f"""
    <section class="slot chosen"><header><div><h3>{html.escape(title)}</h3><p>{html.escape(what)}</p></div>
      <div class="meta"><span class="who">going in next</span></div></header>
      <div class="clips">{made_tiles}{source}</div></section>""")
    return ("<h2>Picked, going in next</h2><p class=\"note\">Your latest picks, not in the game yet.</p>"
            + "".join(rows))


def rush_block(clips, waves):
    from make_rush_sounds import SWISHES, WAYS
    ways = "".join(sound_tile(MADE_DIR / f"rush_{way}.ogg", f"{way}: the whole rush", "rush", way, what, wide=True)
                   for way, what in WAYS.items())
    swishes = "".join(sound_tile(MADE_DIR / f"rush_swish{i}.ogg", f"swish {i}", "rush", note=f"from {name}")
                      for i, (name, _) in enumerate(SWISHES, 1))
    sources = "".join(card(clips[n - 1], "", waves[n - 1], pick=False) for n in RUSH_SOURCES["b"])
    return slot_block("rush", "Accelerated Rush (Z)",
                      "Your version B as 9 swishes, one per dash (one every 0.1 s): the end of #54, #55 and #56 take "
                      "turns, each cut short and shaped to swell and die away within its dash, so all 9 are heard. "
                      "<b>Pick a way:</b> plain, or rising a little each dash.",
                      "Everyone near", "", f'<div class="clips">{ways}{swishes}{sources}</div>')


def miss_block():
    from make_miss_sounds import MISS_DB, OPTIONS_INFO
    tiles = "".join(sound_tile(MADE_DIR / f"miss_{key}.ogg", f"{key.upper()}: {name}", "miss", f"miss {key.upper()}",
                               what) for key, name, what in OPTIONS_INFO)
    return slot_block("miss", "A strike that misses (left click)",
                      f"Made by me, for a Rapid Strike that hits nothing (one that lands plays its hit). Small and "
                      f"quiet: under a fifth of a second, {MISS_DB:g} dB under the hits, since one can come every 0.2 s.",
                      "Everyone near", "", f'<div class="clips">{tiles}</div>')


def v_loop_block(clips, waves):
    tiles = "".join(
        sound_tile(MADE_DIR / f"all_{key}.ogg", f"{title}: all of V", "reset_loop", f"V loop: {title}", what, wide=True)
        + sound_tile(MADE_DIR / f"loop_{key}.ogg", "the loop, once round", "reset_loop")
        for key, title, what in [
            ("v", "from its start", "As you asked: from the start, without its last part. It gets darker as it goes, "
                                    "so it brightens again each time round."),
            ("v_mid", "its middle", "Only its middle (1 s), whose ends are much more alike: a smoother loop."),
        ])
    source = card(clips[24 - 1], "", waves[24 - 1], pick=False)
    return slot_block("reset_loop", "During Universe Reset (V)",
                      "#24, going round and round under the 12 s. All of V: #5 as it starts, the loop, the clock's 6 "
                      "cracks, then #53 and the shattering clock at the reset. <b>Pick a loop.</b>",
                      "Everyone near", "", f'<div class="clips">{tiles}{source}</div>')


def build_page(clips, picked, waves, source_name):
    blocks = [chosen_block(clips, waves), next_block(clips, waves), "<h2>Still to pick</h2>"]
    for s, (key, title, what, who, (low, high), _) in enumerate(SLOTS):
        if key in DECIDED:
            continue
        if key == "rush":
            blocks.append(rush_block(clips, waves))
            continue
        cards = "".join(card(clips[c], key, waves[c]) for c in picked[s])
        blocks.append(slot_block(key, title, html.escape(what), who, f'<span class="fits">{low:g}-{high:g}s suits it</span>',
                                 f'<div class="clips">{cards}</div>'))
    blocks += [miss_block(), v_loop_block(clips, waves)]
    shown = {c for s, cs in picked.items() if SLOTS[s][0] not in DECIDED | MADE for c in cs}  # in a slot shown above
    shown |= {n - 1 for _, _, numbers, _ in CHOSEN + NEXT for n in numbers}
    shown |= {n - 1 for numbers in RUSH_SOURCES.values() for n in numbers}
    shown.add(24 - 1)
    left = [c for c in range(len(clips)) if c not in shown]
    open_slots = [(key, title) for key, title, *_ in SLOTS if key not in DECIDED | MADE]
    options = "".join(f'<option value="{key}">{html.escape(title)}</option>' for key, title in open_slots)
    use = f'<select class="use"><option value="">Use for...</option>{options}</select>' if open_slots else ""
    left_cards = "".join(
        card(clips[c], "", waves[c]).replace('<button class="pick" title="use this here">Pick</button>', use)
        for c in left)
    every = "".join(f'<a href="#" class="jump" data-n="{c["n"]}">#{c["n"]}</a>' for c in clips)
    body = "".join(blocks) + f"""
    <h2>Leftovers</h2>
    <p class="note">Clips nothing uses.</p>
    <section class="slot leftovers"><div class="clips">{left_cards or '<p class="note">None: every clip is used above.</p>'}</div></section>
    <p class="note">All {len(clips)} clips, in the order they come in your file: {every}</p>"""
    lead = (f"{len(clips)} clips cut from <b>{html.escape(source_name)}</b>, each played at the game's effect "
            f"loudness so they compare fairly. Every clip is on this page: chosen, picked, or in Leftovers.")
    PAGE.write_text(TEMPLATE.replace("{{LEAD}}", lead).replace("{{BODY}}", body), encoding="utf-8")


TEMPLATE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Made in Heaven: pick the sounds</title>
<style>
  :root { --bg: #0f1418; --panel: #172026; --panel-hi: #1f2c33; --line: #2c3d46; --text: #e8f3f1;
          --muted: #93aaa8; --mint: #8fe3cf; --mint-hi: #b8f5e6; --pink: #f08ac0; --gold: #e6c35a; }
  * { box-sizing: border-box; }
  body { margin: 0; background: var(--bg); color: var(--text); font: 15px/1.45 "Segoe UI", system-ui, sans-serif; }
  main { max-width: 1150px; margin: 0 auto; padding: 32px 24px 220px; }
  h1 { margin: 0 0 6px; font-size: 28px; } h1 span { color: var(--mint); }
  .lead, .note { color: var(--muted); margin: 6px 0 14px; }
  .how { background: var(--panel); border: 1px solid var(--line); border-radius: 10px; padding: 10px 14px; margin: 14px 0 22px; }
  .how b { color: var(--mint); }
  h2 { margin: 44px 0 4px; font-size: 20px; border-bottom: 2px solid var(--pink); padding-bottom: 6px; }
  .slot { background: var(--panel); border: 1px solid var(--line); border-radius: 12px; padding: 16px 18px; margin: 14px 0; }
  .slot.done { border-color: var(--mint); } .slot.nothing { opacity: .55; }
  .slot header { display: flex; justify-content: space-between; gap: 16px; align-items: flex-start; }
  h3 { margin: 0; font-size: 17px; } .slot p { margin: 4px 0 0; color: var(--muted); font-size: 14px; }
  .meta { display: flex; gap: 8px; align-items: center; flex-shrink: 0; flex-wrap: wrap; justify-content: flex-end; }
  .who, .fits { font-size: 12px; padding: 3px 9px; border-radius: 99px; background: var(--panel-hi); }
  .who { color: var(--mint); } .fits { color: var(--gold); }
  button, select { font: inherit; color: inherit; cursor: pointer; }
  .none { background: var(--panel-hi); border: 1px solid var(--line); border-radius: 8px; padding: 5px 10px; font-size: 13px; }
  .none.on { background: #4a2a3a; border-color: var(--pink); }
  .chosen { border-color: #3d6b5f; }
  h4 { margin: 16px 0 0; font-size: 15px; color: var(--mint); }
  .clip.wide { grid-column: span 2; }
  .clips { display: grid; grid-template-columns: repeat(auto-fill, minmax(190px, 1fr)); gap: 10px; margin-top: 14px; }
  .clip { background: var(--panel-hi); border: 1px solid var(--line); border-radius: 9px; overflow: hidden; }
  .clip.picked { border-color: var(--mint); box-shadow: 0 0 0 1px var(--mint) inset; }
  .clip.flash { animation: flash 1.2s; } @keyframes flash { 0%,60% { border-color: var(--gold); box-shadow: 0 0 0 2px var(--gold); } }
  .play { position: relative; display: block; width: 100%; text-align: left; background: none; border: 0; padding: 9px 10px 6px; }
  .play:hover { background: #26363e; }
  .num { font-weight: 700; font-size: 15px; } .len { float: right; color: var(--muted); font-size: 12px; }
  .play svg { display: block; width: 100%; height: 38px; margin-top: 6px; fill: var(--muted); }
  .clip.playing svg { fill: var(--mint-hi); }
  .progress { position: absolute; left: 0; bottom: 0; height: 3px; width: 0; background: var(--mint-hi); }
  .under { display: flex; justify-content: space-between; align-items: center; padding: 2px 10px 0; font-size: 12px; color: var(--muted); }
  .pick { background: var(--panel); border: 1px solid var(--line); border-radius: 6px; padding: 2px 10px; font-size: 12px; }
  .clip.picked .pick { background: var(--mint); color: #062019; border-color: var(--mint); font-weight: 700; }
  .use { background: var(--panel); border: 1px solid var(--line); border-radius: 6px; font-size: 12px; max-width: 120px; }
  .hears { padding: 3px 10px 8px; font-size: 11px; color: #6f8785; }
  .jump { color: var(--mint); margin: 0 4px; text-decoration: none; }
  #tray { position: fixed; left: 0; right: 0; bottom: 0; background: #0b0f12ee; border-top: 1px solid var(--line);
          padding: 10px 24px; backdrop-filter: blur(4px); }
  #tray .row { max-width: 1150px; margin: 0 auto; display: flex; gap: 12px; align-items: flex-start; }
  #summary { flex: 1; margin: 0; white-space: pre-wrap; font: 13px/1.4 Consolas, monospace; max-height: 130px; overflow: auto; color: var(--mint-hi); }
  .act { background: var(--pink); color: #1a0812; border: 0; border-radius: 8px; padding: 8px 14px; font-weight: 700; }
  .act.quiet { background: var(--panel-hi); color: var(--text); border: 1px solid var(--line); font-weight: 600; }
</style>
</head>
<body>
<main>
  <h1>Made in Heaven: <span>pick the sounds</span></h1>
  <p class="lead">{{LEAD}}</p>
  <div class="how">Click a clip to hear it. <b>Pick</b> the ones you want for each slot (pick several and the game
  alternates them, never the same one twice in a row). <b>Nothing fits</b> marks a slot to leave for now. Your picks
  build the list at the bottom (kept if you reload): <b>Copy</b> it and paste it to me. The small grey words under a
  clip are what the listening model thinks it suits.</div>
  {{BODY}}
</main>
<div id="tray"><div class="row"><pre id="summary"></pre>
  <button class="act" id="copy">Copy my picks</button><button class="act quiet" id="stop">&#9632; Stop</button>
  <button class="act quiet" id="clear">Clear</button></div></div>
<script>
  const slots = [...document.querySelectorAll(".slot[data-slot]")].map(s => [s.dataset.slot, s.querySelector("h3").textContent]);
  const state = JSON.parse(localStorage.getItem("mih-picks") || "{}");  // slot -> {picks: ["#12", "version A"...], none}
  for (const key in state) {  // drop slots that are decided or gone; picks saved as bare clip numbers become "#n"
    if (!slots.some(([k]) => k === key)) { delete state[key]; continue; }
    state[key].picks = state[key].picks.map(n => typeof n === "number" ? "#" + n : n);
  }
  let audio = null, playingCard = null;

  function stop() {
    if (audio) { audio.pause(); audio = null; }
    if (playingCard) { playingCard.classList.remove("playing"); playingCard.querySelector(".progress").style.width = "0"; }
    playingCard = null;
  }
  function play(clip) {
    stop();
    const button = clip.querySelector(".play");
    audio = new Audio(button.dataset.src);
    playingCard = clip; clip.classList.add("playing");
    const bar = clip.querySelector(".progress"), mine = audio;
    audio.addEventListener("timeupdate", () => { bar.style.width = (100 * mine.currentTime / (mine.duration || 1)) + "%"; });
    audio.addEventListener("ended", () => { if (audio === mine) stop(); });
    audio.play();
  }
  function slotState(key) { return state[key] || (state[key] = { picks: [], none: false }); }
  function render() {
    for (const clip of document.querySelectorAll(".clip")) {
      const key = clip.dataset.slot;
      clip.classList.toggle("picked", !!key && slotState(key).picks.includes(clip.dataset.id));
    }
    for (const [key] of slots) {
      const s = slotState(key), section = document.querySelector(`.slot[data-slot="${key}"]`);
      section.classList.toggle("done", s.picks.length > 0);
      section.classList.toggle("nothing", s.none);
      section.querySelector(".none").classList.toggle("on", s.none);
    }
    const lines = slots.map(([key, title]) => {
      const s = slotState(key);
      return `${title}: ` + (s.none ? "nothing fits" : s.picks.length ? s.picks.join(", ") : "-");
    });
    document.getElementById("summary").textContent = "My picks:\\n" + lines.join("\\n");
    localStorage.setItem("mih-picks", JSON.stringify(state));
  }
  function togglePick(key, n) {
    const s = slotState(key), i = s.picks.indexOf(n);
    if (i >= 0) s.picks.splice(i, 1); else { s.picks.push(n); s.none = false; }
    render();
  }
  document.addEventListener("click", e => {
    const playButton = e.target.closest(".play");
    if (playButton) { const clip = playButton.closest(".clip"); playingCard === clip ? stop() : play(clip); return; }
    const pick = e.target.closest(".pick");
    if (pick) { const clip = pick.closest(".clip"); togglePick(clip.dataset.slot, clip.dataset.id); return; }
    const none = e.target.closest(".none");
    if (none) { const s = slotState(none.dataset.slot); s.none = !s.none; if (s.none) s.picks = []; render(); return; }
    const jump = e.target.closest(".jump");
    if (jump) {
      e.preventDefault();
      const clip = document.querySelector(`.clip[data-n="${jump.dataset.n}"]`);
      clip.scrollIntoView({ behavior: "smooth", block: "center" });
      clip.classList.remove("flash"); void clip.offsetWidth; clip.classList.add("flash");
    }
  });
  document.addEventListener("change", e => {
    if (!e.target.classList.contains("use")) return;
    const key = e.target.value, n = e.target.closest(".clip").dataset.id;
    if (key && !slotState(key).picks.includes(n)) togglePick(key, n);
    e.target.value = "";
  });
  document.getElementById("stop").addEventListener("click", stop);
  document.getElementById("clear").addEventListener("click", () => {
    if (confirm("Clear every pick?")) { for (const k in state) delete state[k]; render(); }
  });
  document.getElementById("copy").addEventListener("click", async () => {
    const text = document.getElementById("summary").textContent;
    try { await navigator.clipboard.writeText(text); } catch {
      const area = document.createElement("textarea"); area.value = text; document.body.append(area);
      area.select(); document.execCommand("copy"); area.remove();
    }
    const b = document.getElementById("copy"); b.textContent = "Copied!"; setTimeout(() => b.textContent = "Copy my picks", 1500);
  });
  render();
</script>
</body>
</html>
"""


def make_sounds():
    """The made candidates and previews the page plays (the cracks are in the game now: make_crack_sounds writes them
    there, so it isn't run here)."""
    import make_loop_sounds
    import make_miss_sounds
    import make_rush_sounds
    make_rush_sounds.main()
    make_miss_sounds.main()
    make_loop_sounds.main()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("source", nargs="?", default=str(SOURCE))
    parser.add_argument("--open", action="store_true")
    parser.add_argument("--cuts-only", action="store_true", help="print the cuts and stop (no model)")
    parser.add_argument("--page-only", action="store_true",
                        help="rebuild the page and the made sounds from the last run's clips and slots (no model)")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    source = Path(args.source)
    x = load_mono(source)
    if args.page_only:
        make_sounds()
        data = json.loads((OUT_DIR / "candidates.json").read_text(encoding="utf-8"))
        clips = data["clips"]
        waves = [waveform_svg(clip_audio(x, c["start"], c["end"])) for c in clips]
        picked = {s: [n - 1 for n in data["slots"].get(slot[0], [])] for s, slot in enumerate(SLOTS)}
        build_page(clips, picked, waves, source.name)
        print(f"wrote {PAGE}")
        if args.open:
            webbrowser.open(PAGE.as_uri())
        return
    spans = cut(x, SR)
    for i, (a, b) in enumerate(spans, 1):
        print(f"#{i:>2} {stamp(a)}-{stamp(b)}  {b - a:5.2f}s")
    print(f"{len(spans)} clips")
    if args.cuts_only:
        return

    (OUT_DIR / "clips").mkdir(parents=True, exist_ok=True)
    for old in (OUT_DIR / "clips").glob("*.ogg"):
        old.unlink()
    segs, clips48 = [], []
    for i, (a, b) in enumerate(spans, 1):
        seg = clip_audio(x, a, b)
        sf.write(OUT_DIR / "clips" / f"{i:02d}.ogg", seg, SR, format="OGG", subtype="VORBIS")
        segs.append(seg)
        clips48.append(resample_poly(seg, 160, 147).astype(np.float32))  # 44.1 -> 48 kHz for CLAP

    make_sounds()

    sims, owner, audio = clap_scores(clips48)
    alike = audio @ audio.T
    lengths = np.array([b - a for a, b in spans])
    scores = slot_scores(sims, owner, lengths)
    taken = ({n - 1 for _, _, numbers, _ in CHOSEN + NEXT for n in numbers}
             | {n - 1 for ns in RUSH_SOURCES.values() for n in ns})
    picked = assign(scores, taken)

    names = [slot[0] for slot in SLOTS]
    clips = []
    for i, (a, b) in enumerate(spans):
        top = [names[s] for s in np.argsort(-scores[i])[:3]]
        twins = [int(j) + 1 for j in np.argsort(-alike[i]) if j != i and alike[i, j] >= TWIN][:3]
        clips.append({"n": i + 1, "start": round(a, 3), "end": round(b, 3), "length": round(b - a, 3), "top": top,
                      "twins": twins,
                      "scores": {names[s]: round(float(scores[i, s]), 2) for s in range(len(SLOTS))}})
    (OUT_DIR / "candidates.json").write_text(json.dumps({
        "source": source.relative_to(ROOT).as_posix() if source.is_relative_to(ROOT) else str(source),
        "clips": clips, "slots": {names[s]: [clips[c]["n"] for c in cs] for s, cs in picked.items()}},
        indent=1), encoding="utf-8")
    sheet(clips, x, OUT_DIR / "sheet.png")
    build_page(clips, picked, [waveform_svg(s) for s in segs], source.name)

    for s, cs in picked.items():
        print(f"{names[s]:>12}: " + ", ".join(f"#{c + 1} ({scores[c, s]:.2f})" for c in cs))
    used = {c for cs in picked.values() for c in cs} | taken
    print(f"leftovers: {', '.join(f'#{c + 1}' for c in range(len(clips)) if c not in used) or 'none'}")
    print(f"wrote {PAGE}")
    if args.open:
        webbrowser.open(PAGE.as_uri())


if __name__ == "__main__":
    main()
