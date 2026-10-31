package com.tvinstaller.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.data.IpEntry
import com.tvinstaller.data.Prefs
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/**
 * 设置页：IP 列表管理（默认/设为默认/删除）+ 手动录入（IPv4 校验）+ 主题三档。
 * 单页一屏不滚动（IP 数量有限，正常 1-2 条）。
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
            ConnectionStatusBar(state = adbState, ip = adbIp)
            Spacer(Modifier.height(18.dp))

            Text(
                text = "电视连接",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            if (ips.isEmpty()) {
                Text(
                    text = "还没有电视 IP，请在下方添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ips.forEach { entry ->
                    IpRow(
                        entry = entry,
                        connected = adbState == AdbState.Connected && adbIp == entry.ip,
                        onConnect = { connect(entry) },
                        onSetDefault = {
                            AppGraph.prefs.setDefaultIp(entry.ip, entry.port)
                            refresh()
                        },
                        onDelete = {
                            AppGraph.prefs.removeIp(entry.ip, entry.port)
                            refresh()
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.height(12.dp))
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
                    modifier = Modifier.width(110.dp),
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
            Spacer(Modifier.height(4.dp))
            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onThemeChange(mode) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = themeMode == mode, onClick = { onThemeChange(mode) })
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = when (mode) {
                            ThemeMode.LIGHT -> "浅色（莫兰迪）"
                            ThemeMode.DARK -> "深色（墨玉）"
                            ThemeMode.SYSTEM -> "跟随系统"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

/** 单条 IP 行：默认徽标 + 连接/设为默认/删除 */
@Composable
private fun IpRow(
    entry: IpEntry,
    connected: Boolean,
    onConnect: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.ip,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (entry.isDefault) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "默认",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                if (connected) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "已连接",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "端口 ${entry.port}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onConnect) { Text("连接") }
        if (!entry.isDefault) {
            TextButton(onClick = onSetDefault) { Text("设默认") }
        }
        TextButton(onClick = onDelete) { Text("删除") }
    }
}
