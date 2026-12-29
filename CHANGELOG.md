# 更新日志

## [0.6.46] - 2026-12-29

### 换新启动图标（猫头电视）

- 采用 `logo\卡喵TV助手\卡喵TV助手-android-500.png` 作母图，按《安卓图标输出规范》§5 映射整套资源：
  自适应前景 108/162/216/324/432（主体占 50%）、自适应背景纯色 `#F3F2EE`、
  单色层（主体剪影，供主题图标取色）、旧系统方形 0.75 与圆形 0.70（48~192）。
- 母图自检：主体外接框 124,124 边长 250（即四边各留 125px），居中、单一纯色底，符合规范，未做裁切补救。
- 新增 `tools/gen-launcher-icon.ps1`：以后换母图只需改路径重跑，不重绘、不描边、不改主体。
- `AndroidManifest.xml` 的 `android:icon` / `android:roundIcon` 未改，仍指向自适应图标定义。
- 其它界面与逻辑零改动。

## [0.6.45] - 2026-12-28

### 应用抽屉右上角按钮顺序调整（刷新在前，清除在后）

- 右上操作区从左到右改为：刷新（`Icons.Filled.Refresh`）→ 一键清除。
- 清除图标按要求优先尝试 `CleaningServices`（扫帚）；工程只引 `material-icons-core`，
  该图标不在这一档（已核 jar 内无此类），按任务书退化用 Material `DeleteSweep` 矢量，未加依赖。
- 尺寸/热区（44dp 热区 + 24dp 图标）、tint、垂直对齐、间距均沿用上版；无文字标签。
- 清除范围、桌面与忽略项规则、其它逻辑未动。

## [0.6.44] - 2026-12-28

### 三步初始化面板第三步文案改为「输入法配对」

- 仅改文案：`ImeSetupSheet` 第三步由「手机配对」改为「输入法配对」。
- 状态判定不变，仍只看输入法配对本身的真实结果（已连上通道，或本机存着有效配对令牌且电视没说不认识），
  没有拿 ADB 连接/授权状态冒充。
- 三步顺序、一键配置逻辑、绿/淡红配色与交互均未动。

## [0.6.43] - 2026-12-28

### 输入条落地为极简「跨屏输入」+ 三步初始化弹层

- 输入条文案固定为「跨屏输入」，不再显示阶段提示、输入法名称或引导话术；
  绿=已装/已默认/已配对，淡红=任一项没满足。
- 点绿色输入条直接进输入状态；点淡红色输入条从底部拉起三步初始化弹层。
- 新增 `ui/remote/ImeSetupSheet.kt`：竖排三步（安装卡喵输入法 / 设为默认输入法 / 手机配对），
  已达成为主题绿、未达成为淡红；底部只有一个「一键配置」按钮，按 安装 → 设默认 → 配对
  顺序补齐、已满足项跳过，三项全满足时按钮置灰。只差配对时在第三步下方露 6 格输码框。
- 删除 `ImePairSheet.kt`（旧的「安装引导 / 输码」二选一弹层）、`ime/ImeBarState.kt`
  （阶段文案推导，已不需要）、`ime/TvKeyboard.kt`（发送前软键盘检测，本轮要求不做）。
- 安装页里重复的「安装卡喵输入法到电视」卡片一并移除，入口统一收到三步弹层。
- 未新增依赖与色值；遥控、运行中、收藏、信息等其它逻辑未动。

## [0.6.42] - 2026-12-28

### 发送前轻量校验电视端软键盘状态

- 新增只读探测 `ime/TvKeyboard.kt`：一次 `dumpsys input_method` 往返，优先匹配 `mInputShown`，
  `mIsInputViewShown` / `mShowRequested` 只作不同 ROM 的兜底；`mInputShown=false` 时再看
  `mServedInputConnection`，有活的输入连接就报「未知」，不乱下结论。
- 只在手机端点回车、准备发送文字时问一次（与落定并行，不拖慢发送；连按回车 1.5s 节流），
  查不到 / 读失败按「未知」处理，静默放过，不阻塞、不弹错。
- 只有明确读到「没弹且没有输入连接」才给一句轻提示「电视端当前没有输入框焦点」。
- 输入条绿/红判定完全没动：仍只看「卡喵输入法已安装 / 已设默认 / 已配对」三项能力，
  这个校验结果不进状态、不常驻轮询；三步初始化面板、配对流程、色值、依赖均未改。

## [0.6.41] - 2026-12-28

### 应用抽屉右上角精简为「一键清除 + 刷新」两个图标按钮

- 去掉右上角「×」关闭钮：抽屉仍靠点空白处 / 系统返回键关闭（AppSheet 原有逻辑未动）。
- 「一键清除」从文字按钮改成 Material `delete_sweep` 图标按钮（工程只引了 icons-core，
  故用 `res/drawable/ic_delete_sweep.xml` 官方 24dp 矢量，不引入 icons-extended）；执行逻辑、清除范围、
  桌面硬排除、忽略项不动，仅换了外观与触发入口。
- 两个按钮统一为 M3 `IconButton`：44dp 热区、24dp 原生图标、等距相邻、与标题同一行右对齐；
  清除中 / 刷新中各自原位换成 18dp 转圈，标题行不重排、不左右跳。
- 颜色只取 `onSurfaceVariant`，禁用态用 `Alpha.Disabled` 令牌，未新增色值、未引入新组件风格。

## [0.6.40] - 2026-12-28

### 信息页精简分组：去掉「ADB 连接」与「应用状态」

- 分组只留五组：基础 / 屏幕 / 网络 / 存储与内存 / 硬件。
- 撤掉「ADB 连接」：地址、连接状态、授权状态不再在信息页重复展示（连接条与状态条已经负责）。
- 撤掉「应用状态」：第三方应用数、全部应用数、前台应用不再展示（「运行中」入口负责）。
- 屏幕分组改为固定三行：面板分辨率（英寸挂副行）、当前界面渲染（密度挂副行）、
  当前显示输出（`mActiveSfDisplayMode` 的宽高 + 刷新率）；任一项解析不到整行不出现。
- 查询方式不变：仍是进页面一次 shell 往返、IO 线程、只读；不缓存、不加刷新按钮。
  仅从脚本里删掉 `pm list packages` 与 `dumpsys activity activities` 两段，往返更轻。
- 视觉与配色未改，未引入新依赖。

## [0.6.39] - 2026-12-28

### 新增主界面「信息」工具键 + 全屏设备信息页（只读）

入口：
- 遥控页上区工具条从「关机 / 截屏」扩到「关机 / 截屏 / 信息」，三键同尺寸（68dp）、
  同圆角（22dp）、同 1.5dp 白描边，横向按 4 份等距排布（SpaceEvenly，左右留白 = 键间距）。
- 信息键用莫兰迪蓝（LightKeyBlue / DarkKeyBlue，两套主题已有的键色 Token，未新增色值），
  图标新增 `ic_key_info.xml`（Material outlined `action/info`，24dp 栅格）。
- 底栏不动：仍是「安装 / 运行中 / 设置」三项。

信息页：
- 全屏只读页，与设置页同一套导航规范（左上返回按钮 + headlineSmall 标题，返回键/系统返回都回主页）。
- 每次进入实时抓一次，不缓存、不设刷新按钮；退出即丢弃。
- 分组：基础 / 屏幕 / 网络 / 存储与内存 / 应用状态 / 硬件 / ADB 连接。
- 屏幕分组按实测口径分层：主值 `sys.display-size`（面板物理分辨率 4K），
  副行写 `wm size` 的 Override（UI 渲染 1080p）与 `wm density` 的 Override（240 dpi）；
  另列 `persist.sys.panel_size`（英寸）与 `mActiveSfDisplayMode`（刷新率）。
  `settings global display_size_forced` 在该 ROM 上与生效值不一致，不采信、不展示。
- 取不到的项整行不构造（不出现「未知」、不留空行）；空分组自动消失。
- 未连接时清空已读内容并提示「电视没连上」，不拿旧数据冒充；连上后自动重抓一次。
- 全页只有两种字体色：分组标题/标签 `onBackground`，值与说明 `onSurfaceVariant`；
  行分隔线用 `onSurfaceVariant` 的 10% 透明度，未引入新色值。

实现：
- 新增 `adb/DeviceInfo.kt`：一次 shell 往返（段落用标记分隔，过滤在电视端执行），
  只跑 getprop / wm size / wm density / dumpsys display / cmd wifi status / df / cat / pm list。
- 新增 `ui/info/InfoScreen.kt`；`MainActivity` 增加 `ScreenName.INFO`；
  `RemoteScreen` 增加 `onInfo` 回调参数（页面状态仍由 MainActivity 持有）。

## [0.6.38] - 2026-12-27

### 回退「电视画面镜像」功能，代码恢复到 0.6.32 状态

回退原因：
- 创维 8R710_A7EP（Android 13 / Realtek / 只有 armeabi-v7a）一请求虚拟显示，就让厂商
  `vendor.skyworth.hardware.screenrecord@1.0-service` SIGSEGV，约 1.3s 后 surfaceflinger 在
  `VdpVirtualDisplaySurface::threadLoop` → `skw_screenrecord::ScreenCapture::getScreenRecordData`
  处 abort（DEAD_OBJECT），随后框架重启（dropbox 记 SYSTEM_RESTART）。
- 0.6.35~0.6.37 三次加固闸门（32 位/创维拦截、fail-closed、设备属性读取移出主线程）后，
  仍无法在设计上保证「除已知机型外任何设备都不会触发厂商取流服务」。这是电视厂商实现缺陷，
  不是调参能绕开的问题。
- 甲壳虫 ADB 对照排查：其投屏同样是 scrcpy 套壳（电视 /data/local/tmp 残留 scrcpy-server 1.18
  与 com.didjdk.adbhelper helper），没有走其它抓帧通道，因此不存在可借鉴的更安全实现。

回退范围（文件级还原到 2a981aa，未做 reset、未整提交 revert）：
- 还原 MainActivity.kt / AdbManager.kt / BottomNavBar.kt / RemoteScreen.kt
- 删除 mirror/（MirrorGate、MirrorSession、ScrcpyServer）与 ui/mirror/MirrorOverlay.kt
- 删除 res/drawable/ic_nav_mirror.xml 与 assets/scrcpy-server.jar
- 保留 docs/画面投屏-可行性评估.md 作为取证与结论留档、CHANGELOG 0.6.34~0.6.37 历史不删

回退后行为：
- 底栏恢复「安装 / 运行中 / 设置」三项，不再有「画面」入口
- 截屏入口恢复原逻辑（含 Android 9 以下存储权限分支）；AdbManager 去掉 peekConnection()
- 连接、运行列表、收藏、备注、忽略、一键清除、安装、输入法、遥控、资源条逻辑均未改动
## [0.6.37] - 2026-12-27

### 修 0.6.36 的致命漏洞：闸门其实一次都没读到属性，电视又被崩了一次

现象：0.6.36 装上手机连创维 8R710_A7EP，点「画面」电视再次重启（23:04:03 又一次
screenrecord 服务 SIGSEGV → surfaceflinger abort → SYSTEM_RESTART）。

真凶：`dadb.shell()` 是**阻塞调用**，而闸门是在 `LaunchedEffect`（Main 调度器）里调的。
主线程上这次调用直接抛异常，被 `runCatching{}.getOrNull()` 吞掉得到 null，
再撞上 0.6.36 的「读不到属性就放行」——于是闸门在**所有设备上都是空转**，
MuMu 能看画面纯粹是走了那条放行分支。日志证据（0.6.36，MuMu）：
`gate: prop ro.product.cpu.abilist unreadable` ×4，四行同一毫秒返回。

修法：
- `MirrorGate.prop()` 改为 `withContext(Dispatchers.IO)` 里读，并把异常、空输出、
  `allOutput` 全打进日志（`gate: getprop … empty, exit=…`），下次再有类似问题能一眼看到
- 判定改成 **fail-closed**：`abi` 读不到 → `No("读不到设备信息，先不试画面")`；
  只有 `MirrorSupport.Yes` 才允许推 jar / 起 server
- 引入 `MirrorSupport`（Yes / No / Unknown）与 `MirrorGate.supported`：
  Unknown 等于不能用，不再有「null 当放行」
- 底栏点击硬校验：`Yes` 才开弹窗；其余状态现场再判一次，仍不是 Yes 就只弹一句提示
- 机型判定从精确匹配改成前缀匹配（`8R710`），品牌同时认 `skyworth` / `创维`

MuMu 回归（0.6.37）：闸门日志 `abi=x86_64,arm64-v8a,x86 model=23117RK66C brand=redmi`
→ Yes → 首帧 0.4s；点 × 关闭后无 scrcpy 残留。

电视侧新结论（按代码静态推导，不再触发）：`abi` 读到就是 `armeabi-v7a,armeabi`（无 64 位）
→ `No`；读不到 → 也 `No`。两条路都不会推 jar、不会起 server。


## [0.6.36] - 2026-12-27

### 画面弹窗改成「贴顶 16:9 + 画面内关闭钮」，不支持设备底栏入口置灰

弹窗形态：
- 去掉标题行（原「电视画面」标题 + 右上 × 那一行整条删掉），卡片直接就是画面
- 卡片由居中改成贴顶：`Alignment.TopCenter` + `statusBarsPadding()` + `Spacing.Xl` 上留白
- 卡片圆角改用 `Corner.Sheet`（28dp，弹层圆角令牌），画面 TextureView 的 outline
  半径同步取 `Corner.Sheet`，父级 clip 与 outline 同值 → 四角不会漏直角
- 关闭 × 压在画面右上角：原生 `Icons.Filled.Close`，36dp 热区，
  底色 `colorScheme.surface` 86% 不透明度圆钮，tint 走 `onSurface`，不再单占一行
- 加载态只剩一个 26dp 进度圈、失败态只剩一句文案，都压在画面区里，不新增行高

入口置灰：
- `MirrorGate` 新增 `supported: StateFlow<Boolean?>`（null = 未测），连上设备后判一次；
  断连/换 IP 清空，不沿用上一台结论
- `BottomNavBar` 新增 `mirrorEnabled`：「画面」图标 tint 用 `Alpha.Disabled`(0.38) 降透，
  与左右图标同尺寸同热区；点击只弹一句「该电视不支持画面预览」，不弹窗、不推 jar、不起 server
- 防重启闸门原样保留（`MirrorGate.verdict` 在推 jar 之前再判一次，兜断连重连那几秒空档）

