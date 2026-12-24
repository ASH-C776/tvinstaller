# 卡喵 TV 助手 · 原生风格（M3）代码审查报告

- 审查对象：`D:\Doubao\adb`（`com.tvinstaller`，0.6.8）
- 审查方式：只读通读源码 + 资源清单 + 本地图标库核对，**未改任何代码**
- 结论基准：Material Design 3 / Material You；素材依据《图标资源与使用规范（AI 协作指引）》
- 统计口径：`app/src/main/java` 下 39 个 Kotlin 文件；`res/drawable` 下业务图标 0 个（仅启动图标 PNG）

---

## 一、全局问题总结

1. **缺令牌层**：`MaterialTheme.shapes` 引用 **0 次**；圆角散落 9 档（2/8/10/12/14/16/22/26/胶囊），dp 字面量 47 种；`AppTypography` 定义好了却被 **35 处 `fontSize=` 覆盖、42 处 `fontWeight=` 硬写**。视觉一致性全靠各处手写数字维持。
2. **图标全部手绘**：底栏齿轮/托盘、电源、相机、喇叭、主页、方向环、回车、感叹号均为 `Canvas + Path` 自绘（`res/drawable` 无业务矢量）。描边宽度各写一套比例（0.075–0.13×边宽），与 Material 的 24dp/2dp 栅格不同族。
3. **颜色双轨**：`colorScheme` 只覆盖 14 个角色，遥控键另有一套 `KeyPurple/Teal/Brick/Blue`（不在 ColorScheme 内），再加 `TvInputBar` 直接 `Color(0xFF2E333C)`、状态字色 `StatusInk`、`RemoteScreen.kt` 内 **29 处 `Color.White`** 当键面文字。换主题时这套硬色不跟随。
4. **反馈两套语言**：M3 组件自带水波纹；自绘键走 `pointerInput + 自绘 glow`，另有 4 处 `indication = null`。且大量 `Box.background(shape).clickable{}` **未 `clip` 就 `clickable`**，水波纹是矩形、会溢出圆角。
5. **组件选型混搭**：Button 15 / TextButton 6 / OutlinedButton 1 / 自绘胶囊与分段并存；`Switch` 0、`Scaffold` 0、`TopAppBar` 0；`elevation` 全项目仅 3 处 → Filled/Tonal/Elevated 的层级语义没有建立。

---

## 二、可修改项清单

> 位置格式：`文件:行`。优先级 P0=肉眼可见的不统一、改动小；P1=体系性但需分批；P2=可选收敛。

### 色彩系统

| 位置 | 当前问题 | 原生统一建议 | 素材映射 | 优先级 |
|---|---|---|---|---|
| `ui/remote/TvInputBar.kt:112` | 输入条底色硬写 `Color(0xFF2E333C)` / `Color(0xFFFFFFFF)`，与 `DarkSurfacePanel` 同值但绕过主题 | 改用 `colorScheme.surfaceContainer`（或新建 `LocalKeyPalette.surface`） | — | P0 |
| `ui/remote/RemoteScreen.kt:29 处 Color.White`（如 1087、1412、1827、1951） | 键面文字/图标直接用 `Color.White`，深色键 + 白字没有语义 | 定义 `onKey` 角色（放 `statusPalette` 或新 `KeyPalette`），取值仍可为白，但走令牌 | — | P1 |
| `ui/theme/Color.kt:21-25,48-52` | `KeyPurple/KeyTeal/KeyBrick/KeyBlue` 未进 `ColorScheme`，靠 `if (dark) DarkKeyX else LightKeyX` 在 3 个文件里重复取 | 收进 `StatusPalette` 同级的新 `KeyPalette`（已有 `statusPalette()` 先例，扩展成本最低） | — | P1 |
| `ui/components/AppSheet.kt:93` / `DevicePickerLayer.kt:47` / `settings/SettingsScreen.kt:290` | 遮罩透明度 0.32 / 0.30 / 0.28 三个值 | 统一一个 `Scrim` 常量（M3 建议 32%） | — | P1 |
| `RemoteScreen.kt:1068,1145,1563,1795,1904` | 键描边 `Color.White.copy(alpha=0.45f)` + 1.5dp，五处重复 | 收敛为 `KeyBorder`（色+宽度）令牌 | — | P2 |
| `ui/theme/Theme.kt:62` | `onError = Color(0xFF20242B)` 就地写字面量（同文件其他角色都用常量） | 补 `DarkOnError` 常量 | — | P2 |

