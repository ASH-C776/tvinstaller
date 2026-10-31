package com.tvinstaller.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.R
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.AppOps
import com.tvinstaller.adb.AppOpResult
import com.tvinstaller.adb.AppRepository
import com.tvinstaller.adb.RemoteOps
import com.tvinstaller.data.AppInfo
import com.tvinstaller.ui.appdetail.AppDetailSheet
import com.tvinstaller.ui.components.AppIcon
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

private enum class AppFilter(val label: String) {
    All("全部"), ThirdParty("第三方"), System("系统"),
}

private enum class AppManageAction { Open, Uninstall, Disable, ClearCache }

@Composable
fun HomeScreen(
    onOpenInstall: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()

    // 注意：apps 不能用 rememberSaveable——AppInfo 非 Parcelable，onStop 保存状态会崩溃
    // 列表缓存：启动直接显示上次拉取的列表（同一台电视）；切换电视后自动失效并重拉；点刷新手动重拉
    var apps by remember { mutableStateOf(AppGraph.prefs.getCachedApps()) }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ThirdParty) }
    var loading by rememberSaveable { mutableStateOf(false) }
    var loadError by rememberSaveable { mutableStateOf<String?>(null) }

    // 应用详情弹层状态
    var selectedApp by remember { mutableStateOf<AppInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var opResult by remember { mutableStateOf<AppOpResult?>(null) }
    var pendingAction by remember { mutableStateOf<AppManageAction?>(null) }

    // 文字发送弹窗状态
    var textDialog by remember { mutableStateOf(false) }
    var textInput by rememberSaveable { mutableStateOf("") }
    var textSending by remember { mutableStateOf(false) }
    var textMsg by remember { mutableStateOf<String?>(null) }

    fun sendTextToTv() {
        val t = textInput.trim()
        if (t.isEmpty() || adbState != AdbState.Connected || textSending) return
        // Android input text 仅支持 ASCII：中文等非 ASCII 会触发系统层 NPE（实测 exit=255）
        if (!t.all { it.code in 0x20..0x7E }) {
            textMsg = "电视端输入只支持英文/数字/符号，暂不支持中文"
            return
        }
        textSending = true
        textMsg = null
        scope.launch {
            val ok = AppGraph.adb.withConnection { RemoteOps.inputText(it, t) } == true
            textSending = false
            if (ok) {
                textInput = ""
                textDialog = false
                textMsg = null
            } else {
                textMsg = "发送失败，请检查连接"
            }
        }
    }

    fun loadApps() {
        if (adbState != AdbState.Connected) return
        loading = true
        loadError = null
        scope.launch {
            val list = AppGraph.adb.withConnection { AppRepository.fetchAll(it) }
            loading = false
            if (list != null) {
                apps = list
                AppGraph.prefs.saveCachedApps(list)
                AppGraph.prefs.saveCachedAppsIp(adbIp)
            } else {
                loadError = "应用列表加载失败，请检查连接"
            }
        }
    }

    fun runAction(action: AppManageAction) {
        val app = selectedApp ?: return
        if (adbState != AdbState.Connected || busy) return
        busy = true
        opResult = null
        scope.launch {
            val result = AppGraph.adb.withConnection { d ->
                when (action) {
                    AppManageAction.Open -> AppOps.open(d, app.packageName)
                    AppManageAction.Uninstall -> AppOps.uninstall(d, app.packageName)
                    AppManageAction.Disable -> AppOps.disable(d, app.packageName)
                    AppManageAction.ClearCache -> AppOps.clearCache(d, app.packageName)
                }
            }
            busy = false
            val r = result ?: AppOpResult.Failure("未连接或连接已断开")
            opResult = r
            when {
                r is AppOpResult.Success && action == AppManageAction.Uninstall -> {
                    // 卸载成功：关闭弹层并刷新列表
                    selectedApp = null
                    loadApps()
                }
                r is AppOpResult.Success && action == AppManageAction.Open -> {
                    selectedApp = null
                }
            }
        }
    }

    // 首次启动：无缓存且连接成功时自动拉取；已有缓存则不打扰（点刷新才重拉）
    LaunchedEffect(adbState) {
        if (adbState == AdbState.Connected && apps == null) {
            loadApps()
        }
    }

    // 切换电视（当前 IP 与缓存来源 IP 不符）时清空列表，触发重新拉取
    LaunchedEffect(adbIp) {
        val cachedIp = AppGraph.prefs.getCachedAppsIp()
        if (adbIp != null && cachedIp != null && cachedIp != adbIp) {
            apps = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { loadApps() }, enabled = adbState == AdbState.Connected) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "设置", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                ConnectionStatusBar(state = adbState, ip = adbIp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                        )
                    }
                    if (loading) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "加载中…",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
                if (loadError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = loadError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(6.dp))
                when {
                    apps == null && adbState != AdbState.Connected -> {
                        Spacer(Modifier.height(60.dp))
                        Text(
                            text = "连接电视后自动加载应用列表",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    apps == null -> {
                        Spacer(Modifier.height(60.dp))
                        Text(
                            text = if (loading) "正在加载应用列表…" else "暂无数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    else -> {
                        val visible = when (filter) {
                            AppFilter.All -> apps.orEmpty()
                            AppFilter.ThirdParty -> apps.orEmpty().filter { !it.isSystemApp }
                            AppFilter.System -> apps.orEmpty().filter { it.isSystemApp }
                        }
                        if (visible.isEmpty()) {
                            Spacer(Modifier.height(60.dp))
                            Text(
                                text = "没有符合条件的应用",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(visible, key = { it.packageName }) { app ->
                                    AppRow(
                                        app = app,
                                        onClick = {
                                            selectedApp = app
                                            opResult = null
                                            pendingAction = null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 底部操作区：三个悬浮图标靠左从左到右排列（安装 / 遥控 / 发送文字）
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FloatingActionButton(onClick = onOpenInstall) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "安装 APK",
                    modifier = Modifier.size(30.dp),
                )
            }
            FloatingActionButton(onClick = onOpenRemote) {
                RemoteControlIcon(modifier = Modifier.size(30.dp))
            }
            FloatingActionButton(onClick = {
                textMsg = null
                textDialog = true
            }) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "发送文字到电视",
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }

    // 发送文字到电视弹窗
    if (textDialog) {
        AlertDialog(
            onDismissRequest = { if (!textSending) textDialog = false },
            title = { Text("发送文字到电视") },
            text = {
                Column {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        singleLine = true,
                        placeholder = { Text("仅支持英文/数字/符号") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendTextToTv() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (adbState != AdbState.Connected) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "未连接电视，无法发送",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    // 酷开搜索框等电视输入界面键盘仅有字母数字键位，特殊字符（. : / 等）可能显示异常
                    if (textInput.any { !(it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9') }) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "提示：电视部分输入框仅支持字母数字，特殊字符可能显示异常",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    textMsg?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { sendTextToTv() },
                    enabled = !textSending &&
                        adbState == AdbState.Connected &&
                        textInput.isNotBlank(),
                ) { Text(if (textSending) "发送中…" else "发送") }
            },
            dismissButton = {
                TextButton(onClick = { textDialog = false }) { Text("取消") }
            },
        )
    }

    // 应用详情底部弹层
    selectedApp?.let { app ->
        AppDetailSheet(
            app = app,
            busy = busy,
            result = opResult,
            onOpen = { runAction(AppManageAction.Open) },
            onUninstall = { pendingAction = AppManageAction.Uninstall },
            onDisable = { pendingAction = AppManageAction.Disable },
            onClearCache = { pendingAction = AppManageAction.ClearCache },
            onDismiss = { if (!busy) selectedApp = null },
        )
    }

    // 危险操作确认对话框
    pendingAction?.let { action ->
        val app = selectedApp
        if (app != null) {
            AlertDialog(
                onDismissRequest = { pendingAction = null },
                title = {
                    Text(
                        text = when (action) {
                            AppManageAction.Uninstall -> "卸载应用"
                            AppManageAction.Disable -> "禁用应用"
                            else -> "清空缓存"
                        },
                    )
                },
                text = {
                    Text(
                        text = when (action) {
                            AppManageAction.Uninstall ->
                                "卸载「${app.displayName}」？应用及其数据将从电视上删除。"
                            AppManageAction.Disable ->
                                "禁用「${app.displayName}」？应用将从列表隐藏，可在电视系统设置中重新启用。"
                            else ->
                                "清除「${app.displayName}」的缓存与临时数据？"
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingAction = null
                            runAction(action)
                        },
                    ) {
                        Text(
                            text = "确认",
                            color = if (action == AppManageAction.Uninstall) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingAction = null }) { Text("取消") }
                },
            )
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onClick: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app = app)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = buildString {
                    append(app.packageName)
                    app.versionName?.let { append("  v$it") }
                },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 简约遥控器图标（线条风格，与底部其他 Material 图标观感统一）：描边机身 + 电源灯 + 方向环 */
@Composable
private fun RemoteControlIcon(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.055f
        // 机身：描边圆角矩形
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.24f, h * 0.15f),
            size = Size(w * 0.52f, h * 0.7f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = strokeW),
        )
        // 顶部电源指示灯（小圆点）
        drawCircle(
            color = color,
            radius = w * 0.028f,
            center = Offset(w * 0.5f, h * 0.26f),
        )
        // 中部方向环：描边圆
        drawCircle(
            color = color,
            radius = w * 0.11f,
            center = Offset(w * 0.5f, h * 0.53f),
            style = Stroke(width = strokeW),
        )
        // 中心确认点
        drawCircle(
            color = color,
            radius = w * 0.035f,
            center = Offset(w * 0.5f, h * 0.53f),
        )
    }
}
