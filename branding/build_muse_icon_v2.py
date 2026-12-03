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

# --- "KING" subheading (Fauna Pro) + garis di kiri-kanan ---------------------
# (user 4 Des 01:57 WIB: "kingnya kasih garis gpp deh gak usah spacing
# cuma kasih garis tambahan biar lebih bagus kasih seperti ini ' –—KING—– '").
# Spacing lebar antar huruf DIBUANG — "KING" dirender normal (rapat),
# digapit garis horizontal di kiri dan kanan supaya total lebar tetap
# hampir sama dengan "Muse" (1150px).
KING_SIZE = 120
KING_TARGET_W = 1150  # lebar total (teks + garis) sama seperti "Muse"
KING_LINE_GAP = 40    # jarak garis ke huruf
KING_LINE_H = 10      # tebal garis
king_font = ImageFont.truetype(KING_FONT, KING_SIZE)
king_text = Image.new("RGBA", (KING_TARGET_W, KING_SIZE * 2), (0, 0, 0, 0))
kd = ImageDraw.Draw(king_text)
kd.text((0, 0), "KING", font=king_font, fill=WHITE + (255,), anchor="lt")
king_text = king_text.crop(king_text.split()[3].getbbox())
king_w, king_h = king_text.size
# komposisi: [garis] KING [garis], total 1150px, garis di tengah tinggi huruf
king_img = Image.new("RGBA", (KING_TARGET_W, king_h), (0, 0, 0, 0))
kd2 = ImageDraw.Draw(king_img)
line_len = (KING_TARGET_W - king_w) // 2 - KING_LINE_GAP
line_y0 = king_h // 2 - KING_LINE_H // 2
line_y1 = line_y0 + KING_LINE_H
kd2.rounded_rectangle([0, line_y0, line_len, line_y1],
                      radius=KING_LINE_H // 2, fill=WHITE + (255,))
kd2.rounded_rectangle([KING_TARGET_W - line_len, line_y0,
                       KING_TARGET_W, line_y1],
                      radius=KING_LINE_H // 2, fill=WHITE + (255,))
king_img.alpha_composite(king_text, ((KING_TARGET_W - king_w) // 2, 0))
king_w, king_h = king_img.size
print("text size:", text_w, text_h, "| KING size:", king_w, king_h,
      "| KING line:", line_len)

# --- canvas -----------------------------------------------------------------
img = Image.new("RGBA", (W, H), BLUE + (255,))

# --- layout: Muse digeser ke kiri supaya tengah "us" di tengah kanvas ------
# (user 4 Des 01:55 WIB). Diukur dari render teks (1818px lebar):
# huruf "u" ~840-1020, "s" ~1080-1440 -> tengah "us" di x=1140.
# Teks diskala ke 1150px -> tengah "us" = 1140*1150/1818 = ~721 dari tepi
# kiri teks. Supaya titik itu di tengah kanvas (x=800), teks mulai di x=79.
US_CENTER_RENDER = 1140
TEXT_RENDER_W = 1818
us_center_scaled = US_CENTER_RENDER * text_w / TEXT_RENDER_W
MUSE_X_NUDGE = +100  # koreksi user 4 Des 01:56 + 01:58 WIB: "terlalu ke kiri,
# ke kanan dikit" lalu "ke kanan dikit lagi" (+50 +50)
text_x = round(W // 2 - us_center_scaled) + MUSE_X_NUDGE
gap_y = 80
block_h = text_h + gap_y + king_h
y0 = (H - block_h) // 2
text_y = y0
king_y = y0 + text_h + gap_y
print("Muse at x", text_x, "y", text_y, "| KING at y", king_y)

img.alpha_composite(text, (text_x, text_y))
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