### 形状与尺寸

| 位置 | 当前问题 | 原生统一建议 | 素材映射 | 优先级 |
|---|---|---|---|---|
| 全项目 | 圆角 9 档：2（进度条）/8（状态条、重试胶囊）/10（分段、码格）/12（输入条、回车、菜单项）/14（卡片、按钮、菜单）/16/22（遥控键）/26（弹层顶角）/胶囊 | 建 `Shapes` 令牌：4/8/12/16/28 + `KeyShape=22dp`、`Pill`；`MaterialTheme.shapes` 接入 | — | P1 |
| `ui/components/ConnectionStatusBar.kt:133` vs `TvInputBar.kt:111` | 同屏上下两条横条，圆角 8dp vs 12dp | 统一 12dp（输入条更高，取大值） | — | P0 |
| `RemoteScreen.kt:132-152` | `OkKeySize 76 / ToolKeySize 68 / VolKeySize 68 / VolHotHeight 96 / TopReserve 202 / KeyStackBase 308` 等布局常数与散布的 47 种 dp 并存 | 抽 spacing 令牌 4/8/12/16/24/32；这些"按屏幕算"的常数保留 | — | P2（动布局，风险高） |
| `SettingsScreen.kt:394,308,451,482,571,615,693` | 6 处形状各写 10/12/14dp | 归入 8/12 两档 | — | P1 |
| `install/InstallSheet.kt:311,369,396,414` / `remote/ImePairSheet.kt:151,215` | 卡片/按钮 14dp、按钮 12dp、码格 10dp 混用 | 卡片与按钮同取 12dp（或全 16dp），码格并入同一档 | — | P1 |

### 图标与图形

| 位置 | 当前问题 | 原生统一建议 | 素材映射（已核实存在） | 优先级 |
|---|---|---|---|---|
| `ui/components/NavIcons.kt:26,56` | 底栏两枚图标是手绘托盘/齿轮（8 齿用循环 `drawLine` 拼） | 换 VectorDrawable，24dp、`materialiconsoutlined` 变体 | `file/download`（安装）、`action/settings`（设置） | P0 |
| `RemoteScreen.kt:1840 PowerIcon` | 自绘圆弧 + 竖线 | `action/power_settings_new` | 同上 | P1 |
| `RemoteScreen.kt:1960 CameraIcon` | 自绘机身/取景器 | `image/photo_camera` | 同上 | P1 |
| `RemoteScreen.kt:1710 SpeakerIcon` | 自绘喇叭 | `av/volume_up`（按住分裂态可保留自绘方向位） | 同上 | P1 |
| `RemoteScreen.kt:1419 HomeGlyph` | 自绘屋顶+屋身 | `home/home`（分类名就是 home） | 同上 | P1 |
| `RemoteScreen.kt:1268 DirectionTrack` | 四段圆角矩形+三角，半径/厚度自定 | 属遥控器核心隐喻，**建议保留自绘**，仅统一描边栅格 | — | P2 |
| `remote/RemoteTopBar.kt:97` 感叹号 | 自绘圆点+竖线，20dp | 24dp + `action/info`（或 `alert/warning` 视语义） | 同上 | P2 |
| `TvInputBar.kt:203` 回车 | 自绘 ↵，17dp | 24dp + `hardware/keyboard_return`（`return` 在库中**不存在**，已核实） | 同上 | P2 |
| 全项目图标描边 | 比例 0.075/0.08/0.085/0.105/0.12/0.13 六套 | 统一 24dp 下 2dp（0.083）；特殊尺寸按比例换算 | — | P2 |
| 全项目图标尺寸 | 主流 24dp，例外 17dp / 20dp / 28dp（底栏） | 24 为默认；28 仅底栏（已有注释说明）可保留 | — | P2 |

> 方案 A（file-icon-vectors）本工程暂无文件类型列表，**不适用**；若后续安装页展示 apk/视频等文件类型，再按规范接入 `apk.svg`、`blank.svg` 兜底。
> SVG 转 VectorDrawable 注意：本地 `24px.svg` 为固定黑填充，需 `android:fillColor` + Compose `tint` 才能跟主题。

### 排版

