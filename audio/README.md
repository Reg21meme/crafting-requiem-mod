# Audio inbox

Each Stand has its own folder here, named after the Stand: `audio/king_crimson/`, and later `audio/star_platinum/` and so on. Drop the files into the Stand's folder, then tell Claude what each one is for. The easiest way is to name each file after what it's for and number the takes, e.g. `time_skip1.mp3`, `time_skip2.mp3`.

- **Formats:** `.mp3`, `.wav`, `.ogg` or `.flac`. Not `.m4a`/`.mp4`: convert those first, or ask.
- **What happens:** Claude converts each file to the format Minecraft needs (mono `.ogg`, trimmed, at the same loudness as the rest), puts the result in `src/main/resources/assets/craftingrequiem/sounds/<stand>/`, and hooks it up in the mod.
- **GitHub:** the files you drop here are never uploaded (this folder is git-ignored except this README). The converted sounds in the mod's assets **are** committed, so they end up in the public repo.

## King Crimson (`audio/king_crimson/`)

- **Done:** summon voice (3 takes), summon effect (4), unsummon effect (1 recording + 3 variations), Time Skip (2; take 1 has its last 20% cut off, which held a stray click), Time Erase: the user's long effect (`time_erase_affectuser`, whole, its middle 4 dB louder and 0.325 s of it looped once: 9.5 s) and the ending effect for other Stand users (`time_erase_affectotherstands`, cut to 2.5 s). Time Erase's shout is one of the 3 summon voices. Epitaph: voice (1) and effect (3, whole; take 2's faint first half second before its hit is cut). Donut Punch: voice (3) and effect (3, whole).
- **Maybe later:** the Donut Punch wind-up (0.5 s, silent now), the Epitaph dodge (the teleport behind the attacker), a bleeding sound (each second a stack bleeds).

## Made in Heaven (`audio/made_in_heaven/`)

- **Done:** summon voice (2 takes) and summon effect (3: your recording and clips #23 and #15 of the SFX file), the unsummon effect (2: clips #37 and #45), Rapid Strikes' hits (the start of #40, #13, #14 and #55, one per strike), its slam (#31) and a quiet whoosh for a miss (made by `tools/sounds/make_miss_sounds.py`), Accelerated Rush's swishes (the end of #54, #55 and #56, one per dash, by `tools/sounds/make_rush_sounds.py`), Afterimages (#12, #47), Accelerated World starting (#6), under it (#22, looped by `tools/sounds/make_loop_sounds.py`) and ending (#2), Universe Reset starting (#5), under it (#24, once a day of the racing sky) and the reset (#53), and the racing clock cracking (C and D, made from #44 by `tools/sounds/make_crack_sounds.py`) and shattering at V's reset (#44). Knife Throw: the throw (2 takes) and the hit (3), made by `tools/sounds/make_knife_sounds.py`, not recorded. The user's lines for Z, C and V (below).
- **`Made In Heaven Moments SFX Only.mp3`** (the SFX file, no voices) is cut into numbered clips by `tools/sounds/make_candidates.py`, which builds the picking page `previews/sounds/candidates.html`; the import script takes a picked clip by its times (`section`).
- **Voices:** cut from `Enrico Pucci Every Voiced Manga Lines.mp3` at your times, tuned by ear (the import script's `PUCCI` sections): Z's two (taking turns, 4:21.430-4:24.155 and 4:24.300-4:26.650), C's two (taking turns, 3:44.091-3:45.747 and 4:26.482-4:28.288), V starting (4:14.826-4:21.656) and V's reset, with the white flash (4:11.499-4:14.622). Your first cuts (`mih_z_1`, `mih_c_1`, `mih_v_1`, ...) aren't used any more.

## Wonder of U (`audio/wonder_of_u/`)

- **Done:** from `ジョジョASBR Jojolion Toru & Wonder of U Manga Voice Lines.mp3` at your times (the import script's `TORU` sections): the summon voice (2 takes, 3:53.649-3:55.185 and 4:20.738-4:22.908), Rainfall's line (3:55.869-3:59.281), Flow of Calamity's line as it starts (0:53.871-0:55.322) and as its disasters strike (2: 1:18.605-1:21.783 and 4:23.234-4:25.679). From `JJBA Wonder of U Stand Sound Profile (Fan-Made).mp3` (`WOU_FX`): the summon effect (0:04.371-0:06.878), the unsummon effect (0:16.461-0:17.245), Akefu Step (2: 0:10.913-0:12.217 and 0:18.107-0:20.239), Flow of Calamity starting (0:22.760-0:25.092) and its disasters (0:28.303-0:32.317). Cane Strikes' swing, hits and finisher are made by `tools/sounds/make_cane_sounds.py`, not recorded.
- **Parked:** `wou_dododododada_1` (3:15.743-3:18.635) and `wou_obladi_oblada` (3:21.653-3:23.563), until you say where they go.
- **No sound of its own yet:** Object Strike (the block's own break sounds, and the cane's swing pitched low as it's flung), Rainfall's start (vanilla's rain is heard), Calamity's bad luck (each uses the game's own sounds for what happens).
