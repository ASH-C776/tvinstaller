package com.tvinstaller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tvinstaller.adb.AdbState
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var themeMode by rememberSaveable { mutableStateOf(ThemeMode.SYSTEM) }
            TVInstallerTheme(themeMode) {
                HomeScreen(
                    themeMode = themeMode,
                    onThemeChange = { themeMode = it },
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val adbError by AppGraph.adb.error.collectAsState()

    var ipInput by rememberSaveable { mutableStateOf("") }
    var connecting by rememberSaveable { mutableStateOf(false) }

    // 初始：若有默认 IP 自动连接
    LaunchedEffect(Unit) {
        val defaultIp = AppGraph.prefs.getDefaultIp()
        if (defaultIp != null && adbState == AdbState.Disconnected) {
            ipInput = defaultIp.ip
            AppGraph.adb.connect(defaultIp.ip, defaultIp.port)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
        ) {
            Text(
                text = "电视安装助手",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            ConnectionStatusBar(state = adbState, ip = adbIp)
            if (adbError != null && (adbState == AdbState.Failed || adbState == AdbState.AwaitingAuth)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = adbError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = ipInput,
                    onValueChange = { ipInput = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("电视 IP") },
                    singleLine = true,
                )
                Spacer(Modifier.width(10.dp))
                Button(
                    enabled = !connecting && adbState != AdbState.Connecting,
                    onClick = {
                        scope.launch {
                            val entry = AppGraph.prefs.getIps().firstOrNull { it.ip == ipInput.trim() }
                            AppGraph.adb.connect(entry?.ip ?: ipInput.trim(), entry?.port ?: 5555)
                        }
                    },
                ) {
                    Text("连接")
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { AppGraph.adb.disconnect() },
                enabled = adbState == AdbState.Connected || adbState == AdbState.AwaitingAuth,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("断开连接")
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "主题",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeChange(mode) },
                        label = {
                            Text(
                                text = when (mode) {
                                    ThemeMode.LIGHT -> "浅色"
                                    ThemeMode.DARK -> "深色"
                                    ThemeMode.SYSTEM -> "跟随系统"
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}