| 位置 | 当前问题 | 原生统一建议 | 素材映射 | 优先级 |
|---|---|---|---|---|
| `RemoteScreen.kt:1410,1831,1952`、`SettingsScreen.kt:366(15sp)` 等 | 35 处 `fontSize` 覆盖；其中 10sp 低于自身设定的 12sp 可读下限 | 10sp→`labelSmall(12sp)`；其余映射 `titleMedium/bodyLarge/labelLarge` | — | P1 |
| `RemoteScreen.kt:1088,1090,1590,1696,1703` | OK/音量符号 18–22sp 手写、`letterSpacing 0.5sp` | 收进 typography 三个角色 | — | P2 |
| 全项目 42 处 `fontWeight=` | SemiBold/Medium/Bold 混用（如 `ConnectionStatusBar.kt:149,172`、`SettingsScreen.kt:424`） | 交由 typography 角色决定，仅在确有强调处覆盖 | — | P2 |

### 组件风格

| 位置 | 当前问题 | 原生统一建议 | 素材映射 | 优先级 |
|---|---|---|---|---|
| `InstallSheet.kt:406-414`、`ImePairSheet.kt:145-151` | M3 `Button` 但把 shape 覆盖成 12/14dp，与默认胶囊不一致 | 二选一：全站自定义 `ButtonDefaults.shape`（令牌），或回归默认胶囊 | — | P1 |
| `ConnectionStatusBar.kt:130` | 自绘 `Row + background(shape)` 当状态条 | 改 `Surface(shape=…, color=…)`，语义与 elevation 一并具备 | — | P1 |
| `SettingsScreen.kt:308,449,571,615,693` | 菜单/行/输入容器全是 `Box + background` | 行改 `ListItem`/`Surface`，容器改 `Surface(tonalElevation)` | — | P2 |
| 弹层体系 | 4 处 `AlertDialog`（`InstallSheet.kt:499`、`UpdateDialog.kt:47,89,124`）+ 自研 `AppSheet`/`DevicePickerLayer`/`ImePairSheet` 三种底部浮层 | 明确两类：**系统对话框**（AlertDialog）与**AppSheet 底部浮层**；`DevicePickerLayer`/`ImePairSheet` 复用 `AppSheet` 外壳 | — | P1 |
| `ImePairSheet.kt:212-245` | 6 位码用透明 `BasicTextField(fontSize=1.sp)` 叠在自绘格子上，读屏读不到内容 | 保留视觉，补 `semantics { contentDescription }` 或用 `TextField` + `visualTransformation` | — | P2 |

### 状态与反馈

| 位置 | 当前问题 | 原生统一建议 | 素材映射 | 优先级 |
|---|---|---|---|---|
| `ConnectionStatusBar.kt:133-134`、`SettingsScreen.kt:394-418,446-457`、`TvInputBar.kt:196-200` | `background(shape)` 后直接 `clickable`，水波纹是矩形、溢出圆角 | 先 `.clip(shape)` 再 `.clickable`，或换 `Surface(onClick=)` | — | **P0** |
| `RemoteScreen.kt:1916-1924` | 截屏键 `indication = null`，只有 0.96 缩放；同排关机键走 pointerInput 自绘 | 二者取同一反馈策略（要么都给 ripple，要么都只给 scale+glow） | — | P2 |
| `RemoteScreen.kt:1081,1569,1805` vs `TvInputBar.kt:186-195` | 禁用态两套：`alpha 0.4` / 显式换色 | 统一 `disabledAlpha`（M3 建议 38%）令牌 | — | P1 |
| `BottomNavBar.kt:48`(10dp)、`RemoteScreen.kt:966`(12dp)、其余 0 | 阴影层级不统一，且 `AppSheet` 无阴影 | 定 3 级 elevation 令牌；`AppSheet` 是否有意无影**待确认** | — | P2 |
| 按键缩放 | 0.9 / 0.95 / 0.96 / 1.06 四种按下比例，spring 参数反复手写 | 抽 `PressScale` 与统一 spring | — | P2 |

---

## 三、不可修改项说明（本次不动）

