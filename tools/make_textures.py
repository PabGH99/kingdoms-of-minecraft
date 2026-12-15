"""Draws every texture of the mod. Run from the project root: python tools/make_textures.py"""
import json
import os
import random

from PIL import Image

ASSETS = "src/main/resources/assets/kingdoms"
CLEAR = (0, 0, 0, 0)


def save(image, path):
    full = f"{ASSETS}/{path}"
    os.makedirs(os.path.dirname(full), exist_ok=True)
    image.save(full)


def shade(color, amount):
    return tuple(max(0, min(255, int(c + amount))) for c in color[:3]) + (color[3] if len(color) > 3 else 255,)


class Skin:
    """Paints boxes of an entity texture with soft noise, darker toward the bottom of each face."""

    def __init__(self, seed, size=(64, 64)):
        self.image = Image.new("RGBA", size, CLEAR)
        self.rng = random.Random(seed)

    def rect(self, x0, y0, x1, y1, color, noise=6, gradient=10):
        for y in range(y0, y1):
            fall = -gradient * (y - y0) / max(1, y1 - y0 - 1)
            for x in range(x0, x1):
                edge = -5 if x in (x0, x1 - 1) else 0
                self.image.putpixel((x, y), shade(color, fall + edge + self.rng.uniform(-noise, noise)))

    def box(self, u, v, w, h, d, color, top=None, **kw):
        self.rect(u + d, v, u + d + w, v + d, top or shade(color, 8), **kw)
        self.rect(u + d + w, v, u + d + 2 * w, v + d, shade(color, -25), **kw)
        self.rect(u, v + d, u + 2 * (w + d), v + d + h, color, **kw)

    def dots(self, pixels, color, noise=4):
        for x, y in pixels:
            self.image.putpixel((x, y), shade(color, self.rng.uniform(-noise, noise)))

    def clear(self, x0, y0, x1, y1):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.image.putpixel((x, y), CLEAR)


SKIN = (190, 137, 108)
SKIN_NOSE = (172, 115, 88)


def face(s, brow, eyes):
    s.box(0, 0, 8, 10, 8, SKIN, noise=5, gradient=8)
    s.box(24, 0, 2, 4, 2, SKIN_NOSE, noise=3, gradient=6)
    # eyebrow, eyes and mouth on the front of the head (8..16, 8..18)
    s.dots([(x, 12) for x in range(9, 15)], brow)
    s.dots([(9, 13), (14, 13)], (236, 236, 230))
    s.dots([(10, 13), (13, 13)], eyes)
    s.dots([(x, 17) for x in range(10, 14)], (148, 92, 74))


def king():
    s = Skin(11)
    face(s, (150, 142, 130), (58, 92, 58))
    # hat layer: grey hair around the sides and back, full beard on the front, nothing on top
    hair = (176, 170, 160)
    s.rect(32, 8, 40, 16, hair, noise=12)
    s.rect(48, 8, 56, 16, hair, noise=12)
    s.rect(56, 8, 64, 19, hair, noise=12)
    s.rect(40, 16, 48, 20, hair, noise=12, gradient=-14)
    s.dots([(40, 14), (40, 15), (47, 14), (47, 15), (41, 15), (46, 15)], hair, 10)
    s.dots([(43, 16), (44, 16)], (140, 84, 70))
    s.rect(32, 16, 40, 18, hair, noise=12)
    s.rect(48, 16, 56, 18, hair, noise=12)
    s.dots([(x, 18 + (x % 3 == 0)) for x in range(57, 63)], hair, 10)
    # tunic under the robe, dark trousers, boots
    s.box(16, 20, 8, 12, 6, (96, 62, 40))
    s.box(0, 22, 4, 12, 4, (58, 46, 44))
    s.rect(0, 34, 16, 38, (74, 48, 30), noise=5)
    s.box(40, 46, 4, 12, 4, (200, 190, 168))
    s.rect(40, 59, 56, 62, SKIN, noise=5)
    s.box(44, 22, 4, 8, 4, (200, 190, 168))
    s.box(40, 38, 8, 4, 4, (200, 190, 168))
    s.rect(44, 42, 52, 46, SKIN, noise=5)
    # ermine: hem, collar and front edges of the robe
    fur = (238, 234, 222)
    s.rect(0, 61, 28, 64, fur, noise=5, gradient=12)
    s.rect(0, 44, 28, 46, fur, noise=5, gradient=12)
    s.rect(6, 38, 14, 44, fur, noise=5)
    s.rect(9, 46, 11, 61, fur, noise=5)
    s.dots([(2, 62), (7, 62), (12, 62), (17, 62), (22, 62), (26, 62), (4, 45), (17, 45), (24, 45), (9, 49), (10, 53), (9, 57)], (44, 38, 40), 3)
    save(s.image, "textures/entity/king.png")

    r = Skin(12)
    cloth = (226, 226, 226)
    r.rect(0, 46, 28, 61, cloth, noise=9, gradient=46)
    for x in (2, 5, 15, 19, 22, 26):
        for y in range(48, 61):
            r.dots([(x, y)], shade(cloth, -52 - (y - 48)), 4)
    r.clear(9, 46, 11, 61)
    # sleeves, leaving the cuffs white from the base texture
    r.rect(40, 50, 56, 57, cloth, noise=9, gradient=36)
    r.rect(44, 46, 48, 50, cloth, noise=9)
    r.rect(44, 26, 60, 32, cloth, noise=9, gradient=30)
    r.rect(48, 22, 52, 26, cloth, noise=9)
    r.rect(40, 42, 44, 46, cloth, noise=9)
    r.rect(52, 42, 64, 46, cloth, noise=9)
    r.rect(44, 38, 52, 42, cloth, noise=9)
    save(r.image, "textures/entity/king_cloth.png")

    t = Skin(13)
    trim = (232, 232, 232)
    # belt with a clasp, and a chain of office
    t.rect(22, 33, 30, 35, trim, noise=8)
    t.rect(0, 60, 9, 61, trim, noise=8)
    t.rect(11, 60, 28, 61, trim, noise=8)
    t.dots([(7, 46), (8, 47), (12, 46), (11, 47), (9, 48), (10, 48), (9, 49), (10, 49)], trim, 8)
    t.rect(40, 56, 56, 57, trim, noise=8)
    save(t.image, "textures/entity/king_trim.png")


