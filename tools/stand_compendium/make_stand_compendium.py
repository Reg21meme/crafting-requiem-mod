"""The Stand Compendium: a Patchouli guide book to every Stand (the user's ask): each Stand's model, number, tier, stat
card, moves and facts, and the basics. A Stand the player never had shows as a dark silhouette marked "???".

Run from the repo root:  python tools/stand_compendium/make_stand_compendium.py
Writes:
  src/main/resources/data/craftingrequiem/patchouli_books/stand_compendium/book.json
  src/main/resources/assets/craftingrequiem/patchouli_books/stand_compendium/en_us/   (rewritten whole every run)
      categories/basics.json, stands.json
      entries/basics/*.json                     the basics (BASICS)
      entries/stands/<stand>.json               a Stand's pages, shown once the player has had it (flag had_<stand>)
      entries/stands/<stand>_unknown.json       its silhouette and an all-"?" stat card, shown until then (flag !had_<stand>)
      templates/stand_profile.json, stand_stats.json, stand_moves.json   (client/book/*Component draws them)
  src/main/resources/assets/craftingrequiem/textures/item/stand_compendium.png   (16x16 item icon)
  src/main/resources/assets/craftingrequiem/models/item/stand_compendium.json
  previews/stand_compendium/icon.png
Needs Pillow.

A new Stand needs an entry in STANDS (the game checks: StandCompendiumGameTest). Numbers in the text are
$(jojo:<format>:<config name>): the game fills them in from the config (client/book/CompendiumClient.configText), so
they follow any tuning. $(k:craftingrequiem.<key>) is the key the player has bound. Text pages are 116 GUI units wide
and about 14 lines tall in Patchouli's small font: keep each under ~320 characters (a title takes two lines); the
book shrinks a page that overflows.
"""
import json
import os
import shutil

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RESOURCES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RESOURCES, "assets", "craftingrequiem")
BOOK_JSON = os.path.join(RESOURCES, "data", "craftingrequiem", "patchouli_books", "stand_compendium", "book.json")
CONTENT = os.path.join(ASSETS, "patchouli_books", "stand_compendium", "en_us")
ICON_OUT = os.path.join(ASSETS, "textures", "item", "stand_compendium.png")
TIER_ICON = "textures/gui/stand_compendium/tier_%s.png"  # the gallery's entries' icons
ITEM_MODEL_OUT = os.path.join(ASSETS, "models", "item", "stand_compendium.json")
PREVIEW_DIR = os.path.join(ROOT, "previews", "stand_compendium")

MOD = "craftingrequiem"
COMPONENTS = "com.reg21meme.jojo.client.book."

# Tier colours on the paper (ModColors.BOOK_TIER_*), for "Tier A" in the text
TIER_COLOUR = {"F": "6e6e6e", "D": "2a8a8a", "C": "2f5fc4", "B": "7440c2", "A": "c42a40", "S": "b07800"}

KEYS = {"Z": "ability_1", "X": "ability_2", "C": "ability_3", "V": "ultimate"}


def key(slot):
    """The key the player has on a slot (Z/X/C/V, or basic_attack, block, summon_stand)."""
    return "$(k:%s.%s)" % (MOD, KEYS.get(slot, slot))


def head(slot, tier, extra=""):
    """A move page's first line: its key, its tier (in its colour) and anything else (block breaker)."""
    line = "$(l)%s$() \u00b7 Tier $(#%s)$(l)%s$()" % (key(slot), TIER_COLOUR[tier], tier)
    if extra:
        line += " \u00b7 " + extra
    return line + "$(br2)"


def cfg(fmt, name):
    """A config value, filled in by the game: $(jojo:hearts:donutPunchDamage) -> "4 hearts"."""
    return "$(jojo:%s:%s)" % (fmt, name)


def text(title, body):
    page = {"type": "patchouli:text", "text": body}
    if title:
        page["title"] = title
    return page


