# 卡喵TV助手 · 项目体检报告（0.5.5 / 卡喵输入法 0.1.3）

体检日期：2026-12-20　范围：`D:\Doubao\adb`（手机端）+ `D:\Doubao\maomao-verify`（电视端 IME）
本报告只做分析，未改动任何代码。

---

## 一、结论先说

整体结构比看上去健康：ADB 会话代次、输入法链路 generation、配对令牌兜底、`ImeBarState` 纯函数这几处，都是"踩过坑之后正确收敛"的写法，不需要动。

真正值得动手的是三类：

1. **电视端按键连发的批量化没接上**——写了 `keyEventBurst` 但全仓 0 引用，长按方向/音量实际被 `input` 冷启动拖到 100~300ms/发。
2. **选 APK 在主线程整份拷贝**，且临时包永不清理。
3. **输入法 TV 端 `ServerSocket` 从不关闭**，服务重建后端口永久占死——这是"偶发连不上/像没配对"的一条真实隐藏路径。

---

## 二、问题清单（按收益/风险比排序）

### P1　连发按键没有走批量通道，实际间隔是被单发延迟决定的

- **问题编号**：P1
- **所在位置**：`app/src/main/java/com/tvinstaller/ui/remote/RemoteScreen.kt` `startRepeat()`（约 499–524 行）；`app/src/main/java/com/tvinstaller/adb/RemoteOps.kt` `keyEvent()` / `keyEventBurst()`
- **现象/依据**：`startRepeat` 每轮只发一次 `RemoteOps.keyEvent(it, code)`，即一条 `input keyevent <code>` 的独立 shell。`RemoteOps.kt` 第 41 行注释自述"Android 的 `input` 命令每次执行都要冷启动一次 ART 虚拟机（100~300ms）"，为此专门写了 `keyEventBurst(dadb, code, count)`——但全仓搜索 `keyEventBurst` 结果为 **0 处引用**，是死代码。循环里 `delay((interval - cost).coerceAtLeast(0))`，`cost` 已经是 100~300ms，`interval=120/170ms` 永远被吃满，所以目标节奏根本没达到。
- **影响**：交互流畅度（核心体验）。长按方向键/音量键"按了半天只走几格"、"一顿一顿"，根源在这里，不在手势阈值。
- **严重程度**：高
- **修复思路**：方向/音量进入锁定态后改走 `keyEventBurst`，一次 shell 塞 2~3 个 keycode（首发送单发确认方向，之后批量），松手立即 `stopRepeat`，做到"松手即停"。
- **改动风险**：批量会放大"松手后多发几格"。只在"已锁定"阶段批量、并且把手势循环里的 `stopRepeat()` 保持在 `finally`（现已是）即可控。
- **是否需要数据/验证**：需要。改前先在电视上长按音量 2 秒，数屏幕音量条/秒作为基线（预计 3~5 格/秒）；改后目标 ≥10 格/秒，且松手立刻停。

### P2　选完 APK 在主线程整份拷贝 + 两次 ContentResolver 查询

- **问题编号**：P2
- **所在位置**：`app/src/main/java/com/tvinstaller/ui/install/InstallSheet.kt` `prepareApk()`（527–595 行）；调用点 `openApk` 回调（178–194 行）
- **现象/依据**：`ActivityResultContracts.OpenDocument()` 的回调在主线程；`prepareApk` 里直接 `resolver.openInputStream(uri).use { input.copyTo(output) }` 把一个几十~上百 MB 的 APK 全量拷进 `cacheDir`，同一函数里还对着同一个 uri 调了两次 `resolver.query(...)`（第一次取名、第二次取大小，代码重复且多一次 IPC）。
- **影响**：卡顿 / 潜在 ANR。选完大包后界面冻结几百毫秒到数秒，用户会以为"点了没反应"又点一次。
- **严重程度**：高
- **修复思路**：拷贝+解析移到 `Dispatchers.IO`，期间显示"正在准备安装包…"并禁用再次选包；`query` 合并成一次同时读 `DISPLAY_NAME` 与 `SIZE`。
- **改动风险**：低。唯一要注意的是"准备中"状态要锁住"开始安装"按钮和关闭动作。
- **是否需要数据/验证**：需要。选一个 100MB+ 的 APK，`adb shell dumpsys gfxinfo com.tvinstaller framestats` 看有没有 >100ms 的长帧。

### P3　待装 APK 的临时文件只在"装完"时才删

