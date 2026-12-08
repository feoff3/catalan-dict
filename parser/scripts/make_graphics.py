#!/usr/bin/env python3
"""
Render the Google Play store graphics into docs/graphics/ (served by GitHub Pages):

    icon-512.png             512 x 512   Play Store app icon (full-bleed square; Play rounds the corners)
    feature-graphic.png      1024 x 500  Play Store feature graphic
    icon-1024.png            1024 x 1024 high-res icon (for the website / future use)

Same design as the Android launcher icon (android/app/src/main/res/drawable/ic_launcher_*.xml):
Senyera stripes with a white "dictionary page" badge.

Usage:  .venv/bin/python scripts/make_graphics.py
Needs:  Pillow (in requirements.txt). Fonts: macOS Arial; falls back to Pillow's default font.
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent.parent
OUT = ROOT / "docs" / "graphics"

YELLOW = (252, 221, 9)
RED = (218, 18, 26)
DARK_RED = (183, 28, 28)
WHITE = (255, 255, 255)
CREAM = (255, 253, 248)
INK = (29, 27, 26)
MUTED = (95, 90, 85)
SS = 4  # supersampling factor for smooth edges

FONT_DIRS = [Path("/System/Library/Fonts/Supplemental"), Path("/Library/Fonts"),
             Path("/usr/share/fonts/truetype/msttcorefonts")]


def font(name, size):
    for d in FONT_DIRS:
        p = d / name
        if p.exists():
            return ImageFont.truetype(str(p), size)
    return ImageFont.load_default(size)


def senyera(draw, box):
    """Nine equal horizontal stripes: yellow / red alternating (4 red)."""
    x0, y0, x1, y1 = box
    h = (y1 - y0) / 9
    draw.rectangle(box, fill=YELLOW)
    for i in (1, 3, 5, 7):
        draw.rectangle((x0, y0 + i * h, x1, y0 + (i + 1) * h), fill=RED)


def badge(img, cx, cy, size):
    """White rounded 'page' with three red text lines, with a soft shadow."""
    w, h = size * 0.92, size * 0.74
    box = (cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
    r = size * 0.12

    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    off = size * 0.035
    sd.rounded_rectangle((box[0] + off, box[1] + off * 1.5, box[2] + off, box[3] + off * 1.5),
                         radius=r, fill=(0, 0, 0, 90))
    shadow = shadow.filter(ImageFilter.GaussianBlur(size * 0.04))
    img.alpha_composite(shadow)

    d = ImageDraw.Draw(img)
    d.rounded_rectangle(box, radius=r, fill=WHITE)
    lh = h * 0.11
    left = box[0] + w * 0.16
    for i, frac in enumerate((0.68, 0.68, 0.44)):
        top = box[1] + h * (0.24 + i * 0.22)
        d.rounded_rectangle((left, top, left + w * frac, top + lh), radius=lh / 2, fill=DARK_RED)


def make_icon(px):
    s = px * SS
    img = Image.new("RGBA", (s, s))
    senyera(ImageDraw.Draw(img), (0, 0, s, s))
    badge(img, s / 2, s / 2, s * 0.56)
    return img.resize((px, px), Image.LANCZOS).convert("RGB")


def make_feature():
    W, H = 1024 * SS, 500 * SS
    img = Image.new("RGBA", (W, H), CREAM + (255,))
    d = ImageDraw.Draw(img)

    # left panel: stripes + badge
    panel = int(W * 0.38)
    senyera(d, (0, 0, panel, H))
    badge(img, panel / 2, H / 2, H * 0.62)
    d = ImageDraw.Draw(img)

    # right: text
    x = panel + 70 * SS
    d.text((x, 120 * SS), "Diccionari Català", font=font("Arial Bold.ttf", 64 * SS), fill=INK)
    d.text((x, 205 * SS), "Catalan–English dictionary", font=font("Arial.ttf", 34 * SS), fill=MUTED)
    d.text((x, 247 * SS), "for learners", font=font("Arial.ttf", 34 * SS), fill=MUTED)
    bullets = ["Search without accents", "Full verb conjugations", "Conjugation drill"]
    f = font("Arial Bold.ttf", 28 * SS)
    for i, b in enumerate(bullets):
        y = (320 + i * 44) * SS
        d.ellipse((x, y + 9 * SS, x + 12 * SS, y + 21 * SS), fill=DARK_RED)
        d.text((x + 26 * SS, y), b, font=f, fill=DARK_RED)

    return img.resize((1024, 500), Image.LANCZOS).convert("RGB")  # Play: no alpha


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    outputs = {
        "icon-512.png": make_icon(512),
        "icon-1024.png": make_icon(1024),
        "feature-graphic.png": make_feature(),
    }
    for name, im in outputs.items():
        im.save(OUT / name, optimize=True)
        print(f"{OUT / name}  {im.size[0]}x{im.size[1]}")


if __name__ == "__main__":
    main()
