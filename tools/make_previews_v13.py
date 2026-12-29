#!/usr/bin/env python3
"""v1.3 design previews (program-rendered, NOT device screenshots)."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os
S = 2.5; W, H = int(360*S), int(860*S)
OUT = os.path.expanduser("~/workspace/your_files/qingyouji")
TEAL=(14,124,134); DEEP=(10,90,99); BRIGHT=(18,165,148); BG=(243,248,247)
INK=(28,46,44); MUTED=(110,131,128); FAINT=(157,179,175); SOFT=(227,242,240)
SOFT2=(239,247,245); LINE=(225,236,234); WHITE=(255,255,255); RED=(216,84,74)
REG="/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
BOLD="/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
def font(sz,b=False): return ImageFont.truetype(BOLD if b else REG,int(sz*S))
def dp(v): return v*S
def rr(d,box,r,fill=None,outline=None,width=1):
    d.rounded_rectangle(box,radius=dp(r),fill=fill,outline=outline,width=int(width*S))
def shadow(img,box,r,blur=14,alpha=36,dy=5):
    l=Image.new("RGBA",img.size,(0,0,0,0))
    ImageDraw.Draw(l).rounded_rectangle([box[0],box[1]+dp(dy),box[2],box[3]+dp(dy)],
        radius=dp(r),fill=(10,60,60,alpha))
    img.alpha_composite(l.filter(ImageFilter.GaussianBlur(blur)))
def grad(img,box,r,c1=(11,110,122),c2=(20,184,166)):
    w,h=int(box[2]-box[0]),int(box[3]-box[1]); g=Image.new("RGB",(w,h)); px=g.load()
    for y in range(h):
        for x in range(0,w,4):
            t=(x/w+y/h)/2; col=tuple(int(c1[i]+(c2[i]-c1[i])*t) for i in range(3))
            for dx in range(4):
                if x+dx<w: px[x+dx,y]=col
    m=Image.new("L",(w,h),0); ImageDraw.Draw(m).rounded_rectangle([0,0,w,h],radius=dp(r),fill=255)
    img.paste(g,(int(box[0]),int(box[1])),m)
def text(d,xy,s,sz,c,b=False,anchor="la"): d.text(xy,s,font=font(sz,b),fill=c,anchor=anchor)
def lw(s=1.8): return max(2,int(dp(s)))
def ic_close(d,cx,cy,s,c):
    d.line([(cx-dp(s*.3),cy-dp(s*.3)),(cx+dp(s*.3),cy+dp(s*.3))],fill=c,width=lw(1.9))
    d.line([(cx+dp(s*.3),cy-dp(s*.3)),(cx-dp(s*.3),cy+dp(s*.3))],fill=c,width=lw(1.9))
def ic_cal(d,cx,cy,s,c):
    rr(d,[cx-dp(s*.4),cy-dp(s*.34),cx+dp(s*.4),cy+dp(s*.42)],3,outline=c,width=1.8)
    d.line([(cx-dp(s*.4),cy-dp(s*.08)),(cx+dp(s*.4),cy-dp(s*.08))],fill=c,width=lw())
    d.line([(cx-dp(s*.2),cy-dp(s*.48)),(cx-dp(s*.2),cy-dp(s*.2))],fill=c,width=lw())
    d.line([(cx+dp(s*.2),cy-dp(s*.48)),(cx+dp(s*.2),cy-dp(s*.2))],fill=c,width=lw())
def ic_clock(d,cx,cy,s,c):
    d.ellipse([cx-dp(s*.4),cy-dp(s*.4),cx+dp(s*.4),cy+dp(s*.4)],outline=c,width=lw())
    d.line([(cx,cy-dp(s*.22)),(cx,cy),(cx+dp(s*.18),cy+dp(s*.1))],fill=c,width=lw())
def ic_check(d,cx,cy,s,c):
    d.line([(cx-dp(s*.38),cy),(cx-dp(s*.1),cy+dp(s*.3)),(cx+dp(s*.42),cy-dp(s*.32))],
           fill=c,width=lw(2),joint="curve")
def chip(img,x,y,w,h,label,selected=False,sz=14):
    if selected:
        shadow(img,[dp(x),dp(y),dp(x+w),dp(y+h)],16,blur=10,alpha=60,dy=3)
        grad(img,[dp(x),dp(y),dp(x+w),dp(y+h)],16)
        d=ImageDraw.Draw(img); text(d,(dp(x+w/2),dp(y+h/2)),label,sz,WHITE,True,"mm")
    else:
        d=ImageDraw.Draw(img); rr(d,[dp(x),dp(y),dp(x+w),dp(y+h)],16,fill=SOFT2)
        text(d,(dp(x+w/2),dp(y+h/2)),label,sz,INK,False,"mm")
def chip_row(img,y,labels,selected,x0=38,total=284,h=42,gap=6,sz=14):
    n=len(labels); w=(total-gap*(n-1))/n
    for i,lab in enumerate(labels):
        chip(img,x0+i*(w+gap),y,w,h,lab,i==selected,sz)
def card(img,x,y,w,h):
    shadow(img,[dp(x),dp(y),dp(x+w),dp(y+h)],24,blur=16,alpha=30,dy=4)
    d=ImageDraw.Draw(img); rr(d,[dp(x),dp(y),dp(x+w),dp(y+h)],24,fill=WHITE)
def label(d,x,y,s): text(d,(dp(x),dp(y)),s,12.5,MUTED,True)
def divider(d,x,y,w): d.line([(dp(x),dp(y)),(dp(x+w),dp(y))],fill=LINE,width=max(1,int(dp(1))))
def sheet_base(img, top):
    d=ImageDraw.Draw(img)
    d.rectangle([0,0,W,H],fill=(90,105,103))
    shadow(img,[0,dp(top),W,H+dp(30)],28,blur=20,alpha=70,dy=-4)
    rr(d,[0,dp(top),W,H+dp(30)],28,fill=WHITE)
    rr(d,[dp(160),dp(top+12),dp(200),dp(top+17)],3,fill=LINE)
    return d
def confirm_row(img,y):
    chip(img,22,y,150,50,"取消",False,15)
    shadow(img,[dp(184),dp(y),dp(338),dp(y+50)],25,blur=12,alpha=70,dy=4)
    grad(img,[dp(184),dp(y),dp(338),dp(y+50)],25)
    d=ImageDraw.Draw(img); ic_check(d,dp(232),dp(y+25),18,WHITE)
    text(d,(dp(268),dp(y+25)),"确定",15.5,WHITE,True,"mm")

# ---------- create plan ----------
def preview_create():
    img=Image.new("RGBA",(W,H),BG+(255,)); d=ImageDraw.Draw(img)
    shadow(img,[dp(16),dp(16),dp(56),dp(56)],20,blur=10,alpha=36,dy=3)
    d=ImageDraw.Draw(img); d.ellipse([dp(16),dp(16),dp(56),dp(56)],fill=WHITE)
    ic_close(d,dp(36),dp(36),17,INK)
    text(d,(dp(70),dp(36)),"新建规划",21,INK,True,"lm")
    card(img,20,72,320,224); d=ImageDraw.Draw(img)
    label(d,40,92,"规划标题"); text(d,(dp(40),dp(122)),"写小说",17,INK,True)
    divider(d,38,152,284); label(d,40,166,"备注")
    text(d,(dp(40),dp(192)),"补充说明（可选）",15,FAINT)
    divider(d,38,218,284); label(d,40,224,"分类")
    # category chips inside card (x 38..322)
    chip_row(img,248,["生活","工作","学习"],2,x0=38,total=284,h=40,sz=13.5)
    # note: third row cut by card in real app scrolls; shrink card visual
    card(img,20,310,320,320); d=ImageDraw.Draw(img)
    label(d,40,328,"提醒时间（默认当前时间 +5 分钟）")
    rr(d,[dp(38),dp(354),dp(208),dp(406)],16,fill=SOFT2)
    ic_cal(d,dp(58),dp(380),18,TEAL); text(d,(dp(76),dp(380)),"12月29日 周二",15,INK,True,"lm")
    rr(d,[dp(218),dp(354),dp(322),dp(406)],16,fill=SOFT2)
    ic_clock(d,dp(238),dp(380),18,TEAL); text(d,(dp(256),dp(380)),"21:05",15,INK,True,"lm")
    divider(d,38,420,284); label(d,40,434,"重复")
    chip_row(img,458,["仅一次","每天","每2天","每3天"],3,x0=38,total=284,h=42,sz=13.5)
    chip_row(img,506,["每4天","每5天","每周","每月"],-1,x0=38,total=284,h=42,sz=13.5)
    chip(img,38,554,284,42,"自定义…",False,13.5)
    d=ImageDraw.Draw(img)
    text(d,(dp(42),dp(612)),"当前：每 3 天提醒一次",13,MUTED)
    card(img,20,644,320,104); d=ImageDraw.Draw(img)
    label(d,40,662,"提前提醒")
    chip_row(img,686,["不提前","5 分钟","10 分钟","30 分钟","1 小时"],0,x0=38,total=284,h=40,sz=12)
    d=ImageDraw.Draw(img); label(d,40,728,"晚点提醒间隔（向下滚动）")
    shadow(img,[dp(20),dp(764),dp(340),dp(820)],28,blur=14,alpha=70,dy=5)
    grad(img,[dp(20),dp(764),dp(340),dp(820)],28)
    d=ImageDraw.Draw(img); ic_check(d,dp(140),dp(792),19,WHITE)
    text(d,(dp(188),dp(792)),"保存规划",16.5,WHITE,True,"mm")
    img.convert("RGB").save(os.path.join(OUT,"preview-create.png"))

# ---------- date sheet ----------
def preview_date():
    img=Image.new("RGBA",(W,H),BG+(255,))
    d=sheet_base(img,150)
    text(d,(dp(26),dp(196)),"选择日期",19,INK,True)
    text(d,(dp(26),dp(228)),"2026年12月29日 · 周二（今天）",14,DEEP,True)
    chip_row(img,252,["今天","明天","后天","下周"],0,x0=22,total=316,h=42,sz=13.5)
    d=ImageDraw.Draw(img)
    rr(d,[dp(22),dp(308),dp(60),dp(346)],18,fill=SOFT2)
    text(d,(dp(41),dp(327)),"‹",20,DEEP,True,"mm")
    rr(d,[dp(68),dp(308),dp(292),dp(346)],16,fill=SOFT2)
    text(d,(dp(172),dp(327)),"2026年12月",18,INK,True,"mm")
    d.polygon([(dp(232),dp(322)),(dp(244),dp(322)),(dp(238),dp(332))],fill=TEAL)
    rr(d,[dp(300),dp(308),dp(338),dp(346)],18,fill=SOFT2)
    text(d,(dp(319),dp(327)),"›",20,DEEP,True,"mm")
    wk=["一","二","三","四","五","六","日"]
    for i,s in enumerate(wk):
        text(d,(dp(45+i*45),dp(372)),s,12,RED if i>=5 else FAINT,True,"mm")
    # Dec 2026: 1st is Tuesday; grid starts Mon Nov 30
    days=[30]+list(range(1,32))+list(range(1,11))
    for idx,day in enumerate(days[:42]):
        r,c=divmod(idx,7); cx=45+c*45; cy=408+r*48
        in_month=1<=idx<=31; selected=(day==29 and in_month); today=selected
        if selected:
            shadow(img,[dp(cx-21),dp(cy-21),dp(cx+21),dp(cy+21)],21,blur=10,alpha=70,dy=3)
            grad(img,[dp(cx-21),dp(cy-21),dp(cx+21),dp(cy+21)],21)
            d=ImageDraw.Draw(img); text(d,(dp(cx),dp(cy)),str(day),15,WHITE,True,"mm")
        else:
            d=ImageDraw.Draw(img)
            text(d,(dp(cx),dp(cy)),str(day),15,INK if in_month else FAINT,False,"mm")
    d=ImageDraw.Draw(img)
    text(d,(dp(180),dp(712)),"左右滑动切换月份 · 点年月选 2000–2100",12.5,FAINT,False,"mm")
    confirm_row(img,742)
    img.convert("RGB").save(os.path.join(OUT,"preview-date-picker.png"))

# ---------- time wheel sheet ----------
def preview_time():
    img=Image.new("RGBA",(W,H),BG+(255,))
    d=sheet_base(img,210)
    text(d,(dp(26),dp(256)),"选择时间",19,INK,True)
    text(d,(dp(180),dp(296)),"今天 12月29日 周二 21:05 提醒",15,DEEP,True,"mm")
    chip_row(img,322,["+5分钟","+30分钟","+1小时"],0,x0=22,total=316,h=42,sz=13.5)
    chip_row(img,370,["今晚20:00","明早9:00"],-1,x0=22,total=316,h=42,sz=13.5)
    d=ImageDraw.Draw(img)
    # center band
    rr(d,[dp(28),dp(530),dp(332),dp(582)],18,fill=SOFT)
    d.line([(dp(38),dp(530)),(dp(322),dp(530))],fill=LINE,width=max(1,int(dp(1))))
    d.line([(dp(38),dp(582)),(dp(322),dp(582))],fill=LINE,width=max(1,int(dp(1))))
    hours=["19","20","21","22","23"]; minutes=["03","04","05","06","07"]
    for i,(h,m) in enumerate(zip(hours,minutes)):
        cy=460+i*48; center=(i==2)
        sz=29 if center else (23 if abs(i-2)==1 else 20)
        col=INK if center else (MUTED if abs(i-2)==1 else FAINT)
        text(d,(dp(105),dp(cy)),h,sz,col,center,"mm")
        text(d,(dp(255),dp(cy)),m,sz,col,center,"mm")
    text(d,(dp(180),dp(556)),":",26,INK,True,"mm")
    text(d,(dp(180),dp(716)),"上下滑动滚轮选择，松手自动吸附",12.5,FAINT,False,"mm")
    confirm_row(img,742)
    img.convert("RGB").save(os.path.join(OUT,"preview-time-picker.png"))

# ---------- custom repeat sheet ----------
def preview_repeat():
    img=Image.new("RGBA",(W,H),BG+(255,))
    d=sheet_base(img,300)
    text(d,(dp(26),dp(346)),"自定义重复",19,INK,True)
    text(d,(dp(26),dp(376)),"选一种适合你的节奏",13,MUTED)
    chip_row(img,402,["每N天","每周","每月"],0,x0=22,total=316,h=44,sz=14.5)
    d=ImageDraw.Draw(img)
    text(d,(dp(92),dp(502)),"每",16,INK,False,"mm")
    rr(d,[dp(118),dp(478),dp(156),dp(516)],19,fill=SOFT)
    text(d,(dp(137),dp(497)),"−",19,DEEP,True,"mm")
    text(d,(dp(188),dp(500)),"10",26,DEEP,True,"mm")
    rr(d,[dp(220),dp(478),dp(258),dp(516)],19,fill=SOFT)
    text(d,(dp(239),dp(497)),"＋",19,DEEP,True,"mm")
    text(d,(dp(298),dp(502)),"天提醒一次",16,INK,False,"mm")
    chip_row(img,540,["6天","7天","10天","14天","30天"],2,x0=22,total=316,h=42,sz=13.5)
    d=ImageDraw.Draw(img)
    rr(d,[dp(22),dp(598),dp(338),dp(650)],16,fill=SOFT2)
    text(d,(dp(38),dp(624)),"自定义天数，如 10",15,FAINT,False,"lm")
    text(d,(dp(26),dp(688)),"也可以切到「每周」选星期，或「每月」同一天",13,MUTED)
    confirm_row(img,742)
    img.convert("RGB").save(os.path.join(OUT,"preview-repeat-custom.png"))

if __name__=="__main__":
    os.makedirs(OUT,exist_ok=True)
    preview_create(); preview_date(); preview_time(); preview_repeat()
    print("previews done")