- **问题编号**：P3
- **所在位置**：`InstallSheet.kt` `prepareApk()` 生成的 `cacheDir/pending_install_<ts>.apk`；删除点只有 218 / 229 / 253 / 259 / 506 行
- **现象/依据**：只有"安装成功 / 安装失败 / 签名冲突取消"三条路径会 `file.delete()`。用户选完文件后直接关掉弹层、或者重新选另一个包（`selectedFile` 被覆盖），旧的那个 `pending_install_*.apk` 就永久留在缓存里。
- **影响**：存储无上限增长。按常用量（每台电视几个包、每个几十 MB）很快能吃掉几百 MB。
- **严重程度**：中
- **修复思路**：选新包前先删上一个；`AppSheet` 关闭时删当前；App 启动时扫一遍 `cacheDir` 清 `pending_install_*`。
- **改动风险**：低（注意"最近安装重装"用的是 uri 不是这个临时文件，不受影响）。
- **是否需要数据/验证**：需要。连续选 3 个包再关弹层，`adb shell du -sh /data/data/com.tvinstaller/cache` 不应累积。

### P4　输入法 TV 端 ServerSocket 从不关闭，服务重建后端口永久占死

- **问题编号**：P4
- **所在位置**：`D:\Doubao\maomao-verify\ime\src\main\java\com\maomao\ime\tv\MaomaoImeService.java` `startServer()`（569–589 行）、`onDestroy()`（557–565 行）
- **现象/依据**：`startServer()` 里 `server = new ServerSocket(PORT)`，accept 线程阻塞等待。`onDestroy()` 只调 `closeQuietly()`（关的是 `client`），**`server` 既没 close 也没置 null**。于是：服务被系统销毁但进程还活着 → 端口仍被那条 accept 线程握着 → 同进程再次 `onCreate` → `new ServerSocket(PORT)` 抛 `BindException` → 被 `catch (Throwable e)` 吞掉、线程退出、`running` 仍为 true。此后**没有任何监听者**，手机侧表现为"连接被拒 / 一直连不上"，而且会被 `ImeBarState` 归到 `AdbDown` 或 `Failed`，看起来像网络问题或没配对。
- **影响**：稳定性。这是"明明切到卡喵输入法了手机还说连不上"这一类偶发里，代码层面能确定的一条真实路径，且只有杀进程才能恢复（而 `force-stop` 又会把默认输入法打回搜狗）。
- **严重程度**：高
- **修复思路**：`onDestroy()` 里 `close()` 掉 `server` 并置 null、`running=false`；`startServer()` 前若 `server != null` 先关；`new ServerSocket(PORT)` 加 `setReuseAddress(true)`，bind 失败时记一条明确日志（`server bind fail`）而不是静默 catch。
- **改动风险**：低，只动生命周期收尾与日志。
- **是否需要数据/验证**：需要。改后在 `logcat -s MaomaoIme` 里确认每次服务重建都能看到 `server listening on 47231`，且不出现 `BindException`。

### P5　电视端每次打字把整框读三遍，且 4096 字上限会误判

- **问题编号**：P5
- **所在位置**：`MaomaoImeService.java` `replaceField()`（741–774 行）、`readFieldText()`（728–732 行）、`applyText()`（691–716 行）
- **现象/依据**：`applyText` 把整段替换丢到主线程（`main.post`）。`replaceField` 一进来先 `readFieldText(ic)`（内部两次 `getTextBeforeCursor/AfterCursor(4096)` IPC），随后"第一招"再读一次 before/after 并"写完再读一次校验"；不成功走"第二招"再读；"第三招"又读两次。最坏情况一条 `text` 包 ≈ 8 次 InputConnection 跨进程调用，全部在主线程。同时 `readFieldText` 上限 4096，长文本输入框（文章、长地址）内容超过 4096 时比较必然不等，会误判成"写失败"并触发 `err field-reject`，手机上看到"这个输入框不接受外部写入"。
- **影响**：电视端主线程卡顿（面板"跟不上手"），长文本场景直接误报错。
- **严重程度**：中
- **修复思路**：写完只在必要时校验（用一次局部读或信任 `commitText` 返回值）；把"这台 App 用第几招能成"记成一次成功后的策略缓存，之后直接走那一招；4096 提到 8192 或按 `EditorInfo.initialSelStart` 分段。
- **改动风险**：中。这块是专门为 Flutter/自绘输入框打的补丁（注释里写了踩坑史），动它必须逐 App 回归。
- **是否需要数据/验证**：需要。现在 `applyText` 已经打了 `cost=xx ms` 日志，先采 20 条做基线，改后对比；再在 TestForm 和一个 Flutter App 里各输 200 字长句。