def courtier():
    """A coat over a light shirt for the ruling house, dark velvet and a fur collar for nobles."""
    for name, seed, hair, coat, shirt, legs in (("courtier", 71, (112, 74, 44), (200, 190, 168), (226, 220, 206), (70, 56, 52)), ("courtier_noble", 72, (66, 54, 48), (62, 44, 70), (186, 172, 150), (44, 40, 48))):
        s = Skin(seed)
        face(s, shade(hair, -12), (70, 86, 110))
        # hair on top, around the sides and down the neck
        s.rect(40, 0, 48, 8, hair, noise=10)
        s.rect(32, 8, 40, 13, hair, noise=10, gradient=16)
        s.rect(48, 8, 56, 13, hair, noise=10, gradient=16)
        s.rect(56, 8, 64, 16, hair, noise=10, gradient=16)
        s.rect(40, 8, 48, 10, hair, noise=10)
        s.dots([(40, 10), (47, 10), (40, 11)], hair, 10)
        s.box(16, 20, 8, 12, 6, shirt)
        s.box(0, 22, 4, 12, 4, legs)
        s.rect(0, 34, 16, 38, (58, 40, 28), noise=5)
        # the coat, open down the front, with sleeves
        s.rect(6, 38, 20, 44, coat, noise=7)
        s.rect(0, 44, 28, 62, coat, noise=7, gradient=26)
        s.clear(9, 46, 11, 62)
        s.box(40, 46, 4, 12, 4, coat)
        s.rect(40, 59, 56, 62, SKIN, noise=5)
        s.box(44, 22, 4, 8, 4, coat)
        s.box(40, 38, 8, 4, 4, coat)
        s.rect(44, 42, 52, 46, SKIN, noise=5)

        if name == "courtier_noble":
            fur = (150, 118, 86)
            s.rect(0, 44, 28, 46, fur, noise=12, gradient=12)
            s.rect(8, 46, 9, 62, fur, noise=10)
            s.rect(11, 46, 12, 62, fur, noise=10)
            s.rect(22, 33, 30, 34, (214, 178, 82), noise=6)

        save(s.image, f"textures/entity/{name}.png")

    # A sash and cuffs in the colours of the realm, for both
    cloth = (226, 226, 226)
    r = Skin(73)
    r.rect(22, 32, 30, 36, cloth, noise=8)
    r.rect(0, 46, 8, 60, cloth, noise=9, gradient=40)
    r.rect(12, 46, 28, 60, cloth, noise=9, gradient=40)
    r.clear(8, 44, 12, 62)
    save(r.image, "textures/entity/courtier_cloth.png")
    t = Skin(74)
    trim = (232, 232, 232)
    t.rect(0, 58, 8, 60, trim, noise=8)
    t.rect(12, 58, 28, 60, trim, noise=8)
    t.rect(40, 57, 56, 59, trim, noise=8)
    t.rect(44, 33, 60, 34, trim, noise=8)
    t.dots([(25, 28), (26, 28), (25, 29), (26, 29)], trim, 6)
    save(t.image, "textures/entity/courtier_trim.png")


