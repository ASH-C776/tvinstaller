# TV助手（TVInstaller）· 开发交接文档

> 交接时间：2026-10-31（阶段 7 收尾 · 品牌重塑完成）
> 项目根：`D:\Doubao\adb`（git 仓库，master 分支，当前 HEAD `b5fc847`）
> 用途：新窗口/新会话/他处继续开发时，先读本文档，再动手。

---

## 一、项目是什么

「TV助手」Android 工具 App（英文名/仓库名/包名保持 **TVInstaller / com.tvinstaller**）：通过**局域网无线 ADB** 连接 Android 电视（创维酷开系统实测），实现：
- **主页 = 遥控**（常驻底部）：方向键十字 + OK、返回/主页/菜单（图标化）、右上角截屏；底部**悬浮导航条**（白色胶囊，三枚纯图标：安装 / 应用 / 设置，无文字标签，图标 28dp 双向居中）
- **安装**：底部弹层 —— SAF 选 APK → 解析信息 → `install -r -d` 一键安装，签名冲突确认后卸载重装，最近 2 条可一键重装
- **应用**：全屏页 —— 电视已装应用列表（全部/第三方/系统筛选 + 多彩首字母徽章），**每次进入都现拉**（不做持久化缓存），顶栏返回键 + 系统手势返回
- **设置**：全屏页 —— IP 列表（主行 IP 单行 + 副行端口/默认标记；连接为文字状态胶囊「连接/连接中/已连接」）+ 主题三档分段按钮（浅色莫兰迪/深色墨玉/跟随系统）即时生效
- **应用详情**：底部弹层（打开/卸载/禁用/清缓存，系统应用仅打开/禁用）

定位：GitHub 公开项目（自用+分享，发布参数未定）。Kotlin + Jetpack Compose + Material3，minSdk 26，targetSdk 36，dadb 2.0 库（**不内置 adb 二进制**），单模块+包分层，StateFlow，SharedPreferences，SAF，全中文 UI。

**明确不做**：文字输入/发送文字（**已砍**，见下）、批量安装、投屏、音量调节、文件管理器、电视模拟器测试、映射真实软件名/图标（dadb 2.0 无包管理 API，已否决）。

> **文字输入为什么砍掉（2026-10-31 实机实测）**：`input text` 注入的是**按键事件**，会先经过电视当前活动的输入法。
> 电视（酷开）唯一输入法是搜狗 IoT 中文输入法，实测发 `a.b/c,d@e:f` 落字为 **`阿巴、吃，的＠额：`**——不只符号（`. → 。`、`/ → 、`、`, → ，`），连字母都被当拼音合成中文。
> 绕法均不可用或代价过高：`settings put secure default_input_method ''` 会被系统秒回填；机器只有一个 IME 无法切英文；
> 唯一可行是 `ime disable`→发送→`ime enable`（已验证可还原），但发送瞬间电视会短暂无键盘，且要为一个仅 ASCII 的功能改电视输入法状态。
> 结论：功能砍掉，遥控页只保留按键。若日后要恢复，正解是自带一个迷你 `InputMethodService` 走 `commitText`（还能支持中文），而不是 `input text`。

## 二、品牌决策（用户已拍板，勿再改动）

1. **App 显示名：TV助手**（strings.xml `app_name`；主页标题 `stringResource(R.string.app_name)` 已资源化）
2. **Logo 方案一**（adaptive icon）：深蓝圆角方底 `#3D5A80` + 白色电视屏 + 屏内镂空「TV」线条（stroke 6）+ 绿色状态点 `#7FD1A5` + 细脚（`ic_launcher_foreground.xml`）
3. **遥控页图标统一**：全部图标统一 **32dp 不分档位**（顶栏返回/截屏相机/功能键图标），方向键间距 16dp、方向键 64dp / OK 72dp、功能键三键统一 70dp 同高
4. 包名/仓库名**保持 tvinstaller**（装机、签名链、prefs 绑定，勿改）