### P6　输入法 47231：明文 + 6 位码无限次尝试 + 日志打令牌

- **问题编号**：P6
- **所在位置**：`MaomaoImeService.java` `startServer()`（监听全部网卡）、hello 分支（608–653 行）、`onCreate()` 的 `Log.i(TAG, "IME onCreate pairCode=" + pairCode)`（115 行）
- **现象/依据**：`new ServerSocket(PORT)` 绑定所有网卡；hello 失败没有任何次数或频率限制，配对码固定 6 位且永久存在 prefs（重启不变）；失败日志 `Log.i(TAG, "hello rejected code=" + code + " token=" + o.optString("token") + ...)` 直接把手机令牌写进 logcat，配对码也在启动日志里。
- **影响**：安全。同一局域网（含访客 WiFi）任何人可以爆破 6 位码接管跨屏输入——等于能往电视输入框里打字并提交（登录框、搜索框）。logcat 对同机 App 可读，令牌等于半公开。
- **严重程度**：中（家庭内网可控，但账号/密码类输入框在场时后果重）
- **修复思路**：失败限流（如 5 次/分钟后指数延时）；配对码延长到 8 位或定期轮换；日志只打长度/前 4 位；配对成功后的会话可选加一次挑战应答。
- **改动风险**：中。限流可能把用户自己锁在外面，必须保留"面板上手动刷新配对码"的逃生口。
- **是否需要数据/验证**：需要。写个脚本连发 20 次错码看是否被拒；`logcat` 里确认不再出现完整 token。

### P7　"最后一次令牌"跨 IP 兜底，多电视场景会互相踢

- **问题编号**：P7
- **所在位置**：`app/src/main/java/com/tvinstaller/data/Prefs.kt` `getImeToken()`（152–153 行）、`clearImeToken()`（162–170 行）
- **现象/依据**：按 IP 找不到令牌时无条件回落到 `ime_token_last`，不校验这台 IP 是否就是当初配对的那台。只有一台电视时这是正确的救急设计；一旦用户加了第二台电视（你的环境里就有创维 A7E 和另一台设备），B 电视会拿 A 的令牌去 hello → 被拒 → 「码不对」分支里 `prefs.clearImeToken(ip)`，而 `clearImeToken` 在"要清的正好是 last 那份"时会把兜底一起删（166–169 行）→ A 的令牌也丢了，A 又要重配一次。
- **影响**：多电视场景互相顶掉配对，表现为"配好一台，另一台一配，第一台又没配对了"。
- **严重程度**：中
- **修复思路**：兜底只在"电视列表只有一台"或"`ime_token_last_ip` 与当前 IP 属于同一台（同型号/同一次添加记录）"时启用；`clearImeToken` 只清该 IP 那份，不连带清兜底。
- **改动风险**：低，但会牺牲一部分"电视换 IP 自动恢复"的场景，需要保留按设备标识匹配的路径。
- **是否需要数据/验证**：需要。造两条 IP 各配一次，确认 A 的令牌在 B 配对后仍在。

### P8　输入法安装/切换逻辑写了两份，已经开始分叉

- **问题编号**：P8
- **所在位置**：`RemoteScreen.kt` `installIme()`（390–422 行）vs `InstallSheet.kt` `installIme()`（121–174 行）
- **现象/依据**：两处都是同一套流程：`probe` → 已装未默认就 `setDefault` → 否则 `ImePack.install` → 刷新 presence → 延时 → `ensureConnected`。但状态变量、提示文案、失败分支各写一套：遥控页用 `imeStage/imeInstallError/imePresence`，安装弹层用 `imeStage/imeTip/imeTipOk`；文案也不同（"卡喵输入法已装好" vs "卡喵输入法已装好并设为默认"）。这轮加文案时就必须改两处。
- **影响**：可维护性，典型"改一处漏一处"。
- **严重程度**：中
- **修复思路**：抽一个 `ImeInstaller`（或给 `TvInputClient` 加 `ensureInstalledAndDefault(): Flow<Stage>`），两个 UI 只订阅同一份状态。
- **改动风险**：中，两条入口的文案会统一，需要一起回归。
- **是否需要数据/验证**：需要。两条入口 × 三种前置状态（未装 / 已装非默认 / 已装默认）共 6 条路径手测。

### P9　RemoteScreen 一个文件 2103 行，单函数约 1180 行