def soldier():
    s = Skin(21)
    face(s, (70, 48, 32), (60, 76, 110))
    s.dots([(10, 16), (11, 16), (12, 16), (13, 16), (9, 17), (14, 17)], (120, 82, 60), 6)
    # helmet on the hat layer: open face with a nose guard and a mail coif
    iron = (168, 170, 174)
    s.box(32, 0, 8, 12, 8, iron, top=(186, 188, 192), noise=7, gradient=26)
    s.clear(41, 12, 47, 20)
    s.dots([(43, 12), (44, 12), (43, 13), (44, 13)], shade(iron, -20), 4)
    s.rect(32, 11, 64, 12, (108, 110, 116), noise=5, gradient=0)
    s.clear(48, 0, 56, 8)
    for y in range(15, 20):
        for x in list(range(32, 41)) + list(range(47, 64)):
            s.dots([(x, y)], (118, 120, 126) if (x + y) % 2 else (88, 90, 96), 4)
    for y in range(0, 8):
        s.dots([(43, y), (44, y)], (206, 208, 212), 4)
    # mail shirt, gloves, trousers, boots
    mail = (124, 126, 132)
    s.box(16, 20, 8, 12, 6, mail, noise=3, gradient=10)
    s.box(40, 46, 4, 12, 4, mail, noise=3, gradient=10)
    s.box(44, 22, 4, 8, 4, mail, noise=3)
    s.box(40, 38, 8, 4, 4, mail, noise=3)
    for x0, y0, x1, y1 in ((16, 26, 44, 38), (40, 50, 56, 62), (44, 26, 60, 34)):
        for y in range(y0, y1):
            for x in range(x0, x1):
                if (x + y) % 2:
                    r, g, b, a = s.image.getpixel((x, y))
                    s.image.putpixel((x, y), shade((r, g, b), -26))
    s.rect(40, 58, 56, 62, (92, 62, 40), noise=6)
    s.rect(48, 46, 52, 50, (92, 62, 40), noise=6)
    s.rect(44, 42, 52, 46, (92, 62, 40), noise=6)
    s.box(0, 22, 4, 12, 4, (84, 74, 62), noise=6)
    s.rect(0, 33, 16, 38, (62, 42, 28), noise=5)
    # belt over the tabard
    s.rect(0, 54, 28, 56, (70, 46, 28), noise=5, gradient=4)
    s.dots([(9, 54), (10, 54), (9, 55), (10, 55)], (214, 178, 82), 6)
    save(s.image, "textures/entity/soldier.png")

    t = Skin(22)
    cloth = (228, 228, 228)
    t.rect(6, 38, 14, 44, cloth, noise=8)
    t.rect(6, 44, 14, 54, cloth, noise=8, gradient=24)
    t.rect(20, 44, 28, 54, cloth, noise=8, gradient=24)
    t.rect(6, 56, 14, 63, shade(cloth, -22), noise=8, gradient=30)
    t.rect(20, 56, 28, 63, shade(cloth, -22), noise=8, gradient=30)
    t.rect(0, 56, 6, 60, shade(cloth, -40), noise=8, gradient=24)
    t.rect(14, 56, 20, 60, shade(cloth, -40), noise=8, gradient=24)
    t.dots([(6, 62), (13, 62), (20, 62), (27, 62)], cloth)
    t.clear(6, 62, 7, 63)
    t.clear(13, 62, 14, 63)
    t.clear(20, 62, 21, 63)
    t.clear(27, 62, 28, 63)
    save(t.image, "textures/entity/soldier_cloth.png")

    e = Skin(23)
    mark = (236, 236, 236)
    # a crown-shaped badge on the chest and a stripe on the back and the hem
    e.dots([(8, 47), (8, 48), (11, 47), (11, 48), (9, 48), (10, 48), (8, 49), (9, 49), (10, 49), (11, 49)], mark, 5)
    e.dots([(8, 50), (9, 50), (10, 50), (11, 50)], shade(mark, -30), 5)
    for y in range(44, 54):
        e.dots([(23, y), (24, y)], mark, 5)
    e.rect(6, 60, 14, 61, mark, noise=6)
    e.rect(20, 60, 28, 61, mark, noise=6)
    save(e.image, "textures/entity/soldier_trim.png")


MAIL = (124, 126, 132)
LEATHER = (92, 62, 40)


def chain(s, areas, depth=-26):
    for x0, y0, x1, y1 in areas:
        for y in range(y0, y1):
            for x in range(x0, x1):
                if (x + y) % 2:
                    r, g, b, a = s.image.getpixel((x, y))
                    if a:
                        s.image.putpixel((x, y), shade((r, g, b), depth))


def clothe(s, torso, sleeves, gloves, legs, boots, belt, buckle=(214, 178, 82)):
    """Body, arms and legs under the tabard of the realm."""
    s.box(16, 20, 8, 12, 6, torso, noise=4, gradient=10)
    s.box(40, 46, 4, 12, 4, sleeves, noise=4, gradient=10)
    s.box(44, 22, 4, 8, 4, sleeves, noise=4)
    s.box(40, 38, 8, 4, 4, sleeves, noise=4)
    s.rect(40, 57, 56, 62, gloves, noise=6)
    s.rect(48, 46, 52, 50, gloves, noise=6)
    s.rect(44, 42, 52, 46, gloves, noise=6)
    s.box(0, 22, 4, 12, 4, legs, noise=6)
    s.rect(0, 33, 16, 38, boots, noise=5)
    s.rect(0, 54, 28, 56, belt, noise=5, gradient=4)
    s.dots([(9, 54), (10, 54), (9, 55), (10, 55)], buckle, 6)


def recruit():
    s = Skin(61)
    face(s, (104, 70, 42), (70, 90, 60))
    # a quilted cap, its flaps tied up
    cap = (150, 120, 82)
    s.box(32, 0, 8, 5, 8, cap, top=(164, 134, 94), noise=6, gradient=14)
    s.clear(48, 0, 56, 8)
    s.rect(32, 12, 64, 13, (104, 78, 50), noise=5, gradient=0)
    for x in range(34, 64, 4):
        for y in range(8, 12):
            s.dots([(x, y)], (116, 90, 60), 4)
    linen = (172, 148, 108)
    clothe(s, linen, linen, SKIN, (110, 88, 62), (74, 50, 32), (80, 54, 34), (150, 132, 100))
    for x in list(range(17, 44, 3)) + list(range(41, 56, 3)):
        for y in range(26, 38) if x < 40 else range(50, 57):
            s.dots([(x, y)], shade(linen, -30), 4)
    save(s.image, "textures/entity/soldier/recruit.png")


def archer():
    s = Skin(62)
    face(s, (122, 74, 38), (64, 100, 64))
    # a hood pulled up over the head, open at the front
    hood = (74, 92, 54)
    s.box(32, 0, 8, 12, 8, hood, top=shade(hood, 10), noise=8, gradient=24)
    s.clear(41, 11, 47, 20)
    s.clear(48, 0, 56, 8)
    s.rect(41, 10, 47, 11, shade(hood, -26), noise=4, gradient=0)
    s.rect(40, 11, 41, 20, shade(hood, -20), noise=4)
    s.rect(47, 11, 48, 20, shade(hood, -20), noise=4)
    jerkin = (112, 80, 50)
    clothe(s, jerkin, (86, 104, 64), (70, 46, 28), (88, 76, 56), (62, 42, 28), (58, 38, 24))
    # bracers, and the strap of the quiver across the back
    s.rect(40, 54, 56, 57, (74, 48, 30), noise=5)
    for i in range(12):
        s.dots([(33 + i % 8, 26 + i)], (52, 34, 22), 4)
    save(s.image, "textures/entity/soldier/archer.png")


