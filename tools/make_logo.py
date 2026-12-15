"""Draws the Kingdoms of Minecraft logo by hand: a shield with a blocky castle, a crown and two
crossed swords, laid over a real in-game shader screenshot. No generated imagery anywhere.

python tools/make_logo.py <background.png> <out_dir>
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageChops, ImageEnhance

S = 2.0  # canvas pixels per design unit; the design is 1000 x 1000 units
N = int(1000 * S)

INK = (28, 18, 30, 255)
GOLD = (242, 190, 48, 255)
GOLD_DARK = (196, 132, 26, 255)
GOLD_LIGHT = (255, 232, 140, 255)
FIELD = (92, 40, 128, 255)
FIELD_DARK = (58, 22, 84, 255)
STONE = (226, 216, 196, 255)
STONE_DARK = (176, 162, 140, 255)
ROOF = (52, 60, 92, 255)
ROOF_LIGHT = (80, 92, 134, 255)
STEEL = (222, 228, 234, 255)
STEEL_DARK = (146, 156, 168, 255)
GRIP = (110, 62, 30, 255)
RUBY = (214, 40, 52, 255)
SAPPHIRE = (44, 98, 214, 255)


def p(points):
    return [(x * S, y * S) for x, y in points]


def mask(draw_fn):
    m = Image.new("L", (N, N), 0)
    draw_fn(ImageDraw.Draw(m))
    return m


def grow(m, units):
    """Rounded dilation by about this many design units."""
    r = units * S
    blurred = m.filter(ImageFilter.GaussianBlur(r / 2))
    return blurred.point(lambda v: 255 if v > 6 else 0).filter(ImageFilter.GaussianBlur(1.2))


def paint(canvas, m, colour):
    layer = Image.new("RGBA", (N, N), colour)
    canvas.paste(layer, (0, 0), m)


def bezier(a, c, b, steps=40):
    return [((1 - t) ** 2 * a[0] + 2 * (1 - t) * t * c[0] + t * t * b[0], (1 - t) ** 2 * a[1] + 2 * (1 - t) * t * c[1] + t * t * b[1]) for t in (i / steps for i in range(steps + 1))]


def shield(scale=1.0, cx=500, cy=600):
    left, right, top, side, tip = 255, 745, 330, 590, 890
    right_side = [(right, top), (right, side)] + bezier((right, side), (right, 800), (500, tip))[1:]
    left_side = [(1000 - x, y) for x, y in reversed(right_side)]
    outline = [(left, top)] + right_side + left_side[1:-1]
    return [(cx + (x - cx) * scale, cy + (y - cy) * scale) for x, y in outline]


def sword(base, tip, width=40):
    bx, by = base
    tx, ty = tip
    length = math.hypot(tx - bx, ty - by)
    ux, uy = (tx - bx) / length, (ty - by) / length
    nx, ny = -uy, ux

    def at(t, side):
        return (bx + ux * t + nx * side, by + uy * t + ny * side)

    w = width / 2
    blade_from = 135
    blade = [at(blade_from, -w), at(length - 70, -w), at(length, 0), at(length - 70, w), at(blade_from, w)]
    blade_light = [at(blade_from, 0), at(length - 70, 0), at(length, 0), at(length - 70, w), at(blade_from, w)]
    guard = [at(blade_from - 30, -62), at(blade_from, -62), at(blade_from, 62), at(blade_from - 30, 62)]
    grip = [at(38, -15), at(blade_from - 30, -15), at(blade_from - 30, 15), at(38, 15)]
    pommel = at(22, 0)
    return blade, blade_light, guard, grip, pommel


def castle():
    """Blocky castle on a 20-unit grid, as a list of (colour, rectangles or polygons)."""
    u = 20
    shapes = []
    # Curtain wall with battlements.
    wall = [(350, 640, 650, 760)]
    merlons = [(350 + i * 2 * u, 620, 350 + i * 2 * u + u, 640) for i in range(8)]
    shapes.append((STONE, wall + merlons))
    shapes.append((STONE_DARK, [(350, 740, 650, 760)]))
    # Side towers and the keep.
    towers = [(360, 560, 430, 760), (570, 560, 640, 760), (440, 490, 560, 760)]
    shapes.append((STONE, towers))
    shapes.append((STONE_DARK, [(410, 560, 430, 760), (620, 560, 640, 760), (540, 490, 560, 760)]))
    # Stepped roofs.
    roofs = []
    lights = []
    for left, right, base in ((350, 440, 560), (560, 650, 560), (430, 570, 490)):
        width = right - left
        y = base
        while width > 0:
            roofs.append((left, y - u, right, y))
            lights.append((left, y - u, left + max(u // 2, width // 3), y))
            left += 15
            right -= 15
            width = right - left
            y -= u
    shapes.append((ROOF, roofs))
    shapes.append((ROOF_LIGHT, lights))
    # Gate and windows.
    shapes.append((INK, [(475, 680, 525, 760), (485, 670, 515, 680), (390, 600, 405, 625), (595, 600, 610, 625), (490, 530, 510, 560), (465, 600, 480, 620), (520, 600, 535, 620)]))
    # Pennants on the three peaks.
    shapes.append((RUBY, [(395, 470, 420, 482), (605, 470, 630, 482), (500, 392, 528, 404)]))
    shapes.append((INK, [(393, 470, 397, 505), (603, 470, 607, 505), (498, 392, 502, 420)]))
    return shapes


def crown_shape():
    peaks = [(330, 175), (415, 205), (500, 130), (585, 205), (670, 175)]
    valleys = [(372, 250), (457, 250), (543, 250), (628, 250)]
    outline = [(322, 345)]
    for i, peak in enumerate(peaks):
        outline.append(peak)
        if i < len(valleys):
            outline.append(valleys[i])
    outline.append((678, 345))
    return outline, peaks


def emblem():
    canvas = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    swords = [sword((200, 930), (850, 150), 52), sword((800, 930), (150, 150), 52)]
    shield_outer = shield()
    shield_inner = shield(0.86, 500, 590)
    crown, peaks = crown_shape()

    def sword_mask(parts):
        blade, _, guard, grip, pommel = parts
        return mask(lambda d: (d.polygon(p(blade), 255), d.polygon(p(guard), 255), d.polygon(p(grip), 255), d.ellipse([(pommel[0] - 24) * S, (pommel[1] - 24) * S, (pommel[0] + 24) * S, (pommel[1] + 24) * S], 255)))

    shield_m = mask(lambda d: d.polygon(p(shield_outer), 255))
    crown_m = mask(lambda d: (d.polygon(p(crown), 255), [d.ellipse([(x - 20) * S, (y - 20) * S, (x + 20) * S, (y + 20) * S], 255) for x, y in peaks]))
    sword_ms = [sword_mask(parts) for parts in swords]

    # One shadow and one thick ink outline under everything.
    union = shield_m
    for m in sword_ms + [crown_m]:
        union = ImageChops.lighter(union, m)
    shadow = grow(union, 18).filter(ImageFilter.GaussianBlur(14 * S))
    shadow = ImageChops.offset(shadow, 0, int(14 * S))
    paint(canvas, shadow.point(lambda v: v * 0.7), (0, 0, 0, 255))

    for parts, m in zip(swords, sword_ms):
        blade, light, guard, grip, pommel = parts
        paint(canvas, grow(m, 11), INK)
        layer = ImageDraw.Draw(canvas)
        layer.polygon(p(blade), STEEL_DARK)
        layer.polygon(p(light), STEEL)
        layer.polygon(p(grip), GRIP)
        layer.polygon(p(guard), GOLD)
        layer.ellipse([(pommel[0] - 24) * S, (pommel[1] - 24) * S, (pommel[0] + 24) * S, (pommel[1] + 24) * S], GOLD)

    paint(canvas, grow(shield_m, 13), INK)
    paint(canvas, shield_m, GOLD)
    # Light on the upper left of the rim, shade on the lower right.
    rim_light = mask(lambda d: d.polygon(p([(255, 330), (500, 330), (255, 590)]), 255))
    paint(canvas, ImageChops.multiply(shield_m, rim_light), GOLD_LIGHT)
    rim_dark = mask(lambda d: d.polygon(p([(745, 450), (745, 900), (420, 900)]), 255))
    paint(canvas, ImageChops.multiply(shield_m, rim_dark), GOLD_DARK)

    field_m = mask(lambda d: d.polygon(p(shield_inner), 255))
    paint(canvas, grow(field_m, 5), INK)
    paint(canvas, field_m, FIELD)
    half = mask(lambda d: d.rectangle([500 * S, 0, N, N], 255))
    paint(canvas, ImageChops.multiply(field_m, half), FIELD_DARK)

    # The castle stands inside the field.
    art = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    art_ink = Image.new("L", (N, N), 0)
    ink_draw = ImageDraw.Draw(art_ink)
    draw = ImageDraw.Draw(art)
    for colour, rects in castle():
        for r in rects:
            ink_draw.rectangle([(r[0] - 7) * S, (r[1] - 7) * S, (r[2] + 7) * S, (r[3] + 7) * S], 255)
    ink_layer = Image.new("RGBA", (N, N), INK)
    art.paste(ink_layer, (0, 0), art_ink)
    for colour, rects in castle():
        for r in rects:
            draw.rectangle([r[0] * S, r[1] * S, r[2] * S - 1, r[3] * S - 1], colour)
    # Ground line the castle stands on.
    draw.rectangle([300 * S, 760 * S, 700 * S, 776 * S], INK)
    clip = ImageChops.multiply(art.getchannel("A"), field_m)
    canvas.paste(art, (0, 0), clip)

    paint(canvas, grow(crown_m, 13), INK)
    paint(canvas, crown_m, GOLD)
    d = ImageDraw.Draw(canvas)
    d.polygon(p([(330, 175), (372, 250), (322, 300)]), GOLD_LIGHT)
    d.polygon(p([(500, 130), (543, 250), (500, 250)]), GOLD_DARK)
    d.polygon(p([(670, 175), (678, 300), (628, 250)]), GOLD_DARK)
    d.rectangle(p([(322, 290), (678, 345)]), GOLD_DARK)
    d.rectangle(p([(322, 290), (678, 302)]), INK)
    for x, y in peaks:
        d.ellipse(p([(x - 20, y - 20), (x + 20, y + 20)]), GOLD_LIGHT, INK, int(6 * S))
    d.ellipse(p([(478, 296), (522, 340)]), RUBY, INK, int(6 * S))
    for x in (395, 605):
        d.polygon(p([(x, 298), (x + 20, 318), (x, 338), (x - 20, 318)]), SAPPHIRE, INK)
    return canvas


def background(path, size):
    shot = Image.open(path).convert("RGB")
    w, h = shot.size
    side = h
    left = (w - side) // 2
    square = shot.crop((left, 0, left + side, side)).resize((size, size), Image.LANCZOS)
    square = square.filter(ImageFilter.GaussianBlur(size / 260))
    square = ImageEnhance.Brightness(square).enhance(0.78)
    # Vignette: darker towards the corners, warm light behind the emblem.
    vignette = Image.new("L", (size, size), 0)
    vd = ImageDraw.Draw(vignette)
    for i in range(60):
        f = i / 60
        r = size * (0.95 - f * 0.55)
        vd.ellipse([size / 2 - r, size / 2 - r, size / 2 + r, size / 2 + r], int(255 * f))
    vignette = vignette.filter(ImageFilter.GaussianBlur(size / 20))
    dark = Image.new("RGB", (size, size), (12, 8, 18))
    out = Image.composite(square, dark, vignette.point(lambda v: min(255, int(v * 1.4 + 60))))
    glow = Image.new("RGB", (size, size), (255, 196, 110))
    glow_mask = Image.new("L", (size, size), 0)
    gd = ImageDraw.Draw(glow_mask)
    gd.ellipse([size * 0.22, size * 0.22, size * 0.78, size * 0.78], 90)
    glow_mask = glow_mask.filter(ImageFilter.GaussianBlur(size / 10))
    return Image.composite(glow, out, glow_mask).convert("RGBA")


def main():
    shot, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    art = emblem()
    art.resize((1024, 1024), Image.LANCZOS).save(out / "logo_emblema_trasparente.png")

    for size in (1024, 512):
        bg = background(shot, size)
        mark = art.resize((int(size * 0.9), int(size * 0.9)), Image.LANCZOS)
        offset = (size - mark.width) // 2
        bg.alpha_composite(mark, (offset, offset - int(size * 0.02)))
        bg.convert("RGB").save(out / f"logo_{size}.png")


if __name__ == "__main__":
    main()
