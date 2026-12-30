# Crafting Requiem

**Stands come to Minecraft.** Crafting Requiem is a JoJo's Bizarre Adventure inspired mod: get a Stand, call it out with a key, and fight with its abilities. Each Stand has its own model, animations, voice lines and sounds, and a full move set.

Two Stands so far, both built around time:

- **King Crimson** (Tier A): skips time, reads the future, erases time.
- **Made in Heaven** (Tier S): speeds up time until the universe resets.

More Stands are planned.

---

## How Stands work

- **Only Stand users can see Stands, and only they hear them.** To everyone else, the hits come out of nowhere.
- Press **G** to call your Stand out or put it away. It floats behind your shoulder and darts out in front when it attacks.
- With your Stand out and **an empty main hand**, left click is your Stand's attack and right click is Block. Holding an item? Clicks work as normal, so you can still mine, build and eat.
- **Z, X, C and V** are your Stand's four abilities. They work whatever you're holding. Each has a cooldown; there's no stamina bar.
- Every key can be changed in Controls, under *Crafting Requiem*.

### Block

Hold right click to guard. You move slower while you block.

- Only works against hits from the **front**. A hit from behind gets through.
- Normal attacks (swords, mobs, arrows) do **half damage**.
- Another Stand's attacks are **stopped completely**.
- **Guard breakers** go straight through and stagger you, and you can't block again for a few seconds.

---

## King Crimson (Tier A)

A crimson brawler with Epitaph on its forehead.

- **Left click: Chop.** A 3-swipe combo (right hand, left hand, then an X-slash), 2.5 hearts per swipe. Hold the button to keep swinging.
- **Z: Donut Punch** (12 s cooldown). A half-second wind-up, then an underhand punch straight through the chest: **4 hearts that ignore armor, Protection and Resistance**. It **breaks guards** and starts **Bleeding**.
- **X: Time Skip** (6 s cooldown). Blink 6 blocks in the direction you're moving (forward, back, sideways or diagonally). It can't go through walls.
- **C: Epitaph** (20 s cooldown). For 10 seconds you see the future. **The first hit you take is dodged**: you appear behind your attacker, who is slowed and too dazed to hit you for a moment. Projectiles are sidestepped. Explosions can't be dodged.
- **V: Time Erase** (40 s cooldown). For 8 seconds you're **invisible and untouchable**, twice as fast, and you jump higher. The world turns purple, other creatures glow red, and a red ghost shows where each one will end up. When time comes back, **everyone around snaps back to where they stood**, and anything fired meanwhile is gone. Attacking ends it early.

**Bleeding:** half a heart per second for 7 seconds. Every Donut Punch adds another stack, and stacks add up. Milk doesn't cure it.

---

## Made in Heaven (Tier S)

A white centaur covered in clocks. It makes time go faster for you than for everyone else.

**Passives (active whenever you have the Stand, out or not):**

- **Accelerated Time:** 2.5x running speed and jumps a block higher. Sprinting doesn't cost any more hunger than normal.
- **Afterimages:** 25% of hits pass through you, leaving a light blue afterimage (75% during Accelerated World, 100% during Universe Reset). Explosions and damage over time still land.

**Abilities:**

- **Left click: Rapid Strikes.** A 5-hit combo, one strike every 0.2 s for 1 heart each. The fifth is a 3-heart slam that **knocks back and breaks guards**.
- **Z: Accelerated Rush** (10 s cooldown). Turn into light and tear through the area in front of you in 9 dashes in under a second. Each one hits for 1 heart (9 if all of them hit) and **ignores Block**. You end up back where you started.
- **X: Knife Throw** (4 s cooldown). Throw 3 knives in one swipe. Made in Heaven speeds them up to 100 blocks a second. Each does 1 heart and makes the target bleed.
- **C: Accelerated World** (30 s cooldown). For 10 seconds: **7.5x speed**, your other cooldowns run twice as fast, and the sky above you races through day and night. Crops and furnaces nearby work 7.5x faster, and when it runs out, every crop nearby is fully grown and saplings shoot up into trees.
- **V: Universe Reset** (60 s cooldown). For 12 seconds **time itself speeds up**: days race past for the whole server, with the weather coming and going. Everyone else within 32 blocks is slowed to a crawl and can't attack, while you move at 7.5x. Your hits don't land yet: **they're stored, and all land at once when the universe resets**, up to 10 hearts per target (cracks on each target show you how much is stored). Then it's sunrise on a new day with clear skies, and every other Stand user nearby has all their abilities put on cooldown.

---

## Getting a Stand

**Wandering Traders sell Stand Discs.** Every trader has every Stand's disc on offer, priced in emerald blocks by the Stand's tier (16 for King Crimson, 32 for Made in Heaven). Right click the disc to take the Stand in. If you already have a Stand, they swap: your old Stand goes into the disc you used.

Traders also sell **Empty Discs**: right click one to store your current Stand in it.

Operators can also use `/jojo stand give <stand>`.

---

## Training Dummy

A straw sparring dummy for testing your combos. Place it and hit it:

- Shows the **total damage** over its head, and a list of recent hits with **damage per second**, each with the damage type and how much its armor blocked.
- Put armor on it to see how much your moves get through.
- Crouch + right click for its menu: the replay length, toggles, reset, and pick it back up.
- It never dies, and it never moves.

---

## Commands (operators)

- `/jojo stand give <stand> [players]`: give a Stand
- `/jojo stand clear [players]`: take it away
- `/jojo stand cooldowns reset [players]`: reset ability cooldowns
- `/jojo abilities cooldowns <true|false>`: turn cooldowns off for testing

## Config

Every number can be changed in `config/craftingrequiem-common.toml`: damage, cooldowns, durations, ranges, speeds and disc prices.

## Requirements

- Minecraft **1.21.1**
- **NeoForge** 21.1.268 or newer
- **GeckoLib** 4.9.6 or newer (required)

Install it on both the client and the server.

---

*Crafting Requiem is an unofficial fan-made mod. It is not affiliated with or endorsed by the creators or publishers of JoJo's Bizarre Adventure, or by Mojang or Microsoft.*