1. **手势判定参数**：`TapHoldMs=400`、`thresholdPx=26dp`、`previewPx=14dp`、`deadPx=18dp`、音量 `12dp/22dp + 1.4 斜率`（`RemoteScreen.kt:1457-1458,1522,1534`）。改这些等于改手感，属功能范围。
2. **连发节拍与键值语义**：`RepeatPerKeyMs=240`、`RepeatFirstKeyMs=320`、`DpadRepeatBurst=VolRepeatBurst=1`、`startRepeat()` 全部 keycode 映射。
3. **布局骨架**：四区 `Column`、`edgeGap` 动态计算（`RemoteScreen.kt:975`）、`TopReserve/KeyStackBase` 的屏幕适配逻辑。
4. **输入条位置算法与高度**（`RemoteImeBar.kt` 46dp + 空隙居中 + 4dp 夹取）；`TvInputBar` 的焦点/键盘联动（`focusSignal`、断线收键盘）。
5. **AppSheet 自研而非 `ModalBottomSheet`** 的决定（导航栏色阶原因，`AppSheet.kt:45-55` 有注释）。
6. **派生状态与流程**：`imeBarState()` 文案表、`DevicePicker` 切设备副作用、`Haptics` 播放窗口抢占、`Diag` 日志点。
7. **电视端 IME 面板**（96dp/24dp 圆角/`#2A2A2A`）不在本工程，勿在此改。

---

## 四、待补充信息

1. **品牌色方向未定**：是保留莫兰迪/墨玉这套自定义色（现状），还是转 M3 baseline/动态色？这决定 P0 的第一步是"补令牌"还是"换色板"。
2. **图标替换的描边风格**：`materialiconsoutlined`（1.5–2dp 线性）与现有自绘 0.075–0.13 比例并存，需确认统一采用 outlined，还是部分用 round。
3. **`OK` 键与方向环是否属于品牌资产**：若保留自绘，只做栅格对齐；若替换，需重新设计遥控器隐喻（Material 无对应"方向环"图标）。
4. **`AppSheet` 无阴影、截图预览 12dp 阴影**是否有意（无注释）。
5. **是否为 App 增加 UI 截图基线**（现无任何截图像素回归手段，改完只能人工目视）。

---

## 五、高效执行路线（本阶段不执行）

| 步骤 | 内容 | 收益 | 风险 | 验证 |
|---|---|---|---|---|
| S1 | 只建令牌，不改调用点：`Shapes` 接入、`KeyPalette`、`Scrim`、`disabledAlpha` | 后续每步都变简单 | 极低（纯新增） | 编译 + 静止页无变化 |
| S2 | 一屏内清色与圆角：输入条 + 状态条（8→12dp、去硬编码底色） | 同屏最刺眼的两处一次消除 | 低 | 手机目视 |
| S3 | 图标第一批：底栏 2 枚 + 顶栏感叹号（静态页） | 与系统图标同族的观感立刻变化 | 低 | 手机目视 |
| S4 | 遥控核心页图标：按"电源→相机→喇叭→主页"一次 1–2 个 | 核心页视觉统一 | 中（触摸热区/居中） | 真机目视 + 按一下确认热区 |
| S5 | 反馈统一：`clip` 后再 `clickable`、禁用态、截屏键 indication | 消除"波纹方角"瑕疵 | 低 | 手动点按 |
| S6 | 组件收口：Button shape、状态条 Surface 化、弹层两类、字号回收 | 体系化收尾 | 中（弹层结构） | 逐页目视 |
| S7 | 排版：10sp→12sp、OK/音量字号入角色 | 可读性 | 低 | 目视 |

顺序理由：S1 零风险且是后续前提；S2/S3 收益/风险比最高且都在单屏；S4 起进入遥控器核心页，必须一个一个来；字号放最后，因为它最容易引起"看起来全变了"的连锁反应。

---

## 六、执行记录

### S1（0.6.9，2026-12-24）已完成 · 只建令牌
- 新增 `ui/theme/Dimens.kt`（`Spacing` / `Corner` / `Radius` / `AppShapes` / `KeyShape` / `KeyBorderWidth` / `Alpha` / `scrimColor()`）
- 新增 `ui/theme/KeyPalette.kt`（四键色 + `onKey` + `border`，`keyPalette()`）
- 新增 `ui/theme/Surfaces.kt`（`panelSurface()`）
- `Color.kt` 增 `LightOnKey` / `DarkOnKey` / `LightKeyBorder` / `DarkKeyBorder`
- `Theme.kt` 的 `AppTypography` 补 display×3、headline×3
- **零调用点改动**：`AppShapes` 未接进 `MaterialTheme`，`keyPalette()` 未接入任何键，`panelSurface()` 未接入输入条
- 编译通过；0.6.9 debug 已出，手机无线 ADB 离线未装机
- 下一步 S2：输入条 + 状态条同屏收口（底色走 `panelSurface()`、圆角 8→12、遮罩统一 `scrimColor()`）

