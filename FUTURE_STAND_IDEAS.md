# Future Stand ideas

Ideas only. None of this is in the game or in the build plan yet.

Every Stand uses the same controls: left-click = basic attack, right-click (hold) = Block (the same for every Stand), Z = Ability 1, X = Ability 2, C = Ability 3, V = Ultimate (the S-tier ability).

## Tiers
*Applied: E and ∞ are gone from CLAUDE.md and the code too.*
- Stands and abilities use the same six tiers: **F, D, C, B, A, S**. ∞ and E are gone. **S is the top, for Requiem-level Stands.**
- **S:** King Crimson Requiem, Gold Experience Requiem.
- **A:** King Crimson, Gold Experience, Star Platinum.
- **B:** The Hand.
- **Only A-tier Stands and above have S-tier abilities.**
- **Every B-tier Stand has exactly one A-tier ability**, and no S-tier ones.
- **Only S-tier Stands get passives.**

## Ability Clash rule
- **Any two S-tier abilities** that go off close together trigger an Ability Clash, not only similar ones.
- When they meet, **the Stand's tier decides**:
  - **Same Stand tier:** they clash. For example, King Crimson's Time Erase vs Gold Experience's Life Giver.
  - **Higher Stand tier:** that ability wins outright, with no clash. For example, Return to Zero (from an S-tier Stand) beats Time Erase (from an A-tier Stand).

---

## Gold Experience (A-tier)

Only things Giorno does in the anime. **No time effects.**

| Key | Ability | What it does |
|---|---|---|
| Left-click | **Muda punches** | Fast, light jabs. |
| Right-click | **Block** | The same Block every Stand has. |
| Z | **Muda Barrage** | A rush of punches at whatever is in front of you. At **30% health or less** it becomes the **7-Page Muda** (below). |
| X | **Life Tree** | Giorno throws a sapling at the spot you're looking at (up to ~12 blocks). It instantly grows into a full oak tree. Anyone standing there is hit by the trunk shooting up: ~3 hearts of damage, and they're **launched into the air**. The tree works as cover, and it **disappears after 10s**. |
| C | **Life Repair** | Turns something into flesh to heal you, or the ally you're looking at, by ~4 hearts. It's the **only thing that cures Bleeding**. |
| V | **Life Giver** (S-tier) | Over ~3s, heals you and every ally within 16 blocks to full and removes every bad effect, Bleeding included. |

### 7-Page Muda (Z at 30% health or less)
- The Z icon turns gold while you're low.
- The first punch has to connect. If it does, the target is locked in a long barrage for ~3s, which ends with a final **"MUDA!"** that sends them flying.
- It's a block breaker.
- It has its own ~60s cooldown. If the first punch misses, the cooldown is only short.
- Against King Crimson: **Epitaph can dodge that first punch**, and then the whole barrage misses.

### Other V option (not picked)
- **Life Swarm:** the ground around you turns into frogs and snakes that hunt enemies within 16 blocks for 8s. Anything that hits them takes the damage itself.

---

## Gold Experience Requiem (S-tier)

Only things from the anime.

| Key | Ability | What it does |
|---|---|---|
| Left-click | **Muda punches** | Faster and harder than Gold Experience's jabs. |
| Right-click | **Block** | The same Block every Stand has. |
| Z | **Requiem Barrage** | The barrage that finishes off Diavolo: a long Muda rush whose last "MUDA!" sends the target flying far. Block breaker. |
| X | **Scorpion** | Throws a pebble that turns into a scorpion. It chases the target and stings (poison). Anything that hits the scorpion takes the damage itself. |
| C | **Return to Zero** (S-tier) | For 5s, any attack on you goes back to zero: no damage, the attacker snaps back to where they started the swing, and projectiles fly back the way they came. |
| V | **Endless Death** (S-tier) | Diavolo's fate. Hit a target and for 10s they're stuck in a loop: every 2s they snap back to the spot where you hit them and take a hit (~2 hearts). They can't use Stand abilities while it lasts. "You will never arrive at the truth." |
| Passive | **Automatic Return to Zero** | Gold Experience Requiem acts on its own: once every ~2 min, a killing blow goes back to zero, so you take no damage and the attacker snaps back to where they started. |

