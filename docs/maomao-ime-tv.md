# 卡喵输入法 TV（Maomao IME）技术方案

> 目标：手机打字 → 电视输入框直接出字。电视端不画键盘，只做一个「接收器式输入法」。
> 适用工程：`D:\Doubao\adb`（TVInstaller 仓库），新增 `:ime` 模块，`:app` 里加一个常驻输入条。

---

## 1. 一句话结论

**不走 ADB 传文本，走电视上的独立 TCP 通道；ADB 只负责「装好、开好」这一下。**

| | ADB 传文本（旧想法） | 独立 TCP（本方案） |
|---|---|---|
| 依赖 | 电视「网络调试」必须一直开着 | 只要输入法被选中 |
| 重启后 | 创维这类 ROM 会关 ADB，通道直接断 | 不受影响 |
| 时延 | 每条 `am broadcast` 几十 ~ 几百 ms | 局域网 socket，个位数 ms |
| 双向 | 难（要 `logcat` 回读） | 天然双向，电视端能回显当前输入内容 |
| 中文 | 靠 shell 转义，符号容易坏 | JSON + UTF-8，原样过 |

ADB 仍然离不开，但只用于四件事：`pm install` 装输入法、`ime enable` / `ime set` 切换、读电视 IP、读已装版本号。做完这四步就该退休。

---

## 2. 电视端：卡喵输入法 TV

### 2.1 定位
它**不是输入法键盘**，是「接收输入法」。之所以必须实现为 `InputMethodService`，是因为只有 IME 才能拿到目标输入框的 `InputConnection`，绕开 IME 就只能靠事件注入（拼音合成、中文丢字都是这么来的）。

### 2.2 界面（极简，一条）
- 默认面板高度约 96dp，一条浅色横条：
  - 左：状态圆点（灰=未连接 / 绿=已连接）＋ `卡喵输入法`
  - 右：一个小「切换」按钮 → 打开系统输入法设置
- 不画任何按键。中文、emoji、标点全部由手机端输入法完成。
- 「切换」这个按钮**必须留**：IME 是自己声明为默认输入法的，如果没有任何出口，用户遇到问题就卡死在卡喵里出不来。这是唯一不能省的元素。

### 2.3 上屏逻辑
1. 手机端每次内容变化 → 发全量字符串；
2. IME 收到 → `setComposingText(text, 1)` 后立刻 `finishComposingText()`，让文本**立即落定**、不闪下划线；
3. 手机端点「完成 / 回车」→ 发 `commit` 指令 → `commitText` + `sendKeyEvent(ENTER)`（按需）→ 电视端自动收起面板；
4. 手机端清空 → 发全量空串，等价于全选删除。

光标、选区、emoji 面板、多行编辑 v1 全不做。

### 2.4 技术要点（IME 的坑）
- `InputMethodService` 只在被选中 / 有输入框时存活，**不能当常驻服务用**。socket 在 `onCreate` 起、`onDestroy` 关。
- 用户切回电视原生输入法后，端口就没了 → 手机端连不上，输入条显示「电视未使用卡喵输入法」，并提供「一键切回」按钮（走 ADB `ime set`，如果 ADB 也不通就提示去电视设置里手动切）。
- 消息到达时 `getCurrentInputConnection()` 可能为 null（正在切换输入框）→ 缓存最后一次连接，且只在 `onStartInput` 之后写。
- `onStartInput` 里读 `EditorInfo.inputType`：数字/电话/密码 → 通知手机端切数字键盘（顺手做，成本很低）。
- Android 8+ 广播限制与 `am broadcast` 包名参数问题，本方案不需要广播，天然规避。

---

## 3. 通道与配对

- 端口：**固定 47231**（可在电视端设置里改，手机端存；固定端口是为了手机端不用扫描）
- 传输：TCP + 换行分隔 JSON（UTF-8），单条上限 64KB
- 配对：IME 首次启动生成 **6 位数字码**，显示在电视面板上（首次连接时显示 5 分钟）；手机端第一次连接带码握手，服务端下发 `token`（UUID），手机端持久化，之后直连不再要码
- 一台电视只绑一台手机；手机端可「解绑」，电视端清空 token 后回到待配对
- 局域网明文 + token 认证：防同网段误注入即可，不做加密（家庭网络）

