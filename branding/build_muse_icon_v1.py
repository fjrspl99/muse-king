#!/usr/bin/env python3
"""MuseKing icon v1 — crown + "muse" wordmark (user spec 4 Des 01:13 WIB).

- White background.
- Text "muse" in Graen Metal, vertical gradient: deep royal blue at the top
  fading to pale near-white at the bottom, with a thin deep-blue outline so
  the pale edge stays readable on white.
- Crown: gold cutout from the v1 King Jarbi artwork (same extraction as
  build_logo_v4.py). Gold + royal blue is the matching royal pair, and it
  keeps the crown the user already approved.

Outputs:
- branding/muse-icon-v1.png — 1600x1600 artwork (white canvas).
- res/mipmap-xxxhdpi/ic_launcher_foreground.png — 432x432 transparent,
  tile scaled to the 66dp (264px) safe zone, centered.
- res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png — legacy
  icons (48/72/96/144/192): tile at 61% of canvas on solid white.
  NOTE: res/drawable/ic_launcher_background.xml must be #FFFFFF for this
  icon (changed separately) — the old teal background does not match.
"""
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

BASE = "/home/hatch/workspace/muse-multi-account"
BRANDING = BASE + "/branding"
SRC = BRANDING + "/media-generation-king-jarbi-logo-0-32008983-c419-4ba4-86d1-3a7688395a84.png"
FONT_PATH = BRANDING + "/fonts/GraenMetal-Regular.otf"
OUT = BRANDING + "/muse-icon-v1.png"

W = H = 1600
WHITE = (255, 255, 255)
TEAL = (1, 89, 89)

# Gradient stops: deep royal blue -> blue -> pale blue -> near-white.
STOPS = [(0.00, (29, 78, 216)),   # #1D4ED8
         (0.45, (59, 130, 246)),  # #3B82F6
         (0.75, (147, 197, 253)), # #93C5FD
         (1.00, (232, 241, 254))] # #E8F1FE
OUTLINE = (30, 64, 175)           # #1E40AF


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gradient(w, h):
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        t = y / max(1, h - 1)
        for i in range(len(STOPS) - 1):
            t0, c0 = STOPS[i]
            t1, c1 = STOPS[i + 1]
            if t0 <= t <= t1:
                c = lerp(c0, c1, (t - t0) / (t1 - t0))
                break
        else:
            c = STOPS[-1][1]
        for x in range(w):
            px[x, y] = c
    return img


def is_teal(px):
    return abs(px[0] - TEAL[0]) + abs(px[1] - TEAL[1]) + abs(px[2] - TEAL[2]) < 12


v1 = Image.open(SRC).convert("RGB")

# --- canvas -----------------------------------------------------------------
img = Image.new("RGB", (W, H), WHITE)

# --- crown cutout from v1 (same bounds as build_logo_v4.py) -----------------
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
# Scale crown to ~640px wide, keep aspect.
crown_w = 640
crown_h = round(ch * crown_w / cw)
crown = crop.resize((crown_w, crown_h), Image.LANCZOS)
crown_mask = mask.resize((crown_w, crown_h), Image.LANCZOS)

# --- "muse" text: measure to fit -------------------------------------------
probe = ImageDraw.Draw(img)
max_w = 1180
size = 480
while size > 20:
    f = ImageFont.truetype(FONT_PATH, size)
    b = probe.textbbox((0, 0), "muse", font=f)
    if b[2] - b[0] <= max_w:
        break
    size -= 5
font = ImageFont.truetype(FONT_PATH, size)
bbox = probe.textbbox((0, 0), "muse", font=font)
tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
print("font size:", size, "text size:", tw, th)

# --- layout: crown + gap + text, block centered vertically ------------------
gap = 70
block_h = crown_h + gap + th
y0 = (H - block_h) // 2
crown_y = y0
text_y = y0 + crown_h + gap
print("crown at y", crown_y, "h", crown_h, "| text at y", text_y, "h", th)

img.paste(crown, ((W - crown_w) // 2, crown_y), crown_mask)

# --- gradient text with outline ---------------------------------------------
# text mask (fill area) and stroke mask (fill + outline area)
text_mask = Image.new("L", (W, H), 0)
dm = ImageDraw.Draw(text_mask)
dm.text((W // 2, text_y + th // 2), "muse", font=font, fill=255, anchor="mm")
sw = max(2, size // 70)
stroke_mask = Image.new("L", (W, H), 0)
ds = ImageDraw.Draw(stroke_mask)
ds.text((W // 2, text_y + th // 2), "muse", font=font, fill=255, anchor="mm",
        stroke_width=sw, stroke_fill=255)
ring = ImageChops.subtract(stroke_mask, text_mask)
# gradient over the text bbox, outline in solid deep blue underneath
grad = gradient(tw + 2 * sw, th + 2 * sw)
grad_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
grad_layer.paste(grad, (W // 2 - tw // 2 - sw, text_y - sw))
outline_layer = Image.new("RGBA", (W, H), OUTLINE + (255,))
img = Image.composite(outline_layer, img, ring)
img = Image.composite(grad_layer.convert("RGB"), img, text_mask)

img.save(OUT)
print("saved:", OUT)

# --- launcher assets ---------------------------------------------------------
tile = img.convert("RGBA")
tw2, th2 = tile.size
mask2 = Image.new("L", (tw2, th2), 0)
md = ImageDraw.Draw(mask2)
md.rounded_rectangle([2, 2, tw2 - 2, th2 - 2], radius=318, fill=255)
mask2 = mask2.filter(ImageFilter.GaussianBlur(0.6))
tile.putalpha(mask2)

fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
scale = 264 / tw2
nw, nh = 264, round(th2 * scale)
fg_tile = tile.resize((nw, nh), Image.LANCZOS)
fg.alpha_composite(fg_tile, ((432 - nw) // 2, (432 - nh) // 2))
fg_path = BASE + "/app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png"
fg.save(fg_path)
print("saved adaptive foreground:", fg_path)

for density, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                      ("xxhdpi", 144), ("xxxhdpi", 192)]:
    canvas = Image.new("RGBA", (size, size), WHITE + (255,))
    w = round(size * 0.61)
    h = round(th2 * w / tw2)
    small = tile.resize((w, h), Image.LANCZOS)
    canvas.alpha_composite(small, ((size - w) // 2, (size - h) // 2))
    path = f"{BASE}/app/src/main/res/mipmap-{density}/ic_launcher.png"
    canvas.convert("RGB").save(path)
    print(f"saved legacy {density}:", path)
print("done")