## 三、完成进度（完整提交线，按时间序）

| 提交 | 阶段 | 内容 |
|---|---|---|
| `79c7a0f` | 0 | 工程骨架（Gradle 8.14.5/AGP 8.13/Kotlin 2.2/compose-bom 2025.06.00/dadb 2.0.0/minSdk 26/compileSdk 36）、双主题色板、ThemeMode 三档、自适应矢量图标 |
| `fc0aeed` | 1 | AppGraph 手写 DI、TvInstallerApp、Prefs、AdbManager（dadb 惰性连接、StateFlow 状态机、超时 10s、失败重试 1 次、自管 AdbKeyPair）、ConnectionStatusBar（绿/橙/红/灰） |
| `a4b5b8d` | 2 | AppInfo、AppRepository（pm list packages 解析、兼容新旧格式）、HomeScreen（LazyColumn+FilterChip+刷新+首字徽章） |
| `c587fc1` | 3 | Installer（InstallOutcome：Success/SignatureConflict/Failure，`install -r -d`，卸载重装）、InstallScreen（单页）、最近 2 条安装记录、手写导航 HOME/INSTALL |
| `16af0bf` | - | 添加 HANDOFF.md（旧版，本文档已取代） |
| `0d78bdc` | 4 | 应用管理：AppDetailSheet 底部弹层、AppOps（打开/卸载/禁用 `disable-user --user 0`/清缓存 `pm clear`）、危险操作确认、结果反馈 |
| `5ddd99e` | A | 自动连接全局化：Application 级启动即连默认 IP（不再依赖主页 LaunchedEffect） |
| `a8c1974` | 3修复 | 安装页闪退修复：prepareApk 双 Cursor `moveToFirst` + try-catch + 显式投影；apps 改 `remember`（勿再保存 List<AppInfo> 到 rememberSaveable） |
| `e6b04fb` | 5+6 | 遥控页（keyevent 19-23/返回4/主页3/菜单82 + inputText + 截屏 base64→MediaStore）+ 设置页（IP 管理/主题三档）+ 调试钩子 `--es start REMOTE/SETTINGS` |
| `9701955` | 7准备 | README + MIT LICENSE + Release 签名配置（keystore.properties 条件读取不入库）+ keystore 生成（CN=JiyeJie） |
| `2f86693` | 7验收 | 双端真机验收记录 + CHANGELOG 0.1.3 + Release 签名验证通过 |
| `daba784` | UI批1 | 更名「轻装」、enableEdgeToEdge 沉浸式（时间不挡+小白条沉浸）、遥控页布局重排、BackHandler 手势返回先回主页 |
| `d5188c5` | UI批2 | 列表缓存（Prefs getCachedApps/saveCachedApps JSON，二次启动 3s 出列表）、多彩徽章、去映射软件名、输入框优化 |
| `6f0c0e9` | UI批2 | 徽章首字符取最后一段、输入框悬浮（Box+imePadding，宽度随文字自适应 200-230dp） |
| `0cda31c` | UI批2 | **徽章规则定稿**：`substringAfter('.')` 首字符大写（`com.github.tvbox.osc.tk`→g；无点取自身） |
| `d012055` | 审查批 | 9 项修复：输入框 230dp、enableEdgeToEdge 动态 detectDarkMode、最近安装保存 content uri（重装可用）、缓存关联 IP（getCachedAppsIp/saveCachedAppsIp + 不符即重拉）、withConnection 断线置 Disconnected、安装缓存文件清理、截屏临时文件 `/data/local/tmp`、删 Installer.extractPackageName 死代码、返回图标 AutoMirrored；connectMutex 串行化。**用户否决：未连接文字提示** |
| `b99ca0e` | 遥控 | RemoteKeyButton 按压缩放 0.88→动效+触觉震动 LongPress+enabled；截屏并入功能键行第 4 键；输入框 56dp 修文字裁剪；主页 ExtendedFAB 改 FAB+PlayArrow |
| `d5df774` | 遥控 | 文字发送迁首页（底部 3 图标靠左 Row(BottomStart)：Add/RemoteControlIcon/Send）；遥控页删输入层只留按键、按键组垂直居中；RemoteControlIcon 自绘 Canvas |
| `b184334` | 修复 | 文字发送中文 NPE：电视 `input text` 仅 ASCII（0x20..0x7E），中文 exit=255——发送前校验 + 提示 |
| `26aea05` | 设置 | IP 列表对齐重构：删「已连接」标签（顶部绿框已有）；IpRow 四列（信息 weight1f/默认列 84dp/连接 76dp/删除 76dp Box 居中） |
| `54f2aeb` | 缓存 | 切默认 IP 清缓存重拉（onSetDefault 立即 connect）；AppInfo 增 badgeChar/badgeSortKey；列表按徽章首字母排序 |
| `70387b7` | UI微调 | 底部三图标 24/26→30dp；默认 IP `sortedByDescending { isDefault }` 置顶；发送占位符精简「仅支持英文/数字/符号」 |
| `677ed61` | 图标 | 遥控器图标线条重绘（去实心/红点）+ 特殊字符动态提示（酷开搜索框仅 A-Z/0-9 实测证据） |
| `bb0f1e5` | 遥控v2 | 截屏移至顶栏左上角（自绘 CameraIcon）、功能键图标化（返回/主页居中 70dp Teal/菜单）、方向键 60/OK 70、间距 12dp、按下**放大 1.12**（原缩小 0.88） |
| `a56ccec` | 设置v2 | 默认圆圈（36dp 描边+默认项实心点 12dp，点击设默认）、连接 PlayArrow 24dp、删除 Delete 24dp error 色、`"${entry.ip}:${entry.port}"` 单行 |
| `a551273` | 补遗漏 | ①图标三档统一（S24 顶栏返回/截屏相机/设置连接删除、M28 功能键、L30 FAB）②截屏移**状态条下方内容区左上角** ③**心跳检测**（前台每 15s ping，掉线置 Disconnected+自动重连一次）④**移除调试钩子**（--es start 不再读取）⑤清 TVI_APPS/TVI_INSTALL Log.d ⑥versionName 0.1.0→**0.1.4**、versionCode 1→2 ⑦README 补 4 张实机截图 |
| `ee66909` | 品牌 | **品牌重塑**：Logo 方案一（深蓝 #3D5A80+白屏+镂空 TV+绿点）、显示名「TV助手」（strings+主页标题资源化）、CameraIcon 线宽 0.075w 统一、README 标题 |
| `b5fc847` | 遥控v3 | **遥控页图标统一**：全部图标 32dp 不分档位（顶栏返回/截屏相机/功能键）；方向键间距 12→16dp、方向键 64/OK 72；功能键返回/主页/菜单统一 70dp 同高、整体下移一点 |

