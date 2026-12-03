#!/usr/bin/env python3
"""Fix the teal spill on king-jarbi-logo-v5.png.

The v5 erase painted a rectangular band with TEAL, but the square's bottom
corners curve inward (radius 320), so teal spilled into the cream outside
the square at the bottom corners. This patch repaints that band using the
square's real rounded-rectangle mask, preserving the pink divider.
"""
from PIL import Image, ImageDraw

BASE = "/home/hatch/workspace/muse-multi-account/branding"
V5 = BASE + "/king-jarbi-logo-v5.png"
OUT = BASE + "/king-jarbi-logo-v6.png"

TEAL = (1, 89, 89)
CREAM = (253, 244, 228)
PINK = (254, 165, 192)

img = Image.open(V5).convert("RGB")
W, H = img.size

mask = Image.new("L", (W, H), 0)
md = ImageDraw.Draw(mask)
md.rounded_rectangle([234, 255, 1364, 1360], radius=320, fill=255)
mpix = mask.load()

for y in range(1240, 1276):
    for x in range(150, 1451):
        r, g, b = img.getpixel((x, y))
        # keep the pink divider (incl. its anti-aliased edges)
        if abs(r - PINK[0]) + abs(g - PINK[1]) + abs(b - PINK[2]) < 150:
            continue
        img.putpixel((x, y), TEAL if mpix[x, y] else CREAM)

img.save(OUT)
print("saved:", OUT)