def cavalry():
    s = Skin(63)
    face(s, (52, 38, 28), (84, 78, 60))
    steel = (150, 156, 168)
    s.box(32, 0, 8, 12, 8, steel, top=(176, 182, 194), noise=6, gradient=26)
    s.clear(48, 0, 56, 8)
    # closed visor: a slit to see through, holes to breathe
    s.rect(40, 11, 48, 13, (30, 30, 36), noise=3, gradient=0)
    s.rect(40, 10, 48, 11, (204, 208, 216), noise=4, gradient=0)
    for y in (15, 17):
        s.dots([(41, y), (43, y), (44, y), (46, y)], (62, 64, 74), 3)
    s.rect(43, 13, 45, 20, (186, 192, 202), noise=4)
    s.rect(32, 18, 64, 20, (112, 116, 128), noise=5, gradient=0)
    clothe(s, MAIL, steel, (88, 92, 104), (96, 100, 110), (72, 76, 88), LEATHER)
    chain(s, ((16, 26, 44, 38),))
    s.rect(44, 46, 52, 50, (182, 188, 198), noise=5)
    s.rect(40, 50, 56, 51, (190, 196, 206), noise=4, gradient=0)
    s.rect(40, 54, 56, 55, (104, 108, 120), noise=4, gradient=0)
    s.rect(0, 29, 16, 31, (176, 182, 192), noise=4, gradient=0)
    save(s.image, "textures/entity/soldier/cavalry.png")


def royal_guard():
    s = Skin(64)
    face(s, (46, 34, 26), (52, 70, 104))
    steel, gold = (206, 208, 214), (232, 186, 70)
    s.box(32, 0, 8, 12, 8, steel, top=(222, 224, 228), noise=6, gradient=26)
    s.clear(41, 12, 47, 20)
    s.clear(48, 0, 56, 8)
    s.rect(32, 10, 64, 12, gold, noise=8, gradient=6)
    s.dots([(43, 12), (44, 12), (43, 13), (44, 13), (43, 14), (44, 14)], gold, 8)
    s.rect(32, 18, 41, 20, gold, noise=8)
    s.rect(47, 18, 64, 20, gold, noise=8)
    for y in range(0, 8):
        s.dots([(43, y), (44, y)], gold, 8)
    clothe(s, steel, steel, gold, (150, 152, 160), (196, 198, 204), (110, 30, 34), gold)
    s.rect(44, 46, 48, 50, gold, noise=8)
    s.rect(40, 50, 56, 51, gold, noise=8, gradient=0)
    s.rect(40, 56, 56, 57, gold, noise=8, gradient=0)
    s.rect(0, 33, 16, 34, gold, noise=8, gradient=0)
    s.rect(22, 26, 30, 27, gold, noise=8, gradient=0)
    save(s.image, "textures/entity/soldier/royal_guard.png")


def pikeman():
    s = Skin(67)
    face(s, (140, 92, 50), (80, 74, 56))
    # a kettle hat with a broad brim over a quilted coif
    steel = (138, 142, 150)
    s.box(32, 0, 8, 12, 8, (166, 142, 104), top=(120, 124, 132), noise=6, gradient=20)
    s.clear(41, 12, 47, 20)
    s.clear(48, 0, 56, 8)
    s.rect(32, 8, 64, 11, steel, noise=6, gradient=10)
    s.rect(32, 11, 64, 12, (184, 188, 196), noise=4, gradient=0)
    clothe(s, (122, 66, 48), MAIL, LEATHER, (96, 84, 66), (66, 48, 34), (62, 44, 28), (150, 154, 162))
    # two halves, and a breastplate under the belt
    s.rect(24, 26, 28, 38, (172, 148, 98), noise=6, gradient=16)
    s.rect(32, 26, 36, 38, (172, 148, 98), noise=6, gradient=16)
    s.rect(44, 46, 52, 50, steel, noise=5)
    s.rect(40, 54, 56, 56, (92, 62, 40), noise=5)
    save(s.image, "textures/entity/soldier/pikeman.png")


def knight():
    s = Skin(68)
    face(s, (60, 44, 30), (70, 84, 104))
    steel, brass = (188, 194, 206), (206, 160, 78)
    s.box(32, 0, 8, 12, 8, steel, top=(214, 218, 228), noise=5, gradient=28)
    s.clear(48, 0, 56, 8)
    # a great helm: a cross of brass, two slits and a row of holes
    s.rect(40, 12, 48, 13, (26, 26, 32), noise=3, gradient=0)
    s.rect(43, 10, 45, 20, brass, noise=8)
    s.rect(40, 13, 48, 14, brass, noise=8, gradient=0)
    for y in (16, 18):
        s.dots([(41, y), (42, y), (45, y), (46, y)], (58, 60, 70), 3)
    s.rect(32, 18, 64, 20, brass, noise=8, gradient=0)
    clothe(s, steel, steel, (148, 154, 168), (164, 170, 184), (120, 126, 140), (94, 34, 36), brass)
    s.rect(44, 46, 52, 50, (214, 218, 226), noise=5)
    s.rect(40, 50, 56, 51, brass, noise=8, gradient=0)
    s.rect(40, 55, 56, 56, (132, 138, 152), noise=5, gradient=0)
    s.rect(0, 29, 16, 31, (212, 216, 224), noise=4, gradient=0)
    s.rect(22, 30, 30, 31, brass, noise=8, gradient=0)
    save(s.image, "textures/entity/soldier/knight.png")


GREY = (138, 148, 146)


