#!/usr/bin/env python3
"""Rebuild the King Jarbi logo v3 using the real Graen Metal font.

Fixes vs v2:
- gold is sampled from the ORIGINAL serif wordmark in v1 (v2 sampled a pink
  gem by mistake, so the text came out rose/copper instead of gold);
- the old wordmark is painted over with a FEATHERED rectangle (the v1 teal
  has a subtle texture, a hard-edged rect showed a seam);
- the paint region extends low enough to cover the old "Jarbi" descenders
  but stops just above the pink divider line.

Format (user-specified):
    [Crown]
       KING
      JARBI
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter

BASE = "/home/hatch/workspace/muse-multi-account/branding"
SRC = BASE + "/media-generation-king-jarbi-logo-0-32008983-c419-4ba4-86d1-3a7688395a84.png"
FONT_PATH = BASE + "/fonts/GraenMetal-Regular.otf"
OUT = BASE + "/king-jarbi-logo-v3.png"

img = Image.open(SRC).convert("RGB")
W, H = img.size
print("size:", W, H)

# --- sample the gold of the old serif wordmark in v1 -----------------------
# Scan the old "King" line region; keep bright pixels that are far from teal.
teal_ref = img.getpixel((int(W * 0.15), int(H * 0.22)))
gold_px = []
for y in range(int(H * 0.40), int(H * 0.55), 3):
    for x in range(int(W * 0.28), int(W * 0.72), 3):
        r, g, b = img.getpixel((x, y))
        dist_teal = abs(r - teal_ref[0]) + abs(g - teal_ref[1]) + abs(b - teal_ref[2])
        if dist_teal > 90 and r > 170 and g > 130:
            gold_px.append((r, g, b))
gold_px.sort()
gold = gold_px[len(gold_px) // 2]
print("teal ref:", teal_ref, "gold (median of wordmark pixels):", gold,
      "samples:", len(gold_px))

# Teal for the cover paint: sample inside the text region, away from letters.
teal = img.getpixel((int(W * 0.12), int(H * 0.55)))
print("cover teal:", teal)

# --- feathered cover rectangle over the old wordmark -----------------------
top, bottom = int(H * 0.365), int(H * 0.738)
left, right = int(W * 0.10), int(W * 0.90)
layer = Image.new("RGB", (W, H), (0, 0, 0))
ld = ImageDraw.Draw(layer)
ld.rectangle([left, top, right, bottom], fill=teal)
mask = Image.new("L", (W, H), 0)
md = ImageDraw.Draw(mask)
md.rectangle([left, top, right, bottom], fill=255)
mask = mask.filter(ImageFilter.GaussianBlur(14))
img.paste(layer, (0, 0), mask)

draw = ImageDraw.Draw(img)

# --- new two-line wordmark in Graen Metal, gold ---------------------------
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
y0 = top + (bottom - top - block_h) // 2
print("line heights:", h_king, h_jarbi, "block:", block_h, "y0:", y0)

stroke = tuple(int(c * 0.5) for c in gold)  # darker gold outline
sw = max(2, size // 55)
draw.text((W // 2, y0 + h_king // 2), "KING", font=font, fill=gold,
          anchor="mm", stroke_width=sw, stroke_fill=stroke)
draw.text((W // 2, y0 + h_king + gap + h_jarbi // 2), "JARBI", font=font,
          fill=gold, anchor="mm", stroke_width=sw, stroke_fill=stroke)

img.save(OUT)
print("saved:", OUT)
