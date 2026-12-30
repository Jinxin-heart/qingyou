#!/usr/bin/env python3
"""青悠记 icon v2.8: 「波纹圆环」user-selected composite B (v2.7 options).
White clock ring with a gap at top-right where a mint leaf grows,
one-stroke wave through the centre, on a cyan diagonal gradient.
Apple HIG: single symbol, ~62% width, generous margin, no text.
Drawn parametrically (supersampled) so fully reproducible."""
from PIL import Image, ImageDraw
import math, os
BASE = os.path.expanduser("~/workspace/qingyouji-android")
OUT_PREVIEW = os.path.expanduser("~/workspace/your_files/qingyouji/icon-preview.png")
SS = 4
GRAD_A = (10, 122, 138)     # #0A7A8A top-left
GRAD_B = (20, 172, 142)     # #14AC8E bottom-right
FG = (255, 255, 255, 255)
LEAF = (143, 227, 192, 255) # mint leaf

def gradient(size):
    small = Image.new("RGB", (64, 64))
    px = small.load()
    for y in range(64):
        for x in range(64):
            t = (x + y) / 126
            px[x, y] = tuple(int(GRAD_A[i] + (GRAD_B[i] - GRAD_A[i]) * t) for i in range(3))
    return small.resize((size, size), Image.BICUBIC).convert("RGBA")

def thick_line(d, pts, width, fill):
    d.line(pts, fill=fill, width=width, joint="curve")
    for (x, y) in pts[::max(1, len(pts) // 60)] + [pts[0], pts[-1]]:
        d.ellipse([x - width/2, y - width/2, x + width/2, y + width/2], fill=fill)

def leaf_points(cx, cy, length, angle_deg):
    """Pointed leaf: tip at angle direction, base opposite, two bulging sides."""
    a = math.radians(angle_deg)
    tip = (cx + math.cos(a) * length * 0.55, cy + math.sin(a) * length * 0.55)
    base = (cx - math.cos(a) * length * 0.45, cy - math.sin(a) * length * 0.45)
    pts = []
    for side in (1, -1):
        for i in range(41):
            t = i / 40 if side == 1 else 1 - i / 40
            # quadratic bezier base -> control -> tip
            bulge = length * (0.30 if side == 1 else 0.16) * math.sin(math.pi * t ** 0.85)
            mx = base[0] + (tip[0] - base[0]) * t - math.sin(a) * bulge * side
            my = base[1] + (tip[1] - base[1]) * t + math.cos(a) * bulge * side
            pts.append((mx, my))
    return pts

def draw_mark(img, cx, cy, width):
    """Ring+leaf+hands centred near (cx,cy); ring diameter == width."""
    d = ImageDraw.Draw(img)
    r = width / 2
    stroke = max(2, int(width * 0.135))
    # ring arc: gap at top-right between -62deg and -28deg (0deg = 3 o'clock, cw positive y-down)
    pts = []
    a = -28.0
    while a <= 298.0:  # clockwise from right-top, through bottom/left/top, to -62deg
        rad = math.radians(a)
        pts.append((cx + r * math.cos(rad), cy + r * math.sin(rad)))
        a += 1.5
    thick_line(d, pts, stroke, FG)
    # one-stroke wave through the centre (composite B)
    wave = [(cx - r * 0.62 + i / 40 * r * 1.24,
             cy + math.sin(i / 40 * math.pi * 1.6 - 0.4) * r * 0.30) for i in range(41)]
    thick_line(d, wave, max(2, int(width * 0.12)), FG)
    # leaf growing from the gap
    lx, ly = cx + r * 0.86, cy - r * 1.02
    d.polygon(leaf_points(lx, ly, width * 0.42, -52), fill=LEAF)
    return img

def full_icon(size):
    big = gradient(size * SS)
    draw_mark(big, size * SS * 0.485, size * SS * 0.515, size * SS * 0.60)
    return big.resize((size, size), Image.LANCZOS)

def rounded(img, radius_ratio=0.2237):
    size = img.width
    mask = Image.new("L", (size * SS, size * SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size * SS - 1, size * SS - 1],
        radius=int(size * SS * radius_ratio), fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out

if __name__ == "__main__":
    os.makedirs(os.path.dirname(OUT_PREVIEW), exist_ok=True)
    prev = Image.new("RGBA", (760, 560), (240, 250, 249, 255))
    prev.alpha_composite(rounded(full_icon(512)), (24, 24))
    prev.alpha_composite(rounded(full_icon(192)), (570, 24))
    prev.alpha_composite(rounded(full_icon(96)), (570, 240))
    prev.alpha_composite(rounded(full_icon(48)), (570, 360))
    prev.convert("RGB").save(OUT_PREVIEW); print("preview", OUT_PREVIEW)
    # adaptive icon: gradient background + foreground mark in safe zone
    # (ring diameter 46% of 432 canvas; leaf tip stays inside circle mask)
    bg_dir = os.path.join(BASE, "res/drawable-nodpi"); os.makedirs(bg_dir, exist_ok=True)
    gradient(432).convert("RGB").save(os.path.join(bg_dir, "ic_launcher_background.png"))
    fg = Image.new("RGBA", (432 * SS, 432 * SS), (0, 0, 0, 0))
    draw_mark(fg, 432 * SS * 0.48, 432 * SS * 0.525, 432 * SS * 0.46)
    fg.resize((432, 432), Image.LANCZOS).save(os.path.join(bg_dir, "ic_launcher_foreground.png"))
    print("adaptive layers done")
    for folder, px in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                       ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
        d = os.path.join(BASE, "res", folder); os.makedirs(d, exist_ok=True)
        icon = rounded(full_icon(512)).resize((px, px), Image.LANCZOS)
        icon.save(os.path.join(d, "ic_launcher.png"))
        icon.save(os.path.join(d, "ic_launcher_round.png"))
    print("legacy mipmaps done")
