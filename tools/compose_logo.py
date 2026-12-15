"""Lays the rendered stone castle (tools/logo_stone.py) over an in-game shader screenshot.

python tools/compose_logo.py <render.png> <background.png> <out_dir>
"""
import sys
from pathlib import Path

from PIL import Image, ImageFilter

from make_logo import background

art = Image.open(sys.argv[1]).convert("RGBA")
art = art.crop(art.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox())
out = Path(sys.argv[3])
out.mkdir(parents=True, exist_ok=True)
art.save(out / "logo_castello_trasparente.png")

for size in (1024, 512):
    bg = background(sys.argv[2], size)
    scale = size * 0.84 / max(art.size)
    mark = art.resize((round(art.width * scale), round(art.height * scale)), Image.LANCZOS)
    x = (size - mark.width) // 2
    y = (size - mark.height) // 2 + round(size * 0.02)
    shadow = Image.new("RGBA", mark.size, (0, 0, 0, 255))
    shadow.putalpha(mark.getchannel("A").point(lambda v: v * 0.75))
    shadow_layer = Image.new("RGBA", bg.size, (0, 0, 0, 0))
    shadow_layer.alpha_composite(shadow, (x, y + round(size * 0.015)))
    bg.alpha_composite(shadow_layer.filter(ImageFilter.GaussianBlur(size / 60)))
    bg.alpha_composite(mark, (x, y))
    bg.convert("RGB").save(out / f"logo_castello_{size}.png")
