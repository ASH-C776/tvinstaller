package com.tvinstaller.ui.apps

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.R
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RunningApp
import com.tvinstaller.adb.RunningApps
import com.tvinstaller.adb.TvStats
import com.tvinstaller.adb.TvStatsReader
import com.tvinstaller.data.TvAppNames
import com.tvinstaller.ui.components.AppSheet
import com.tvinstaller.ui.theme.Radius
import com.tvinstaller.ui.theme.Spacing
import com.tvinstaller.ui.theme.statusPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 弹层里的两个分段：运行中 / 收藏 */
private enum class AppTab(val label: String) {
    RUNNING("运行中"),
    FAVORITES("收藏"),
}

/**
 * 列表视口固定显示几行整行（不切半行）：两个 Tab **共用同一个高度**，切换时不重算、不闪变，
 * 多出来的应用靠滑动看。视口高度按行高算出来，见 [listViewport] 的注释。
 */
private const val VisibleRows = 3

/** 切换动画时长：横向滑动 + 淡入淡出，两个方向等长 */
private const val TabSwitchMillis = 230

/**
 * 应用弹层：上「运行中」、上「收藏」，默认停在「运行中」。
 *
 * 运行中：只列第三方应用（`pm list packages -3` + `ps -A`），前台项高亮 + 「前台」标签，
 * 右侧常驻关闭钮（`am force-stop`，不二次确认），长按整行弹「备注 / 忽略 / 收藏」。
 *
 * 收藏：只存包名，进来时现查一次运行状态 —— 绿点＝在跑、红点＝装了没跑、灰点＝已卸载；
 * 整行点一下就直接启动（`monkey` → `am start` 兜底），启动成功给一行提示后自动收起。
 *
 * 数据一律现查（打开补一次 + 手动刷新，不轮询）；忽略只是本地隐藏，既不卸载也不停进程。
 * 名称统一按「用户备注 > 内置对照表 [TvAppNames] > 原始包名」，副行恒显示包名。
 * 外壳复用 [AppSheet]，卡片与文字层级照搬安装弹层。
 */
