# 青悠记 HANDOFF — 新接手者（人或 AI agent）先读这份

> 目的：即使原开发者/原 agent 的记忆全部丢失，clone 本仓库后读完本文 +
> `README.md` + `CHANGELOG.md` + `DESIGN.md`，即可继续开发、构建、发版。
> 最后更新：v4.5（2026-12-30，versionCode 32）。

## 1. 这是什么

- **青悠记**：单人用的本地优先安卓规划提醒 App，包名 `com.jin.qingyouji`，
  minSdk 26 / targetSdk 34，纯 Java、**零第三方依赖、无 Gradle**（手写构建脚本）。
- 核心：写规划 → 自定义周期（仅一次/每天/每 N 天/每周选星期/每月）→
  到点精确闹钟 + 高优先级通知 + 锁屏全屏弹窗，必须手动选
  「现在去做 / 晚点提醒我 / 今天跳过」；前台时改为可关闭的顶部横幅，
  多个提醒排队逐个处理不互相过期。
- 模块（底部固定五 Tab：今日/规划/专注/记录/全部；「全部」内分组：规划/专注/记录/阅读/系统）：
  - 规划：今日、日历统计、全部规划、快捷提醒（短时提醒）
  - 记录：习惯打卡、番茄专注、行为计时、健康、健身、学习、每日复盘、
    周复盘、记账、倒数日、随手记
  - 阅读：诗词（每日一句+唐诗宋词文库，片段搜索）、哲思典故
    （哲思/典故成语/古文/金句，全部内置公版文本，离线可用）
  - 设置：提醒/外观/权限/备份/可选 GitHub 私有仓库同步/关于；
    开发者模式隐藏（设置「关于」连点版本号 7 次开启参数中心+开发者工具）
- 数据默认只存手机本地；可选同步到用户自己的 GitHub 私有仓库（默认关）。
- 仓库：`https://github.com/Jinxin-heart/qingyou`（公开源码仓）。
  注意与**同步数据仓**区分：同步用的是用户自建的私有仓（默认名
  `qingyou-data`，存 `data.json`），不是本仓库。

## 2. 从 GitHub 拉取并继续开发

```bash
git clone https://github.com/Jinxin-heart/qingyou.git
cd qingyou
```

环境要求：JDK 17 + Android SDK（platform 34、build-tools 34.0.0）。
`build.sh` 查找顺序：系统 `javac` → `~/workspace/.tools/jdk`；
SDK 默认 `~/workspace/.tools/android-sdk`，可用 `ANDROID_HOME` 覆盖。

```bash
./build.sh        # 产物 build/staging/青悠记.apk（签名后，含 sha256 输出）
```

构建流程（build.sh 内）：aapt2 compile/link → javac（-source/-target 8）
→ d8 → zipalign → apksigner。无 Gradle，不要引入，除非用户明确要求。

### 签名（重要）

- 签名 keystore **不在仓库内**（`.gitignore` 排除 `*.keystore`、`.ks-pass`、
  `*.apk`、`build/`）。密码经环境变量 `KS_PASS` 或本地文件 `.ks-pass` 提供，
  **切勿把 keystore 或密码提交/上传到任何地方**。
- 覆盖升级要求同包名 + 同签名。原 keystore 只在原开发机本地；
  若丢失，`build.sh` 会生成新 keystore，但新包**无法覆盖安装**旧版
  （用户须卸载重装、数据丢失，须提前告知并让用户先导出备份）。
- 证书指纹（原签名）：`f89318d0268511432bc8561ef8cd8d86d071548188ca7f50ea9f27396f45c0d4`

### 版本 bump（两处，缺一不可）

1. `build.sh`：`BuildConfig.VERSION`、`--version-code`、`--version-name`
2. `AndroidManifest.xml`：`android:versionCode`、`android:versionName`
   （manifest 覆盖 build.sh，只改一处会发错版本）
3. 同步更新 `CHANGELOG.md` 顶部新条目；应用内更新记录读同一文件内容
   （若改了展示文案一并核对 MainActivity 里 changelog 入口）。

### 逻辑测试（发版前必跑）