MuMu 验证：闸门放行 → 首帧 0.4s；dump 里只剩 `关闭画面` 一个节点（标题文字已无），
按钮落在画面右上角 y≈108~151；点 × 后底栏恢复、无 scrcpy 残留。


## [0.6.35] - 2026-12-27

### 画面预览加安全闸门（创维电视点一次就把电视搞重启）

现场：在创维 8R710_A7EP 上点「画面」，电视黑屏进开机动画。只读拉 crash buffer，链路很清楚：

- 22:38:17.349 厂商截屏服务 `vendor.skyworth.hardware.screenrecord@1.0-service`
  **SIGSEGV（SEGV_ACCERR）** 挂掉，pid 462
- 22:38:17.649 `surfaceflinger` 在同一个 HIDL 调用上 abort：
  `Attempted to retrieve value from failed HIDL call: DEAD_OBJECT`，
  栈是 `libCaptureScreenClient.so → skw_screenrecord::ScreenCapture::getScreenRecordData`
  ← `VdpVirtualDisplaySurface::threadLoop()`
- 22:38:45 dropbox 记 `SYSTEM_RESTART`（框架重启，内核没重启，uptime 连续）

也就是说：scrcpy 申请虚拟显示 → 电视自己的截屏服务崩 → 带崩显示栈 → 框架重启。
这不是参数能绕开的问题，是厂商实现本身的坑。

新增 `mirror/MirrorGate.kt`，在**推 jar、起 app_process 之前**先判一次：
- 设备 `ro.product.cpu.abilist` 没有 64 位 → 拦（这台电视只有 armeabi-v7a）
- 机型 `8R710_A7EP` / 品牌 `skyworth` / fingerprint 前缀 `Skyworth/` → 拦
- 本进程内起流失败过的目标（按 IP 记）不再重试，重启 App 才清空

被拦时只显示一句口语文案，不起任何设备进程。读不到属性时放行，不因一次 shell 抖动把功能整体挡住。

MuMu 回归：闸门放行 → 首帧 0.4s 正常出图，关闭后无 scrcpy 残留。


## [0.6.34] - 2026-12-27

### 「看画面」在 MuMu 上跑通全链路（首帧 / 稳定 / 收口）

调试过程中修掉三个真问题，都是「出不了图」的元凶：

- 背压丢帧时没取输出：`feed()` 在 `pending >= 3` 时直接 return，跳过了 `drainOutput()`，
  解码器攒满输入又没人取输出 → 活锁，画面永远停在「正在连接画面…」。
  改成进 `feed()` 先 `drainOutput()` 再判背压
- 断连收口太急：`LaunchedEffect(adbState)` 只要状态不是 Connected 就 `close()`，
  而卡喵的 ADB 会因心跳/推送短暂跳到 Connecting，刚开画面就被自己关掉。
  改成 `snapshotFlow` + 1.2s 等待，确认「持续不在 Connected」才收口
- 收尾时 `codec` 已 stop 仍被调用 `dequeueInputBuffer`，抛 IllegalStateException 打一屏日志；
  现在关闭中静默退出，不再当错误

另外把调试期的临时探针全部撤掉（离屏 Surface 开关、包计数/十六进制打印、两个自检类、
`--ez selftest` 入口），主链路只剩 `decoder started` 与 `first frame rendered` 两条日志。

实测（MuMu 192.168.31.172:5555，Android 15 / x86_64）：
- 点「画面」→ 推 jar → 起 server → 连 socket → 硬解 1280x720，**首帧 0.4s**（decoder started 25.203 → first frame 25.608）
- 连续看 30s 共 360 帧，背压只丢 3 帧
- 点 × 关闭后：`pgrep -f com.genymobile.scrcpy.Server` 为空，App 进程存活，底栏恢复

## [0.6.33] - 2026-12-27

### 新增「内网看画面」（底栏第 4 个入口，scrcpy-server 推流 + 手机硬解）

- 底栏加第 4 个图标「电视画面」（`ic_nav_mirror`），与安装/运行中/设置同尺寸同 tint 同热区壳
- 弹窗是全屏 scrim 上的居中圆角卡片（`Corner.Sheet`），右上角原生 ×（`关闭画面`），16:9 画面区
- 链路：jar 从 assets 推 `/data/local/tmp/scrcpy-server.jar`（md5 一致才跳过）→ `app_process` 起
  server（`audio=false control=false max_size=1280 max_fps=30 video_bit_rate=3000000
  tunnel_forward=true cleanup=false video_codec_options=i-frame-interval:int=1`）→ `dadb.open`
  连 `localabstract:scrcpy` → 读 64B 设备名 + 12B codec meta → MediaCodec 硬解到 TextureView
- 生命周期：弹窗关闭 / Activity onStop / 断连 / 解码异常统一走幂等 `close()`；打开状态用普通
  `remember`（不用 rememberSaveable），旋转重建不会出现「弹窗开着但会话没了」
- 镜像期间挡住「截屏」入口（提示「画面预览中，先关掉再截屏」）；画面会话不计 `activeOps`，
  5s 心跳照跑，静止画面不会被 socket 超时判死


## [0.6.32] - 2026-12-27

### 顶部连接状态条下移 + 收薄，顶栏三块间距均衡

- `RemoteTopBar`：标题行 → 状态条间距 `8dp → 14dp`，状态条不再贴标题
- `ConnectionStatusBar`：竖向内边距 `10dp → 7dp`，整条高度 `40dp → 34dp`（与标题行同高），
  圆角仍是 `Corner.Md`、配色仍走 `statusPalette()`，文案与重连逻辑一字未改
- 一加一减刚好抵平：顶栏总高仍是 `2 + 34 + 14 + 34 = 84dp`，所以
  - 下方四区线距 `edgeGap` 不变 → 遥控区按键一行不动
  - 输入条的 `gapTopPx`（状态条底边）不变 → 它依旧在「状态条—关机/截屏」之间正中，上下留白仍相等
- 连接成功、连接中、自动重连、失败各状态只换了容器高度，行为不变

编译通过（`BUILD SUCCESSFUL`），已装机到 MuMu 模拟器 192.168.31.172:5555；
手机 192.168.31.145:5555 本次离线（`cannot connect`，10060），APK 已发聊天界面由用户手动安装。

## [0.6.31] - 2026-12-27

### 切 Tab 时标题行 / Tab / 按钮不再抖一下

找到真凶：不是列表高度，是**列表上方那行提示会临时出现**。

- 切到「收藏」会 `checkingInstalled = true`，于是提示行从无到有（`+6dp` 间距 + 一行小字），
  弹层是高往上长的，**整个弹层顶边跟着上移一下**，看着就是 Tab、刷新、一键清除全在抖
- 修法：提示行改成**恒定占一行高**（`bodySmall` 行高），没内容时也占位、画空，
  出现「正在确认收藏项状态…」或操作结果时不再改变弹层高度
- 「一键清除」原来靠 `if (tab == RUNNING)` 增删子项，切到收藏会瞬间重排标题行；
  改成**槽位常在**，收藏页用 `alpha` 淡出（230ms）并禁用，刷新 / 关闭钮不再错位
- Tab 里的文字字重不再在选中瞬间从 Regular 跳 SemiBold（会改文字宽度，看着像框抖），
  统一 `Medium`，选中与否只靠底色 + 文字色区分
- 列表视口加 `clipToBounds()`：横滑时两页都被裁在视口内，不把卡片画到圆角外面
- 列表高度、3 行视口、230ms 切换动画、收藏启动、刷新回顶、关闭、备注、忽略、一键清除逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555（电视 192.168.31.84 当前离线，未装）。

## [0.6.30] - 2026-12-27

### 列表视口改成「正好 3 行」

- 上一版固定 `380dp` 视口偏高、一行半空着，改成按行高算出来正好 `VisibleRows = 3` 行的高度：
  一行 = 上下内边距 `12+12` + 大字行高（`bodyLarge` 23sp）+ `2dp` + 小字行高（`bodySmall` 18sp）≈ `67dp`，
  加两条 `Spacing.Sm` 行间距 ≈ `217dp`（正常字号下）
- 行高从 Typography 的 lineHeight 现算，系统放大字号时视口跟着长，不会把第三行切一半
- 超出 3 个应用靠滑动看，不画滚动条/进度条（Compose 列表本身不带滚动条，这里也没有额外加）
- 两个 Tab、空态、加载态、未连接提示仍共用这一块高度，切换与清空列表时弹层高度不动
- 切换动画（230ms 横滑 + 淡入淡出）、Tab 选中态颜色过渡、收藏启动、刷新回顶、关闭、备注、忽略、
  一键清除逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555（电视 192.168.31.84 当前离线，未装）。

## [0.6.29] - 2026-12-27

### 「运行中 / 收藏」Tab 切换做成丝滑无跳动

- 弹层内列表区改成固定视口 `380dp`（文件级常量 `ListViewport`）：两个 Tab、空态、加载态、未连接提示
  全都画在同一块高度里，切换或列表清空时弹层高度不再重算、不再闪变
- 切换动画换成 `AnimatedContent`：按 Tab 顺序算方向，横向滑动 + 淡入淡出，进出等长 `230ms`
  （常量 `TabSwitchMillis`）；往右翻新页从右侧进、旧页往左退，往左翻方向相反，不再是瞬切
- Tab 选中态也走过渡：底色（`primary` ↔ `surfaceVariant`）、文字色（`onPrimary` ↔ `onSurfaceVariant`）、
  未选中描边（`onSurfaceVariant` 22% ↔ 透明）三项都用 `animateColorAsState` 走同一 230ms
- 切换不重建弹层、不触发输入法、不动其它状态；两个 Tab 的滚动位置都提到弹层层
  （新增 `favoritesListState`），切走再切回来不跳位
- 两个列表都改成 `Modifier.fillMaxSize()` 撑满固定视口，行高/内边距/资源条沿用原样，视觉高度一致
- 新增 `CenterHint` 空态容器（居中 + 复用 `HintText` 样式），只为在固定视口里居中显示提示
- 补 `fillMaxSize`、`Color` 两个 import（上一版清理时删掉了）
- 收藏启动、运行刷新与回顶、关闭、备注、忽略、一键清除逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555（电视 192.168.31.84 当前离线，未装）。

## [0.6.28] - 2026-12-27

### 运行中弹窗顶部加一行电视资源占用

- 位置：Tab 下方、列表上方，一行 `bodySmall` + `onSurfaceVariant`（次要文字色）的只读小字，不可点击
- 指标：`内存 77% · CPU 26% · GPU 27%`，**哪项拿不到就不出现**；一项都拿不到（或未连接）整行不占位
- 取数（新增 `adb/TvStats.kt`，一次 shell 往返，IO 线程）：
  - 内存 `/proc/meminfo` 的 MemTotal / MemAvailable（老内核退到 MemFree+Buffers+Cached）
  - CPU `dumpsys cpuinfo` 的 `26% TOTAL:` 行；没有这行退到 `User x%, System y%`
  - GPU 先读 `/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage`，再试 `/sys/class/drm/card0/device/gpu_busy_percent`，
    最后翻 `dumpsys gpu` 带 % 的 gpu/busy 行；都没有就隐藏该项
- 刷新策略：打开弹窗查一次；点标题旁的刷新键时顺带再查一次；无定时轮询、失败不动界面
- 实测（手机 192.168.31.145）：meminfo 5 行、cpuinfo 回 `26% TOTAL`、两个 GPU 节点为空 + `dumpsys gpu` 无百分比 → GPU 自动隐藏
- 列表排序、关闭、收藏、备注、忽略、一键清除逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555（电视 192.168.31.84 当前离线，未装）。
## [0.6.27] - 2026-12-27

### 去掉 Tab 下的说明文案

- 删掉「运行中 / 收藏」两个 Tab 下方那行说明（「只列第三方应用 · 点右侧关闭 · 长按可备注、忽略或收藏」
  与「点一下启动 · 长按可备注、忽略或取消收藏」），两个 Tab 都不再显示
- 间距只做了收紧：Tab 与列表之间保留 `Spacing.Sm`(8dp) + `Spacing.Md`(12dp) 的原有留白，
  没有新增空行；有「已忽略 N 个应用 · 管理」入口或提示行时仍按原位置出现
- 列表项、关闭、收藏、备注、忽略、一键清除、刷新逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。
## [0.6.26] - 2026-12-27

### 收藏里启动应用后自动切到「运行中」

- 收藏 Tab 点条目启动**成功**后：`tab = AppTab.RUNNING`，紧接着 `AppGraph.running.refresh()`
  - 不再像以前那样 `delay(500)` 后把整个弹层收掉，改为留在弹层里看结果
  - 切过去立刻渲染的是既有缓存（不会白屏），刷新在后台跑，期间用的是原来的刷新转圈
  - 电视切前台要几百毫秒才进 dumpsys，所以 700ms 后再补抓一次，避免停在「还没起来」的旧结果
  - 排序沿用现有规则（前台在最顶），回顶沿用已有的 `snapshot.fetchedAt` 监听，没有新增滚动逻辑
- 启动**失败**：不切 Tab，只给一行「启动失败：xxx」轻提示
- 收藏持久化、关闭、备注、忽略、一键清除、刷新按钮逻辑均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。
## [0.6.25] - 2026-12-27

### 配对框改成只由用户主动触发

- **不再「连上就弹配对」**：`LaunchedEffect(imeLink)` 里 `NeedPair -> showPair = true` 整段删掉。
  需要配对时只在输入条上写状态（「要配对 · 看电视上的 6 位码」），点一下才弹框
- **去掉静默自动连输入通道**：原来 ADB 一连上、本机又有令牌，就自己 `ime.connect()`；
  令牌一旦被电视顶掉，这一步会让电视自己亮出配对码，看着就像自动弹配对。整段删除，
  ADB 连上/重连只建 ADB 连接
- **只保留两个用户入口**：
  - 点主界面输入条 → `onImeBarTap`：`Unpaired`/`NotInstalled` 弹配对层，其余走 `prepareIme`
    （查默认→切回→`ensureConnected`；回来的链路若是 `NeedPair` 再弹层，这仍是用户点的这一次）
  - 点「一键安装卡喵输入法」→ `installIme` 装完 `ensureConnected`，若是 `NeedPair` 直接弹配对层
- 联机状态、截屏、遥控、运行列表、刷新等流程都不再能把配对框弹出来
- 输入条状态仍是原有的 5s 探测逻辑；读不到就是「读不到状态 · 点一下重试」，不会因为未配对自己弹框
- 配对协议、6 位码输入、其它功能均未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。
## [0.6.24] - 2026-12-26

### 配对码输入：输入法不再被中途收起