def hireling(name, seed, coat, hood):
    """People of the woods: grey of skin, dressed in whatever they took."""
    s = Skin(seed)
    s.box(0, 0, 8, 10, 8, GREY, noise=5, gradient=12)
    s.box(24, 0, 2, 4, 2, shade(GREY, -16), noise=3, gradient=6)
    s.dots([(9, 12), (10, 12), (11, 12), (12, 12), (13, 12), (14, 12)], (40, 44, 44))
    s.dots([(9, 13), (14, 13)], (224, 228, 220))
    s.dots([(10, 13), (13, 13)], (52, 104, 92))
    s.dots([(x, 17) for x in range(10, 14)], (96, 100, 98))
    if hood:
        s.box(32, 0, 8, 12, 8, coat, top=shade(coat, 8), noise=7, gradient=22)
        s.clear(41, 11, 47, 20)
        s.clear(48, 0, 56, 8)
        s.rect(40, 15, 48, 20, (120, 40, 36), noise=7)
    else:
        # an iron band and a scar
        s.rect(32, 10, 64, 12, (92, 94, 98), noise=8, gradient=0)
        s.dots([(43, 10), (44, 10), (34, 11), (60, 11)], (160, 162, 166), 5)
        s.dots([(12, 11), (13, 14), (14, 15), (14, 16)], (170, 110, 104), 4)
    clothe(s, coat, shade(coat, -14) if hood else GREY, (56, 46, 38), (62, 58, 56), (44, 36, 32), (44, 34, 28), (130, 132, 134))
    # a long coat with worn edges, open over the legs
    s.rect(0, 44, 28, 54, coat, noise=8, gradient=22)
    s.rect(0, 56, 28, 63, shade(coat, -16), noise=8, gradient=26)
    s.rect(6, 38, 14, 44, shade(coat, 8), noise=6)
    s.clear(9, 57, 11, 64)
    s.dots([(2, 62), (6, 62), (13, 62), (17, 62), (22, 62), (25, 62)], shade(coat, -52), 6)
    s.dots([(9, 46), (10, 48), (9, 50), (10, 52)], (172, 150, 104), 6)
    if not hood:
        fur = (112, 92, 68)
        s.rect(44, 46, 52, 50, fur, noise=12)
        s.rect(0, 44, 28, 47, fur, noise=12)
        s.rect(40, 50, 56, 52, fur, noise=12)
    save(s.image, f"textures/entity/soldier/{name}.png")