### 3.1 协议（v1）
```
C→S  {"t":"hello","v":1,"code":"123456","dev":"Pixel"}      首次配对
S→C  {"t":"ok","token":"<uuid>","ime":"com.kijeye.maomaoime"}  
C→S  {"t":"hello","v":1,"token":"<uuid>"}                    之后每次
S→C  {"t":"state","text":"电视输入框当前内容","hint":"number"}  可选，用于手机端回显
C→S  {"t":"text","s":"你好世界"}                              全量下发
C→S  {"t":"commit"}                                          落定并收起
```
`state` 是加分的：手机端输入条能显示电视上已有的文字（比如搜索框里原来有内容），不会盲打。

---

## 4. 手机端：TV 助手里的输入条

- 位置：遥控页顶栏（「TV助手 / 连接状态」）下方，一整行 48dp 胶囊；未连接时置灰
- 点击 → 弹出手机系统键盘（Compose `BasicTextField` + `FocusRequester`），内容变化 debounce 300ms 后发全量
- 状态：只用一个圆点（灰/绿/红），不弹 toast、不写提示文案
- 手机键盘上的「完成」→ 发 `commit`，顺手收起手机键盘
- 设置页增两处开关：「卡喵输入法」安装/启用/恢复原输入法、当前绑定设备信息与解绑

---

## 5. 工程组织

```
D:\Doubao\adb
├── app/                    现有手机端（TV 助手）
│   └── src/main/assets/maomaoime-<ver>.apk   ← 构建时由 :ime 产物拷入
├── ime/                    新增：电视端输入法（独立 APK）
│   ├── applicationId = com.kijeye.maomaoime
│   ├── minSdk 21 / targetSdk 24（IME 不需要高 target，绕开前台服务限制）
│   └── 纯 View 实现，不引 Compose（体积 100~300KB）
└── settings.gradle.kts     加 include(":ime")
```

- 签名：`ime` 复用根目录 `keystore.properties`，与手机端同签名，省事
- 打包：`app` 加一个 task，依赖 `:ime:assembleRelease` 并把产物复制到 `app/src/main/assets/`，文件名带版本号，手机端据此判断是否需要升级
- 升级判断：`pm dump com.kijeye.maomaoime` 读 versionCode，低于内置版本就 `pm install -r`
- 装法：push 到 `/data/local/tmp/` 再 `pm install -r`（避免流式通道在部分电视 ROM 上失败）

---

## 6. 首次使用流程（全自动，用户只按一次「开启」）

1. 手机点「开启手机输入」
2. `pm path` 检测是否已装 → 没装就 push + `pm install -r`
3. `ime enable com.kijeye.maomaoime/.MaomaoImeService`，`ime set` 切成卡喵，**记下原 IME id 存 prefs**
4. 电视面板显示 6 位码；手机读取面板文字？→ 不做 OCR，改为：手机端提示「看一眼电视上的数字」，由用户输一次；或走 ADB 读（IME 把码写进 log / 或经 `settings` 读出）。**建议先做手动输入一次**，简单可靠
5. 之后每次：连 47231（token）→ 输入条可用

失败兜底：`ime set` 被 ROM 拦 → 提示去电视「设置 → 输入法」手动切；socket 连不上 → 提示检查是否同网段，或改用 ADB 通道（`adb forward tcp:47231 localabstract:maomaoime`，需要电视 ADB 在线）。

---

## 7. 风险清单

| 风险 | 影响 | 对策 |
|---|---|---|
| 电视 ROM 限制 IME 切换 | 装了用不了 | ADB 强设 + 手动兜底提示 |
| **横屏电视默认被判「全屏输入法」**（实测已确认） | 面板铺满整屏或干脆不显示 | `onEvaluateFullscreenMode()` 强制返回 `false`，实测后 96dp 薄条正常显示（144px @1080p） |
| 手机与电视不在同一网段（访客 WiFi / AP 隔离） | socket 连不上 | 检测后提示；备用 ADB forward 通道 |
| 输入法被系统杀掉 | 通道断 | 面板状态点实时反映；重连自动 |
| 部分电视输入框只接受按键事件（游戏类） | 无法输入 | v1 不支持，明确边界 |
| 长文本 / 中文长句 | 单条过大 | 64KB 分片，按 4KB 切 |
| 用户忘记当前是卡喵输入法 | 电视遥控打字失效 | 面板常驻一条 + 切换按钮 |
| **force-stop / 覆盖安装输入法包**（实测已确认） | 系统把默认输入法回退到原输入法，卡喵掉线 | 升级用 `install -r` 后必须立刻 `ime set` 回来；绝不 force-stop 自己的输入法 |

