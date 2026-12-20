"""Generates the 16x16 test_item texture and an upscaled preview.

Run from the repo root:  python tools/test_item/make_test_item.py
Outputs:
  src/main/resources/assets/craftingrequiem/textures/item/test_item.png
  previews/test_item/test_item_x16.png
"""
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "common"))
from png import upscale, write_png  # noqa: E402

CLEAR = (0, 0, 0, 0)
OUTLINE = (40, 16, 64, 255)      # deep purple
GOLD_DARK = (176, 112, 24, 255)
GOLD = (232, 176, 48, 255)
GOLD_LIGHT = (255, 232, 128, 255)
GEM = (200, 64, 220, 255)        # magenta gem

# A gold diamond-shaped badge with a magenta gem in the middle.
SIZE = 16
c = 7.5
pixels = []
for y in range(SIZE):
    row = []
    for x in range(SIZE):
        d = abs(x - c) + abs(y - c)  # diamond distance
        if d > 7.5:
            p = CLEAR
        elif d > 6.5:
            p = OUTLINE
        elif d <= 2.5:
            p = GOLD_LIGHT if (d <= 1.0 and x < c and y < c) else GEM  # gem with a glint
        elif d <= 3.5:
            p = OUTLINE
        else:
            # light from the top-left
            p = GOLD_LIGHT if (x + y) < 11 else GOLD if (x + y) < 19 else GOLD_DARK
        row.append(p)
    pixels.append(row)

tex = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures", "item", "test_item.png")
prev = os.path.join(ROOT, "previews", "test_item", "test_item_x16.png")
os.makedirs(os.path.dirname(tex), exist_ok=True)
os.makedirs(os.path.dirname(prev), exist_ok=True)
write_png(tex, pixels)
write_png(prev, upscale(pixels, 16))
print("wrote", tex)
print("wrote", prev)