# ---------------------------------------------------------------- the Stands, in ModStands' order (their numbers)
# tier: its Stand tier, as in ModStands (the game checks). stats: Power, Speed, Range, Durability, Precision, Potential,
# as on the original story's stat cards (A..E, ? or ∞). model: how its model fits Patchouli's entity frame (106x106):
# GUI units per block, blocks its feet sit above the frame's bottom, blocks behind its origin it turns round (a model
# that sits back from its origin, like Made in Heaven). bust: the heights (blocks, before the 0.9375 Stands are drawn
# at) its gallery card shows, from its chest to just over its head, and how far right (blocks) to move it so its head
# sits in the middle of the card (Made in Heaven's rider is ahead of its middle).
STANDS = [
    {
        "id": "king_crimson",
        "name": "King Crimson",
        "user": "Diavolo",
        "part": "Part 5: Golden Wind",
        "stats": "A,A,E,?,?,?",
        "basic_attack": "chop",
        "basic_attack_tier": "C",
        "tier": "A",
        "model": {"scale": 46, "lift": 0.08, "pivot": 0.0},
        "bust": (0.9, 2.02),
        "pages": [
            text("Chop",
                 key("basic_attack") + " with an empty hand while King Crimson is out. It swipes at what you aim at, "
                 "a block past your own reach, for " + cfg("hearts", "kingCrimsonChopDamage") + ".$(br2)Click "
                 "again, or hold, for a combo of three: a swipe with the right hand, one with the left, then an "
                 "X-slash with both."),
            text("Donut Punch",
                 head("Z", "A", "block breaker") + "King Crimson winds up for " + cfg("seconds", "donutPunchWindupTicks")
                 + ", then punches clean through what you aim at: " + cfg("hearts", "donutPunchDamage") + " that no "
                 "armor, Protection or Resistance can lower, and a stack of Bleeding.$(br2)Cooldown "
                 + cfg("seconds", "donutPunchCooldownTicks") + ", or " + cfg("seconds", "donutPunchMissCooldownTicks")
                 + " after a miss."),
            text("Bleeding",
                 "Each stack bleeds " + cfg("hearts", "bleedDamagePerSecond") + " a second for "
                 + cfg("seconds", "bleedDurationTicks") + ", and stacks add up: two punches bleed twice as fast."
                 "$(br2)Nothing cures it. Milk, totems and Regeneration don't stop it, and neither does Block."),
            text("Time Skip",
                 head("X", "B") + "King Crimson skips the moment it would take to move: you blink "
                 + cfg("blocks", "timeSkipDistance") + " the way you are walking (forward if you aren't). You stop "
                 "short at walls, and climb a block on the way.$(br2)Cooldown " + cfg("seconds", "timeSkipCooldownTicks")
                 + "."),
            text("Epitaph",
                 head("C", "A") + "Epitaph, the face on King Crimson's forehead, sees the future for "
                 + cfg("seconds", "epitaphWindowTicks") + ". The first hit in that time never lands: you appear behind "
                 "whoever swung, and they are slowed and dazed. From projectiles you step aside."),
            text(None,
                 "Explosions can't be dodged.$(br2)You can fight on while Epitaph watches. Press " + key("C")
                 + " again to close it early.$(br2)Cooldown " + cfg("seconds", "epitaphCooldownTicks")
                 + ", from when it closes."),
            text("Time Erase",
                 head("V", "S") + "King Crimson erases " + cfg("seconds", "timeEraseDurationTicks") + " of time. "
                 "Everyone within " + cfg("blocks", "timeEraseRadius") + " is marked where they stand. Only you move "
                 "through the erased time: unseen, untouchable, " + cfg("times", "timeEraseSpeedBonus") + " as fast."),
            text(None,
                 "When it ends, everyone snaps back to where they were marked, as if nothing happened, and you stay "
                 "where you walked.$(br2)Attacking, or pressing " + key("V") + " again, ends it early.$(br2)Cooldown "
                 + cfg("seconds", "timeEraseCooldownTicks") + ", from the end."),
        ],
        "facts": [
            "King Crimson is the Stand of $(l)Diavolo$(), the secret boss of the gang Passione, in $(o)Golden Wind$(), "
            "Part 5 of JoJo's Bizarre Adventure.$(br2)Like many Stands, it is named after a band: the English rock "
            "band King Crimson.",
            "Its second face is $(l)Epitaph$(), named after a song on King Crimson's first album, $(o)In the Court of "
            "the Crimson King$() (1969). It lets Diavolo see a few seconds into the future.$(br2)His other self, "
            "Doppio, can use Epitaph too.",
            "In the story, nobody but Diavolo perceives erased time. Everyone else goes on through it as if on "
            "autopilot, and remembers none of it.$(br2)Its official stat card leaves its Durability, Precision and "
            "Potential unknown.",
        ],
    },
    {
        "id": "made_in_heaven",
        "name": "Made in Heaven",
        "user": "Enrico Pucci",
        "part": "Part 6: Stone Ocean",
        "stats": "B,\u221e,\u221e,A,C,A",
        "basic_attack": "rapid_strikes",
        "basic_attack_tier": "C",
        "tier": "S",
        "model": {"scale": 38, "lift": 0.08, "pivot": 0.47},
        "bust": (1.2, 2.75, -0.3),
        "pages": [
            text("Accelerated Time",
                 "$(l)Passive$()$(br2)While you have Made in Heaven, out or put away, you move "
                 + cfg("times", "madeInHeavenSpeedBonus") + " as fast and jump " + cfg("blocks", "madeInHeavenJumpBonus")
                 + " higher. Sprinting costs no more hunger than it normally would."),
            text("Afterimages",
                 "$(l)Passive$()$(br2)" + cfg("percent", "afterimagesChance") + " of the hits that come from someone "
                 "pass right through you, leaving a light blue mirage behind: " + cfg("percent", "afterimagesWorldChance")
                 + " during Accelerated World, and " + cfg("percent", "afterimagesResetChance") + " during Universe "
                 "Reset.$(br2)Explosions and damage over time always land."),
            text("Rapid Strikes",
                 key("basic_attack") + " with an empty hand while Made in Heaven is out: a combo of five, one every "
                 + cfg("seconds", "madeInHeavenStrikeCooldownTicks") + ", as far as you can reach, "
                 + cfg("hearts", "madeInHeavenStrikeDamage") + " each.$(br2)The fifth is a slam for "
                 + cfg("hearts", "madeInHeavenFinisherDamage") + " that knocks back and breaks a guard. Then it rests "
                 + cfg("seconds", "madeInHeavenStrikeRestTicks") + "."),
            text("Accelerated Rush",
                 head("Z", "A") + "You turn into light and dash " + cfg("value", "acceleratedRushDashes") + " times in "
                 "a star through the ground " + cfg("blocks", "acceleratedRushLength") + " ahead and "
                 + cfg("width", "acceleratedRushHalfWidth") + " across, ending where you started. Each dash through "
                 "something hits it for " + cfg("hearts", "acceleratedRushDamage") + " and stuns it, and Block can't "
                 "stop it.$(br2)Cooldown " + cfg("seconds", "acceleratedRushCooldownTicks") + "."),
            text("Knife Throw",
                 head("X", "B") + "You pull " + cfg("value", "knifeThrowKnives") + " knives from your pocket and throw "
                 "them in one swipe, and Made in Heaven speeds them up. Each hits for " + cfg("hearts", "knifeThrowDamage")
                 + " and bleeds for " + cfg("seconds", "knifeBleedDurationTicks") + ". Block halves them, like arrows."
                 "$(br2)Cooldown " + cfg("seconds", "knifeThrowCooldownTicks") + "."),
            text("Accelerated World",
                 head("C", "A") + "For " + cfg("seconds", "acceleratedWorldDurationTicks") + " time races around you: "
                 "you move " + cfg("times", "acceleratedWorldSpeedBonus") + " as fast, your other cooldowns run "
                 + cfg("x", "acceleratedWorldCooldownRate") + " as fast, and the sky and the weather fly by."),
            text(None,
                 "Within " + cfg("blocks", "acceleratedWorldRadius") + ", crops grow "
                 + cfg("x", "acceleratedWorldGrowthRate") + " as fast and furnaces cook "
                 + cfg("x", "acceleratedWorldFurnaceRate") + " as fast, and as it runs out every crop ripens and every "
                 "sapling becomes a tree.$(br2)Press " + key("C") + " again to end it. Cooldown "
                 + cfg("seconds", "acceleratedWorldCooldownTicks") + ", from the end."),
            text("Universe Reset",
                 head("V", "S") + "For " + cfg("seconds", "universeResetDurationTicks") + " the days race by, faster and "
                 "faster, all over the world. Everyone else within " + cfg("blocks", "universeResetRadius") + " nearly "
                 "freezes and can't attack, while you move " + cfg("times", "universeResetSpeedBonus") + " as fast."),
            text(None,
                 "Your hits don't land yet: they are stored. At the reset they all land at once (at most "
                 + cfg("hearts", "universeResetMaxDamage") + " on a player) and a new day dawns with clear skies. Other "
                 "Stand users near you lose all their abilities to cooldown.$(br2)" + key("V") + " again resets at "
                 "once. Cooldown " + cfg("seconds", "universeResetCooldownTicks") + ", from the reset."),
        ],
        "facts": [
            "Made in Heaven is the final Stand of $(l)Enrico Pucci$(), a priest, in $(o)Stone Ocean$(), Part 6 of "
            "JoJo's Bizarre Adventure.$(br2)It grew out of his first Stand, Whitesnake, through C-MOON, as DIO's notes "
            "on \"the way to Heaven\" said it would.",
            "The way to Heaven needed fourteen words, among them \"fig tart\" and, four times, \"rhinoceros beetle\", "
            "and a place: Cape Canaveral, under a new moon.$(br2)Its name is that of $(o)Made in Heaven$(), Queen's "
            "last album, released in 1995 after Freddie Mercury's death.",
            "It speeds up time for everything but living things, until the universe itself loops round. Pucci wanted "
            "a world where everyone knows their fate before it comes.$(br2)Its official stat card gives it infinite "
            "Speed and infinite Range.",
        ],
    },
    {
        "id": "wonder_of_u",
        "name": "Wonder of U",
        "user": "Toru",
        "part": "Part 8: JoJolion",
        # no official stat card: what the story shows (it reaches far and never lets up), the rest unknown
        "stats": "?,?,A,A,?,?",
        "basic_attack": "",
        "basic_attack_tier": "C",
        "tier": "S",
        "model": {"scale": 44, "lift": 0.08, "pivot": 0.0},
        "bust": (0.95, 2.3),
        "pages": [
            text("In the Game",
                 "Wonder of U's powers aren't in the game yet.$(br2)For now it comes out when you call it, stands "
                 "beside you leaning on its cane, and guards you with " + key("block") + " like any Stand. Its left "
                 "click stays yours."),
        ],
        "facts": [
            "Wonder of U is the Stand of $(l)Toru$(), in $(o)JoJolion$(), Part 8 of JoJo's Bizarre Adventure.$(br2)It "
            "walks around as an old man in a bowler hat, $(l)Satoru Akefu$(), head of the TG University Hospital: "
            "a name and a face stolen from a real doctor.",
            "Its power is $(l)calamity$(). Whoever pursues it, or even means to, meets misfortune from anything "
            "nearby: a raindrop, a kerb, a pencil can kill. It works on its own, from far away.$(br2)The only way "
            "to face it is not to chase it at all.",
            "Its name points to $(o)The Wonder of You$(), the song Elvis Presley made famous; the \"U\" is likely "
            "from Prince's $(o)I Wonder U$().$(br2)It never got an official stat card. Its range and its staying "
            "power are plain to see; the rest, nobody knows.",
        ],
    },
]

