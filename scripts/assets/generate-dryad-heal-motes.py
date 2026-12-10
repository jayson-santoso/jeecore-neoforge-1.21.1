"""Build four recolored 16x16 healing-mote animations from the supplied sprite."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SIZE, FRAMES = 16, 6
SOURCE = ROOT / "artwork/dryad/healparticle.png"
TARGET = ROOT / "src/main/resources/assets/jeecore/textures/effects/dryad_heal_motes.png"

# The original three shades become gold, warm cream, and an ivory highlight.
PALETTES = (
    ((255, 230, 72), (255, 247, 169), (255, 254, 228)),
    ((255, 239, 110), (255, 249, 192), (255, 255, 238)),
    ((255, 219, 54), (255, 242, 145), (255, 252, 214)),
    ((255, 244, 118), (255, 250, 205), (255, 255, 245)),
)
SOURCE_COLORS = ((251, 242, 54), (255, 249, 134), (255, 254, 228))


def make_frame(source, index, variant):
    art = source.crop((0, index * SIZE, SIZE, (index + 1) * SIZE))
    if variant == 1:
        art = art.transpose(Image.FLIP_LEFT_RIGHT)
    elif variant == 2:
        art = art.transpose(Image.ROTATE_90)
    elif variant == 3:
        art = art.transpose(Image.FLIP_LEFT_RIGHT).transpose(Image.ROTATE_90)
    # Vary the silhouettes as well as their orientations: a compact diamond and a split twinkle.
    if variant == 2 and index == 1:
        art.putpixel((8, 5), (*SOURCE_COLORS[0], 255))
    if variant == 3 and index == 2:
        art.putpixel((9, 8), (*SOURCE_COLORS[1], 255))

    palette = dict(zip(SOURCE_COLORS, PALETTES[variant]))
    frame = Image.new("RGBA", art.size)
    for y in range(SIZE):
        for x in range(SIZE):
            r, g, b, a = art.getpixel((x, y))
            if a:
                frame.putpixel((x, y), (*palette[(r, g, b)], a))
            else:
                # One faint pixel of warm glow, baked at the original resolution.
                neighbors = sum(
                    0 <= x + dx < SIZE and 0 <= y + dy < SIZE
                    and art.getpixel((x + dx, y + dy))[3] > 0
                    for dx, dy in ((0, 1), (1, 0), (0, -1), (-1, 0))
                )
                if neighbors:
                    frame.putpixel((x, y), (255, 218, 68, min(58, 26 + 9 * neighbors)))
    return frame


def main():
    source = Image.open(SOURCE).convert("RGBA")
    if source.size != (SIZE, SIZE * FRAMES):
        raise ValueError(f"Unexpected source dimensions: {source.size}")
    atlas = Image.new("RGBA", (SIZE * len(PALETTES), SIZE * FRAMES))
    for variant in range(len(PALETTES)):
        for i in range(FRAMES):
            atlas.paste(make_frame(source, i, variant), (variant * SIZE, i * SIZE))
    atlas.save(TARGET)


if __name__ == "__main__":
    main()
