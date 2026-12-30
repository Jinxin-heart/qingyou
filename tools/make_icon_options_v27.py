#!/usr/bin/env python3
"""Composite icon options: fuse 1 heart+hands, 2 ring+leaf, 3 wave line.
A 心环青叶 / B 波纹圆环 / C 一笔心波. Apple HIG squircle, gradient, single symbol."""
from PIL import Image, ImageDraw, ImageFont
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_icon import gradient, rounded, thick_line, leaf_points, FG, LEAF, SS

def heart_pts(cx, cy, width):
    pts = []
    for i in range(361):
        t = math.radians(i)
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2*t) - 2 * math.cos(3*t) - math.cos(4*t)
        pts.append((cx + x / 32.0 * width, cy - (y + 2.5) / 32.0 * width))
    return pts

def hands(d, cx, cy, r, width):
    hp = [(cx - r*0.42, cy - r*0.24), (cx + r*0.02, cy + r*0.12), (cx + r*0.52, cy - r*0.30)]
    thick_line(d, hp, max(2, int(width*0.13)), FG)

def mark_a(img, cx, cy, w):  # heart outline, leaf at top-right lobe, hands inside
    d = ImageDraw.Draw(img)
    pts = heart_pts(cx, cy, w)
    thick_line(d, pts + [pts[0]], max(2, int(w*0.115)), FG)
    hands(d, cx, cy - w*0.02, w*0.42, w)
    d.polygon(leaf_points(cx + w*0.52, cy - w*0.52, w*0.40, -52), fill=LEAF)

def mark_b(img, cx, cy, w):  # ring arc + wave through centre + leaf
    d = ImageDraw.Draw(img)
    r = w/2
    pts, a = [], -28.0
    while a <= 298.0:
        rad = math.radians(a)
        pts.append((cx + r*math.cos(rad), cy + r*math.sin(rad))); a += 1.5
    thick_line(d, pts, max(2, int(w*0.135)), FG)
    wave = [(cx - r*0.62 + i/40*r*1.24,
             cy + math.sin(i/40*math.pi*1.6 - 0.4) * r*0.30) for i in range(41)]
    thick_line(d, wave, max(2, int(w*0.12)), FG)
    d.polygon(leaf_points(cx + r*0.86, cy - r*1.02, w*0.42, -52), fill=LEAF)

def mark_c(img, cx, cy, w):  # one-stroke: wave rises into heart, leaf dot of the stroke end
    d = ImageDraw.Draw(img)
    pts = heart_pts(cx, cy - w*0.06, w*0.92)
    # keep heart but open bottom tip into a wave tail
    keep = [p for p in pts if p[1] < cy + w*0.30]
    thick_line(d, keep, max(2, int(w*0.115)), FG)
    wave = [(cx - w*0.42 + i/40*w*0.84,
             cy + w*0.34 + math.sin(i/40*math.pi*1.5) * w*0.10) for i in range(41)]
    thick_line(d, wave, max(2, int(w*0.115)), FG)
    d.polygon(leaf_points(cx + w*0.50, cy - w*0.54, w*0.38, -52), fill=LEAF)

def icon(mark, size):
    big = gradient(size*SS)
    mark(big, size*SS*0.485, size*SS*0.515, size*SS*0.60)
    return rounded(big.resize((size, size), Image.LANCZOS))

if __name__ == "__main__":
    out_dir = os.path.expanduser("~/workspace/your_files/qingyouji/icons-v27")
    os.makedirs(out_dir, exist_ok=True)
    names = [("A 心环青叶", mark_a, "icon-A-heart-ring-leaf.png"),
             ("B 波纹圆环", mark_b, "icon-B-wave-ring.png"),
             ("C 一笔心波", mark_c, "icon-C-heart-wave.png")]
    sheet = Image.new("RGB", (3*420+40, 560), (240, 250, 249))
    try:
        font = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 30)
        font_s = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc", 22)
    except Exception:
        font = font_s = ImageFont.load_default()
    d = ImageDraw.Draw(sheet)
    for i, (name, mark, fn) in enumerate(names):
        ic = icon(mark, 1024); ic.save(os.path.join(out_dir, fn))
        x = 20 + i*420
        sheet.paste(icon(mark, 360), (x, 20), icon(mark, 360))
        sheet.paste(icon(mark, 96), (x, 410), icon(mark, 96))
        sheet.paste(icon(mark, 48), (x+120, 458), icon(mark, 48))
        d.text((x+190, 420), name, fill=(20, 60, 60), font=font)
        d.text((x+190, 465), "96 / 48px", fill=(110, 130, 130), font=font_s)
    out = os.path.expanduser("~/workspace/your_files/qingyouji/icon-v27-options.png")
    sheet.save(out); print(out)
