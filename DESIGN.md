# 青悠记设计系统（v2.9 重构，v3.0 提亮）

Reading: 个人规划提醒 App，单人高频使用，Android 原生；iOS 式安静系统感 + 青色身份色。参考 Apple HIG、iOS 设置/提醒事项/日历/时钟、Things 3（留白与排版分级）、Telegram（设置分组行）。Boldness 只花在今日英雄卡，其余安静。

## 设计令牌
- 颜色（HIG 系统色）：浅色 BG #F2F2F7（secondarySystemBackground）、卡 #FFFFFF、INK #1D1D1F、MUTED #636366、FAINT #8E8E93、SOFT2 #E9E9EB（systemGray5 填充）、LINE rgba(60,60,67,.2) 分隔线；深色 BG #000000、卡 #1C1C1E、SOFT2 #2C2C2E、INK #FFFFFF、MUTED #AEAEB2、分隔线 rgba(84,84,88,.4)。单一强调色青（用户可换 accent），SOFT=强调色 12% 透明。禁止青色染色表面。
- 字阶（SF Pro）：LargeTitle 34 / Title1 28 / Title2 22 / Title3 20 / Headline·Body 17 / Callout 16 / Subhead 15 / Footnote 13 / Caption 12 / Caption2 11；计时时钟 48 例外。`tv()` 吸附档位，大标题负字距。字体大小设置可调。
- 间距：4/8 网格；页面边距 16，卡内边距 16，分组标题（Footnote 次级色）上 24 下 8 左缩进 16。
- 圆角：卡片 16、按钮/chip 10–12、输入 10、sheet 20、底栏 28、图标方块 8、英雄卡 20。嵌套同心。
- 阴影：极轻。卡片 elevation 0 + hairline 分隔线描边；底栏 elevation 4；英雄卡 0。
- 图标：线性统一 strokeWidth 1.8、round cap/join；侧边栏/设置行用 iOS 设置式彩色圆角方图标（30dp、r8、白图标 17）+ 标题 17 + 副标题 Footnote + chevron。
- 底栏：Liquid Glass 近似——半透明白 85%/深色 80% + hairline 描边（无依赖真模糊，如实说明）；选中药丸强调色 12%。
- 触控 ≥44/48dp；状态不只靠颜色（打勾/删除线/标签）。

## 组件
- 顶栏：纯文字导航栏（菜单图标+应用名 17 semibold+日期 Footnote），无 logo 色块。
- 子页头：纯 chevron 返回（强调色）+ Title1 大标题 + Footnote 副标题。
- 分组列表：inset grouped 白卡（r16）+ 行内分隔线左缩进对齐文本（45dp）。
- 按钮：主按钮纯色强调色 r12 无渐变无阴影；次按钮灰填充。chip 选中纯色、未选灰填充。
- 输入：灰填充 r10 内边距 12。
- Sheet：限高 72% 内滚动、关闭钮、点外部/下滑手柄关闭、iOS ease 曲线。
- 分区导航：侧边栏点分区只换底栏+高亮、抽屉不关、页面不跳；点子模块才跳页。

## 动效
iOS cubic-bezier(.32,.72,0,1)，220–360ms，动画速度可调；页面方向感转场、卡片错峰入场、按压缩放。

## 平台
Android 系统返回/边缘滑开抽屉/底部面板；深色一等公民；横屏限宽。

- v3.0：英雄卡浅青洗色渐变（tint 强调色 66–82% 向白）+ 深色文字，配色整体浅、清透，不要深色大块；时间条任务点：完成=青色实心打勾、跳过=灰空心、逾期=红、下一件=大圆环、后续=白点青环，带「现在」指示。侧边栏顶部固定五段：全部/规划/记录/文学/设置，点分区过滤列表。

- 大气留白（v3.0）：页面边距 20、抽屉边距 20/行高 ≥60/组间距 28、五段控件高 48；宁可少放，不臃肿紧缩。
