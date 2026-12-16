# TV助手（TVInstaller）

通过局域网 **无线 ADB** 给 Android 电视一键安装 APK 的 Android 工具应用。
不需要电脑、不需要 root、不需要 USB 连接——装好电视端 ADB 后，手机在同一局域网内即可安装应用、管理应用、遥控操作。

纯 Kotlin + Jetpack Compose + Material3 实现，ADB 协议由 [dadb](https://github.com/mobile-dev-inc/dadb)（纯 Kotlin，不内置 adb 二进制）承载。

## 功能

| 模块 | 说明 |
|---|---|
| 一键安装 | SAF 选择 APK → 自动解析包信息（包名/版本/大小）→ 无线安装（支持覆盖/降级 `install -r -d`）→ 实时进度与结果反馈；签名冲突自动提示「先卸载再重装」 |
| 最近安装 | 记录最近 2 条安装（文件名/结果/时间），持久化文件授权，一键重装免重新选文件 |
| 应用管理 | 电视应用列表（全部/第三方/系统筛选），点击详情弹层：打开 / 卸载 / 禁用 / 清缓存；系统应用仅开放「打开/禁用」，危险操作均有确认 |
| 无线遥控 | 四分区遥控页：上区「关机 + 截屏」→ 音量区 → 方向轨道 + OK → 主页（两侧滑出返回/菜单）。方向轨道上按住或滑动即发方向键（摇杆手感）；**OK 与主页为 400ms 抬手确认**，按住超过 400ms 视为犹豫、抬手不触发；音量区左右滑动调音量、上滑一键静音，带震动反馈 |
| 截屏 | 电视侧 `screencap` 落盘 → ADB 直传二进制 → 保存到相册「电视截屏」，截屏键上方浮出 2 秒缩略图 |
| 在线更新 | 启动后静默检查 Gitee + GitHub Release（同版本优先 Gitee），24h 节流；有新版本弹窗展示更新说明，下载进度 + FileProvider 覆盖安装；设置页可手动检查 |
| 多设备 | 保存多条电视 IP（可设默认，启动自动连接），端口默认 5555 |
| 主题 | 浅色（莫兰迪柔彩）/ 深色（墨玉深彩）/ 跟随系统 三档，全页面即时换肤 |

## 截图

| 主页应用列表 | 应用详情 | 遥控页 | 设置页 |
|---|---|---|---|
| ![主页](screenshots/home.png) | ![应用详情](screenshots/detail.png) | ![遥控页](screenshots/remote.png) | ![设置页](screenshots/settings.png) |

## 快速开始

### 1. 电视开启 ADB 调试

以创维酷开（coocaa）系统为例（不同版本菜单位置略有差异）：

1. 打开电视 **设置 → 通用设置 → 开发者选项**（若无此项：到「系统信息」中连续点击「版本号」5 次开启开发者模式）
2. 打开 **ADB 调试**（或「网络调试 / USB 调试」）
3. 记录电视当前 IP（见下一步）

> 其他品牌（小米/海信/TCL 等）：在对应系统的「开发者选项」中打开 ADB 调试即可。部分电视需在「关于」里连点版本号先开启开发者模式。

### 2. 固定电视 IP（重要）

无线 ADB 依赖稳定的局域网 IP：

- **推荐**：在路由器管理页把电视设为**静态 IP 绑定**（DHCP 保留），保证重启后 IP 不变
- 或：在电视「网络设置」中手动配置静态 IP（需与路由器网段一致）

### 3. 安装本应用

- 直接从本仓库 **Releases** 下载最新 APK 安装到手机（Android 8.0+）
- 或自行构建（见下方「构建」）

### 4. 使用

1. 打开应用，进入 **设置** 添加电视 IP（端口 5555）并设为默认
2. 首次连接时电视会弹出 **RSA 授权确认**，在电视上点击「允许」
3. 返回即进入 **遥控页**（常驻主页）；底部悬浮导航条三枚图标：安装（底部弹层选 APK）、应用列表、设置

## 构建

环境要求：JDK 17、Android SDK（compileSdk 36）、Gradle 8.14+（项目不包含 wrapper，用本机 gradle 构建）。

```bash
gradle :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

发布版签名（Release keystore）见 `keystore/` 说明（不随仓库分发，自行保管）。

## 技术栈

- Kotlin + Jetpack Compose + Material3，单模块包分层（ui / adb / data / util）
- dadb 2.0（纯 Kotlin ADB 协议实现，不内置 adb 二进制）
- OkHttp 4.12（在线更新检查与 APK 下载）
- StateFlow 驱动 UI，手写极简依赖容器（无 Hilt）
- SharedPreferences 持久化（IP 列表 / 主题 / 最近安装 / URI 授权）
- minSdk 26（Android 8.0+），targetSdk 36

## 权限说明

| 权限 | 用途 |
|---|---|
| INTERNET / ACCESS_NETWORK_STATE | 无线 ADB 网络通信、在线更新检查 |
| VIBRATE | 遥控手势的触觉反馈（吸附、连发、作废提示） |
| REQUEST_INSTALL_PACKAGES | 在线更新下载后拉起系统安装器（需在系统设置允许「安装未知应用」） |
| WRITE_EXTERNAL_STORAGE（仅 Android 9- 运行时请求） | 低版本截屏保存（Android 10+ 走 MediaStore 免权限） |

## License

[MIT](LICENSE)