**未提交/未定**：`brand_remote.png` 截图验证（手机锁屏全黑）、release 交付形式、GitHub 发布参数。

## 四、当前状态与下一步

**阶段 7 收尾中**。品牌重塑四项（图标一致/换 Logo/换名/重打包）已全部落地并提交：
- debug+release 双包构建成功（verify\brand3_build.log）；装机手机 144 验证 `application-label:'TV助手'`、versionName 0.1.4、versionCode 2、进程存活
- release 签名验证通过（CN=JiyeJie，SHA-256 dd1883eb...）
- 遥控页 v3 调整（b5fc847）编译通过、已装机，但**实机截图因手机锁屏全黑未确认**——需用户解锁手点遥控页确认

**下一步（按优先级）**：
1. **遥控页 v3 实机确认**：用户解锁手机 → 遥控页看图标统一 32dp/间距 16dp/三键同高 70dp 效果；不满意继续微调
2. **CHANGELOG 待补**：daba784→b5fc847 之间 18 个提交的改动（轻装→TV助手、缓存、徽章、审查批、遥控 v2/v3、设置 v2、心跳、品牌）未写进 CHANGELOG（当前停在 0.1.4「轻装」版条目，与实际版本号 0.1.4 名称已不符）
3. **GitHub 发布（待用户拍板）**：仓库名（建议 tvinstaller）/可见性（public/private）/是否建 Release 附签名 APK
4. **真机手测项**（无线 ADB 无法模拟）：遥控按键点按→电视响应、截屏保存到相册、SAF 装 APK 全流程

