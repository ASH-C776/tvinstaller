# 电视安装助手（TVInstaller）· 开发交接文档

> 交接时间：2026-10-30（阶段 3 中途）
> 项目根：`D:\Doubao\adb`（git 仓库，master 分支，4 次提交）
> 用途：新窗口/新会话继续开发时，先读本文档 + 已批准计划，再动手。

---

## 一、项目是什么

「电视安装助手」Android 工具 App：通过**局域网无线 ADB** 连接电视（创维 A71 PRO 酷开系统），实现：
- 主页：电视已装应用列表（第三方/系统筛选），左下 FAB 进安装页，右下 FAB 进遥控页（遥控页阶段 5 做）
- 安装页：SAF 选 APK → 解析信息 → `install -r -d` 一键安装，签名冲突确认后卸载重装，最近 2 条记录可一键重装
- 应用详情：底部弹层（打开/卸载/禁用/清缓存，系统应用只给打开/禁用）——阶段 4
- 遥控页：常用按键 + 截图 + 文本输入——阶段 5
- 设置页：IP 列表管理（多条+默认标记、手动录入 IPv4+端口 5555、启动自动连默认）+ 主题三档（浅色莫兰迪/深色墨玉/跟随系统）——阶段 6

定位：GitHub 公开项目（自用+分享）。Kotlin + Jetpack Compose + Material3，minSdk 26，dadb 2.0 库（不内置 adb 二进制），单模块+包分层，StateFlow，SharedPreferences，SAF，全中文 UI。

**明确不做**：批量安装、投屏、音量调节、文件管理器、电视模拟器测试。

## 二、已批准计划

路径：`C:\Users\10158\AppData\Local\DoubaoWork\User Data\Default\.doubaowork\agent_mode\workspace\.sessions\38450286398756354\.plans\38450286398756354_1793341575387_plan.md`
（用户已批准 v1，8 阶段 T0.1–T7.3，含双主题色值表、真机验证矩阵 M1–M9、发布清单。动手前先读。）

**页面布局硬约束（用户两次强调）**：安装页、遥控页、设置页、应用详情弹层都必须是**单页一屏内不滚动**；仅主页应用列表可滚动。

## 三、完成进度（按 git 提交线）

| 提交 | 阶段 | 内容 | 验证状态 |
|---|---|---|---|
| `79c7a0f` | 0 | 工程骨架（Gradle 8.14.5/AGP 8.13/Kotlin 2.2/compose-bom 2025.06.00/dadb 2.0.0/minSdk 26/compileSdk 36）、双主题色板（theme/ 包）、ThemeMode 三档、自适应矢量图标 | 浅色/深色真机截图通过 |
| `fc0aeed` | 1 | AppGraph 手写 DI、TvInstallerApp（已注册 Manifest）、Prefs（IP 列表/默认标记/主题）、AdbManager（dadb 惰性连接、StateFlow 状态机 NotConfigured/Disconnected/Connecting/AwaitingAuth/Connected/Failed、超时 10s、TCP 失败重试 1 次、App 私有目录自管 AdbKeyPair）、ConnectionStatusBar（绿/橙/红/灰） | 真机：144 自动连接成功、错误 IP 显示红色失败 |
| `a4b5b8d` | 2 | AppInfo、AppRepository（pm list packages 解析、兼容新旧格式）、HomeScreen（LazyColumn+FilterChip+刷新+AppRow 圆形首字图标） | 手机 112 第三方/320 系统、电视 27 第三方，均通过 |
| `c587fc1` | 3 | Installer.kt（InstallOutcome sealed：Success/SignatureConflict/Failure，install 用 `install -r -d`，按 reason 关键词分类；reinstallAfterUninstall 先卸载再装）、InstallScreen.kt（单页：选 APK 卡→信息卡→开始安装→进度→结果色块→最近 2 条+重装；pendingSignatureConflict 确认弹窗）、Prefs 增 getRecentInstalls/addRecentInstall（存 2 条）、RecentInstall 数据模型、MainActivity 手写导航（ScreenName.HOME/INSTALL）、HomeScreen 加左下安装 FAB | **编译通过**（首编失败 4 错已修：InstallResult.Failure 属性是 `reason` 非 message；`Icons.Filled.Android` 不存在已换 `Icons.Filled.Build`；HomeScreen 括号错乱已整文件重写）。主页 FAB 真机截图通过；安装页初始 UI 真机截图通过（未连接条/选文件卡/开始安装按钮，一屏内） |