- **问题编号**：P9
- **所在位置**：`app/src/main/java/com/tvinstaller/ui/remote/RemoteScreen.kt`
- **现象/依据**：`RemoteScreen()` 一个 Composable 里同时承载：ADB 状态、输入法 presence 缓存、`prepareIme`、`onImeBarTap`、`installIme`、`pairIme`、截图（含权限、缩略图）、四区手势命中（OK 区/主页区/音量区）、方向轨道动画、关机聚拢动画、选择电视浮层、配对弹层。文件里还有 1360 行之后的一堆私有 Composable（DirectionTrack/VolumeKey/ToolKey/ScreenshotButton…）。另外 1330 行有一处格式错位：`}    // 电视输入配对弹层` —— 注释被吞到上一行右括号后面。
- **影响**：可维护性。任何小改动都要在这份大文件里定位，且状态全挤在同一作用域，改 A 容易碰 B。
- **严重程度**：中（还没失控，但在变慢）
- **修复思路**：按职责拆文件：`RemoteGestures`（三个命中区）、`RemoteKeys`（排版+键视觉）、`ImeBarController`（presence/配对/安装状态）、`DevicePickerSheet`；状态用一个 `RemoteUiState` 收口。**一次只搬一块**。
- **改动风险**：高（纯搬迁也会碰到状态提升），务必逐块搬 + 每块手测。
- **是否需要数据/验证**：不需要额外数据，靠回归清单（四区手势、截图、配对、切设备）。

### P10　截屏键的无限旋转动画常驻运行

- **问题编号**：P10
- **所在位置**：`RemoteScreen.kt` `ScreenshotButton()`（1996–2002 行）
- **现象/依据**：`rememberInfiniteTransition` 无条件创建并 `animateFloat(0→360, 无限循环)`，只有 `capturing` 时才把 `spin` 用在 `graphicsLayer`。`spin` 读在 graphicsLayer 里（draw 阶段），所以不会引起重组，但**动画本身一直推进**，每帧都会让这个节点重绘一次。
- **影响**：待机耗电/发热（幅度小但常驻），低端机上会占掉一点渲染预算。
- **严重程度**：低
- **修复思路**：`capturing` 为 false 时不启动这个 transition（放进 `if (capturing)` 或用 `animateFloatAsState` + 只在截屏时循环）。
- **改动风险**：低。
- **是否需要数据/验证**：需要。静止 5 秒对比 `dumpsys gfxinfo com.tvinstaller` 的帧数。

### P11　ADB 短命令可与长任务并发跑在同一条 socket 上（待确认）

- **问题编号**：P11
- **所在位置**：`app/src/main/java/com/tvinstaller/adb/AdbManager.kt` `withConnection()`（153–176 行）、`ping()`（182–200 行）
- **现象/依据**：`withConnection` 只做了 `activeOps` 计数（给心跳让路），没有任何互斥；多个 UI 动作（截屏 15s 的 pull、安装大包、连发按键）可以同时进同一条 `dadb` 连接。`ping()` 也没走 `connectMutex`。dadb 内部是否对同一连接的命令串行化，代码里没有保证，属**待确认**。
- **影响**：偶发"命令执行到一半连接被判死"（截屏失败、安装中断），归因困难。
- **严重程度**：中（不确定是否真会发生）
- **修复思路**：先加一层观测（每次 `withConnection` 记 op 名与并发数日志），确认是否真的重叠；确认后再决定分层策略（短命令优先队列 / 长任务独占 + 按键走批量）。
- **改动风险**：直接加一把大锁会让"截屏期间按键全哑"，比现在更糟——所以**先观测，别先加锁**。
- **是否需要数据/验证**：需要。一边截屏一边连按方向键 20 次，看失败率与日志里 op 的重叠情况。

### P12　失败原因在层层 `runCatching` 里被抹平

- **问题编号**：P12
- **所在位置**：`ImePack.probe()/setDefault()`、`AdbManager` 的 `ConnectResult.Fail(reason)` 拼接、`TvInputClient.describe()`
- **现象/依据**：`runCatching { … }.getOrNull()` 到处都是；`setDefault` 失败只返回 `false`，没有"是权限被拒还是组件不认识"。用户侧只剩"没切成""连不上"这类合并文案。
- **影响**：可维护性 / 排障成本。这轮配对死锁就是被这种结构放大的——两边都说"没配对"，但真正原因（令牌键是 IP）藏在三层 swallowing 之后。
- **严重程度**：低–中
- **修复思路**：关键路径保留一个 `lastReason: String?`（进日志，不进 UI），UI 只做分类展示。
- **改动风险**：低。

