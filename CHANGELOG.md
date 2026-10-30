# 更新日志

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