## 五、关键代码现状（接手人必读）

- **徽章规则（定稿 0cda31c）**：`displayName.substringAfter('.')` 首字符大写（无点取自身）；颜色 `abs(packageName.hashCode()) % 6` 六色板；排序 `badgeSortKey` = 首字符小写、无点兜底 `'z'`（54f2aeb）
- **文字输入硬限制（b184334 实测）**：`input text` 仅 ASCII 0x20..0x7E；中文电视端 NPE exit=255；酷开搜索框软键盘仅 A-Z/0-9，特殊字符显示乱码但命令层 exit=0——App 无法绕过（电视系统限制），发送弹窗动态提示
- **心跳检测（a551273）**：MainActivity LifecycleEventObserver ON_START/ON_STOP 启停；每 15s 若 Connected 则 `ping()`（shell "echo ok"），失败置 Disconnected 并自动 `connect(ip, port)`（port 从 prefs getIps 找）
- **调试钩子已移除（a551273）**：`--es start REMOTE/SETTINGS` 不再读取；验证页面直达只能真机手点，或临时改 MainActivity 默认 screen（改后必须改回并重新装机，勿留临时状态）
- **RemoteKeyButton**：Surface CircleShape、size 参数（方向 64/OK 72/主页 70）、按下 scale 1.0→1.12（spring StiffnessMediumLow）、haptic LongPress、icon(32dp)/label 两用、`clickable(interactionSource=…, indication=null)`
- **RemoteScreen 现状（b5fc847 后）**：无输入层；Column（statusBarsPadding+navigationBarsPadding+padding h20）；顶栏 [←返回32dp+「遥控」]；ConnectionStatusBar；截屏 CameraIcon 32dp 独立 Row 左上角；Spacer(weight1)→方向键十字（间距 16dp）→Spacer 30→功能键行 3 键 weight(1f) 统一 70dp（返回紫/主页青/菜单砖红，图标 32dp）→Spacer(weight1)→未连接 message 沉底
- **HomeScreen 底部**：Row（BottomStart、navigationBarsPadding、padding 16、spacedBy 12）三 FAB 图标 30dp：Add / RemoteControlIcon（Canvas 线条）/ Send（**纸飞机，用户提出改键盘图标——草图 v1 已画，实施待用户最终确认**）
- **设置页**：IpRow=默认圏 36dp（描边+实心点）+ `"${entry.ip}:${entry.port}"` 单行 weight(1f) + PlayArrow 连接 + Delete 删除；默认项置顶；onSetDefault=setDefaultIp+connect+refresh（清缓存重拉）
- **缓存**：getCachedApps/saveCachedApps（JSON）+ getCachedAppsIp/saveCachedAppsIp；HomeScreen `LaunchedEffect(adbIp)` 不符即重拉
- **withConnection**：断线自动置 Disconnected 状态；connectMutex 串行化防并发连接

## 六、环境与构建（勿踩坑）

```powershell
# 编译（不用 gradle wrapper，用户明确要求；前台 15s 自动转后台，用 TaskOutput block=true 等）
$env:GRADLE_USER_HOME = "D:\Android\.gradle"
Set-Location "D:\Doubao\adb"
& "D:\Android\gradle-8.14.5\bin\gradle.bat" :app:assembleDebug --no-daemon --console=plain
& "D:\Android\gradle-8.14.5\bin\gradle.bat" :app:assembleDebug :app:assembleRelease --no-daemon --console=plain  # 双包
# 日志重定向：*> verify\*.log 再 Select-String "BUILD SUCCESSFUL|BUILD FAILED|e: "
# APK：app\build\outputs\apk\debug\app-debug.apk（~10.7MB）/ release\app-release.apk（~7.2MB）
```

