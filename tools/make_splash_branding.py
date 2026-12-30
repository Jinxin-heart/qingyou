#!/usr/bin/env python3
"""Generate res/drawable-nodpi/splash_branding.png (Android 12 splash
branding image: app name 青悠记, transparent bg). PNG not in repo."""
from PIL import Image, ImageDraw, ImageFont
im = Image.new('RGBA', (800, 320), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
f = ImageFont.truetype('res/font/qingyou_sans_bold.ttf', 150)
t = '青悠记'
b = d.textbbox((0, 0), t, font=f)
d.text(((800 - (b[2] - b[0])) / 2 - b[0], (320 - (b[3] - b[1])) / 2 - b[1]),
       t, font=f, fill=(10, 107, 107, 255))
im.save('res/drawable-nodpi/splash_branding.png')
print('ok')
