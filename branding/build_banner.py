#!/usr/bin/env python3
"""Build MuseKing promo visuals from the user's real dashboard screenshot:
1. museking-phone-mockup.png — screenshot inside an Android phone frame
   (1200x1500, brand gradient background).
2. museking-github-banner.png — GitHub banner 1280x640: real Ayaha "Muse"
   wordmark + icon tile + tagline + phone mockup.

Deterministic PIL compositing (same approach as the launcher-icon work):
the screenshot, logo and text stay pixel-perfect — no AI re-render.
"""
import math
from PIL import Image, ImageDraw, ImageFilter, ImageFont

BRAND = "/home/hatch/workspace/muse-multi-account/branding"
SHOT = "/home/hatch/workspace/user/files/1000249117_0_noe5.jpg"
ICON = f"{BRAND}/muse-icon-v2.png"
MUSE_TEXT = f"{BRAND}/ayaha-muse-text.png"
DEJAVU = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
DEJAVU_B = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

ROYAL = (29, 78, 216)      # #1D4ED8
SOFT = (58, 124, 165)      # #3A7CA5
CREAM = (247, 243, 232)    # #F7F3E8 (app background — fills the screen gap)
DARK = (13, 17, 19)        # phone body
WHITE = (255, 255, 255)


def diagonal_gradient(w, h, c1, c2):
    """Smooth diagonal gradient via a small computed image, upscaled."""
    gw, gh = 320, 200
    small = Image.new("RGB", (gw, gh))
    px = small.load()
    for y in range(gh):
        for x in range(gw):
            t = (x / (gw - 1) + y / (gh - 1)) / 2
            px[x, y] = tuple(round(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
    return small.resize((w, h), Image.BICUBIC)


def circles_layer(w, h, circles):
    """Translucent white circles on a transparent layer (x, y, r, alpha)."""
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for x, y, r, a in circles:
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, a))
    return layer.filter(ImageFilter.GaussianBlur(2))


def rounded_mask(w, h, radius):
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, w - 1, h - 1], radius=radius, fill=255)
    return m


def _trim_bottom_cream(img, margin=24, step=20, tol=15):
    """Cut the empty cream strip below the bottom nav bar: scan up from the
    bottom for the last row that is not (near-)cream, keep a small margin."""
    w, h = img.size
    last = h - 1
    for y in range(h - 1, -1, -1):
        for x in range(0, w, step):
            r, g, b = img.getpixel((x, y))
            if (abs(r - CREAM[0]) > tol or abs(g - CREAM[1]) > tol
                    or abs(b - CREAM[2]) > tol):
                last = y
                break
        else:
            continue
        break
    return img.crop((0, 0, w, min(h, last + 1 + margin)))


def _draw_nav_buttons(d, w, y0, h, s):
    """Android 3-button system nav: back (left), home (center),
    recents/task (right) — like a real phone."""
    cy = y0 + h // 2
    col = (232, 232, 232)
    lw = max(1, round(3 * s))
    r = round(13 * s)
    # back — filled triangle pointing left
    bx = w // 6
    d.polygon([(bx - r, cy), (bx + r, cy - r), (bx + r, cy + r)], fill=col)
    # home — circle outline
    hx = w // 2
    d.ellipse([hx - r, cy - r, hx + r, cy + r], outline=col, width=lw)
    # recents — rounded square outline
    rx = 5 * w // 6
    d.rounded_rectangle([rx - r, cy - r, rx + r, cy + r],
                        radius=max(1, round(4 * s)), outline=col, width=lw)


