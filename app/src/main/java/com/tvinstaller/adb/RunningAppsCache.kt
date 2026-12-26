package com.tvinstaller.adb

import com.tvinstaller.util.Diag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** 一次抓取的结果：运行中的第三方应用 + 当次认定的桌面包（force-stop 的保护名单） */
data class RunningSnapshot(
    val apps: List<RunningApp>,
    val homePackages: Set<String>,
    val fetchedAt: Long,
)

/** 一键清除的结果：成功几个、哪几个没停掉（桌面包被 guard 拒绝的不算失败，直接跳过） */
data class ClearRunningResult(val cleared: Int, val failed: List<String>)

/**
 * 运行中应用的内存缓存。
 *
 * 解决的问题：弹窗每次打开都现查，`pm list packages -3` + `ps -A` + 两条 dumpsys 一个来回，
 * 打开瞬间是一片空白。现在连接一建立就先抓一次放在这里，点入口直接用缓存渲染，
 * 同时在后台再刷一次；用户看到的第一帧永远是有内容的。
 *
 * 三条纪律：
 * 1. **不轮询**：只在「连接成功」「打开弹窗」「关闭某个应用之后」抓，不平白定时打扰电视。
 * 2. **单飞**：同一时刻只允许一路抓取，[refresh] 撞上正在跑的那次就直接放弃 ——
 *    宁可少刷一次，也不要两条 dumpsys 同时压在同一个 ADB socket 上。
 * 3. **断连即失效**：换了电视、重连过，旧列表可能根本不是这台机器的，一律作废。
 *
 * 忽略名单不在这里过滤：那是纯本地的显示偏好，交给 UI 用 `Prefs.getIgnoredApps()` 现算，
 * 这样「取消忽略」能立刻看到，不必再跑一次 ADB。
 */
class RunningAppsCache(private val adb: AdbManager) {

    private val _snapshot = MutableStateFlow<RunningSnapshot?>(null)
    val snapshot: StateFlow<RunningSnapshot?> = _snapshot.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** 最近一次抓取失败的原因；成功后清空。UI 拿它做一行轻提示 */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** 单飞闸门：tryLock 失败说明已经有一路在跑 */
    private val gate = Mutex()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** 连接成功后预抓一次，失败静默（用户还没打开弹窗，不该被打扰） */
    fun prefetch() = refresh()

    /**
     * 抓一次并覆盖缓存。已经有一路在跑时直接放弃这次调用：
     * 打开弹窗、关闭应用后各触发一次，两者几乎同时发生时只保留先到的那一路。
     */
    fun refresh() {
        scope.launch {
            if (!gate.tryLock()) return@launch
            try {
                fetch()
            } finally {
                gate.unlock()
            }
        }
    }

    /** 断连 / 换设备：缓存和错误一起清掉 */
    fun invalidate() {
        _snapshot.value = null
        _error.value = null
        _refreshing.value = false
    }

    /**
     * 停掉一个应用，成功后立刻把它从缓存里摘掉再触发刷新。
     *
     * 桌面包在这里过两道：缓存里记着的 [RunningSnapshot.homePackages]，
     * 以及缓存为空时的现场补抓 —— 只停进程、不停桌面。
     */
    suspend fun stop(packageName: String): Boolean {
        var guard = _snapshot.value?.homePackages.orEmpty()
        if (guard.isEmpty()) {
            // 首次抓取没拿到桌面包名：停之前补一次，宁可多一个往返也不冒黑屏的险
            guard = adb.withConnection { RunningApps.homePackages(it) }.orEmpty()
        }
        val ok = adb.withConnection { RunningApps.forceStop(it, packageName, guard) } == true
        if (ok) {
            _snapshot.value?.let { s ->
                _snapshot.value = s.copy(apps = s.apps.filterNot { it.packageName == packageName })
            }
            refresh()
        }
        return ok
    }

    /**
     * 一键清除：把 [packages] 里的应用逐个 `am force-stop`。
     *
     * 三条硬约束：
     * 1. **再校验一次桌面**：缓存里的桌面包名之外，执行前现场再取一次并合并成 guard，
     *    命中 guard 的直接跳过（绝不 force-stop 桌面，停了电视就黑屏）。
     * 2. **串行**：整轮只开一条连接，一个包一条命令，前一条回包才发下一条，不并发抢 ADB 通道。
     * 3. **失败不中断**：单个包失败只记进 failed，继续往下清。
     *
     * 清完把成功的包从缓存里摘掉，再刷一次列表。
     */
    suspend fun stopMany(packages: List<String>): ClearRunningResult {
        if (packages.isEmpty()) return ClearRunningResult(0, emptyList())

        val liveHome = runCatching { adb.withConnection { RunningApps.homePackages(it) } }
            .getOrNull().orEmpty()
        val guard = _snapshot.value?.homePackages.orEmpty() + liveHome

        var cleared = 0
        val failed = ArrayList<String>()
        val gone = ArrayList<String>()

        runCatching {
            adb.withConnection { dadb ->
                for (pkg in packages) {
                    if (pkg in guard) {
                        Diag.w("running.clear", "refused to stop guarded package: $pkg")
                        continue
                    }
                    val ok = runCatching { RunningApps.forceStop(dadb, pkg, guard) }
                        .onFailure { Diag.w("running.clear pkg=$pkg", it) }
                        .getOrDefault(false)
                    if (ok) {
                        cleared++
                        gone += pkg
                    } else {
                        failed += pkg
                    }
                }
            }
        }.onFailure { Diag.w("running.clear", it) }

        if (gone.isNotEmpty()) {
            _snapshot.value?.let { s ->
                _snapshot.value = s.copy(apps = s.apps.filterNot { it.packageName in gone })
            }
        }
        refresh()
        return ClearRunningResult(cleared, failed)
    }

    private suspend fun fetch() {
        if (adb.state.value != AdbState.Connected) return
        _refreshing.value = true
        try {
            // 桌面包名一台电视只变一次（换启动器才变），抓到就复用
            val home: Set<String> = _snapshot.value?.homePackages?.takeIf { it.isNotEmpty() }
                ?: adb.withConnection { RunningApps.homePackages(it) }.orEmpty()

            val apps = adb.withConnection { RunningApps.list(it, home) }
            if (apps != null) {
                _snapshot.value = RunningSnapshot(
                    apps = apps,
                    homePackages = home,
                    fetchedAt = System.currentTimeMillis(),
                )
                _error.value = null
            } else {
                // 没拿到：保留上一次缓存，只记一句原因；要是连接已经断了就让缓存作废
                if (adb.state.value != AdbState.Connected) {
                    invalidate()
                } else {
                    _error.value = "读取失败，先显示上次的结果"
                }
            }
        } finally {
            _refreshing.value = false
        }
    }
}
