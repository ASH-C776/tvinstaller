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
 * 1. 一个显示名称可以对应多个包名（渠道版 / 预装版 / 手机版各占一行），写成 `名称 to listOf(包名…)`；
 * 2. 拿不准的包名宁可不写——写错比缺失更有害，缺失还能靠长按备注补；
 * 3. 数据来源：电视实测包列表、电视自带应用管理面板逐条核对，
 *    以及公开的 TV 端包名整理（CSDN《TV版应用包名 TV常用apk包名》、ZNDS / 当贝商店信息）。
 */
object TvAppNames {

    /**
     * 显示名称 → 包名（可多个）。
     * 分组只是给人看的注释，数据结构就是一张扁平表。
     */
    private val GROUPS: Map<String, List<String>> = linkedMapOf(
        // ---------- 主流视频平台（TV 版多为牌照方套壳名） ----------
        "银河奇异果" to listOf("com.gitvdemo.video"),                     // 爱奇艺 TV
        "云视听极光" to listOf("com.ktcp.video"),                          // 腾讯视频 TV
        "CIBN酷喵" to listOf("com.cibn.tv"),                              // 优酷 TV
        "芒果TV" to listOf("com.starcor.mango", "com.hunantv.imgo.activity"),
        "云视听小电视" to listOf("com.xiaodianshi.tv.yst"),                // bilibili TV 官方
        "BBLL" to listOf("blbl.cat3399"),                                  // 第三方 bilibili TV 客户端
        "哔哩哔哩" to listOf("tv.danmaku.bili"),
        "腾讯视频" to listOf("com.tencent.qqlive"),
        "爱奇艺" to listOf("com.qiyi.video"),
        "优酷" to listOf("com.youku.arch.video"),
        "抖音" to listOf("com.ss.android.ugc.aweme"),
        "西瓜视频" to listOf("com.ixigua.android.tv.wasu"),
        "快手" to listOf("com.smile.gifmaker"),
        "斗鱼" to listOf("com.douyu.xl.douyutv"),
        "虎牙" to listOf("com.duowan.kiwitv"),
        "CIBN高清视频" to listOf("cn.cibntv.ott"),
        "CIBN聚精彩" to listOf("com.pplive.androidxl"),
        "电视猫" to listOf("com.moretv.android"),
        "电视家" to listOf("com.dianshijia.newlive", "com.elinkway.tvlive2"),
        "HDP直播" to listOf("hdpfans.com"),
        "飞牛TV" to listOf("com.trim.tv"),
        "网易爆米花" to listOf("com.netease.filmlytv"),
        "YouTube" to listOf("com.google.android.youtube", "com.google.android.youtube.tv"),
        "SmartTube" to listOf("org.smarttube.stable"),                     // 第三方 YouTube TV 客户端
        "Netflix" to listOf("com.netflix.ninja"),
        "Disney+" to listOf("com.disney.disneyplus"),
        "夸克TV" to listOf("com.quark.yun.tv"),
        "夸克" to listOf("com.quark.browser"),

        // ---------- 社交 / 图文 ----------
        "微信" to listOf("com.tencent.mm"),
        "QQ" to listOf("com.tencent.mobileqq"),
        "微博" to listOf("com.sina.weibo"),
        "小红书" to listOf("com.xingin.xhs"),
        "快看漫画" to listOf("com.kuaikan.comic.tv"),
        "汽车之家" to listOf("com.autohome.tvautohome"),
        "熊猫阅读" to listOf("com.panda.reader"),
        "头条资讯" to listOf("com.tv.topnews"),

        // ---------- 音乐 / K 歌 / 有声 ----------
        "QQ音乐" to listOf("com.tencent.qqmusic", "com.tencent.qqmusictv"),
        "酷我音乐" to listOf("cn.kuwo.music.tv"),
        "网易云音乐" to listOf("com.netease.cloudmusic"),
        "酷狗音乐" to listOf("com.kugou.android"),
        "咪咕爱唱" to listOf("com.iflytek.aichang.tv"),
        "全民K歌" to listOf("com.tencent.karaoke", "com.tencent.karaoketv"),
        "唱吧" to listOf("com.changba", "com.changba.sd"),
        "百灵K歌" to listOf("com.lutongnet.kalaok2"),
        "喜马拉雅" to listOf("com.ximalaya.ting.android", "cn.tvapp88888888.ximalayafm"),

        // ---------- 本地播放器 ----------
        "VLC" to listOf("org.videolan.vlc"),
        "MX Player" to listOf("com.mxtech.videoplayer.ad"),
        "Kodi" to listOf("org.xbmc.kodi"),
        "Plex" to listOf("com.plexapp.android"),

        // ---------- 应用市场 / 桌面 / 系统工具 ----------
        "当贝市场" to listOf("com.dangbeimarket", "com.coocaa.dangbeimarket"),
        "当贝桌面" to listOf("com.dangbei.tvlauncher"),
        "沙发管家" to listOf("com.shafa.market"),
        "装机必备" to listOf("com.tv.zhuangjibibei"),
        "悟空遥控器" to listOf("com.wukongtv.wkhelper"),
        "UC浏览器TV" to listOf("com.ucbrowser.tv"),
        "一键清理" to listOf("com.qq.cleaning"),
        "视频加速器" to listOf("com.tv.shipinjiasu"),

        // ---------- 投屏 ----------
        "乐播投屏" to listOf("com.hpplay.happyplay.aw", "com.hpplay.happycast"),

        // ---------- 购物 ----------
        "电视淘宝" to listOf("rca.rc.tvtaobao"),
        "苏宁易购" to listOf("com.suning.tv.ebuy"),

        // ---------- 运动健康 ----------
        "当贝健身" to listOf("com.dangbei.health.fitness"),
        "氧气瑜伽" to listOf("com.dangbei.yoga"),
        "即刻运动" to listOf("com.fittime.tv.common"),
        "Keep" to listOf("com.gotokeep.androidtv"),

        // ---------- 教育 / 亲子 ----------
        "互动白板" to listOf("com.sylincom.education"),
        "贝瓦儿歌" to listOf("com.slanissue.tv.erge"),
        "儿歌多多" to listOf("com.duoduo.child.story4tv"),
        "悟空识字" to listOf("air.com.gongfubb.wksz.tv"),
        "悟空数学" to listOf("air.com.gongfubb.wk123.tv"),
        "小学名师课堂" to listOf("com.geling.view.gelingtv_XX_tongbu_dangbei"),
        "爱奇艺儿童版" to listOf("com.happy.wonderland"),
        "亲宝宝TV版" to listOf("com.dw.btime.tv"),

        // ---------- 游戏 ----------
        "JJ斗地主" to listOf("cn.jj.tv"),
        "地铁跑酷" to listOf("com.minicliphr.subwaysurfing"),

        // ---------- 网盘 / 下载 ----------
        "百度网盘" to listOf("com.baidu.netdisk"),
        "迅雷" to listOf("com.xunlei.downloadprovider"),

        // ---------- 工具 / 相册 ----------
        "CX文件管理器" to listOf("com.cxinventor.file.explorer"),
        "Clash Meta" to listOf("com.github.metacubex.clash.meta"),
        "创维麦克风" to listOf("com.skyworth.microphone"),
        "MT Photos" to listOf("com.mtmttech.tv"),
        "Aerial" to listOf("app.orchard.tv"),
        "BT" to listOf("com.chinasoul.bt"),
        // 2026-12-26 从电视拉下 base.apk（v1.9.3, versionCode 1935）用 aapt2 读 application-label 核对，
        // APK 内自带 label 就是「应用管家」，与反编译工程标注一致。
        "应用管家" to listOf("com.yunpan.appmanage"),

        // ---------- 创维 / 酷开系统自带（2026-12-26 电视应用管理面板截图逐条核对） ----------
        // 多为 uid=1000 的系统应用，不会进「运行中」第三方列表；
        // 收进来是为了收藏启动 / 备注兜底时也能显示名字。
        "荣耀隔空视界" to listOf("com.skyworth.desktopfusion"),
        "应用圈" to listOf("com.tianci.appstore"),
        "无线投屏" to listOf("com.sky.smartcast"),
        "爱投屏" to listOf("com.tianci.de"),
        "办公桌面" to listOf("com.skyworth.officehomepage"),
        "设置" to listOf("com.skyworth.setting"),
        "百变艺术屏" to listOf("com.coocaa.screensaver"),
        "无线音响" to listOf("com.skyworth.btspeaker"),
        "媒体播放器" to listOf("com.tianci.localmedia"),
        "小福家" to listOf("com.coocaa.familychat.tv"),
        "电视管家" to listOf("com.coocaa.tvmanager"),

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
