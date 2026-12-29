#!/usr/bin/env python3
"""Render faithful design previews of 青悠记 v1.1 UI (not device screenshots).
Matches implemented layout/colors in MainActivity.java. Scale: 360dp wide phone."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os

S = 2.5  # px per dp
W, H = int(360 * S), int(780 * S)
OUT = os.path.expanduser("~/workspace/your_files/qingyouji")

TEAL = (14, 124, 134); TEAL_DEEP = (10, 90, 99); BRIGHT = (18, 165, 148)
BG = (243, 248, 247); INK = (28, 46, 44); MUTED = (110, 131, 128)
FAINT = (157, 179, 175); SOFT = (227, 242, 240); SOFT2 = (239, 247, 245)
LINE = (225, 236, 234); WHITE = (255, 255, 255)
AMBER = (224, 138, 30); AMBER_SOFT = (255, 241, 222)
GREEN = (31, 169, 122)

REG = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
SERIF = "/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc"

def font(size_dp, bold=False, serif=False):
    return ImageFont.truetype(SERIF if serif else (BOLD if bold else REG), int(size_dp * S))

def dp(v): return v * S

def rrect(d, box, r, fill=None, outline=None, width=1):
    d.rounded_rectangle(box, radius=dp(r), fill=fill, outline=outline, width=int(width * S))

def shadow(img, box, r, blur=14, alpha=42, dy=5):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle([box[0], box[1] + dp(dy), box[2], box[3] + dp(dy)],
                        radius=dp(r), fill=(10, 60, 60, alpha))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(blur)))

def gradient(img, box, r, c1, c2):
    w, h = int(box[2] - box[0]), int(box[3] - box[1])
    grad = Image.new("RGB", (w, h))
    px = grad.load()
    for y in range(h):
        for x in range(0, w, 4):
            t = (x / w + y / h) / 2
            col = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
            for dx in range(4):
                if x + dx < w: px[x + dx, y] = col
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w, h], radius=dp(r), fill=255)
    img.paste(grad, (int(box[0]), int(box[1])), mask)

def text(d, xy, s, size, color, bold=False, anchor="la", serif=False):
    d.text(xy, s, font=font(size, bold, serif), fill=color, anchor=anchor)

def circle_icon(d, cx, cy, r, bg):
    d.ellipse([cx - dp(r), cy - dp(r), cx + dp(r), cy + dp(r)], fill=bg)

# ---- simple line icons (cx,cy in px, size dp, color) ----
def ic_drop(d, cx, cy, s, c):
    w = max(2, int(dp(1.7)))
    pts = []
    for a in range(0, 360, 6):
        t = math.radians(a)
        # teardrop-ish
        x = math.sin(t) * dp(s * 0.34)
        y = -math.cos(t) * dp(s * 0.42) + math.sin(t) ** 2 * dp(s * 0.12)
        pts.append((cx + x, cy + y))
    d.line(pts + [pts[0]], fill=c, width=w, joint="curve")

def ic_activity(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    pts = [(cx - dp(s*.45), cy), (cx - dp(s*.18), cy), (cx - dp(s*.05), cy - dp(s*.38)),
           (cx + dp(s*.12), cy + dp(s*.38)), (cx + dp(s*.25), cy), (cx + dp(s*.45), cy)]
    d.line(pts, fill=c, width=w, joint="curve")

def ic_eye(d, cx, cy, s, c):
    w = max(2, int(dp(1.7)))
    d.arc([cx - dp(s*.45), cy - dp(s*.3), cx + dp(s*.45), cy + dp(s*.3)], 180, 360, fill=c, width=w)
    d.arc([cx - dp(s*.45), cy - dp(s*.3), cx + dp(s*.45), cy + dp(s*.3)], 0, 180, fill=c, width=w)
    d.ellipse([cx - dp(s*.14), cy - dp(s*.14), cx + dp(s*.14), cy + dp(s*.14)], outline=c, width=w)

def ic_clock(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    d.ellipse([cx - dp(s*.4), cy - dp(s*.4), cx + dp(s*.4), cy + dp(s*.4)], outline=c, width=w)
    d.line([(cx, cy - dp(s*.22)), (cx, cy), (cx + dp(s*.18), cy + dp(s*.1))], fill=c, width=w)

def ic_sun(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    d.ellipse([cx - dp(s*.22), cy - dp(s*.22), cx + dp(s*.22), cy + dp(s*.22)], outline=c, width=w)
    for a in range(0, 360, 45):
        t = math.radians(a)
        d.line([(cx + math.cos(t) * dp(s*.34), cy + math.sin(t) * dp(s*.34)),
                (cx + math.cos(t) * dp(s*.46), cy + math.sin(t) * dp(s*.46))], fill=c, width=w)

def ic_list(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    for dy in (-0.28, 0, 0.28):
        d.line([(cx - dp(s*.05), cy + dp(s*dy)), (cx + dp(s*.42), cy + dp(s*dy))], fill=c, width=w)
        d.ellipse([cx - dp(s*.42), cy + dp(s*dy) - dp(1.6), cx - dp(s*.42) + dp(3.2),
                   cy + dp(s*dy) + dp(1.6)], fill=c)

def ic_cal(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    rrect(d, [cx - dp(s*.4), cy - dp(s*.34), cx + dp(s*.4), cy + dp(s*.42)], 3, outline=c, width=1.8)
    d.line([(cx - dp(s*.4), cy - dp(s*.08)), (cx + dp(s*.4), cy - dp(s*.08))], fill=c, width=w)
    d.line([(cx - dp(s*.2), cy - dp(s*.48)), (cx - dp(s*.2), cy - dp(s*.2))], fill=c, width=w)
    d.line([(cx + dp(s*.2), cy - dp(s*.48)), (cx + dp(s*.2), cy - dp(s*.2))], fill=c, width=w)

def ic_sliders(d, cx, cy, s, c):
    w = max(2, int(dp(1.8)))
    for dy, kx in ((-0.28, 0.18), (0, -0.15), (0.28, 0.22)):
        d.line([(cx - dp(s*.42), cy + dp(s*dy)), (cx + dp(s*.42), cy + dp(s*dy))], fill=c, width=w)
        d.ellipse([cx + dp(s*kx) - dp(4), cy + dp(s*dy) - dp(4),
                   cx + dp(s*kx) + dp(4), cy + dp(s*dy) + dp(4)], fill=WHITE, outline=c, width=w)

def ic_plus(d, cx, cy, s, c):
    w = max(2, int(dp(2)))
    d.line([(cx, cy - dp(s*.4)), (cx, cy + dp(s*.4))], fill=c, width=w)
    d.line([(cx - dp(s*.4), cy), (cx + dp(s*.4), cy)], fill=c, width=w)

def ic_check(d, cx, cy, s, c):
    w = max(2, int(dp(2)))
    d.line([(cx - dp(s*.38), cy), (cx - dp(s*.1), cy + dp(s*.3)), (cx + dp(s*.42), cy - dp(s*.32))],
           fill=c, width=w, joint="curve")

def ic_close(d, cx, cy, s, c):
    w = max(2, int(dp(1.9)))
    d.line([(cx - dp(s*.32), cy - dp(s*.32)), (cx + dp(s*.32), cy + dp(s*.32))], fill=c, width=w)
    d.line([(cx + dp(s*.32), cy - dp(s*.32)), (cx - dp(s*.32), cy + dp(s*.32))], fill=c, width=w)

def chip(d, x, y, label, bg, fg, size=11.5):
    f = font(size, True)
    tw = d.textlength(label, font=f)
    w = tw + dp(18)
    rrect(d, [x, y, x + w, y + dp(24)], 12, fill=bg)
    text(d, (x + w / 2, y + dp(12)), label, size, fg, True, anchor="mm")
    return w

def bottom_nav(img):
    d = ImageDraw.Draw(img)
    bar = [dp(16), H - dp(100), W - dp(16), H - dp(14)]
    shadow(img, bar, 32, blur=18, alpha=46, dy=6)
    d = ImageDraw.Draw(img)
    rrect(d, bar, 32, fill=WHITE)
    items = [(ic_list, "规划", False), (ic_cal, "日历", False), None,
             (ic_clock, "短时", False), (ic_sliders, "设置", False)]
    slot_w = (bar[2] - bar[0]) / 5
    for i, item in enumerate(items):
        if item is None: continue
        icon, label, active = item
        cx = bar[0] + slot_w * (i + 0.5)
        cy = bar[1] + dp(30)
        icon(d, cx, cy, 23, FAINT)
        text(d, (cx, bar[1] + dp(58)), label, 11.5, FAINT, anchor="mm")
    # center circle
    cx, cy = W / 2, H - dp(100) + dp(16)
    shadow(img, [cx - dp(31), cy - dp(31), cx + dp(31), cy + dp(31)], 31, blur=16, alpha=70, dy=6)
    gradient(img, [cx - dp(31), cy - dp(31), cx + dp(31), cy + dp(31)], 31,
             (11, 124, 134), (18, 181, 165))
    d = ImageDraw.Draw(img)
    ic_sun(d, cx, cy, 27, WHITE)
    text(d, (cx, cy + dp(44)), "今日", 11.5, TEAL, True, anchor="mm")

def header(img, date_line="2026年12月29日 · 周二"):
    d = ImageDraw.Draw(img)
    shadow(img, [dp(20), dp(20), dp(62), dp(62)], 13, blur=10, alpha=50, dy=4)
    gradient(img, [dp(20), dp(20), dp(62), dp(62)], 13, (11, 110, 122), (20, 184, 166))
    d = ImageDraw.Draw(img)
    text(d, (dp(41), dp(42)), "青", 19, WHITE, True, anchor="mm", serif=True)
    text(d, (dp(74), dp(26)), "青悠记", 19, INK, True)
    text(d, (dp(74), dp(52)), date_line, 12.5, MUTED)
    shadow(img, [W - dp(64), dp(20), W - dp(20), dp(64)], 22, blur=10, alpha=55, dy=4)
    gradient(img, [W - dp(64), dp(20), W - dp(20), dp(64)], 22, (11, 124, 134), (18, 165, 148))
    d = ImageDraw.Draw(img)
    ic_plus(d, W - dp(42), dp(42), 20, WHITE)

def plan_card(img, y, time_s, day, title_s, chips, note=None, important=False):
    d = ImageDraw.Draw(img)
    h = dp(150) if note else dp(124)
    box = [dp(20), y, W - dp(20), y + h]
    shadow(img, box, 22, blur=12, alpha=34, dy=4)
    d = ImageDraw.Draw(img)
    rrect(d, box, 22, fill=WHITE)
    text(d, (dp(49), y + dp(30)), time_s, 17, TEAL_DEEP, True, anchor="mm")
    text(d, (dp(49), y + dp(52)), day, 11.5, FAINT, anchor="mm")
    d.line([(dp(82), y + dp(18)), (dp(82), y + h - dp(18))], fill=LINE, width=int(dp(1)))
    x = dp(96)
    if important:
        d.ellipse([x, y + dp(24), x + dp(8), y + dp(32)], fill=AMBER)
        x += dp(15)
    text(d, (x, y + dp(18)), title_s, 16.5, INK, True)
    text(d, (W - dp(44), y + dp(22)), "···", 18, FAINT, True, anchor="mm")
    cx = dp(96)
    for label, bg, fg in chips:
        cx += chip(d, cx, y + dp(46), label, bg, fg) + dp(6)
    if note:
        text(d, (dp(96), y + dp(80)), note, 13.5, MUTED)
    # actions
    ay = y + h - dp(48)
    gradient(img, [dp(96), ay, dp(196), ay + dp(38)], 19, (11, 124, 134), (18, 165, 148))
    d = ImageDraw.Draw(img)
    ic_check(d, dp(128), ay + dp(19), 15, WHITE)
    text(d, (dp(140), ay + dp(19)), "完成", 14, WHITE, True, anchor="lm")
    rrect(d, [dp(206), ay, W - dp(38), ay + dp(38)], 19, fill=SOFT2)
    ic_clock(d, dp(238), ay + dp(19), 15, TEAL_DEEP)
    text(d, (dp(250), ay + dp(19)), "推迟 10 分钟", 14, TEAL_DEEP, True, anchor="lm")
    return y + h + dp(12)

def today_preview():
    img = Image.new("RGBA", (W, H), BG + (255,))
    header(img)
    d = ImageDraw.Draw(img)
    text(d, (dp(22), dp(84)), "晚上好，jin", 25, INK, True)
    text(d, (dp(22), dp(122)), "今天还有 2 件事等着你", 14, MUTED)
    # hero
    hero = [dp(20), dp(152), W - dp(20), dp(252)]
    shadow(img, hero, 24, blur=16, alpha=60, dy=6)
    gradient(img, hero, 24, (10, 107, 118), (18, 181, 165))
    d = ImageDraw.Draw(img)
    text(d, (dp(40), dp(172)), "已完成 1 / 3", 19, WHITE, True)
    text(d, (dp(40), dp(202)), "下一条 21:00 · 写小说", 13, (215, 242, 238))
    text(d, (W - dp(40), dp(186)), "33%", 26, WHITE, True, anchor="rm")
    rrect(d, [dp(40), dp(228), W - dp(40), dp(236)], 4, fill=(120, 205, 198))
    rrect(d, [dp(40), dp(228), dp(40) + (W - dp(80)) / 3, dp(236)], 4, fill=WHITE)
    # timer chips
    text(d, (dp(22), dp(268)), "短时提醒", 17.5, INK, True)
    chips = [(ic_drop, "喝水", "30 分钟"), (ic_activity, "活动", "1 小时"),
             (ic_eye, "护眼", "2 小时"), (ic_clock, "自定义", "任意时长")]
    cw = (W - dp(40) - dp(24)) / 4
    for i, (icon, label, sub) in enumerate(chips):
        x = dp(20) + i * (cw + dp(8))
        box = [x, dp(298), x + cw, dp(384)]
        shadow(img, box, 20, blur=10, alpha=30, dy=3)
        d = ImageDraw.Draw(img)
        rrect(d, box, 20, fill=WHITE)
        circle_icon(d, x + cw / 2, dp(324), 20, SOFT)
        icon(d, x + cw / 2, dp(324), 20, TEAL)
        text(d, (x + cw / 2, dp(352)), label, 14, INK, True, anchor="mm")
        text(d, (x + cw / 2, dp(370)), sub, 11.5, MUTED, anchor="mm")
    text(d, (dp(22), dp(406)), "今日规划", 17.5, INK, True)
    y = plan_card(img, dp(436), "21:00", "今天", "写小说",
                  [("写小说", SOFT, TEAL_DEEP), ("每天", SOFT2, MUTED), ("重要", AMBER_SOFT, AMBER)],
                  note="写完第一章，约 2000 字", important=True)
    plan_card(img, y, "22:30", "今天", "睡前复盘",
              [("生活", SOFT, TEAL_DEEP), ("每天", SOFT2, MUTED)])
    bottom_nav(img)
    img.convert("RGB").save(os.path.join(OUT, "preview-today.png"))
    print("preview-today.png")

def select_chip(d, x, y, w, label, selected):
    if selected:
        gradient_img_box = [x, y, x + w, y + dp(42)]
        return gradient_img_box, label
    rrect(d, [x, y, x + w, y + dp(42)], 16, fill=SOFT2)
    text(d, (x + w / 2, y + dp(21)), label, 14, (61, 85, 81), anchor="mm")
    return None, label

def chip_row(img, y, labels, selected_idx, x0=dp(38), total_w=None):
    if total_w is None: total_w = W - dp(76)
    n = len(labels)
    w = (total_w - dp(6) * (n - 1)) / n
    d = ImageDraw.Draw(img)
    for i, label in enumerate(labels):
        x = x0 + i * (w + dp(6))
        if i == selected_idx:
            shadow(img, [x, y, x + w, y + dp(42)], 16, blur=8, alpha=55, dy=3)
            gradient(img, [x, y, x + w, y + dp(42)], 16, (11, 124, 134), (18, 165, 148))
            d = ImageDraw.Draw(img)
            text(d, (x + w / 2, y + dp(21)), label, 14, WHITE, True, anchor="mm")
        else:
            rrect(d, [x, y, x + w, y + dp(42)], 16, fill=SOFT2)
            text(d, (x + w / 2, y + dp(21)), label, 14, (61, 85, 81), anchor="mm")
    return y + dp(48)

def form_card(img, y, h):
    box = [dp(20), y, W - dp(20), y + h]
    shadow(img, box, 24, blur=12, alpha=32, dy=4)
    d = ImageDraw.Draw(img)
    rrect(d, box, 24, fill=WHITE)
    return box

def label(d, x, y, s):
    text(d, (x, y), s, 12.5, MUTED, True)

def divider(d, y):
    d.line([(dp(38), y), (W - dp(38), y)], fill=LINE, width=int(dp(1)))

def create_preview():
    img = Image.new("RGBA", (W, H), BG + (255,))
    d = ImageDraw.Draw(img)
    # header
    shadow(img, [dp(16), dp(18), dp(56), dp(58)], 20, blur=8, alpha=34, dy=3)
    d = ImageDraw.Draw(img)
    rrect(d, [dp(16), dp(18), dp(56), dp(58)], 20, fill=WHITE)
    ic_close(d, dp(36), dp(38), 17, INK)
    text(d, (dp(70), dp(26)), "新建规划", 21, INK, True)
    # card 1
    y = dp(78)
    form_card(img, y, dp(268))
    d = ImageDraw.Draw(img)
    label(d, dp(38), y + dp(16), "规 划 标 题")
    text(d, (dp(38), y + dp(40)), "写小说", 17, INK, True)
    divider(d, y + dp(76))
    label(d, dp(38), y + dp(88), "备 注")
    text(d, (dp(38), y + dp(112)), "写完第一章，约 2000 字", 15, INK)
    divider(d, y + dp(142))
    label(d, dp(38), y + dp(154), "分 类")
    chip_row(img, y + dp(178), ["生活", "工作", "学习"], -1)
    chip_row(img, y + dp(220), ["健康", "写小说", "其他"], 1)
    # second category row overlaps card bottom -> extend: draw below inside taller card instead
    # (card height adjusted visually by drawing white extension)
    # card 2
    y2 = y + dp(282)
    form_card(img, y2, dp(326))
    d = ImageDraw.Draw(img)
    label(d, dp(38), y2 + dp(16), "提 醒 时 间")
    # date pill
    rrect(d, [dp(38), y2 + dp(42), dp(212), y2 + dp(92)], 16, fill=SOFT2)
    ic_cal(d, dp(60), y2 + dp(67), 18, TEAL)
    text(d, (dp(78), y2 + dp(67)), "12月29日 周二", 15, INK, True, anchor="lm")
    rrect(d, [dp(222), y2 + dp(42), W - dp(38), y2 + dp(92)], 16, fill=SOFT2)
    ic_clock(d, dp(244), y2 + dp(67), 18, TEAL)
    text(d, (dp(262), y2 + dp(67)), "21:00", 15, INK, True, anchor="lm")
    divider(d, y2 + dp(108))
    label(d, dp(38), y2 + dp(120), "重 复")
    chip_row(img, y2 + dp(146), ["仅一次", "每天", "每隔几天"], 1)
    chip_row(img, y2 + dp(194), ["每周", "每月"], -1,
             total_w=(W - dp(76)) * 2 / 3)
    d = ImageDraw.Draw(img)
    divider(d, y2 + dp(248))
    label(d, dp(38), y2 + dp(260), "提 前 提 醒")
    chip_row(img, y2 + dp(284), ["不提前", "5 分钟", "10 分钟", "30 分钟", "1 小时"], 2)
    # save button
    sy = H - dp(84)
    shadow(img, [dp(20), sy, W - dp(20), sy + dp(56)], 28, blur=14, alpha=65, dy=5)
    gradient(img, [dp(20), sy, W - dp(20), sy + dp(56)], 28, (11, 124, 134), (18, 181, 165))
    d = ImageDraw.Draw(img)
    ic_check(d, W / 2 - dp(52), sy + dp(28), 18, WHITE)
    text(d, (W / 2 - dp(38), sy + dp(28)), "保存规划", 16.5, WHITE, True, anchor="lm")
    img.convert("RGB").save(os.path.join(OUT, "preview-create.png"))
    print("preview-create.png")

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    today_preview()
    create_preview()
