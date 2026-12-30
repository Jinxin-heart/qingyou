# Subset Noto Serif CJK SC (OFL) to chars used in app sources -> res/font.
# Quality-first: bundled serif for poetry/literature, package size is fine.
import pathlib
from fontTools import subset
chars=set()
for p in pathlib.Path('src').rglob('*.java'):
    chars.update(p.read_text(encoding='utf-8'))
chars.update(chr(c) for c in range(0x20,0x7f))
text=''.join(sorted(chars))
for src,out in [('/usr/share/fonts/opentype/noto/NotoSerifCJK-Regular.ttc','res/font/qingyou_serif.ttf'),
                ('/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc','res/font/qingyou_serif_bold.ttf')]:
    opts=subset.Options(flavor=None, layout_features='*', name_IDs='*', notdef_outline=True)
    from fontTools.ttLib import TTCollection
    font=TTCollection(src).fonts[2]  # SC
    ss=subset.Subsetter(opts); ss.populate(text=text); ss.subset(font)
    font.save(out); print(out)
