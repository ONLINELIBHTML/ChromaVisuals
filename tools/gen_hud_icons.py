"""
Генератор иконок полосок HUD (ChromaVisuals). Цвет задаётся в игре (настройка «Icon color»).

Каждая иконка рисуется в большом разрешении (400x400) со сглаживанием и уменьшается до
размеров 10/20/30/40 px — по одному на масштаб интерфейса 1x..4x, чтобы в игре один пиксель
текстуры приходился ровно на один пиксель экрана (чёткие края на любом GUI scale).

Запуск из корня проекта:  python3 tools/gen_hud_icons.py
Результат: src/main/resources/assets/chromavisuals/textures/hud/icons/<name>_<size>.png
"""
import math
import os
from PIL import Image, ImageDraw, ImageFilter

S = 400  # размер холста для рисования
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "chromavisuals", "textures", "hud", "icons")
SIZES = [10, 20, 30, 40]


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))


def vgradient(top, bottom):
    """Вертикальный градиент на весь холст."""
    img = Image.new("RGBA", (S, S))
    d = ImageDraw.Draw(img)
    for y in range(S):
        d.line([(0, y), (S, y)], fill=lerp(top, bottom, y / (S - 1)))
    return img


def fill_shape(mask, top, bottom):
    """Заливка маски градиентом."""
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    img.paste(vgradient(top, bottom), (0, 0), mask)
    return img


def outline(mask, color, width):
    """Тёмная обводка вокруг маски (для читаемости на любом фоне)."""
    grown = mask.filter(ImageFilter.MaxFilter(width * 2 + 1))
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    img.paste(Image.new("RGBA", (S, S), color), (0, 0), grown)
    return img


def highlight(mask, box, alpha=110):
    """Мягкий светлый блик (эллипс), обрезанный по форме."""
    h = Image.new("L", (S, S), 0)
    ImageDraw.Draw(h).ellipse(box, fill=alpha)
    h = h.filter(ImageFilter.GaussianBlur(10))
    h = Image.composite(h, Image.new("L", (S, S), 0), mask)
    img = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    img.putalpha(h)
    return img


def compose(*layers):
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    for layer in layers:
        out = Image.alpha_composite(out, layer)
    return out


def mask_new():
    return Image.new("L", (S, S), 0)


# ---------------------------------------------------------------- фигуры

def heart_mask():
    m = mask_new()
    d = ImageDraw.Draw(m)
    pts = []
    for i in range(720):
        t = math.pi * 2 * i / 720
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((S / 2 + x * 11.2, S / 2 - y * 11.2 - 18))
    d.polygon(pts, fill=255)
    return m


def shield_mask():
    m = mask_new()
    d = ImageDraw.Draw(m)
    top, bottom, left, right = 48, 360, 70, 330
    pts = [(S / 2, top - 6), (right, top + 40)]
    # правый бок плавно сходится к острию
    for i in range(1, 41):
        t = i / 40
        x = right - (right - S / 2) * (t ** 1.8)
        y = top + 40 + (bottom - top - 40) * t
        pts.append((x, y))
    for i in range(40, 0, -1):
        t = i / 40
        x = left + (S / 2 - left) * (t ** 1.8)
        y = top + 40 + (bottom - top - 40) * t
        pts.append((x, y))
    pts.append((left, top + 40))
    d.polygon(pts, fill=255)
    return m


def drumstick_masks():
    """Окорок: мясо (повёрнутый овал) + кость с «шариками» на конце."""
    meat = mask_new()
    d = ImageDraw.Draw(meat)
    d.ellipse((60, 50, 300, 260), fill=255)
    meat = meat.rotate(-35, center=(180, 155), resample=Image.BICUBIC)
    bone = mask_new()
    b = ImageDraw.Draw(bone)
    b.line([(225, 230), (318, 323)], fill=255, width=46)
    b.ellipse((292, 278, 352, 338), fill=255)
    b.ellipse((268, 316, 328, 376), fill=255)
    return meat, bone


def circle_mask(box):
    m = mask_new()
    ImageDraw.Draw(m).ellipse(box, fill=255)
    return m


def star_mask(cx, cy, r_out, r_in, points=4, rot=0.0):
    m = mask_new()
    pts = []
    for i in range(points * 2):
        a = rot + math.pi * i / points - math.pi / 2
        r = r_out if i % 2 == 0 else r_in
        pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
    ImageDraw.Draw(m).polygon(pts, fill=255)
    return m