- **找到真凶**：`TvInputBar` 里有一条「阶段不可打字就 `keyboard?.hide()`」。配对层开着时电视输入阶段正是
  `Unpaired / Reconnecting / Busy`，每变一次状态它就把整窗的软键盘收一次——用户看到的就是「输到一半键盘没了」。
  现在给输入条加 `imeHold`：配对层开着时它一次都不许收键盘，且只在**自己持有焦点**时才收
- **配对码底层只剩一个真输入框**：6 格改成一排纯展示（显示已输入数字 + 高亮当前格），
  上面盖一个 44dp 高的 `BasicTextField`（`KeyboardType.Number`、`filter(isDigit).take(6)`）整条承接焦点，
  点任意一处都是同一个焦点，不再 6 格互抢焦点
- **主动顶键盘**：进入弹层、提交失败回来、改备注类状态变化后，都走
  `KeyboardController.show()` + `WindowInsetsControllerCompat.show(ime())`，只 show 不 hide；
  收起键盘只发生在「取消」或整层关闭
- **不重建**：输入层在输入过程中不重建、不重置焦点；每次提交只清空格子并重新要回焦点（沿用 `attempt`）
- **备用输入**：进入后 1.2 秒仍检测不到 IME 弹起（个别 ROM/第三方输入法会静默吞 `show()`），
  自动补一个可见的原生数字输入框（`OutlinedTextField`，同一份 `code` 状态、同一个校验入口），保证一定输得完
- 窗口配置未动（仍是 `adjustResize` + edge-to-edge + 弹层 `imePadding()`，只有一处补偿，不会双顶导致弹层跳变）
- 配对协议、其它页面输入法逻辑未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。
## [0.6.23] - 2026-12-26

### 运行列表：刷新回顶 + 一键清除

- **刷新后回顶**：运行中列表接上 `rememberLazyListState()`，快照的 `fetchedAt` 一变（即一轮刷新落地）
  就 `scrollToItem(0)`；前台应用本来就在最顶，回顶即可见，没有另写「查找前台项并滚动定位」
- **顶部新增「一键清除」**（只在「运行中」分段出现，位置在刷新/关闭左侧）
  - 纯文字按钮，`bodySmall` + Medium + `onSurfaceVariant`，点击区沿用 `Spacing.Sm`；
    禁用态是同色 45% 透明，不上红、不上实心大按钮
  - 执行中按钮禁用并换成 12dp 细环 + 「清除中」，本轮同时把刷新键一起禁用，防连点
  - 范围严格等于当前列表：第三方、前台也算、桌面不在内、已忽略项本来就已被隐藏
- **`RunningAppsCache.stopMany()`**（新增）：整轮只开一条连接，逐包串行 `am force-stop`，
  前一条回包才发下一条；执行前把缓存的桌面包名 + 现场重取的 `resolve-activity HOME` 结果合并成 guard，
  命中 guard 直接跳过，桌面绝不停
  - 单个包失败只记进失败列表，不中断后续；清完把成功的包从缓存摘掉再刷新列表
  - 结果提示：全成功「已清除 N 个应用」，部分失败「已清除 X 个，Y 个失败」，全失败「清除失败：Y 个应用」
- 不做二次确认弹窗；遥控器、安装、输入法、截屏、收藏/备注/忽略逻辑均未改动

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。
## [0.6.22] - 2026-12-26

### 长按菜单：回到原生 M3 AlertDialog

- **根因修在主题层**：`Theme.kt` 的 colorScheme 补上 `surfaceContainerLowest/Low/Container/High/Highest` 与
  `surfaceBright/Dim`，统一映射到既有面板色（浅 `#FDFCFA` 暖白 / 深 `#2E333C`），不新增色值
  - M3 的 AlertDialog 容器色取 `surfaceContainerHigh`，之前没定义才回落到基线调色板的近白/带紫
  - 副作用是好的：`AppNoteDialog`、`IgnoredAppsDialog`、更新弹窗等所有原生弹窗一起变成莫兰迪暖白/墨玉
- **长按菜单改回原生 `AlertDialog`**（删掉上一版手搓的 `fillMaxSize` 浮层 + 自绘卡片 + 右下角「取消」）
  - 居中、最大宽度、28dp 圆角、遮罩、点外部/返回键关闭，全部由 AlertDialog 原生行为负责
  - 标题塞进 `text` 槽（避开 M3 title→text 的 32dp 固定间距），显示名 titleMedium + 包名 bodySmall 紧贴分隔线
  - 动作行 48dp 起高、行间 `HorizontalDivider`（`onSurfaceVariant` 12%），左右沿用弹窗 24dp 内边距，
    与标题左边缘严格对齐，不再出现「左侧空一块 / 整体偏左」
  - 只留 3 个动态项；`confirmButton` 留空，没有「取消」按钮
  - 点击高亮走原生 ripple（`clickable` + 主题 contentColor），不再自造点击态
- 备注 / 收藏 / 忽略的持久化与行为未改

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。

## [0.6.21] - 2026-12-26

### 映射表：补入「应用管家」com.yunpan.appmanage

- 从电视 `192.168.31.84` 直接 `adb pull` 该包的 `base.apk`（18.6 MB，versionName 1.9.3 / versionCode 1935，
  首次安装 2026-01-28），用 `aapt2 dump badging` 读 APK 内自带 `application-label`，值为「应用管家」
  - 与反编译工程里标注的应用名一致，属于高置信度来源（不依赖截图或推测）
  - 归到「工具 / 相册」分组
- 随后续 0.6.20 一起装机验证

## [0.6.20] - 2026-12-26

### 长按菜单：极简紧凑 + 莫兰迪配色统一

- **换掉 M3 `AlertDialog`**：它的容器色取 `surfaceContainer*`，本项目 colorScheme 没定义这几个角色，
  实际落到 M3 基线调色板的近白卡片，压在莫兰迪底色上很突兀。改为应用内浮层（同「选择电视」浮层写法）
  - 遮罩 `scrimColor()`（0.30，与 AppSheet 一致），点空白处关闭
  - 卡片底色 `colorScheme.background`（浅 #F6F4F0 / 深 #20242B），1dp 描边 `onSurfaceVariant` 12%
  - 圆角 `Corner.Lg`（16dp，卡片/列表行同档）
- **去掉所有解释文案**：删掉「忽略只是从列表里藏起来，不会卸载、也不会停掉它。」这条脚注，不留任何提示语
- **只保留 4 项**：添加备注 / 编辑备注（有备注时）· 收藏 / 取消收藏（按当前状态）· 忽略应用 · 取消
- **布局收紧**：标题（titleMedium 显示名 + bodySmall 包名）→ 一刀细分隔线 → 46dp 动作行（`Corner.Md` 圆角点击态）
  → 右下角「取消」。取消不用主色按钮，改成 `onSurfaceVariant` 次要文字色，不抢视线
- 备注、收藏、忽略的本地持久化与行为一律未动；返回键先关浮层，不再直接收掉整个弹层

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555。

## [0.6.19] - 2026-12-26

### 运行中应用：排除桌面 + 忽略名单 + 预加载缓存 + 手动刷新

- **排除桌面包**：新增 `RunningApps.homePackages()`，用
  `cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME`
  取桌面包名，`pm resolve-activity` 兜底（老 ROM 没有 `cmd package`），两条结果合并去重
  - 桌面属于「第三方应用」时（当贝桌面这类第三方启动器）不会再出现在列表里
  - `force-stop` 增加 `guard` 参数：桌面包名直接拒绝执行，并在 `Diag` 留一行日志
- **忽略名单**：`Prefs.getIgnoredApps() / ignoreApp() / unignoreApp()`，存 `StringSet`（键 `app_ignored`）
  - 长按整行弹「操作面板」：修改/添加备注、忽略应用、取消；面板里写明「忽略不会卸载也不会停掉」
  - 忽略只在 UI 层过滤，不动电视；标题下方出现「已忽略 N 个应用 · 管理」入口
  - 管理面板逐条给「恢复」，恢复后立刻回到列表，前台状态仍由电视侧判定
- **预加载缓存**：新增 `adb/RunningAppsCache.kt`
  - `AppGraph` 监听 `AdbManager.state`：连上就 `prefetch()` 抓一次，离开「已连接」立刻 `invalidate()`
  - 弹窗打开时直接用缓存渲染首帧，同时后台再刷一次，不再白屏等查询
  - **单飞**：`Mutex.tryLock()` 抢不到说明已有一路在跑，直接放弃这次，不堆积、不并发压同一个 socket
  - 关闭成功后先乐观移除该项再触发刷新，即使刷新被挡掉列表也是对的
  - 抓取失败保留旧缓存，只记一句「读取失败，先显示上次的结果」，用中性灰而不是红色
- **手动刷新**：标题栏加刷新钮，转圈时占同样位置不跳版；不引入任何定时轮询
- 关闭钮改为 `combinedClickable(onLongClick = {})`，吃掉长按，避免在关闭钮上按住不放穿透到整行的长按菜单
- 未连接 / 缓存为空 / 全被忽略 三种空态各有独立文案

### 应用弹层：运行中 / 收藏双 Tab + 收藏启动

- **分段 Tab**：弹层顶部「运行中 / 收藏」两段，默认停在「运行中」；外观沿用设置页分段选择那一套
  （44dp 高、10dp 圆角、选中主色填充反白、未选中 surfaceVariant + 细描边），无新增色值
- **收藏集合**：`Prefs.getFavoriteApps() / toggleFavoriteApp() / unfavoriteApp()`，只存包名，键 `app_favorites`
  - 名字不落库，一律现算「备注 > 内置对照表 > 包名」，改备注或补对照表后收藏列表跟着变
  - 长按菜单改成动作列表，两个 Tab 共用：添加/修改备注、收藏或取消收藏、忽略应用
- **收藏页**：整行点击启动，`monkey -p <包> -c android.intent.category.LAUNCHER 1` 首选，
  失败再解析入口组件走 `am start -n` 兜底；启动成功提示后自动收起弹层，连点合并只发一条命令
  - 左侧 8dp 状态点：绿＝运行中、红＝装着没跑、灰＝已卸载（旁边补「未安装」，不假装在跑）
  - 进收藏页现查一次 `pm list packages` 判定安装状态（新增 `RunningApps.installed()`），不缓存、不轮询
- **双行文本统一**：大字「用户备注 > 内置对照表 > 原始包名」，小字恒为原始包名（不再用 apk 文件名兜底）
- **失败可重试**：抓取失败那行提示右侧给「重试」按钮；未连接时两个 Tab 都提示「未连接电视」并禁操作

编译通过（`BUILD SUCCESSFUL`），已装机到手机 192.168.31.145:5555，启动无 FATAL。

## [0.6.18] - 2026-12-26

### 底栏居中入口改回与左右一致的线性图标（取消蓝色 FAB）

- `ui/components/BottomNavBar.kt` 重做结构：去掉外层 `Box` + 主色实心圆钮 + 8dp 上移 + 投影那一套，胶囊里就是三个等分项
  - 三项走**同一个热区壳** `NavItemBox`（整块区域内 `fillMaxHeight` + 胶囊形 `clip` + `clickable`），中间项只是换了矢量
  - 图标统一 `NavIconSize`（28dp）、统一 tint `onSurfaceVariant`、无实心底、无描边、无阴影、不上凸
  - 入口图标沿用 `ic_nav_running`（`image/filter_none` outlined，层叠矩形＝安卓原生多任务隐喻）
  - 删掉 `RunningFabSize / RunningFabLift / RunningFabIconSize` 三个常量
  - `NavItem` 枚举保持 `INSTALL / SETTINGS` 两项不变，中间入口不新增枚举分支（不改 `MainActivity` 的路由）
- 三个图标水平等距、等高、同色，视觉权重一致

编译通过、已装机 `192.168.31.145:5555`（`versionName=0.6.18`），启动无 FATAL，截屏确认底栏为「机器人 / 层叠矩形 / 齿轮」三个同色线性图标。

## [0.6.17] - 2026-12-26

### 运行中应用：长按备注 + 列表改纯文字 + 入口图标尺寸对齐

- 列表项不再画应用图标，改成纯文字两行
  - 主行：有备注显示备注名（`bodyLarge` + Medium），没备注就显示包名（常规字重）
  - 副行：有备注时显示包名，没备注时显示最近安装记录里的 apk 名（都没有就不占位）
  - 前台项仍是底色加深 + 「前台」胶囊，右侧常驻关闭钮不变
- 长按整行（关闭钮以外的区域）弹备注输入框
  - 复用项目既有的 `AlertDialog` + `OutlinedTextField` 写法（与设置页「添加/编辑电视」表单同款控件），最多 20 字
  - 「保存」写入本地；本来就有备注时额外给「清空」；「取消」原样退出
  - 保存/清空后在标题下给一行轻提示，列表立即按新备注显示
- 新增持久化 `Prefs.getAppNotes() / setAppNote()`：包名→备注名，存 SharedPreferences 的一个 JSON 串（键 `app_notes`），空备注直接删键，不落空值
- 底栏居中圆钮的图标从 24dp 改成与左右「安装」「设置」同一个 `NavIconSize`（28dp），三者尺寸一致
- 弹层副标题同步改为「只列第三方应用 · 长按可备注 · 点右侧关闭」

编译通过、已装机 `192.168.31.145:5555`（`versionName=0.6.17`），启动无 FATAL。手机当前锁屏（`input keyevent` 被拒绝），界面观感仍待用户真机目视。

## [0.6.16] - 2026-12-26

### 新功能（底栏居中入口 + 运行中应用管理弹层）

- 底栏新增居中功能钮（不改动「安装」「设置」两个入口的布局与交互，不新增 Tab）
  - `ui/components/BottomNavBar.kt`：外层改成 `Box`，胶囊 `Surface` 里仍是原来的两项等分 `Row`；圆形功能钮单独一层放在胶囊外（胶囊会裁剪子元素，放里面凸不出去），52dp、上移 8dp，主色底 + 24dp 图标，投影 8dp
  - 新图标 `res/drawable/ic_nav_running.xml`：`material-design-icons-4.0.0/src/image/filter_none/materialiconsoutlined/24px.svg`（两枚错位叠放的方框＝安卓原生的多任务隐喻）
  - `MainActivity.kt`：`SheetName` 增加 `RUNNING`，`onOpenRunningApps` 打开弹层
