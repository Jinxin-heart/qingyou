from PIL import Image, ImageDraw
import math, pathlib
w,h=1200,1200
img=Image.new('RGB',(w,h)); px=img.load()
for y in range(h):
    for x in range(w):
        t=(x/w*0.6+y/h*0.4)
        px[x,y]=(int(10+8*t),int(105+60*t),int(118+30*t))
d=ImageDraw.Draw(img,'RGBA')
for i in range(14):
    pts=[(x, h*0.25+i*70+math.sin(x/180+i)*46) for x in range(0,w,12)]
    d.line(pts,fill=(255,255,255,26),width=3)
mask=Image.new('L',(w,h),0); ImageDraw.Draw(mask).rounded_rectangle([0,0,w-1,h-1],radius=96,fill=255)
img.putalpha(mask); img.save('res/drawable-nodpi/widget_bg.png'); print('bg')
