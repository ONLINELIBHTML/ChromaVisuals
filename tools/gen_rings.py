"""
Кольца прогресса для панели зелий (Potion Rings). 32 кадра (0..100%) в сетке 8×4,
по одному атласу на масштаб интерфейса 1x..4x: кольцо 22 GUI-пикселя → 22/44/66/88 px.
Запуск из корня проекта:  python3 tools/gen_rings.py
"""
import math
import os
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "chromavisuals", "textures", "hud")
FRAMES = 32
COLS = 8
BASE = 22
SS = 8  # сглаживание


def ring(size, frac):
    big = size * SS
    img = Image.new("L", (big, big), 0)
    d = ImageDraw.Draw(img)
    width = max(2, round(big * 0.12))
    pad = width / 2 + SS
    box = (pad, pad, big - pad, big - pad)
    if frac >= 0.999:
        d.ellipse(box, outline=255, width=width)
    elif frac > 0:
        start = -90
        end = -90 + 360 * frac
        d.arc(box, start, end, fill=255, width=width)
        # скруглённые концы дуги
        r = (big - 2 * pad) / 2
        cx = cy = big / 2
        for ang in (start, end):
            a = math.radians(ang)
            x = cx + math.cos(a) * r
            y = cy + math.sin(a) * r
            d.ellipse((x - width / 2, y - width / 2, x + width / 2, y + width / 2), fill=255)
    small = img.resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size, size), (255, 255, 255, 0))
    out.putalpha(small)
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    for scale in (1, 2, 3, 4):
        size = BASE * scale
        rows = FRAMES // COLS
        atlas = Image.new("RGBA", (size * COLS, size * rows), (0, 0, 0, 0))
        for i in range(FRAMES):
            frac = (i + 1) / FRAMES
            atlas.paste(ring(size, frac), ((i % COLS) * size, (i // COLS) * size))
        atlas.save(os.path.join(OUT, f"rings_{size}.png"))
    print("ok")


if __name__ == "__main__":
    main()
