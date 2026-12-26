package com.tvinstaller.ui.apps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.tvinstaller.ui.theme.Radius
import com.tvinstaller.ui.theme.Spacing
import com.tvinstaller.ui.theme.statusPalette
import kotlinx.coroutines.launch

/**
 * 运行中应用弹层：列出电视上正在跑的第三方应用，前台项高亮，右侧常驻关闭按钮。
 *
 * 关闭 = `am force-stop`，不做长按关闭 / 侧滑 / 二次确认（产品定稿）；
 * 点完给一行轻提示并刷新列表。列表项只有文字（不画应用图标）：
 * 有备注显示备注，没有就显示包名。长按整行（关闭钮以外）弹备注输入框。
 * 外壳复用 [AppSheet]，卡片与文字层级照搬安装弹层。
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
    // 备注：包名 → 备注名，持久化在本地，改完立刻回读
    var notes by remember { mutableStateOf(AppGraph.prefs.getAppNotes()) }
    // 正在改备注的包名（null = 没有弹输入框）
    var editing by remember { mutableStateOf<String?>(null) }

    // 别名兜底：本 App 装过的包，用最近安装记录里的 apk 文件名当补一行小字；其余只显示包名
    val apkLabels = remember {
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
                text = "只列第三方应用 · 长按可备注 · 点右侧关闭",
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
                            note = notes[app.packageName],
                            apkLabel = apkLabels[app.packageName]?.takeIf { it.isNotBlank() },
                            busy = busyPackage == app.packageName,
                            onLongPress = { editing = app.packageName },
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

    // 长按整行 → 备注输入框（复用项目既有的 AlertDialog + OutlinedTextField 写法）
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

/**
 * 列表项：纯文字（不画应用图标）。主行 = 备注名，没备注就用包名；副行给另一半信息，
 * 这样加了备注也不会丢掉「到底是哪个包」。长按整行弹备注框，关闭钮自己吃掉点击。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RunningAppRow(
    app: RunningApp,
    note: String?,
    apkLabel: String?,
    busy: Boolean,
    onLongPress: () -> Unit,
    onStop: () -> Unit,
) {
    val palette = statusPalette()
    val hasNote = !note.isNullOrBlank()
    val title = if (hasNote) note!! else app.packageName
    val sub = if (hasNote) app.packageName else apkLabel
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
                if (sub != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = sub,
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
