package com.tvinstaller.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.R
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RunningApp
import com.tvinstaller.adb.RunningApps
import com.tvinstaller.ui.components.AppSheet
import com.tvinstaller.ui.theme.Corner
import com.tvinstaller.ui.theme.Radius
import com.tvinstaller.ui.theme.Spacing
import com.tvinstaller.ui.theme.statusPalette
import kotlinx.coroutines.launch

/**
 * 运行中应用弹层：列出电视上正在跑的第三方应用，前台项高亮，右侧常驻关闭按钮。
 *
 * 关闭 = `am force-stop`，不做长按菜单 / 侧滑 / 二次确认（产品定稿）；
 * 点完给一行轻提示并刷新列表。外壳复用 [AppSheet]，卡片与文字层级照搬安装弹层。
 */
@Composable
fun RunningAppsSheet(onDismiss: () -> Unit) {
    val adbState by AppGraph.adb.state.collectAsState()
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<RunningApp>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf<String?>(null) }
    var tipOk by remember { mutableStateOf(true) }
    var busyPackage by remember { mutableStateOf<String?>(null) }

    // 名称映射：本 App 装过的包，用最近安装记录里的 apk 文件名当人话名称；其余只显示包名
    val labels = remember {
        AppGraph.prefs.getRecentInstalls()
            .associate { it.packageName to it.apkName.removeSuffix(".apk") }
    }

    val refresh: suspend () -> Unit = {
        loading = true
        apps = AppGraph.adb.withConnection { RunningApps.list(it) } ?: emptyList()
        loading = false
    }

    LaunchedEffect(adbState) {
        if (adbState == AdbState.Connected) refresh() else apps = emptyList()
    }

    AppSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // 标题行：与安装弹层同一套「标题 + 右上关闭」
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "运行中的应用",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = "只列第三方应用 · 关闭即强制停止",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )

            if (tip != null) {
                Spacer(Modifier.height(6.dp))
                val palette = statusPalette()
                Text(
                    text = tip!!,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (tipOk) palette.green else palette.red,
                )
            }

            Spacer(Modifier.height(12.dp))

            when {
                adbState != AdbState.Connected -> HintText("未连接电视")
                loading && apps.isEmpty() -> HintText("正在读取电视上的应用…")
                apps.isEmpty() -> HintText("电视上没有正在运行的第三方应用")
                else -> LazyColumn(
                    // 列表自己滚，弹层高度不再随条目数长到顶
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        RunningAppRow(
                            app = app,
                            label = labels[app.packageName]?.takeIf { it.isNotBlank() },
                            busy = busyPackage == app.packageName,
                            onStop = {
                                scope.launch {
                                    busyPackage = app.packageName
                                    val ok = AppGraph.adb
                                        .withConnection { RunningApps.forceStop(it, app.packageName) } == true
                                    busyPackage = null
                                    tipOk = ok
                                    tip = if (ok) "已关闭 ${app.packageName}" else "关闭失败：${app.packageName}"
                                    refresh()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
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

@Composable
private fun RunningAppRow(
    app: RunningApp,
    label: String?,
    busy: Boolean,
    onStop: () -> Unit,
) {
    val palette = statusPalette()
    Card(
        modifier = Modifier.fillMaxWidth(),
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
            Icon(
                painter = painterResource(R.drawable.ic_nav_install),
                contentDescription = null,
                tint = if (app.foreground) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(Spacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodyLarge,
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
                if (label != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.Sm))
            // 常驻关闭按钮：圆形热区 36dp，波纹被圆形裁掉，直接停进程
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onStop),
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
