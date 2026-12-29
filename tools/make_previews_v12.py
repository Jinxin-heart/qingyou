#!/usr/bin/env python3
"""v1.2 design previews (program-rendered, NOT device screenshots)."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os, calendar as calmod
S=2.5; W,H=int(360*S),int(860*S)
OUT=os.path.expanduser("~/workspace/your_files/qingyouji")
TEAL=(14,124,134); DEEP=(10,90,99); BRIGHT=(18,165,148); BG=(243,248,247)
INK=(28,46,44); MUTED=(110,131,128); FAINT=(157,179,175); SOFT=(227,242,240)
SOFT2=(239,247,245); LINE=(225,236,234); WHITE=(255,255,255)
AMBER=(224,138,30); AMBER_SOFT=(255,241,222); GREEN=(31,169,122); GREEN_SOFT=(224,245,236)
RED=(216,84,74); RED_SOFT=(252,234,232)
REG="/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
BOLD="/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
SERIF="/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc"
def font(sz,b=False,serif=False): return ImageFont.truetype(SERIF if serif else (BOLD if b else REG),int(sz*S))
def dp(v): return v*S
def rr(d,box,r,fill=None,outline=None,width=1): d.rounded_rectangle(box,radius=dp(r),fill=fill,outline=outline,width=int(width*S))
def shadow(img,box,r,blur=14,alpha=40,dy=5):
    l=Image.new("RGBA",img.size,(0,0,0,0)); ImageDraw.Draw(l).rounded_rectangle([box[0],box[1]+dp(dy),box[2],box[3]+dp(dy)],radius=dp(r),fill=(10,60,60,alpha))
    img.alpha_composite(l.filter(ImageFilter.GaussianBlur(blur)))
def grad(img,box,r,c1,c2):
    w,h=int(box[2]-box[0]),int(box[3]-box[1]); g=Image.new("RGB",(w,h)); px=g.load()
    for y in range(h):
        for x in range(0,w,4):
            t=(x/w+y/h)/2; col=tuple(int(c1[i]+(c2[i]-c1[i])*t) for i in range(3))
            for dx in range(4):
                if x+dx<w: px[x+dx,y]=col
    m=Image.new("L",(w,h),0); ImageDraw.Draw(m).rounded_rectangle([0,0,w,h],radius=dp(r),fill=255)
    img.paste(g,(int(box[0]),int(box[1])),m)
def text(d,xy,s,sz,c,b=False,anchor="la",serif=False): d.text(xy,s,font=font(sz,b,serif),fill=c,anchor=anchor)
def lw(s=1.8): return max(2,int(dp(s)))
def ic_sun(d,cx,cy,s,c):
    d.ellipse([cx-dp(s*.22),cy-dp(s*.22),cx+dp(s*.22),cy+dp(s*.22)],outline=c,width=lw())
    for a in range(0,360,45):
        t=math.radians(a); d.line([(cx+math.cos(t)*dp(s*.34),cy+math.sin(t)*dp(s*.34)),(cx+math.cos(t)*dp(s*.46),cy+math.sin(t)*dp(s*.46))],fill=c,width=lw())
def ic_cal(d,cx,cy,s,c):
    rr(d,[cx-dp(s*.4),cy-dp(s*.34),cx+dp(s*.4),cy+dp(s*.42)],3,outline=c,width=1.8)
    d.line([(cx-dp(s*.4),cy-dp(s*.08)),(cx+dp(s*.4),cy-dp(s*.08))],fill=c,width=lw())
    d.line([(cx-dp(s*.2),cy-dp(s*.48)),(cx-dp(s*.2),cy-dp(s*.2))],fill=c,width=lw())
    d.line([(cx+dp(s*.2),cy-dp(s*.48)),(cx+dp(s*.2),cy-dp(s*.2))],fill=c,width=lw())
def ic_clock(d,cx,cy,s,c):
    d.ellipse([cx-dp(s*.4),cy-dp(s*.4),cx+dp(s*.4),cy+dp(s*.4)],outline=c,width=lw())
    d.line([(cx,cy-dp(s*.22)),(cx,cy),(cx+dp(s*.18),cy+dp(s*.1))],fill=c,width=lw())
def ic_sliders(d,cx,cy,s,c):
    for dy,kx in ((-0.28,0.18),(0,-0.15),(0.28,0.22)):
        d.line([(cx-dp(s*.42),cy+dp(s*dy)),(cx+dp(s*.42),cy+dp(s*dy))],fill=c,width=lw())
        d.ellipse([cx+dp(s*kx)-dp(4),cy+dp(s*dy)-dp(4),cx+dp(s*kx)+dp(4),cy+dp(s*dy)+dp(4)],fill=WHITE,outline=c,width=lw())
def ic_plus(d,cx,cy,s,c):
    d.line([(cx,cy-dp(s*.4)),(cx,cy+dp(s*.4))],fill=c,width=lw(2.2))
    d.line([(cx-dp(s*.4),cy),(cx+dp(s*.4),cy)],fill=c,width=lw(2.2))
def ic_check(d,cx,cy,s,c):
    d.line([(cx-dp(s*.38),cy),(cx-dp(s*.1),cy+dp(s*.3)),(cx+dp(s*.42),cy-dp(s*.32))],fill=c,width=lw(2),joint="curve")
def ic_close(d,cx,cy,s,c):
    d.line([(cx-dp(s*.3),cy-dp(s*.3)),(cx+dp(s*.3),cy+dp(s*.3))],fill=c,width=lw(1.9))
    d.line([(cx+dp(s*.3),cy-dp(s*.3)),(cx-dp(s*.3),cy+dp(s*.3))],fill=c,width=lw(1.9))
def ic_search(d,cx,cy,s,c):
    d.ellipse([cx-dp(s*.38),cy-dp(s*.38),cx+dp(s*.2),cy+dp(s*.2)],outline=c,width=lw(2))
    d.line([(cx+dp(s*.14),cy+dp(s*.14)),(cx+dp(s*.42),cy+dp(s*.42))],fill=c,width=lw(2))
def ic_drop(d,cx,cy,s,c):
    pts=[]
    for a in range(0,360,6):
        t=math.radians(a); pts.append((cx+math.sin(t)*dp(s*.34),cy-math.cos(t)*dp(s*.42)+math.sin(t)**2*dp(s*.12)))
    d.line(pts+[pts[0]],fill=c,width=lw(1.7),joint="curve")
def ic_act(d,cx,cy,s,c):
    pts=[(cx-dp(s*.45),cy),(cx-dp(s*.18),cy),(cx-dp(s*.05),cy-dp(s*.38)),(cx+dp(s*.12),cy+dp(s*.38)),(cx+dp(s*.25),cy),(cx+dp(s*.45),cy)]
    d.line(pts,fill=c,width=lw(),joint="curve")
def ic_eye(d,cx,cy,s,c):
    d.arc([cx-dp(s*.45),cy-dp(s*.3),cx+dp(s*.45),cy+dp(s*.3)],180,360,fill=c,width=lw(1.7))
    d.arc([cx-dp(s*.45),cy-dp(s*.3),cx+dp(s*.45),cy+dp(s*.3)],0,180,fill=c,width=lw(1.7))
    d.ellipse([cx-dp(s*.14),cy-dp(s*.14),cx+dp(s*.14),cy+dp(s*.14)],outline=c,width=lw(1.7))
def ic_bell(d,cx,cy,s,c):
    d.arc([cx-dp(s*.34),cy-dp(s*.4),cx+dp(s*.34),cy+dp(s*.28)],180,360,fill=c,width=lw())
    d.line([(cx-dp(s*.34),cy-dp(s*.06)),(cx-dp(s*.34),cy+dp(s*.24)),(cx+dp(s*.34),cy+dp(s*.24)),(cx+dp(s*.34),cy-dp(s*.06))],fill=c,width=lw())
    d.ellipse([cx-dp(2.5),cy+dp(s*.3),cx+dp(2.5),cy+dp(s*.3)+dp(5)],fill=c)
def chip(d,x,y,label,bg,fg,sz=11.5):
    w=d.textlength(label,font=font(sz,True))+dp(18); rr(d,[x,y,x+w,y+dp(24)],12,fill=bg)
    text(d,(x+w/2,y+dp(12)),label,sz,fg,True,anchor="mm"); return w
def header(img):
    shadow(img,[dp(20),dp(18),dp(62),dp(60)],13,blur=10,alpha=50,dy=4)
    grad(img,[dp(20),dp(18),dp(62),dp(60)],13,(11,110,122),(20,184,166)); d=ImageDraw.Draw(img)
    text(d,(dp(41),dp(40)),"青",19,WHITE,True,anchor="mm",serif=True)
    text(d,(dp(74),dp(24)),"青悠记",19,INK,True); text(d,(dp(74),dp(50)),"2026年12月29日 · 周二",12.5,MUTED)
    shadow(img,[W-dp(64),dp(18),W-dp(20),dp(62)],22,blur=10,alpha=40,dy=4); d=ImageDraw.Draw(img)
    rr(d,[W-dp(64),dp(18),W-dp(20),dp(62)],22,fill=WHITE); ic_search(d,W-dp(42),dp(40),20,TEAL)
def bottom_nav(img,active):
    bar=[dp(16),H-dp(102),W-dp(16),H-dp(14)]; shadow(img,bar,32,blur=18,alpha=46,dy=6); d=ImageDraw.Draw(img)
    rr(d,bar,32,fill=WHITE)
    items=[(ic_sun,"今日"),(ic_cal,"日历"),None,(ic_clock,"短时"),(ic_sliders,"设置")]
    slot=(bar[2]-bar[0])/5
    for i,it in enumerate(items):
        if it is None: continue
        icon,label=it; cx=bar[0]+slot*(i+0.5); col=TEAL if label==active else FAINT
        icon(d,cx,bar[1]+dp(30),23,col); text(d,(cx,bar[1]+dp(58)),label,11.5,col,label==active,anchor="mm")
    cx,cy=W/2,H-dp(102)+dp(14)
    shadow(img,[cx-dp(31),cy-dp(31),cx+dp(31),cy+dp(31)],31,blur=16,alpha=70,dy=6)
    grad(img,[cx-dp(31),cy-dp(31),cx+dp(31),cy+dp(31)],31,(11,124,134),(18,181,165)); d=ImageDraw.Draw(img)
    ic_plus(d,cx,cy,26,WHITE); text(d,(cx,cy+dp(46)),"新建",11.5,TEAL,True,anchor="mm")
def plan_card(img,y,time_s,day,title_s,chips,snooze,skip_label="今日不做"):
    h=dp(112); box=[dp(20),y,W-dp(20),y+h]; shadow(img,box,22,blur=12,alpha=34,dy=4); d=ImageDraw.Draw(img)
    rr(d,box,22,fill=WHITE)
    text(d,(dp(49),y+dp(28)),time_s,16,DEEP,True,anchor="mm"); text(d,(dp(49),y+dp(49)),day,11.5,FAINT,anchor="mm")
    d.line([(dp(82),y+dp(16)),(dp(82),y+dp(64))],fill=LINE,width=int(dp(1)))
    text(d,(dp(96),y+dp(16)),title_s,16,INK,True); text(d,(W-dp(44),y+dp(22)),"···",18,FAINT,True,anchor="mm")
    cx=dp(96)
    for label,bg,fg in chips: cx+=chip(d,cx,y+dp(42),label,bg,fg)+dp(6)
    ay=y+h-dp(44); bw=(W-dp(76))/3
    grad(img,[dp(38),ay,dp(38)+bw,ay+dp(36)],18,(11,124,134),(18,165,148)); d=ImageDraw.Draw(img)
    ic_check(d,dp(38)+bw/2-dp(14),ay+dp(18),14,WHITE); text(d,(dp(38)+bw/2+dp(2),ay+dp(18)),"做",14,WHITE,True,anchor="lm")
    for i,label in enumerate(["晚点做·"+snooze+"分",skip_label]):
        x=dp(38)+(bw+dp(10))*(i+1); rr(d,[x,ay,x+bw,ay+dp(36)],18,fill=SOFT2)
        text(d,(x+bw/2,ay+dp(18)),label,13.5,DEEP,True,anchor="mm")
    return y+h+dp(12)
def today():
    img=Image.new("RGBA",(W,H),BG+(255,)); header(img); d=ImageDraw.Draw(img)
    text(d,(dp(22),dp(76)),"晚上好，jin",25,INK,True); text(d,(dp(22),dp(112)),"今天还有 2 件事等着你",14,MUTED)
    hero=[dp(20),dp(140),W-dp(20),dp(232)]; shadow(img,hero,24,blur=16,alpha=60,dy=6)
    grad(img,hero,24,(10,107,118),(18,181,165)); d=ImageDraw.Draw(img)
    text(d,(dp(40),dp(158)),"已完成 1 / 4 · 今日不做 1",18,WHITE,True)
    text(d,(dp(40),dp(188)),"下一条 21:00 · 写小说",13,(215,242,238))
    text(d,(W-dp(40),dp(174)),"25%",25,WHITE,True,anchor="rm")
    rr(d,[dp(40),dp(212),W-dp(40),dp(220)],4,fill=(120,205,198)); rr(d,[dp(40),dp(212),dp(40)+(W-dp(80))/4,dp(220)],4,fill=WHITE)
    text(d,(dp(22),dp(246)),"短时提醒",17,INK,True)
    chips=[(ic_drop,"喝水","30 分钟"),(ic_act,"活动","1 小时"),(ic_eye,"护眼","2 小时"),(ic_clock,"自定义","任意时长")]
    cw=(W-dp(40)-dp(24))/4
    for i,(icon,label,sub) in enumerate(chips):
        x=dp(20)+i*(cw+dp(8)); box=[x,dp(276),x+cw,dp(356)]
        shadow(img,box,20,blur=10,alpha=30,dy=3); d=ImageDraw.Draw(img); rr(d,box,20,fill=WHITE)
        d.ellipse([x+cw/2-dp(19),dp(288),x+cw/2+dp(19),dp(326)],fill=SOFT); icon(d,x+cw/2,dp(307),19,TEAL)
        text(d,(x+cw/2,dp(334)),label,13.5,INK,True,anchor="mm"); text(d,(x+cw/2,dp(350)),sub,11,MUTED,anchor="mm")
    text(d,(dp(22),dp(372)),"接下来",17,INK,True)
    w=d.textlength("查看全部规划 ›",font=font(13.5,True))+dp(24)
    rr(d,[W-dp(20)-w,dp(368),W-dp(20),dp(398)],15,fill=SOFT2)
    text(d,(W-dp(20)-w/2,dp(383)),"查看全部规划 ›",13.5,TEAL,True,anchor="mm")
    y=plan_card(img,dp(408),"21:00","今天","写小说",[("写小说",SOFT,DEEP),("每天",SOFT2,MUTED),("晚点30分钟",SOFT2,MUTED)],"30")
    y=plan_card(img,y,"22:30","今天","睡前复盘",[("生活",SOFT,DEEP),("每天",SOFT2,MUTED),("晚点10分钟",SOFT2,MUTED)],"10")
    d=ImageDraw.Draw(img); text(d,(dp(22),y+dp(2)),"今天之后（今日不足 5 条，已补齐）",12.5,FAINT,True)
    y=plan_card(img,y+dp(26),"09:00","明天","晨间运动",[("健康",SOFT,DEEP),("每隔3天",SOFT2,MUTED)],"15",skip_label="跳过这次")
    bottom_nav(img,"今日"); img.convert("RGB").save(os.path.join(OUT,"preview-today.png")); print("today")
def calendar():
    img=Image.new("RGBA",(W,H),BG+(255,)); header(img); d=ImageDraw.Draw(img)
    text(d,(dp(22),dp(76)),"日历",28,INK,True); text(d,(dp(22),dp(116)),"左右滑动切换月份，点年月可快速跳转",13.5,MUTED)
    card=[dp(20),dp(148),W-dp(20),dp(574)]; shadow(img,card,24,blur=14,alpha=36,dy=5); d=ImageDraw.Draw(img); rr(d,card,24,fill=WHITE)
    text(d,(dp(52),dp(182)),"‹",24,DEEP,True,anchor="mm"); text(d,(W-dp(52),dp(182)),"›",24,DEEP,True,anchor="mm")
    rr(d,[dp(86),dp(162),W-dp(86),dp(202)],16,fill=SOFT2)
    text(d,(W/2-dp(8),dp(182)),"2026年12月",18,INK,True,anchor="mm")
    d.polygon([(W/2+dp(62),dp(177)),(W/2+dp(74),dp(177)),(W/2+dp(68),dp(187))],fill=TEAL)
    for i,label in enumerate(["回到今天","跳转日期"]):
        x=dp(78)+i*dp(112); rr(d,[x,dp(214),x+dp(96),dp(246)],16,fill=SOFT2)
        text(d,(x+dp(48),dp(230)),label,13,DEEP,True,anchor="mm")
    wk=["一","二","三","四","五","六","日"]; gw=(W-dp(72))/7
    for i,w_ in enumerate(wk):
        text(d,(dp(36)+gw*(i+0.5),dp(264)),w_,12,RED if i>=5 else FAINT,True,anchor="mm")
    # Dec 2026: Dec 1 = Tuesday; grid from Nov 30
    days=[(30,False)]+[(d_,True) for d_ in range(1,32)]+[(d_,False) for d_ in range(1,11)]
    dots={5:[GREEN],12:[GREEN,FAINT],20:[RED],29:[BRIGHT],30:[BRIGHT],31:[AMBER]}
    for idx,(day,inm) in enumerate(days[:42]):
        r,c=divmod(idx,7); cx=dp(36)+gw*(c+0.5); cy=dp(292)+r*dp(40)
        if inm and day==29:
            grad(img,[cx-dp(21),cy-dp(21),cx+dp(21),cy+dp(21)],21,(11,124,134),(18,181,165)); d=ImageDraw.Draw(img)
            text(d,(cx,cy-dp(3)),str(day),15,WHITE,True,anchor="mm")
        else:
            text(d,(cx,cy-dp(3)),str(day),15,INK if inm else FAINT,False,anchor="mm")
        if inm and day in dots:
            cols=dots[day]
            for j,col in enumerate(cols):
                x=cx+(j-(len(cols)-1)/2)*dp(9)
                d.ellipse([x-dp(2.5),cy+dp(11),x+dp(2.5),cy+dp(16)],fill=WHITE if day==29 else col)
    ly=dp(292)+6*dp(40)+dp(4)
    for i,(col,label) in enumerate([(GREEN,"已完成"),(BRIGHT,"待完成"),(RED,"已逾期"),(FAINT,"今日不做")]):
        x=dp(52)+i*dp(72); d.ellipse([x,ly,x+dp(7),ly+dp(7)],fill=col)
        text(d,(x+dp(12),ly+dp(4)),label,11.5,MUTED,anchor="lm")
    # day detail
    text(d,(dp(22),dp(590)),"12月29日 · 周二",17,INK,True)
    w=d.textlength("＋ 添加规划",font=font(13.5,True))+dp(24)
    rr(d,[W-dp(20)-w,dp(586),W-dp(20),dp(616)],15,fill=SOFT2)
    text(d,(W-dp(20)-w/2,dp(601)),"＋ 添加规划",13.5,TEAL,True,anchor="mm")
    rows=[("晨间阅读","学习 · 计划 07:30 · 完成于 07:42","已完成",GREEN,GREEN_SOFT,False),
          ("整理房间","生活 · 计划 12月29日 15:00 · 今日不做","今日不做",FAINT,SOFT2,True),
          ("写小说","写小说 · 21:00 · 每天 · 待完成","待做",DEEP,SOFT,False)]
    y=dp(626)
    for title,sub,chip_s,fg,bg,skipped in rows:
        box=[dp(20),y,W-dp(20),y+dp(72)]; shadow(img,box,20,blur=10,alpha=30,dy=3); d=ImageDraw.Draw(img); rr(d,box,20,fill=WHITE)
        d.ellipse([dp(36),y+dp(16),dp(76),y+dp(56)],fill=bg)
        (ic_close if skipped else ic_check)(d,dp(56),y+dp(36),18,fg)
        text(d,(dp(90),y+dp(14)),title,15,MUTED if skipped else INK,True)
        if skipped: d.line([(dp(90),y+dp(25)),(dp(90)+d.textlength(title,font=font(15,True)),y+dp(25))],fill=MUTED,width=2)
        text(d,(dp(90),y+dp(42)),sub,12,MUTED)
        cw2=chip(d,0,-100,chip_s,bg,fg)  # measure hack offscreen
        chip(d,W-dp(36)-cw2,y+dp(24),chip_s,bg,fg)
        y+=dp(84)
    bottom_nav(img,"日历"); img.convert("RGB").save(os.path.join(OUT,"preview-calendar.png")); print("calendar")
    # year/month picker sheet preview (separate file not required; overlay version)
    img2=img.copy(); d=ImageDraw.Draw(img2)
    d.rectangle([0,0,W,H],fill=(20,40,40,90))
    sheet=[0,dp(430),W,H]; rr(d,sheet,28,fill=WHITE)
    rr(d,[W/2-dp(20),dp(444),W/2+dp(20),dp(449)],3,fill=LINE)
    text(d,(dp(24),dp(462)),"选择年月",17,INK,True)
    text(d,(W/2,dp(506)),"‹   2026 年   ›",19,INK,True,anchor="mm")
    years=[2024,2025,2026,2027,2028]; cw3=(W-dp(48)-dp(32))/5
    for i,yr in enumerate(years):
        x=dp(24)+i*(cw3+dp(8))
        if yr==2026:
            grad(img2,[x,dp(540),x+cw3,dp(580)],14,(11,124,134),(18,165,148)); d=ImageDraw.Draw(img2)
            text(d,(x+cw3/2,dp(560)),str(yr),14,WHITE,True,anchor="mm")
        else:
            rr(d,[x,dp(540),x+cw3,dp(580)],14,fill=SOFT2); text(d,(x+cw3/2,dp(560)),str(yr),14,INK,anchor="mm")
    mw=(W-dp(48)-dp(16))/3
    for m in range(1,13):
        r,c=divmod(m-1,3); x=dp(24)+c*(mw+dp(8)); y=dp(596)+r*dp(56)
        if m==12:
            grad(img2,[x,y,x+mw,y+dp(48)],16,(11,124,134),(18,181,165)); d=ImageDraw.Draw(img2)
            text(d,(x+mw/2,y+dp(24)),"12月",15,WHITE,True,anchor="mm")
        else:
            rr(d,[x,y,x+mw,y+dp(48)],16,fill=SOFT2); text(d,(x+mw/2,y+dp(24)),str(m)+"月",15,INK,anchor="mm")
    img2.convert("RGB").save(os.path.join(OUT,"preview-calendar-picker.png")); print("picker")
def toggle(d,x,y,on=True):
    rr(d,[x,y,x+dp(52),y+dp(30)],15,fill=BRIGHT if on else LINE)
    kx=x+dp(52)-dp(27) if on else x+dp(3)
    d.ellipse([kx,y+dp(3),kx+dp(24),y+dp(27)],fill=WHITE)
def settings():
    img=Image.new("RGBA",(W,H),BG+(255,)); header(img); d=ImageDraw.Draw(img)
    text(d,(dp(22),dp(76)),"设置",28,INK,True); text(d,(dp(22),dp(116)),"提醒、外观、权限与数据都在这里",13.5,MUTED)
    y=dp(148)
    groups=[
      ("提醒",[(ic_bell,(14,124,134),"提醒声音","到点播放提示音","toggle"),
               (ic_act,(224,138,30),"震动","弹窗时震动提醒","toggle"),
               (ic_bell,(91,91,214),"全屏弹窗提醒","锁屏弹窗，需手动选择","toggle"),
               (ic_clock,(216,110,40),"新建任务默认晚点间隔","每条任务可单独改","30 分钟 ›"),
               (ic_clock,(18,165,148),"新建规划默认提前提醒","","不提前 ›")]),
      ("外观",[(ic_sun,(70,80,90),"深色模式","","跟随系统 ›"),
               (ic_drop,(14,124,134),"主题色","","dots"),
               (ic_cal,(31,169,122),"每周第一天","","周一 ›")]),
      ("权限",[(ic_bell,(31,169,122),"通知权限","","已允许"),
               (ic_clock,(14,124,134),"精确闹钟","","已允许"),
               (ic_bell,(91,91,214),"全屏弹窗","","已允许")]),
      ("数据",[(ic_act,(14,124,134),"导出备份","保存为 JSON 文件","›"),
               (ic_act,(224,138,30),"导入备份","从备份恢复","›"),
               (ic_close,(216,84,74),"清除历史记录","只清历史，不删规划","›")]),
    ]
    for gname,rows in groups:
        text(d,(dp(24),y),gname,13,MUTED,True); y+=dp(24)
        box=[dp(20),y,W-dp(20),y+dp(58)*len(rows)]; shadow(img,box,22,blur=12,alpha=32,dy=4); d=ImageDraw.Draw(img); rr(d,box,22,fill=WHITE)
        for i,(icon,color,title,sub,val) in enumerate(rows):
            ry=y+i*dp(58)
            rr(d,[dp(36),ry+dp(11),dp(72),ry+dp(47)],11,fill=color); icon(d,dp(54),ry+dp(29),20,WHITE)
            text(d,(dp(86),ry+(dp(10) if sub else dp(19))),title,15,INK,False)
            if sub: text(d,(dp(86),ry+dp(34)),sub,11.5,MUTED)
            if val=="toggle": toggle(d,W-dp(88),ry+dp(14),True)
            elif val=="dots":
                for j,c in enumerate([(14,124,134),(40,110,220),(130,90,220),(230,140,40),(220,80,110)]):
                    x=W-dp(150)+j*dp(26); d.ellipse([x,ry+dp(19),x+dp(20),ry+dp(39)],fill=c)
                    if j==0: d.ellipse([x-dp(3),ry+dp(16),x+dp(23),ry+dp(42)],outline=c,width=2)
            elif val in ("已允许",):
                chip(d,W-dp(36)-dp(64),ry+dp(17),val,GREEN_SOFT,GREEN)
            else:
                text(d,(W-dp(36),ry+dp(29)),val,13.5,MUTED,anchor="rm")
            if i<len(rows)-1: d.line([(dp(86),ry+dp(58)),(W-dp(36),ry+dp(58))],fill=LINE,width=int(dp(1)))
        y+=dp(58)*len(rows)+dp(22)
    bottom_nav(img,"设置"); img.convert("RGB").save(os.path.join(OUT,"preview-settings.png")); print("settings")
if __name__=="__main__":
    os.makedirs(OUT,exist_ok=True); today(); calendar(); settings()
