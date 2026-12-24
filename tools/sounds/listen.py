"""Listens to audio files for Claude, who can't hear: cuts each into separate sounds at the silences, transcribes the
speech (Whisper) and scores every sound against descriptions of the sounds a Stand needs (CLAP, a model that rates how
well a sound matches a sentence), then prints a table and writes previews/sounds/listen.json.

Run from the repo root:
    python tools/sounds/listen.py audio/made_in_heaven/clip.mp3 [more files...] [--slots made_in_heaven] [--whole]

--whole keeps each file as one sound (no cutting). Models download on first use (about 1 GB) and run on the GPU if
there is one. Needs torch, transformers, soundfile, numpy, scipy.
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "previews" / "sounds" / "listen.json"

CLAP_MODEL = "laion/clap-htsat-unfused"
WHISPER_MODEL = "openai/whisper-small"

SILENCE_DB = -40.0   # quieter than this, relative to the file's loudest 10 ms, is a gap
MIN_GAP = 0.12       # seconds of quiet that split two sounds
MIN_SOUND = 0.06     # seconds: shorter bits are dropped
PAD = 0.03           # seconds kept on each side of a sound

# What each Stand's empty sound slots should sound like, for CLAP. A few wordings per slot; a sound's score for a slot
# is its best match among them.
SLOTS = {
    "made_in_heaven": {
        "speech": ["a man speaking", "a man shouting a short phrase", "a voice saying a name"],
        "unsummon": ["a magical whoosh fading away", "a sound disappearing into the distance", "a soft wind fading out"],
        "strike_hit": ["a fast punch hitting a body", "a quick hard impact", "a sharp hit sound effect"],
        "strike_swing": ["a fast swing through the air", "a quick swoosh", "a short air whoosh"],
        "finisher_slam": ["a heavy punch with a deep boom", "a powerful slam impact", "a huge hit with a bass thump"],
        "rush_dash": ["a very fast whoosh of light", "a laser zooming past", "a fast streak of air going by"],
        "world_start": ["time speeding up", "a magical power activating", "a rising whoosh building up"],
        "world_clock": ["a clock ticking very fast", "rapid mechanical ticking", "a ticking watch"],
        "reset_start": ["a powerful magical activation", "a deep rumble building up", "a cosmic whoosh"],
        "reset_flash": ["a huge bright flash boom", "an explosion of light with a shimmer", "a deep cinematic impact"],
        "glass_crack": ["glass cracking", "ice cracking", "a crack spreading across glass"],
        "glass_shatter": ["glass shattering", "a window breaking into pieces", "breaking glass falling"],
        "afterimage": ["a quick whoosh dodge", "a fast blur of movement", "a short swish"],
    },
}


def load(path, rate):
    x, sr = sf.read(path, always_2d=True)
    x = x.mean(axis=1)
    if sr != rate:
        g = np.gcd(sr, rate)
        x = resample_poly(x, rate // g, sr // g)
    return x


def cut(x, rate):
    """(start, end) seconds of each sound between the gaps."""
    frame = int(0.01 * rate)
    n = len(x) // frame
    if n == 0:
        return [(0.0, len(x) / rate)]
    db = 20 * np.log10(np.sqrt(np.mean(x[:n * frame].reshape(n, frame) ** 2, axis=1)) + 1e-12)
    on = db > db.max() + SILENCE_DB
    sounds, start, quiet = [], None, 0
    for i, loud in enumerate(on):
        if loud:
            if start is None:
                start = i
            quiet = 0
        elif start is not None:
            quiet += 1
            if quiet * 0.01 >= MIN_GAP:
                sounds.append((start, i - quiet + 1))
                start, quiet = None, 0
    if start is not None:
        sounds.append((start, n))
    out = []
    for a, b in sounds:
        if (b - a) * 0.01 >= MIN_SOUND:
            out.append((max(0.0, a * 0.01 - PAD), min(len(x) / rate, b * 0.01 + PAD)))
    return out


def describe(x, rate):
    """Plain measurements: loudness, brightness, how sharp its start is, how noisy it is."""
    peak = np.abs(x).max() + 1e-12
    rms_db = 20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-12)
    spec = np.abs(np.fft.rfft(x * np.hanning(len(x)))) ** 2
    f = np.fft.rfftfreq(len(x), 1 / rate)
    centroid = float((f * spec).sum() / (spec.sum() + 1e-20))
    flatness = float(np.exp(np.mean(np.log(spec + 1e-20))) / (np.mean(spec) + 1e-20))
    attack = int(np.argmax(np.abs(x) > 0.5 * peak)) / rate
    return {"rms_db": round(float(rms_db), 1), "brightness_hz": round(centroid), "noisiness": round(flatness, 3),
            "attack_s": round(attack, 3)}


def embedding(features):
    """CLAP's projected embedding: a tensor in transformers 4, the pooled output in 5."""
    return features if hasattr(features, "norm") else features.pooler_output


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("files", nargs="+")
    parser.add_argument("--slots", default="made_in_heaven")
    parser.add_argument("--whole", action="store_true")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")  # Whisper may write Japanese; Windows' console code page can't

    import torch
    from transformers import ClapModel, ClapProcessor, pipeline

    device = "cuda" if torch.cuda.is_available() else "cpu"
    clap = ClapModel.from_pretrained(CLAP_MODEL).to(device).eval()
    clap_in = ClapProcessor.from_pretrained(CLAP_MODEL)
    asr = pipeline("automatic-speech-recognition", model=WHISPER_MODEL, device=0 if device == "cuda" else -1)

    slots = SLOTS[args.slots]
    texts = [t for wordings in slots.values() for t in wordings]
    with torch.no_grad():
        t_in = clap_in(text=texts, return_tensors="pt", padding=True).to(device)
        t_emb = embedding(clap.get_text_features(**t_in))
        t_emb = t_emb / t_emb.norm(dim=-1, keepdim=True)

    results = []
    for path in args.files:
        x48 = load(path, 48000)
        parts = [(0.0, len(x48) / 48000)] if args.whole else cut(x48, 48000)
        for k, (a, b) in enumerate(parts):
            seg = x48[int(a * 48000):int(b * 48000)]
            with torch.no_grad():
                try:
                    a_in = clap_in(audio=[seg], sampling_rate=48000, return_tensors="pt")
                except TypeError:
                    a_in = clap_in(audios=[seg], sampling_rate=48000, return_tensors="pt")
                a_emb = embedding(clap.get_audio_features(**{k2: v.to(device) for k2, v in a_in.items()}))
                a_emb = a_emb / a_emb.norm(dim=-1, keepdim=True)
                sims = (a_emb @ t_emb.T)[0].cpu().numpy()
            scores, i = {}, 0
            for slot, wordings in slots.items():
                scores[slot] = round(float(sims[i:i + len(wordings)].max()), 3)
                i += len(wordings)
            best = sorted(scores, key=scores.get, reverse=True)
            entry = {"file": str(Path(path).name), "sound": k + 1, "start": round(a, 2), "end": round(b, 2),
                     "length": round(b - a, 2), **describe(seg, 48000), "best": best[:3], "scores": scores}
            if best[0] == "speech" or scores["speech"] > 0.3:
                seg16 = resample_poly(seg, 1, 3)
                entry["words"] = asr({"raw": seg16.astype(np.float32), "sampling_rate": 16000})["text"].strip()
            results.append(entry)
            words = f'  "{entry["words"]}"' if "words" in entry else ""
            print(f'{entry["file"]} #{k + 1:>2} {a:6.2f}-{b:6.2f}s  {", ".join(f"{s} {scores[s]:.2f}" for s in best[:3])}{words}')
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(results, indent=2), encoding="utf-8")
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
