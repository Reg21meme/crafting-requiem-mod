# Crafting Requiem

A JoJo's Bizarre Adventure inspired Minecraft mod (Stands and their abilities).

## Project summary
- **Minecraft** 1.21.1, **NeoForge** 21.1.268, **Java** 21, Gradle 9.2.1 (wrapper), ModDevGradle 2.0.151.
- **Mappings:** official Mojang names + Parchment 2024.11.17.
- **Mod id:** `craftingrequiem`. **Display name:** Crafting Requiem.
- **Base package:** `com.reg21meme.jojo`.
- **Main class:** `com.reg21meme.jojo.CraftingRequiem`, which takes `(IEventBus modEventBus, ModContainer modContainer)`. `CraftingRequiem.id("path")` builds a `ResourceLocation` in the mod's namespace.
- **Client entry:** `client/CraftingRequiemClient` (`@Mod(dist = Dist.CLIENT)`, adds the config screen).
- **GeckoLib** 4.9.6 (`software.bernie.geckolib:geckolib-neoforge-1.21.1`, Cloudsmith maven) is a required dependency, listed in `neoforge.mods.toml`. Use it for Stand models and animations.
- **Versions** all live in `gradle.properties`. `src/main/templates/META-INF/neoforge.mods.toml` is filled in from those values. Never write a literal `${...}` in that template, even in a comment.
- **Registries** are in `registry/`: ModItems, ModBlocks, ModEntities, ModSounds, ModCreativeTabs (one tab, `craftingrequiem`, which shows every ModItems entry automatically), ModParticles, ModEffects, ModAttachments (NeoForge data attachments for per-player data). Each one has a `register(IEventBus)` method that the main class calls.
- **Config:** `config/ModCommonConfig` (`ModConfig.Type.COMMON`) is saved as `run/config/craftingrequiem-common.toml`. Settings: `logStartupMessage`, and on/off switches for the summon sounds: `standSummonVoice`, `standSummonEffect`, `standUnsummonEffect` (all default true, checked by the server in `StandManager.toggleSummon`). Config lang keys are `craftingrequiem.configuration.<name>`.
- **Colors:** `ModColors`.
- **GitHub:** https://github.com/Reg21meme/crafting-requiem-mod (public). Default branch `main`.
- **Stand system (built):**
  - `stand/`: `StandType` (tier + entity type + `Sounds`: summon voice, summon effect, unsummon effect), `StandSounds` (who hears what), `SoundTakes` (several takes of one sound; the server picks one, never the same twice in a row), `StandTier`, `StandData` (the player attachment), `StandManager` (give/clear/summon/sync, server side), `StandEvents` (sync on login, respawn and dimension change).
  - `registry/ModStands` is a custom registry of `StandType`.
  - `entity/StandEntity` is a GeckoLib entity that is never saved. It follows behind the owner's right shoulder, comes out of and goes back into the body (`EMERGE_TICKS`/`RETRACT_TICKS`), and discards itself when the owner leaves, dies or changes dimension.
    - The server keeps it exactly at its spot. The client draws it trailing slightly behind (it catches up smoothly, snaps after teleports), turning after the owner, and leaning into the owner's movement (`getRenderPosition`/`getRenderYaw`/`getLean`).
    - Animation controller: `summon` once, then loop `idle`; while retracting, `unsummon` (held on its last frame).
  - `network/`: `SummonStandPayload` (G key → server) and `SyncStandDataPayload` (server → owner).
  - `client/StandRenderer` is generic for humanoid Stands. It hides Stands from players without a Stand, draws the entity's client-side trailing position, yaw and lean, fades with the emerge progress, and renders at the player's 0.9375 scale.
  - `client/StandModel`: on top of the animations, the Stand's head follows part of the owner's look (pitch and yaw).
  - `client/ModKeyMappings` (G = summon), `client/ClientStandEvents`.
  - `command/ModCommands`: `/jojo stand give <stand> [players]` and `/jojo stand clear [players]` (op level 2).