def build_phone(phone_w=600, tilt_deg=0.0):
    """Phone layer (RGBA, transparent bg): dark body, screenshot screen,
    punch-hole camera, side buttons. Returns the layer incl. drop shadow.
    ALL dimensions scale from the 600px-wide reference, so the phone keeps
    the exact same proportions at any size (bezel thickness, corner radius,
    camera size). A fixed bezel/radius at small sizes looked too thick and
    too rounded — that was the bug."""
    s = phone_w / 600.0
    bezel = max(2, round(18 * s))
    body_r = max(4, round(72 * s))
    screen_r = max(4, round(56 * s))
    outline_w = max(1, round(2 * s))
    screen_w = phone_w - 2 * bezel

    shot = Image.open(SHOT).convert("RGB")
    # Trim the empty cream below the bottom nav, then size the screen to
    # the trimmed screenshot + the Android system nav bar — so the phone
    # is tall enough to hold the back/home/recents buttons, like a real
    # phone, instead of ending in empty cream.
    shot = _trim_bottom_cream(shot)
    shot = shot.resize((screen_w, round(screen_w * shot.height / shot.width)),
                       Image.LANCZOS)
    nav_h = max(16, round(screen_w * 48 / 360))
    screen = Image.new("RGB", (screen_w, shot.height + nav_h), CREAM)
    screen.paste(shot, (0, 0))
    dnav = ImageDraw.Draw(screen)
    dnav.rectangle([0, shot.height, screen_w, shot.height + nav_h],
                   fill=(17, 24, 26))
    _draw_nav_buttons(dnav, screen_w, shot.height, nav_h, s)
    screen_w, screen_h = screen.size
    phone_h = screen_h + 2 * bezel

    phone = Image.new("RGBA", (phone_w, phone_h), (0, 0, 0, 0))
    d = ImageDraw.Draw(phone)
    # body
    d.rounded_rectangle([0, 0, phone_w - 1, phone_h - 1], radius=body_r,
                        fill=DARK + (255,))
    d.rounded_rectangle([1, 1, phone_w - 2, phone_h - 2], radius=body_r - 1,
                        outline=(58, 72, 78, 255), width=outline_w)
    # side buttons (right edge)
    for y0 in (int(phone_h * 0.30), int(phone_h * 0.42)):
        d.rounded_rectangle([phone_w - round(3 * s), y0,
                             phone_w + round(2 * s), y0 + round(64 * s)],
                            radius=max(1, round(3 * s)),
                            fill=(26, 33, 36, 255))
    # screen
    screen_rgba = screen.convert("RGBA")
    phone.paste(screen_rgba, (bezel, bezel),
                rounded_mask(screen_w, screen_h, screen_r))
    # punch-hole camera, top-center in the empty cream header area
    cam_r = max(2, round(11 * s))
    ring = max(1, round(3 * s))
    cx, cy = phone_w // 2, bezel + round(26 * s)
    d.ellipse([cx - cam_r - ring, cy - cam_r - ring,
               cx + cam_r + ring, cy + cam_r + ring],
              fill=(30, 36, 39, 255))
    d.ellipse([cx - cam_r, cy - cam_r, cx + cam_r, cy + cam_r],
              fill=(5, 5, 6, 255))
    d.ellipse([cx - round(4 * s), cy - round(5 * s),
               cx + round(1 * s), cy], fill=(70, 90, 105, 255))

    if tilt_deg:
        phone = phone.rotate(tilt_deg, resample=Image.BICUBIC, expand=True)

    # drop shadow
    pad = 60
    blur = max(6, round(22 * s))
    off = round(22 * s)
    canvas = Image.new("RGBA", (phone.width + 2 * pad, phone.height + 2 * pad),
                       (0, 0, 0, 0))
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    silhouette = Image.new("L", phone.size, 0)
    ImageDraw.Draw(silhouette).rounded_rectangle(
        [0, 0, phone.width - 1, phone.height - 1],
        radius=body_r, fill=110)
    shadow.paste((0, 0, 0, 110), (pad, pad + off),
                 silhouette.filter(ImageFilter.GaussianBlur(blur)))
    canvas.alpha_composite(shadow)
    canvas.alpha_composite(phone, (pad, pad))
    return canvas


def wordmark(height=64):
    """Real Ayaha 'Muse' + bold 'King', bottom-aligned. Returns RGBA layer."""
    muse = Image.open(MUSE_TEXT).convert("RGBA")
    bbox = muse.getbbox()
    muse = muse.crop(bbox)
    muse = muse.resize((round(muse.width * height / muse.height), height),
                       Image.LANCZOS)
    font = ImageFont.truetype(DEJAVU_B, int(height * 0.92))
    tmp = ImageDraw.Draw(Image.new("RGBA", (10, 10)))
    kw = tmp.textbbox((0, 0), "King", font=font)[2]
    gap = int(height * 0.12)
    layer = Image.new("RGBA", (muse.width + gap + kw + 4, height + 4), (0, 0, 0, 0))
    layer.alpha_composite(muse, (0, 2))
    d = ImageDraw.Draw(layer)
    d.text((muse.width + gap, 2), "King", font=font, fill=WHITE + (255,))
    return layer


