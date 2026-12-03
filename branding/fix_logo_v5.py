#!/usr/bin/env python3
"""Fix the divider line on king-jarbi-logo-v4.png.

v4's divider was drawn with a wrongly sampled gray-mauve color and spans past
the square's edges. This patch erases it and redraws the real pink divider
(detected robustly from v1) inside the square.
"""
from PIL import Image, ImageDraw

BASE = "/home/hatch/workspace/muse-multi-account/branding"
V1 = BASE + "/media-generation-king-jarbi-logo-0-32008983-c419-4ba4-86d1-3a7688395a84.png"
V4 = BASE + "/king-jarbi-logo-v4.png"
OUT = BASE + "/king-jarbi-logo-v5.png"

TEAL = (1, 89, 89)
CREAM = (253, 244, 228)

v1 = Image.open(V1).convert("RGB")
W, H = v1.size


def is_pink(px):
    r, g, b = px
    return r > 210 and 130 < g < 200 and 160 < b < 215 and 25 < r - b < 90


# Find the divider row: the y in 1100..1350 with the most pink pixels.
best_y, best_n = None, 0
for y in range(1100, 1350):
    n = sum(1 for x in range(300, 1300) if is_pink(v1.getpixel((x, y))))
    if n > best_n:
        best_y, best_n = y, n
print("divider row:", best_y, "pink px:", best_n)

# Contiguous pink run around the center on that row.
xs = [x for x in range(W) if is_pink(v1.getpixel((x, best_y)))]
# take the run containing the center
cx = W // 2
run = [x for x in xs if abs(x - cx) < 500]
x0, x1 = min(run), max(run)
print("divider x range:", x0, x1)
pinks = [v1.getpixel((x, best_y)) for x in run[::7]]
pinks.sort()
pink = pinks[len(pinks) // 2]
print("divider pink (median):", pink)

# --- patch v4 ---------------------------------------------------------------
img = Image.open(V4).convert("RGB")
draw = ImageDraw.Draw(img)

# Erase the wrong divider (y ~1257, band 1245..1270, x 170..1430).
for y in range(1245, 1271):
    for x in range(170, 1431):
        img.putpixel((x, y), TEAL if 234 <= x <= 1364 else CREAM)

# Redraw the real divider, inside the square, dots at the ends.
draw.line([(x0 + 40, best_y), (x1 - 40, best_y)], fill=pink, width=6)
for dx in (x0, x1):
    draw.ellipse([dx - 10, best_y - 10, dx + 10, best_y + 10], fill=pink)

img.save(OUT)
print("saved:", OUT)