## 四、当前状态与下一步

**阶段 3 状态：代码编译通过、UI 已验证，但安装全流程未端到端跑通**（缺 SAF 手动选文件一步——见下"验证限制"）。安装页自动连接待优化（见"待办事项 A"）。

下一步按计划顺序：
1. **收尾阶段 3**：端到端装一次 APK（需用户手动 SAF 选文件，或引导）；提交阶段 3 完整收尾
2. **阶段 4 应用管理**：AppRow 点击 → 底部弹层（详情/打开/卸载/禁用 `--user 0`/清缓存，系统应用仅打开/禁用）；AppRepository 补 action 命令
3. **阶段 5 遥控页**：右下 FAB 入口；全屏单页遥控（home=3/back=4/方向 19-23/menu=82 keyevent、截图、文本输入框）
4. **阶段 6 设置页**：IP 列表管理 UI（增删改/默认标记/端口 5555）+ 主题三档设置；主页临时 IP 输入框届时移除
5. **阶段 7 真机验收+发布**：电视（192.168.31.84）全流程验收 M1–M9 → GitHub 公开仓库 + README + Release 签名 APK + 中文 CHANGELOG

任务清单（task 系统）：#1-3 completed，#4 in_progress，#5-7 pending，#8 pending。

## 五、待办事项（重要）

- **A. 自动连接全局化（建议做）**：目前启动自动连接写在 HomeScreen 的 LaunchedEffect 里，安装页/遥控页不会触发。建议移到 TvInstallerApp.onCreate 或 AppGraph 初始化，实现"App 启动即自动连默认 IP"（计划明确要求）。当前验证过的是 HomeScreen 内触发版本。
- **B. 安装全流程端到端验证**：SAF 选择文件无法用 adb 自动操作（input 注入被 ROM 禁），需用户手动点一次；建议在手机上放一个测试 APK（如 `push app-debug.apk /sdcard/Download/`），让用户选它验证安装成功路径；再装一个不同签名同包名 APK 验证签名冲突弹窗。
- **C. 已知限制（计划内接受）**：Android 15 与酷开系统 dumpsys 不输出 label，列表显示包名 fallback；安装页 UI 验证时"未连接"（因默认页直进安装页未触发 HomeScreen 的连接逻辑，正常 FAB 路径不受影响）。
- **D. 发布前定稿**：App 名称/包名/图标暂定 电视安装助手/com.tvinstaller/占位矢量图标。

## 六、环境与构建（关键，勿踩坑）

```powershell
# 编译（不要用 gradle wrapper，用户明确要求）
$env:GRADLE_USER_HOME = "D:\Android\.gradle"
Set-Location "D:\Doubao\adb"
& "D:\Android\gradle-8.14.5\bin\gradle.bat" :app:assembleDebug --no-daemon --console=plain
# 增量 ~17-37s；APK 输出：D:\Doubao\adb\app\build\outputs\apk\debug\app-debug.apk（~10.5MB）
```

- Gradle 8.14.5（D:\Android\gradle-8.14.5）、JDK 17、SDK D:\Android\Sdk（platforms 34/36/37）
- 全局初始化脚本 `D:\Android\.gradle\init.d\mirrors.gradle` 注入阿里云镜像，settings 用 PREFER_SETTINGS + 前置阿里云 maven
- adb：`D:\Android\Sdk\platform-tools\adb.exe`

## 七、真机验证要点（已踩过的坑）

**设备**：
- 手机（日常开发验证）：`192.168.31.144:5555`，Redmi 23046PNC9C，Android 15，1080x2400，无线 ADB 已授权
- 电视（上线验收）：`192.168.31.84:5555`，创维 A71 PRO 酷开（getprop 8R710_A7EP / ro.build.product=rtk2886），27 个第三方应用
- 用户说"测试可以放在手机上面测试"——日常用手机，上线验收用电视

