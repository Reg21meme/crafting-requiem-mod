# Future Stand ideas

Ideas only. None of this is in the game or in the build plan yet.

Every Stand uses the same controls: left-click = basic attack, right-click (hold) = Block (the same for every Stand), Z = Ability 1, X = Ability 2, C = Ability 3, V = Ultimate (the S-tier ability).

## Tiers
*Not applied to CLAUDE.md or the code yet; both still have E and ∞.*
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

## How these Stands interact
- **Gold Experience's Life Repair** (and Life Giver) are the only things that cure King Crimson's **Bleeding**.
- **Epitaph** can dodge the first punch of the **7-Page Muda**, so the whole barrage misses.
- If **Return to Zero** is up when someone uses **Time Erase**, the Gold Experience Requiem user isn't captured, just like in the anime (Return to Zero comes from an S-tier Stand, Time Erase from an A-tier one).
- **Delayed Fate** is the only thing that gets through **Return to Zero**: the hit already happened before the guard went up, and Return to Zero can only undo new actions. *Delayed Fate isn't an S-tier ability, so this is an exception to the clash rule: keep it, or drop it?*

## Still undecided
- Is King Crimson Requiem a separate Stand (`/jojo stand give king_crimson_requiem`), or does King Crimson turn into it when a King Crimson user is hit by a Requiem Arrow? (Getting a Stand is parked.)
- Tiers and cooldowns for every ability above.
- Which Requiem abilities are S-tier. So far: the V abilities, and Gold Experience Requiem's Return to Zero (C), because it beats Time Erase in the anime.
