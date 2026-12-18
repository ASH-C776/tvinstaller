package com.tvinstaller.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.AppGraph
import com.tvinstaller.data.IpEntry
import com.tvinstaller.data.Prefs
import com.tvinstaller.ui.components.AppSheet
import com.tvinstaller.ui.remote.Haptics
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.statusPalette
import com.tvinstaller.update.ManualCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 设置页：
 * - 上半部分只剩「电视列表」——每行只有备注名与 IP:端口；右上角 ＋ 添加，长按某行弹出「编辑 / 删除」；
 * - 不再有默认单选圈、连接按钮、行内删除图标，切设备统一在主页顶部那条做；
 * - 下半部分是主题三档分段按钮 + 关于/检查更新。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    hapticLevel: Int,
    onHapticChange: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = statusPalette()
    val tagBg = palette.green
    val tagInk = palette.ink

    var ips by remember { mutableStateOf(AppGraph.prefs.getIps()) }
    // 长按选中的那条：非空时浮出「编辑 / 删除」菜单
    var menuFor by remember { mutableStateOf<IpEntry?>(null) }
    // 菜单纵向位置（px，窗口坐标 → 相对根 Box）：按被长按那一行的顶边来，不再写死 300dp
    var menuTopPx by remember { mutableFloatStateOf(0f) }
    // 表单：null = 关闭；editing 为 null 表示新增，否则是编辑哪一条
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<IpEntry?>(null) }
    // 震动档位拖动条的实时位置（0~4 连续）：拖动时只动这里，抬手才落档
    var hapticDrag by remember { mutableFloatStateOf(hapticLevel.toFloat()) }
    LaunchedEffect(hapticLevel) { hapticDrag = hapticLevel.toFloat() }

    fun refresh() {
        ips = AppGraph.prefs.getIps()
    }

    // 根 Box 在窗口里的位置和高度：长按菜单按行定位要用它做基准
    var rootTopWin by remember { mutableFloatStateOf(0f) }
    var rootHeightPx by remember { mutableFloatStateOf(0f) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { c ->
                    rootTopWin = c.positionInWindow().y
                    rootHeightPx = c.size.height.toFloat()
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                    Text(
                        text = "设置",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Spacer(Modifier.height(20.dp))

                /* ---------- 电视列表：标题 + 右上角 ＋ ---------- */
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "电视列表",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .clickable {
                                editing = null
                                showForm = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "添加电视",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                if (ips.isEmpty()) {
                    Text(
                        text = "还没有电视，点右上角 ＋ 添加",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    ips.forEach { entry ->
                        DeviceRow(
                            entry = entry,
                            inUse = entry.isDefault,
                            tagColor = tagBg,
                            tagInk = tagInk,
                            onLongPress = { topPx ->
                                menuTopPx = topPx
                                menuFor = entry
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Text(
                    text = "长按一行可以编辑或删除",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(24.dp))
                Text(
                    text = "主题",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(8.dp))
                // 三档横向分段按钮：选中态 = 主色填充 + 反白文字
                SegmentedRow(
                    options = ThemeMode.entries.map { mode ->
                        mode to when (mode) {
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                            ThemeMode.SYSTEM -> "跟随系统"
                        }
                    },
                    selected = themeMode,
                    onSelect = onThemeChange,
                )

                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "震动反馈",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${hapticDrag.toInt() + 1} / 5",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                // 五档拖动条：拖动过程只预览位置，抬手才落档并震一下，用来当场比对手感
                Slider(
                    value = hapticDrag,
                    onValueChange = { hapticDrag = it },
                    onValueChangeFinished = {
                        val lv = hapticDrag.roundToInt()
                        hapticDrag = lv.toFloat()
                        onHapticChange(lv)
                        Haptics.level = lv
                        Haptics.tick()
                    },
                    valueRange = 0f..4f,
                    steps = 3,
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "最轻",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "最强",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "遥控按键与手势的震动强弱，只影响触感，不影响功能",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(22.dp))
                Text(
                    text = "关于",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(8.dp))
                UpdateCheckRow()
                Spacer(Modifier.height(10.dp))
                AuthorRepoRow()
                Spacer(Modifier.height(16.dp))
            }

            /* ---------- 长按菜单：屏幕中上偏右 ---------- */
            val target = menuFor
            if (target != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { menuFor = null },
                        ),
                )
                // 菜单贴着被长按的那一行（右对齐、纵向与行顶对齐），底部留 120dp 余量防出屏
                val density = LocalDensity.current
                val menuTopDp = with(density) {
                    val maxTop = (rootHeightPx - 120.dp.toPx()).coerceAtLeast(0f)
                    ((menuTopPx - rootTopWin).coerceIn(0f, maxTop)).toDp()
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = menuTopDp, end = 18.dp)
                        .width(170.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                        .padding(bottom = 4.dp),
                ) {
                    MenuItem("编辑") {
                        menuFor = null
                        editing = target
                        showForm = true
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)),
                    )
                    MenuItem("删除", danger = true) {
                        menuFor = null
                        AppGraph.prefs.removeIp(target.ip, target.port)
                        refresh()
                    }
                }
            }

            /* ---------- 添加 / 编辑表单：同一个表单 ---------- */
            if (showForm) {
                DeviceForm(
                    entry = editing,
                    onDismiss = { showForm = false },
                    onSave = { name, ip, port, error ->
                        val old = editing
                        val ok = if (old == null) {
                            AppGraph.prefs.addIp(ip, port, name)
                        } else {
                            AppGraph.prefs.updateIp(old.ip, old.port, ip, port, name)
                        }
                        if (ok) {
                            // 改的是当前这台电视：地址变了就重连过去，状态条上的名字也跟着刷新
                            if (old != null && old.isDefault && (old.ip != ip.trim() || old.port != port)) {
                                AppGraph.prefs.setDefaultIp(ip.trim(), port)
                                scope.launch { AppGraph.adb.connect(ip.trim(), port) }
                            }
                            refresh()
                            showForm = false
                        } else {
                            error("这个 IP 和端口已经有一台了")
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 15.sp,
        color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
    )
}

/**
 * 列表里的一行：只有备注名 + IP:端口（当前那台多一枚「使用中」小标签）。
 * 单击不做任何事，长按弹「编辑 / 删除」。
 */
@OptIn(ExperimentalFoundationApi::class)
/**
 * 通用三档分段选择：主题、震动力度都用它，保证两处视觉完全一致。
 * options 是 (值, 文案) 列表；选中项主色填充 + 反白文字，未选中描边灰底。
 */
@Composable
private fun <T> SegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            val isSelected = value == selected
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = shape,
                    )
                    .then(
                        if (isSelected) {
                            Modifier
                        } else {
                            Modifier.border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                                shape = shape,
                            )
                        },
                    )
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DeviceRow(
    entry: IpEntry,
    inUse: Boolean,
    tagColor: Color,
    tagInk: Color,
    onLongPress: (topPx: Float) -> Unit,
) {
    var rowTopWin by remember { mutableFloatStateOf(0f) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
            )
            .onGloballyPositioned { c ->
                // 记下这一行的顶边（窗口坐标），长按菜单就落在这一行的高度上
                rowTopWin = c.positionInWindow().y
            }
            .combinedClickable(onClick = {}, onLongClick = { onLongPress(rowTopWin) })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${entry.ip} : ${entry.port}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (inUse) {
            Box(
                modifier = Modifier
                    .background(tagColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "使用中",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    // 原来直接用浅绿 tagColor 当字色，在浅底上只有 2.3:1，压成深字
                    color = tagInk,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 添加 / 编辑电视的表单（同一个界面）：
 * entry 为 null = 新增（IP、端口给默认值）；非空 = 编辑（备注名、IP、端口全部预填）。
 */
@Composable
private fun DeviceForm(
    entry: IpEntry?,
    onDismiss: () -> Unit,
    onSave: (name: String, ip: String, port: Int, onError: (String) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(entry?.name ?: "") }
    var ip by remember { mutableStateOf(entry?.ip ?: "") }
    var port by remember { mutableStateOf((entry?.port ?: 5555).toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AppSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = if (entry == null) "添加电视" else "编辑电视",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(12)
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注名") },
                placeholder = { Text("比如 客厅电视") },
                singleLine = true,
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ip,
                    onValueChange = {
                        ip = it
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("IP 地址") },
                    placeholder = { Text("192.168.1.100") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = {
                        port = it.filter { c -> c.isDigit() }.take(5)
                        error = null
                    },
                    modifier = Modifier.width(100.dp),
                    label = { Text("端口") },
                    singleLine = true,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = error ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                        .clickable {
                            val p = port.toIntOrNull() ?: 0
                            when {
                                !Prefs.isValidIp(ip) -> error = "IP 地址格式不正确"
                                p !in 1..65535 -> error = "端口应在 1-65535 之间"
                                else -> onSave(name, ip, p) { msg -> error = msg }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** 关于区块：检查更新入口 + 当前版本 + 手动检查结果提示。 */
@Composable
private fun UpdateCheckRow() {
    val manual by AppGraph.update.manual.collectAsState()
    val checking = manual is ManualCheck.Checking
    val currentVersion = AppGraph.update.currentVersionName()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !checking) { AppGraph.update.checkManually() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "检查更新",
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "当前版本 v$currentVersion",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (checking) {
                Text(
                    text = "检查中…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "检查更新",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        val check = manual
        when (check) {
            is ManualCheck.UpToDate -> UpdateHint("已是最新版本 v$currentVersion", isError = false)
            is ManualCheck.Error -> UpdateHint(check.message, isError = true)
            is ManualCheck.Found -> UpdateHint("发现新版本，已弹出更新窗口", isError = false)
            else -> Unit
        }

        // 一次性结果展示 2.5s 后清除，避免旋转/重组后残留；检查中不清除
        LaunchedEffect(manual) {
            if (manual != null && manual !is ManualCheck.Checking) {
                delay(2500)
                AppGraph.update.clearManual()
            }
        }
    }
}

@Composable
private fun UpdateHint(text: String, isError: Boolean) {
    Spacer(Modifier.height(6.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontSize = 12.sp,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 关于区块：作者与仓库地址卡片（与检查更新卡片同款背景框）。 */
@Composable
private fun AuthorRepoRow() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = "作者：基耶杰",
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "仓库地址：https://gitee.com/kijeye/tvinstaller",
            style = MaterialTheme.typography.bodySmall,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