```bash
javac -encoding UTF-8 -cp tests/json.jar -d tests/classes $(find tests/stubs -name '*.java') \
  src/com/jin/qingyouji/Store.java src/com/jin/qingyouji/Poems.java \
  src/com/jin/qingyouji/Literature.java tests/LogicTest.java
java -cp tests/classes:tests/json.jar LogicTest
```

v4.3 时为 194 项全过（真实 Store 代码在 JVM 上跑）。加新逻辑就加测试。
无模拟器/真机时如实说明未做动态验证，不要用渲染预览图冒充截图。

## 3. 代码结构

```
src/com/jin/qingyouji/
  MainActivity.java   全部 UI（单 Activity，代码绘 UI，无 XML 布局）
  Store.java          数据层：JSON 读写、重复周期、今日清单、统计、参数、同步判定
  Scheduler.java      闹钟调度、通知渠道、完成/跳过/晚点、提醒队列
  PopupActivity.java  锁屏全屏提醒弹窗（三选一）
  ReminderReceiver.java / BootReceiver.java  闹钟接收 / 开机·升级·改时重排
  GitHubSync.java     可选同步（GitHub Contents API，仅 api.github.com）
  WidgetProvider.java 桌面小组件（2×1–4×4 六入口全 resize，内容按大小分档，点击 openTab 直达页）；Widget2x1.java 等为各尺寸入口
  Poems.java / Literature.java  内置文学数据（公版文本）
res/                  图标矢量 drawable、mipmap、主题、widget 配置
tools/make_icon.py    图标生成（波纹圆环，参数化；PNG 不入仓可复现）
tests/                LogicTest + json.jar + stubs
DESIGN.md             设计系统令牌（改 UI 前先读）
CHANGELOG.md          全部版本历史（v1.0 起，真实记录不补造）
```

### UI 导航模型（改导航前先懂）

- 单 Activity，`currentTab` 为页面 id：0 今日、1 日历、3 设置、4 全部规划、
  5 健康、6 健身、7 学习、8 每日复盘、9 行为计时、10 快捷提醒、
  11 习惯、12 番茄、13 记账、14 倒数日、15 随手记、16 周复盘、
  17 参数中心、18 开发者工具、19 诗词、20 文学、21 诗词详情、22 文学详情、
  23 专注聚合、24 记录聚合、25 全部宫格。
- v3.3 起固定底部五 Tab：今日(0)/规划(4)/专注(23)/记录(24)/全部(25)，
  等宽贴底、永不变样；无侧边抽屉、无分区切换、无中间大圆（用户授权重做）。
  `rootTabOf(tab)` 映射子页所属 Tab（规划域 1/10/14→4，专注域 11/12/9/7→23，
  记录域 8/16/13/15/5/6→24，其余→25），底栏高亮与返回都走它。
- 新建 = 右下角 FAB（仅 0/4/23/24 首页显示）→ `showCreateSheet()` 菜单。
- 模块入口表在 `moduleEntries()`（分组/图标/标题/实时摘要/tab/徽标；
  文学四节用 tab 100+litSection）。**加新功能 = 加一行**（+ 新 tab id +
  render 分发 + rootTabOf 映射），自动出现在「全部」宫格与对应聚合页。
- 规划域四视图（4/1/10/14）顶部共用 `planSegment()` 分段控件，全 App 唯一。
- 返回键：详情页回列表 → 子页回所属 Tab → Tab 回今日 → 退出。
- 弹窗统一走 `bottomSheet()`+`showSheet()`（限高 72%、关闭钮、点外部/
  下滑关闭）；不要绕过直接 `Dialog.setContentView+show`（v2.6 窄条 bug 教训）。
- 文学/诗词详情是整页（tab 21/22），不是弹窗（用户要求）。

## 4. 数据格式

- 主数据：App 私有目录 `qingyouji.json`（原子写：tmp+rename）。
  顶层键：`plans`、`history`、`timers`（快捷提醒）、`health`、`workouts`、
  `courses`、`diary`、`timings`、`habits`、`expenses`、`countdowns`、`notes`、
  `activePomodoro`、`activeTimer`、`reminderQueue`、`settings`、`version`。
  缺键由 `Store.ensure()` 补默认值 → **加字段必须向后兼容**（opt 读取+默认值），
  老数据覆盖升级不能丢。
