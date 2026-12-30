# High-res widget picker previews (quality-first assets).
from PIL import Image, ImageDraw, ImageFont
import pathlib
FONT='/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
BOLD='/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc'
def font(sz,bold=False): return ImageFont.truetype(BOLD if bold else FONT,sz,index=2)
sizes={'2x1':(440,160),'2x2':(440,440),'4x1':(1000,160),'4x2':(1000,440),'4x3':(1000,720),'4x4':(1000,1000)}
out=pathlib.Path('res/drawable-nodpi'); out.mkdir(exist_ok=True)
for name,(w,h) in sizes.items():
    img=Image.new('RGB',(w,h))
    px=img.load()
    for y in range(h):
        for x in range(0,w,4):
            t=(x/w+y/h)/2
            c=(int(11+7*t),int(110+55*t),int(122+26*t))
            for dx in range(4):
                if x+dx<w: px[x+dx,y]=c
    # rounded corners mask
    mask=Image.new('L',(w,h),0); ImageDraw.Draw(mask).rounded_rectangle([0,0,w-1,h-1],radius=64,fill=255)
    img.putalpha(mask)
    d=ImageDraw.Draw(img)
    pad=44
    if h>200:
        d.text((pad,pad-8),'青悠记 · 12月30日',font=font(34,True),fill=(205,238,234))
        y=pad+52
    else: y=pad-14
    d.text((pad,y),'19:00  看书',font=font(52,True),fill=(255,255,255)); y+=78
    if h>=440:
        d.text((pad,y),'今日待办 3 条',font=font(36),fill=(223,245,242)); y+=64
        d.line([(pad,y),(w-pad,y)],fill=(255,255,255,90),width=2); y+=24
        items=['○ 09:00  晨间规划','✓ 12:30  午休','○ 19:00  看书','○ 20:30  练字','○ 21:30  复盘']
        n=5 if h>=720 else 3
        for it in items[:n]:
            d.text((pad,y),it,font=font(40),fill=(255,255,255)); y+=62
    if h>=720:
        d.text((pad,h-84),'习惯 2/3 已打卡 · 考试还有 12 天',font=font(34),fill=(205,238,234))
    img.save(out/f'widget_preview_{name}.png')
    print(name,img.size)
