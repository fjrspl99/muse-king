#!/usr/bin/env python3
"""Rebuild the King Jarbi logo v4 from scratch (clean rebuild).

Why v4: v2/v3 tried to paint over the old serif wordmark in place, but the
v1 teal has a subtle texture, so any painted patch shows as a band, and the
old "Jarbi" descenders reach below the paint region. v4 rebuilds the whole
square on flat colors instead:
- cream canvas, flat teal rounded square (measured bounds from v1);
- the crown is extracted as a CUTOUT (non-teal pixels only), so no background
  seam is possible;
- KING / JARBI drawn fresh in the real Graen Metal font, gold;
- the pink divider line is redrawn from the sampled pink.

Format (user-specified):
    [Crown]
       KING
      JARBI
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter

BASE = "/home/hatch/workspace/muse-multi-account/branding"
SRC = BASE + "/media-generation-king-jarbi-logo-0-32008983-c419-4ba4-86d1-3a7688395a84.png"
FONT_PATH = BASE + "/fonts/GraenMetal-Regular.otf"
OUT = BASE + "/king-jarbi-logo-v4.png"

v1 = Image.open(SRC).convert("RGB")
W, H = v1.size
TEAL = (1, 89, 89)
CREAM = (253, 244, 228)
GOLD = (254, 213, 147)


def is_teal(px):
    return abs(px[0] - TEAL[0]) + abs(px[1] - TEAL[1]) + abs(px[2] - TEAL[2]) < 12


# --- measure the v1 square bounds -----------------------------------------
row = 300  # above the crown, pure teal across the square
xs = [x for x in range(W) if is_teal(v1.getpixel((x, row)))]
left, right = xs[0], xs[-1]
col = 300  # left of crown/text, pure teal down the square
ys = [y for y in range(H) if is_teal(v1.getpixel((col, y)))]
top, bottom = ys[0], ys[-1]
print("square bounds: left", left, "right", right, "top", top, "bottom", bottom)

# --- pink divider: find it on the center column ---------------------------
pink = None
for y in range(1100, 1400):
    r, g, b = v1.getpixel((W // 2, y))
    if r > 200 and 120 < g < 210 and b > 140:
        pink = (r, g, b)
        div_y = y
        break
print("divider pink:", pink, "at y:", div_y)
# divider extent: scan that row for pink pixels
pxs = [x for x in range(W)
       if abs(v1.getpixel((x, div_y))[0] - pink[0]) < 40
       and abs(v1.getpixel((x, div_y))[2] - pink[2]) < 40
       and v1.getpixel((x, div_y))[0] > 180]
print("divider x range:", min(pxs), max(pxs))

# --- fresh canvas ----------------------------------------------------------
img = Image.new("RGB", (W, H), CREAM)
draw = ImageDraw.Draw(img)
radius = 320
draw.rounded_rectangle([left, top, right, bottom], radius=radius, fill=TEAL)

# --- crown cutout from v1 --------------------------------------------------
cx0, cy0, cx1, cy1 = 520, 290, 1080, 650
crop = v1.crop((cx0, cy0, cx1, cy1))
cw, ch = crop.size
mask = Image.new("L", (cw, ch), 0)
cpix = crop.load()
mpix = mask.load()
for yy in range(ch):
    for xx in range(cw):
        r, g, b = cpix[xx, yy]
        d = abs(r - TEAL[0]) + abs(g - TEAL[1]) + abs(b - TEAL[2])
        mpix[xx, yy] = 255 if d > 30 else 0
mask = mask.filter(ImageFilter.GaussianBlur(1.5))
img.paste(crop, (cx0, cy0), mask)
print("crown pasted at", (cx0, cy0))

# --- wordmark --------------------------------------------------------------
draw = ImageDraw.Draw(img)
max_w = int(W * 0.75)
size = 320
while size > 20:
    f = ImageFont.truetype(FONT_PATH, size)
    b1 = draw.textbbox((0, 0), "KING", font=f)
    b2 = draw.textbbox((0, 0), "JARBI", font=f)
    if max(b1[2] - b1[0], b2[2] - b2[0]) <= max_w:
        break
    size -= 5
print("font size:", size)
font = ImageFont.truetype(FONT_PATH, size)
b_king = draw.textbbox((0, 0), "KING", font=font)
b_jarbi = draw.textbbox((0, 0), "JARBI", font=font)
h_king = b_king[3] - b_king[1]
h_jarbi = b_jarbi[3] - b_jarbi[1]
gap = int(size * 0.10)
block_h = h_king + gap + h_jarbi
y0 = cy1 + 30 + (div_y - 40 - (cy1 + 30) - block_h) // 2
print("line heights:", h_king, h_jarbi, "block:", block_h, "y0:", y0)
stroke = tuple(int(c * 0.5) for c in GOLD)
sw = max(2, size // 55)
draw.text((W // 2, y0 + h_king // 2), "KING", font=font, fill=GOLD,
          anchor="mm", stroke_width=sw, stroke_fill=stroke)
draw.text((W // 2, y0 + h_king + gap + h_jarbi // 2), "JARBI", font=font,
          fill=GOLD, anchor="mm", stroke_width=sw, stroke_fill=stroke)

# --- pink divider, redrawn ---------------------------------------------------
draw.line([(min(pxs) + 30, div_y), (max(pxs) - 30, div_y)], fill=pink, width=6)
for dx in (min(pxs), max(pxs)):
    draw.ellipse([dx - 10, div_y - 10, dx + 10, div_y + 10], fill=pink)

img.save(OUT)
print("saved:", OUT)