**坑（务必记住）**：
1. **无线 ADB 禁 input 注入**：`input tap`/`input keyevent` 抛 `SecurityException: INJECT_EVENTS`（手机和电视都禁）。无法用 adb 模拟点击/按键！验证交互页面的办法：**临时把 MainActivity 默认 screen 改成目标页 → 编译装机 → 截图 → 改回 → 再编译装机**（改回后记得重新装机，勿留临时状态）。
2. **主题验证**：`settings put secure ui_night_mode 2` 不生效；深色只能靠编译期把 ThemeMode 默认改 DARK 或用户手点。
3. **截图正确姿势**：`adb shell "screencap -p /sdcard/x.png"` + `adb pull`。**不要**用 exec-out 重定向（PowerShell 会写坏二进制）。
4. **截图时手机可能有投屏/输入法联动界面**（s2_home2.png/s2_tv.png 曾截到非 App 画面）：先 `am start -n com.tvinstaller/.MainActivity` 拉前台再截；若手机被占用，改用电视 84 验证（两台设备都已授权 RSA）。
5. **prefs 测试写入**：`adb shell "run-as com.tvinstaller sh -c 'echo <base64> | base64 -d > shared_prefs/tvinstaller_prefs.xml'"`（直接 echo XML 会因引号转义失败）。正常 UI 写 prefs 在阶段 6 完成后即可。
6. **pm list packages 输出差异**：目标设备输出 `package:com.xxx`（无 `=/path`），正则须兼容；已修复为 `Regex("package:([^\\s]+)")` + `substringAfterLast('=')`。

**验证矩阵参考**：计划 §7 的 M1–M9（连接/列表/安装/签名冲突/管理操作/遥控/设置/主题/发布）。

## 八、dadb 2.0 API 要点（勿查错）

- 缓存 jar：`D:\Android\.gradle\caches\modules-2\files-2.1\dev.mobile\dadb\2.0.0\65414b6ef5abc51c3940571cc92b99e57fea2d9d\dadb-2.0.0.jar`（可 javap 看签名）
- `Dadb.create(host, port, keyPair?, connectTimeout, socketTimeout, keepAlive)`；连接惰性（首次 open/shell 才建 TCP），TCP 失败抛 AdbConnectException
- `shell(cmd): AdbShellResponse`（getOutput/getErrorOutput/getExitCode/allOutput）
- `install(file, vararg options): InstallResult`——**Failure 的属性是 `reason`（不是 message）**
- `uninstall(pkg): UninstallResult`（Success/Failure(getReason, getExitCode)）
- `AdbKeyPair.generate(privateKeyFile, publicKeyFile)` / `read(...)`

## 九、用户偏好（务必遵守）

- **回复全中文、简短**；不要贴大段英文系统信息（用户多次强调）
- **连续推进**：做完一步继续下一步，有问题自己修复，不要停下来等指令、不要频繁问问题
- 全部中文 UI；低饱和莫兰迪/墨玉双主题 + 跟随系统三档；所有二级页单页不滚动
- 每次重大改动前先 git 提交（可回退），维护中文 CHANGELOG（已有，阶段 0-3 均已记录）
- 测试放真手机 144，验收用创维电视；不要电视模拟器
- 不需要内置 adb 二进制（dadb 纯 Java 实现）

## 十、文件清单（app/src/main/java/com/tvinstaller/）

```
MainActivity.kt           手写导航（ScreenName.HOME/INSTALL）
TvInstallerApp.kt         Application（已注册 Manifest）
AppGraph.kt               手写 DI 容器（prefs/adb）
adb/AdbManager.kt         连接状态机 StateFlow
adb/AppRepository.kt      pm 解析（修复正则版）
adb/Installer.kt          InstallOutcome + install/reinstallAfterUninstall
data/Prefs.kt             IP 列表/主题/最近安装记录
data/AppInfo.kt           应用模型
data/RecentInstall.kt     最近安装模型
ui/theme/Color.kt         Light*/Dark* 色板 + 状态语义色
ui/theme/Theme.kt         ThemeMode（LIGHT/DARK/SYSTEM）+ TVInstallerTheme
ui/theme/CompositionLocals.kt  LocalIsDarkTheme
ui/components/ConnectionStatusBar.kt
ui/screens/HomeScreen.kt  主页（列表+筛选+左下安装 FAB）
ui/install/InstallScreen.kt 安装页（单页）
```

其他：CHANGELOG.md（已维护）、app/proguard-rules.pro、settings.gradle.kts（阿里云前置）、gradle.properties。