---

## 7.1 真机验证结论（2026-12-17，创维 8R710_A7EP / Android 13）

验证工程：`D:\Doubao\maomao-verify`（standalone，蛋壳输入法 `com.maomao.ime.tv` + 双输入框测试 Activity）。

| 待验证项 | 结果 |
|---|---|
| 能否 `ime enable` / `ime set` 第三方输入法 | ✅ 成功，系统默认输入法可被切换 |
| 96dp 薄面板是否显示 | ✅ 显示为底部一条（1080p 下 144px，约占 7.5%） |
| 系统是否误判全屏模式 | ⚠️ 默认返回 `true`，必须强制 `false` 才能显示薄面板 |
| 面板开着时遥控器方向键是否穿透到 App | ✅ 穿透：App 收到 `KEY down code=20`，焦点 A→B |
| 换框时 `onStartInput` 是否重回调 | ✅ `onFinishInput` → `onStartInput(fieldId=2)`，面板不重建、不退出 |
| 能否识别新框类型 | ✅ 读 `inputType=TEXT/PASSWORD(129)`，可据此切手机键盘 |
| `setComposingText` + 中文上屏 | ✅ 广播注入「你好世界」原样落屏，无乱码 |
| 默认输入法 | 出厂即搜狗 TV 版 `com.sogou.inputmethod.iot`（用户说的「扫码输入」那个） |

结论：**「输入法常开 + 遥控器直接换框」这条路成立**，不需要像搜狗那样先 Back 退出输入法。

### 7.1.1 socket 链路验证（MuMu 12 / Android 15，x86_64）

蛋壳里加了最小 TCP 通道后实测：

| 待验证项 | 结果 |
|---|---|
| 端口可达 | ✅ 直连 `192.168.31.173:47231` 成功，`TcpClient.Connect` 11–15ms |
| 配对握手 | ✅ 6 位码换 token；重连带 token 直接 `bound:true`，不再要码 |
| 单条上屏延迟 | ✅ 端到端 1–5ms（`applyText` 本体 1–5ms），中文无乱码 |
| 持连接中途切换输入框 | ✅ `fieldId=1 → 2`、`TEXT → PASSWORD`，连接全程不断，后续文字落到新框 |
| 断线处理 | ✅ 客户端断开后服务端还能接受下一次连接 |
| 长稳 | ⚠️ 首轮测试中 MuMu 实例整体崩过一次（非应用异常，实例 `is_android_started` 变 false），用 `MuMuManager.exe control -v 0 launch` 重启后复测正常 |

踩到两个环境坑（仅模拟器相关，真机无此问题）：
- MuMu 带硬键盘，`show_ime_with_hard_keyboard=0` 时输入法根本不显示，需置 1（或直接点输入框）；
- 对输入法包 `force-stop` 后，默认输入法会被 MuMu 重置回自带搜狗，必须重新 `ime set`。


---

## 8. 里程碑

- **M1 链路验证（半天）**：手搓一个最小 IME（只打日志 + 起 socket），在电视上 `ime enable/set` 成功、手机 `telnet` 发一段中文能进搜索框
- **M2 输入法成型**：面板一条、状态点、切换按钮、token 配对、全量上屏 + commit
- **M3 手机端接入**：遥控页输入条、安装/启用/恢复流程、绑定管理
- **M4 打磨**：输入类型联动（数字/密码）、`state` 回显、断线重连、升级检测

---

## 9. 待拍板

1. 包名用 `com.kijeye.maomaoime` 还是 `com.maomao.ime.tv`
2. 配对码：手动输入一次（推荐，稳），还是想办法自动读
3. `ime` 的 APK 内嵌进 TV 助手（+200KB 左右，离线可用）还是运行时从 Release 下载
4. 电视面板那条要不要保留「切换」按钮（推荐保留）

---

## 12. 遥控器切回电视自带输入法（2026-12-18）

**场景**：人手边没手机，但卡喵输入法接管了输入、又觉得不好用，想立刻退回电视原输入法去点按或用遥控器语音。