### S2（0.6.10，2026-12-24）已完成 · 同屏收口
- `TvInputBar.kt:111-112`：`RoundedCornerShape(Corner.Md)` + `panelSurface()`；顺带删除失效的 `dark` 局部量与 import（深色值不变；浅色 #FFFFFF → #FDFCFA，差 2 色阶）
- `ConnectionStatusBar.kt:133`：`RoundedCornerShape(8.dp)` → `Corner.Md`（12dp）
- 遮罩三处 → `scrimColor()`：`AppSheet.kt:93`（0.32→0.30）、`DevicePickerLayer.kt:47`（0.30 不变）、`SettingsScreen.kt:290`（0.28→0.30）
- 编译通过；0.6.10 已装手机（USB `K7ROP7N7ZDTO7XAU`），启动无 FATAL
- 未动：状态条内「重试」小胶囊仍是 8dp（不在本轮范围）、波纹/clip（S5）、图标（S3/S4）
- 下一步 S3：底栏两枚图标换 outlined 矢量（`file/download`、`action/settings`），24dp，一次编译 + 目视

### S3（0.6.11，2026-12-24）已完成 · 底栏图标 outlined 化
- 新增 `res/drawable/ic_nav_install.xml`（`file/download` outlined）、`res/drawable/ic_nav_settings.xml`（`action/settings` outlined），均取自 `D:\work buddy\图标\material-design-icons-4.0.0`（Apache 2.0），24dp 栅格
- `NavIcons.kt`：`InstallNavIcon` / `SettingsNavIcon` 由 `Canvas + Path` 改为 `Icon(painterResource(...), tint = tint)`；删除 `iconStroke()` 及 `Canvas / Path / Offset / Stroke / StrokeCap / StrokeJoin / DrawScope / cos / sin` import
- 保持：函数签名 `(tint: Color, modifier: Modifier = Modifier)`、调用点 `BottomNavBar.kt:83-84`、`NavIconSize = 28dp`、`contentDescription = null`、颜色来源（调用方传 tint）
- 尺寸结论：24dp 只是矢量栅格；底栏**显示尺寸仍 28dp**，未改 `NavIconSize`，故占位与点击区域零变化。若要求视觉也 24dp，属新需求，需单独批准
- 编译通过（两次：换图标后一次、升版 0.6.11 后一次）；0.6.11 已装手机 `K7ROP7N7ZDTO7XAU`，`versionName=0.6.11`，启动无 FATAL；adb `screencap` 自查底栏两枚图标已生效、描边与同屏 `Icons.*` 一致
- 观感变化（预期）：安装图标由「U 形托盘 + 箭头」变官方下载符号；设置图标由「圆环 + 8 齿」变官方轮廓齿轮
- 未动：其他任何图标（OK 键、方向环、电源、相机、喇叭、主页、回车、感叹号）、布局、逻辑、波纹/clip、`AppShapes`
- 下一步 S4：处理 `NavIcons` 之外剩下的自绘图标（电源/相机/喇叭/主页），仍按 outlined 与 24dp 栅格对齐——是否包含 OK 键与方向环待确认

### S4（0.6.12，2026-12-24）已完成 · 遥控页四图标 outlined 化 + 底栏「安装」返工
- **返工**（用户验收 S3 时指出语义不符）：`ic_nav_install.xml` 由 `file/download`（`src/file/download/materialiconsoutlined/24px.svg`）改为 `action/android`（`src/action/android/materialiconsoutlined/24px.svg`），文件名不变故调用点零改动
  - 素材核实：`action/android` 五变体齐全；outlined 与 filled 的 MD5 不同（701 vs 681 字节）但**均为实心剪影**，素材库无 android 线稿版
- 新增 `ic_key_power.xml`（`action/power_settings_new`）、`ic_key_camera.xml`（`image/photo_camera`）、`ic_key_volume.xml`（`av/volume_up`）、`ic_key_home.xml`（`action/home`）
  - 全部取自 `materialiconsoutlined`，24dp 栅格，`pathData` 直接取 SVG 原 `d`（不再手工改写，避免转写错误）
  - 另记：`hardware/power_settings_new`、`home/home` 目录不存在，实际路径是 `action/power_settings_new`、`action/home`