@Composable
fun RunningAppsSheet(onDismiss: () -> Unit) {
    val adbState by AppGraph.adb.state.collectAsState()
    val snapshot by AppGraph.running.snapshot.collectAsState()
    val refreshing by AppGraph.running.refreshing.collectAsState()
    val fetchError by AppGraph.running.error.collectAsState()
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(AppTab.RUNNING) }

    // 备注 / 忽略 / 收藏：全在本地 SP 里，改完即回读，不碰电视
    var notes by remember { mutableStateOf(AppGraph.prefs.getAppNotes()) }
    var ignored by remember { mutableStateOf(AppGraph.prefs.getIgnoredApps()) }
    var favorites by remember { mutableStateOf(AppGraph.prefs.getFavoriteApps()) }

    // 收藏页要判断「还装不装」：进收藏页时查一次全量包列表
    var installed by remember { mutableStateOf<Set<String>?>(null) }
    var checkingInstalled by remember { mutableStateOf(false) }

    var tip by remember { mutableStateOf<String?>(null) }
    var tipOk by remember { mutableStateOf(true) }
    var busyPackage by remember { mutableStateOf<String?>(null) }
    var launching by remember { mutableStateOf<String?>(null) }
    // 正在改备注的包名（null = 没有弹输入框）
    var editing by remember { mutableStateOf<String?>(null) }
    // 长按选中的包名（null = 没有弹操作菜单）
    var acting by remember { mutableStateOf<String?>(null) }
    // 「已忽略应用」管理面板
    var managingIgnored by remember { mutableStateOf(false) }
    // 一键清除进行中：按钮置灰 + 轻量 loading，防连点
    var clearing by remember { mutableStateOf(false) }
    // 电视资源占用（内存/CPU/GPU）：只读展示，拿不到的项隐藏
    var stats by remember { mutableStateOf<TvStats?>(null) }
    var statsFetching by remember { mutableStateOf(false) }
    // 运行中列表的滚动位置：每次刷新完成回到顶部
    val runningListState = rememberLazyListState()
    // 收藏列表的滚动位置：切走再切回来不跳（状态挂在弹层上，不随页面销毁）
    val favoritesListState = rememberLazyListState()

    // 列表视口高度 = 整整 VisibleRows 行的行高（+ 行间距），不多不少：
    //   一行 = 上下内边距 12+12 + 大字行高 + 2dp + 小字行高（两种行结构一致）
    // 行高从 Typography 的 lineHeight 现算，系统放大字号时视口跟着长，不会把第三行切一半
    val typo = MaterialTheme.typography
    val listViewport = with(LocalDensity.current) {
        val rowHeight = 24.dp + typo.bodyLarge.lineHeight.toDp() + 2.dp + typo.bodySmall.lineHeight.toDp()
        rowHeight * VisibleRows + Spacing.Sm * (VisibleRows - 1)
    }
    // 提示行也恒定占一个 bodySmall 行高：切到收藏时「正在确认收藏项状态…」出现/消失，
    // 弹层高度不变，标题行 / Tab / 按钮就不会跟着上下一跳
    val noticeRowHeight = with(LocalDensity.current) { typo.bodySmall.lineHeight.toDp() }

    // 读一次资源占用：失败保留上一次的值，不弹错误（纯粹是辅助信息）
    fun loadStats() {
        if (statsFetching) return
        statsFetching = true
        scope.launch {
            val fresh = runCatching { AppGraph.adb.withConnection { TvStatsReader.read(it) } }
                .onFailure { /* 读不到就当没有，不动界面 */ }
                .getOrNull()
            statsFetching = false
            if (fresh != null && !fresh.isEmpty) stats = fresh
        }
    }

    // 缓存已在手，这里只是补一次最新；撞上正在跑的那一路会被单飞闸门挡掉
    LaunchedEffect(Unit) { AppGraph.running.refresh() }

    // 每次打开弹窗查一次资源占用（就这一次，不轮询；异步，不挡列表）
    LaunchedEffect(Unit) { loadStats() }

    // 刷新完成（快照换了新的抓取时间）就滚回列表最顶部：前台应用本来就置顶，回顶即可见
    LaunchedEffect(snapshot?.fetchedAt) {
        if (snapshot != null) {
            runCatching { runningListState.scrollToItem(0) }
        }
    }

    // 每次进「收藏」都现查一次安装状态，不缓存、不轮询
    LaunchedEffect(tab, adbState) {
        if (tab != AppTab.FAVORITES || adbState != AdbState.Connected) return@LaunchedEffect
        checkingInstalled = true
        installed = AppGraph.adb.withConnection { RunningApps.installed(it) }
        checkingInstalled = false
    }

    // 忽略只在 UI 层生效：取消忽略立刻能看到，不必重跑 ADB
    val running = remember(snapshot) { snapshot?.apps.orEmpty() }
    val runningSet = remember(running) { running.map { it.packageName }.toSet() }

    val visibleRunning = remember(running, ignored) {
        running.filterNot { it.packageName in ignored }
    }
    val visibleFavorites = remember(favorites, ignored) {
        favorites.filterNot { it in ignored }
    }

    /** 显示名：用户备注 > 内置对照表 > 包名（三处共用同一套规则） */
    fun labelOf(pkg: String): String =
        notes[pkg]?.takeIf { it.isNotBlank() } ?: TvAppNames.of(pkg) ?: pkg

    AppSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // 标题行：与安装弹层同一套「标题 + 右上操作」
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "应用",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                // 一键清除：只清当前「运行中」列表里的第三方应用，桌面已由数据层硬排除。
                // 槽位恒定（收藏页淡出 + 禁用），不靠 if 增删子项 —— 否则标题行会瞬间重排，
                // 右边的刷新 / 关闭钮跟着错一下
                val onRunningTab = tab == AppTab.RUNNING
                val clearAlpha by animateFloatAsState(
                    targetValue = if (onRunningTab) 1f else 0f,
                    animationSpec = tween(TabSwitchMillis),
                    label = "clearAlpha",
                )
                val clearEnabled = onRunningTab && adbState == AdbState.Connected &&
                    !refreshing && !clearing && visibleRunning.isNotEmpty()
                TextButton(
                    onClick = {
                        // 目标快照一次，清除过程中列表变化不影响本轮
                        val targets = visibleRunning.map { it.packageName }
                        if (targets.isEmpty() || clearing) return@TextButton
                        scope.launch {
                            clearing = true
                            tip = null
                            val result = AppGraph.running.stopMany(targets)
                            clearing = false
                            tipOk = result.failed.isEmpty()
                            tip = when {
                                result.failed.isEmpty() -> "已清除 ${result.cleared} 个应用"
                                result.cleared == 0 -> "清除失败：${result.failed.size} 个应用"
                                else -> "已清除 ${result.cleared} 个，${result.failed.size} 个失败"
                            }
                        }
                    },
                    enabled = clearEnabled,
                    modifier = Modifier.graphicsLayer { alpha = clearAlpha },
                    contentPadding = PaddingValues(horizontal = Spacing.Sm, vertical = 0.dp),
                ) {
                    if (clearing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(Spacing.Xs))
                    }
                    Text(
                        text = if (clearing) "清除中" else "一键清除",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (clearEnabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                    )
                }
                IconButton(
                    onClick = {
                        tip = null
                        AppGraph.running.refresh()
                        // 手动刷新时把资源条也顺带更新一次（仍然是按需，不是轮询）
                        loadStats()
                    },
                    enabled = adbState == AdbState.Connected && !refreshing && !clearing,
                ) {
                    if (refreshing) {
                        // 转圈时占同样的位置，标题行不会因为换图标而左右跳
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(Spacing.Md))

            // 分段 Tab：与设置页「主题 / 震动」同一套观感（44dp、10dp 圆角、选中主色填充）
            TabRow(
                options = AppTab.entries,
                selected = tab,
                onSelect = { tab = it },
            )

            // 电视资源占用：一行只读小字，拿不到的指标直接不出现（整条没数据就整行不占位）
            val res = stats
            if (adbState == AdbState.Connected && res != null && !res.isEmpty) {
                Spacer(Modifier.height(Spacing.Xs))
                Text(
                    text = res.summary(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(Spacing.Sm))
            // 有忽略过才出现这一行入口，平时不占地方
            if (ignored.isNotEmpty()) {
                TextButton(
                    onClick = { managingIgnored = true },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        text = "已忽略 ${ignored.size} 个应用 · 管理",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // 一行轻提示：优先报操作结果，其次报抓取失败（失败时右侧给重试）。
            // 这一行恒定占一个行高（空着也占），「正在确认收藏项状态…」出现/消失不会让弹层变高变矮
            val notice = tip ?: fetchError
            val palette = statusPalette()
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(noticeRowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (notice != null || checkingInstalled) {
                    Text(
                        text = notice ?: "正在确认收藏项状态…",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        // 抓取失败只是「先看旧的」，用中性灰，不用红——列表还好好的
                        color = when {
                            notice == null -> palette.gray
                            tip == null -> palette.gray
                            tipOk -> palette.green
                            else -> palette.red
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (fetchError != null && tip == null) {
                        TextButton(
                            onClick = { AppGraph.running.refresh() },
                            contentPadding = PaddingValues(horizontal = Spacing.Sm, vertical = 0.dp),
                        ) {
                            Text("重试", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.Md))

            // 固定视口：正好整 3 行的高度，两个 Tab 共用，空态也画在里面，
            // 切换 / 清空列表时弹层高度都不动；不画滚动条，超出部分滑动查看。
            // clipToBounds：横滑时两页都在视口里被裁住，不会把卡片画到圆角外面去
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(listViewport)
                    .clipToBounds(),
            ) {
                if (adbState != AdbState.Connected) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        HintText("未连接电视")
                    }
                } else {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            // 往右翻（运行中 → 收藏）新页从右侧进、旧页往左退；往左翻反过来
                            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (
                                slideInHorizontally(tween(TabSwitchMillis)) { w -> dir * w } +
                                    fadeIn(tween(TabSwitchMillis))
                                ) togetherWith (
                                slideOutHorizontally(tween(TabSwitchMillis)) { w -> -dir * w } +
                                    fadeOut(tween(TabSwitchMillis))
                                )
                        },
                        label = "appTab",
                        modifier = Modifier.fillMaxSize(),
                    ) { current ->
                        when (current) {
                            AppTab.RUNNING -> {
                                when {
                                    // 缓存为空且正在读：只有在「第一次打开且没预加载到」时才会看到这句
                                    snapshot == null && refreshing -> CenterHint("正在读取电视上的应用…")
                                    snapshot == null -> CenterHint("电视上没有正在运行的第三方应用")
                                    visibleRunning.isEmpty() -> CenterHint("当前没有可显示的应用")
                                    else -> LazyColumn(
                                        // 列表自己滚；高度由外层固定视口给，不再随条目数变
                                        state = runningListState,
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
                                    ) {
                                        items(visibleRunning, key = { it.packageName }) { app ->
                                            RunningAppRow(
                                                app = app,
                                                // 内置对照表只补名字：查不到就是 null，行里继续显示包名
                                                title = labelOf(app.packageName),
                                                note = notes[app.packageName],
                                                busy = busyPackage == app.packageName,
                                                onLongPress = { acting = app.packageName },
                                                onStop = {
                                                    scope.launch {
                                                        busyPackage = app.packageName
                                                        val ok = AppGraph.running.stop(app.packageName)
                                                        busyPackage = null
                                                        tipOk = ok
                                                        val shown = labelOf(app.packageName)
                                                        tip = if (ok) "已关闭 $shown" else "关闭失败：$shown"
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            AppTab.FAVORITES -> {
                                if (visibleFavorites.isEmpty()) {
                                    CenterHint("还没有收藏 · 长按运行中的应用即可加入")
                                } else {
                                    LazyColumn(
                                        state = favoritesListState,
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
                                    ) {
                                        // 按显示名排序，改完备注顺序也跟着对
                                        val list = visibleFavorites.sortedBy { labelOf(it) }
                                        // 快照一次，避免在 when 里对委托属性做智能转换
                                        val knownInstalled = installed
                                        items(list, key = { it }) { pkg ->
                                            FavoriteAppRow(
                                                title = labelOf(pkg),
                                                packageName = pkg,
                                                note = notes[pkg],
                                                state = when {
                                                    pkg in runningSet -> FavoriteState.RUNNING
                                                    knownInstalled != null && pkg !in knownInstalled -> FavoriteState.UNAVAILABLE
                                                    else -> FavoriteState.STOPPED
                                                },
                                                busy = launching == pkg,
                                                onLongPress = { acting = pkg },
                                                onLaunch = {
                                                    // 连点合并：一路启动没走完就不再发第二条命令
                                                    if (launching == null) {
                                                        scope.launch {
                                                            launching = pkg
                                                            val ok = AppGraph.adb.withConnection {
                                                                RunningApps.launch(it, pkg)
                                                            } == true
                                                            launching = null
                                                            if (ok) {
                                                                tipOk = true
                                                                tip = "已启动 ${labelOf(pkg)}"
                                                                // 启动成功就切到「运行中」：它已经是前台，
                                                                // 刷新回来后按既有规则排到最顶，回顶交给快照监听
                                                                tab = AppTab.RUNNING
                                                                AppGraph.running.refresh()
                                                                // 电视切前台要几百毫秒才反映到 dumpsys：
                                                                // 再补抓一次，别让列表停在「还没起来」的旧结果上
                                                                delay(700)
                                                                AppGraph.running.refresh()
                                                            } else {
                                                                tipOk = false
                                                                tip = "启动失败：${labelOf(pkg)}"
                                                            }
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 长按整行 → 操作菜单（备注 / 收藏切换 / 忽略）
    acting?.let { pkg ->
        val isFav = pkg in favorites
        AppActionMenu(
            title = labelOf(pkg),
            subtitle = pkg,
            actions = buildList {
                add(SheetAction(if (!notes[pkg].isNullOrBlank()) "编辑备注" else "添加备注") {
                    acting = null
                    editing = pkg
                })
                add(SheetAction(if (isFav) "取消收藏" else "收藏") {
                    val now = AppGraph.prefs.toggleFavoriteApp(pkg)
                    favorites = AppGraph.prefs.getFavoriteApps()
                    acting = null
                    tipOk = true
                    tip = if (now) "已收藏 ${labelOf(pkg)}" else "已取消收藏 ${labelOf(pkg)}"
                })
                add(SheetAction("忽略应用") {
                    AppGraph.prefs.ignoreApp(pkg)
                    ignored = AppGraph.prefs.getIgnoredApps()
                    acting = null
                    tipOk = true
                    tip = "已忽略 ${labelOf(pkg)}"
                })
            },
            onDismiss = { acting = null },
        )
    }

    // 长按 → 备注输入框（复用项目既有的 AlertDialog + OutlinedTextField 写法）
    val editingPackage = editing
    if (editingPackage != null) {
        val current = notes[editingPackage].orEmpty()
        AppNoteDialog(
            packageName = editingPackage,
            initial = current,
            onDismiss = { editing = null },
            onSave = { text ->
                AppGraph.prefs.setAppNote(editingPackage, text)
                notes = AppGraph.prefs.getAppNotes()
                tipOk = true
                tip = if (text.isBlank()) "已清空备注 $editingPackage" else "备注已保存 $editingPackage"
                editing = null
            },
        )
    }

    // 已忽略管理：只在这里取消忽略，不动电视上的任何东西
    if (managingIgnored) {
        IgnoredAppsDialog(
            ignored = ignored,
            labelOf = { pkg -> labelOf(pkg) },
            onRestore = { pkg ->
                AppGraph.prefs.unignoreApp(pkg)
                ignored = AppGraph.prefs.getIgnoredApps()
                tipOk = true
                tip = "已恢复 ${labelOf(pkg)}"
            },
            onDismiss = { managingIgnored = false },
        )
    }
}

/** 操作菜单里的一条：文案 + 点完干什么（关菜单由调用方在 onClick 里顺手做） */
private data class SheetAction(val label: String, val onClick: () -> Unit)

/** 收藏项的三态：在跑 / 装着没跑 / 已经卸载 */
private enum class FavoriteState { RUNNING, STOPPED, UNAVAILABLE }

/**
 * 两段分段选择：和设置页 SegmentedRow 同一套尺寸与配色
 * （44dp 高、10dp 圆角、选中主色填充反白、未选中 surfaceVariant + 细描边）。
 * 这里只有两项，所以单独写一份，省得把设置页那个私有组件抽出来动别处代码。
 */
@Composable
private fun TabRow(
    options: List<AppTab>,
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, value ->
            if (index > 0) Spacer(Modifier.width(Spacing.Sm))
            val isSelected = value == selected
            val shape = RoundedCornerShape(10.dp)
            // 选中态用颜色过渡，不瞬切：底色 / 文字色 / 描边一起走同一时长
            val bg by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                animationSpec = tween(TabSwitchMillis),
                label = "tabBg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(TabSwitchMillis),
                label = "tabFg",
            )
            val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
            val strokeColor by animateColorAsState(
                targetValue = if (isSelected) Color.Transparent else onSurfaceVariant.copy(alpha = 0.22f),
                animationSpec = tween(TabSwitchMillis),
                label = "tabStroke",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(shape)
                    .background(color = bg, shape = shape)
                    .border(width = 1.dp, color = strokeColor, shape = shape)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = value.label,
                    style = MaterialTheme.typography.bodyMedium,
                    // 字重恒中等：选中与否只靠底色/文字色区分。
                    // 之前选中切成 SemiBold 会在点下的那一瞬改文字宽度，看着像框在抖一下
                    fontWeight = FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 长按后的操作菜单：**原生 M3 `AlertDialog`**，不手搓浮层、不手搓卡片。
 *
 * 之前两次翻车的根因不在 AlertDialog 本身，而在主题缺角色：`ColorScheme` 里没定义
 * `surfaceContainer*`，M3 的 AlertDialog 取容器色 `surfaceContainerHigh` 时只能回落到基线调色板
 * （近白、带紫），压在莫兰迪底上就很突兀。现在 `ui/theme/Theme.kt` 已把
 * `surfaceContainerHigh` 等一串角色映射到既有面板色 `LightSurfacePanel #FDFCFA` / `DarkSurfacePanel #2E333C`，
 * 于是原生弹窗自己就是莫兰迪暖白/墨玉，不需要任何自定义底色。
 *
 * 布局也交回框架：
 * - 水平居中、最大宽度、圆角 28dp、遮罩（M3 默认 scrim）、点外部关闭、返回键关闭 全部是 AlertDialog 自带行为；
 * - 标题塞进 `text` 槽（M3 的 title→text 之间固定 32dp 间距，放 title 槽反而制造大留白），
 *   于是「显示名 + 包名」紧贴第一根分隔线；
 * - 动作行 48dp 起、左右不额外加内边距（沿用 AlertDialog 的 24dp 内容内边距，与标题左边缘严格对齐，
 *   不再有左侧空一块）；
 * - 行间用 `HorizontalDivider` + `onSurfaceVariant` 低透明度，比留白更清楚地划分；
 * - 没有「取消」按钮：`confirmButton = {}` 留空，靠点空白/返回键关闭。
 *
 * 没有说明文案、没有脚注。
 */
@Composable
private fun AppActionMenu(
    title: String,
    subtitle: String,
    actions: List<SheetAction>,
    onDismiss: () -> Unit,
) {
    // 行间与标题下的分隔线：同一个 onSurfaceVariant，只差透明度
    val dividerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 标题区：显示名（大字）+ 原始包名（小字），两行零间距
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (title != subtitle) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(Spacing.Md))
                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // 动作项：等距 48dp 行高 + 行间分隔线，点完由调用方在 onClick 里关菜单
                actions.forEachIndexed { index, action ->
                    if (index > 0) {
                        HorizontalDivider(thickness = 1.dp, color = dividerColor)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = action.onClick)
                            .padding(vertical = Spacing.Md),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        // 不设取消按钮：点弹窗外或按返回键关闭（AlertDialog 原生行为）
        confirmButton = {},
    )
}

/** 已忽略名单：逐条给「恢复」，恢复后立刻回到列表（前台状态照旧由电视侧判定） */
@Composable
private fun IgnoredAppsDialog(
    ignored: Set<String>,
    labelOf: (String) -> String,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("已忽略的应用") },
        text = {
            if (ignored.isEmpty()) {
                Text(
                    text = "没有忽略任何应用",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ignored.sortedBy { labelOf(it) }.forEach { pkg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = labelOf(pkg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = pkg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { onRestore(pkg) }) { Text("恢复") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

/** 备注输入框：保存＝写库，清空＝删掉这条备注，取消＝原样退出 */
@Composable
private fun AppNoteDialog(
    packageName: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(packageName) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("应用备注") },
        text = {
            Column {
                Text(
                    text = packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(20) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注名") },
                    placeholder = { Text("比如 电视直播") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { Text("保存") }
        },
        dismissButton = {
            Row {
                // 只有本来就有备注时才给「清空」，避免空备注时出现无意义按钮
                if (initial.isNotEmpty()) {
                    TextButton(onClick = { onSave("") }) { Text("清空") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Spacing.Sm),
    )
}

/** 固定视口里的空态/加载态：在列表区正中间，和列表共用同一块高度 */
@Composable
private fun CenterHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        HintText(text)
    }
}

/**
 * 运行中列表项：纯文字（不画应用图标）。大字 = 备注 > 对照表 > 包名，小字恒为原始包名。
 *
 * 长按整行弹操作菜单；右侧关闭钮自己吃掉点击**和长按**，
 * 否则在关闭钮上按住不放会穿透到整行的长按菜单。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RunningAppRow(
    app: RunningApp,
    title: String,
    note: String?,
    busy: Boolean,
    onLongPress: () -> Unit,
    onStop: () -> Unit,
) {
    val palette = statusPalette()
    val hasNote = !note.isNullOrBlank()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onLongPress),
        colors = CardDefaults.cardColors(
            // 前台项底色更实一点，与安装弹层的卡片同一档（surfaceVariant + 半透明）
            containerColor = MaterialTheme.colorScheme.surfaceVariant
                .copy(alpha = if (app.foreground) 0.75f else 0.5f),
        ),
        // 与安装弹层卡片同 14dp（安装页 3 处卡片、输入法卡都是这个值）
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        // 备注是用户起的名字，给字重提亮一档；纯包名保持常规
                        fontWeight = if (hasNote) FontWeight.Medium else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.foreground) {
                        Spacer(Modifier.width(Spacing.Sm))
                        ForegroundTag()
                    }
                }
                Spacer(Modifier.height(2.dp))
                // 小字恒为原始包名：有备注/有对照名时也不丢「到底是哪个包」
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(Spacing.Sm))
            // 常驻关闭按钮：圆形热区 36dp，波纹被圆形裁掉，直接停进程
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        enabled = !busy,
                        onClick = onStop,
                        onLongClick = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.red,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_key_power),
                        contentDescription = "关闭 ${app.packageName}",
                        tint = palette.red,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * 收藏列表项：左侧状态点 + 双行文字，右侧不放开闭钮（整行点击＝启动）。
 *
 * 点的颜色只用现有状态色：绿＝运行中、红＝装着没跑、灰＝已卸载（旁边补一句「未安装」，
 * 不假装它在跑）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteAppRow(
    title: String,
    packageName: String,
    note: String?,
    state: FavoriteState,
    busy: Boolean,
    onLongPress: () -> Unit,
    onLaunch: () -> Unit,
) {
    val palette = statusPalette()
    val hasNote = !note.isNullOrBlank()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(enabled = !busy, onClick = onLaunch, onLongClick = onLongPress),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 状态点：8dp 圆点，颜色全部来自 statusPalette()
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (state) {
                            FavoriteState.RUNNING -> palette.green
                            FavoriteState.STOPPED -> palette.red
                            FavoriteState.UNAVAILABLE -> palette.gray
                        },
                    ),
            )
            Spacer(Modifier.width(Spacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (hasNote) FontWeight.Medium else FontWeight.Normal,
                    color = if (state == FavoriteState.UNAVAILABLE) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (state == FavoriteState.UNAVAILABLE) {
                        Spacer(Modifier.width(Spacing.Sm))
                        Text(
                            text = "未安装",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.gray,
                        )
                    }
                }
            }
            if (busy) {
                Spacer(Modifier.width(Spacing.Sm))
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 「前台」标签：胶囊底 + 主题主色，不引入新色值 */
@Composable
private fun ForegroundTag() {
    Text(
        text = "前台",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.Pill))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}