### P13　Release 未开 R8、调试日志密集

- **问题编号**：P13
- **所在位置**：`app/build.gradle.kts`（`isMinifyEnabled = false`）；`MaomaoImeService.java` 全文 `Log.i`
- **现象/依据**：release 走 `proguard-android-optimize.txt` 但 `isMinifyEnabled = false`，等于没启用；输入法端每次 hello / applyText / echo / 按键都打日志（`echo field len=`、`hello rejected` 等）。
- **影响**：包体积（还内嵌了一份 IME apk）、电视端日志刷屏在低端机上有额外 IO 成本。
- **严重程度**：低
- **修复思路**：IME 日志收进一个 `DEBUG` 常量开关；release 分批开 R8（先跑全流程回归，尤其 dadb/反射相关）。
- **改动风险**：R8 对 dadb 可能需 keep 规则，属中等风险，放到最后做。
- **是否需要数据/验证**：需要。开 R8 后 APK 体积对比 + 全功能回归。

### P14　`prepareIme` 里的硬编码延时

- **问题编号**：P14
- **所在位置**：`RemoteScreen.kt` `prepareIme()` 的 `delay(400)`（334 行）、`disconnect()` 后 `delay(200)`（339 行）、`installIme()` 里 `delay(800)`（411 行）
- **现象/依据**：切完输入法后靠固定 400/800ms 等电视端 IME 进程把 47231 端口开出来。慢电视上仍可能不够（于是失败要再点一次），快电视上则白等。
- **影响**：体验小瑕疵（"第一次点没成，再点一次就好"）。
- **严重程度**：低
- **修复思路**：改成轮询 `ensureConnected` 的短重试（已有 `attempts` 参数），把固定 delay 换成"最多等 N 次、每次 200ms"。
- **改动风险**：低。

---

## 三、Top 5 优先优化项（按收益排序）

| # | 问题 | 为什么先做它 |
|---|---|---|
| 1 | **P1 连发批量化** | 直接决定"遥控器像不像遥控器"。已有 `keyEventBurst` 现成，改动局限在 `startRepeat` 与本轮手势循环，风险可控，收益立刻可感知。 |
| 2 | **P4 IME 端口占死** | 唯一一条"偶发但只能杀进程恢复"的稳定性缺口，且症状会被误判成网络/配对问题，长期消耗排查成本。修改面极小（onDestroy 收尾）。 |
| 3 | **P2 + P3 选包阻塞与缓存泄漏** | 同一次改动区，一起做：主线程拷贝是卡顿/ANR 来源，临时包不清是存储无上限增长，两者都在 `InstallSheet`，收益高、风险低。 |
| 4 | **P5 整框读三遍 + 4096 上限** | 电视端跨屏输入是这条产品线的核心卖点，长文本误报错和主线程多读都直接伤体验；但改动必须逐 App 回归，所以排第四。 |
| 5 | **P6 配对口安全** | 6 位码无限次尝试 + 日志泄露令牌，在"有人共用 WiFi"时是真实风险；实现简单（限流 + 日志脱敏），但要留逃生口。 |

P7/P8 建议作为第二批（多电视令牌、抽 `ImeInstaller`），P9 单独开一个"重构批次"，P10–P14 可随手带上。

---

## 四、建议暂不动的部分（风险大于收益）

1. **手势判定参数**：`TapHoldMs=400`、`thresholdPx=26dp`、`previewPx=14dp`、`deadPx=18dp`、音量 `12dp/22dp`。这些是反复手感调出来的，改数值的收益不可测、回归成本极高。
2. **电视端面板绘制**：`panelBackground()` / `renderStatus()` 的 Spannable 拼装、96dp + 24dp 圆角、`#2A2A2A`。刚定稿且有实测像素数据，别碰。
3. **Haptics 的播放窗口抢占逻辑**（`busyUntil/busyAmp/StrongHoldMs/gain`）。已经过两轮"有时没手感"的修正，重构容易回到旧坑。
4. **ADB 状态机与输入法链路的代次机制**（`liveSession`、`generation`）。这两个是修"假掉线/旧会话污染新会话"的关键，动了容易复发。
5. **依赖升级**（dadb 2.0.0 / OkHttp / Compose BOM）。现在能跑通，升级属于无收益风险。

---

## 五、需要先补的观测手段

在任何优化动手之前，建议先落这 5 条埋点（都只加日志，不改逻辑）：