- `RemoteScreen.kt`：`PowerIcon` / `CameraIcon` / `SpeakerIcon` / `HomeGlyph` 四个函数体改为 `Icon(painterResource(...), tint = …)`，签名 `(modifier, color)` 与 `HomeGlyph(modifier)` 均不变
  - 新增 import：`androidx.compose.material3.Icon`、`androidx.compose.ui.res.painterResource`（`com.tvinstaller.R` 原有）
  - 旧绘图 API 仍被 `DirectionTrack`（`Path`/`drawRoundRect`/`CornerRadius`）、`ScreenshotButton` 旋转环（`drawArc`/`Stroke`）使用，未删任何 import
- 保持：调用点（`ToolKey.icon` 传 `Modifier.size(24.dp)`、`HomeGlyph` 30dp、`SpeakerIcon` 24dp）、tint 来源、按压缩放、长按进度、键位布局
- 编译通过；0.6.12 已装手机 `K7ROP7N7ZDTO7XAU`，`versionName=0.6.12`，启动无 FATAL，截屏自查五图标生效
- 待确认：底栏安卓机器人为实心剪影，与右侧 outlined 齿轮视觉重量不一致；若要线稿版机器人，素材库无此资产，需另找或自绘
- 未动：OK 键、方向环、回车、感叹号、底栏设置图标、布局、逻辑、波纹/clip、`AppShapes`
- 下一步 S5（建议）：处理未 clip 就 `clickable` 的四处点击反馈（`ConnectionStatusBar.kt:133`、`SettingsScreen.kt:394/449`、`TvInputBar.kt:196`），仍按最小改动 + 单次编译

### S5（0.6.13，2026-12-24）部分完成 · 底栏图标高度统一 + 四处裁形；弹层动画根因未定位
- **底栏图标高度统一（已执行）**：`NavIcons.kt` 加 `InstallIconVisualInset = 1.5.dp`，只对 `InstallNavIcon` 用 `modifier.padding(...)`
  - 证据（路径几何，非目测）：`ic_nav_install.xml` 的 `action/android` 纵向 ~0.15→22.5（约 22.4/24）；`ic_nav_settings.xml` 的 `action/settings` 纵向 2→22（20/24）
  - 28dp 容器下二者显示高度 ~26.1dp vs ~23.3dp；内缩 1.5dp 后机器人 ~23.3dp，与齿轮齐平
  - 未改：`NavIconSize=28dp`、容器高度、点击区、选中态、居中方式
  - 尝试过像素实测（`screencap` + 逐像素包围盒），但前台被其他 App 占用抓到的不是本应用，测量作废，未据此下结论
- **四处点击反馈裁形（已执行）**：`ConnectionStatusBar.kt:134-136`、`SettingsScreen.kt:397-408`（`SegmentedRow`，10dp）、`SettingsScreen.kt:448-456`（`DeviceRow`，14dp→`rowShape`）、`TvInputBar.kt:197-201`（回车键，12dp→`enterShape`），均在 `background`/`clickable` 之前补 `.clip(shape)`
- **弹层入场动画不连贯（未执行，停止待确认）**：读码未找到可证实缺陷
  - `AppSheet.kt:71-73` 入场只有一条 `progress.animateTo(0f, tween(260))`，位移 `translationY = progress * sheetHeightPx`（`:107`），遮罩 `alpha = 1 - progress`（`:92`）
  - `InstallSheet.kt` 内部无第二套动画（grep `animate|Animated|tween|spring` 只命中 import 与一个 `LaunchedEffect`）；`:294-301` 只有文案随探测结果变化
  - 候选根因（均未证实）：① 首帧 `sheetHeightPx` 初值 1f 与测量时序；② 探测完成后文案长短变化引起的视觉跳动；③ 260ms tween 与遮罩同起同止的手感问题
  - 需要用户一句话描述具体表现（先闪全屏再滑入 / 滑一半卡一下 / 到位后抖一下 / 点了没反应）后才能做最小修复
- 编译通过；0.6.13 未装机（手机离线）
- 下一步 S6：按用户确认后的动画根因修入场动画，或继续 P1 剩余项（29 处 `Color.White`、9 档圆角、Button shape 覆盖）