- 新弹层 `ui/apps/RunningAppsSheet.kt`
  - 外壳复用 `AppSheet`（下拉开、遮罩点击/返回键关闭），标题行照搬安装弹层「标题 + 右上关闭」
  - 卡片复用安装页同款：`Card` + `surfaceVariant` 半透明底 + 14dp 圆角，行内 16dp 边距、`bodyLarge` 包名、`bodySmall` 副标题
  - 前台项：底色加深（0.5→0.75）、图标转主色、包名右侧加「前台」胶囊标签（`primary` 12% 底 + `primary` 字，`RoundedCornerShape(Radius.Pill)`）
  - 行尾常驻关闭圆钮：36dp 圆形热区、波纹被圆形裁掉，图标用已有 `ic_key_power`、颜色取 `statusPalette().red`
  - 关闭 = `am force-stop`，无二次确认；点完在标题下给一行轻提示（绿/红取 `statusPalette()`）并自动刷新列表；执行中转 18dp 环形进度
  - 列表用 `LazyColumn` 自滚，最高 380dp；未连接/读取中/空列表各有文字提示
  - 名称映射只认本机记录：最近安装里同包名的 apk 文件名去掉 `.apk` 当人话名称，缺失就只显示包名，不阻塞功能
- 数据层 `adb/RunningApps.kt`
  - 一条 shell 往返取三段：`pm list packages -3` / `ps -A` / 前台信息（`dumpsys` 的 `grep` 在电视端执行，避免整份 dumpsys 经 PTY 拖回手机）
  - 前台识别：先 `ResumedActivity`（含 `mResumedActivity`、`topResumedActivity` 写法），退化 `mFocusedWindow`，再退化 `mCurrentFocus`
  - 「在跑」= `ps -A` 最后一列进程名（`pkg:子进程` 取冒号前）与第三方包集合取交集
  - `force-stop` 前用 `[A-Za-z0-9_.]+` 校验包名，避免拼进奇怪字符

实测：同一串命令在手机上跑通（第三方包 122 个 → 运行中 12 个，前台 `com.tencent.mm` 正确命中并排首位）。编译通过、已装机 `192.168.31.145:5555`（`versionName=0.6.16`），启动无 FATAL。界面效果待真机目视。

## [0.6.15] - 2026-12-24

### 样式（低风险批：顶栏问号、回车矢量、3 处 12sp、禁用态令牌）

- 顶栏帮助入口由手绘「圆圈 + 感叹号」改为 Material outlined 问号：新增 `res/drawable/ic_help_question.xml`
  - 素材真源：`material-design-icons-4.0.0/src/action/help_outline/materialiconsoutlined/24px.svg`（圆环 + 问号）
  - 未用 `action/info` 替代；`action/help`（实心圆底挖问号）与 `action/info` 仅作候选对比后排除
  - `ui/remote/RemoteTopBar.kt` 的 `HelpIcon`：`Canvas(size 20dp)` → `Icon(size 24dp)`
  - 依据：`help_outline` 圆环外径占 24 栅格中的 20，显示 24dp 时视觉外径 20dp，与改前手绘同尺寸；线宽 2/24 ≈ 8.3%，接上原 8% 线条语言
  - 34dp 触控热区、`clip(CircleShape)`、`clickable`、`contentDescription = null` 全部保持原样
  - SVG 里的隐式重复命令（`s` 后连写多组参数）已展开为显式 `s`，语义等价，避免 VectorDrawable 解析歧义
- 输入条回车键由手绘「↵」改为 Material outlined 版：新增 `res/drawable/ic_enter_return.xml`
  - 素材真源：`src/hardware/keyboard_return/materialiconsoutlined/24px.svg`
  - `ui/remote/TvInputBar.kt` 的 `EnterButton`：`Canvas(size 17dp)` → `Icon(size 18dp)`
  - 依据：该图墨迹在 24 栅格里占 19×12，显示 18dp 时约 14.3×9dp，高度接近改前手绘的 9.9dp
  - 36dp 按钮尺寸、12dp 圆角、背景/tint 取值、启用与禁用分支、点击回调均未变
- 3 处 `fontSize = 10.sp` → `12.sp`（`ui/remote/RemoteScreen.kt`：`ActionPill` 文案、`ToolKey` 标签、截屏键「截屏/截屏中」），其余 36 处字号覆盖未动
- 禁用态统一到 `Alpha.Disabled`（0.38，S1 建的令牌，此前无人调用）
  - `ui/remote/RemoteScreen.kt` 5 处 `graphicsLayer` 的 `else 0.4f` → `else Alpha.Disabled`（OK 键、主页键、音量键、电源键、截屏键）
  - `ui/remote/TvInputBar.kt` 回车键禁用时文字色 `alpha = 0.35f` → `Alpha.Disabled`
  - 启用/禁用判定条件、点击逻辑、业务状态未动

编译通过并已装机（`192.168.31.145:5555`，`versionName=0.6.15`），启动无 FATAL；顶栏问号与回车矢量在真机正常渲染（未出现矢量解析失败）。

## [0.6.14] - 2026-12-24

### 修复（安装弹层入场时卡片被撑高导致跳动）

- `ui/install/InstallSheet.kt`：输入法卡片里那行状态文案（`imeStage.ifBlank { imeTone }`）加 `minLines = 2`
  - 以前：进场首帧是「未连接电视」/「正在检查电视…」占 1 行，探测结果回来后变成「已装好，还不是默认输入法 · 点一下切换」，折成 2 行 → 卡片高出一行 → 弹层整体变高，顶端瞬间上移，看起来跳了一下
  - 现在：这行始终预留 2 行高度，状态切换只换字、不改高度
  - 文案表、探测逻辑、安装流程、按钮可用状态、权限行为全部未动
- 未动 `AppSheet` 结构、入场 `tween(260)` 参数、遮罩、拖拽关闭

编译通过；0.6.14 与 0.6.13 一起待装（手机 0.6.13/0.6.14 均未装机：`.145:5555` 连接被拒，`adb mdns` 只发现 `.173` 与电视）。

## [0.6.13] - 2026-12-24

### 样式（S5 前半：底栏图标高度统一 + 四处点击反馈裁形）

- `ui/components/NavIcons.kt`：新增 `InstallIconVisualInset = 1.5.dp`，只作用于底栏「安装」图标（`modifier.padding(...)`）
  - 依据：`action/android` 的路径纵向占 24 栅格中约 22.4（触角顶 ~0.15 → 腿底 ~22.5），`action/settings` 齿轮纵向只占约 20（2 → 22）。两者同样塞进 28dp 容器，机器人比齿轮高约 12%
  - 效果：机器人显示高度 ~26.1dp → ~23.3dp，与齿轮 ~23.3dp 对齐；容器仍是 28dp，两图标中心、占位、点击区、`NavIconSize` 语义均未变
- 四处「先背景后 clickable」补 `.clip(shape)`，让波纹被圆角裁掉（此前波纹会露出直角边）：
  - `ui/components/ConnectionStatusBar.kt:134-136`（连接状态条，`Corner.Md`）
  - `ui/settings/SettingsScreen.kt:397-408`（三档分段选择，`RoundedCornerShape(10.dp)`，用局部 `shape` 变量）
  - `ui/settings/SettingsScreen.kt:448-456`（设备行，`RoundedCornerShape(14.dp)`，抽成 `rowShape` 复用）
  - `ui/remote/TvInputBar.kt:197-201`（回车键，`RoundedCornerShape(12.dp)`，抽成 `enterShape` 复用）
  - 三个文件各补一个 `import androidx.compose.ui.draw.clip`
- 未执行：底栏「安装」弹层入场动画的「不连贯」问题——读码未找到可证实的缺陷（`AppSheet.kt:71-73` 只有一条 260ms 位移+遮罩渐变，`InstallSheet` 内部无第二套动画），需要用户描述具体表现后才能定位，不猜测修

编译通过；0.6.13 已出 APK，**未装机**（手机 USB 已断开、无线调试 10061 拒绝连接，`adb mdns` 只剩 .173 与电视；按既有约定不装 .173）。

## [0.6.12] - 2026-12-24

### 样式（S4：遥控页四个自绘图标换 outlined 矢量 + 底栏「安装」图标返工）

只换图标的绘制方式，函数签名、调用点、显示尺寸、颜色来源、点击区域、动画与手势全部不变。

- **返工**：底栏「安装」由 `file/download`（下载箭头，语义不符）改为 `action/android`（安卓机器人），文件名仍是 `ic_nav_install.xml`，所以调用点零改动
  - 事实：官方 android 图标即便在 `materialiconsoutlined` 变体里也是**实心剪影**（素材库没有线稿版），比右侧 outlined 齿轮视觉重量重
- 新增四个矢量：`ic_key_power.xml`（`action/power_settings_new`）、`ic_key_camera.xml`（`image/photo_camera`）、`ic_key_volume.xml`（`av/volume_up`）、`ic_key_home.xml`（`action/home`），均为 outlined、24dp 栅格、路径取 SVG 原 `d` 属性未手工改写
- `ui/remote/RemoteScreen.kt`：
  - `PowerIcon`（原 1839-1865 手绘圆弧 + 竖线）→ `Icon(painterResource(ic_key_power), tint = color)`
  - `CameraIcon`（原 1959-1989 三个 drawRoundRect/圆）→ `Icon(ic_key_camera, tint = color)`
  - `SpeakerIcon`（原 1709-1749 实心喇叭 + 两道 drawArc）→ `Icon(ic_key_volume, tint = color)`
  - `HomeGlyph`（原 1418-1438 屋顶 + 房体两笔）→ `Icon(ic_key_home, tint = Color.White)`（该函数原本就把白色写死，这里保持）
  - 新增 import `material3.Icon`、`ui.res.painterResource`；`Path / Stroke / drawRoundRect / CornerRadius` 等旧 API 仍被 `DirectionTrack`、`ScreenshotButton` 旋转环使用，**没有删任何 import**

观感变化（预期内）：电源由「粗圆弧 + 圆头竖线」变官方 outline（描边更细）；相机由「自绘圆角矩形」变官方轮廓；喇叭由「实心喇叭 + 两弧」变官方 outline；主页由「屋顶 + 房体两笔」变官方带门的轮廓。四个图标现在与 `Icons.*` 同族，24dp 显示尺寸与原来一致。

编译通过（两次：替换后一次、升版 0.6.12 后一次），0.6.12 已装手机（USB 序列号 `K7ROP7N7ZDTO7XAU`），启动无 FATAL，截屏自查五个图标均已生效。

## [0.6.11] - 2026-12-24

### 样式（S3：底栏两枚图标换 Material outlined 矢量）

只换底栏「安装 / 设置」两枚图标的画法，函数签名、调用点、尺寸、颜色来源、点击区域全部不变。

- 新增 `res/drawable/ic_nav_install.xml`、`res/drawable/ic_nav_settings.xml`
  - 取自本地素材库 `material-design-icons-4.0.0` 的 `file/download`、`action/settings` 的 **outlined** 变体（Apache 2.0），24dp 栅格、2dp 描边基准
  - 填充色写死在矢量里，实际颜色由 Compose `Icon(tint = …)` 覆盖，跟随主题
  - 这是本项目首次在 `res/drawable` 放业务图标（此前只有启动图标 PNG）
- `ui/components/NavIcons.kt`：`InstallNavIcon` / `SettingsNavIcon` 内部由 `Canvas + Path` 手绘改为 `Icon(painterResource(…))`
  - 删除因此不再使用的 `iconStroke()` 与 `Canvas / Path / Offset / Stroke / cos / sin` 等 import
  - `contentDescription` 仍为 `null`，与手绘版一致（不做无障碍改造）
  - 尺寸仍由调用点 `Modifier.size(NavIconSize)` = 28dp 决定，**没有改成 24dp**：24dp 是矢量栅格，图标在底栏的显示尺寸与占位保持原样

观感差异（预期内）：托盘图标从「U 形托盘 + 箭头」变成官方下载符号「箭头 + 底部横杠」；齿轮从「圆环 + 8 根圆头短齿」变成官方轮廓齿轮（齿形更细密、中心孔更小）。两枚图标描边粗细现在与同屏 `Icons.*` 一致。

编译通过（`BUILD SUCCESSFUL`），0.6.11 已装手机（USB 序列号 `K7ROP7N7ZDTO7XAU`），启动无 FATAL，底栏截图自查两枚图标均已生效。

## [0.6.10] - 2026-12-24

### 样式（S2：输入条与连接状态条同屏收口）

只动 5 个文件的 5 处样式值，没有碰任何逻辑、布局、手势。

- `ui/remote/TvInputBar.kt:111-112`：圆角 `12.dp` → `RoundedCornerShape(Corner.Md)`；底色 `if (dark) Color(0xFF2E333C) else Color(0xFFFFFFFF)` → `panelSurface()`
  - **深色**：`DarkSurfacePanel = 0xFF2E333C`，与改前完全一致
  - **浅色**：`LightSurfacePanel = 0xFFFDFCFA`，改前是纯白 `0xFFFFFF`，差 2 个色阶（肉眼极难分辨，属于向面板令牌对齐）
  - 同时删掉因此不再使用的 `val dark = LocalIsDarkTheme.current` 与对应 import
- `ui/components/ConnectionStatusBar.kt:133`：圆角 `8.dp` → `Corner.Md`（12dp），与输入条同档；圆角变大会让状态条四角更柔，文案与点击区域不变
- `ui/components/AppSheet.kt:93`、`ui/remote/DevicePickerLayer.kt:47`、`ui/settings/SettingsScreen.kt:290`：三处遮罩 `0.32 / 0.30 / 0.28` → `scrimColor()`（统一 0.30）
  - AppSheet 遮罩略微变浅（0.32→0.30），设置页长按菜单遮罩略微变深（0.28→0.30）

编译通过（`BUILD SUCCESSFUL`），0.6.10 已装手机（USB 序列号 `K7ROP7N7ZDTO7XAU`），启动无 FATAL。

## [0.6.9] - 2026-12-24

### 重构（S1：建立令牌层，零调用点改动）

依据 `docs/ui-native-audit-0.6.8.md` 的执行路线第 1 步。**只新增定义，没有任何调用点被改动**，外观与行为与 0.6.8 完全一致。

- 新增 `ui/theme/Dimens.kt`
  - `Spacing`：4 / 8 / 12 / 16 / 24 / 32（现项目有 47 种 dp 字面量）
  - `Corner`：2 / 8 / 12 / 16 / 22（遥控键）/ 28（弹层顶角）；`Radius.Pill = 50`
  - `AppShapes`（M3 Shapes 角色映射，**故意未接进 MaterialTheme**——接进去会让 Button/Card 默认形状立刻从胶囊变 12dp，属可见变化，留到 S6）
  - `KeyShape`、`KeyBorderWidth = 1.5dp`
  - `Alpha`：`Scrim 0.30`（现有 0.28/0.30/0.32 三个值取中间值）、`Disabled 0.38`（M3 建议值，现有 0.35/0.4）、`KeyBorder 0.45`、`SecondaryText 0.75`
  - `scrimColor()`