1. **按键端到端延迟**：`Haptics.tick()` 触发时刻 → `RemoteOps.keyEvent` 返回时刻，logcat 打一行 `key=19 cost=xx ms`。这是 P1 的基线。
2. **电视端替换成本分布**：`applyText` 已有 `cost=xx ms`，采 20 条看 P95（P5 的基线）。
3. **静止帧率基线**：遥控页静止 5 秒的 `dumpsys gfxinfo com.tvinstaller` 帧数（P10/P2 的对照）。
4. **缓存体积**：每次 `prepareApk` 结束后打一行 `cacheDir size = x MB`（P3 的对照）。
5. **hello 失败计数**：输入法端把拒绝次数做成一个计数器 + 日志（P6 限流阈值要靠它定，否则拍脑袋定 5 次/分钟可能把自己锁住）。

另外，`RemoteScreen` 里 1330 行的格式错位（`}    // 电视输入配对弹层`）建议顺手修掉，纯注释位置，无功能风险。

---

## 六、后续流程

报告到此为止，没有改动任何代码、没有删除文件、没有重构。

你勾选要处理的问题后，按"每次 1–3 项、最小改动 + 一次验证"推进，不顺手改其他逻辑。建议顺序：

1. 第一批：P1 + P4（两条都是小改动、可独立验证）
2. 第二批：P2 + P3（同区改动，一次装包验证）
3. 第三批：P5（需要逐 App 回归）
4. 第四批：P6 → P7 → P8
5. 重构批次（P9）单独立项，不进日常迭代

---

## 七、处理进度

### 第一批（0.5.6 / IME 0.1.4，2026-12-21）已完成
- **P1 连发批量化 ✅** `RemoteOps.keyEventBurst()` 不再是死代码，`startRepeat(code, burst)` 一次 shell 发多格：方向 2、音量 3，起手第一发仍单发。电视上实测单发 211ms、同条命令 3 个 225ms，等效节奏 ~4.7 → ~8~13 格/秒。验证方式：长按方向键看焦点移动是否连续、松手是否多走一格（最多 1 格，与原来单发在途一格同量级）
- **P4 输入法端口占死 ✅** 新增 `closeServer()`；`onDestroy()` 先置 `running=false` 再关监听；`startServer()` 起监听前先收上一轮，改 `ServerSocket()+setReuseAddress(true)+bind`；绑定失败不再静默（`server bind fail: port … already in use`）。验证：电视 `cat /proc/net/tcp6 | grep -i b87f` 显示 `0A`(LISTEN)，logcat 有 `server listening on 47231`
- 其余 P2/P3/P5–P14 未动。

### 第二批（0.5.8，2026-12-21）已完成
- **P2 选包整份拷贝出主线程 ✅** `prepareApk()` 改 `suspend`，整体 `withContext(Dispatchers.IO)`；两个调用方（`OpenDocument` 回调、`reinstallFromRecent`）都套 `scope.launch`。顺带把两次 `resolver.query` 合成一次
- **P3 `cacheDir` 残留包 ✅** 新增 `purgePendingInstalls()`，落新包之前先清 `pending_install_*.apk`
- 验证：装完后 `run-as com.tvinstaller ls cache` 为空；选一个包后 cache 里应只有 1 个 `pending_install_*.apk`，换选另一个后仍是 1 个

### 第三批（0.5.9 / IME 0.1.5，2026-12-21）已完成
- **P5 整框替换 IPC 与长文本 ✅** `replaceField()` 光标前后只读一次（原来最坏 5 次读=10 次 IPC）；每招之后的验证从「整框重读」改成 `sameAsField()` 一条判断；新增 `clearAroundCursor()`，读到 4096 上限就分块删，长文本不再误报 `field-reject`；内容本来就一致时直接返回成功
- 验证：电视 TestForm 面板渲染正常（96dp 圆角深空灰、文字居中、显示「已绑定手机」）；`applyText cost=?ms` 日志可用来看 P95
- 待用户回归：卡喵媒体库搜索框、Flutter 自绘输入框、密码框 A/B 逐字退格与整段粘贴