- Gradle 8.14.5（D:\Android\gradle-8.14.5）、JDK 17、SDK D:\Android\Sdk；GRADLE_USER_HOME=D:\Android\.gradle（勿写 ~/.gradle）
- adb：`D:\Android\Sdk\platform-tools\adb.exe`；aapt2/apksigner 在 build-tools
- keystore（**不入 git**）：`keystore\tvinstaller-release.jks` + `keystore\PASSWORD.txt`（随机 24 位）；根目录 `keystore.properties`（gitignore 含 keystore/ + keystore.properties）；Release 签名 CN=JiyeJie
- verify\ 目录不入 git（构建日志、验证截图、PIL 草图脚本）

## 七、真机验证要点（已踩坑，务必记住）

**设备**：手机 `192.168.31.144:5555`（Redmi HyperOS Android 15，日常开发验证，**装机一律装手机**）；电视 `192.168.31.84:5555`（创维 8R710_A7EP 酷开 Android 13，验收目标，App prefs 已注入默认 IP=84）。测试场景=手机 144 控制电视 84。

**坑**：
1. **无线 ADB 易掉线**（10060/device offline）：先 `adb connect` 再操作；手机休眠会断，需用户恢复（USB 连一次 `adb tcpip 5555` 或重开无线调试 2555 端口）
2. **手机息屏锁屏时 screencap 全黑**（几 KB 小图）：非 App 问题（dumpsys power Dozing+mDreamingLockscreen=true）；KEYCODE_WAKEUP 后仍锁屏；需用户解锁后截图，勿反复截图打扰
3. **截图正确姿势**：`adb shell "screencap -p /sdcard/x.png"` + pull（**禁用** exec-out 重定向，PowerShell 写坏二进制）
4. **prefs 注入（仅 debug 版）**：`adb shell "run-as com.tvinstaller sh -c 'echo <base64> | base64 -d > shared_prefs/tvinstaller_prefs.xml'"`；PowerShell 拼 XML 必须 here-string + `[Convert]::ToBase64String`；`theme_mode`=light/dark/system；release 报 not debuggable
5. **无线 ADB 禁 input 注入（手机 HyperOS）**：不能 adb 模拟点击；电视端 keyevent 可用（遥控链路成立）
6. **调试钩子已移除**：验证页面直达只能真机手点
7. **release 包不可 run-as 注入 prefs**，验收统一用 debug
8. **双击装机验证**：装机后 `am force-stop + am start` 拉前台，`pidof com.tvinstaller` 确认进程；装完验证 versionName/版本用 aapt2 dump badging
9. **pm list packages 输出差异**：兼容 `package:com.xxx` 与 `package:com.xxx=/path`（`Regex("package:([^\\s]+)")` + `substringAfterLast('=')`）
10. **真机手测项需用户配合**（遥控按键/文本/截屏保存/SAF 安装全流程），不能靠无线 ADB 模拟

## 八、dadb 2.0 API 要点

- 缓存 jar：`D:\Android\.gradle\caches\modules-2\files-2.1\dev.mobile\dadb\2.0.0\...\dadb-2.0.0.jar`（可 javap 看签名）
- `Dadb.create(host, port, keyPair?, connectTimeout, socketTimeout, keepAlive)`；连接惰性；TCP 失败抛 AdbConnectException
- `shell(cmd): AdbShellResponse`（getOutput/getErrorOutput/getExitCode/allOutput）
- `install(file, vararg options): InstallResult`——**Failure 属性是 `reason`（不是 message）**
- `uninstall(pkg): UninstallResult`（Success/Failure(getReason, getExitCode)）
- `AdbKeyPair.generate/read`；App 私有目录自管密钥（首次连接电视需授权确认）