- 同步配置（含 token）：私有目录 `qingyouji-sync.json`，**不进备份导出、不打日志**。
- 导出/导入：系统文件选择器 JSON；导入有大小/条数上限、字段白名单、
  枚举与数值钳制校验（MainActivity 导入段 + Store）。改数据结构要同步改校验。
- 规划 occurrence 状态：`pending/done/skipped`；历史按 planId+due 去重；
  「今天跳过」只跳本次，事后可改状态（补做），统计随之修正。

## 5. 安全与权限（发版前自查清单）

- 6 个权限：INTERNET（仅可选 GitHub 同步，默认关，源码唯一 URL
  `api.github.com`）、POST_NOTIFICATIONS、SCHEDULE_EXACT_ALARM、
  RECEIVE_BOOT_COMPLETED、VIBRATE、USE_FULL_SCREEN_INTENT。不要擅自加权限。
- `allowBackup=false`、dataExtractionRules 排除云/迁移、cleartext 关闭；
  导出组件最小化（MainActivity/BootReceiver/WidgetProvider exported，
  PopupActivity/ReminderReceiver 不导出）。
- 无第三方依赖、无统计 SDK、无 WebView、无硬编码密钥；
  keystore/密码/token 永不入仓、不进 APK、不进日志。
- 自签名，安装时系统提示未知应用属正常，交付说明里写清。

## 6. 设计约定（详见 DESIGN.md）

- 参考 Apple HIG / iOS 设置·提醒事项·日历·时钟 / Things 3 / Telegram；
  系统灰分组底 + 白卡 + hairline 分隔线 + 单一青色强调；
  配色**浅、清透**（用户多次强调不要太深；英雄卡 v3.0 起浅青洗色+深字）。
- 字阶 SF 档位、圆角统一（卡 16、sheet 20、底栏 28）、阴影极轻、
  线性图标 strokeWidth 1.8、侧边栏 iOS 设置式彩色圆角方图标行。
- 动效 iOS ease cubic-bezier(.32,.72,0,1)，220–360ms，可调速；
  点击有按压缩放+轻震动。底栏半透明（无依赖真模糊，如实说明）。
- 图标「波纹圆环」（v2.8 用户选定）：青色渐变 squircle、时钟圆环缺口
  生青叶、一笔波浪穿圆心，无文字；`tools/make_icon.py` 生成全密度+adaptive。

## 7. 用户偏好与交付流程（重要，照做）

- 用户 jin，无 App 开发经验：需求不明确或想法有问题时**先问他补全/确认**
  再动手；设计细节可由开发者用专业判断先定，他事后调整。
- 先确认形态与关键需求，同时主动补齐成熟产品该有的基础功能，
  不要什么都等他逐条说；各功能独立入口（侧边栏分组），不要堆进一个模块。
- 交付：自测+安全检查后**直接发安装包**，简略说明测什么、怎么测；
  不用想象生成的预览图冒充测试截图；没真机验证就明说。
- 任务完成要在他电脑上弹窗通知（他不盯聊天页）；需要他点确认的操作
  （如 GitHub 推送审批）先弹窗告知、且先交付结果再做会卡住的操作。
- 界面要现代大气、动画流畅；提醒以手机本地触发为主（聊天推送不可靠）。
- 开源协议未选定：不要擅自加 LICENSE（README 有 TODO，他不说就不加）。

## 8. 版本历史摘要（细节见 CHANGELOG.md）

- v1.x：规划提醒核心、现代 UI、自研日期/时间选择器、测试提醒、
  工作台本地化模块（健康/健身/学习/复盘）、行为计时、侧边栏。
- v2.1–2.3：习惯/番茄/记账/倒数日/随手记/周复盘；前台横幅+提醒队列；
  可选 GitHub 同步；单版本+隐藏开发者模式。