**做法（电视端，`maomao-verify/ime`）**
- 面板挂着时按**菜单键**（`KEYCODE_MENU`，另兼容 `KEYCODE_TV_CONTENTS_MENU`）→ 面板原地切成确认条「切回「搜狗输入法」？　取消 / 切换」，**不弹系统对话框**（输入法窗口是非聚焦窗口，弹窗会吞键，所以确认条直接画在面板里）。
- 确认态按键：`←/→` 在取消/切换之间移，`OK` 执行，`菜单/返回` 撤销；其余键一律吞掉，不漏到电视上的应用。
- 执行走 `InputMethodService.switchInputMethod(id)`（IME 自身可调，不需要 `WRITE_SECURE_SETTINGS`、不需要 ADB）；失败退到 `showInputMethodPicker()`。
- 目标输入法来自 `InputMethodManager.getEnabledInputMethodList()` 里排除自己后的第一个，并用 `prefs["lastOtherIme"]` 记住上次选的那台，下次默认选它。
- 切完 1.2s 回读 `Settings.Secure.DEFAULT_INPUT_METHOD`，若仍是自己就在面板右侧小字提示「没切成功，请到电视设置里选输入法」，不假装成功。
- 面板右侧常态小字「菜单键 · 切换输入法」，是提示不是按钮（面板不可聚焦，给按钮也点不到）。

**手机端（`adb` 仓库 `ime/ImePack.kt`）**
- `otherImes(dadb)`：`ime list -s` 去掉自己那一行，得到电视上还有谁。
- `restoreDefault(dadb)`：`ime enable` + `ime set <对方>`，以 `settings get secure default_input_method` 的实际值为准判定成功。
- 不依赖「事先记住原值」——电视上现在启用着谁就问谁，所以早先被切走、没记录的情况也能退回去。

**已知风险**：`MENU` 是普通键不是系统键，但仍有 ROM 会先把它交给前台应用的 options menu。若某台机器按菜单键没反应，兜底是电视「设置 → 系统 → 输入法」本身就能用遥控器改，或在手机端点一键切回。

## 13. 面板：正常高度 + 上面两个圆角（2026-12-19 终版）

面板就是一条内容行的正常高度 **96dp**，不再有上方 84dp 的虚高，也不是渐变、不是半透明。

- **垂直居中**：文字到面板上沿、到电视下边框的距离相等（`root.setGravity(CENTER)`，内容行占满面板高度再居中）。实测文字墨迹中心 1006.5px，面板几何中心 1008.5px（1080p、240dpi）。
- **只圆上面两个角**：`GradientDrawable#setCornerRadii` 传 `{r,r, r,r, 0,0, 0,0}`，半径 **24dp**（≈36px）。下沿贴屏幕边，不需要圆角 —— 跟安卓原生底部弹出框同一套做法。
- **实底**：`panelBg()` 直接当填充色，没有 alpha。文字压在任何画面上都清楚，这也是去掉渐变的理由（渐变要在 180dp 高度上把"有底衬"锁在文字附近，代价是面板变高、顶端有淡边）。
- **窗口底色必须透明**：`IME window` 自带底色会把两个圆角填成方的（还会露出比面板亮 7 个色阶的矩形边）。`softWin.getWindow().setBackgroundDrawable(ColorDrawable(TRANSPARENT))` 这行不能删。

**配色**：素色深空灰，R=G=B 不带蓝调 —— 夜间 `#2A2A2A`、白天 `#F2F2F2`；确认按钮底 `#3A3A3A` / `#4E4E4E`，选中实底 `#4E4E4E`，正文 `#EDEDED`。

**代码入口**：`panelBackground()`（新，取代原来的 `panelScrim()/scrimAlpha()/smoothstep()/withAlpha()`，那几个已删）。

## 13.1 发布纪律（务必遵守）

**每次更新电视端安装包，必须同时把它装到手机上。** 手机助手内置的 `assets/maomao-ime.apk` 由 `:app:syncImeApk` 在 `preBuild` 自动同步，所以顺序固定为：

