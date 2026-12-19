"""PWA ikonlarını ve iOS açılış görsellerini public/favicon.svg tasarımından üretir.

Çalıştırma (frontend klasöründen): python scripts/generate-pwa-icons.py
Gereken: Pillow. Çıktılar public/icons/ altına yazılır ve repoya girer.
"""

from pathlib import Path

from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "public" / "icons"
TOP = (0x66, 0x89, 0xFF)
BOTTOM = (0x3A, 0x6E, 0xD1)
SPLASH_BG = (0xF4, 0xF7, 0xFC)
# iOS açılış görselleri: (genişlik, yükseklik, css genişlik, css yükseklik, piksel oranı)
SPLASH = [
    (750, 1334, 375, 667, 2),
    (828, 1792, 414, 896, 2),
    (1170, 2532, 390, 844, 3),
    (1179, 2556, 393, 852, 3),
    (1284, 2778, 428, 926, 3),
    (1290, 2796, 430, 932, 3),
]


def gradient(size: int) -> Image.Image:
    """Sol üstten sağ alta çapraz geçiş (SVG'deki linearGradient)."""
    img = Image.new("RGB", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * (size - 1))
            px[x, y] = tuple(round(a + (b - a) * t) for a, b in zip(TOP, BOTTOM))
    return img


def bars(img: Image.Image, box: tuple[float, float, float]) -> None:
    """Üç dikey çubuk; box = (sol, üst, ölçek) 64 birimlik SVG koordinatlarında."""
    left, top, scale = box
    overlay = Image.new("RGBA", img.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(overlay)
    for x, alpha in ((14, 1.0), (27, 0.7), (40, 0.45)):
        x0 = left + (x - 14) * scale
        draw.rectangle(
            [x0, top, x0 + 10 * scale - 1, top + 36 * scale - 1],
            fill=(255, 255, 255, round(255 * alpha)),
        )
    img.alpha_composite(overlay)


def icon(size: int, rounded: bool, safe: float) -> Image.Image:
    """safe: içeriğin kapladığı oran (maskable için güvenli alan %80 içinde kalır)."""
    base = gradient(size).convert("RGBA")
    scale = size / 64 * safe
    offset = (size - 36 * scale) / 2
    bars(base, (offset, offset, scale))
    if not rounded:
        return base
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=size * 14 / 64, fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(base, (0, 0), mask)
    return out


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    icon(192, True, 1.0).save(OUT / "icon-192.png")
    icon(512, True, 1.0).save(OUT / "icon-512.png")
    icon(512, False, 0.7).save(OUT / "maskable-512.png")
    # iOS köşeleri kendisi yuvarlar; şeffaflık siyah görünür, bu yüzden tam kare ve RGB.
    icon(180, False, 0.8).convert("RGB").save(OUT / "apple-touch-icon.png")
    for width, height, *_ in SPLASH:
        splash = Image.new("RGBA", (width, height), SPLASH_BG + (255,))
        mark = icon(round(width * 0.28), True, 1.0)
        splash.alpha_composite(mark, ((width - mark.width) // 2, (height - mark.height) // 2))
        splash.convert("RGB").save(OUT / f"splash-{width}x{height}.png", optimize=True)


if __name__ == "__main__":
    main()