- v2.4–2.6：诗词+文学模块、分区底栏导航、详情改整页、弹窗宽度统一。
- v2.7–2.9：整卡可点/删除撤销/编辑入口；波纹圆环图标；
  分区定住、工具改设置、面板限高、设计系统重构（DESIGN.md）。
- v3.0：侧边栏五段（全部/规划/记录/文学/设置）真正过滤列表；
  英雄卡时间条带任务点+现在指示、配色提亮；新增本 HANDOFF.md。

## 9. 待办 / 已知事项

- [ ] GitHub Releases 附 APK：连接不支持上传附件，需用户在网页手动拖
      APK 到 Release（或找到可行上传路线）；发版时提醒用户。
- [ ] 记账导入：用户提出过，明确说后续再沟通格式（微信/支付宝账单或表格），
      **先问格式再做**，不要擅自实现。
- [ ] PC 管理台（单文件 HTML，连同一私有仓 data.json）：目前手动点
      「保存到 GitHub」才保存，自动保存待做；排在 App 完善之后。
- [ ] 规划时长字段：英雄卡只显示开始时间（无结束时间，不编造）；
      用户若要时间范围需先加 duration 字段并迁移数据。
- [ ] 打磨项：部分列表行圆角未完全收敛、记录卡整卡点进编辑、
      参数中心个别死参数。
- [ ] 钉钉机器人推送：需用户提供 webhook 且接受联网，未提供，不做。
- [ ] 内嵌 Python：用户已明确「先不加」，不要擅自加。
- 用户真机待确认：锁屏弹窗可靠性（设置里 10 秒测试提醒）、
  小米/红米自启动与后台弹窗权限、动画流畅度。

- v3.5：点击规范统一（主体进详情、勾选/按钮独立热区）。
- v4.1：周日期条方案 A 可滑动切周+回到本周；日历周/月/年三视图+每视图完成大纲要（Store.rangeStats/weekStartOf）。
- v4.0：完全重构——模块表单弹窗化（formEntry/showFormSheet）、英雄卡全天 0–24 时间轴、首页先行动后阅读、全部页分组列表、FAB 上下文新建。PC 概览/PC 导出与同步完善为后续待办（用户确认）。
- v3.4：今日概览紧凑列表+新建宫格面板，去旧大卡残留。

- v4.2：时间轴常驻恢复（原被空 entries 条件隐藏）；日期条连续滚动选日期；周/月/年紧凑一屏+简洁大纲要。
- v4.3：低风险修复包——同步失败退避熔断+冲突未决禁自动同步、isDataEmpty 补全、
  Store 原子写+损坏隔离 .corrupt、sanitizeBackup 补字段、导入确认+pre-import 快照
  （设置可恢复）、清除 Token、GitHubSync 空 content 报错+disconnect、BootReceiver
  白名单+限频、导入 id 去重、同步明文提示；规划详情摘要、大纲要改本周/本月/本年
  完成（分母只算已到期、未来单列）、月格/周行/年卡读屏+选中态、planSegment 选中态、
  vivid 文字色换 *_TEXT、默认浅色、FAB 日历/提醒直达；去 AI 味文案（副标题改数据、
  空状态一行、Toast 精简、分组改专注/记录/阅读、去 📌）；逻辑测试 194 项。
- v4.4：规划模块重构（calTopBar 一行顶栏、段控件收紧、月页去重复统计）；小组件六尺寸+高清预览；内置宋体子集（res/font，tools/subset_serif.py），质感优先不压体积。

- v4.5：一眼可见视觉升级（悬浮玻璃底栏、环境背景、卡片材质、英雄卡加深、popCheck/数字滚动/FAB旋转、标题层级）。

- v4.8：卡片描边体系（cardBg 1.2dp 青灰描边、还没做暖红描边）；文案统一「还没做」不用过期/逾期；sheet 组件化（sheetBg 渐变描边圆角28、sheetRow 卡片行+渐变瓷砖+副标题+箭头、行级联入场）；提醒弹窗状态机（完成/晚点/跳过/✕/点外面/下滑/返回，点外面=隐去5分钟后再提醒，handled 防重复）；旧扁平灰底中央升级渐变描边材质。