- 新增 `ui/theme/KeyPalette.kt`：`KeyPalette(purple/teal/brick/blue/onKey/border)` + `keyPalette()`，做法与既有 `statusPalette()` 一致；键面四色不再需要 `if (dark) DarkKeyX else LightKeyX` 散写三处
- 新增 `ui/theme/Surfaces.kt`：`panelSurface()`，给 `TvInputBar` 那个硬编码 `0xFF2E333C` 一个归属
- `ui/theme/Color.kt`：新增 `LightOnKey/DarkOnKey`、`LightKeyBorder/DarkKeyBorder`（两套主题当前都取白，命名是为了以后只改一处）
- `ui/theme/Theme.kt`：`AppTypography` 补 `displayLarge/Medium/Small`、`headlineLarge/Medium/Small` 六个角色（当前无人使用，组件仍走默认，无视觉变化）

编译通过（`BUILD SUCCESSFUL`），0.6.9 debug 包已出。手机 `192.168.31.145:5555` 此刻无线调试已关（`cannot connect: 10061`，mDNS 也扫不到），**本轮未装机**；因无行为改动，不影响使用，等手机 ADB 恢复后同步安装即可。

踩坑记录：KDoc 里写了 `display*/headline*`，其中的 `*/` 提前闭合了块注释，导致 `Theme.kt` 后面十几行被当成代码、报一串语法错——注释里不要出现成对的 `*` 与 `/`。

## [0.6.8] - 2026-12-21

### 重构（P9 切片 3：输入条独立成 `RemoteImeBar`）

- 电视输入条那段（原 814–857 行）搬到 `ui/remote/RemoteImeBar.kt`
- 搬过去的是「算位置 + 画」这一件事：先取状态条底边和关机/截屏键顶边之间的空隙，按空隙正中放，再夹进空隙内、至少留 4dp 不压状态条；空隙还没测量到时退回贴在状态条下
- 三个纵向坐标用 `gapTopPx / gapBottomPx / contentTopPx` 显式传入（px，后缀就为提醒这点），组件里不碰页面的任何状态；`align(TopStart)` 由页面通过 `modifier` 传入
- 回车行为原样保留：`commit(当前文本) + nextField()`，不清空手机输入框（切框成功靠电视 echo 回来）
- `RemoteScreen.kt` 2059 → 2038 行（累计 2216 → 2038）

编译通过、装手机无崩溃、输入条位置与点击行为未改。**待你目视确认输入条还在原来那条空隙里居中**。

## [0.6.7] - 2026-12-21

### 重构（P9 切片 2：顶栏独立成 `RemoteTopBar`）

- 顶栏（标题 + 帮助按钮 + 连接状态条，原 797–833 行）搬到 `ui/remote/RemoteTopBar.kt`
- 同步把「右上角感叹号」`HelpIcon` 一起搬过去——它只被顶栏用，留在原位就得为它破例改成 `internal`，不如跟着走
- 顶栏不持有状态：两处坐标（顶栏顶部、状态条底部）通过 `onTopMeasured / onStatusBottomMeasured` 回调交回页面，因为输入条要拿这两个值算垂直位置，那是页面布局的事
- 行为零变化：同样的 20/16dp 边距、8dp 间距、同样的状态条与点击切设备
- `RemoteScreen.kt` 2117 → 2059 行（累计 2216 → 2059）

编译通过、装机无崩溃。**待你点一下「选择电视」浮层和右上角感叹号，确认这两处入口跟以前一样**。

## [0.6.6] - 2026-12-21

### 重构（P9 第一步：把「选择电视」浮层搬出 `RemoteScreen`）

`RemoteScreen()` 那个函数已经长到 1100+ 行，报告里这条一直被标注成「不适合夹在功能迭代里做」。现在按切片方式动，一次只搬一块、搬完立刻编译装机。

- 第一块搬出去的是「选择电视」浮层（原 1245–1357 行，113 行）：新增 `ui/remote/DevicePickerLayer.kt`
- 它是整块里依赖最少的——只要「有哪些电视 / 当前哪台 / 连着没连着」三个值加两个回调，不碰手势、动画、坐标那些状态
- `RemoteScreen` 这边只剩一次调用，切电视的动作（写默认 IP、刷新列表、重连）留在原处，因为那是页面的事，不是浮层的事
- 行为零变化：同样的层级、同样的 30% 黑遮罩、同样的「已连接 / 当前」标记

编译通过并装手机（0.6.6），无崩溃。**待你点一下顶栏标题确认浮层长相没变**（手机无法用 adb 注入点击，这一步只能你亲自点）。

## [0.6.5] - 2026-12-21

### 观测手段（补齐报告建议的最后三条埋点）

只加日志与统计，没改任何交互逻辑。

- **按键端到端耗时。** `RemoteOps.keyEvent/keyEventBurst` 现在计时，超过 400ms 或失败单独留一条 `key code=19 n=1 cost=…ms`；另外每 20 发汇总一行 `key.stats 近 20 发 avg=… max=…`。这是「长按节奏」和后继优化的基线，`adb logcat -s MaomaoDiag` 直接看
- **cacheDir 体积。** 选包落盘之后记一行 `cache size=…MB 文件数=…`。P3 修完之后这里应该稳定在「一个包」的量级，以后数字变大就说明临时文件又开始攒
- **静止帧率基线（实测，非代码）。** 遥控页前台静止 5 秒，`dumpsys gfxinfo` 结果：**Total frames rendered = 1**。这是 P10 改完后的直接证据——以前截图按钮那个无限动画会让它跑到 300 帧左右
  - 复现命令：`adb shell dumpsys gfxinfo com.tvinstaller reset` → 等 5 秒 → `adb shell dumpsys gfxinfo com.tvinstaller | grep "Total frames"`

顺带修掉 `RemoteScreen.kt` 里那处格式错位（`}    // 电视输入配对弹层` 注释挤在右括号后面），纯注释位置。

**输入法 0.1.7 已随本版打包**（上一条版本引入的日志降噪），电视早就装好了。

## [0.6.4] - 2026-12-21

### 构建与日志（P13，最后一条）

**Release 真开 R8。** `isMinifyEnabled = false` 一直是「规则挂着不用」，release 包和内嵌的输入法包一起吃着冗余。现在开启代码压缩，`proguard-rules.pro` 从空文件改成有内容的规则（保留行号、注解签名、`dadb.Dadb` 入口），**故意不写兜底 keep**，靠实测证明没被裁掉。

- 体积：debug 11.41 MB → **release 2.10 MB**（-82%）
- 冒烟测试（真实跑，不是只看编译过）：临时用 `applicationIdSuffix = ".r8test"` 装成独立包名，不碰你手机上正在用的那份。结果为
  - 冷启动 918ms，无 `FATAL` / `NoClassDefFound` / `VerifyError`
  - Compose 界面完整渲染
  - 写入电视 IP 后**真的连上了电视**（状态条「已连接」绿条，`/proc/net/tcp` 有到 192.168.31.84:5555 的 ESTABLISHED），说明 dadb + 协程 + okhttp 在混淆后照常工作（连接建立过程里的 `echo ok` shell 也跑通了）
  - 测完已卸载测试包，临时配置全部撤掉
- 资源压缩（`shrinkResources`）故意没开：assets 里的 `maomao-ime.apk` 是运行时读的，先只动代码侧，少一个变量

**输入法端日志降噪（IME 0.1.7）。**
- `applyText` 原来逐键打一条，现在只在**失败**或**耗时 > 120ms** 时留痕；`echo field len=` 改为 `setprop log.tag.MaomaoIme DEBUG` 才打（`Log.isLoggable`）
- 失败与异常类的日志（限流、绑定失败、切输入法失败）保持原样，排障不受影响
- 电视已装 0.1.7 并复核仍是默认输入法，测试页显示「卡喵输入法 · 已绑定手机」
- 按约定同步：新的输入法包已随手机端 0.6.4 打进 assets

## [0.6.3] - 2026-12-21

### 改进（切/装输入法后不再靠"猜时间"等端口，P14）
- 原来 `prepareIme()` 切完输入法 `delay(400)`、断开旧会话再 `delay(200)`，`installIme()` 装完 `delay(800)`——都是在等电视端新输入法实例把 47231 端口监听起来。慢电视上不够（于是"点一次没成，再点一次就好"），快电视上白等
- 现在换成按状态等：
  - `TvInputClient` 新增 `disconnectAndAwait()`：断开后**等旧会话真的收尾**（关 socket 让阻塞的读立刻抛错退出），只留 1.5s 上限兜底，不靠 sleep 猜
  - 切完/装完统一走 `ensureConnected(ip, attempts = 8)`：连不上就 700ms 后重试，端口一起来就立刻返回
- 快电视变成"立刻就连"，慢电视不再需要用户点第二遍

### 可维护性（失败原因不再被 runCatching 吃掉，P12）
- 新增 `util/Diag.kt`：统一往 logcat 打 `MaomaoDiag`，原则是**原因进日志、UI 只做分类展示**，不改任何 UI 文案和函数签名
- `ImePack.probe()` / `currentImeId()`：查失败原来直接 `getOrNull()` 变 null，现在留下异常类型和 message
- `ImePack.setDefault()`：以前只返回 `false`，看不出是「shell 没权限改默认」还是「组件不认识」。现在每轮失败都记 `exit=… out=…` 与当时的 `default_input_method` 实际值，成功但在第 2、3 轮才生效也会记一笔
- `AdbManager.tryConnect()`：Auth / Connect / Adb / IO 四类失败分别打日志，加 `create` 阶段那三个 catch；UI 上仍是原来的分类文案

## [0.6.2] - 2026-12-21

### 性能（截屏键的无限动画不再常驻空转，P10）
- 截屏按钮的旋转动画原来是 `rememberInfiniteTransition + infiniteRepeatable`：遥控页是常驻页面，只要你在这一页，哪怕没在截屏，它也在按帧刷新（60fps 一直算角度、一直重绘那个圈）
- 改成 `Animatable` + `LaunchedEffect(capturing)`：按下开始转、截完（含随后进编辑页）自动停，角度 `rotationZ = spin.value` 只在实际动画期间变化
- 视觉没有变化，只是停止的时候不再空转

### 结论：P11 不成立，不改代码（附依据）
- 报告里把「ADB 短命令可与长任务并发跑在同一条 socket 上」标了待确认。这轮反查 dadb 2.0.0 的字节码，结论是**并发是库的设计能力，不是隐患**：
  - `DadbImpl.connection()` 本身是 `synchronized`，取连接这一步天然串行
  - 每条命令 `open()` 出一条独立的流，`AdbStreamImpl` 各自持 `localId/remoteId` 和自己的 `AdbMessageQueue`；读线程按 localId 把回包投递到对应队列，所以 `ping` 的回包不会被 `install` 的流吃掉
  - 也就是说「短命令插到长任务中间」不会串包、不会错位
- 我们自己的 `AdbManager.tick()` 本来也是 `activeOps == 0` 才 ping，等于再叠一层保护
- 因此这一项按「收益低于风险」不动，报告里改为已确认

## [0.6.1] - 2026-12-21

### 重构（装/切输入法收成一份实现，P8）
- 「让电视用上卡喵输入法」原来在 `RemoteScreen.installIme()` 和 `InstallSheet.installIme()` 各写一遍：分支顺序不一样，文案也早分叉了（一边「已装好」，一边「已装好并设为默认」，「装上了但电视不让改默认」也是两句话）
- 新增 `ime/ImeInstaller.ensure(context, dadb, presence, onStage)`，返回 `Ready / NeedManualSwitch / Failed`；两个 UI 只负责把结果翻成自己那套状态和文案
- 顺带统一了一条策略：**已经装了、只是不是默认 → 只切默认，不再推包**。以前遥控页那一栏不管装没装都重推一次内置 APK（几十 MB 的 adb install），安装页那条早就做了「只切默认」，两份实现明显不一致
- 输入法仍是 0.1.6，电视端无改动

## [0.6.0] - 2026-12-21

### 安全与配对（P6 电视端猜码限流 + 日志脱敏，P7 两台电视互相踢）

- **P6 猜码限流。** 47231 对所有网卡开放，而配对码只有 6 位（100 万种），局域网里肯穷举迟早能撞上。现在电视端一分钟内累计 8 次 hello 失败就先不受理，回 `{"t":"err","r":"too-many"}`，并对手机端说明「电视暂时不受理配对 · 稍后重试」
  - 限流只挡「猜码」：**令牌对得上的手机直接放行**，不会被别人的失败连累
  - 这是靠「先验令牌再验码」的顺序实现的，不是特例代码
- **P6 日志脱敏。** `hello rejected code=… token=…` 和 `IME onCreate pairCode=…` 原来把配对码和令牌明文写进 logcat（logcat 谁都能读）。现在只留形状：`code=0**0(len=6) token=b**x(len=16)`，另加 `fails=N` 便于看限流
- **P7 两台电视不再互相踢。** `Prefs.clearImeToken(ip)` 原来无条件把「最后一次配对成功的令牌」一起清掉。家里两台电视时，连 B 失败一次（B 本来就没有条目）就会把 A 的唯一可用令牌抹掉，A 下次也变未配对。现在只有兜底那份**本来就属于这个 IP** 时才清
- 手机端遇到 `too-many` 不清本机令牌（那不是令牌失效），只提示稍后重试
- 输入法 0.1.6（versionCode 7），电视与手机同步安装

### 实测记录（P6）
- PC 侧脚本连 47231 发 10 次错误 hello：前 8 次 `bad-code`，第 9、10 次 `too-many`
- 电视 logcat：`hello fail limit reached, throttling for 60s`，且日志里码/令牌已脱敏

## [0.5.9] - 2026-12-21

### 改进（电视端整框替换的 IPC 次数 + 长文本误报，P5）
- **光标前后只读一次。** `replaceField()` 原来最坏情况读到 5 次光标前后（10 次 `InputConnection` 跨进程 IPC），全在主线程；现在开头读一次拿到 `before/after/length`，后面几招共用
- **验证改一条判断。** 原来每试一招都把整框重新读一遍比对；现在只查「光标前就是 text、光标后没字」，一次 IPC，也不受 4096 截断影响
- **长文本不再误报 `field-reject`。** 输入框里的字超过 4096 时，读回来是截断的，按截断长度删只删掉一截，验证自然不过。现在 `clearAroundCursor()` 读到上限就继续分块删（`MAX_DELETE_ROUNDS=8`），并保留 `clearAroundCursor hit max rounds` 日志
- **内容本来一致就一次都不写。** 重发同一条消息、或电视和手机本来就同步时，直接返回成功
- 输入法 0.1.5（versionCode 6），电视与手机同步安装

