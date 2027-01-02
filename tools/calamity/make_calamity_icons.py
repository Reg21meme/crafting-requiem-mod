"""Wonder of U's Calamity: the icons of the effects its bad luck leaves (18x18 pixel art, like Bleeding's).

Writes:
  textures/mob_effect/twisted_ankle.png  a boot whose ankle is bent, with red pain lines
  textures/mob_effect/cramp.png          a knotted red muscle over blue water
Preview: previews/calamity/icons.png (12x, on dark and light)."""
import os
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "craftingrequiem", "textures", "mob_effect")
PREVIEW_DIR = os.path.join(ROOT, "previews", "calamity")

PALETTE = {
    ".": (0, 0, 0, 0),
    "o": (38, 22, 14, 255),     # outline
    "b": (150, 96, 52, 255),    # boot leather
    "B": (196, 136, 78, 255),   # its light side
    "d": (104, 64, 34, 255),    # its dark side
    "s": (60, 40, 26, 255),     # sole
    "r": (224, 36, 36, 255),    # pain
    "R": (255, 120, 90, 255),   # pain, bright
    "w": (40, 86, 170, 255),    # water
    "W": (110, 160, 230, 255),  # water, light
    "f": (200, 228, 255, 255),  # foam
    "m": (176, 40, 48, 255),    # muscle
    "M": (232, 92, 92, 255),    # muscle, light
    "k": (110, 18, 28, 255),    # muscle, dark
}

TWISTED_ANKLE = [
    "..................",
    "......oooooo......",
    "......oBbbbdo.....",
    "......oBbbbdo.....",
    "......oBbbbdo.....",
    "......oBbbbdo.....",
    "......oBbbbdo..R..",
    ".....oBbbbdo.r.r..",
    ".....oBbbbdo..R.Rr",
    "....oBbbbbdoRr....",
    "...oBbbbbbbdoo.Rr.",
    "..oBbbbbbbbbbdoR..",
    "..oBbbbbbbbbbbdo.r",
    "..odddddddddddddo.",
    "..ossssssssssssso.",
    "...ooooooooooooo..",
    "..................",
    "..................",
]

CRAMP = [
    "..................",
    "......oooooo......",
    ".....oMMmmmmo.....",
    "....oMmkkkkmmo....",
    "....oMko..okmo....",
    "....omko.okkmo....",
    "....omkoomkmo.....",
    ".....omkkkmo......",
    "......ommmo.......",
    ".......ooo........",
    "..................",
    "..f....f....f.....",
    ".fWf..fWf..fWf..f.",
    "fWwWffWwWffWwWffWf",
    "wwwwwwwwwwwwwwwwww",
    "wWwwwwwWwwwwwwWwww",
    "wwwwwwwwwwwwwwwwww",
    "..................",
]


def draw(grid):
    assert len(grid) == 18 and all(len(row) == 18 for row in grid), [len(r) for r in grid]
    img = Image.new("RGBA", (18, 18))
    for y, row in enumerate(grid):
        for x, c in enumerate(row):
            img.putpixel((x, y), PALETTE[c])
    return img


def main():
    os.makedirs(ASSETS, exist_ok=True)
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    icons = {"twisted_ankle": draw(TWISTED_ANKLE), "cramp": draw(CRAMP)}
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