### 第四批（0.6.0 / IME 0.1.6，2026-12-21）已完成
- **P6 猜码限流 ✅** 电视端 `HELLO_FAIL_LIMIT=8 / WINDOW=60s`，超限回 `r=too-many`；顺序改为「先验令牌，令牌过了直接放行」，限流只挡猜码。实测 10 次错 hello：前 8 次 bad-code、第 9/10 次 too-many，logcat 有 `hello fail limit reached`
- **P6 日志脱敏 ✅** 新增 `mask()`：`code=0**0(len=6) token=b**x(len=16)`，`onCreate pairCode` 同样只留形状
- **P7 多电视互踢 ✅** `Prefs.clearImeToken()` 只在 `KEY_IME_TOKEN_LAST_IP == ip` 时才清兜底令牌；手机端遇到 `too-many` 不清令牌
- **未做：把 47231 绑到单网卡。** 电视 IP 会变（DHCP/换网），绑死单地址会在换址后静默失联，需要配 ConnectivityManager 重绑；收益低于风险，暂不改，限流才是真正挡住穷举的那一层
- 下一步：P8 抽 `ImeInstaller`（`RemoteScreen.installIme()` 与 `InstallSheet.installIme()` 两份实现、文案已分叉）

### 第五批（0.6.1，2026-12-21）已完成
- **P8 抽 `ImeInstaller` ✅** 新增 `ime/ImeInstaller.kt`：`ensure(context, dadb, presence, onStage): Ready / NeedManualSwitch / Failed`。`RemoteScreen.installIme()` 与 `InstallSheet.installIme()` 改为只把结果翻成自己的状态与文案，不再各自判断「要不要推包」
- 顺带统一策略：已装只是不是默认 → 只切默认（遥控页以前每次重推整个内置 APK）
- 验证：编译通过并装手机（0.6.1）；电视端未改，无需重装
- 待用户回归：遥控页点输入法栏（未装 → 装；已装非默认 → 只切）、安装页「安装卡喵输入法」那一行、以及 `MANUAL_TIP`（电视不让 shell 改默认）分支

### 第六批（0.6.2，2026-12-21）已完成
- **P10 截屏键无限动画常驻 ✅** `ScreenshotButton()` 的 `rememberInfiniteTransition + infiniteRepeatable` 改为 `Animatable` + `LaunchedEffect(capturing)` 起停，`rotationZ = spin.value`。遥控页是常驻页面，之前不截屏时也在逐帧空转
- **P11 ADB 并发 → 判定不成立，不改 ✅（待确认项关闭）**
  - `DadbImpl.connection()` 是 `synchronized`，取连接串行
  - 每条命令 `open()` 出独立流：`AdbStreamImpl(AdbMessageQueue, AdbWriter, maxPayload, localId, remoteId)`，读线程按 localId 投递回包，互不吃包
  - `AdbManager.tick()` 也是 `activeOps == 0` 才 ping，再叠一层
  - 结论：并发是库的设计能力，短命令不必为长任务让路；改动收益低于风险
- 验证：编译通过并装手机（0.6.2）；IME 仍 0.1.6，电视端未改
- 剩余：P12（`runCatching` 抹平失败原因）、P13（Release 未开 R8）、P14（`prepareIme` 硬编码延时）

### 第七批（0.6.3，2026-12-21）已完成
- **P14 硬编码延时 ✅** `prepareIme()` 的 `delay(400)` / `delay(200)`、`installIme()` 的 `delay(800)` 全部去掉，改为按状态等：
  - `TvInputClient.disconnectAndAwait()`：断开后等旧会话 job 真收尾（上限 1.5s 兜底）
  - 切完/装完统一 `ensureConnected(ip, attempts = 8)`，每轮 700ms，端口一起来立刻返回
- **P12 失败原因不再被抹平 ✅** 新增 `util/Diag.kt`（tag `MaomaoDiag`，只进日志不进 UI）：
  - `ImePack.probe()/currentImeId()` 的 `runCatching` 补 `onFailure`
  - `ImePack.setDefault()` 每轮失败记 `exit=… out=…` + 当时的 `default_input_method`，能区分「shell 无权限」与「组件不认识」
  - `AdbManager` 的 Auth/Connect/Adb/IO 四类失败与 `Dadb.create` 阶段分别记录
- 验证：编译通过并装手机（0.6.3）；IME 仍 0.1.6，电视端未改
- 待用户回归：电视上用遥控器切走再手机上点输入框（应一次成功，无需点第二遍）
- 剩余：**P13**（Release 未开 R8；IME 端 `Log.i` 偏密）——需要单独一轮做混淆后实测，不与功能改动混在一批