def ranks():
    """White, dyed with the second colour of the realm in game."""
    plume = (236, 236, 236)
    for name, general in (("captain", False), ("general", True)):
        s = Skin(71 + general)
        # a crest from the brow to the nape
        for y in range(0, 8):
            s.dots([(43, y), (44, y)] + ([(42, y), (45, y)] if general or y % 2 else []), shade(plume, -10 * (y % 3)), 8)
        for y in range(8, 15 if general else 12):
            s.dots([(59, y), (60, y)] + ([(58, y), (61, y)] if general else []), shade(plume, -4 * (y - 8)), 8)
        s.dots([(43, 8), (44, 8), (43, 9), (44, 9)], plume, 6)
        # bands around the upper arms
        s.rect(40, 51, 56, 53, plume, noise=8, gradient=6)
        if general:
            # a sash from shoulder to hip, front and back
            for i in range(10):
                s.dots([(6 + i * 8 // 10, 44 + i), (7 + i * 7 // 10, 44 + i)], shade(plume, -i), 6)
                s.dots([(27 - i * 8 // 10, 44 + i), (26 - i * 7 // 10, 44 + i)], shade(plume, -i), 6)
            s.rect(0, 56, 28, 57, plume, noise=8, gradient=0)
        save(s.image, f"textures/entity/soldier_{name}.png")


def units():
    import shutil
    os.makedirs(f"{ASSETS}/textures/entity/soldier", exist_ok=True)
    shutil.copyfile(f"{ASSETS}/textures/entity/soldier.png", f"{ASSETS}/textures/entity/soldier/swordsman.png")
    recruit()
    archer()
    cavalry()
    royal_guard()
    pikeman()
    knight()
    hireling("crossbowman", 65, (58, 66, 78), True)
    hireling("marauder", 66, (84, 68, 54), False)
    ranks()


def worker():
    s = Skin(51)
    face(s, (88, 60, 40), (74, 104, 72))
    # linen shirt, plain trousers, boots; the outfit of the profession goes on top
    linen = (206, 190, 158)
    s.box(16, 20, 8, 12, 6, linen)
    s.box(0, 22, 4, 12, 4, (92, 74, 56))
    s.rect(0, 34, 16, 38, (66, 44, 30), noise=5)
    s.box(40, 46, 4, 12, 4, linen, noise=5)
    s.rect(40, 58, 56, 62, SKIN, noise=5)
    s.rect(48, 46, 52, 50, SKIN, noise=5)
    s.box(44, 22, 4, 8, 4, linen, noise=5)
    s.box(40, 38, 8, 4, 4, linen, noise=5)
    save(s.image, "textures/entity/worker.png")

    # sleeves in the colours of the realm, with a rolled-up cuff
    r = Skin(52)
    cloth = (214, 214, 214)
    r.rect(40, 50, 56, 55, cloth, noise=8, gradient=30)
    r.rect(44, 46, 48, 50, cloth, noise=8)
    save(r.image, "textures/entity/worker_cloth.png")
    t = Skin(53)
    t.rect(40, 55, 56, 56, (226, 226, 226), noise=8)
    save(t.image, "textures/entity/worker_trim.png")


def noise_tile(color, seed, noise=8, size=16):
    rng = random.Random(seed)
    image = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            image.putpixel((x, y), shade(color, rng.uniform(-noise, noise)))
    return image


def blocks_and_items():
    gold = noise_tile((232, 184, 62), 31, 9)
    for x in range(16):
        gold.putpixel((x, 0), (255, 232, 140, 255))
        gold.putpixel((x, 15), (168, 118, 28, 255))
    for y in range(1, 15):
        gold.putpixel((0, y), (250, 214, 110, 255))
        gold.putpixel((15, y), (182, 130, 34, 255))
    save(gold, "textures/block/throne_gold.png")

    wood = noise_tile((84, 52, 32), 32, 5)
    for y in range(16):
        for x in range(16):
            r, g, b, a = wood.getpixel((x, y))
            grain = -14 if x % 5 == 4 else (6 if (x * 7 + y // 5) % 9 == 0 else 0)
            wood.putpixel((x, y), shade((r, g, b), grain))
    save(wood, "textures/block/throne_wood.png")

    velvet = noise_tile((150, 24, 36), 33, 6)
    for y in range(16):
        for x in range(16):
            if (x + y) % 8 == 0 or (x - y) % 8 == 0:
                r, g, b, a = velvet.getpixel((x, y))
                velvet.putpixel((x, y), shade((r, g, b), -22))
            if x % 8 == 0 and y % 8 == 0:
                velvet.putpixel((x, y), (236, 190, 74, 255))
    save(velvet, "textures/block/throne_velvet.png")

    # the storekeeper's desk: planks between darker posts, with a drawer
    desk = noise_tile((146, 104, 62), 35, 6)
    for y in range(16):
        for x in range(16):
            if x in (0, 1, 14, 15) or y in (2, 3, 14, 15):
                desk.putpixel((x, y), shade((92, 60, 36), random.Random(x * 31 + y).uniform(-6, 6)))
            elif x % 4 == 1 or y == 9:
                desk.putpixel((x, y), shade((118, 80, 46), 0))
    for x in (7, 8):
        desk.putpixel((x, 6), (232, 184, 62, 255))
    save(desk, "textures/block/warehouse_side.png")

    # an open ledger: two pages with lines of writing, then the inkwell and the edge of the pages
    book = noise_tile((234, 222, 190), 36, 4)
    for y in range(12):
        for x in range(16):
            if x in (7, 8):
                book.putpixel((x, y), (186, 168, 130, 255))
            elif x in (0, 15) or y in (0, 11):
                book.putpixel((x, y), (122, 44, 36, 255))
            elif y % 2 == 0 and 1 < x < 14 and (x * 5 + y * 3) % 7:
                book.putpixel((x, y), (112, 92, 74, 255))
    for y in (12, 13):
        for x in range(16):
            book.putpixel((x, y), (38, 40, 62, 255))
    save(book, "textures/block/warehouse_book.png")

    # crown: gold on the left half, gems on the right
    crown = Image.new("RGBA", (16, 16), CLEAR)
    rng = random.Random(34)
    for y in range(16):
        for x in range(8):
            base = 24 if y % 8 == 0 else (-34 if y % 8 == 7 else 0)
            crown.putpixel((x, y), shade((240, 190, 60), base + rng.uniform(-9, 9)))
    gems = {(8, 0): (206, 32, 48), (12, 0): (40, 96, 214), (8, 4): (34, 168, 92), (12, 4): (150, 26, 44)}
    for (gx, gy), color in gems.items():
        for y in range(4):
            for x in range(4):
                glint = 70 if (x, y) == (0, 0) else (24 if x + y < 3 else -24)
                crown.putpixel((gx + x, gy + y), shade(color, glint))
    for y in range(8, 16):
        for x in range(8, 16):
            crown.putpixel((x, y), shade((118, 20, 34), rng.uniform(-8, 8)))
    save(crown, "textures/item/crown.png")


# --- interface ----------------------------------------------------------------------------------

PAPER = (226, 205, 163)
INK = (62, 40, 24)


def sprite(image, name, border=None):
    save(image, f"textures/gui/sprites/{name}.png")
    if border is not None:
        meta = {"gui": {"scaling": {"type": "nine_slice", "width": image.width, "height": image.height, "border": border}}}
        with open(f"{ASSETS}/textures/gui/sprites/{name}.png.mcmeta", "w", newline="\n") as f:
            json.dump(meta, f, indent=2)


def frame(size, fill, rings, seed, noise=5):
    """A square with concentric one-pixel rings, outermost first."""
    image = noise_tile(fill, seed, noise, size)
    for i, color in enumerate(rings):
        light, dark = (color, color) if not isinstance(color, list) else color
        for k in range(i, size - i):
            image.putpixel((k, i), light + (255,))
            image.putpixel((i, k), light + (255,))
        for k in range(i, size - i):
            image.putpixel((k, size - 1 - i), dark + (255,))
            image.putpixel((size - 1 - i, k), dark + (255,))
    return image


def interface():
    # main panel: dark wood frame, gold fillet, aged paper
    panel = frame(48, PAPER, [(28, 17, 10), [(110, 70, 42), (70, 42, 24)], [(92, 57, 34), (58, 34, 19)], [(74, 45, 26), (92, 57, 34)], (34, 20, 11),
                              [(236, 190, 84), (166, 116, 36)], (120, 84, 40), (198, 172, 126), (212, 189, 145)], 41, 4)
    for cx, cy in ((0, 0), (41, 0), (0, 41), (41, 41)):
        for y in range(7):
            for x in range(7):
                edge = x in (0, 6) or y in (0, 6)
                color = (60, 38, 10) if edge else (250, 214, 112) if x + y < 5 else (186, 134, 44)
                panel.putpixel((cx + x, cy + y), color + (255,))
        panel.putpixel((cx + 3, cy + 3), (160, 28, 40, 255))
    sprite(panel, "panel", 10)

    sprite(frame(24, shade(PAPER, -18)[:3], [(140, 108, 66), [(186, 158, 112), (236, 218, 180)]], 42, 3), "card", 4)
    sprite(frame(24, (198, 168, 112), [(150, 104, 36), [(226, 186, 92), (236, 206, 130)]], 43, 3), "card_selected", 4)
    sprite(frame(24, (118, 78, 46), [(40, 24, 13), [(160, 112, 70), (78, 48, 27)]], 44, 4), "button", 4)
    sprite(frame(24, (146, 98, 56), [(250, 214, 112), [(190, 136, 84), (98, 62, 35)]], 45, 4), "button_hover", 4)
    sprite(frame(24, (148, 132, 110), [(110, 96, 78), [(168, 152, 130), (128, 113, 93)]], 46, 3), "button_disabled", 4)
    sprite(frame(24, (168, 34, 44), [(60, 10, 14), [(214, 80, 84), (112, 18, 26)]], 47, 4), "button_selected", 4)
    sprite(frame(12, (92, 72, 48), [(58, 40, 24), [(70, 52, 33), (112, 90, 62)]], 48, 2), "bar_back", 3)

    bar = Image.new("RGBA", (8, 6))
    for y, v in enumerate((255, 236, 214, 196, 176, 150)):
        for x in range(8):
            bar.putpixel((x, y), (v, v, v, 255))
    sprite(bar, "bar_fill", {"left": 1, "right": 1, "top": 0, "bottom": 0})

    # arrival banner: a ribbon of cloth, tinted with the colours of the realm
    ribbon = Image.new("RGBA", (64, 32), CLEAR)
    rng = random.Random(49)
    for y in range(3, 29):
        notch = abs(y - 15.5) < 13 and int(8 - abs(y - 15.5) * 0.55)
        for x in range(64):
            inside = notch <= x < 64 - notch if x < 12 or x >= 52 else True
            if inside:
                v = 214 - (30 if y in (3, 28) else 0) + (18 if y in (4,) else 0) - abs(y - 15.5) * 1.6
                if y in (6, 25):
                    v = 255
                v += rng.uniform(-5, 5) if y not in (6, 25) else 0
                ribbon.putpixel((x, y), (int(min(255, v)),) * 3 + (255,))
    sprite(ribbon, "ribbon", {"left": 16, "right": 16, "top": 8, "bottom": 8})

    icons = {
        "coin": ["..####..", ".#yyyy#.", "#yYYyyo#", "#yYgGyo#", "#yygGyo#", "#yyyyoo#", ".#oooo#.", "..####.."],
        "people": ["...##...", "..#ss#..", "..#ss#..", ".##nn##.", "#bbbbbb#", "#bsbbsb#", "#bbbbbb#", ".######."],
        "mood": ["..####..", ".#yyyy#.", "#yyyyyy#", "#y#yy#y#", "#yyyyyy#", "#y#yy#y#", ".#y##y#.", "..####.."],
        "sword": [".....###", "....#wl#", "...#wl#.", "#.#wl#..", "###l#...", ".##b#...", "#b###...", "##......"],
        "crown": ["........", "#..##..#", "y#.yy.#y", "yy#yy#yy", "yYyyyyoy", "yrYgYbyo", "oooooooo", "########"],
        "food": [".....##.", "....#Yy#", "...#Yy#.", "..#Yyo#.", ".#Yyo#..", "#Yyo#...", "#oo#....", ".##....."],
        "wood": [".######.", "#tTTTTb#", "#T####b#", "#T#TT#b#", "#T#TT#b#", "#T####b#", "#bbbbbb#", ".######."],
        "stone": ["........", "..####..", ".#wwll#.", "#wwlllk#", "#wlllkk#", "#llkkkk#", ".######.", "........"],
        "iron": ["........", "........", "..#####.", ".#wwwl#.", "#wwwll#.", "#llllk#.", "######..", "........"],
        "tools": [".####...", "#wwll#..", ".##lbl#.", "..#b#lk#", ".#b##l#.", "#b#..##.", "##......", "........"],
        "hammer": ["..####..", ".#wwlk#.", ".#lllk##", "..#tb#..", "..#tb#..", "..#tb#..", "..#tb#..", "...##..."],
        "scales": ["...##...", ".######.", ".#.##.#.", "###.####", "yyy#.yyy", ".y.##.y.", "...##...", "..####.."],
        "ship": ["...#....", "...##...", "..w#ww..", ".ww#www.", ".ww#www.", "####b###", "#tTTTT#.", ".#####.."],
        "heir": ["........", "...#....", "#.#y#.#.", "y#yYy#y.", "yyyYyyy.", "yYyyyoy.", "ooooooo.", "#######."],
        "ring": ["...##...", "..#lw#..", "...##...", "..#yy#..", ".#y##y#.", ".#y##y#.", "..#oo#..", "...##..."],
        "bars": ["########", "#l.l.l.#", "#l.l.l.#", "#l.l.l.#", "#k.k.k.#", "#k.k.k.#", "#k.k.k.#", "########"],
        "caravan": ["......##", ".....#T#", ".##..#T#", "#rr###T#", "#rrTTTT#", "#TTTTTT#", ".#T##T#.", ".##..##."],
        "post": ["...#....", "...##W#.", "...#WW#.", "...#....", "#.#W#.#.", "#W#W#W#.", "#WWWWW#.", "#######."],
        "site": ["...#....", "........", "...#.#..", "........", "#.#.#.#.", "........", "#.....#.", "#.#.#.#."],
        "flag": [".##.....", ".#W###..", ".#WWWW#.", ".#WWWW#.", ".#W###..", ".##.....", ".#......", ".#......"],
        "plan": [".######.", "#yYYYYy#", "#Y####Y#", "#YY##YY#", "#YY##YY#", "#YYYYYY#", "#yY##Yy#", ".######."],
        "company": [".######.", "#bbwwbb#", "#bbwwbb#", "#wwwwww#", "#bbwwbb#", ".#bwwb#.", "..#ww#..", "...##..."],
        "enemy": [".######.", "#rwrrwr#", "#rrwwrr#", "#rrwwrr#", "#rwrrwr#", ".#rrrr#.", "..#rr#..", "...##..."],
        "player": ["...##...", "..#ww#..", "..#ww#..", ".#wwww#.", ".#wrrw#.", "#wwrrww#", "#w#rr#w#", "##.##.##"],
        "book": ["........", "###..###", "#WW##WW#", "#Wl##lW#", "#WW##WW#", "#Wl##lW#", "#rr##rr#", "########"],
        "scroll": [".#######", "#tYYYYt#", ".#YooY#.", ".#YYYY#.", ".#YooY#.", ".#YYYY#.", "#tYYYYt#", "#######."],
        "gear": ["..#ll#..", ".#llll#.", "#ll##ll#", "ll#..#ll", "ll#..#ll", "#kk##kk#", ".#kkkk#.", "..#kk#.."],
        "bell": ["...##...", "..#yy#..", ".#yYyo#.", ".#yYyo#.", ".#yYyo#.", "#yyyyoo#", "########", "...oo..."],
        "house": ["...##...", "..#rr#..", ".#rrrr#.", "#rrrrrr#", "##tttt##", ".#t##t#.", ".#t##t#.", ".######."],
        "lens": ["..###...", ".#www#..", "#wWwww#.", "#wwwww#.", ".#www#..", "..###b#.", ".....#b#", "......#."],
        "globe": ["..####..", ".#bbWW#.", "#bbWWWb#", "#WWbbWb#", "#WWWbbb#", "#bWWbbW#", ".#bbWW#.", "..####.."],
        "map": ["##....##", "#Y####t#", "#YYttrr#", "#YrYtrr#", "#YYrrtt#", "#YYYttt#", "#Y####t#", "##....##"],
        "road": ["...##...", "..#tt#..", "..#tT#..", ".#tlt#..", ".#tTtt#.", "#ttltt#.", "#tTttlt#", "########"],
    }
    colors = {".": CLEAR, "#": (46, 30, 20, 255), "y": (240, 192, 70, 255), "Y": (255, 232, 140, 255), "o": (190, 134, 40, 255), "g": (150, 100, 26, 255),
              "G": (122, 80, 20, 255), "s": (206, 154, 122, 255), "n": (172, 115, 88, 255), "b": (110, 70, 42, 255), "w": (222, 224, 228, 255),
              "l": (178, 180, 186, 255), "k": (126, 128, 136, 255), "r": (200, 36, 50, 255), "t": (206, 164, 104, 255), "T": (180, 136, 80, 255), "W": (255, 255, 255, 255)}
    # Towns on the map. White takes the colour of the realm.
    towns = {
        "village": ["............", "............", "............", ".....##.....", "....#WW#....", "...#WWWW#...", "..#WWWWWW#..", "...#tttt#...", "...#t##t#...", "...#t##t#...",
                    "...######...", "............"],
        "town": ["............", "..#.........", "..##........", "..#WW#......", ".#####......", ".#tt#..##...", ".#tt#.#WW#..", ".#tt##WWWW#.", ".#tt#WWWWWW#", ".#tt##tt#t#.",
                 ".#tt##t##t#.", ".##########."],
        "city": [".....#......", ".....#WW....", ".....##.....", ".#.#.##.#.#.", ".###WWWW###.", ".#t#tttt#t#.", ".#t#t##t#t#.", "##t######t##", "#WWWWWWWWWW#", "#tttt##tttt#",
                 "#tttt##tttt#", "############"],
    }

    for name, rows in towns.items():
        image = Image.new("RGBA", (12, 12))
        for y, row in enumerate(rows):
            for x, key in enumerate(row):
                image.putpixel((x, y), colors[key])
        sprite(image, f"icon/{name}")

    for name, rows in icons.items():
        image = Image.new("RGBA", (8, 8))
        for y, row in enumerate(rows):
            for x, key in enumerate(row):
                image.putpixel((x, y), colors[key])
        sprite(image, f"icon/{name}")


def mod_icon():
    """128x128 icon: a crowned shield."""
    image = Image.new("RGBA", (32, 32), CLEAR)
    for y in range(32):
        for x in range(32):
            dx = abs(x - 15.5)
            limit = 11.5 if y < 20 else 11.5 - (y - 20) ** 1.35 * 0.48
            if 9 <= y < 31 and dx <= limit:
                rim = dx > limit - 1.6 or y == 9
                left = x < 16
                field = (168, 34, 44) if left == (y < 19) else (36, 66, 132)
                image.putpixel((x, y), ((240, 192, 70) if rim else shade(field, 14 - y)[:3]) + (255,))
    crown = ["y....y....y", "yy..yyy..yy", "yyyyyyyyyyy", "yrryybbyrry", "ooooooooooo"]
    table = {"y": (250, 208, 88, 255), "o": (186, 130, 38, 255), "r": (206, 32, 48, 255), "b": (40, 96, 214, 255)}
    for y, row in enumerate(crown):
        for x, key in enumerate(row):
            if key != ".":
                for k in range(2):
                    px = 5 + x * 2 + k
                    image.putpixel((px, 1 + y * 2 - (y > 3)), table[key])
                    if y < 4:
                        image.putpixel((px, 2 + y * 2 - (y > 3)), table[key])
    save(image.resize((128, 128), Image.NEAREST), "icon.png")


king()
courtier()
soldier()
units()
worker()
blocks_and_items()
interface()
mod_icon()
print("textures done")
