"""Made in Heaven's throwing knife (Knife Throw): a 16x16 sprite, drawn lying flat with the tip to the right, and the
item-style model that extrudes it (one pixel thick, like a held item). The knife is never an item: the model is loaded
on its own and drawn by the thrown knife's renderer and by the hand that throws them.

Run from the repo root:  python tools/knife/make_knife.py
Writes:
  src/main/resources/assets/craftingrequiem/textures/item/made_in_heaven_knife.png
  src/main/resources/assets/craftingrequiem/models/item/made_in_heaven_knife.json
  previews/knife/knife.png (the sprite, big, on a light and a dark ground)
Needs Pillow.
"""
import json
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem")
TEX_OUT = os.path.join(ASSETS, "textures", "item", "made_in_heaven_knife.png")
MODEL_OUT = os.path.join(ASSETS, "models", "item", "made_in_heaven_knife.json")
PREVIEW_DIR = os.path.join(ROOT, "previews", "knife")

# The knife runs along rows 7 and 8 (the model's middle), the pommel at x=1, the tip at x=14.
# KnifeRenderer.TIP_X and HALF_LENGTH must match: the tip's right edge is at 15/16.
# All greys and black, no white (the user's ask): a grey blade with a darker spine and a lighter (still grey) edge,
# a black handle, dark grey guard and pommel.
STEEL_SPINE = (92, 96, 104)
STEEL = (122, 127, 135)
STEEL_SHINE = (142, 147, 155)
EDGE = (160, 165, 173)
GUARD = (56, 58, 64)
GUARD_SHINE = (80, 83, 90)
HANDLE = (20, 20, 23)
HANDLE_WRAP = (42, 42, 48)
POMMEL = (72, 74, 82)

PIXELS = {}


def put(x, y, colour):
    PIXELS[(x, y)] = colour


# pommel
put(1, 7, POMMEL)
put(1, 8, GUARD)
# handle: dark, with a lighter wrap every other pixel (offset between the rows, so it reads as a spiral)
for x in range(2, 6):
    put(x, 7, HANDLE_WRAP if x % 2 == 0 else HANDLE)
    put(x, 8, HANDLE if x % 2 == 0 else HANDLE_WRAP)
# guard: taller than the handle and the blade
for y in range(6, 10):
    put(6, y, GUARD_SHINE if y in (6, 7) else GUARD)
# blade: a spine row over a bright edge row, the edge stopping two pixels short so it tapers to a one-pixel tip
for x in range(7, 14):
    put(x, 7, STEEL_SPINE if x < 9 else STEEL)
for x in range(7, 13):
    put(x, 8, EDGE if x > 8 else STEEL_SHINE)
put(9, 7, STEEL_SHINE)
put(14, 7, STEEL_SHINE)


def sprite():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y), c in PIXELS.items():
        img.putpixel((x, y), c + (255,))
    return img


def check(img):
    xs = [x for (x, _), _ in PIXELS.items()]
    assert min(xs) == 1 and max(xs) == 14, ("the knife should run from x=1 to x=14", min(xs), max(xs))
    assert img.getpixel((14, 7))[3] == 255 and img.getpixel((14, 8))[3] == 0, "the tip should be one pixel"
    print("checks passed: the knife runs x=1..14 along rows 7-8, one-pixel tip")


def main():
    img = sprite()
    check(img)
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)
    img.save(TEX_OUT)
    print("wrote", os.path.relpath(TEX_OUT, ROOT))
    os.makedirs(os.path.dirname(MODEL_OUT), exist_ok=True)
    with open(MODEL_OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"parent": "minecraft:item/generated",
                   "textures": {"layer0": "craftingrequiem:item/made_in_heaven_knife"}}, f, indent=2)
        f.write("\n")
    print("wrote", os.path.relpath(MODEL_OUT, ROOT))

    os.makedirs(PREVIEW_DIR, exist_ok=True)
    big = img.resize((16 * 24, 16 * 24), Image.NEAREST)
    sheet = Image.new("RGBA", (big.width * 2 + 24, big.height + 16), (30, 29, 38, 255))
    light = Image.new("RGBA", big.size, (196, 214, 170, 255))  # grass-ish
    light.alpha_composite(big)
    dark = Image.new("RGBA", big.size, (58, 60, 70, 255))
    dark.alpha_composite(big)
    sheet.paste(light, (8, 8))
    sheet.paste(dark, (big.width + 16, 8))
    sheet.save(os.path.join(PREVIEW_DIR, "knife.png"))
    print("wrote previews in", os.path.relpath(PREVIEW_DIR, ROOT))


if __name__ == "__main__":
    main()
