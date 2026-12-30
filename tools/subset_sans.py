# Subset Noto Sans CJK SC (OFL 1.1) to GB2312 common chars + app source chars.
import pathlib
from fontTools import subset
from fontTools.ttLib import TTCollection
chars=set()
for p in pathlib.Path('src').rglob('*.java'):
    chars.update(p.read_text(encoding='utf-8'))
chars.update(chr(c) for c in range(0x20,0x7f))
# GB2312 level-1+2 hanzi
for hi in range(0xB0,0xF8):
    for lo in range(0xA1,0xFF):
        try: chars.add(bytes([hi,lo]).decode('gb2312'))
        except Exception: pass
text=''.join(sorted(chars)); print(len(text),'chars')
for src,out in [('/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc','res/font/qingyou_sans.ttf'),
                ('/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc','res/font/qingyou_sans_bold.ttf')]:
    opts=subset.Options(flavor=None, layout_features='*', name_IDs='*', notdef_outline=True)
    font=TTCollection(src).fonts[2]
    ss=subset.Subsetter(opts); ss.populate(text=text); ss.subset(font)
    font.save(out); print(out)
