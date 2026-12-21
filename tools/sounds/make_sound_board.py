"""Builds previews/sounds/index.html: a page to listen to every mod sound, exactly as the game plays it.

It reads sounds.json, so it always shows the sounds the game has. Takes that share a subtitle are one
group (e.g. the three summon voices). Each group has a "Play like the game" button (a random take,
never the same one twice in a row), and the page has a "Summon" button that plays a voice and an
effect together, as pressing G does.

Run from the repo root:  python tools/sounds/make_sound_board.py   (add --open to open it)
"""
import html
import json
import sys
import webbrowser
from pathlib import Path

import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parents[2]
NAMESPACE = "craftingrequiem"
ASSETS = ROOT / "src/main/resources/assets" / NAMESPACE
SOUNDS_JSON = ASSETS / "sounds.json"
OUT = ROOT / "previews" / "sounds" / "index.html"
BARS = 90

# group (subtitle without its prefix) -> (title, what it is, who hears it, labels for its takes)
GROUPS = {
    "king_crimson.chop": ("Chop swing", "Left click (empty hand): King Crimson's chop. A fast swipe, not a punch.",
                          "Everyone nearby", None),
    "king_crimson.chop_hit": ("Chop hit", "The chop landing on a target.", "Everyone nearby", None),
    "stand.block": ("Block (guard up)", "Right click (empty hand): the guard going up.", "Everyone nearby", None),
    "stand.block_hit": ("Block hit", "A hit absorbed by the guard.", "Everyone nearby", None),
    "stand.guard_break": ("Guard break", "A block breaker (like Donut Punch) smashing through the guard.",
                          "Everyone nearby", None),
    "king_crimson.summon_voice": ("Summon voice", "You calling King Crimson out (G).",
                                  "Everyone nearby", None),
    "king_crimson.summon_effect": ("Summon effect", "King Crimson coming out, at the same moment as the voice.",
                                   "Stand users only", None),
    "king_crimson.unsummon_effect": ("Unsummon effect", "King Crimson going back in (G again).",
                                     "Stand users only", ["recording", "deeper", "higher", "echo"]),
    "king_crimson.time_skip_effect": ("Time Skip", "X: the user blinks a few blocks; plays where they land.",
                                      "Stand users only", ["cleaned (end click cut off)", "cleaned"]),
    "king_crimson.time_erase_user_effect": ("Time Erase (user)", "V: the long effect under the shout (a summon voice); "
                                            "always plays to its end.", "the King Crimson user only", None),
    "king_crimson.time_erase_end_effect": ("Time Erase ending", "When Time Erase ends, with the pink flash.",
                                           "other Stand users near it", None),
}
SECTIONS = [
    ("Shared Stand sounds", "Every Stand uses these. Synthesized by tools/sounds/make_stand_sounds.py.", "stand."),
    ("King Crimson", "Summon and unsummon: your recordings, via tools/sounds/import_user_sounds.py. "
                     "Chop: synthesized by tools/sounds/make_stand_sounds.py.", "king_crimson."),
]


def groups_from_sounds_json():
    """group name -> list of sound ids ("ns:path"), in sounds.json order."""
    groups = {}
    for event, entry in json.loads(SOUNDS_JSON.read_text(encoding="utf-8")).items():
        group = entry.get("subtitle", event).removeprefix(f"subtitles.{NAMESPACE}.")
        for sound in entry["sounds"]:
            groups.setdefault(group, []).append(sound["name"] if isinstance(sound, dict) else sound)
    return groups


def sound_file(sound_id):
    namespace, path = sound_id.split(":", 1)
    return ROOT / "src/main/resources/assets" / namespace / "sounds" / f"{path}.ogg"


def waveform_svg(samples):
    chunks = np.array_split(np.abs(samples), BARS)
    peaks = np.array([c.max() if len(c) else 0 for c in chunks])
    peaks = peaks / max(peaks.max(), 1e-9)
    bars = "".join(f'<rect x="{i * 3}" y="{20 - 19 * p:.1f}" width="2" height="{max(38 * p, 1):.1f}" rx="1"/>'
                   for i, p in enumerate(peaks))
    return f'<svg viewBox="0 0 {BARS * 3} 40" preserveAspectRatio="none">{bars}</svg>'


