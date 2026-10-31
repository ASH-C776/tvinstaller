package com.tvinstaller.ui.input

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RemoteOps
import kotlinx.coroutines.launch

/**
 * 输入弹层（底部 Sheet）：把一段文字通过 adb `input text` 打到电视当前焦点输入框。
 * Android 只认 ASCII，中文/特殊字符会在系统层失败，因此发送前先拦截。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InputSheet(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val adbState by AppGraph.adb.state.collectAsState()
    val connected = adbState == AdbState.Connected

    var text by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun send() {
        val t = text.trim()
        if (t.isEmpty() || !connected || sending) return
        // Android input text 仅支持 ASCII：中文等非 ASCII 会触发系统层 NPE（实测 exit=255）
        if (!t.all { it.code in 0x20..0x7E }) {
            message = "电视端输入只支持英文/数字/符号，暂不支持中文"
            return
        }
        sending = true
        message = null
        scope.launch {
            val ok = AppGraph.adb.withConnection { RemoteOps.inputText(it, t) } == true
            sending = false
            if (ok) {
                text = ""
                onDismiss()
            } else {
                message = "发送失败，请检查连接"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!sending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // 标题行：标题 + 关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "发送文字到电视",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, enabled = !sending) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    message = null
                },
                singleLine = true,
                enabled = !sending,
                placeholder = { Text("仅支持英文/数字/符号") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!connected) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "未连接电视，无法发送",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            // 酷开搜索框等电视输入界面键盘仅有字母数字键位，特殊字符（. : / 等）可能显示异常
            if (text.any { !(it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9') }) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "提示：电视部分输入框仅支持字母数字，特殊字符可能显示异常",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { send() },
                enabled = connected && !sending && text.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = if (sending) "发送中…" else "发送",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
