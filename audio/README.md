# Audio inbox

Each Stand has its own folder here, named after the Stand: `audio/king_crimson/`, and later `audio/star_platinum/` and so on. Drop the files into the Stand's folder, then tell Claude what each one is for. The easiest way is to name each file after what it's for and number the takes, e.g. `time_skip1.mp3`, `time_skip2.mp3`.

- **Formats:** `.mp3`, `.wav`, `.ogg` or `.flac`. Not `.m4a`/`.mp4`: convert those first, or ask.
- **What happens:** Claude converts each file to the format Minecraft needs (mono `.ogg`, trimmed, at the same loudness as the rest), puts the result in `src/main/resources/assets/craftingrequiem/sounds/<stand>/`, and hooks it up in the mod.
- **GitHub:** the files you drop here are never uploaded (this folder is git-ignored except this README). The converted sounds in the mod's assets **are** committed, so they end up in the public repo.

## King Crimson (`audio/king_crimson/`)

- **Done:** summon voice (3 takes), summon effect (4), unsummon effect (1 recording + 3 variations), Time Skip (2; take 1 has its last 20% cut off, which held a stray click), Time Erase: the user's long effect (`time_erase_affectuser`, whole, its middle 4 dB louder and 0.325 s of it looped once: 9.5 s) and the ending effect for other Stand users (`time_erase_affectotherstands`, cut to 2.5 s). Time Erase's shout is one of the 3 summon voices. Epitaph: voice (1) and effect (3, whole; take 2's faint first half second before its hit is cut). Donut Punch: voice (3) and effect (3, whole).
- **Maybe later:** the Donut Punch wind-up (0.5 s, silent now), the Epitaph dodge (the teleport behind the attacker), a bleeding sound (each second a stack bleeds).

## Made in Heaven (`audio/made_in_heaven/`)

- **Done:** summon voice (2 takes) and summon effect (2: your recording and clip #23 of the SFX file), the unsummon effect (2: clips #37 and #45) and the racing clock shattering at V's reset (clip #44). Knife Throw: the throw (2 takes) and the hit (3), made by `tools/sounds/make_knife_sounds.py`, not recorded.
- **`Made In Heaven Moments SFX Only.mp3`** (the SFX file, no voices) is cut into numbered clips by `tools/sounds/make_candidates.py`, which builds the picking page `previews/sounds/candidates.html`; the import script takes a picked clip by its times (`section`).
- **Being picked:** Accelerated Rush (Z), two versions (`tools/sounds/make_rush_sounds.py`: #29's three swishes, or the end of #54, #55 and #56, one swish per dash), and the glass cracking (made from #44 by `tools/sounds/make_crack_sounds.py`).
- **Wanted:** everything else, all silent now:
  - **Rapid Strikes (left click):** the strike (swing and hit) and the fifth hit's slam.
  - **Afterimages:** the mirage.
  - **Accelerated World (C):** voice and effect as it starts, plus maybe a fast ticking clock while it lasts.
  - **Universe Reset (V):** voice and effect as it starts, and the reset itself (the white flash).