### 第八批（0.6.4 / IME 0.1.7，2026-12-21）已完成 —— 报告 14 条全部收口
- **P13 Release 开启 R8 ✅** `isMinifyEnabled = true`，`proguard-rules.pro` 从空文件改为「保留行号 + 注解签名 + `dadb.Dadb` 入口」，故意不写兜底 keep
  - 体积：debug 11.41 MB → release **2.10 MB**
  - 冒烟测试做法：临时 `applicationIdSuffix = ".r8test"` + `isDebuggable`，装成独立包名，往 prefs 写电视 IP 后跑真实连接；结果冷启动 918ms、无 FATAL/NoClassDefFound、Compose 渲染正常、状态条显示「已连接」且 `/proc/net/tcp` 有到电视 5555 的 ESTABLISHED。测完卸载、配置全部撤掉
  - `shrinkResources` 未开（assets 里的 ime apk 运行时读，避免多一个变量）
- **P13 输入法日志降噪 ✅（IME 0.1.7）** `applyText` 只在失败或 `cost > 120ms` 时打；`echo field len=` 改为 `Log.isLoggable(TAG, DEBUG)` 才打；失败/限流类日志保持
  - 电视已装并复核 `default_input_method` 仍是卡喵，TestForm 面板正常
- 剩余项：无（P1–P14 全部处理完，其中 P6 的「绑单网卡」与 P9 的「拆 1180 行函数」按报告结论不做）
- 下一步可选：报告里那三条未加埋点（按键端到端延迟、静止 5s gfxinfo、cacheDir 体积）

### 第九批（0.6.5，2026-12-21）已完成 —— 报告建议的 5 条埋点全部落地
- **①按键端到端耗时 ✅** `RemoteOps.keyEvent/keyEventBurst` 记时：`≥400ms` 或失败单条留痕，每 20 发汇总 `key.stats avg/max`
- **②电视端替换成本 ✅** 早已存在（`applyText` 在 P13 里改成「仅失败或 >120ms 才打」）
- **③静止帧率基线 ✅（实测）** 遥控页静止 5s：`Total frames rendered = 1`，即 P10 改完后前台空闲几乎不重绘（改前无限动画约为 300 帧）。命令：`dumpsys gfxinfo com.tvinstaller reset` → 等 5s → 取 `Total frames`
- **④cacheDir 体积 ✅** 选包落盘后打 `cache size=…MB 文件数=…`
- **⑤hello 失败计数 ✅** P6 已实现（`fails=N` + 限流日志）
- 顺带修 `RemoteScreen.kt` 那处 `}    // 注释` 的格式错位

### 第十批（0.6.6，2026-12-21）进行中 —— P9 切片重构
- **切块 1 ✅** 「选择电视」浮层（原 1245–1357 行，113 行）搬到 `ui/remote/DevicePickerLayer.kt`：`DevicePickerLayer(devices, currentIp, connected, onPick, onDismiss)`。切电视的副作用（写默认 IP、刷新列表、重连）留在 `RemoteScreen`，浮层只负责画
- `RemoteScreen.kt` 2216 → 2117 行。编译通过、装机无崩溃
- 待你确认：点顶栏标题，浮层外观与切换行为是否和以前一致
- 后续切片顺序（每片独立编译 + 一次验证）：①顶栏（标题+状态条）→ ②输入条与配对入口 → ③底部工具条 → ④手势区（最后做，风险最高）
- **切块 2 ✅**（0.6.7）顶栏（标题 + 帮助按钮 + 状态条，原 797–833 行）搬到 `ui/remote/RemoteTopBar.kt`；`HelpIcon` 一并搬走（只被顶栏用，留在原处得改成 internal）。坐标通过 `onTopMeasured / onStatusBottomMeasured` 回调交回页面，顶栏自身不持状态
  - `RemoteScreen.kt` 2117 → 2059 行（累计 2216 → 2059）
  - 编译通过、装机无崩溃；待用户点浮层与感叹号确认外观

- **切块 3 ✅**（0.6.8）输入条（原 814–857 行）搬到 `ui/remote/RemoteImeBar.kt`：纵向三个坐标以 `gapTopPx / gapBottomPx / contentTopPx`（窗口 px）传入，`align(TopStart)` 由页面经 `modifier` 给；组件内自己算「空隙正中 + 夹进空隙 + 至少留 4dp」，空隙未测量到时退回贴状态条下。回车行为不变（commit + nextField，不清空手机输入框）
  - `RemoteScreen.kt` 2059 → 2038 行（累计 2216 → 2038）
  - 编译通过、装机无崩溃；待用户目视确认输入条仍在原空隙居中
- 下一片：③底部工具条（`DirectionTrack`/`ActionPill`/`VolumeKey`/`ToolKey`/`ScreenshotButton`/`HomeGlyph` 已是独立 private 函数，搬的是它们外面的排布与手势接线）
