"""Wonder of U's Calamity: the icons of the effects its bad luck leaves (18x18 pixel art, like Bleeding's).

Writes:
  textures/mob_effect/twisted_ankle.png  Steve's leg, its shoe knocked aside at the ankle, with red pain marks
  textures/mob_effect/cramp.png          Wonder of U's face (the user's ask: its bad luck gives it)
Preview: previews/calamity/icons.png (12x, on dark and light)."""
import os
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures", "mob_effect")
PREVIEW_DIR = os.path.join(ROOT, "previews", "calamity")

PAIN = {
    "r": (224, 36, 36, 255),    # pain
    "R": (255, 120, 90, 255),   # pain, bright
}

# Steve's leg: his blue trousers and grey shoe, the shoe knocked a pixel aside at the ankle
LEG = {
    ".": (0, 0, 0, 0),
    "o": (28, 24, 44, 255),     # outline
    "C": (80, 84, 180, 255),    # trousers, light edge
    "c": (58, 62, 150, 255),    # trousers
    "k": (51, 55, 138, 255),    # the cloth's grain
    "D": (36, 38, 104, 255),    # trousers, side
    "G": (150, 150, 150, 255),  # shoe, light edge
    "g": (112, 112, 112, 255),  # shoe
    "H": (78, 78, 78, 255),     # shoe, side
    "F": (62, 62, 62, 255),     # sole
    **PAIN,
}

TWISTED_ANKLE = [
    "..................",
    "....oooooooooo....",
    "....oCccccccDDo...",
    "....oCckccccDDo...",
    "....oCccccccDDo...",
    "....oCccckccDDo...",
    "....oCccccccDDo...",
    "....oCkcccccDDo...",
    "....oCccccccDDo.R.",
    ".R..oCccckccDDo..r",
    "r.r.oCccccccDDo.R.",
    ".R..oCccccccDDoo..",
    "....ooGgggggHHo.r.",
    ".r...oGgggggHHo.R.",
    "..R..oGgggggHHo...",
    ".....oFFFFFFHHo...",
    ".....oooooooooo...",
    "..................",
]

# Wonder of U's face: its bowler, the gold plates with the round red eyes on top, red rings over the blue-violet
# core, the red chin block, the side pieces, and its mustard scarf (colours from make_wonder_of_u.py)
FACE = {
    ".": (0, 0, 0, 0),
    "o": (26, 7, 14, 255),      # outline
    "H": (78, 40, 50, 255),     # hat, light
    "h": (48, 24, 32, 255),     # hat
    "j": (33, 15, 22, 255),     # hat, shade
    "t": (92, 24, 40, 255),     # hatband
    "b": (20, 8, 13, 255),      # brim
    "P": (146, 98, 214, 255),   # core, light
    "p": (112, 68, 184, 255),   # core
    "q": (56, 32, 110, 255),    # core, dark
    "E": (236, 118, 102, 255),  # rings, lit
    "e": (204, 62, 60, 255),    # rings
    "z": (154, 36, 46, 255),    # rings, shade
    "G": (255, 216, 108, 255),  # plate, light
    "g": (244, 178, 62, 255),   # plate
    "y": (222, 134, 44, 255),   # plate, shade
    "I": (255, 150, 140, 255),  # eye, shine
    "i": (222, 30, 40, 255),    # eye
    "U": (236, 204, 104, 255),  # scarf, light
    "u": (206, 164, 62, 255),   # scarf
    "v": (150, 112, 40, 255),   # scarf, shade
}

CRAMP = [
    "..................",
    "......oooooo......",
    ".....oHHhhhho.....",
    "....oHhhhhhhjo....",
    "....oHhhhhhhjo....",
    "....ohhhhhhhjo....",
    "....otttttttto....",
    "obbbbbbbbbbbbbbbbo",
    "..oGIippppppIiyo..",
    ".ooGiiPPPPPPiiyoo.",
    "oeoGgEeeeeeeegyoeo",
    "ozoGgppppppppgyozo",
    "oeoGgEeeeeeeegyoeo",
    ".ooGgppEEEEppgyoo.",
    "..oGgppeeeeppgyo..",
    "..oGgqqzzzzqqgyo..",
    ".ouUUuuuuuuuuuuvo.",
    ".oooooooooooooooo.",
]


def draw(grid, palette):
    assert len(grid) == 18 and all(len(row) == 18 for row in grid), [len(r) for r in grid]
    img = Image.new("RGBA", (18, 18))
    for y, row in enumerate(grid):
        for x, c in enumerate(row):
            img.putpixel((x, y), palette[c])
    return img


def main():
    os.makedirs(ASSETS, exist_ok=True)
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    icons = {"twisted_ankle": draw(TWISTED_ANKLE, LEG), "cramp": draw(CRAMP, FACE)}
    for name, img in icons.items():
        img.save(os.path.join(ASSETS, name + ".png"))
    scale = 12
    sheet = Image.new("RGBA", (len(icons) * 18 * scale + 10 * (len(icons) + 1), 2 * 18 * scale + 30), (0, 0, 0, 0))
    for row, bg in enumerate([(40, 40, 46, 255), (198, 198, 198, 255)]):
        for i, img in enumerate(icons.values()):
            x = 10 + i * (18 * scale + 10)
            y = 10 + row * (18 * scale + 10)
            tile = Image.new("RGBA", (18 * scale, 18 * scale), bg)
            tile.alpha_composite(img.resize((18 * scale, 18 * scale), Image.NEAREST))
            sheet.paste(tile, (x, y))
    sheet.save(os.path.join(PREVIEW_DIR, "icons.png"))
    print("wrote", ", ".join(icons))


if __name__ == "__main__":
    main()
