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
import re
import shutil

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RESOURCES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RESOURCES, "assets", "craftingrequiem")
BOOK_JSON = os.path.join(RESOURCES, "data", "craftingrequiem", "patchouli_books", "stand_compendium", "book.json")
CONTENT = os.path.join(ASSETS, "patchouli_books", "stand_compendium", "en_us")
ICON_OUT = os.path.join(ASSETS, "textures", "item", "stand_compendium.png")
TIER_ICON = "textures/gui/stand_compendium/tier_%s.png"  # the gallery's entries' icons
MOD_COLORS = os.path.join(ROOT, "src", "main", "java", "com", "reg21meme", "jojo", "ModColors.java")


def tier_letter(tier):
    """A tier's letter, bold in the colour the book writes that tier in (ModColors.BOOK_TIER_<tier>, read from there)."""
    with open(MOD_COLORS, encoding="utf-8") as f:
        colour = re.search(r"BOOK_TIER_%s = 0x[0-9A-Fa-f]{2}([0-9A-Fa-f]{6});" % tier, f.read()).group(1)
    return "$(#%s)$(l)%s$()" % (colour.upper(), tier)
ITEM_MODEL_OUT = os.path.join(ASSETS, "models", "item", "stand_compendium.json")
PREVIEW_DIR = os.path.join(ROOT, "previews", "stand_compendium")

MOD = "craftingrequiem"
COMPONENTS = "com.reg21meme.jojo.client.book."

KEYS = {"Z": "ability_1", "X": "ability_2", "C": "ability_3", "V": "ultimate"}


def key(slot):
    """The key the player has on a slot (Z/X/C/V, or basic_attack, block, summon_stand)."""
    return "$(k:%s.%s)" % (MOD, KEYS.get(slot, slot))


def head(slot, tier, extra=""):
    """A move page's first line: its key, its tier (in its colour, as on the moves page) and anything else (block
    breaker)."""
    line = "$(l)%s$() \u00b7 Tier %s" % (key(slot), tier_letter(tier))
    if extra:
        line += " \u00b7 " + extra
    return line + "$(br2)"


def cfg(fmt, *names):
    """A config value, filled in by the game: $(jojo:hearts:donutPunchDamage) -> "4 hearts". Several are added up, and
    "reach" is a player's own melee reach (3): cfg("blocks", "reach", "standExtraReach") -> "4 blocks"."""
    return "$(jojo:%s:%s)" % (fmt, "+".join(names))


def footer(cooldown=None, reach=None):
    """A move page's last lines: its cooldown and its range, so the text never has to say them (the user's ask)."""
    lines = (["Cooldown " + cooldown] if cooldown else []) + (["Range " + reach] if reach else [])
    return "$(br2)" + "$(br)".join(lines)


def text(title, body):
    page = {"type": "patchouli:text", "text": body}
    if title:
        page["title"] = title
    return page


