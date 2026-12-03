#!/usr/bin/env python3
"""MuseKing icon v2 — "MUSE" (Courbe Sans) + subheading "KING" (Fauna Pro).

Desain FINAL per user 4 Des 01:41 WIB: TANPA mahkota (mahkota dibuang —
"jelek jangan mahkota"). Di bawah "Muse" ditambahkan kata "KING" dengan
font Fauna Pro Demo (1001fonts, free for commercial use; file di
branding/fonts/FaunaProDemo-Regular.otf). "KING" lebih kecil seperti
subheading, digapit garis horizontal (user 4 Des 01:57 WIB).

- Background: royal blue #1D4ED8.
- Text "Muse": dirender lokal dari font Courbe Sans (Loukas Nicolaou,
  free for commercial use; file branding/fonts/CourbeSans.ttf).
  Font ini UPPERCASE-ONLY (76 huruf kapital + angka + tanda baca) —
  "Muse" dirender jadi "MUSE". Diganti per user 4 Des 02:34 WIB
  ("ganti muse pake font ini", fontesk.com/courbe-sans-font).
  Sebelumnya Rahull (4 Des 02:27 WIB), sebelumnya lagi Ayaha 2 via
  FontSpace render API.
- "MUSE" ditaruh DI TENGAH (user 4 Des 02:34 WIB: "taro dicenter
  musenya") — bukan lagi patokan tengah "us" seperti versi script.
- Text "KING": dirender lokal dari OTF Fauna Pro, digapit garis supaya
  total lebar = 1150px (sama seperti "Muse").

Outputs:
- branding/muse-icon-v2.png — 1600x1600 artwork (blue canvas).
- res/mipmap-xxxhdpi/ic_launcher_foreground.png — 432x432 transparent,
  tile scaled to the 66dp (264px) safe zone, centered.
- res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png — legacy
  icons (48/72/96/144/192): tile at 61% of canvas on solid #1D4ED8.
  NOTE: res/drawable/ic_launcher_background.xml must be #1D4ED8 for this
  icon (changed separately).
"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont

BASE = "/home/hatch/workspace/muse-multi-account"
BRANDING = BASE + "/branding"
MUSE_FONT = BRANDING + "/fonts/CourbeSans.ttf"
KING_FONT = BRANDING + "/fonts/FaunaProDemo-Regular.otf"
OUT = BRANDING + "/muse-icon-v2.png"

W = H = 1600
BLUE = (29, 78, 216)   # #1D4ED8
WHITE = (255, 255, 255)

# --- "MUSE" text render (Courbe Sans, white on transparent) -----------------
# Render lokal dari file font. Font ini uppercase-only, jadi "Muse"
# dirender sebagai "MUSE" (huruf kecil dipetakan ke kapital).
MUSE_RENDER_SIZE = 700
MUSE_TEXT = "MUSE"
_muse_font = ImageFont.truetype(MUSE_FONT, MUSE_RENDER_SIZE)
_muse_img = Image.new("RGBA", (3600, 1000), (0, 0, 0, 0))
ImageDraw.Draw(_muse_img).text((0, 0), MUSE_TEXT, font=_muse_font,
                               fill=WHITE + (255,), anchor="lt")
_muse_img = _muse_img.crop(_muse_img.split()[3].getbbox())
text = _muse_img
tw, th = text.size
text_w = 1150
text_h = round(th * text_w / tw)
text = text.resize((text_w, text_h), Image.LANCZOS)
print("Muse render size:", tw, th, "->", text_w, text_h)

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

# --- layout: "MUSE" di tengah kanvas (user 4 Des 02:34 WIB) ----------------
# Bukan lagi patokan tengah "us" (itu untuk font script) — font display
# ini ditaruh center biasa.
text_x = (W - text_w) // 2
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