## 九、用户偏好（务必遵守）

- **回复全中文、简短**；不贴大段英文系统信息
- **连续推进不自停**：做完一步继续下一步，自己修复，不频繁问问题
- **先方案/草图再动代码**：大改动先出方案（命名/Logo/布局均先画草图经确认后实施）
- **每次重大改动前先 git 本地提交**（可回退），维护中文 CHANGELOG
- 测试放真手机 144，验收用创维电视；不用电视模拟器/内置 adb/gradle wrapper
- 单页一屏不滚动（仅主页可滚）；图标统一简约线条风格；不要频繁截图打扰
- **未连接文字提示不需要**（颜色一目了然，用户否决过）
- 品牌已定：TV助手、Logo 方案一、遥控页图标统一 32dp
- 设备信息：手机 144 无线 ADB 易掉线需重连；2555 端口由用户手动开启

## 十、文件清单（app/src/main/java/com/tvinstaller/）

```
MainActivity.kt           导航（HOME/INSTALL/REMOTE/SETTINGS）+ 心跳检测（15s ping/掉线重连）
TvInstallerApp.kt         Application（启动自动连默认 IP）
AppGraph.kt               手写 DI 容器（prefs/adb）
adb/AdbManager.kt         连接状态机 StateFlow + withConnection + connectMutex
adb/AppRepository.kt      pm 解析 + 列表缓存（JSON + 关联 IP）+ 徽章排序
adb/RemoteOps.kt          keyevent/input text（ASCII 校验）/screencap（base64 回传）
adb/AppOps.kt             打开（resolve-activity 回退 monkey）/卸载/禁用/清缓存
adb/Installer.kt          InstallOutcome + install/reinstallAfterUninstall
data/Prefs.kt             IP 列表/默认标记/主题/最近安装/应用缓存（含 IP 关联）
data/AppInfo.kt           应用模型（badgeChar/badgeSortKey）
data/RecentInstall.kt     最近安装模型
ui/theme/Color.kt         莫兰迪/墨玉双色板 + 功能键色（Purple/Teal/Brick/Blue）
ui/theme/Theme.kt         ThemeMode 三档 + TVInstallerTheme + 动态 detectDarkMode
ui/theme/CompositionLocals.kt  LocalIsDarkTheme
ui/components/ConnectionStatusBar.kt  绿/橙/红/灰
ui/components/AppIcon.kt  多彩首字母徽章
ui/screens/HomeScreen.kt  主页（列表+筛选+刷新+底部三 FAB）
ui/install/InstallScreen.kt 安装页（单页：选 APK/信息/安装/结果/最近记录）
ui/remote/RemoteScreen.kt 遥控页 v3（方向键+功能键图标+截屏，图标统一 32dp）
ui/appdetail/AppDetailSheet.kt 应用详情弹层（打开/卸载/禁用/清缓存）
ui/settings/SettingsScreen.kt 设置页（IP 列表 v2 + 主题三档）
util/MediaSaver.kt         PNG 保存 MediaStore「相册/电视截屏」
```

其他：CHANGELOG.md（**落后于代码，需补 0.1.5**）、README.md（标题 TV助手）、LICENSE（MIT）、keystore.properties（不入库）、res（ic_launcher 方案一、strings 显示名 TV助手）、verify\（构建日志+验证截图+PIL 草图，不入 git）、screenshots\（README 4 张实机图，入库）。

## 十一、遗留资产

- 草图：`verify\remote_layout_sketch.png`（遥控页布局 v1）、`logo_sketch.png`（品牌 v1：A/B+键盘图标+命名）、`logo_sketch_v2.png`（Logo v2 方案一【已采用】/方案二）
- 发送键盘图标：**尚未实施**（HomeScreen Send 仍是纸飞机；用户曾要求改键盘，草图 v1 示意过，需用户最终确认后实施）
- GitHub 发布：仓库名/可见性/Release 均待用户拍板
