package com.tvinstaller.update

/**
 * 在线更新的远端配置。Release 公开读取，客户端不需要 token。
 * Gitee 与 GitHub 双端并发请求，同版本时由 pickLatestUpdate 优先 Gitee。
 * 若 GitHub 用户名与 Gitee 不同，只改 GITHUB_OWNER 一行即可。
 */
object UpdateConfig {
    const val GITEE_OWNER = "kijeye"
    const val GITEE_REPO = "tvinstaller"

    // GitHub 账号与 Gitee 不同：Gitee=kijeye，GitHub=ASH-C776
    const val GITHUB_OWNER = "ASH-C776"
    const val GITHUB_REPO = "tvinstaller"

    const val GITEE_RELEASES_API =
        "https://gitee.com/api/v5/repos/$GITEE_OWNER/$GITEE_REPO/releases"
    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases"

    /** 检测节流：24 小时一次 */
    const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    /** 启动后延迟检测，避开首屏高峰 */
    const val START_DELAY_MS = 5_000L
    /** 等用户回到主页面的轮询间隔 */
    const val HOME_POLL_MS = 500L
}
