package com.tvinstaller.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.AppOps
import com.tvinstaller.adb.AppOpResult
import com.tvinstaller.adb.AppRepository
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
fun HomeScreen(onOpenInstall: () -> Unit) {
    val scope = rememberCoroutineScope()
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()

    var apps by rememberSaveable { mutableStateOf<List<AppInfo>?>(null) }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ThirdParty) }
    var loading by rememberSaveable { mutableStateOf(false) }
    var loadError by rememberSaveable { mutableStateOf<String?>(null) }
    var ipInput by rememberSaveable { mutableStateOf("") }

    // 应用详情弹层状态
    var selectedApp by remember { mutableStateOf<AppInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var opResult by remember { mutableStateOf<AppOpResult?>(null) }
    var pendingAction by remember { mutableStateOf<AppManageAction?>(null) }

    fun loadApps() {
        if (adbState != AdbState.Connected) return
        loading = true
        loadError = null
        scope.launch {
            val list = AppGraph.adb.withConnection { AppRepository.fetchAll(it) }
            loading = false
            if (list != null) {
                apps = list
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

    // 启动时若有默认 IP 则自动连接
    LaunchedEffect(Unit) {
        val defaultIp = AppGraph.prefs.getDefaultIp()
        if (defaultIp != null && adbState == AdbState.Disconnected) {
            ipInput = defaultIp.ip
            AppGraph.adb.connect(defaultIp.ip, defaultIp.port)
        }
    }

    // 连接成功后自动加载
    LaunchedEffect(adbState) {
        if (adbState == AdbState.Connected && apps == null) {
            ipInput = adbIp ?: ""
            loadApps()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "电视安装助手",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { loadApps() }, enabled = adbState == AdbState.Connected) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                ConnectionStatusBar(state = adbState, ip = adbIp)
                Spacer(Modifier.height(10.dp))
                // 临时连接入口（设置页完成后移除）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = { ipInput = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("电视 IP") },
                        singleLine = true,
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = adbState != AdbState.Connecting,
                        onClick = { scope.launch { AppGraph.adb.connect(ipInput.trim()) } },
                    ) { Text("连接") }
                }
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

        // 左下：安装 FAB（右下遥控 FAB 阶段 5 接入）
        FloatingActionButton(
            onClick = onOpenInstall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "安装 APK")
        }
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
        if (app.isSystemApp) {
            Text(
                text = "系统",
                style = MaterialTheme.typography.labelSmall,
                color = if (dark) Color(0xFFB7B1A6) else Color(0xFF8A8078),
            )
        }
    }
}
