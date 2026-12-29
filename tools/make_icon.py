#!/usr/bin/env python3
"""Generate 青悠记 icons: teal gradient + elegant serif 青 + subtle leaf arc."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os

BASE = os.path.expanduser("~/workspace/qingyouji-android")
OUT_PREVIEW = os.path.expanduser("~/workspace/your_files/qingyouji/icon-preview.png")
FONT = "/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc"

def gradient(size):
    img = Image.new("RGB", (size, size))
    top = (20, 163, 168)      # #14A3A8
    bottom = (7, 84, 99)      # #075463
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * size)
            px[x, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return img

def draw_motif(img, scale=1.0, alpha_text=255):
    """Draw 青 + leaf arc + small check dot on RGBA img, centered."""
    size = img.width
    overlay = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(overlay)
    # soft highlight
    d.ellipse([-size*0.25, -size*0.45, size*0.75, size*0.35],
              fill=(255, 255, 255, 36))
    # thin ring arc (clock hint), mint
    ring = [size*0.14, size*0.14, size*0.86, size*0.86]
    d.arc(ring, start=115, end=425, fill=(190, 240, 235, 150),
          width=max(2, int(size*0.012)))
    # leaf at top-right of ring: smooth two-arc leaf shape
    cx, cy = size*0.765, size*0.215
    L, W = size*0.105, size*0.052
    ang = math.radians(-42)
    pts = []
    for i in range(41):
        t = i / 40.0
        along = (t - 0.5) * 2 * L
        width = math.sin(math.pi * t) * W
        for sign in (1,):
            x = cx + along * math.cos(ang) - sign * width * math.sin(ang)
            y = cy + along * math.sin(ang) + sign * width * math.cos(ang)
            pts.append((x, y))
    for i in range(40, -1, -1):
        t = i / 40.0
        along = (t - 0.5) * 2 * L
        width = math.sin(math.pi * t) * W
        x = cx + along * math.cos(ang) + width * math.sin(ang)
        y = cy + along * math.sin(ang) - width * math.cos(ang)
        pts.append((x, y))
    d.polygon(pts, fill=(165, 232, 208, 240))
    tip = (cx + L*0.92*math.cos(ang), cy + L*0.92*math.sin(ang))
    base = (cx - L*0.92*math.cos(ang), cy - L*0.92*math.sin(ang))
    d.line([base, tip], fill=(10, 95, 105, 200), width=max(2, int(size*0.008)))
    img.alpha_composite(overlay)

    # 青 character, serif, white with soft shadow
    font_size = int(size * 0.52 * scale)
    try:
        font = ImageFont.truetype(FONT, font_size, index=2)  # SC face
    except Exception:
        font = ImageFont.truetype(FONT, font_size)
    text_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    td = ImageDraw.Draw(text_layer)
    bbox = td.textbbox((0, 0), "青", font=font)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    x = (size - tw) / 2 - bbox[0]
    y = (size - th) / 2 - bbox[1] - size * 0.015
    td.text((x, y + size*0.012), "青", font=font, fill=(4, 60, 70, 130))
    text_layer = text_layer.filter(ImageFilter.GaussianBlur(size*0.008))
    img.alpha_composite(text_layer)
    d2 = ImageDraw.Draw(img)
    d2.text((x, y), "青", font=font, fill=(255, 255, 255, alpha_text))
    # small gold check-seal dot bottom right of character
    r = size * 0.030
    cx, cy = size*0.70, size*0.73
    d2.ellipse([cx-r, cy-r, cx+r, cy+r], fill=(245, 197, 107, 255))
    w = max(2, int(size*0.011))
    d2.line([(cx-r*0.45, cy), (cx-r*0.1, cy+r*0.4), (cx+r*0.5, cy-r*0.4)],
            fill=(10, 95, 105, 255), width=w, joint="curve")
    return img

def rounded(img, radius_ratio=0.22):
    size = img.width
    mask = Image.new("L", (size, size), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle([0, 0, size-1, size-1], radius=int(size*radius_ratio), fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out

def full_icon(size):
    img = gradient(size).convert("RGBA")
    draw_motif(img)
    return img

os.makedirs(os.path.dirname(OUT_PREVIEW), exist_ok=True)
# Preview 512 rounded
preview = rounded(full_icon(1024)).resize((512, 512), Image.LANCZOS)
preview.save(OUT_PREVIEW)
print("preview", OUT_PREVIEW)

# Adaptive icon layers (432)
bg_dir = os.path.join(BASE, "res/drawable-nodpi")
os.makedirs(bg_dir, exist_ok=True)
gradient(432).save(os.path.join(bg_dir, "ic_launcher_background.png"))
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
# motif inside safe zone: draw on larger canvas then shrink into center
motif = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
draw_motif(motif, scale=0.92)
fg.alpha_composite(motif)
fg.save(os.path.join(bg_dir, "ic_launcher_foreground.png"))
print("adaptive layers done")

# Legacy mipmap PNGs
for folder, px in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                   ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
    d = os.path.join(BASE, "res", folder)
    os.makedirs(d, exist_ok=True)
    icon = rounded(full_icon(512)).resize((px, px), Image.LANCZOS)
    icon.save(os.path.join(d, "ic_launcher.png"))
    icon.save(os.path.join(d, "ic_launcher_round.png"))
print("legacy mipmaps done")