---

## King Crimson Requiem (S-tier)

There's no King Crimson Requiem in the anime, so this one is invented. Theme: **"only the result remains."** King Crimson erases time; the Requiem version **picks the result**. Each ability is the Requiem version of King Crimson's ability on the same key.

| Key | Ability | What it does |
|---|---|---|
| Left-click | **Chop** | Stronger (~3 hearts). There's no visible swing: the hit just lands. |
| Right-click | **Block** | The same Block every Stand has. |
| Z | **Delayed Fate** | The punch leaves a glowing hole on the target and does almost nothing at first. ~3s later the full hit lands: big damage and 2 Bleed stacks. Block and Epitaph can't stop it, because the hit already happened. It lands even if they've run far away. |
| X | **Skip Through** | A blink of ~10 blocks. Anything you pass through takes a chop "that happened in the skipped time." |
| C | **Foresight** | For 4s, you sidestep every hit. |
| V | **Only the Result Remains** (S-tier) | Works like Time Erase, except attacking doesn't end it. Every hit you land is stored, and you see cracks spread on the victim's ghost silhouette. When it ends, everyone snaps back and all the stored hits land at once. |
| Passive | **My Fate Is Mine** | Once every ~2 min, a killing blow gets skipped. You survive on 1 heart and vanish for 2s. |

### Look ideas
- Goes **dark**: crimson → black (Gold Experience Requiem goes light).
- A **Requiem Arrow beetle** set into the forehead. Epitaph gets a **third eye**, or opens up wider.
- **A second Epitaph face on the back of the head**, so it sees behind it.
- **Afterimages:** 2–3 faded copies trailing a few ticks behind it (the client-side trailing position code would make these cheap).
- Shoulder spikes shaped like broken clock hands.

### Dropped ideas
- **Rewrite** (C: save a moment, press again to go back to it) and **Kingdom of Erased Time** (V: enemies' actions don't count). Both are about undoing things, which is Gold Experience Requiem's job.

---

## The Hand (B-tier)

Okuyasu's Stand (Part 4). Its right hand erases whatever it swipes through, and nobody knows where erased things go, not even Okuyasu. When it erases empty space, the gap snaps shut, which pulls things together.

| Key | Ability | Tier | Cooldown | What it does |
|---|---|---|---|---|
| Left-click | **Punches** | C | Sword speed | Single heavy punches, ~3 hearts each. No combo chain. |
| Right-click | **Block** | C | None | The same Block every Stand has. |
| Z | **Kick Barrage** | B | ~10s | A rapid flurry of kicks at whatever is in front of you for ~1.5s (~5 hearts total). The last kick knocks them back. |
| X | **Erase the Air** | B | ~6s | The Hand scrapes away the air in front of you, and you **snap ~8 blocks** in the direction you're looking, up or down included. It stops at walls. |
| C | **Space Pull** | B | ~8s | Scrape the air toward whatever you're looking at, up to ~12 blocks (a mob, a player, or a dropped item). The space between you is erased, so it **snaps right in front of you**. |
| V | **Great Erasure** | A | ~40s | The Hand winds up and makes one huge swipe. A tunnel 3 wide, 3 tall and ~10 long is erased in front of you: every block, projectile and dropped item in it is gone, and anything living in it takes ~6 hearts. When the space snaps shut, everything within a few blocks of the tunnel is **sucked toward you**. |

- Great Erasure is its one A-tier ability. It has no passive.
- **Death message:** "X was erased by Y's The Hand".
- **Erased blocks** are gone for good, with no drops. Chests and other containers, and unbreakable blocks like bedrock, can't be erased. A config switch turns block erasing off for servers.

