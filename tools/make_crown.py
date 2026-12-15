"""A 32x32 pixel-art crown in the manner of a Minecraft item texture, laid over an in-game shader
screenshot. Every pixel is placed by the rules below; nothing is generated.

python tools/make_crown.py <out_dir> <background.png>...
"""
import sys
from pathlib import Path

from PIL import Image, ImageFilter

from make_logo import background

W = 32
COLOURS = {
    "K": (58, 26, 6),       # outline
    "D": (168, 98, 14),     # gold, shade
    "d": (122, 64, 8),      # gold, deep shade
    "G": (230, 166, 26),    # gold
    "L": (252, 214, 74),    # gold, lit
    "W": (255, 250, 200),   # gold, shine
    "P": (96, 34, 140),     # velvet
    "p": (62, 18, 92),      # velvet, shade
    "q": (132, 64, 176),    # velvet, lit
    "R": (200, 28, 44),     # ruby
    "r": (255, 120, 120),
    "x": (110, 10, 22),
    "B": (44, 92, 216),     # sapphire
    "b": (140, 186, 255),
    "y": (20, 40, 120),
    "E": (24, 170, 74),     # emerald
    "e": (130, 245, 160),
    "z": (8, 84, 34),
    "F": (244, 242, 236),   # ermine
    "f": (196, 192, 204),
    "k": (24, 22, 28),      # ermine tail
}


POINTS = ((3, 10), (8.5, 6), (15.5, 4))  # (column, tip row) of the left half's points
SLOPE = 2.5  # rows per column of a point's sides
BAND = 16


def top(x):
    """Upper edge of the gold for column x of the left half."""
    return min(round(tip + SLOPE * abs(x - px)) for px, tip in POINTS)


def draw():
    grid = [[None] * W for _ in range(W)]

    def put(x, y, c):
        if 0 <= x < W and 0 <= y < W:
            grid[y][x] = c

    def both(x, y, c):
        put(x, y, c)
        put(W - 1 - x, y, c)

    # Velvet dome behind the points.
    for x in range(4, 16):
        dome = 6 + round(((15.5 - x) / 13) ** 2 * 6)
        for y in range(dome, BAND):
            put(x, y, "q" if y == dome else ("p" if y > BAND - 3 or x < 6 else "P"))
            put(W - 1 - x, y, "P" if y == dome else "p")

    # Gold points, band; ermine below.
    for x in range(2, 16):
        for y in range(max(top(x), 0), BAND):
            both(x, y, "G")
        for y in range(BAND, BAND + 6):
            both(x, y, "G")
    for x in range(1, 16):
        for y in range(BAND + 6, BAND + 10):
            both(x, y, "F" if y < BAND + 9 else "f")
    for x, y in ((3, BAND + 7), (8, BAND + 6), (13, BAND + 7)):
        both(x, y, "k")
        both(x, y + 1, "k")

    # Light from the upper left.
    gold = {"G"}
    snapshot = [row[:] for row in grid]
    for y in range(W):
        for x in range(W):
            if snapshot[y][x] not in gold:
                continue
            up = snapshot[y - 1][x] if y else None
            left = snapshot[y][x - 1] if x else None
            right = snapshot[y][x + 1] if x < W - 1 else None
            if up not in gold or left not in gold:
                grid[y][x] = "L" if x < 16 or left not in gold else "G"
            elif right not in gold:
                grid[y][x] = "D"
    for x in range(2, 30):
        grid[BAND][x] = "L" if x < 16 else "G"
        grid[BAND + 5][x] = "D"
    for x, y in ((3, BAND + 1), (4, BAND + 1), (3, BAND + 2)):
        put(x, y, "W")
    # Shine down the left side of each left point.
    for px, tip in POINTS[:2]:
        for y in range(tip + 1, tip + 4):
            put(int(px), y, "W" if y == tip + 1 else "L")
    put(15, 6, "W")
    put(15, 7, "L")

    # Pearls on the points and a cross on the middle one.
    for cx, cy in ((3, 8), (8, 4), (28, 8), (23, 4)):
        for dx, dy, c in ((-1, -1, "L"), (0, -1, "W"), (1, -1, "L"), (-1, 0, "W"), (0, 0, "L"), (1, 0, "G"), (-1, 1, "G"), (0, 1, "D"), (1, 1, "D")):
            put(cx + dx, cy + dy, c)
    for y in range(0, 4):
        put(15, y, "L")
        put(16, y, "G")
    put(14, 1, "L")
    put(13, 1, "L")
    put(17, 1, "G")
    put(18, 1, "D")

    # Gems on the band.
    for x, y, c in ((14, 17, "r"), (15, 17, "R"), (16, 17, "R"), (17, 17, "x"), (14, 18, "R"), (15, 18, "r"), (16, 18, "R"), (17, 18, "x"), (14, 19, "x"), (15, 19, "R"), (16, 19, "x"), (17, 19, "x")):
        put(x, y, c)
    for gx in (8, 22):
        for x, y, c in ((gx, 17, "b"), (gx + 1, 17, "B"), (gx, 18, "B"), (gx + 1, 18, "y"), (gx, 19, "y"), (gx + 1, 19, "y")):
            put(x, y, c)
    for gx in (4, 26):
        for x, y, c in ((gx, 18, "e"), (gx + 1, 18, "E"), (gx, 19, "E"), (gx + 1, 19, "z")):
            put(x, y, c)
    # Gems in the points.
    for x, y, c in ((15, 10, "r"), (16, 10, "R"), (15, 11, "R"), (16, 11, "x")):
        put(x, y, c)
    for gx in (8, 23):
        for x, y, c in ((gx - 1, 11, "b"), (gx, 11, "B"), (gx + 1, 11, "B"), (gx - 1, 12, "B"), (gx, 12, "y"), (gx + 1, 12, "y")):
            put(x, y, c)

    # Outline every filled pixel.
    filled = [[c is not None for c in row] for row in grid]
    for y in range(W):
        for x in range(W):
            if filled[y][x]:
                continue
            if any(0 <= x + dx < W and 0 <= y + dy < W and filled[y + dy][x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                grid[y][x] = "K"

    image = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    for y in range(W):
        for x in range(W):
            if grid[y][x]:
                image.putpixel((x, y), COLOURS[grid[y][x]] + (255,))
    box = image.getbbox()
    centred = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    centred.paste(image.crop(box), (box[0], (W - (box[3] - box[1])) // 2))
    return centred


def main():
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    crown = draw()
    crown.save(out / "corona_32px.png")
    crown.resize((1024, 1024), Image.NEAREST).save(out / "corona_trasparente.png")

    for shot in sys.argv[2:]:
        name = Path(shot).stem
        for size in (1024, 512):
            bg = background(shot, size)
            pixel = size * 25 // 32 // 32
            mark = crown.resize((32 * pixel, 32 * pixel), Image.NEAREST)
            x = (size - mark.width) // 2
            y = (size - mark.height) // 2
            shadow = Image.new("RGBA", mark.size, (0, 0, 0, 0))
            shadow.putalpha(mark.getchannel("A").point(lambda v: v * 0.6))
            layer = Image.new("RGBA", bg.size, (0, 0, 0, 0))
            layer.alpha_composite(shadow, (x + pixel, y + pixel * 2))
            bg.alpha_composite(layer.filter(ImageFilter.GaussianBlur(pixel * 0.8)))
            bg.alpha_composite(mark, (x, y))
            bg.convert("RGB").save(out / f"corona_{name}_{size}.png")


if __name__ == "__main__":
    main()