### S6（0.6.14，2026-12-24）已完成 · 安装弹层入场跳动根因确认与最小修复
- **根因链路（已证实）**：
  1. `InstallSheet.kt:107-108`：`imePresence = null`、`imeProbing = false` 是初始值
  2. `:114-122` `LaunchedEffect(adbState)`：先 `imeProbing = true`（`:119`），再挂起等待 `ImePack.probe`（`:120`），回来后写 `imePresence` 并 `imeProbing = false`（`:120-121`）
  3. `:295-303` `imeTone` 随状态三跳：`else → "未连接电视"`（1 行）→ `"正在检查电视…"`（1 行）→ `"已装好，还不是默认输入法 · 点一下切换"`（**2 行**，用户截图里「换」字单独掉到第二行）
  4. 该文案渲染在 `:340-344` 的 Text，位于输入法 `Card`（`:304-347`）里 → 文字多一行，卡片和整层高度各多一行
  5. `AppSheet.kt:106` `onSizeChanged { sheetHeightPx = it.height }` + `:107` `translationY = progress * sheetHeightPx`：入场 260ms 期间高度变大，位移同步变大；入场结束后弹层是贴底 `BottomCenter`，高度变大则顶端瞬间上移
- **修复**：`InstallSheet.kt:340-347` 该 Text 加 `minLines = 2`（并把原因写进注释）
  - 只占位，不改文案、不改探测逻辑、不改按钮可用状态、不改安装流程
  - 已装/未装两种状态本来就是 2 行，所以最终高度不变，只有首帧从 1 行变 2 行
- 未动：`AppSheet` 结构、`tween(260)`、遮罩 `alpha`、拖拽关闭、`imeBarState` 文案表
- 编译通过；0.6.14 未装机（手机 `.145:5555` 连接被拒，`adb mdns` 只剩 `.173` 与电视）

### S7（0.6.15，2026-12-24）已完成 · 低风险批：顶栏问号 + 回车矢量 + 3 处 12sp + 禁用态令牌
- **素材核实（事实）**：`src/action/` 下帮助类目录实有 `help`、`help_outline`、`help_center`、`info`、`info_outline`、`question_answer`
  - `action/help_outline/materialiconsoutlined/24px.svg`（383B）：外圆环 2→22 + 问号，线宽 2 → 选定
  - `action/help/materialiconsoutlined/24px.svg`（408B）：实心圆底挖空问号，属「实心圆」观感，作为候选排除
  - `action/info*`：语义是「信息」，用户明确禁止顶替，未用
- **顶栏改动**：`RemoteTopBar.kt` 的 `HelpIcon` 由 `Canvas(size 20dp)` 改 `Icon(painterResource(R.drawable.ic_help_question), size 24dp, tint=onSurfaceVariant)`
  - 尺寸依据：`help_outline` 圆环外径占栅格 20/24，24dp 显示 → 视觉外径 20dp（与改前手绘一致）；线宽 2/24≈8.3% 与原 8% 对齐
  - 34dp 热区 / `clip(CircleShape)` / `clickable` / `contentDescription = null` 未变
  - 新增 `ic_help_question.xml`：SVG 的隐式重复命令已展开为显式 `s`，避免解析歧义
- **回车改动**：`TvInputBar.kt` 的 `EnterButton` 由 `Canvas(size 17dp)` 改 `Icon(painterResource(R.drawable.ic_enter_return), size 18dp, tint=同前)`
  - 素材：`src/hardware/keyboard_return/materialiconsoutlined/24px.svg`；墨迹占 19×12，18dp 显示约 14.3×9dp，高度贴近改前手绘 9.9dp
  - 36dp 按钮 / 12dp 圆角 / 背景与 tint / 启用禁用分支 / 回调均未变
- **字号**：`RemoteScreen.kt` 三处 `10.sp → 12.sp`（`ActionPill` 文案 ~1412、`ToolKey` 标签 ~1794、截屏键文案 ~1901），全项目 10sp 计数已归零，其余 39 处字号覆盖未动
- **禁用态**：`RemoteScreen.kt` 5 处 `else 0.4f → else Alpha.Disabled`（0.38）；`TvInputBar.kt` 回车禁用文字 `0.35f → Alpha.Disabled`；两文件各补 `import com.tvinstaller.ui.theme.Alpha`
- 未动：`Color.White` 31 处、`if (dark) DarkKeyX` 9 处、圆角收口、状态条 `Surface` 化、按钮 shape、弹层体系、按下比例、截屏键 indication、阴影层级
- 编译通过并装机：`versionName=0.6.15`，启动无 FATAL，顶栏问号与回车矢量真机正常渲染
