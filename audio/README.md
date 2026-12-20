# Audio inbox

Drop sound files in this folder, then tell Claude what each one is for (or name the file after it, e.g. `kc_summon.mp3`, `kc_time_erase.wav`).

- **Formats:** `.mp3`, `.wav`, `.ogg` or `.flac`. Not `.m4a`/`.mp4`: convert those first, or ask.
- **What happens:** Claude converts each file to the format Minecraft needs (mono `.ogg`), puts the result in `src/main/resources/assets/craftingrequiem/sounds/`, and hooks it up in the mod.
- **GitHub:** the files you drop here are never uploaded (this folder is git-ignored except this README). The converted sounds in the mod's assets **are** committed, so they end up in the public repo.