# ---------------------------------------------------------------- иконки
#
# Каждая иконка — три слоя, которые в игре рисуются друг на друге:
#   under — тёмная обводка и детали, которые не перекрашиваются (кость окорока);
#   body  — сама форма в оттенках серого; в игре умножается на «Цвет иконки» из настроек;
#   over  — белые блики и искры поверх.
# Слои лежат в одной PNG рядом: [under | body | over], ширина = 3 × размер.

DARK = (18, 14, 24, 235)
EMPTY = lambda: Image.new("RGBA", (S, S), (0, 0, 0, 0))
GRAY_TOP, GRAY_BOTTOM = (255, 255, 255, 255), (150, 150, 150, 255)


def gray(mask, top=1.0, bottom=0.59):
    t = int(255 * top)
    b = int(255 * bottom)
    return fill_shape(mask, (t, t, t, 255), (b, b, b, 255))


def icon_health():
    m = heart_mask()
    return outline(m, DARK, 18), gray(m), highlight(m, (95, 70, 205, 170), 150)


def icon_armor():
    m = shield_mask()
    inner = m.filter(ImageFilter.MinFilter(41))
    ridge = mask_new()
    ImageDraw.Draw(ridge).rectangle((S / 2 - 9, 60, S / 2 + 9, 340), fill=255)
    ridge = Image.composite(ridge, mask_new(), inner)
    body = compose(gray(m, 1.0, 0.62), gray(inner, 0.78, 0.45), gray(ridge, 1.0, 0.8))
    return outline(m, DARK, 18), body, highlight(inner, (95, 75, 210, 175), 90)


def icon_food(golden=False):
    meat, bone = drumstick_masks()
    both = Image.composite(Image.new("L", (S, S), 255), meat, bone)
    bone_fill = (fill_shape(bone, (255, 248, 215, 255), (232, 205, 140, 255)) if golden
                 else fill_shape(bone, (252, 246, 236, 255), (205, 196, 182, 255)))
    over = [highlight(meat, (90, 70, 200, 150), 120)]
    if golden:
        over.append(fill_shape(star_mask(300, 95, 70, 20), (255, 255, 240, 255), (255, 240, 190, 255)))
    return compose(outline(both, DARK, 18), bone_fill), gray(meat), compose(*over)


def icon_air():
    big = circle_mask((40, 70, 290, 320))
    small = circle_mask((268, 40, 360, 132))
    both = Image.composite(Image.new("L", (S, S), 255), big, small)
    body = compose(gray(big, 1.0, 0.55), gray(big.filter(ImageFilter.MinFilter(31)), 0.85, 0.65),
                   gray(small, 1.0, 0.6), gray(small.filter(ImageFilter.MinFilter(21)), 0.88, 0.7))
    over = compose(highlight(big, (80, 105, 170, 175), 230), highlight(small, (285, 55, 315, 85), 220))
    return outline(both, DARK, 16), body, over


def icon_xp():
    orb = circle_mask((50, 50, 350, 350))
    ring = orb.filter(ImageFilter.MaxFilter(33))
    glow = circle_mask((10, 10, 390, 390)).filter(ImageFilter.GaussianBlur(18))
    glow = Image.composite(mask_new(), glow.point(lambda v: int(v * 0.45)), ring)
    glow_img = Image.new("RGBA", (S, S), (255, 255, 255, 0))
    glow_img.putalpha(glow)
    star = star_mask(200, 200, 120, 34, points=4)
    over = compose(fill_shape(star, (255, 255, 245, 255), (235, 240, 225, 255)),
                   highlight(orb, (95, 80, 215, 185), 120))
    return outline(orb, DARK, 16), compose(glow_img, gray(orb, 1.0, 0.5)), over


ICONS = {
    "health": icon_health,
    "armor": icon_armor,
    "hunger": lambda: icon_food(False),
    "saturation": lambda: icon_food(True),
    "air": icon_air,
    "xp": icon_xp,
}


def main():
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        if f.endswith(".png"):
            os.remove(os.path.join(OUT, f))
    for name, fn in ICONS.items():
        layers = fn()
        for size in SIZES:
            sheet = Image.new("RGBA", (size * 3, size), (0, 0, 0, 0))
            for i, layer in enumerate(layers):
                sheet.paste(layer.resize((size, size), Image.LANCZOS), (i * size, 0))
            sheet.save(os.path.join(OUT, f"{name}_{size}.png"))
    print("ok:", OUT)


if __name__ == "__main__":
    main()