# ---------------------------------------------------------------- the Stands, in ModStands' order (their numbers)
# tier: its Stand tier, as in ModStands (the game checks). stats: Power, Speed, Range, Durability, Precision, Potential,
# as on the original story's stat cards (A..E, ? or ∞). model: how its model fits Patchouli's entity frame (106x106):
# GUI units per block, blocks its feet sit above the frame's bottom, blocks behind its origin it turns round (a model
# that sits back from its origin, like Made in Heaven; it must stay in the frame all the way round). bust: the heights
# (blocks, before the 0.9375 Stands are drawn at) its gallery card shows, from its chest to just over its head, and how
# far right (blocks) to move it so its head sits in the middle of the card (Made in Heaven's rider is ahead of its
# middle). facts: its "Did You Know?" pages, at most two (the user's ask).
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
                 head("basic_attack", "C") + "King Crimson swipes at what you aim at for "
                 + cfg("hearts", "kingCrimsonChopDamage") + ".$(br2)Click again, or hold, for a combo of three. It "
                 "swipes with the right hand, then the left, then X-slashes with both for "
                 + cfg("hearts", "kingCrimsonChopFinisherDamage") + "."
                 + footer(cfg("seconds", "kingCrimsonChopCooldownTicks"),
                          cfg("blocks", "reach", "standExtraReach", "kingCrimsonChopExtraReach"))),
            text("Donut Punch",
                 head("Z", "A", "block breaker") + "King Crimson winds up for " + cfg("seconds", "donutPunchWindupTicks")
                 + ", then punches clean through what you aim at for " + cfg("hearts", "donutPunchDamage") + " that "
                 "nothing can lower. It leaves a stack of Bleeding."
                 + footer(cfg("seconds", "donutPunchCooldownTicks") + ", " + cfg("seconds", "donutPunchMissCooldownTicks")
                          + " on a miss",
                          cfg("blocks", "reach", "standExtraReach", "kingCrimsonChopExtraReach", "donutPunchExtraReach"))),
            text("Bleeding",
                 "Each stack bleeds " + cfg("hearts", "bleedDamagePerSecond") + " a second for "
                 + cfg("seconds", "bleedDurationTicks") + ". Stacks add up, so two punches bleed twice as fast."
                 "$(br2)Nothing cures it. Milk, totems and Regeneration don't stop it."),
            text("Time Skip",
                 head("X", "B") + "King Crimson skips the moment it would take to move. You blink the way you are "
                 "walking, or forward if you aren't. You stop short at walls, and climb a block on the way."
                 + footer(cfg("seconds", "timeSkipCooldownTicks"), cfg("blocks", "timeSkipDistance"))),
            text("Epitaph",
                 head("C", "A") + "Epitaph, the face on King Crimson's forehead, sees the future for "
                 + cfg("seconds", "epitaphWindowTicks") + ". The first hit in that time never lands. You appear behind "
                 "whoever swung, and they are slowed and dazed. From projectiles you step aside. Press " + key("C")
                 + " again to close it early."
                 + footer(cfg("seconds", "epitaphCooldownTicks"))),
            text("Time Erase",
                 head("V", "S") + "King Crimson erases " + cfg("seconds", "timeEraseDurationTicks") + " of time, and "
                 "only you move through it. When it ends, everyone around you snaps back to where they stood. "
                 "Attacking, or pressing " + key("V") + " again, ends it early."
                 + footer(cfg("seconds", "timeEraseCooldownTicks"), cfg("blocks", "timeEraseRadius"))),
        ],
        # one page (the user's ask)
        "facts": [
            "King Crimson is the Stand of $(l)Diavolo$(), the secret boss of the gang Passione, in $(o)Golden Wind$(). "
            "It is named after the English rock band King Crimson.$(br2)Its second face, $(l)Epitaph$(), is named "
            "after a song on the band's first album. It lets Diavolo, and his other self $(l)Doppio$(), see a few "
            "seconds into the future.",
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
        "model": {"scale": 40, "lift": 0.08, "pivot": 0.47},
        # its card: the rider's head in the middle, framed as it was when the card's model turned round its pivot
        # (a card never turns, so it has none now: the card moved 0.176 of its scale right and 0.061 up)
        "bust": (1.1353, 2.6853, -0.1239),
        "pages": [
            text("Accelerated Time",
                 "$(l)Passive$()$(br2)While you have Made in Heaven, out or put away, you move "
                 + cfg("times", "madeInHeavenSpeedBonus") + " as fast and jump " + cfg("blocks", "madeInHeavenJumpBonus")
                 + " higher."),
            text("Afterimages",
                 "$(l)Passive$()$(br2)" + cfg("percent", "afterimagesChance") + " of the hits that come from someone "
                 "pass right through you, leaving a light blue mirage behind. That goes up to "
                 + cfg("percent", "afterimagesWorldChance") + " during Accelerated World, and "
                 + cfg("percent", "afterimagesResetChance") + " during Universe Reset."),
            text("Rapid Strikes",
                 head("basic_attack", "C") + "Made in Heaven strikes what you aim at for "
                 + cfg("hearts", "madeInHeavenStrikeDamage") + ".$(br2)Click again, or hold, for a combo of five. The "
                 "fifth is a slam for " + cfg("hearts", "madeInHeavenFinisherDamage") + " that knocks back and breaks a "
                 "guard."
                 + footer(cfg("seconds", "madeInHeavenStrikeCooldownTicks"),
                          cfg("blocks", "reach", "madeInHeavenStrikeExtraReach"))),
            text("Accelerated Rush",
                 head("Z", "A") + "You turn into light and dash " + cfg("value", "acceleratedRushDashes") + " times in "
                 "a star in front of you, ending where you started. Each dash through something hits it for "
                 + cfg("hearts", "acceleratedRushDamage") + " and stuns it."
                 + footer(cfg("seconds", "acceleratedRushCooldownTicks"),
                          cfg("value", "acceleratedRushLength") + " x " + cfg("width", "acceleratedRushHalfWidth"))),
            text("Knife Throw",
                 head("X", "B") + "You pull " + cfg("value", "knifeThrowKnives") + " knives from your pocket and throw "
                 "them in one swipe, and Made in Heaven speeds them up. Each hits for " + cfg("hearts", "knifeThrowDamage")
                 + " and bleeds for " + cfg("seconds", "knifeBleedDurationTicks") + "."
                 # how far they aim (KnifeThrow.AIM_RANGE); they fly on further
                 + footer(cfg("seconds", "knifeThrowCooldownTicks"), "64 blocks")),
            # one page (the user's ask)
            text("Accelerated World",
                 head("C", "A") + "For " + cfg("seconds", "acceleratedWorldDurationTicks") + " you move "
                 + cfg("times", "acceleratedWorldSpeedBonus") + " as fast, your other cooldowns run "
                 + cfg("x", "acceleratedWorldCooldownRate") + " as fast, and the sky and weather fly by.$(br2)Life "
                 "around you grows " + cfg("x", "acceleratedWorldGrowthRate") + " as fast and machines work "
                 + cfg("x", "acceleratedWorldFurnaceRate") + " as fast. Press " + key("C") + " again to end it."
                 + footer(cfg("seconds", "acceleratedWorldCooldownTicks"), cfg("blocks", "acceleratedWorldRadius"))),
            text("Universe Reset",
                 head("V", "S") + "For " + cfg("seconds", "universeResetDurationTicks") + " the days race by, faster and "
                 "faster, all over the world. Everyone else near you nearly freezes and can't attack, while you move "
                 + cfg("times", "universeResetSpeedBonus") + " as fast."),
            text(None,
                 "Your hits are stored, and at the reset they all land at once, at most "
                 + cfg("hearts", "universeResetMaxDamage") + " on a player. A new day dawns with clear skies, and other "
                 "Stand users near you lose all their abilities to cooldown.$(br2)Press " + key("V") + " again to reset "
                 "at once."
                 + footer(cfg("seconds", "universeResetCooldownTicks"), cfg("blocks", "universeResetRadius"))),
        ],
        "facts": [
            "Made in Heaven is the final Stand of $(l)Enrico Pucci$(), a priest, in $(o)Stone Ocean$(). It grew out of "
            "his first Stand, Whitesnake, as DIO's notes on \"the way to Heaven\" said it would.$(br2)It is named after "
            "Queen's last album, released in 1995 after Freddie Mercury's death.",
            "The way to Heaven needed fourteen words, among them \"fig tart\" and \"rhinoceros beetle\", and a place, "
            "Cape Canaveral, under a new moon.$(br2)It speeds up time for everything but living things, until the "
            "universe itself loops round. Pucci wanted a world where everyone knows their fate before it comes.",
        ],
    },
    {
        "id": "wonder_of_u",
        "name": "Wonder of U",
        "user": "Toru",
        "part": "Part 8: JoJolion",
        # no official stat card: what the story shows (it reaches far and never lets up), the rest unknown
        "stats": "?,?,A,A,?,?",
        "basic_attack": "cane_strikes",
        "basic_attack_tier": "C",
        "tier": "S",
        "model": {"scale": 44, "lift": 0.08, "pivot": 0.0},
        "bust": (0.95, 2.3),
        "pages": [
            text("Calamity",
                 "$(l)Passive$()$(br2)While you have Wonder of U, out or put away, whoever chases you meets bad luck. "
                 "Right beside you it strikes every " + cfg("seconds", "calamityNearTicks") + ", and "
                 + cfg("blocks", "calamityRange") + " away every " + cfg("seconds", "calamityFarTicks") + ".$(br2)It "
                 "comes from what is around them. A falling anvil, a slip on ice, their own bow. Anyone you protect "
                 "with an $(item)Omamori$() is spared."),
            text("Cane Strikes",
                 head("basic_attack", "C") + "Wonder of U strikes what you aim at with its cane for "
                 + cfg("hearts", "wonderOfUCaneDamage") + ".$(br2)Click again, or hold, for a combo of three. It cuts, "
                 "thrusts, then swings with both hands for " + cfg("hearts", "wonderOfUCaneFinisherDamage") + " and "
                 "knocks back."
                 + footer(cfg("seconds", "wonderOfUCaneCooldownTicks"),
                          cfg("blocks", "reach", "standExtraReach", "wonderOfUCaneExtraReach"))),
            text("Akefu Step",
                 head("Z", "A") + "You step behind someone chasing you that you look at, facing their back.$(br2)For "
                 + cfg("seconds", "akefuStepHiddenTicks") + " after, only those who were chasing you can see you, so no "
                 "one new can start. Whoever you hit sees you again."
                 + footer(cfg("seconds", "akefuStepCooldownTicks"), cfg("blocks", "akefuStepReach"))),
            text("Object Strike",
                 head("X", "B") + "You tear out the block you look at, or one beside you, and it floats at your side. "
                 "Press again and it flies at someone chasing you.$(br2)The better a block stands up to TNT, the harder "
                 "it hits. Dirt hits for " + cfg("strike", "0.5") + " and obsidian for " + cfg("strike", "1200") + "."
                 + footer(cfg("seconds", "objectStrikeCooldownTicks"), cfg("blocks", "objectStrikeRange"))),
            text("Rainfall",
                 head("C", "B") + "For " + cfg("seconds", "rainfallDurationTicks") + " it rains all around you, and the "
                 "rain moves with you. The real weather never changes.$(br2)Bad luck finds anyone chasing you "
                 + cfg("x", "rainfallMeterRate") + " as fast. Out in the open it is always the raindrops. Press "
                 + key("C") + " again to end it."
                 + footer(cfg("seconds", "rainfallCooldownTicks"), cfg("blocks", "rainfallRadius"))),
            text("Flow of Calamity",
                 head("V", "S") + "Everyone chasing you meets bad luck, faster and faster, for "
                 + cfg("seconds", "flowOfCalamityDurationTicks") + ". No mob can make you its target. Anyone who "
                 "starts chasing you joins them.$(br2)At the end a disaster strikes each of them for "
                 + cfg("hearts", "flowOfCalamityDisasterDamage") + " plus " + cfg("percent", "flowOfCalamityDisasterHealthShare")
                 + " of their max health. Press " + key("V") + " again to bring it at once."
                 + footer(cfg("seconds", "flowOfCalamityCooldownTicks"), cfg("blocks", "flowOfCalamityRadius"))),
        ],
        "facts": [
            "Wonder of U is the Stand of $(l)Toru$(), in $(o)JoJolion$(). It walks around as an old man in a bowler "
            "hat, $(l)Satoru Akefu$(), head of the TG University Hospital.$(br2)Its name points to $(o)The Wonder of "
            "You$(), the song Elvis Presley made famous.",
            "Its power is $(l)calamity$(). Whoever pursues it, or even means to, meets misfortune from anything nearby. "
            "A raindrop, a kerb or a pencil can kill. It works on its own, from far away.$(br2)The only way to face it "
            "is not to chase it at all.",
        ],
    },
]

