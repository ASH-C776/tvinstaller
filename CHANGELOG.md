# 更新日志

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