1. `gradle -p D:\Doubao\maomao-verify :ime:assembleDebug`（出新的 IME 包）
2. `adb -s 192.168.31.84:5555 install -r -d <ime-debug.apk>` + `ime enable` + `ime set`（电视端）
3. `gradle -p D:\Doubao\adb :app:assembleDebug`（自动把新 IME 包塞进 assets）
4. `adb -s 192.168.31.145:5555 install -r -d <app-debug.apk>`（手机端）

漏掉第 3、4 步，手机上点「安装输入法」就会往电视装旧版 —— 这就是之前"电视界面又变回白白丑丑"的根因。
## 14. 配对：所有可能卡住的情况与现在的处理（2026-12-19）

配对协议只有一条：手机 `hello{token|code}` → 电视对得上就回 `ok{token}`，对不上回 `err{bad-code,bound}`。
「显示未配对」这件事，代码层面只有三种来源：**hello 被拒**、**连接根本没到电视**、**状态机把别的失败画成了未配对**。

### 14.1 逐条列清（现在的行为）

| # | 情况 | 代码表现 | 现在的处理 |
|---|---|---|---|
| 1 | 第一次用，还没输过码 | `NeedPair(boundElsewhere=false)` | 面板显示「配对码 123456」，手机弹配对层，输一次即可 |
| 2 | 电视换过 IP（DHCP 换址），手机按新 IP 查不到令牌 | 以前：hello 带空 token → 被拒 → 死锁；现在：`getImeToken` 回落到「最后一次配对令牌」 | 直接连上，并把这个 token 迁到新 IP 名下 |
| 3 | 手机重装 App / 清数据 / 换新手机 | 令牌没了，电视 bound=true | 电视收到被拒的 hello 后**亮码 2 分钟**，手机上输一次即重新绑定（服务端允许用码覆盖旧令牌） |
| 4 | 同一台电视被另一台手机配对过（token 被覆盖） | 旧手机 hello 被拒 | 同上：面板亮码，旧手机输码即可夺回 |
| 5 | 输入法被卸载重装（数据清空，pairCode 变新） | 电视 bound=false | 面板本来就显示新码，正常配对 |
| 6 | 输入法进程被系统杀掉又拉起 | pairCode/token 在 SharedPreferences 里，不变 | 无需重配；手机重连即可 |
| 7 | 切回系统输入法后没切回来 | 47231 端口可能还开着，但 IP 层能连、会话却绑在旧输入法实例上 | 点手机输入条会先查 `default_input_method`，不是卡喵就 `ime set` 回来并重建会话 |
| 8 | 电视没开机 / 不在同一网段 / 端口被挡 | `ConnectException`/`SocketTimeoutException` | 不进 NeedPair，显示「连不到电视 · 检查同一 Wi-Fi、电视是否开机」，颜色是红 |
| 9 | 电视上没装输入法 | `pm list` 查不到 | 显示「电视上还没装卡喵输入法」，点一下进安装引导，不弹配对 |
| 10 | ADB 通、但 `settings get secure default_input_method` 读失败 | `probe` 返回 null | 显示「暂时读不到电视输入法状态 · 点一下重试」，**不误报成"不是默认"** |
| 11 | hello 回了非 ok 的其它东西（旧版本电视端的 `no-auth`） | 走同一分支 | 也进 NeedPair，但会先清掉本地残牌，避免拿坏 token 反复撞 |
| 12 | 连接/握手超时（1800ms / 2500ms） | `Failed("电视没有回应")` | 显示「电视输入断开 · 正在重连」，静默重连 3 次，不打扰用户 |
| 13 | 电视只保留一个客户端，新连接会踢掉旧的 | 旧会话读到 EOF → Failed → 2 秒后自动重连 | 用 `generation` 会话代号挡住「旧会话收尾杀掉新会话」；自动重连任务被单独持有，手动连接时先取消 |

### 14.2 关键常量与入口

- 手机：`Prefs.getImeToken/setImeToken/clearImeToken`（IP 键 + `ime_token_last` 兜底）、`TvInputClient.runSession` 的 `else` 分支（拒绝处理）、`ImeBarState.imeBarState()` 的 `NeedPair` 分支
- 电视：`MaomaoImeService.handleClient` 的 `hello` 段（`pairCodeUntil = now + 120s`）、`renderStatus` 的 `showCode = !bound || now < pairCodeUntil`
- 端口/超时：`47231`、连接 1800ms、握手 2500ms、心跳 15s、重连 3 次 / 间隔 2s