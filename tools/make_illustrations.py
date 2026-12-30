# Original program-generated illustrations (no third-party素材): soft teal
# landscape scenes for empty states / hero accents. PIL gradients + shapes.
from PIL import Image, ImageDraw, ImageFilter
import math, pathlib
out=pathlib.Path('res/drawable-nodpi'); out.mkdir(exist_ok=True)
W,H=1200,760
def lerp(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))
def scene(name, sky_top, sky_bot, sun, hills):
    img=Image.new('RGB',(W,H),sky_top); d=ImageDraw.Draw(img,'RGBA')
    for y in range(H):
        d.line([(0,y),(W,y)],fill=lerp(sky_top,sky_bot,y/H))
    # sun glow
    glow=Image.new('RGBA',(W,H),(0,0,0,0)); gd=ImageDraw.Draw(glow)
    gd.ellipse([W*0.62,H*0.08,W*0.62+300,H*0.08+300],fill=sun+(90,))
    img.paste(Image.alpha_composite(img.convert('RGBA'),glow.filter(ImageFilter.GaussianBlur(60))).convert('RGB'),(0,0))
    d=ImageDraw.Draw(img,'RGBA')
    d.ellipse([W*0.62+70,H*0.08+70,W*0.62+230,H*0.08+230],fill=sun+(255,))
    # contour arcs
    for i in range(5):
        r=180+i*90
        d.arc([W*0.75-r,H*0.28-r,W*0.75+r,H*0.28+r],20,160,fill=(255,255,255,46),width=3)
    # hills layers
    for idx,(base,amp,color,alpha) in enumerate(hills):
        pts=[(0,H)]
        for x in range(0,W+40,40):
            y=base+math.sin(x/W*math.pi*(1.2+idx*0.5)+idx*1.7)*amp
            pts.append((x,y))
        pts.append((W,H)); d.polygon(pts,fill=color+(alpha,))
    # sprout
    cx,cy=W*0.30,H*0.72
    d.line([(cx,cy+90),(cx,cy)],fill=(10,110,105,255),width=10)
    d.ellipse([cx-95,cy-55,cx,cy+25],fill=(45,212,191,235))
    d.ellipse([cx,cy-85,cx+95,cy-5],fill=(20,184,166,235))
    img.save(out/name); print(name)
scene('illus_empty_leaf.png',(224,242,241),(240,253,250),(253,224,171),
      [(500,55,(153,246,228),150),(580,45,(94,234,212),170),(660,35,(45,212,191),200)])
scene('illus_empty_dawn.png',(219,234,254),(236,253,245),(254,215,170),
      [(510,60,(165,243,252),150),(590,48,(103,232,249),165),(665,36,(34,211,238),195)])
scene('illus_empty_mist.png',(226,232,240),(240,253,244),(226,232,240),
      [(500,50,(187,247,208),150),(585,42,(134,239,172),170),(660,34,(74,222,128),200)])