def pills_row(base, x, y, texts, font, fg=(255, 255, 255, 255),
              bg=(255, 255, 255, 40)):
    """Draw translucent pills + solid text on their own layer, then composite.
    (ImageDraw on the RGBA canvas replaces pixels instead of blending, so
    translucent fills must go through a separate layer.)"""
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for text in texts:
        tw = d.textbbox((0, 0), text, font=font)[2]
        th = d.textbbox((0, 0), text, font=font)[3]
        pad_x, pad_y = 16, 9
        d.rounded_rectangle([x, y, x + tw + 2 * pad_x, y + th + 2 * pad_y],
                            radius=(th + 2 * pad_y) // 2, fill=bg)
        d.text((x + pad_x, y + pad_y - 1), text, font=font, fill=fg)
        x += tw + 2 * pad_x + 12
    base.alpha_composite(layer)


def main():
    # ---- 1. standalone phone mockup, 1200x1500 ----
    W, H = 1200, 1500
    mock = diagonal_gradient(W, H, ROYAL, SOFT).convert("RGBA")
    mock.alpha_composite(circles_layer(W, H, [
        (1050, 180, 210, 16), (120, 1250, 260, 12), (1080, 1320, 150, 14),
        (180, 240, 90, 18),
    ]))
    phone = build_phone(phone_w=600)
    mock.alpha_composite(phone, ((W - phone.width) // 2, (H - phone.height) // 2))
    mock.convert("RGB").save(f"{BRAND}/museking-phone-mockup.png")
    print("mockup:", mock.size)

    # ---- 2. GitHub banner, 1280x640 ----
    BW, BH = 1280, 640
    banner = diagonal_gradient(BW, BH, ROYAL, SOFT).convert("RGBA")
    banner.alpha_composite(circles_layer(BW, BH, [
        (1180, 60, 170, 14), (60, 560, 200, 12), (640, 620, 130, 10),
    ]))
    d = ImageDraw.Draw(banner)

    # left: icon tile (rounded) + wordmark
    icon = Image.open(ICON).convert("RGBA").resize((118, 118), Image.LANCZOS)
    icon = Image.composite(icon, Image.new("RGBA", (118, 118), (0, 0, 0, 0)),
                           rounded_mask(118, 118, 28))
    banner.alpha_composite(icon, (64, 64))
    d.rounded_rectangle([64, 64, 182, 182], radius=28,
                        outline=(255, 255, 255, 90), width=2)
    wm = wordmark(height=66)
    banner.alpha_composite(wm, (204, 78))

    tag_font = ImageFont.truetype(DEJAVU, 30)
    d.text((66, 216), "Multi-Profile Containers for Muse",
           font=tag_font, fill=(255, 255, 255, 235))
    sub_font = ImageFont.truetype(DEJAVU, 24)
    d.text((66, 262), "Up to 10 accounts — each isolated in its own",
           font=sub_font, fill=(255, 255, 255, 200))
    d.text((66, 294), "WebView process, with a floating session switcher.",
           font=sub_font, fill=(255, 255, 255, 200))

    pill_font = ImageFont.truetype(DEJAVU_B, 21)
    pills_row(banner, 66, 352,
              ("10 accounts", "Isolated WebViews", "Floating switcher"),
              pill_font)

    url_font = ImageFont.truetype(DEJAVU, 23)
    d.text((66, 560), "github.com/fjrspl99/muse-king",
           font=url_font, fill=(255, 255, 255, 175))

    # right: the SAME phone as the standalone mockup (build_phone), only
    # tilted slightly (-4 deg) and kept fully inside the canvas.
    phone2 = build_phone(phone_w=280, tilt_deg=-4.0)
    px = BW - phone2.width + 12   # phone's own right edge 48px from canvas edge
    py = (BH - phone2.height) // 2
    banner.alpha_composite(phone2, (px, py))

    banner.convert("RGB").save(f"{BRAND}/museking-github-banner.png")
    print("banner:", banner.size)


if __name__ == "__main__":
    main()
