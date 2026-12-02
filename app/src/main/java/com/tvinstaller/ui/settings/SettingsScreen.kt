package com.tvinstaller.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.data.IpEntry
import com.tvinstaller.data.Prefs
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.DarkStatusGreen
import com.tvinstaller.ui.theme.LightStatusGreen
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.update.ManualCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 设置页：IP 列表管理（默认/连接/删除）+ 手动录入（IPv4 校验）+ 主题三档分段按钮 + 关于/检查更新。
 * 内容超高时整页可滚动（IP 条数较多或小屏设备）。
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val retryCount by AppGraph.adb.retryCount.collectAsState()

    var ips by remember { mutableStateOf(AppGraph.prefs.getIps()) }
    var ipInput by rememberSaveable { mutableStateOf("") }
    var portInput by rememberSaveable { mutableStateOf("5555") }
    var addError by rememberSaveable { mutableStateOf<String?>(null) }

    fun refresh() {
        ips = AppGraph.prefs.getIps()
        addError = null
    }

    fun connect(entry: IpEntry) {
        scope.launch { AppGraph.adb.connect(entry.ip, entry.port) }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
            ConnectionStatusBar(
                state = adbState,
                ip = adbIp,
                retryCount = retryCount,
                onRetry = { AppGraph.adb.retryNow() },
            )
            Spacer(Modifier.height(18.dp))

            Text(
                text = "电视连接",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            if (ips.isEmpty()) {
                Text(
                    text = "还没有电视 IP，请在下方添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // 默认 IP 固定排最上方，其余保持添加顺序（稳定排序）
                ips.sortedByDescending { it.isDefault }.forEach { entry ->
                    IpRow(
                        entry = entry,
                        adbState = adbState,
                        adbIp = adbIp,
                        onConnect = { connect(entry) },
                        onSetDefault = {
                            AppGraph.prefs.setDefaultIp(entry.ip, entry.port)
                            // 切换默认即切换连接目标：立即连接新电视，主页据此清空旧列表缓存并重新加载
                            scope.launch { AppGraph.adb.connect(entry.ip, entry.port) }
                            refresh()
                        },
                        onDelete = {
                            AppGraph.prefs.removeIp(entry.ip, entry.port)
                            refresh()
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ipInput,
                    onValueChange = {
                        ipInput = it
                        addError = null
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("IP 地址") },
                    placeholder = { Text("192.168.1.100") },
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it.filter { c -> c.isDigit() }.take(5) },
                    modifier = Modifier.width(104.dp),
                    label = { Text("端口") },
                    singleLine = true,
                )
            }
            if (addError != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = addError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val port = portInput.toIntOrNull() ?: 5555
                    when {
                        !Prefs.isValidIp(ipInput) -> addError = "IP 地址格式不正确（IPv4）"
                        port !in 1..65535 -> addError = "端口范围应为 1-65535"
                        !AppGraph.prefs.addIp(ipInput, port) -> addError = "该 IP 已存在"
                        else -> {
                            refresh()
                            ipInput = ""
                            portInput = "5555"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("添加 IP") }

            Spacer(Modifier.height(22.dp))
            Text(
                text = "主题",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            // 三档横向分段按钮：选中态 = 主色填充 + 反白文字
            Row(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) Spacer(Modifier.width(8.dp))
                    val selected = themeMode == mode
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = shape,
                            )
                            .then(
                                if (selected) {
                                    Modifier
                                } else {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                                        shape = shape,
                                    )
                                },
                            )
                            .clickable { onThemeChange(mode) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when (mode) {
                                ThemeMode.LIGHT -> "浅色"
                                ThemeMode.DARK -> "深色"
                                ThemeMode.SYSTEM -> "跟随系统"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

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
                    fontSize = 11.sp,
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
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 单条 IP 行：
 * 左 = 默认单选圈（点击设为默认）；中 = IP 主行 + 「端口·默认」副行；右 = 连接状态胶囊 + 删除。
 * IP 单独占主行并强制单行，避免 IP+端口拼接后换行溢出。
 */
@Composable
private fun IpRow(
    entry: IpEntry,
    adbState: AdbState,
    adbIp: String?,
    onConnect: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 默认圈：点击设为默认；默认项圈内出现实心点
        Box(
            modifier = Modifier
                .size(26.dp)
                .border(
                    width = 1.5.dp,
                    color = if (entry.isDefault) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    shape = CircleShape,
                )
                .clickable(onClick = onSetDefault),
            contentAlignment = Alignment.Center,
        ) {
            if (entry.isDefault) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // 信息列：IP 主行（强制单行） + 端口/默认 副行
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.ip,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = buildString {
                    append("端口 ")
                    append(entry.port)
                    if (entry.isDefault) append(" · 默认设备")
                },
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.width(6.dp))
        // 连接：文字胶囊（未连接=连接 / 连接中 / 已连接），替代原先语义不清的三角形播放键
        ConnectPill(entry = entry, adbState = adbState, adbIp = adbIp, onConnect = onConnect)
        Spacer(Modifier.width(4.dp))
        // 删除：紧凑图标按钮
        Box(
            modifier = Modifier
                .size(32.dp)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "删除",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** 连接状态胶囊：固定 64dp 宽，随连接状态变化文案与配色，避免 IP 文本左右跳动 */
@Composable
private fun ConnectPill(
    entry: IpEntry,
    adbState: AdbState,
    adbIp: String?,
    onConnect: () -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val green = if (dark) DarkStatusGreen else LightStatusGreen
    val primary = MaterialTheme.colorScheme.primary

    val isCurrent = adbIp == entry.ip
    val connected = isCurrent && adbState == AdbState.Connected
    val connecting = isCurrent &&
        (adbState == AdbState.Connecting || adbState == AdbState.AwaitingAuth)

    val label: String
    val bg: Color
    val fg: Color
    val clickable: Boolean
    when {
        connected -> {
            label = "已连接"
            bg = green.copy(alpha = 0.16f)
            fg = green
            clickable = false
        }
        connecting -> {
            label = "连接中"
            bg = primary.copy(alpha = 0.10f)
            fg = primary
            clickable = false
        }
        else -> {
            label = "连接"
            bg = primary.copy(alpha = 0.12f)
            fg = primary
            clickable = true
        }
    }

    Box(
        modifier = Modifier
            .width(64.dp)
            .height(30.dp)
            .background(color = bg, shape = RoundedCornerShape(15.dp))
            .clickable(enabled = clickable, onClick = onConnect),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}