# ---------------------------------------------------------------- the basics
BASICS = [
    {
        "id": "what_is_a_stand",
        "name": "What Is a Stand?",
        "icon": MOD + ":stand_compendium",
        "pages": [
            text("What Is a Stand?",
                 "A $(thing)Stand$() is the power of its user's spirit, standing beside them with a shape and a will "
                 "of its own. It fights for them, guards them, and has abilities no one else has.$(br2)Only "
                 "$(thing)Stand users$() can see Stands, or hear them. Anyone else is just hit by nothing."),
            text(None,
                 "Call your Stand out with " + key("summon_stand") + ", and put it away the same way.$(br2)Every Stand "
                 "has a $(thing)tier$(), from F up to S. Only S-tier Stands have $(thing)passives$(): what they give "
                 "you all the time, out or put away."),
        ],
    },
    {
        "id": "controls",
        "name": "Controls",
        "icon": "minecraft:lever",
        "pages": [
            text("Controls",
                 "$(li)" + key("summon_stand") + ": summon or put away your Stand$(li)" + key("basic_attack")
                 + ": its basic attack$(li)" + key("block") + " (hold): block$(li)" + key("Z") + ", " + key("X") + ", "
                 + key("C") + ": its abilities$(li)" + key("V") + ": its ultimate$(br2)The mouse only works for "
                 "your Stand while it is out and your main hand is empty. Abilities work whatever you hold."),
            text(None,
                 "Each ability has its own cooldown: pressing it too soon tells you how long it has left.$(br2)You "
                 "can change every key under $(l)Crafting Requiem$() in Controls, and this book will show the new "
                 "ones."),
        ],
    },
    {
        "id": "getting_a_stand",
        "name": "Getting a Stand",
        "icon": MOD + ":empty_stand_disc",
        "pages": [
            text("Getting a Stand",
                 "$(thing)Wandering Traders$() sell a $(item)Stand Disc$() for every Stand, and $(item)Empty "
                 "Discs$(). A disc costs emerald blocks by its Stand's tier, from " + cfg("value", "standDiscPriceF")
                 + " for F up to " + cfg("value", "standDiscPriceS") + " for S.$(br2)Right click a disc to take its "
                 "Stand in. If you already have one, they swap: your old Stand goes into the disc."),
            text(None,
                 "An $(item)Empty Disc$() stores your Stand: you no longer have one, and the disc becomes its Stand "
                 "Disc.$(br2)Each Stand keeps its own cooldowns, so swapping in the middle of a fight gets nothing "
                 "back."),
            {"type": "patchouli:crafting", "recipe": MOD + ":stand_compendium",
             "text": "Lost your Compendium? Make another from a book and an Empty Disc."},
        ],
    },
    {
        "id": "blocking",
        "name": "Blocking",
        "icon": "minecraft:shield",
        "pages": [
            text("Blocking",
                 "Hold " + key("block") + " and your Stand stands guard in front of you. You move slower, and can't "
                 "sprint or attack.$(br2)Block only stops hits from in front of you. From there, other Stands' "
                 "attacks are stopped completely, and everything else does " + cfg("percent", "blockDamageMultiplier")
                 + " of its damage."),
            text(None,
                 "$(thing)Block breakers$() go straight through a guard and break it: you are slowed, and can't block "
                 "again for " + cfg("seconds", "guardBreakBlockCooldownTicks") + ".$(br2)Hits from behind, falls, "
                 "fire and bleeding aren't blocked at all."),
        ],
    },
    {
        "id": "tiers_and_stats",
        "name": "Tiers and Stats",
        "icon": "minecraft:nether_star",
        "pages": [
            text("Tiers",
                 "$(l)Stand tiers$() go F, D, C, B, A, and S at the top. An S-tier Stand can have any number of "
                 "S-tier abilities, an A-tier Stand at most one, and the rest none.$(br2)$(l)Ability tiers$(): F hurts "
                 "you, D is a hindrance, C is basic, B good, A great, and S is god-tier."),
            text("Stats",
                 "Each Stand has a $(thing)stat card$(), as in the original story: Power, Speed, Range, Durability, "
                 "Precision and Potential.$(br2)Each is graded from A (very strong) to E (very weak). $(l)?$() means "
                 "nobody knows, and $(l)\u221e$() means it has no limit."),
        ],
    },
    {
        "id": "training_dummy",
        "name": "Training Dummy",
        "icon": MOD + ":training_dummy",
        "pages": [
            {"type": "patchouli:spotlight", "item": MOD + ":training_dummy",
             "text": "A hay dummy to try your moves on. It never dies: over its head it counts all the damage it took, "
                     "and beside it, every recent hit."},
            text(None,
                 "Right click it with armor to dress it, and see how much the armor takes.$(br2)Crouch and right "
                 "click it for its menu: how long hits stay on show, reset, or pick it back up."),
        ],
    },
]


