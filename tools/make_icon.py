#!/usr/bin/env python3
"""青悠记 icon v1.4: NO text. White leaf mark with a cyan check vein and
soft ripple arcs, on a bright cyan-teal gradient (#2DD4BF -> #0A9DB5)."""
from PIL import Image, ImageDraw
import math, os
BASE = os.path.expanduser("~/workspace/qingyouji-android")
OUT_PREVIEW = os.path.expanduser("~/workspace/your_files/qingyouji/icon-preview.png")
SS = 4
def gradient(size):
    if size > 256:
        return gradient(256).resize((size, size), Image.BILINEAR)
    img = Image.new("RGB", (size, size))
    top, mid, bottom = (45,212,191), (15,181,186), (10,157,181)
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * size)
            a, b, u = (top, mid, t*2) if t < 0.5 else (mid, bottom, (t-0.5)*2)
            px[x, y] = tuple(int(a[i] + (b[i]-a[i])*u) for i in range(3))
    return img
def leaf_points(cx, cy, length, width, ang_deg):
    ang = math.radians(ang_deg); pts = []
    for i in range(61):
        t = i/60.0; along = (t-0.5)*length
        w = math.sin(math.pi*t)**0.8 * width/2
        pts.append((cx + along*math.cos(ang) - w*math.sin(ang), cy + along*math.sin(ang) + w*math.cos(ang)))
    for i in range(60, -1, -1):
        t = i/60.0; along = (t-0.5)*length
        w = math.sin(math.pi*t)**0.8 * width/2
        pts.append((cx + along*math.cos(ang) + w*math.sin(ang), cy + along*math.sin(ang) - w*math.cos(ang)))
    return pts
def draw_mark(img):
    s = img.width
    hl = Image.new("RGBA", (s, s), (0,0,0,0))
    ImageDraw.Draw(hl).ellipse([-s*0.3, -s*0.5, s*0.7, s*0.3], fill=(255,255,255,42))
    img.alpha_composite(hl)
    d = ImageDraw.Draw(img)
    for r, alpha, wdt in [(0.30,150,0.016),(0.40,90,0.014)]:
        box = [s*(0.5-r), s*(0.86-r*0.42), s*(0.5+r), s*(0.86+r*0.42)]
        d.arc(box, start=15, end=165, fill=(204,251,241,alpha), width=max(2,int(s*wdt)))
    d.polygon(leaf_points(s*0.54, s*0.45, s*0.68, s*0.34, -50), fill=(255,255,255,255))
    d.polygon(leaf_points(s*0.29, s*0.30, s*0.30, s*0.17, -130), fill=(167,243,208,235))
    w = max(3, int(s*0.055))
    pts = [(s*0.385,s*0.505),(s*0.485,s*0.605),(s*0.665,s*0.375)]
    d.line(pts, fill=(10,166,178,255), width=w, joint="curve")
    for (x,y) in pts:
        d.ellipse([x-w/2,y-w/2,x+w/2,y+w/2], fill=(10,166,178,255))
    return img
def full_icon(size):
    big = gradient(size*SS).convert("RGBA"); draw_mark(big)
    return big.resize((size,size), Image.LANCZOS)
def rounded(img, radius_ratio=0.22):
    size = img.width
    mask = Image.new("L", (size*SS, size*SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0,0,size*SS-1,size*SS-1], radius=int(size*SS*radius_ratio), fill=255)
    mask = mask.resize((size,size), Image.LANCZOS)
    out = Image.new("RGBA", (size,size), (0,0,0,0)); out.paste(img,(0,0),mask); return out
if __name__ == "__main__":
    os.makedirs(os.path.dirname(OUT_PREVIEW), exist_ok=True)
    prev = Image.new("RGBA", (760,560), (240,250,249,255))
    prev.alpha_composite(rounded(full_icon(512)), (24,24))
    prev.alpha_composite(rounded(full_icon(192)), (570,24))
    prev.alpha_composite(rounded(full_icon(96)), (570,240))
    prev.alpha_composite(rounded(full_icon(48)), (570,360))
    prev.convert("RGB").save(OUT_PREVIEW); print("preview", OUT_PREVIEW)
    bg_dir = os.path.join(BASE, "res/drawable-nodpi"); os.makedirs(bg_dir, exist_ok=True)
    gradient(432).save(os.path.join(bg_dir,"ic_launcher_background.png"))
    fg_big = Image.new("RGBA", (432*SS,432*SS), (0,0,0,0))
    mark = Image.new("RGBA", (300*SS,300*SS), (0,0,0,0)); draw_mark(mark)
    fg_big.alpha_composite(mark, (66*SS,60*SS))
    fg_big.resize((432,432), Image.LANCZOS).save(os.path.join(bg_dir,"ic_launcher_foreground.png"))
    print("adaptive layers done")
    for folder, px in [("mipmap-mdpi",48),("mipmap-hdpi",72),("mipmap-xhdpi",96),("mipmap-xxhdpi",144),("mipmap-xxxhdpi",192)]:
        d = os.path.join(BASE,"res",folder); os.makedirs(d, exist_ok=True)
        icon = rounded(full_icon(512)).resize((px,px), Image.LANCZOS)
        icon.save(os.path.join(d,"ic_launcher.png")); icon.save(os.path.join(d,"ic_launcher_round.png"))
    print("legacy mipmaps done")