## [0.5.8] - 2026-12-21

### 修复（选 APK 卡主线程 + cache 里旧安装包越攒越多）
- **P2 整份拷贝挪出主线程。** `prepareApk()` 挂在 `OpenDocument` 的 ActivityResult 回调上，也就是本来就在主线程；一个 100MB 的包 `copyTo` 就是几百毫秒到几秒的彻底卡死（白屏、掉帧、滑动和震动全断）。现在整个准备过程走 `Dispatchers.IO`，UI 只是等结果
- **顺带：provider 只查一次。** 原来分两次 `resolver.query` 各查同样那两列（名字 / 大小），等于两倍的 provider IPC，合成一次
- **P3 `cacheDir/pending_install_*.apk` 不再泄漏。** 原来只在「装成功 / 装失败 / 取消签名冲突」时删；选了一个又换一个、选了不装直接退出、装到一半 App 被杀，文件就永久留在 cache。现在每回落新包之前先 `purgePendingInstalls()` 清掉旧的
- 输入法仍是 0.1.4，电视端无改动

## [0.5.7] - 2026-12-21

### 调整（连发太密，停不准 → 一格一格走）
- 0.5.6 把连发做成「一条 shell 发 2~3 格」，速度上去了（方向 8 格/秒、音量 13 格/秒），但**一次落地就是好几格**：焦点会一下子跳过中间位置，音量一次跳 3 格，松手根本停不到想要的那一格
- 现在批量步长回到 **1**（`DpadRepeatBurst`/`VolRepeatBurst` 都是 1），一格一格走，只是把节拍做成恒定均匀：**每格 240ms ≈ 4 格/秒**，起手第一格后多等 80ms（320ms），轻按一下只走一格
- 批量能力没删：`startRepeat(code, burst)` 与 `RemoteOps.keyEventBurst()` 都保留，改两个常量即可切回"长按飞速"
- P4（输入法端口生命周期）不受影响，输入法仍是 0.1.4

## [0.5.6] - 2026-12-21

### 改进（体检报告第一批：连发批量 + 输入法端口不再占死）
- **连发批量化（P1）。** 原来长按方向键/音量是「一格一条 shell」，而电视上 `input keyevent` 每次都要冷启动 ART——实测单发 211ms、同一条命令塞 3 个也才 225ms，等于第 2、3 个几乎白送。所以 `interval`(120ms) 永远被单发成本吃满，手感只有 4~5 格/秒
  - 现在一条 shell 里发多条：方向键 2 格/条、音量 3 格/条，起手第一发仍是单发（第一格立刻有反应，也确认方向没取反）
  - 等效节奏从 ~4.7 格/秒提到 ~8 格/秒（方向）/~13 格/秒（音量）
  - 批量故意不设大：松手时在途的那一条会整体落地，dpad 多发一格焦点就多走一格
- **输入法监听端口不再占死（P4）。** `onDestroy()` 原来只关了 client，`server` 从不 close。服务被系统销毁而进程还活着时，再 `onCreate` 的 `new ServerSocket(47231)` 抛 `BindException` 被 `catch (Throwable)` 静默吞掉——之后就没有任何监听者了，手机侧表现为「明明切到卡喵输入法却说连不上」，只能杀进程（而强停又会把默认输入法打回搜狗）
  - 新增 `closeServer()`，`onDestroy()` 里先 `running=false` 再关监听
  - `startServer()` 起监听前先收掉上一轮；改用手工 `ServerSocket()+setReuseAddress(true)+bind`，避免重启时 `TIME_WAIT` 绑不上
  - 绑定失败不再静默：日志会写明 `server bind fail: port 47231 already in use`
- 输入法 0.1.4（versionCode 5），电视与手机同步安装

## [0.5.5] - 2026-12-20

### 调整（去掉主页键下方那条重复的红字）
- 遥控页底部原来常驻一条红字，未连接时写「未连接电视，遥控不可用」——输入条已经分情况讲清楚了（连不上 / 没装输入法 / 不是默认 / 未配对…），这里再红一条只是重复，删掉
- 底部提示区保留**一次性动作反馈**（截屏已保存、按键发送失败、连发中止等），仍是 3 秒自动消失，不常驻
- 输入法无改动（仍为 0.1.3），只改手机端 UI

## [0.5.4] - 2026-12-19

### 修复（切到卡喵输入法了，手机还显示「未配对」）
- **根因一：令牌只按 IP 字符串存。** `Prefs.getImeToken(ip)` 用 IP 当键，电视换 IP（路由重启 DHCP 换址）或用户用另一条地址重新添加过这台电视，就等于「另一台电视」——hello 带空 token 出去，电视回 `bad-code`，手机进 `NeedPair`。现在除按 IP 存，还留一份「最后一次配对成功的令牌」兜底，换 IP 也先把这份拿出来试，对上即迁到新 IP 名下
- **根因二：电视已绑定过手机时，面板永不显示配对码。** 面板只有 `bound=false` 才 append `pairCode`，而服务端只认「token 对上」或「码对上」。手机一丢令牌就成了死锁：手机说没配对、电视说已绑定，谁也走不下去。现在只要有人来 hello 被拒，电视就把配对码**亮 2 分钟**（面板写「重新配对 123456 / 手机令牌失效 · 在手机上输一次这个码」），过时自动收回
- `bad-code` 回包补 `bound` 字段，手机据此区分「第一次配」与「令牌丢了/被别的手机顶了」，输入条文案分开：`需要配对 · 电视面板上有 6 位码` / `电视没认出这台手机 · 面板上已显示配对码`
- 配对成功后 `pairCodeUntil` 归零，面板立刻回到「已绑定手机」
- 输入法 0.1.3；`ImeLinkState.NeedPair` 由 object 改为 `data class(boundElsewhere)`

## [0.5.3] - 2026-12-19

### 调整（电视端输入法面板回归正常高度 + 原生底栏风格）
- 面板回到**96dp 正常高度**，去掉之前 180dp 的虚高和整块渐隐底衬，也不再半透明
- 文字**垂直居中**：到面板上沿与到电视下边框的距离相等（实测墨迹中心 1006.5px / 面板中心 1008.5px）
- 上沿**左、右两个圆角 24dp**，下沿贴屏幕不做圆角 —— 跟安卓原生底部弹出框一个路子
- 实底深空灰 `#2A2A2A`（浅色 `#F2F2F2`），压任何画面上文字都清楚
- 输入法版本 0.1.2；面板绘制入口从 `panelScrim()` 换成 `panelBackground()`

## [0.5.2] - 2026-12-19

### 改名（喵喵 → 卡喵）
- 手机端应用名：**卡喵TV助手**（`app_name`），全称「卡喵TV助手 · 无线电视装机」
- 电视端输入法名：**卡喵输入法**（`AndroidManifest` 的 label + 面板文字 + 手机端所有提示文案）
- 包名与组件名一律不动（`com.tvinstaller`、`com.maomao.ime.tv/.MaomaoImeService`），所以升级是覆盖安装、默认输入法与配对关系都不丢
- 内置输入法包随构建自动同步进 `assets`，改名后手机上一点「安装」装到电视的就是新版卡喵输入法

## [0.5.1] - 2026-12-19

### 改进（输入条文案按真实卡点分情况，不再直出 socket 原文）
- 以前不管卡在哪一层，输入条只会说「连接断开」「电视没开输入法或不在同一网络」，`Socket closed` 这类实现细节也直接甩到脸上。现在把状态拆成 9 个阶段，文案说「卡在哪一步、点一下会做什么」
- 判断顺序：设置里有没有 IP → ADB 通不通（连接中/连不上分开说）→ 装没装喵喵输入法 → **是不是默认输入法**（不是就点名「电视现在用的是「搜狗输入法」· 点一下切回喵喵」）→ 要不要配对 → 链路（重连中/通/没有输入框）
- 新增「电视上没有正在编辑的输入框」独立状态：链路通但写了没人接，和「链路断了」是两码事，提示改成「在电视上点一下输入框再回来」
- 查询失败（ADB 抽风）不再误报成「不是默认输入法」，而是「暂时读不到电视输入法状态 · 点一下重试」
- 点输入条的分派统一到一处：没 IP 说去哪配；没装直接进安装引导；没配对弹配对层；没框只提示不弹键盘（弹了也写不进去）；其余都是「查 → 不是就切 → 重连 → 再弹键盘」
- 「装没装 / 是不是默认」按 ADB 会话缓存，不再每次重绘都去 shell 里问；ADB 掉线或换电视时自动作废重查，装包/切默认后立即刷新

### 内部
- 新增 `ime/ImePresence.kt`（从 `ImePack.kt` 抽出）、`ime/ImeBarState.kt`（`ImeStage` + `imeBarState()` 纯函数，文案集中一处）
- `TvInputClient` 新增 `fieldMissing` 状态（电视回 `no-field` 置真，收到 `echo` 或新会话建立置假）

## [0.5.0] - 2026-12-19

### 调整（输入法底衬按「文字上缘」重排）
- 锚点改成**文字上缘**（面板 65% 高度处），那里不透明度固定 **80%**：字的上半截也有底衬，白底页面上的白字不会糊掉
- 锚点以上 0 → 0.80、锚点以下 0.80 → 1.00，两段都用 smoothstep（两端斜率为 0），顶端没有硬边、锚点处没有折角，过渡是圆润的
- 底色换成素色深空灰：夜间 `#2A2A2A`、白天 `#F2F2F2`（R=G=B，去掉原来偏蓝的 `#14161A`）；按钮底与选中色一并对齐成中性灰
- 曲线采样从 15 个色标加密到 21 个，渐变更顺

## [0.4.9] - 2026-12-19

### 新增（输入法面板改成渐隐底衬）
- 面板总高从 96dp 提到 180dp：底部 96dp 仍放内容（文字/按键位置一点没动），上面多出 84dp 的虚高空间
- 背景由实底改成**竖直渐变**：最底下实底，往上渐隐到全透明，看着像从画面里长出来
- 曲线用非线性（`alpha = t^1.7`，顶上 10% 全透明、底部 12% 实底），不是线性——理由见 `docs/maomao-ime-tv.md` 第 13 节：线性在 180dp 上会把中间一整段压灰、顶端还会留一道看得见的横线
- GradientDrawable 只能线性插值，所以把曲线采样成 15 个色标喂进去，观感接近曲线

## [0.4.8] - 2026-12-19

### 修复（遥控器把输入法切走后，手机点输入框切不回来）
- **根因：已连接时点输入框根本不检查输入法。** `TvInputBar` 里写的是「已连接 → 点一下只要焦点」，只有“未连接”才走 `openImeInput()` 那条查/切链路。配对好之后用遥控器切走输入法，链路常常还是连着的（电视端输入法进程没死、47231 还开着），于是手机只弹键盘、谁也不去把默认输入法切回来
- 改为：点输入框**无论连没连着**都先探一次 `default_input_method`。不是喵喵就 `ime set` 切回，切完断开旧会话重建一条（旧 socket 绑在上一个输入法实例上，写进去没人接），再弹键盘
- 输入条增加 `focusSignal`：确认完才 `requestFocus()`，不会出现「键盘已经弹出来、电视那边还没切好、打字掉地上」
- 「正在把电视切回喵喵输入法…」只在真要切的时候提示，平时点输入框不再闪一句“正在检查”

## [0.4.7] - 2026-12-19

### 修复（手机上一点安装，电视又变回白底旧面板）
- **根因：内置 IME 包是过期的。** `app/src/main/assets/maomao-ime.apk` 是手工拷贝的快照，面板改版后重新编译了输入法却忘了再拷一次，于是手机端资产里躺着 28193 字节的白底版（23:30），而最新构建是 28738 字节（23:44）。手机点安装 → 把旧包推回电视 → 面板又白又左对齐。电视上实装包的 MD5 `CC2BF4…` 与旧资产一致，和最新构建 `E78B91…` 不符，证据确凿
- 新增 Gradle 任务 `:app:syncImeApk`，挂在 `preBuild` 上：每次构建前自动把 `maomao-verify/ime/build/outputs/apk/debug/ime-debug.apk` 拷进 assets，从机制上杜绝手工同步遗漏
- 内置包已同步为最新构建（28738 字节，MD5 `E78B91…`）

## [0.4.6] - 2026-12-18

### 修复（点输入框连不上，屏幕上永远是「Socket closed」）
- **根因一：旧会话的收尾把新会话顶掉了。** `startSession` 会先 cancel 旧任务再关 socket，可旧任务的 `catch/finally` 还会跑一遍：它把自己「被关掉」时抛的 `Socket closed` 写进**新**会话的状态，还顺手把新 socket 关掉。于是每次重连都自己掐自己，状态永远停在 `Socket closed`。现在加了会话代号（generation），旧代号的 catch/finally 直接失效，不再碰 socket、不再改状态
- **根因二：失败后挂着的「2 秒后重连」任务没被取消。** 用户手动点输入框时它照样到点 `startSession`，把刚连好的会话又踢一次。现在 reconnect 任务单独持有，`connect()` / `disconnect()` 都会先掐掉它
- 点击输入框改为「查 → 切 → 连」一条链：探不到安装情况也按「不是默认」处理（`setDefault` 是幂等的），切完等 400ms 再连
- 新增 `TvInputClient.ensureConnected(ip)`：最多 3 轮、每轮等 4 秒，从系统输入法切回喵喵后电视进程/端口有延迟也不会一次失败就判死
- 点下去立刻有一句「正在检查电视输入法…」，不再点了没反应；彻底连不上时明确提示「电视上点一下输入框，再点这里」
- `imeChecking` 改用 try/finally 复位：中途抛异常不会再把这个标志永久卡在 true（卡住会让后续点击全被静默吞掉）

## [0.4.5] - 2026-12-18