# ---------------------------------------------------------------- the basics
# What a Stand is: the Stand Basics category's own page (the user's ask), not an entry.
WHAT_IS_A_STAND = ("A $(thing)Stand$() is your spirit, given a shape. It fights for you, and only other Stand users can "
                   "see it.$(br2)Press " + key("summon_stand") + " to call it out. It only attacks while your hand is "
                   "empty or in Joseph's Glove.")

BASICS = [
    {
        "id": "getting_a_stand",
        "name": "Getting a Stand",
        "icon": MOD + ":empty_stand_disc",
        "pages": [
            text("Getting a Stand",
                 "$(thing)Wandering Traders$() sell a $(item)Stand Disc$() for every Stand, and $(item)Empty "
                 "Discs$(). A disc costs emerald blocks by its Stand's tier, from " + cfg("value", "standDiscPriceF")
                 + " for F up to " + cfg("value", "standDiscPriceS") + " for S.$(br2)Right click a disc to take its "
                 "Stand in. If you already have one, they swap and your old Stand goes into the disc."),
            text(None,
                 "An $(item)Empty Disc$() stores your Stand. You no longer have one, and the disc becomes its Stand "
                 "Disc."),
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
                 "$(thing)Block breakers$() go straight through a guard and break it. You are slowed, and can't block "
                 "again for " + cfg("seconds", "guardBreakBlockCooldownTicks") + ".$(br2)Hits from behind, falls, "
                 "fire and bleeding aren't blocked at all."),
        ],
    },
]

