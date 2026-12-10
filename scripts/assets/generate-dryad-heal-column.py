"""Build the looping Dryad healing column (32 x 38 pixels, 32 frames).

The renderer reads frames from top to bottom at two game ticks per frame.
All time-varying terms are periodic, so the last frame flows into the first.
"""
from pathlib import Path
from math import sin, pi, floor
from random import Random
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
WIDTH, HEIGHT, FRAMES = 32, 38, 32
# Refit the opacity steps to the shorter sprite: narrower bands with a gentle top fade.
ALPHA = (0, 4, 12, 27, 48, 76, 115, 160, 207, 255)
TAU = 2 * pi
rng = Random(620)
# Advected pixel noise: the same texture moves upwards instead of flickering.
NOISE = [[rng.uniform(-1, 1) for _ in range(WIDTH)] for _ in range(HEIGHT)]


def noise_at(x, y):
    x0, y0 = floor(x), floor(y)
    fy = y - y0
    fx = x - x0
    a = NOISE[y0 % HEIGHT][x0 % WIDTH] * (1 - fx) + NOISE[y0 % HEIGHT][(x0 + 1) % WIDTH] * fx
    b = NOISE[(y0 + 1) % HEIGHT][x0 % WIDTH] * (1 - fx) + NOISE[(y0 + 1) % HEIGHT][(x0 + 1) % WIDTH] * fx
    return a * (1 - fy) + b * fy


def frame(index):
    t = index / FRAMES
    phase = TAU * t
    image = Image.new("RGBA", (WIDTH, HEIGHT))
    for y in range(HEIGHT):
        h = (HEIGHT - 1 - y) / (HEIGHT - 1)
        for x in range(WIDTH):
            # Ripple the gradient contours, with broader bands near the ground.
            lateral = TAU * x / WIDTH
            warped = h + (1.3 * sin(lateral + phase - h * 7)
                          + 0.7 * sin(lateral * 2.0 - phase + h * 12)) / HEIGHT
            moving_noise = noise_at(x + 0.85 * sin(phase + h * 5), y + HEIGHT * t)
            gradient = (1 - max(0, min(1, warped))) * (len(ALPHA) - 1)
            # Dither the threshold, allowing small clusters to follow the shifting contours.
            band = max(0, min(len(ALPHA) - 1, floor(gradient + 0.5 + moving_noise * 0.85)))
            base = ALPHA[band]
            alpha = base
            top = max(0, min(1, (1 - h) / 0.20))
            alpha = round(alpha * top * top * (3 - 2 * top))
            if y < 2 or alpha == 0:
                continue
            strength = base / 255
            green = round(216 + 34 * strength)
            blue = round(96 + 106 * strength)
            image.putpixel((x, y), (255, green, blue, alpha))
    return image


def main():
    frames = [frame(i) for i in range(FRAMES)]
    sheet = Image.new("RGBA", (WIDTH, HEIGHT * FRAMES))
    for i, sprite in enumerate(frames):
        sheet.paste(sprite, (0, i * HEIGHT))
    target = ROOT / "src/main/resources/assets/jeecore/textures/effects/dryad_heal_column.png"
    sheet.save(target)
    print(f"Saved {sheet.size[0]}x{sheet.size[1]} sprite sheet: {FRAMES} frames")


if __name__ == "__main__":
    main()