# ---------------------------------------------------------------- the gallery (client/book/StandGalleryComponent)
# Its tabs, in order: all of them, then each tier from the top (StandGalleryComponent.TABS).
TABS = ["all", "s", "a", "b", "c", "d", "f"]
CARDS_PER_PAGE = 6


def gallery_pages(tab):
    """A tab's pages: its cover, then its cards, six a page (at least one page, empty for a tier with none yet)."""
    count = sum(1 for stand in STANDS if tab == "all" or stand["tier"].lower() == tab)
    busts = ";".join("%s:%s=%s,%s,%s,%s" % (MOD, stand["id"], stand["bust"][0], stand["bust"][1], stand["model"]["pivot"],
                                            stand["bust"][2] if len(stand["bust"]) > 2 else 0) for stand in STANDS)
    pages = [{"type": MOD + ":stand_gallery", "tier": tab, "page": "cover", "busts": busts}]
    for page in range(max(1, -(-count // CARDS_PER_PAGE))):
        pages.append({"type": MOD + ":stand_gallery", "tier": tab, "page": str(page), "busts": busts})
    return pages


# ---------------------------------------------------------------- JSON
def stand_pages(stand, silhouette):
    """A Stand's pages: its profile, then (once known) its stat card, moves, move pages and facts."""
    model = stand["model"]
    profile = {
        "type": MOD + ":stand_profile",
        "stand": MOD + ":" + stand["id"],
        "user": "?" if silhouette else stand["user"],
        "part": "?" if silhouette else stand["part"],
        "silhouette": "true" if silhouette else "false",
        "model_scale": str(model["scale"]),
        "model_lift": str(model["lift"]),
        "model_pivot": str(model["pivot"]),
    }
    if silhouette:
        # its stat card all unknown, in the shadow's colour (its tier's would give the tier away)
        return [profile, {"type": MOD + ":stand_stats", "stand": MOD + ":" + stand["id"], "stats": "?,?,?,?,?,?",
                          "silhouette": "true"}]
    pages = [profile,
             {"type": MOD + ":stand_stats", "stand": MOD + ":" + stand["id"], "stats": stand["stats"],
              "silhouette": "false"},
             {"type": MOD + ":stand_moves", "stand": MOD + ":" + stand["id"], "basic_attack": stand["basic_attack"],
              "basic_attack_tier": stand["basic_attack_tier"]}]
    pages += stand["pages"]
    for i, fact in enumerate(stand["facts"]):
        pages.append(text("Did You Know?" if i == 0 else None, fact))
    return pages


def template(component, **fields):
    """A template with one of our components filling the page, its fields taken from the page's own."""
    entry = {"type": "patchouli:custom", "class": COMPONENTS + component, "x": 0, "y": 0}
    entry.update({name: "#" + name for name in fields})
    return {"components": [entry]}


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def write_book():
    write_json(BOOK_JSON, {
        "name": "item.%s.stand_compendium" % MOD,
        "landing_text": "book.%s.landing" % MOD,
        "subtitle": "book.%s.subtitle" % MOD,
        "book_texture": "patchouli:textures/gui/book_purple.png",
        "nameplate_color": "FFD94A",
        "dont_generate_book": True,
        "custom_book_item": MOD + ":stand_compendium",
        "use_resource_pack": True,
        "show_progress": False,
        "text_overflow_mode": "resize",
    })
    if os.path.isdir(CONTENT):
        shutil.rmtree(CONTENT)  # every file in it is made here: a Stand or page taken out leaves nothing behind
    write_json(os.path.join(CONTENT, "categories", "basics.json"), {
        "name": "Stand Basics",
        "description": "What a Stand is, how to get one, and how to fight with it.",
        "icon": "minecraft:knowledge_book",  # the book's own icon is the Index button's, beside it
        "sortnum": 0,
    })
    write_json(os.path.join(CONTENT, "categories", "stands.json"), {
        "name": "Stands",
        "description": "Every Stand, by tier. The ones you have never had are only shadows: take one in, and its "
                       "pages open.",
        "icon": MOD + ":empty_stand_disc",
        "sortnum": 1,
    })
    write_json(os.path.join(CONTENT, "categories", "stands_by_number.json"), {
        "name": "By Number",
        "description": "Every Stand's pages, by number.",
        "icon": MOD + ":empty_stand_disc",
        "parent": MOD + ":stands",
        "sortnum": 0,
    })
    for sortnum, tab in enumerate(TABS):
        write_json(os.path.join(CONTENT, "entries", "gallery", tab + ".json"), {
            "name": "All Stands" if tab == "all" else "%s Tier" % tab.upper(),
            "icon": "%s:%s" % (MOD, TIER_ICON % tab),
            "category": MOD + ":stands",
            "sortnum": sortnum,
            "read_by_default": True,
            "pages": gallery_pages(tab),
        })
    for sortnum, basic in enumerate(BASICS):
        write_json(os.path.join(CONTENT, "entries", "basics", basic["id"] + ".json"), {
            "name": basic["name"],
            "icon": basic["icon"],
            "category": MOD + ":basics",
            "sortnum": sortnum,
            "pages": basic["pages"],
        })
    for number, stand in enumerate(STANDS, start=1):
        flag = "%s:had_%s" % (MOD, stand["id"])
        # read_by_default: Patchouli lists unread entries first, which would shuffle the numbers
        write_json(os.path.join(CONTENT, "entries", "stands", stand["id"] + ".json"), {
            "name": stand["name"],
            "icon": "%s:%s_disc" % (MOD, stand["id"]),
            "category": MOD + ":stands_by_number",
            "sortnum": number,
            "read_by_default": True,
            "flag": flag,
            "pages": stand_pages(stand, False),
        })
        write_json(os.path.join(CONTENT, "entries", "stands", stand["id"] + "_unknown.json"), {
            "name": "???",
            "icon": MOD + ":empty_stand_disc",
            "category": MOD + ":stands_by_number",
            "sortnum": number,
            "read_by_default": True,
            "flag": "!" + flag,
            "pages": stand_pages(stand, True),
        })
    write_json(os.path.join(CONTENT, "templates", "stand_profile.json"), template(
        "StandProfileComponent", stand=1, user=1, part=1, silhouette=1, model_scale=1, model_lift=1, model_pivot=1))
    write_json(os.path.join(CONTENT, "templates", "stand_stats.json"), template(
        "StandStatsComponent", stand=1, stats=1, silhouette=1))
    write_json(os.path.join(CONTENT, "templates", "stand_moves.json"), template(
        "StandMovesComponent", stand=1, basic_attack=1, basic_attack_tier=1))
    write_json(os.path.join(CONTENT, "templates", "stand_gallery.json"), template(
        "StandGalleryComponent", tier=1, page=1, busts=1))
    longest = max((len(p.get("text", "")), p.get("title") or "") for s in STANDS + BASICS for p in s["pages"]
                  if isinstance(p, dict))
    print("longest page: %d characters (%s)" % longest)


# ---------------------------------------------------------------- the item icon
# A purple leather book (JoJo's purple), gold corners, a gold Stand Arrow's head on the cover, its pages' edges
# showing at the right and the bottom.
PALETTE = {
    ".": None,
    "K": (42, 20, 52),      # outline
    "S": (58, 24, 78),      # spine
    "P": (110, 48, 140),    # cover
    "p": (138, 72, 170),    # cover, lit edge
    "d": (84, 34, 108),     # cover, shadowed edge
    "G": (240, 196, 72),    # gold
    "g": (176, 124, 34),    # gold, shaded
    "W": (240, 232, 210),   # pages
    "w": (204, 190, 160),   # pages, shaded
}
ICON = [
    "................",
    "..KKKKKKKKKKKK..",
    "..KSGGpppppGGK..",
    "..KSGpPPPPPpGKW.",
    "..KSpPPPGPPPdKW.",
    "..KSpPPGGGPPdKw.",
    "..KSpPGGGGGPdKW.",
    "..KSpPgPGPgPdKw.",
    "..KSpPPPGPPPdKW.",
    "..KSpPPPgPPPdKw.",
    "..KSpPPPGPPPdKW.",
    "..KSpPPgGgPPdKw.",
    "..KSGGdddddGGKW.",
    "..KKKKKKKKKKKKw.",
    "...WwWwWwWwWwW..",
    "................",
]


def write_icon():
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for row, line in enumerate(ICON):
        assert len(line) == 16, "icon row %d is %d wide" % (row, len(line))
        for col, ch in enumerate(line):
            colour = PALETTE[ch]
            if colour is not None:
                image.putpixel((col, row), colour + (255,))
    os.makedirs(os.path.dirname(ICON_OUT), exist_ok=True)
    image.save(ICON_OUT)
    write_json(ITEM_MODEL_OUT, {"parent": "minecraft:item/generated",
                                "textures": {"layer0": MOD + ":item/stand_compendium"}})
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    preview = Image.new("RGBA", (16 * 24 + 48, 16 * 24), (139, 139, 139, 255))
    preview.alpha_composite(image.resize((16 * 24, 16 * 24), Image.NEAREST))
    preview.alpha_composite(image.resize((32, 32), Image.NEAREST), (16 * 24 + 8, 8))
    preview.alpha_composite(image, (16 * 24 + 16, 48))
    preview.save(os.path.join(PREVIEW_DIR, "icon.png"))


# ---------------------------------------------------------------- the gallery's tier icons
# Each tier's {light, main, dark}: ModColors.BOOK_CARD_* (must match), and S's rainbow (BOOK_PRISM).
CARD_COLOURS = {
    "f": (0x8EC2FF, 0x3C82F0, 0x163E9A),
    "d": (0x9BEF8A, 0x3FC04E, 0x17702A),
    "c": (0xFFF08A, 0xFFCC1A, 0xA87A00),
    "b": (0xFFC78A, 0xFF8C1A, 0xA84700),
    "a": (0xFF8C8C, 0xEE2A3E, 0x8A0F1E),
    "s": (0xFFFFFF, 0xE4E6F8, 0x8E94C4),
    "all": (0x5A2A7A, 0x3A1850, 0x1C0A28),
}
PRISM = [0xFF4D6A, 0xFF9A3C, 0xFFE14D, 0x5BE36B, 0x4DD2FF, 0x6C7BFF, 0xC36BFF]
GLYPHS = {
    "s": [".###.", "#...#", "#....", ".###.", "....#", "#...#", ".###."],
    "a": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "b": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
    "c": [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
    "d": ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
    "f": ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
    "all": ["...#...", "..###..", "#######", ".#####.", "..###..", ".##.##.", ".#...#."],  # a star
}


def rgb(colour):
    return ((colour >> 16) & 0xFF, (colour >> 8) & 0xFF, colour & 0xFF)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def tier_icon(tab):
    """A tab's 16x16 badge: a rounded box in its colours, striped, its letter (a star for all) in white, outlined."""
    light, main, dark = (rgb(c) for c in CARD_COLOURS[tab])
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(1, 15):
        for x in range(1, 15):
            corner = (x in (1, 14)) and (y in (1, 14))
            if corner:
                continue
            edge = x in (1, 14) or y in (1, 14) or ((x in (2, 13)) and (y in (2, 13)))
            if edge:
                colour = dark
            else:
                colour = mix(light, main, (y - 2) / 11)
                if tab == "all":
                    band = ((x + y) // 3) % 6
                    colour = mix(colour, rgb(CARD_COLOURS["fdcbas"[band]][1]), 0.75)
                elif (x + y) % 5 == 0:
                    colour = mix(colour, (255, 255, 255), 0.3)
                if tab == "s" and 11 <= x + y <= 17:
                    colour = mix(colour, rgb(PRISM[(x + y - 11) % len(PRISM)]), 0.55)
            image.putpixel((x, y), colour + (255,))
    glyph = GLYPHS[tab]
    width = len(glyph[0])
    left = (16 - width) // 2
    top = 4
    filled = {(left + gx, top + gy) for gy, row in enumerate(glyph) for gx, ch in enumerate(row) if ch == "#"}
    outline = {(px + dx, py + dy) for px, py in filled for dx in (-1, 0, 1) for dy in (-1, 0, 1)} - filled
    for px, py in outline:
        if 1 <= px <= 14 and 1 <= py <= 14:
            image.putpixel((px, py), (20, 10, 28, 255))
    for px, py in filled:
        image.putpixel((px, py), (255, 255, 255, 255))
    return image


def write_tier_icons():
    icons = []
    for tab in TABS:
        icon = tier_icon(tab)
        path = os.path.join(ASSETS, *(TIER_ICON % tab).split("/"))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        icon.save(path)
        icons.append(icon)
    preview = Image.new("RGBA", (len(icons) * 136 + 8, 144), (238, 228, 200, 255))
    for i, icon in enumerate(icons):
        preview.alpha_composite(icon.resize((128, 128), Image.NEAREST), (8 + i * 136, 8))
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    preview.save(os.path.join(PREVIEW_DIR, "tier_icons.png"))


def main():
    write_book()
    write_icon()
    write_tier_icons()
    for path in (BOOK_JSON, CONTENT, ICON_OUT, ITEM_MODEL_OUT, os.path.join(PREVIEW_DIR, "icon.png")):
        print("wrote", os.path.relpath(path, ROOT))


if __name__ == "__main__":
    main()
