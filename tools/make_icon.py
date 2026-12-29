#!/usr/bin/env python3
"""青悠记 icon v1.5: white heart outline with a small clock inside,
on a solid cyan background (#119AA7). No text, no gradient.
User-selected design (heart = 用心记着, clock = 到点提醒).
Drawn parametrically (supersampled) so it is fully reproducible
without the original generated source image."""
from PIL import Image, ImageDraw
import math, os
BASE = os.path.expanduser("~/workspace/qingyouji-android")
OUT_PREVIEW = os.path.expanduser("~/workspace/your_files/qingyouji/icon-preview.png")
SS = 4
BG = (17, 154, 167)          # solid cyan sampled from the selected design
FG = (255, 255, 255, 255)

def heart_points(cx, cy, width):
    """Classic parametric heart, scaled so total width == width.
    Raw x range is [-16,16], raw y range about [-17,12]."""
    pts = []
    for i in range(361):
        t = math.radians(i)
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((cx + x / 32.0 * width, cy - (y + 2.5) / 32.0 * width))
    return pts

def draw_mark(img, cx, cy, width):
    """Heart outline + clock, centred at (cx, cy); heart spans `width` px."""
    d = ImageDraw.Draw(img)
    hw = max(2, int(width * 0.062))            # heart stroke
    pts = heart_points(cx, cy, width)
    d.line(pts + [pts[0]], fill=FG, width=hw, joint="curve")
    for (x, y) in pts[::6]:                    # round joins
        d.ellipse([x - hw/2, y - hw/2, x + hw/2, y + hw/2], fill=FG)
    # clock: circle + hands (12 o'clock and ~4:30), centred in the heart
    kx, ky, r = cx, cy + width * 0.015, width * 0.225
    cw = max(2, int(width * 0.052))
    d.ellipse([kx - r, ky - r, kx + r, ky + r], outline=FG, width=cw)
    hand = max(2, int(width * 0.048))
    ends = [(kx, ky - r * 0.62), (kx + r * 0.42, ky + r * 0.42)]
    for (ex, ey) in ends:
        d.line([(kx, ky), (ex, ey)], fill=FG, width=hand)
        d.ellipse([ex - hand/2, ey - hand/2, ex + hand/2, ey + hand/2], fill=FG)
    d.ellipse([kx - hand/2, ky - hand/2, kx + hand/2, ky + hand/2], fill=FG)
    return img

def full_icon(size):
    big = Image.new("RGBA", (size * SS, size * SS), BG + (255,))
    draw_mark(big, size * SS / 2, size * SS * 0.505, size * SS * 0.74)
    return big.resize((size, size), Image.LANCZOS)

def rounded(img, radius_ratio=0.22):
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
    # adaptive icon: solid background + foreground mark inside the safe zone
    # (heart width 56% of the 432 canvas, so circle/squircle masks never clip it)
    bg_dir = os.path.join(BASE, "res/drawable-nodpi"); os.makedirs(bg_dir, exist_ok=True)
    Image.new("RGB", (432, 432), BG).save(os.path.join(bg_dir, "ic_launcher_background.png"))
    fg = Image.new("RGBA", (432 * SS, 432 * SS), (0, 0, 0, 0))
    draw_mark(fg, 432 * SS / 2, 432 * SS * 0.505, 432 * SS * 0.56)
    fg.resize((432, 432), Image.LANCZOS).save(os.path.join(bg_dir, "ic_launcher_foreground.png"))
    print("adaptive layers done")
    for folder, px in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                       ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
        d = os.path.join(BASE, "res", folder); os.makedirs(d, exist_ok=True)
        icon = rounded(full_icon(512)).resize((px, px), Image.LANCZOS)
        icon.save(os.path.join(d, "ic_launcher.png"))
        icon.save(os.path.join(d, "ic_launcher_round.png"))
    print("legacy mipmaps done")