# ---------------------------------------------------------------- the items (the user's ask: a tab of their own)
# Basic info on each item, not on the Stands (a disc's page is about discs, not its Stand).
OMAMORI = ["king_crimson", "the_hand", "sticky_fingers", "star_platinum"]  # ModItems.OMAMORI, in its order

ITEMS = [
    {
        "id": "stand_discs",
        "name": "Stand Discs",
        "icon": MOD + ":" + STANDS[0]["id"] + "_disc",
        "pages": [
            # every Stand's disc in turn
            {"type": "patchouli:spotlight", "item": ",".join("%s:%s_disc" % (MOD, s["id"]) for s in STANDS),
             "title": "Stand Disc",
             "text": "A $(item)Stand Disc$() holds a Stand. Right click it to take that Stand in. If you already "
                     "have one, they swap and your old Stand goes into the disc.$(br2)Wandering Traders sell one for "
                     "every Stand, for emerald blocks by its tier."},
            {"type": "patchouli:spotlight", "item": MOD + ":empty_stand_disc",
             "text": "An $(item)Empty Disc$() stores your Stand. You no longer have one, and the disc becomes its "
                     "Stand Disc.$(br2)Wandering Traders sell these too."},
        ],
    },
    {
        "id": "joseph_glove",
        "name": "Joseph's Glove",
        "icon": MOD + ":joseph_glove",
        "pages": [
            {"type": "patchouli:spotlight", "item": MOD + ":joseph_glove",
             "text": "A plain leather glove. Your Stand still fights while you wear it, as if your hand were empty."},
            {"type": "patchouli:crafting", "recipe": MOD + ":joseph_glove"},
        ],
    },
    {
        "id": "omamori",
        "name": "Omamori",
        "icon": MOD + ":" + OMAMORI[0] + "_omamori",
        "pages": [
            # the four in turn
            {"type": "patchouli:spotlight", "item": ",".join("%s:%s_omamori" % (MOD, o) for o in OMAMORI),
             "title": "Omamori",
             "text": "Lucky charms themed after Stands.$(br2)Hold one and look at a mob or player, then right click "
                     "to protect them from your Wonder of U. They glow green while protected and red while not."},
        ],
    },
    {
        "id": "training_dummy",
        "name": "Training Dummy",
        "icon": MOD + ":training_dummy",
        "pages": [
            {"type": "patchouli:spotlight", "item": MOD + ":training_dummy",
             "text": "A dummy that never dies and shows the damage of every hit. Right click it with armor to dress "
                     "it, or crouch and right click it for its menu."},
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
    busts = ";".join("%s:%s=%s,%s,%s" % (MOD, stand["id"], stand["bust"][0], stand["bust"][1],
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
    assert len(stand["facts"]) <= 2, "%s: Did You Know? is at most two pages" % stand["id"]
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
        "description": WHAT_IS_A_STAND,
        "icon": "minecraft:knowledge_book",  # the book's own icon is the Index button's, beside it
        "sortnum": 0,
    })
    write_json(os.path.join(CONTENT, "categories", "stands.json"), {
        "name": "Stands",
        # what the tiers are (the user's ask, here rather than in a chapter of its own)
        "description": "Every Stand, by tier.$(br2)Stand tiers go " + ", ".join(tier_letter(t) for t in "FDCBA")
                       + " and " + tier_letter("S") + " at the top. An S-tier Stand can have any number of S-tier "
                       "abilities, an A-tier Stand one, and the rest none. S-tier Stands also have a passive.",
        "icon": MOD + ":empty_stand_disc",
        "sortnum": 1,
    })
    write_json(os.path.join(CONTENT, "categories", "items.json"), {
        "name": "Items",
        "description": "Items for Stand users.",
        "icon": MOD + ":joseph_glove",
        "sortnum": 2,
    })
    write_json(os.path.join(CONTENT, "categories", "stands_by_number.json"), {
        "name": "Every Stand",
        "description": "",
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
    for sortnum, item in enumerate(ITEMS):
        # read_by_default: Patchouli lists unread entries first, which would shuffle their order
        write_json(os.path.join(CONTENT, "entries", "items", item["id"] + ".json"), {
            "name": item["name"],
            "icon": item["icon"],
            "category": MOD + ":items",
            "sortnum": sortnum,
            "read_by_default": True,
            "pages": item["pages"],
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
    longest = max((len(p.get("text", "")), p.get("title") or "") for s in STANDS + BASICS + ITEMS for p in s["pages"]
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
