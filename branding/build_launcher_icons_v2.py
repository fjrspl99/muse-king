#!/usr/bin/env python3
"""Rebuild Muse Multi launcher icons from the approved v6 wordmark logo.

Source: branding/king-jarbi-logo-v6.png (1600x1600). The teal tile was
measured (re-measured here, not guessed): bounding box left 234, top 255,
right 1364, bottom 1360, corner radius 320.

Outputs:
- res/mipmap-xxxhdpi/ic_launcher_foreground.png — 432x432 transparent,
  masked tile scaled to fit the 66dp (264px) safe zone, centered.
  (Adaptive background res/drawable/ic_launcher_background.xml stays #01373C.)
- res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png — legacy
  icons (48/72/96/144/192): masked tile at 61% of canvas, centered,
  on solid #01373C.

The alpha mask is inset 2px so the source's cream anti-aliased fringe does
not show as a light halo on the dark teal background.
"""
from PIL import Image, ImageDraw, ImageFilter

BASE = "/home/hatch/workspace/muse-multi-account"
SRC = BASE + "/branding/king-jarbi-logo-v6.png"
BG_TEAL = (1, 55, 60)  # #01373C, matches ic_launcher_background.xml

LEFT, TOP, RIGHT, BOTTOM, RADIUS = 234, 255, 1364, 1360, 320

v6 = Image.open(SRC).convert("RGBA")
tile = v6.crop((LEFT, TOP, RIGHT, BOTTOM))  # 1130x1105
tw, th = tile.size
print("tile size:", tile.size)

# Rounded-corner alpha mask matching the tile's own radius, inset 2px.
mask = Image.new("L", (tw, th), 0)
md = ImageDraw.Draw(mask)
md.rounded_rectangle([2, 2, tw - 2, th - 2], radius=RADIUS - 2, fill=255)
mask = mask.filter(ImageFilter.GaussianBlur(0.6))
tile.putalpha(mask)

# --- adaptive foreground: 432x432, tile fit inside 264px safe zone --------
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
scale = 264 / tw
nw, nh = 264, round(th * scale)
fg_tile = tile.resize((nw, nh), Image.LANCZOS)
fg.alpha_composite(fg_tile, ((432 - nw) // 2, (432 - nh) // 2))
fg_path = BASE + "/app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png"
fg.save(fg_path)
print("saved adaptive foreground:", fg_path, fg.size)

# --- legacy icons: tile at 61% of canvas on solid #01373C ------------------
for density, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                      ("xxhdpi", 144), ("xxxhdpi", 192)]:
    canvas = Image.new("RGBA", (size, size), BG_TEAL + (255,))
    w = round(size * 0.61)
    h = round(th * w / tw)
    small = tile.resize((w, h), Image.LANCZOS)
    canvas.alpha_composite(small, ((size - w) // 2, (size - h) // 2))
    path = f"{BASE}/app/src/main/res/mipmap-{density}/ic_launcher.png"
    canvas.convert("RGB").save(path)
    print(f"saved legacy {density}:", path, canvas.size)
print("done")