### 新增（输入法：遥控器能自己退出来）
- **电视上按遥控器菜单键即可切回电视自带输入法**：喵喵输入法面板在的时候按 MENU，面板原地换成确认条「切回「搜狗输入法创维TV版」？　取消 / 切换」，左右选、OK 执行、返回撤销；确认后走系统 `switchInputMethod`，1.2 秒后回读默认输入法，没切成功会提示去电视设置里改
- 面板改为跟随电视系统夜间模式：深色底 #14161A / 浅字 #ECECEC / 强调绿 #35C08A，白天模式自动回浅底，不再写死浅米色
- 面板高度固定 96dp 单行，状态与操作提示合成一句居中显示，不再左对齐、不再把面板撑成两倍高

### 新增（手机端）
- **点输入框时若电视当前默认输入法不是喵喵，先自动切回喵喵再进输入**：之前装好了但被切到系统输入法时，点输入框会连不上，只能自己去电视设置里翻回来；现在一步到位，切不动会明说「请在电视设置里选喵喵输入法」

### 变更
- 移除手机端 `ImePack.otherImes()` / `restoreDefault()` 与「切回系统输入法」的残留逻辑（该功能只在电视端用遥控器完成，手机端不提供）
- 内置 IME apk 快照同步为包含菜单键切回的版本

## [0.4.4] - 2026-12-18

### 修复（震动模块整体返修）
- **力度档位真正生效了**：原来倍率是 1.0→1.45 往上乘，而基础振幅本来就在 210~255，乘完全被截到 255，五档实际一模一样。现在以最强为满量程往回让（0 档 0.70、每档 +7.5%、4 档 1.00），拖动条才有分辨力
- 「震动反馈」下面那句说明文案删掉，标题 + 档位 + 拖动条已经说清
- **根因一：脉冲太短，马达根本没转起来。** 之前为了「清脆」把每一记压到 8–9ms，系统确实记了 `played`，但这台机的线性马达起振要 15ms 以上，8ms 的请求手上是空的。现在全部抬到 20ms 以上（掠过 20ms、确认 26ms、锁定 32ms、关机 45ms）
- **根因二：震动被绑到了「发送成功」回调上。** ADB 一次 keyEvent 要几十毫秒，超时或失败就整条链路静默，观感就是「一点震动都没有」。现在震动在手势判定成立的那一刻立即发出，不等网络；发送失败另有失败震动
- **重记后轻记让路**：一次锁定/换向之后 130ms 内不再补轻记，避免两记相隔太近互相掐断，声音从「糊成一团」变回一记清晰的「哒」
- 方向区降到 14dp 的预判线就会震一记，轻滑不再静默；连发（方向、音量）每发一记，按住多久震多久
- 新增 debug 专用触感探针（`am broadcast -a com.tvinstaller.HAPTIC_PROBE --es kind bump`），用于在没有输入注入权限的机器上单独验证震动链路，release 包不含

### 新增
- **震动反馈力度可调（五档拖动条）**：设置页「主题」下方，「N / 5」实时显示，拖动只改草稿值，抬手才落档并按该档震一下；0 最轻、4 最强，只放大振幅不改时长，同档内所有类别手感统一
- 震动语汇归为五类：掠过 / 确认 / 锁定 / 模式 / 结果，14 处触发点全部按类别对齐
- 主题与震动的设置项排列保持一致

## [0.4.3] - 2026-12-17

### 变更
- **状态条右侧「切换」文字去掉，只留折线箭头**：整条本来就是可点的，两个字是重复信息；箭头放大到 24dp 并在框内上下居中，视觉上更像一个「展开」入口

## [0.4.2] - 2026-12-17

### 修复 / 打磨（代码体检 19 条清单的落地部分）
- **对比度全面拉起来**：状态条原来的白字压在浅绿/橙/红底上只有 2.3–3.2:1，现在统一改深色字（约 9:1）；主色 `#7B96B8` 压深到 `#5A7699`，白字按钮达到 4.6:1；次要文字 `#8A8378` 压深到 `#6E6859`
- **字号体系**：新增全局 Typography（正文 16 / 次要 14 / 说明 12.5 / 极小 12），全项目 11sp 归零，最小 12sp，200% 字体缩放下不再被截断
- **「使用中」标签**：原来标签字直接用浅绿当字色（2.3:1），改成深色字 + 更实的浅底
- **长按菜单按被长按的行定位**：不再写死 `top = 300dp`，贴着那一行出现，并做底部防出屏
- **错误提示与普通提示分开**：失败/超时用红字，普通提示中性色，且 3 秒自动消失（原来会一直挂在底部）
- **选择电视浮层补返回键**：按返回先收浮层，不再直接退出遥控页
- **输入法通道省电省带宽**：打字改成 50ms 去抖（原来每敲一个键发一包）；发送队列从无上限改为 8 且丢旧留新；加 15 秒 ping 心跳，掉线自动重连最多 3 次；写失败立即关 socket，读循环不再干等
- **底部弹层拖动不再每帧起协程**：拖动改普通状态累积，抬手才做回弹动画，长按拖动更跟手
- **截图缩略图降采样**：预览图按 1/2 尺寸解码（原来整张 1080×1920 全解，白占 8MB 内存）
- **离开遥控页释放输入回调**：不再让旧页面的回调挂着接数据
- 顺手清理：`TvInputBar` 去掉没用到的 `onNextField` 参数、输入条高度改 `heightIn`（大字体不裁切）；`Prefs.getDefaultIp()` 只解析一次列表；状态四色收敛成一个 `statusPalette()`，不再三处各写一遍

## [0.4.1] - 2026-12-17

### 变更
- **设置页改成清爽列表**：只留「备注名 + IP : 端口」，去掉默认单选圈、行内「连接」按钮和删除图标；右上角一个 ＋ 添加（备注名 / IP / 端口三项），点开即用
- **长按列表项出菜单**：菜单浮在屏幕中上偏右，两项——「编辑」（与添加同一个表单，信息预填好直接改）、「删除」；正在用的那台显示浅绿「使用中」标签
- **切电视挪到主页顶部**：顶部状态条显示当前电视的备注名（没填备注就显示 IP），点一下弹出已录入的电视列表，点哪台就切到哪台并记为默认；连不上时右侧「重试」单独可点，不再和切换抢点击
- **列表项不再堆按钮**：切换只从主页顶部走，设置页纯做标记维护

## [0.4.0] - 2026-12-17

### 新增
- **电视文字输入（手机当键盘）**：遥控页顶部新增一条 46dp 输入条，手机边打电视边显示，退格/改字不会叠加；两边内容与光标位置保持同步，切到另一个输入框时电视会把框里已有内容推回手机。走独立 TCP 通道（47231，行分隔 JSON），沿用 ADB 已连的电视 IP，只需输入一次电视面板上的 6 位配对码，之后靠令牌自动重连
- **内置「喵喵输入法」安装包**：输入法 APK 打进助手 assets，点一下即可装到电视并自动启用、设为默认，不用再自己去电视里选文件
- **未安装时先给安装引导**：点输入条时先查电视装没装喵喵输入法，没装就先弹「电视上还没装喵喵输入法」+ 一键安装，而不是直接要配对码（没装根本没有码可看）
- **安装页新增「安装喵喵输入法到电视」**：与选 APK 安装并列，卡片上直接显示当前状态（未装 / 已装但非默认 / 已装且为默认），可重复点按更新版本
- **装完自动切默认输入法**：ADB 可用 `ime enable` + `ime set` 直接改电视默认输入法；安装流程装完就切，已装但非默认时点卡片只切默认不重推包。万一电视 ROM 不允许 shell 改默认，提示用户手动选一次（「请到电视设置选喵喵输入法」），不假装成功

### 变更
- **配对弹层精简**：标题「输入配对码」+ 6 个 44dp 小格，弹层加 imePadding，键盘弹起不再遮挡
- **输入条右侧按钮改成「↵」**：圆角方框 + 回车箭头，与主页键同一套造型，取代原来与键盘回车重复的「上屏」按钮
- **手机端回车行为**：先把这一格内容落定，再请求电视切到下一格；切不动时不再清空手机输入框，避免「手机空了、电视还有字」

### 修复
- **退格导致文字重复叠加**（「123」退格变「12312」）：根因是组合态写法，很多电视 App 不维护组合态、收到就追加。改成整框替换后仍有坑——Flutter 类自绘 App 会忽略 `setSelection`，「选中全部再写」实际等于「追加」，一遇到框里已有内容就整条失败、看起来像「上不了屏」。现在先删掉光标前后所有字再一次性写入，三招递进，每招写完回读校验
- **切框把编辑会话弄死**：曾经为切框调用 `performEditorAction(DONE)`，Flutter App 收到就关掉这次编辑，输入法手里只剩死连接，之后所有文字都丢掉。现在切框只发无副作用的方向键
- **写失败不再静默**：电视没开输入框或输入框拒收时会回错误码，手机提示「电视上没有正在编辑的输入框」，不再假装已上屏
- **配对码随进程重启变化**：改为存在本地，进程被系统回收重启后码不变；同时允许凭码覆盖旧令牌，换手机/重装 App 不用再去电视上清配对

### 说明
- 电视横屏会被系统判成全屏输入法：强制 `onEvaluateFullscreenMode` 返回 false，面板保持 96dp 薄条
- 电视输入法面板不抢焦点：遥控方向键原样转交 App，切框不会因为输入法挂着而失灵
- 电视面板上的配对码字号放大到 48，说明文字 26，沙发距离可读

## [0.3.0] - 2026-12-16

### 移除
- **应用列表（应用管理）整块功能移除**：底部导航不再有「应用」入口，`AppsScreen`、应用详情弹层 `AppDetailSheet`、字母徽章 `AppIcon`、应用列表数据层 `AppRepository`、应用操作 `AppOps`、`AppInfo` 模型、`AppsNavIcon` 图标一并删除；相关无用字符串与 README 描述同步清理。原因：电视 ROM 的 `dumpsys` 不输出应用名与图标，列表只能显示 `com.xxx` 包名 + 字母徽章，可用性太低，而补齐名称/图标需要逐个拉 APK 解析，代价不值得

### 变更
- **底部导航由三项缩为两项**：只剩「安装」「设置」，两枚图标按整条胶囊等分（各占一半、横纵居中），间距随宽度自适应
- **使用说明入口图标改为线条绘制**：右上角那枚感叹号从「文字 + 描边圆」换成手绘线条（圆环 + 竖线 + 圆点，圆头描边、不填充），视觉主体收到 20dp、触控热区 34dp，线宽比例与底栏图标同一套（8%），颜色也统一用 `onSurfaceVariant`，和底栏两枚图标看起来是一家的

### 新增
- **遥控页使用说明**：标题行右上角加一枚圆形感叹号入口，点击从底部弹出说明，按分区写清每个手势的触发方式（关机按住 1.5 秒、音量左右滑与上滑静音、方向区按住即走、OK/主页 0.4 秒抬手窗口、主页左右滑出返回与菜单）

### 修复
- **弹层内容被悬浮底栏压住**：说明弹层与安装弹层都是贴底浮层，而悬浮胶囊底栏叠在最上层，会盖掉最后几行。现在浮层展开时底栏自动收起、收起后再回来（遥控页通过 `onOverlayChange` 通知主页）
- **底部弹层与手势条「断层」**：原来用的 `ModalBottomSheet` 跑在独立的 Dialog 窗口里，那层窗口在手势条区域的颜色不受本 App 控制，弹层底色和手势条背后永远差一层色阶。改为自写的窗口内浮层 `AppSheet`（遮罩 + 贴底大圆角面板），底色直接铺到屏幕最下沿、手势条浮在同一块底色上；顶部横条可下拉关闭，遮罩与返回键也能关。使用说明与安装 APK 两个弹层都已切换，不再依赖 Material 的弹层窗口

## [0.2.1] - 2026-12-16

### 修复
- **底部白带割裂**：手势条（小黑条）所在的那条区域原来露出一道比页面更白的横带。两处一起治——①根容器铺主题底色（`MaterialTheme.colorScheme.background`），任何页面背景没铺满也不会露窗口白底；②关掉导航栏的「对比度遮罩」（`window.isNavigationBarContrastEnforced = false`），这是那道白带的直接来源。页面底色现在一直铺到屏幕最下沿，手势条直接浮在底色上；`themes.xml` 的 `windowBackground` 与 Compose 背景色也已对齐（浅色 `#F6F4F0`／深色 `#20242B`）

### 新增
- **音量键上滑静音**：在音量区向上滑过 22dp 即发一次 `KEYCODE_VOLUME_MUTE` 切换静音，键面中央浮出「静音」字样并亮起外圈光环，一次手势只切一次、抬手复位
- **音量区分割线**：音量键独占一区，上下各一条渐隐分割线，与 OK 区、主页区共三条线，遥控页正式变为 **四分区**

### 变更
- **遥控页改为四分区**：最上区「关机 + 截屏」两枚 68dp 方块 → 分割线 → **音量区（独占，68dp，与主页键同尺寸，触控热区整行 96dp 高）** → 分割线 → 中区 OK（76dp 圆键）→ 分割线 → 下区主页（含左右滑出返回／菜单）
- **音量交互改回滑动**：在音量区左滑减、右滑加（越过 12dp 阈值锁方向，之后每 150ms 连发一格并轻震），按下即整键放大到 106% 并提亮，锁定方向后键面分裂显示「◀ − / ▶ ＋」两侧方向位，被选中的一侧提亮到 34%、键底扫动条朝该方向推进；跨中线自动换向。取代上一版「按下即分裂、需按左半或右半」的判定方式
- **线距改为「边缘等距」**：原来按「按键中心到线」等距（68dp 键的缝 30dp、76dp 的 OK 只留 26dp，看起来 OK 区被挤）。改为**每个键的边缘到最近分割线的距离一律相等**，默认 48dp；屏太矮时按可用高度等比压缩（下限 16dp），音量键因热区比键高 28dp，上下各扣掉热区余量，视觉上仍与其它键同缝
- **工具条并入布局流**：删除独立 `RemoteToolBar`，关机与截屏两键直接内联进最上区，不再有额外的空 Spacer 占位
- **OK／主页改为「抬手才确认」的单击窗口**：按下不再立即触发，手指在 **400ms 内抬起**才算一次点击（OK 发确认、主页发主页）；超过 400ms 还按着没滑，就判定为「按住了在犹豫」，抬手**不再触发**，主页键会给一记长震提示作废。滑动逻辑不变——按下后一旦越过阈值滑动，仍然立刻发方向／返回／菜单，不等抬手
- **上区两键三等分**：关机与截屏整行铺开，左留白 = 两键间距 = 右留白，屏幕宽度被平均分成 3 份（原先挤在中线两侧、间距仅 28dp）

## [0.2.0] - 2026-12-15