---

## Wonder of U (S-tier)

Satoru Akefu's Stand (JoJolion). Theme: **you can't chase it.** Anyone who goes after its user is hit by bad luck from whatever is around them, so it looks like an accident, not an attack.

**Who counts as chasing you** (the passive and the abilities only work on them):
- **Players:** looking at you (their crosshair within ~20° of you, a clear line of sight, within 32 blocks; a look is remembered for ~3 s), or they hit you in the last ~5 s.
- **Mobs:** you're their target, or they hit you in the last ~5 s. Not their look: cows and villagers turn to look at players all the time.
- Never: your own pets, scoreboard teammates, and anyone with your Omamori (below).
- Chasers trail a faint dark stream that only the Wonder of U user sees, so you know who your abilities will work on.

| Key | Ability | Tier | Cooldown | What it does |
|---|---|---|---|---|
| Passive | **Calamity** | - | - | Bad luck strikes anyone chasing you, out or put away (table below) |
| Left-click | **Cane** | C | Sword speed | A 3-hit combo: two quick taps with a walking stick, then a hook that trips them. ~1 heart a hit; each hit fills their misfortune meter by a quarter. Works on anyone |
| Right-click | **Block** | C | None | The same Block every Stand has |
| Z | **Akefu Step** (built) | A | ~12s | Teleport behind the chaser you're looking at (up to ~16 blocks), with a puff of particles and a quiet cane tap. Then for ~4 s, you're invisible to anyone who isn't chasing you, so nothing new can start chasing you. Hitting something makes it chase you, so it sees you again |
| X | **Object Strike** (built) | B | ~6s | **Press once:** the block you're looking at (up to ~8 blocks), or one right beside you (never the one under your feet), is torn out for real and floats next to you. **Press again:** it hurls itself at the chaser you're aiming at, curving a little toward them. Unthrown for ~5 s, it drops |
| C | **Rainfall** (built) | B | ~30s | It rains within 32 blocks of you for 15 s (local, like Accelerated World's weather; the real weather doesn't change). The passive's bullet raindrops hit every chaser under the open sky, and their meters fill twice as fast. Free to start. Not in the Nether or the End |
| V | **Flow of Calamity** (built) | S | ~60s | For 12 s, bad luck hits everyone within 32 blocks who has chased you, faster every second, and nothing can make you its target. It ends with one big disaster each (a dripstone storm, lightning, an anvil, the ground giving way). Needs at least one chaser in range |