- **Adding a humanoid Stand:**
  1. Register an entity in `ModEntities.registerStand(...)`.
  2. Register a `StandType` in `ModStands`.
  3. Register its renderer in `CraftingRequiemClient`.
  4. Write a `tools/<stand>/` script for its geo, texture and animations. The animation file needs `animation.<name>.summon` (0.4s, once, ending on the idle's first frame), `.idle` (loop) and `.unsummon` (0.3s, hold on last frame), all moving the same bones; a GameTest checks this.
- **GameTests:** `gametest/*GameTest.java`, annotated `@GameTestHolder(CraftingRequiem.MODID)` + `@PrefixGameTestTemplate(false)`. A template name `foo` resolves to `data/craftingrequiem/structure/foo.nbt`. Structures are made by `tools/structures/make_structures.py` (`empty_3x3x3` exists). Never reference a GameTest class from main code: the `jar` task excludes them.

## Commands (Windows, from the repo root)
- Build: `.\gradlew.bat build --console=plain`
- Play: `.\gradlew.bat runClient --console=plain`
- Headless tests: `.\gradlew.bat runGameTestServer --console=plain`. Look for the line **`All N required tests passed`**. A mod load failure can still exit 0, so don't trust the exit code alone.
- Log: `run/logs/latest.log`. Crash reports: `run/crash-reports/`.
- Regenerate assets: `python tools/<thing>/<script>.py`, e.g. `python tools/king_crimson/make_king_crimson.py`. Needs Pillow + numpy.
  - `tools/common/geo_preview.py` renders GeckoLib models exactly like GeckoLib does (same UV and rotation rules), so its previews are trustworthy.
  - `tools/common/png.py` is a tiny stdlib PNG writer.
- If a first build fails with a flaky download error, run it again before changing anything.
- **Audio:** the user drops raw files (mp3/wav/ogg/flac) in `audio/` (git-ignored except its README). Convert them with Python `soundfile` (already installed, no ffmpeg needed) to mono OGG Vorbis in `assets/craftingrequiem/sounds/`, then register them in `ModSounds` and `sounds.json`. Only add sounds when the user asks.
  - User-made sounds (e.g. Stand summon sounds) go in their own folder, such as `sounds/<stand>/`, not in `sounds/stand/`.
  - **Shared Stand sounds** (every Stand uses them) are synthesized by `python tools/sounds/make_stand_sounds.py`. It writes the files to `sounds/stand/` and a spectrogram to `previews/sounds/`, and merges only its own `sounds.json` entries, keeping all others. The events are `stand.chop` (fast swipes, not punches, 3 variants), `stand.chop_hit` (2), `stand.block` (guard up), `stand.block_hit` (2) and `stand.guard_break`. They are `ModSounds.STAND_*`.
  - **User recordings** are imported by `python tools/sounds/import_user_sounds.py`: add the group and its takes to its `IMPORTS` table. It converts to mono, trims the silence at both ends (so a sound starts the moment it is played), sets every take of a group to the same loudness (BS.1770; voices -14 LUFS; effects 4 dB under that, measured over their first 1.3 s, the part that plays under the voice, because effects are loudest there; a mix check prints the voice-over-effect gap for every pair), limits peaks to -1 dBFS, cuts every effect (not voices) longer than 2.5 s to 2.5 s with a 0.4 s fade (`EFFECT_MAX`; shorter ones are untouched), and writes `sounds/<folder>/`, `sounds.json` and a waveform preview per group. Every take is its own sound event (`<folder>.<name>`, e.g. `king_crimson.summon_voice2`) sharing the group's subtitle; register the group in `ModSounds` with `takes(name, count)`, which gives a `SoundTakes`. A take can also be a *variation* of a recording (third tuple element: `deeper`, `higher`, `echo`, ...), so a sound with one recording can still alternate. The raw files are git-ignored, so the script only runs on the user's machine.
  - **King Crimson** (`StandType.Sounds` in `ModStands`):
    - Summon (G): the voice (`summon_voice`, 3 takes, everyone hears it) and the effect (`summon_effect`, 4 takes, Stand users only) start together on the tick the Stand appears. The effect follows the Stand, so it stops if the Stand is put away first.
    - Unsummon (G again): `unsummon_effect` (4 takes, Stand users only: the recording, plus deeper, higher and echo versions the import script makes from it) starts on the tick the Stand starts going back in. It follows the player, because the Stand is gone before it ends.
  - `SoundGameTest` checks that every `ModSounds` entry has a `sounds.json` entry, a subtitle in `en_us.json` and all of its .ogg files.

## Rules
- Never commit or push unless asked.
- Register everything with `DeferredRegister`. Shared files (main class, registry classes, `en_us.json`) only get new entries added, never rewritten.
- All colors are named constants in one `ModColors` class.
- Client-only code (renderers, screens, keybinds) goes in the `client` subpackage.
- Build after every change to code or resources, and fix errors. Check with headless GameTests rather than opening the game.
- Models, textures and animations are made by Python scripts in `tools/<thing>/`, with previews in `previews/<thing>/` (git-ignored). Look at the previews before the work counts as done.
- **Humanoid Stands are player sized and player shaped:** 8x8x8 head, 8x12x4 body, 4x12x4 limbs, rendered at 0.9375 like the player. 3D armour and sculpted details go on top of that.
- **Stand textures:**
  - Double density (2 texels per model pixel) with per-face UVs, so round shapes (eyes, studs, domes) are possible. A face plate that needs finer detail can use 4 (King Crimson's face and Epitaph's face are hand-drawn pixel art at 4×, via `hd={"front": FACE_DENSITY}`).
  - Fully mirror-symmetric: left parts are painted as mirrors of the right, and centred parts use |x|.
  - Detailed and close to the anime: the user wants the real character, not a generic "Steve with a pattern".
- Test-only code and showcase-only models stay out of the jar.
- Test commands go under one `/jojo` root with clear names (`/jojo stand give <stand>`, `/jojo showcase stands`).

## The plan

Work happens one step at a time. The user says when to start each step; don't build ahead.

### Core Stand rules
- **Only Stand users see Stands.** A client renders Stand entities only if the local player has a Stand. Stands can still hit non-users, who just take damage from "nothing".
- **Only Stand users hear Stands.** Sounds the Stand makes (e.g. a Stand summon sound) go through `StandSounds.playStandSound`, which sends them only to Stand users in range. The user's own **voice** (calling the Stand out) goes through `StandSounds.playVoice`, and everyone nearby hears it. When a sound has several takes, the server picks one (`SoundTakes`: random, never the same take twice in a row), so every listener hears the same take.
- **Server decides everything.** Keys only send "pressed slot X" (plus held state / movement direction). The server checks cooldowns and does all effects. Single player is the same code (integrated server).
- **No stamina.** Abilities only have cooldowns.
- Every number below is a COMMON config value (`ModCommonConfig`), so it can be tuned without rebuilding.

### Tiers
- **Stand tiers:** F, E, D, C, B, A, S, ∞ (∞ = Requiem-level, e.g. GER, later). A Stand must be **A or higher** to have an S-tier ability.
- **Ability tiers:**
  - F: hurts you
  - D: a hindrance
  - C: basic
  - B: good
  - A: great
  - S: god-tier; can trigger an **Ability Clash** (parked)

### Controls (the same slots for every Stand)
| Input | Slot |
|---|---|
| G | Summon / put away |
| Left-click (while summoned) | Basic attack (the Stand attacks, not the player) |
| Right-click (hold, while summoned) | Block |
| Z | Attack 1 |
| X | Attack 2 |
| C | Utility |
| V | S-tier ability |

Z/X/C/V/G are rebindable keybinds. X and C also clash with vanilla's creative hotbar keys; that's accepted.

### Block (shared by all Stands)
- Only works against hits from the **front half** (the attacker is within 90° of where you're facing). Hits from behind, such as after an Epitaph teleport, ignore it.
- **Non-Stand attacks** (swords, mobs, arrows) deal **50% less** damage.
- **Stand attacks** are **fully blocked**.
- **Block breakers** (abilities tagged `blockBreaker`, such as Donut Punch) ignore Block and hit at full effect. A block breaker that lands while you're blocking also **slows you briefly** (guard break).
- The player moves slower while blocking.

### King Crimson: A-tier Stand
Model: `tools/king_crimson/make_king_crimson.py`.
- Player-shaped.
- Crimson body with the white diamond lattice (a cross on the sternum).
- Three small white abdomen rings that wrap all the way round the waist (a bulge at the front, narrowing toward the belt; the top segment's front is arched/curved like a ribcage), belt, layered shoulder pads, bracers, knee guards, white boots with green soles, white hands with green fingertips.
- Head: crimson hood covered in the same diamond lattice as the body (not straight stripes), and a rounded face hole with a **white** face: **no eyebrows, no nose**, small **rectangular** green eyes with black pupils, and a small frowning mouth of clenched teeth.
- Epitaph on the forehead: a **round pink face set straight onto King Crimson's head inside a grey ring** (no white frame; the ring's top is flush with the top of the head). It domes out toward the viewer: a thin rim plus a raised top that holds the whole face, so the eyes and mouth are on one level. It looks mad without eyebrows: **round** green eyes with a dark lid shadow inside them that slopes down toward the middle, small pupils set low and inward, and bared clenched teeth in a frown.
- Animations: summon (bursts out with arms flung wide, head back, then settles), idle (floating bob, loose arms, bent elbows and knees), unsummon (curls up as it goes back in).

| Input | Ability | Tier | Cooldown |
|---|---|---|---|
| Left-click | Chop | C | Sword-like attack speed |
| Right-click | Block | C | None |
| Z | Donut Punch | A | ~12s |
| X | Time Skip | B | ~6s |
| C | Epitaph | A | ~20s |
| V | Time Erase | S | ~40s |

- **Chop:** basic hit, 2.5 hearts (5 HP).
- **Donut Punch** (block breaker):
  - ~0.5s wind-up, then a punch through the chest.
  - **4 hearts (8 HP) of true damage**: ignores armor, Protection and Resistance.
  - Applies one stack of **Bleeding**.
- **Bleeding** (`ModEffects`):
  - Each stack lasts 6s and deals **half a heart (1 HP) per second**.
  - **Stacks add up**: every Donut Punch adds its own 6s stack, and damage per second = 1 HP × active stacks. Stacks are tracked per entity in an attachment; the effect icon is for display.
  - **Cannot be cured** by milk or anything else (no effect cures). It keeps ticking through Regeneration.
  - Red drip particles on the bleeding entity.
- **Time Skip:** a blink ~6 blocks in the direction of the movement keys held, relative to facing:
  - W = forward, A = left, S = back, D = right, diagonals allowed
  - No key held = forward
  - Can't pass through walls: it stops at the last free spot.
- **Epitaph:**
  - Opens a 10s window, shown by a red pulse on the screen edges and an Epitaph face icon.
  - The **first hit** in the window is cancelled, and the user **teleports behind the attacker**, facing their back.
  - **Projectiles:** the user sidesteps a few blocks instead. **Explosions can't be dodged.**
  - One dodge per activation. The user can still move and use other moves during the window.
- **Time Erase** (S-tier):
  - **Activation:** captures every mob and player within **32 blocks** of the user at that moment and saves each one's position (and rotation). Entities that arrive later aren't captured.
  - **For the user, ~8s:**
    - Fully **invisible** to everyone: no particles, name tag, sounds, Stand or armor.
    - **Immune**: attacks, projectiles and explosions pass through.
    - Mobs drop the user as a target.
    - **2× speed** and **+1 block jump height**, done through attribute modifiers, not potions, so there are no particles.
    - Can't break or place blocks or open containers.
  - **What the user sees:**
    - Entities glow through walls.
    - The world turns red/purple (a post shader), and the sky changes.
    - **A 3D ghost silhouette of each captured entity stands at its saved position**, so the user doesn't have to remember where everyone will return.
    - Blocks render as outlines (second visual pass).
  - **Ends** after 8s or when the user attacks.
  - **On end:**
    - Every captured entity is **forced back to its saved position**, however far it went (even out of the radius).
    - Projectiles fired during the erase are removed.
    - Other players get a screen flash and a sound.
    - The user stays where they walked.
  - Health, blocks and items are **not** reset.

### Code layout (planned)
- `stand/`: `StandType` (id, Stand tier, abilities, model), `StandTier`, `AbilityTier`, `AbilitySlot`, `StandAbility` (slot, tier, cooldown, `blockBreaker`).
- `stand/kingcrimson/`: `KingCrimsonStand` and one class per ability, plus `TimeEraseSession` (snapshot + restore).
- `registry/ModStands`: a custom NeoForge registry of `StandType` through `DeferredRegister`.
- `entity/StandEntity`: a GeckoLib entity with an owner UUID. It follows behind its owner and is never saved to the world.
- `ModAttachments`:
  - `StandData` on players (Stand id, summoned, cooldowns, Epitaph window), copied on death and synced to the owner.
  - `BleedData` (bleed stacks).
- `network/`: payloads for summon, ability pressed (slot + held + movement input), StandData sync, and Time Erase start/end (erasers + snapshot for silhouettes).
- `client/`:
  - keybinds; click handling while summoned
  - Stand renderer (hidden from non-users)
  - cooldown HUD
  - Epitaph overlay
  - Time Erase visuals (shader, outlines, silhouettes, hiding erasers)
- Commands under `/jojo`: `stand give <stand>`, `stand clear`, `stand cooldowns reset`, later `showcase stands`.
- A GameTest for each mechanic (mock players): give/summon, block angles, bleed stacking, Time Skip direction, Epitaph dodge, Time Erase snap-back.

### Assets
- King Crimson model: `tools/king_crimson/` (Python) generates the GeckoLib files:
  - `assets/craftingrequiem/geo/entity/king_crimson.geo.json`
  - `assets/craftingrequiem/textures/entity/stand/king_crimson.png`
  - preview renders (front/side/back) in `previews/king_crimson/`
- Animations come later, in `assets/craftingrequiem/animations/entity/`.

### Build order
1. ~~King Crimson model + idle animation + previews~~ (done; the head may get more polish)
2. ~~Stand framework: registry, StandData, `/jojo stand` commands, StandEntity follow, G summon, visibility rule~~ (done, GameTests pass)
   - ~~Summon polish: summon/unsummon animations, trailing follow, movement lean, head follows the owner's look~~ (done)
3. Click handling: Chop + Block (front-only, block breakers)
4. Donut Punch + stacking Bleeding
5. Time Skip (directional)
6. Epitaph
7. Time Erase core: capture, invisible/immune, speed/jump, snap-back, restrictions
8. Time Erase visuals pass 1: shader, glow through walls, silhouettes
9. Cooldown HUD
10. Time Erase visuals pass 2: block outlines
11. Real King Crimson model, texture, animations

## Known bugs

## Parked for later
- **Ability Clash:** two S-tier abilities going off close together and near each other trigger a clash. The mechanic is undecided.
- **Getting a Stand** (Stand Arrow, etc.). Until then only `/jojo stand give`.
- **Test dummy NPC** for trying out abilities.
- **Stand stat card UI** (Power, Speed, Range, Durability, Precision, Potential, graded A–E).
- **∞ tier** and Requiem Stands (GER).
- More Stands: Star Platinum / The World (time stop), Made in Heaven, Crazy Diamond, Killer Queen, The Hand, etc.
