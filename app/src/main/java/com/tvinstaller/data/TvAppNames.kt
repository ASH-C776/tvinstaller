package com.tvinstaller.data

/**
 * 内置的「电视端应用包名 → 显示名称」对照表。
 *
 * 只干一件事：给「运行中应用」列表补一个人看得懂的名字。
 * 它**不**参与运行状态判断、前台判断、桌面排除、忽略过滤、关闭逻辑，
 * 也和用户备注（[Prefs.getAppNotes]）、忽略名单（[Prefs.getIgnoredApps]）分开存——
 * 备注是用户自己的，映射是内置只读的，互不覆盖。
 *
 * 显示优先级由调用方定：**用户备注 > 本表 > 原始包名**。
 * 查不到就返回 null，列表照常显示包名，不阻塞加载。
 *
 * 维护约定：
 * 1. 一个显示名称可以对应多个包名（渠道版 / 预装版 / 套壳版各占一行），写成 `名称 to listOf(包名…)`；
 * 2. 拿不准的包名宁可不写——写错比缺失更有害，缺失还能靠长按备注补；
 * 3. 只收「包名确认过」的条目；包名来自电视实测、官方商店信息或开源 TV 客户端项目。
 */
object TvAppNames {

    /**
     * 显示名称 → 包名（可多个）。
     * 分组只是给人看的注释，数据结构就是一张扁平表。
     */
    private val GROUPS: Map<String, List<String>> = linkedMapOf(
        // ---------- 主流视频平台（TV 版，多为牌照方套壳名） ----------
        "奇异果TV" to listOf("com.gitvdemo.video"),                      // 银河奇异果（爱奇艺 TV）
        "极光TV" to listOf("com.ktcp.video"),                            // 云视听极光（腾讯视频 TV）
        "酷喵" to listOf("com.cibn.tv"),                                 // CIBN 酷喵（优酷 TV）
        "芒果TV" to listOf("com.starcor.mango", "com.hunantv.imgo.activity"),
        "云视听小电视" to listOf("com.xiaodianshi.tv.yst"),               // bilibili TV 官方
        "BBLL" to listOf("blbl.cat3399"),                                // 第三方 bilibili TV 客户端
        "哔哩哔哩" to listOf("tv.danmaku.bili"),
        "腾讯视频" to listOf("com.tencent.qqlive"),
        "爱奇艺" to listOf("com.qiyi.video"),
        "优酷" to listOf("com.youku.arch.video"),
        "抖音" to listOf("com.ss.android.ugc.aweme"),
        "快手" to listOf("com.smile.gifmaker"),
        "YouTube" to listOf("com.google.android.youtube", "com.google.android.youtube.tv"),
        "SmartTube" to listOf("org.smarttube.stable"),                   // 第三方 YouTube TV 客户端
        "Netflix" to listOf("com.netflix.ninja"),
        "Disney+" to listOf("com.disney.disneyplus"),
        "夸克TV" to listOf("com.quark.yun.tv"),
        "夸克" to listOf("com.quark.browser"),
        "微信" to listOf("com.tencent.mm"),
        "QQ" to listOf("com.tencent.mobileqq"),
        "微博" to listOf("com.sina.weibo"),
        "小红书" to listOf("com.xingin.xhs"),

        // ---------- 音乐 / K 歌 / 有声 ----------
        "QQ音乐" to listOf("com.tencent.qqmusic", "com.tencent.qqmusictv"),
        "网易云音乐" to listOf("com.netease.cloudmusic"),
        "酷狗音乐" to listOf("com.kugou.android"),
        "全民K歌" to listOf("com.tencent.karaoke"),
        "唱吧" to listOf("com.changba"),
        "喜马拉雅" to listOf("com.ximalaya.ting.android"),

        // ---------- 本地播放器 ----------
        "VLC" to listOf("org.videolan.vlc"),
        "MX Player" to listOf("com.mxtech.videoplayer.ad"),
        "Kodi" to listOf("org.xbmc.kodi"),
        "Plex" to listOf("com.plexapp.android"),

        // ---------- 应用市场 / 桌面 / 直播 ----------
        "当贝市场" to listOf("com.coocaa.dangbeimarket"),                 // 创维预装的当贝
        "当贝桌面" to listOf("com.dangbei.tvlauncher"),
        "沙发管家" to listOf("com.shafa.market"),
        "电视家" to listOf("com.dianshijia.newlive"),

        // ---------- 投屏 ----------
        "乐播投屏" to listOf("com.hpplay.happycast"),

        // ---------- 网盘 / 下载 ----------
        "百度网盘" to listOf("com.baidu.netdisk"),
        "迅雷" to listOf("com.xunlei.downloadprovider"),

        // ---------- 工具 ----------
        "CX 文件管理器" to listOf("com.cxinventor.file.explorer"),
        "Clash Meta" to listOf("com.github.metacubex.clash.meta"),
        "创维麦克风" to listOf("com.skyworth.microphone"),

        // ---------- 自家应用 ----------
        "卡喵媒体库" to listOf("com.kijeye.kamiao.media"),
        "文件管家" to listOf("com.kijeye.tvfile"),
        "卡喵输入法" to listOf("com.maomao.ime.tv"),
        "飞牛分享" to listOf("com.kijeye.fnshare.debug"),
    )

    /** 反查表：由 [GROUPS] 生成，避免同一份数据写两遍（改上面那张表就够了） */
    private val BY_PACKAGE: Map<String, String> = buildMap {
        GROUPS.forEach { (name, packages) ->
            packages.forEach { pkg -> put(pkg, name) }
        }
    }

    /** 查不到返回 null —— 调用方据此降级为包名，不要给默认文案 */
    fun of(packageName: String): String? = BY_PACKAGE[packageName]

    /** 条目数（自检用：加了新应用后可以在日志里打一眼） */
    val size: Int get() = BY_PACKAGE.size
}
