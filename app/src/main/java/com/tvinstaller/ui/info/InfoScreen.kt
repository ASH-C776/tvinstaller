package com.tvinstaller.ui.info

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.DeviceInfoReader
import com.tvinstaller.adb.InfoRow
import com.tvinstaller.adb.InfoSection

/**
 * 全屏设备信息页（只读）。
 *
 * 行为约定：
 * 1. **进来就抓一次**：页面每次组合时读一遍（不缓存、不设刷新按钮），离开即丢弃；
 * 2. 读不到的行由 [DeviceInfoReader] 直接不构造，这里只管把拿到的行排出来；
 * 3. 未连接不展示旧数据：状态一旦不是 Connected，已读到的内容立刻清空并提示未连接，
 *    重新连上再抓一次（这条路径不需要用户手动刷新）；
 * 4. 全页只有两种字体颜色：分组标题/标签走 onBackground，值与说明走 onSurfaceVariant。
 */
@Composable
fun InfoScreen(onBack: () -> Unit) {
    val adbState by AppGraph.adb.state.collectAsState()
    val connected = adbState == AdbState.Connected

    var loading by remember { mutableStateOf(connected) }
    var failed by remember { mutableStateOf(false) }
    var sections by remember { mutableStateOf<List<InfoSection>?>(null) }

    LaunchedEffect(connected) {
        if (!connected) {
            sections = null
            failed = false
            loading = false
            return@LaunchedEffect
        }
        sections = null
        failed = false
        loading = true
        val ip = AppGraph.adb.currentIp.value ?: AppGraph.prefs.getDefaultIp()?.ip
        if (ip == null) {
            loading = false
            failed = true
            return@LaunchedEffect
        }
        val entry = AppGraph.prefs.getIps().firstOrNull { it.ip == ip }
        val port = entry?.port ?: 5555
        // withConnection 内部已经在 IO 线程执行；未连接/断线会返回 null
        val read = AppGraph.adb.withConnection { dadb ->
            DeviceInfoReader.read(dadb, entry?.label, "$ip:$port")
        }
        sections = read
        failed = read == null
        loading = false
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
                    text = "信息",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Spacer(Modifier.height(18.dp))

            val data = sections
            when {
                !connected -> Hint("电视没连上 · 连上后这里会显示这台电视的信息")
                loading -> LoadingRow()
                failed || data.isNullOrEmpty() -> Hint("没读到设备信息，返回后重新进来可以再试一次")
                else -> data.forEach { SectionBlock(it) }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 轻量 loading：一个小转圈 + 一行说明，不铺骨架、不占位 */
@Composable
private fun LoadingRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Hint("正在读取…")
    }
}

@Composable
private fun SectionBlock(section: InfoSection) {
    Text(
        text = section.title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(4.dp))
    section.rows.forEachIndexed { index, row ->
        if (index > 0) RowDivider()
        InfoRowView(row)
    }
    Spacer(Modifier.height(22.dp))
}

@Composable
private fun InfoRowView(row: InfoRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = row.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(0.36f),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(0.64f),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
            row.note?.let {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** 行分隔线：次要文字色的低透明度，不引入新色值 */
@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f)),
    )
}
