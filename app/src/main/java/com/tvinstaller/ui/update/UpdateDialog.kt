package com.tvinstaller.ui.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.update.UpdateUiState
import com.tvinstaller.update.model.UpdateInfo

/** 在线更新三态弹窗：确认（含更新说明）/ 下载进度 / 失败重试；Idle 不显示。 */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onDownload: (UpdateInfo) -> Unit,
    onDismiss: (UpdateInfo) -> Unit,
    onRetry: (UpdateInfo) -> Unit,
    onCancelFailed: () -> Unit,
) {
    when (state) {
        is UpdateUiState.Available -> AvailableDialog(state.info, onDownload, onDismiss)
        is UpdateUiState.Downloading -> DownloadingDialog(state.progress)
        is UpdateUiState.Failed -> FailedDialog(state.info, state.message, onRetry, onCancelFailed)
        UpdateUiState.Idle -> Unit
    }
}

@Composable
private fun AvailableDialog(
    info: UpdateInfo,
    onDownload: (UpdateInfo) -> Unit,
    onDismiss: (UpdateInfo) -> Unit,
) {
    val current = AppGraph.update.currentVersionName()
    AlertDialog(
        onDismissRequest = { onDismiss(info) },
        title = { Text("发现新版本", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "新版本 v${info.versionName}（当前 v$current）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val notes = cleanReleaseNotes(info.releaseNotes)
                if (notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "更新说明",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDownload(info) }) { Text("立即更新") }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss(info) }) { Text("稍后再说") }
        },
    )
}

@Composable
private fun DownloadingDialog(progress: Int) {
    AlertDialog(
        // 下载中禁止点外部/返回关闭，避免状态与文件不一致
        onDismissRequest = { },
        title = { Text("正在下载更新") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "$progress%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "下载完成后将弹出系统安装界面",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { },
    )
}

@Composable
private fun FailedDialog(
    info: UpdateInfo,
    message: String,
    onRetry: (UpdateInfo) -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onCancel() },
        title = { Text("更新失败") },
        text = {
            Text(
                text = "下载失败：$message\n请检查网络后重试。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        confirmButton = {
            TextButton(onClick = { onRetry(info) }) { Text("重试") }
        },
        dismissButton = {
            TextButton(onClick = { onCancel() }) { Text("取消") }
        },
    )
}

/** 把 Release 正文里的 Markdown 标记简单清理成纯文本，并限制长度，避免弹窗过长。 */
private fun cleanReleaseNotes(raw: String, maxChars: Int = 400): String {
    if (raw.isBlank()) return ""
    var text = raw
        .replace(Regex("""\[([^\]]+)\]\([^)]+\)"""), "$1") // [文字](链接) -> 文字
        .replace(Regex("(?m)^#{1,6}\\s*"), "")              // 行首标题 #
        .replace("**", "")
        .replace("`", "")
        .replace(Regex("(?m)^\\s*[-*+]\\s+"), "· ")         // 无序列表符号
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
    if (text.length > maxChars) {
        text = text.take(maxChars).trimEnd() + "…"
    }
    return text
}