- **The misfortune meter:** each chaser fills a hidden meter, faster the closer they get. When it's full, bad luck strikes and it empties. If they stop chasing, it drains.
- **Bad luck has no attacker** (nobody did it), so Block doesn't stop it and Epitaph can't dodge it. The kill still goes to the Wonder of U user, like Bleeding.
- **Z, X and V only work on chasers.** Pressed at anyone else, they're refused ("*<name>* isn't chasing you.") and start no cooldown.
- **Object Strike** leaves a hole where the block was, and the block drops as an item where it smashes. It's a projectile, handled like an arrow: Block halves it, Epitaph sidesteps it, Afterimages let it fly through. It can't take bedrock, water or lava, or blocks that hold items. **Damage by block, decided with the user:** 2 + 0.8 x log2(4 + the block's TNT resistance) hearts, no cap (dirt 3.7, stone 4.7, obsidian 10.2); a block that fills less than a whole block (a slab, a flower) adds less over the 2.
- **Rainfall, decided with the user:** bad luck that strikes a chaser under the open sky in it is always the bullet raindrops. The rain is a circle that follows you, and it rains in deserts too (snow where it's cold). Things feel it like real rain (fires go out, endermen get hurt, Riptide works), but no block changes. C again ends it early, and the cooldown starts when it ends.
- **Flow of Calamity, decided with the user:** it hits everyone chasing you as you press V, and anyone who starts chasing you during it. Strong: bad luck every 3 s at first, every 0.75 s by the end, then a disaster each for 5 hearts plus 25% of their own max health (a player 7.5 hearts, an iron golem 17.5, a warden 67.5: big foes fall harder; only V, Object Strike keeps its own rule). V again brings the disasters at once; G cancels them. Only you see it: your screen's edges pulse dark red and your victims' streams thicken.

**Calamity, decided with the user** (being built first, before the moves):
- **Strength: medium.** A chaser right next to you is hit about every 4 s, for 2-3 hearts; further off it takes longer (about every 10 s at 30 blocks). A zombie chasing you dies in about 15 s.
- **Nothing in the world changes.** The anvil, the dripstone, the branch and the rest fall for real and hurt, then break into particles: no blocks are taken from ceilings or trees, nothing is left behind.
- **Who counts as chasing you: as planned** (above).
- **All 38 kinds of bad luck** (the user kept every one). When a chaser's meter fills, one that fits where they are is picked, the more specific the likelier (someone in a cave mostly gets dripstone, not a plain trip), never the same one twice in a row on the same chaser.

| Where | Bad luck | What it does |
|---|---|---|
| **Weather** | | |
| In the rain | Raindrops go through them like bullets (the manga's scene) | ~3 hearts, little bursts of blood |
| In the rain | They slip on the wet ground | Fall flat, slowed 2 s, ~1 heart |
| Thunderstorm | Lightning hits them | Lightning's damage and fire, no fire left on the ground |
| Snowy biome | Snow slides off something above and buries them | Freezing like powder snow, slowed |
| On ice | They slip and slide away out of control | Pushed several blocks, fall flat |
| **From above** | | |
| Open sky | An anvil falls out of nowhere | ~3 hearts |
| Near a building or village | A flowerpot falls off a windowsill (Akefu's own trick, from the trader line) | ~2 hearts |
| Under a cave ceiling | Pointed dripstone breaks off | ~3 hearts |
| Under a cave ceiling | Loose gravel caves in on them | ~2 hearts, buried for a moment |
| Under trees | A branch snaps off and falls | ~2 hearts |
| Under trees with bees near | The bees turn on them | Real bees attack them |
| Nether ceiling | A chunk of netherrack or glowstone breaks off | ~3 hearts |
| **The ground** | | |
| Anywhere | They trip and fall flat | Slowed 2 s, ~1 heart |
| Anywhere | Something sharp cuts them | A Bleeding stack |
| Anywhere | They twist an ankle | Can't sprint or jump for 4 s |
| Near a ledge | They trip toward the edge | Pushed off it; the fall does the rest |
| On a slope or stairs | They tumble down it | Pushed down, ~1 heart |
| On sand or gravel | It gives way under them | Stuck 2 s like in a cobweb |
| Near cactus or berry bushes | They stumble into it | Pushed into it |
| **Water, lava and fire** | | |
| Near water | They trip in, with a cramp | Pushed in, swimming slowed, air runs out fast |
| Swimming | A cramp | Swimming slowed, air runs out fast |
| Near lava | They trip toward it | Pushed toward the lava |
| Near a campfire, furnace or fire | A spark catches them | On fire 4 s |
| **Things around them** | | |
| Near rails | A minecart comes out of nowhere | ~3 hearts, knocked away |
| Near a door | The door slams into them | ~1 heart, knocked back |
| Near glass | A pane shatters and the shards cut them | A Bleeding stack (the glass stays whole) |
| Near horses, llamas or goats | One kicks them (the trader line's llama) | ~2 hearts, knocked away |
| **What they carry (players)** | | |
| Holding an item | It slips out of their hand | Dropped a few blocks ahead |
| Eating or drinking | They choke | The food is wasted |
| Wearing armor | A strap snaps | One piece loses a chunk of durability |
| Gliding with an elytra | A wing tears | They stop gliding and drop |
| Riding | They're thrown off, or their boat springs a leak | Dismounted |
| **Who they are (mobs)** | | |
| Skeletons, strays, pillagers | Their shot backfires | Their own arrow hits them |
| Creepers | They trip and go off early, before reaching you | A blast that breaks no blocks (it can still hurt you if you're close) |
| Spiders on a wall | They lose their grip | They fall |
| Phantoms, ghasts, vexes | A gust slams them into the ground or a wall | ~3 hearts |
| Endermen | A drop of water out of nowhere | It's hurt and teleports away |
| **The End** | | |
| The End | Their footing goes near the void | Pushed toward the edge |

### Omamori (the item that keeps a friend safe)
- **Built** (the marking: every in-game omamori does it, see CLAUDE.md's Omamori section). Waiting for Wonder of U to read it; the glint and the craft aren't in yet.
- **While you hold it,** the mob or player you look at is outlined **green** if it's protected from your Wonder of U, **red** if not. **Right-click switches it**, and the action bar says "Protected" (green) or "Not protected" (red).
- Protected = they never count as chasing you, so none of the above hits them. Your Cane still hits them if you swing at them.
- It only works against the Wonder of U of whoever marked them, so it's a friend mark, not a counter item.
- Not used up: one charm marks as many as you like. Saved with them, through relogs and deaths.
- A faint gold glint on whoever has one. A cheap craft (e.g. red wool + string + a gold nugget).
- Look: only words, the same on both sides: 厄除御守 (*yakuyoke omamori*, "wards off misfortune"). No Stand name. Indigo cloth in the rain with puddle ripples, a red cord, and a label with a corner torn off (bad luck got to it). Concepts for other Stands' charms (not in the game), each themed in its cloth, label frame and one effect of its own: `python tools/omamori/make_omamori.py` → `previews/omamori/concepts.png`.

### Matchups
- **King Crimson's Time Erase is the counter:** an erased user can't be seen, so they don't count as chasing. (In the manga Wonder of U was only beaten by something that didn't exist: Soft & Wet's Go Beyond.)
- **Epitaph** can't dodge bad luck, but it can sidestep Object Strike.

### Still undecided
- Does everyone see Wonder of U (the manga: it walks around as the hospital director), or only Stand users?
- Does an Omamori snap if a protected player hits you?

### Look
The old man in the long coat and hat (Satoru Akefu), from the user's reference pictures. The walking stick is in the references too (in his left hand); the basic attack uses it.

**It is in the game** with its model and animations (summon, idle, unsummon, block), Calamity, its cane, Akefu Step, Object Strike, Rainfall and Flow of Calamity (its whole kit), with the user's recordings for its summon, Akefu Step, Rainfall and Flow of Calamity: `python tools/wonder_of_u/make_wonder_of_u.py`, previews in `previews/wonder_of_u/`. See CLAUDE.md, "Wonder of U".

---

## How these Stands interact
- **Gold Experience's Life Repair** (and Life Giver) are the only things that cure King Crimson's **Bleeding**.
- **Epitaph** can dodge the first punch of the **7-Page Muda**, so the whole barrage misses.
- If **Return to Zero** is up when someone uses **Time Erase**, the Gold Experience Requiem user isn't captured, just like in the anime (Return to Zero comes from an S-tier Stand, Time Erase from an A-tier one).
- **Delayed Fate** is the only thing that gets through **Return to Zero**: the hit already happened before the guard went up, and Return to Zero can only undo new actions. *Delayed Fate isn't an S-tier ability, so this is an exception to the clash rule: keep it, or drop it?*

## Still undecided
- Is King Crimson Requiem a separate Stand (`/jojo stand give king_crimson_requiem`), or does King Crimson turn into it when a King Crimson user is hit by a Requiem Arrow? (Getting a Stand is parked.)
- Tiers and cooldowns for every ability above.
- Which Requiem abilities are S-tier. So far: the V abilities, and Gold Experience Requiem's Return to Zero (C), because it beats Time Erase in the anime.