### 新增
- **截图缩略图**：截屏成功后在截屏键正上方 14dp 处浮出一张 120dp 宽、12dp 圆角带阴影的缩略图，2 秒后自动消失，抬手即可确认截到的是哪一帧
- **音量键拖动反馈**：手指落在音量块上，整键放大到 106% 并整体提亮；左右拖动时对应那半压一层亮光、`−`／`＋` 字号跳到 18sp，键底出现一条白色扫动条朝拖动方向反复推进，明确表示「正在连续调音量」；抬手立刻复原
- **方向按压反馈**：OK 区锁定方向后，OK 键收缩到 90% 并向该方向推出 9dp（摇杆手感），键面文字同时换成 ▲／▼／◀／▶，方向轨道照旧点亮；松手回到 OK 并弹回原位
- **遥控上排工具条**：分割线上方新增一栏工具键——音量、关机、截屏，三枚均为 68dp 方块 / 22dp 圆角 / 1.5dp 白描边，与下方主页键同一规格；配色沿用按键色系（音量紫、关机砖红、截屏青），未连接整组降到 40% 透明度
- **音量键改拖动调音**：在音量方块上水平拖动，右滑音量加、左滑音量减（越过 12dp 阈值即锁定方向并连发，回到中位停止），轻点一下加一格；拖动时对应那半边的「−／＋」点亮
- **关机键长按 2 秒 + 聚拢动效**：按下后一圈光环从四周向键心收拢、8 条径向短线同步内收，走满 2 秒、光环收进按键内才真正发出关机键；中途松手立即归零取消
- **三段区域与统一线距**：遥控页按「上区工具条 / 中区 OK / 下区主页」排布，两条分割线改为布局元素，任一区按键中心到最近线的距离严格相等（76dp），OK 键正好居中于两线之间；上区三个键左右间距放大到 28dp
- **应用内在线更新**：接入 Gitee + GitHub 双端 Release 检测（同版本优先 Gitee），启动延迟 5s 自动检查、24h 节流；发现新版弹窗展示更新说明，支持下载进度、失败重试与 FileProvider 一键覆盖安装；设置页新增「检查更新」入口（当前版本 + 手动检查结果提示）；独立 `update_prefs` 记录上次检查时间与已忽略版本，检测失败全程静默
- **品牌更名「TV助手」**：应用名由「轻装」改为「TV助手」，启用全新电视元素圆角 Logo（紫灰底 + 白色电视描边 + 屏内应用方块，整体留安全边距）

### 变更
- **分割线改到工具条下方**：工具条在线上方、OK 区在线下方，线仍与中分线同款渐隐，OK 区上边界按第一条分割线实时计算（不再按工具条底边留白）
- **截图键并入工具条**：顶栏只留应用名与连接状态条，截图从右上角小方块改为工具条里的同规格方块（24dp 相机图标 + 「截屏」，截屏中显示旋转圆环）
- **方向轨道跟随实测位置**：OK 键圆心不再按固定距底常量计算，改为读 OK 键的实测坐标，上方工具条改变高度后轨道自动对齐
- **导航重构**：遥控升为常驻主页；底部悬浮导航条（安装/应用/设置），安装为底部弹层、应用/设置为全屏页（顶栏返回键 + 系统手势返回）
- **底栏图标化**：去掉文字标签，三枚图标放大到 28dp，每项在可点区域内横纵双向居中；导航条高度 68→64dp
- **设置页重做**：连接三角形改文字状态胶囊（连接/连接中/已连接）；主题改三段横向分段按钮；IP 拆主副行消除折行溢出
- **应用列表**：删除 SharedPreferences 持久化缓存，每次进入都现拉（后台加载 + 失败可重试）
- **遥控页精修**：顶栏「遥控」文字标题改为遥控器 logo（无文字）；方向键十字间距 16→24dp 发散，不再聚拢；截屏按钮移出顶栏、另起一行置于「已连接」下方右上角、尺寸放大至 64dp（与遥控按键相当）；截图中显示旋转圆环动效、成功/失败自动停止
- **设置页**：移除主题选择框下方多余的说明文案（浅色/深色语义已自明）
- **遥控页按键统一**：方向键 / OK / 返回 / 主页 / 菜单 / 截屏 **全部 72dp 同尺寸**（此前方向键 76、OK 92、功能键 60 的差异层级已取消），图标统一 32dp；每枚按键加 **1.5dp 浅白描边**（45% 透明度）勾勒边界；功能键改用 `SpaceEvenly` 均分整行
- **顶栏改为应用名文字**（`R.string.app_name`），移除左上角遥控器 logo（`RemoteLogoIcon` 删除）
- **截屏按钮改圆角方块**（20dp 圆角，非圆形，72dp 与按键等大），内含相机图标 + 「截屏」文字；截屏中图标换旋转圆环并显示「截屏中」，未连接/进行中整键降到 55% 透明度

### 移除
- **文字输入功能**（发送文字弹层）整体移除：`input text` 会被电视中文输入法的中文标点与拼音合成改写（实测 `a.b/c,d@e:f` → `阿巴、吃，的＠额：`），无法在不改动电视输入法状态的前提下修复

### 修复
- **截屏一直转圈、永远不结束**：原实现把整张 PNG 转成 base64 经 shell 文本通道回传，电视大屏截图动辄 3MB、base64 后近 4MB，PTY 读取迟迟不 EOF，`takeShot` 一直挂着、按钮常驻转圈。改为「设备端 `screencap -p` 落盘 → ADB sync 协议 `pull` 直传二进制 → 读完即删」，并给 `takeShot` 加 15 秒超时兜底，超时/失败统一提示「截屏失败或超时，请检查连接后重试」并复位按钮
- **截屏按钮「只有一个圆框、没有图标」**：相机图标用了 `colorScheme.primary`，与按钮底色同色 → 视觉上完全消失。改为显式白色
- 连接稳定性：心跳 15s→5s、回到前台立即探活、掉线即置灰并唤醒重连、2/3/5/8/12/15s 指数退避、连接超时 10s→4s、会话代次丢弃旧 socket 迟到异常、网络事件联动、状态条不再橙红抖动

## [0.1.4] - 2026-10-30

### 优化
- 应用更名为「轻装」（简单含蓄；主页标题同步更新，`app_full_name` 保留全称）
- 沉浸式适配：`enableEdgeToEdge` + 各页面 `statusBarsPadding`/`navigationBarsPadding`——顶栏不再遮挡状态栏时间，内容延伸至底部小白条（背景同色沉浸）；状态栏/导航栏图标明暗跟随主题三档自动切换
- 遥控页布局重排：方向键十字 + 功能键（返回/主页/菜单）全部集中在页面**上方**；「截屏并保存」按钮上移至输入框**上方**；文本输入框沉底
- 主页安装/遥控 FAB 增加导航栏避让，不被小白条遮挡
- **应用列表缓存**：启动直接显示上次拉取的列表（SharedPreferences 持久化），不再每次重新载入；需要更新时点右上角刷新按钮手动重拉并刷新缓存
- 应用图标改为**多彩首字母徽章**（按包名稳定取色，系统/第三方统一彩色）；移除系统应用的灰色样式与「系统」标签
- 遥控输入框：移除占位文案（只留输入框），与「发送」按钮同高（48dp）同风格；键盘弹出时页面自动上移（`imePadding`），输入框不再被输入法遮挡

### 修复
- 手势/按键返回误退出：设置页、遥控页、安装页内手势返回（系统 Back）现在先回主页，仅主页返回才退出应用（`BackHandler`）

## [0.1.3] - 2026-10-30

### 新增（阶段 7 发布准备）
- README.md：项目简介、功能表格、快速开始（含创维酷开开启 ADB 调试与固定电视 IP 步骤）、构建方法、技术栈、权限说明
- LICENSE：MIT（Copyright (c) 2026 JiyeJie）
- Release 签名配置：根目录 `keystore.properties` 条件读取（缺文件自动跳过签名，保证开源 CI 可构建），keystore 与密码均不入 git
- keystore 生成：`keystore/tvinstaller-release.jks`（RSA 2048、alias tvinstaller、validity 10000 天），密码存 `keystore/PASSWORD.txt`（不入库，请妥善保管）

### 验收（手机 144 Redmi HyperOS + 电视 84 创维酷开 Android 13 双端在线）
- 手机 App 无线 ADB 自动连接电视 84 成功，电视第三方应用列表完整拉取到手机（当贝市场/飞牛音乐TV/clash/YouTube TV 等）
- 遥控页全 UI 渲染 ✓：十字方向键 + OK、返回/主页/菜单（青灰/紫灰/砖红）、文本输入与发送、截屏并保存，单页一屏
- 设置页全 UI 渲染 ✓：已连接 84 状态条、IP 条目（默认/已连接徽标、连接/删除按钮）、IP 录入校验、主题三档
- 主题三档切换验证 ✓：注入 theme_mode=dark/light 对比截图，浅色（莫兰迪）/深色（墨玉）渲染正确
- 电视端 `input keyevent` 实测可用（exit 0，遥控功能链路成立；之前"无线禁 input"为手机 HyperOS 结论）
- Release 包 `assembleRelease` 构建成功，`apksigner verify` 证书校验通过（CN=JiyeJie）

### 待用户手测（无线 ADB 无法模拟点击的交互）
- 遥控方向键/功能键/文本发送实际点按 → 电视响应
- 「截屏并保存」按钮 → 手机相册生成截图
- 手机选 APK → 安装到电视全流程（SAF 选择无法自动化）

### 说明
- 调试钩子（`am start --es start REMOTE/SETTINGS`）保留至发布前移除
- GitHub 仓库创建与 Release 发布待用户确认（仓库名/可见性）

## [0.1.2] - 2026-10-30

### 新增
- 遥控页（阶段 5，全屏单页）：方向键十字（上/下/左/右/OK，keyevent 19-23）+ 功能键（返回 4/主页 3/菜单 82）、文本输入发送（shell 单引号安全转义，支持空格/特殊字符）、截屏并保存（screencap → base64 回传 → MediaStore 写入「相册/电视截屏」，Android 10+ 免存储权限，低版本自动请求权限）
- 设置页（阶段 6，全屏单页）：电视 IP 列表管理（默认徽标/设为默认/删除/连接，自动连接默认 IP）、手动录入 IP（IPv4 格式校验 + 端口默认 5555）、主题三档（浅色/深色/跟随系统）即时生效全页面换肤
- 主页：右下遥控 FAB、右上设置入口（三点菜单）；移除临时 IP 输入框（连接管理收归设置页）
- 调试钩子：MainActivity 支持 `am start --es start REMOTE/SETTINGS` 直达页面（供无线 ADB 无 input 注入时截图验证，发布前移除）

### 说明
- 阶段 5/6 代码编译通过（assembleDebug）；因测试手机离线，遥控/设置页真机交互验证待设备在线或阶段 7 电视验收时补齐

## [0.1.1] - 2026-10-30

### 修复
- 安装页选择 APK 后闪退（根因：SAF 返回后查询 Cursor 未 `moveToFirst()` 即 `getString()`，抛 `CursorIndexOutOfBoundsException: Index -1`）：
  - 两处 Cursor 查询（文件名/大小）均加 `moveToFirst()` + 列索引判空
  - `prepareApk` 整体 try-catch，异常不再闪退而是显示友好错误
  - Cursor 查询改用显式投影列（DISPLAY_NAME/SIZE），消除列布局不匹配
- 主页应用列表保存崩溃（根因：`apps` 用 `rememberSaveable` 保存非 Parcelable 的 `List<AppInfo>`，打开文件选择器触发 onStop 状态保存时崩溃）——改为 `remember`
- 排查记录：用户侧反复崩溃实为测试包旧版残留（`/sdcard/Download/app-debug.apk` 为旧版 tvinstaller 自身，安装即覆盖新版并杀掉运行中的进程），与代码修复本身无关

## [0.1.0] - 2026-10-30

### 新增
- 工程骨架：Kotlin + Jetpack Compose + Material3，单模块包分层，minSdk 26（Android 8.0+）
- 双主题系统：莫兰迪柔彩（浅色）/ 墨玉深彩（深色）/ 跟随系统 三档切换
- 主题色板完整定义（背景/表面/主色/强调/功能键/状态语义色）
- 自适应启动图标（电视造型，主色背景）
- 全局阿里云镜像仓库兼容（PREFER_SETTINGS 模式）
- ADB 连接层：dadb 2.0 直连（不内置 adb 二进制），状态机 StateFlow（未配置/未连接/连接中/等待授权/已连接/连接失败）
- RSA 密钥对自动生成并持久化于应用私有目录（首次连接需电视端授权确认）
- 连接超时 10s + TCP 失败自动重试 1 次
- SharedPreferences 数据层：IP 列表（多条 + 默认标记）/ 主题模式持久化
- 顶部连接状态条（绿/橙/红/灰语义色，自动适配深浅主题）
- 应用启动自动连接默认 IP
- 主页应用列表：ADB 拉取全部应用（兼容新旧 pm 输出格式），第三方/系统筛选，应用名+版本号+占位图标，仅主页可滚动
- 连接成功后自动加载应用列表，支持手动刷新
- 安装页（全屏单页）：SAF 选择 APK → 解析包信息（包名/版本/大小）→ 一键安装（install -r -d），实时进度 + 结果分类提示（成功/签名冲突/失败）
- 签名冲突自动提示：确认后先卸载再重装
- 最近安装记录：保存最近 2 条（文件名/结果/时间），支持一键重装
- 文件授权持久化：takePersistableUriPermission 保持文件访问权限，快速重装不再重复授权
- 主页左下安装 FAB + 手写导航（主页/安装页）
- 应用详情底部弹层（阶段 4）：点击列表项弹出，单页不滚动；第三方应用提供 打开/卸载/禁用/清空缓存，系统应用仅 打开/禁用
- ADB 应用管理封装 AppOps：打开（resolve-activity 解析启动页 + am start，失败回退 monkey）、卸载（pm uninstall）、禁用（pm disable-user --user 0，取代原计划 pm uninstall --user 0，语义等效且输出明确）、清缓存（pm clear）
- 危险操作确认对话框（卸载/禁用/清缓存），操作结果即时反馈（成功绿/失败红），卸载成功自动刷新列表
- 真机验证：第三方/系统弹层 UI、打开/卸载/禁用命令链路通过（手机 144）；pm clear 在 Android 15 上 shell 无 CLEAR_APP_USER_DATA 权限（ROM 限制），酷开电视行为留待阶段 7 验收
- 自动连接全局化：启动自动连接从主页移至 Application 级（App 启动即连默认 IP，安装页/后续页面同样生效）
