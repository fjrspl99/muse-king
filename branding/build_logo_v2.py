#!/usr/bin/env python3
"""Rebuild the King Jarbi logo using the real Graen Metal font.

Format (user-specified):
    [Crown]
       KING
      JARBI

Takes the v1 generated logo, keeps its crown + teal square + cream canvas,
paints over the old serif wordmark with the sampled teal, and draws the new
two-line wordmark in GraenMetal-Regular.otf (gold, centered).
"""
from PIL import Image, ImageDraw, ImageFont

BASE = "/home/hatch/workspace/muse-multi-account/branding"
SRC = BASE + "/media-generation-king-jarbi-logo-0-32008983-c419-4ba4-86d1-3a7688395a84.png"
FONT_PATH = BASE + "/fonts/GraenMetal-Regular.otf"
OUT = BASE + "/king-jarbi-logo-v2.png"

img = Image.open(SRC).convert("RGB")
W, H = img.size
print("size:", W, H)

# Sample the exact teal of the square (inside square, away from art) and
# the gold of the crown band.
teal = img.getpixel((int(W * 0.15), int(H * 0.22)))
gold = img.getpixel((W // 2, int(H * 0.315)))
print("teal:", teal, "gold:", gold)

draw = ImageDraw.Draw(img)

# Paint over the old serif wordmark (crown ends ~0.36H, divider ~0.73H).
top = int(H * 0.365)
bottom = int(H * 0.72)
draw.rectangle([int(W * 0.10), top, int(W * 0.90), bottom], fill=teal)

# Fit one font size so the wider line (JARBI) fits within the square.
max_w = int(W * 0.72)
size = 260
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
gap = int(size * 0.12)
block_h = h_king + gap + h_jarbi
y0 = top + (bottom - top - block_h) // 2
print("line heights:", h_king, h_jarbi, "block:", block_h, "y0:", y0)

stroke = (122, 88, 16)  # darker gold outline for definition on teal
sw = max(2, size // 60)
draw.text((W // 2, y0 + h_king // 2), "KING", font=font, fill=gold,
          anchor="mm", stroke_width=sw, stroke_fill=stroke)
draw.text((W // 2, y0 + h_king + gap + h_jarbi // 2), "JARBI", font=font,
          fill=gold, anchor="mm", stroke_width=sw, stroke_fill=stroke)

img.save(OUT)
print("saved:", OUT)