def take_card(sound_id, label, group_key, index):
    path = sound_file(sound_id)
    samples, rate = sf.read(path)
    src = Path("../..", path.relative_to(ROOT)).as_posix()
    name = sound_id.split("/")[-1]
    extra = f" · {html.escape(label)}" if label else ""
    return (f'<button class="take" data-group="{group_key}" data-index="{index}" data-src="{html.escape(src)}">'
            f'<span class="take-name">{html.escape(name)}{extra}</span>'
            f'<span class="take-len">{len(samples) / rate:.2f}s</span>{waveform_svg(samples)}'
            f'<span class="progress"></span></button>')


def group_block(group_key, sound_ids):
    title, what, who, labels = GROUPS.get(group_key, (group_key, "", "", None))
    takes = "".join(take_card(s, labels[i] if labels and i < len(labels) else None, group_key, i)
                    for i, s in enumerate(sound_ids))
    plural = "take" if len(sound_ids) == 1 else "takes"
    return f"""
    <section class="group">
      <header>
        <div>
          <h3>{html.escape(title)} <code>{NAMESPACE}:{html.escape(group_key)}</code></h3>
          <p>{html.escape(what)}</p>
        </div>
        <div class="meta">
          <span class="who">{html.escape(who)}</span>
          <span class="count">{len(sound_ids)} {plural}</span>
          <button class="random" data-group="{group_key}">&#9654; Play like the game</button>
        </div>
      </header>
      <div class="takes">{takes}</div>
    </section>"""


def build():
    groups = groups_from_sounds_json()
    body = []
    for title, note, prefix in SECTIONS:
        keys = [k for k in groups if k.startswith(prefix)]
        if not keys:
            continue
        summon = ""
        if "king_crimson.summon_voice" in keys and "king_crimson.summon_effect" in keys:
            summon = ('<button class="summon" data-voice="king_crimson.summon_voice" '
                      'data-effect="king_crimson.summon_effect">&#9654; Summon: voice + effect together, '
                      'like pressing G</button>')
        body.append(f'<h2>{html.escape(title)}</h2><p class="note">{html.escape(note)}</p>{summon}')
        body.extend(group_block(k, groups[k]) for k in keys)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(PAGE.replace("{{BODY}}", "".join(body)), encoding="utf-8")
    return OUT


PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Crafting Requiem sounds</title>
<style>
  :root {
    --bg: #14101a; --panel: #1f1828; --panel-hi: #2a2036; --line: #3a2e4a;
    --text: #ece6f4; --muted: #a99bbd; --crimson: #c8243c; --crimson-hi: #e8435a; --green: #4ac454;
  }
  * { box-sizing: border-box; }
  body { margin: 0; background: var(--bg); color: var(--text);
         font: 15px/1.45 "Segoe UI", system-ui, sans-serif; }
  main { max-width: 1100px; margin: 0 auto; padding: 32px 24px 64px; }
  h1 { margin: 0 0 4px; font-size: 28px; letter-spacing: .5px; }
  h1 span { color: var(--crimson-hi); }
  .lead { color: var(--muted); margin: 0 0 8px; }
  h2 { margin: 40px 0 2px; font-size: 20px; border-bottom: 2px solid var(--crimson); padding-bottom: 6px; }
  .note { color: var(--muted); margin: 6px 0 14px; font-size: 13px; }
  .group { background: var(--panel); border: 1px solid var(--line); border-radius: 12px;
           padding: 16px 18px; margin: 14px 0; }
  .group header { display: flex; justify-content: space-between; gap: 16px; align-items: flex-start; }
  h3 { margin: 0; font-size: 17px; }
  h3 code { font-size: 12px; color: var(--muted); font-weight: normal; margin-left: 6px; }
  .group p { margin: 4px 0 0; color: var(--muted); font-size: 14px; }
  .meta { display: flex; gap: 10px; align-items: center; flex-shrink: 0; }
  .who { font-size: 12px; padding: 3px 9px; border-radius: 99px; background: var(--panel-hi); color: var(--green); }
  .count { font-size: 12px; color: var(--muted); }
  button { font: inherit; color: inherit; cursor: pointer; }
  .random, .summon, .stop { background: var(--crimson); border: 0; border-radius: 8px; padding: 7px 12px;
                            font-weight: 600; }
  .random:hover, .summon:hover, .stop:hover { background: var(--crimson-hi); }
  .summon { display: block; width: 100%; padding: 12px; font-size: 16px; margin: 4px 0 8px; }
  .stop { position: fixed; right: 20px; bottom: 20px; box-shadow: 0 4px 16px #0008; }
  .takes { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 10px; margin-top: 14px; }
  .take { position: relative; overflow: hidden; text-align: left; background: var(--panel-hi);
          border: 1px solid var(--line); border-radius: 9px; padding: 9px 10px 8px; }
  .take:hover { border-color: var(--crimson); }
  .take.playing { border-color: var(--crimson-hi); box-shadow: 0 0 0 1px var(--crimson-hi) inset; }
  .take-name { font-weight: 600; font-size: 14px; }
  .take-len { float: right; color: var(--muted); font-size: 12px; }
  .take svg { display: block; width: 100%; height: 40px; margin-top: 6px; fill: var(--muted); }
  .take.playing svg { fill: var(--crimson-hi); }
  .progress { position: absolute; left: 0; bottom: 0; height: 3px; width: 0; background: var(--crimson-hi); }
  .last-pick { color: var(--muted); font-size: 12px; margin-top: 8px; min-height: 1em; }
</style>
</head>
<body>
<main>
  <h1>Crafting Requiem <span>sounds</span></h1>
  <p class="lead">Every sound in the mod, played from the exact files the game uses, so the levels are the
  in-game levels. Click a take to hear it. <b>Play like the game</b> picks a random take, never the same
  one twice in a row.</p>
  {{BODY}}
</main>
<button class="stop" id="stop">&#9632; Stop all</button>
<script>
  const playing = new Set();
  const lastPick = {};

  function stopAll() {
    for (const a of playing) { a.pause(); a.currentTime = 0; a._card?.classList.remove("playing"); }
    playing.clear();
  }

  function play(card, alongside = false) {
    if (!alongside) stopAll();
    const audio = new Audio(card.dataset.src);
    audio._card = card;
    const bar = card.querySelector(".progress");
    card.classList.add("playing");
    audio.addEventListener("timeupdate", () => {
      bar.style.width = (100 * audio.currentTime / (audio.duration || 1)) + "%";
    });
    audio.addEventListener("ended", () => {
      card.classList.remove("playing"); bar.style.width = "0"; playing.delete(audio);
    });
    playing.add(audio);
    audio.play();
  }

  // the same rule as SoundTakes.pick in the mod: random, but never the take played last time
  function pick(group) {
    const cards = [...document.querySelectorAll(`.take[data-group="${group}"]`)];
    let i;
    if (cards.length === 1) i = 0;
    else if (lastPick[group] === undefined) i = Math.floor(Math.random() * cards.length);
    else { i = Math.floor(Math.random() * (cards.length - 1)); if (i >= lastPick[group]) i++; }
    lastPick[group] = i;
    return cards[i];
  }

  document.addEventListener("click", e => {
    const take = e.target.closest(".take");
    if (take) { lastPick[take.dataset.group] = Number(take.dataset.index); play(take); return; }
    const random = e.target.closest(".random");
    if (random) { play(pick(random.dataset.group)); return; }
    const summon = e.target.closest(".summon");
    if (summon) { stopAll(); play(pick(summon.dataset.voice), true); play(pick(summon.dataset.effect), true); }
  });
  document.getElementById("stop").addEventListener("click", stopAll);
</script>
</body>
</html>
"""


if __name__ == "__main__":
    page = build()
    print(f"wrote {page.relative_to(ROOT)}")
    if "--open" in sys.argv:
        webbrowser.open(page.as_uri())
