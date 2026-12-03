#!/usr/bin/env python3
"""MuseKing icon v2 — "Muse" (Ayaha 2) + subheading "KING" (Fauna Pro) on blue.

Desain FINAL per user 4 Des 01:41 WIB: TANPA mahkota (mahkota dibuang —
"jelek jangan mahkota"). Di bawah "Muse" ditambahkan kata "KING" dengan
font Fauna Pro Demo (1001fonts, free for commercial use; file di
branding/fonts/FaunaProDemo-Regular.otf). "KING" lebih kecil seperti
subheading, tapi hurufnya diberi jarak lebar (K—I—N—G) supaya lebar
totalnya hampir sama dengan "Muse" (1150px).

- Background: royal blue #1D4ED8.
- Text "Muse": render Ayaha 2 (Pedro Teixeira Foundry, personal-use demo)
  via FontSpace render API (rf5) — file font tidak bisa di-download
  langsung, jadi layer teks adalah render API: branding/ayaha-muse-text.png
  (copy dari /tmp/muse-ayaha5.png).
- Text "KING": dirender lokal dari OTF Fauna Pro, huruf digambar satu-satu
  dengan gap rata supaya total lebar = 1150px.

Outputs:
- branding/muse-icon-v2.png — 1600x1600 artwork (blue canvas).
- res/mipmap-xxxhdpi/ic_launcher_foreground.png — 432x432 transparent,
  tile scaled to the 66dp (264px) safe zone, centered.
- res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png — legacy
  icons (48/72/96/144/192): tile at 61% of canvas on solid #1D4ED8.
  NOTE: res/drawable/ic_launcher_background.xml must be #1D4ED8 for this
  icon (changed separately).
"""
import os
import shutil

from PIL import Image, ImageDraw, ImageFilter, ImageFont

BASE = "/home/hatch/workspace/muse-multi-account"
BRANDING = BASE + "/branding"
TEXT_SRC = "/tmp/muse-ayaha5.png"   # "Muse" — M kapital (user 4 Des 01:23 WIB)
TEXT_KEEP = BRANDING + "/ayaha-muse-text.png"
KING_FONT = BRANDING + "/fonts/FaunaProDemo-Regular.otf"
OUT = BRANDING + "/muse-icon-v2.png"

W = H = 1600
BLUE = (29, 78, 216)   # #1D4ED8
WHITE = (255, 255, 255)

# --- "Muse" text render (white on transparent) ------------------------------
if os.path.exists(TEXT_SRC):
    shutil.copy(TEXT_SRC, TEXT_KEEP)
    print("kept text render:", TEXT_KEEP)
else:
    print("using kept text render:", TEXT_KEEP, "(tmp gone)")
text = Image.open(TEXT_KEEP).convert("RGBA")
tw, th = text.size
text_w = 1150
text_h = round(th * text_w / tw)
text = text.resize((text_w, text_h), Image.LANCZOS)

# --- "KING" subheading (Fauna Pro, huruf berjarak lebar) --------------------
KING_SIZE = 160  # lebih kecil lagi (user 4 Des 01:49 WIB: Muse h1, KING h5)
KING_TARGET_W = 1150  # lebar total sama seperti "Muse"
king_font = ImageFont.truetype(KING_FONT, KING_SIZE)
letters = "KING"
widths = [king_font.getlength(c) for c in letters]
gap = (KING_TARGET_W - sum(widths)) / (len(letters) - 1)
king_img = Image.new("RGBA", (KING_TARGET_W, KING_SIZE * 2), (0, 0, 0, 0))
kd = ImageDraw.Draw(king_img)
x = 0.0
for ch, wch in zip(letters, widths):
    kd.text((x, 0), ch, font=king_font, fill=WHITE + (255,), anchor="lt")
    x += wch + gap
# trim ke isi (buang ruang atas/bawah)
king_img = king_img.crop(king_img.split()[3].getbbox())
king_w, king_h = king_img.size
print("text size:", text_w, text_h, "| KING size:", king_w, king_h,
      "| KING gap:", round(gap))

# --- canvas -----------------------------------------------------------------
img = Image.new("RGBA", (W, H), BLUE + (255,))

# --- layout: Muse + gap + KING, block centered vertically --------------------
gap_y = 80
block_h = text_h + gap_y + king_h
y0 = (H - block_h) // 2
text_y = y0
king_y = y0 + text_h + gap_y
print("Muse at y", text_y, "| KING at y", king_y)

img.alpha_composite(text, ((W - text_w) // 2, text_y))
img.alpha_composite(king_img, ((W - king_w) // 2, king_y))

img = img.convert("RGB")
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
    canvas = Image.new("RGBA", (size, size), BLUE + (255,))
    w = round(size * 0.61)
    h = round(th2 * w / tw2)
    small = tile.resize((w, h), Image.LANCZOS)
    canvas.alpha_composite(small, ((size - w) // 2, (size - h) // 2))
    path = f"{BASE}/app/src/main/res/mipmap-{density}/ic_launcher.png"
    canvas.convert("RGB").save(path)
    print(f"saved legacy {density}:", path)
print("done")
