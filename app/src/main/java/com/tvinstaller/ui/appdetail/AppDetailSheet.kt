package com.tvinstaller.ui.appdetail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvinstaller.adb.AppOpResult
import com.tvinstaller.data.AppInfo
import com.tvinstaller.ui.components.AppIcon
import com.tvinstaller.ui.theme.DarkStatusGreen
import com.tvinstaller.ui.theme.DarkStatusRed
import com.tvinstaller.ui.theme.LightStatusGreen
import com.tvinstaller.ui.theme.LightStatusRed
import com.tvinstaller.ui.theme.LocalIsDarkTheme

/**
 * 应用详情底部弹层（单页、不滚动）：
 * 第三方应用提供 打开/卸载/禁用/清空缓存；系统应用仅提供 打开/禁用。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailSheet(
    app: AppInfo,
    busy: Boolean,
    result: AppOpResult?,
    onOpen: () -> Unit,
    onUninstall: () -> Unit,
    onDisable: () -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app = app, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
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

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onOpen,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("打开应用", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))

            if (!app.isSystemApp) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onUninstall,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("卸载")
                    }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = onDisable,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("禁用")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("清空缓存")
                }
            } else {
                OutlinedButton(
                    onClick = onDisable,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("禁用")
                }
            }

            result?.let {
                Spacer(Modifier.height(12.dp))
                val dark = LocalIsDarkTheme.current
                Text(
                    text = when (it) {
                        is AppOpResult.Success -> "✓ ${it.message}"
                        is AppOpResult.Failure -> "✗ ${it.message}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (it is AppOpResult.Success) {
                        if (dark) DarkStatusGreen else LightStatusGreen
                    } else {
                        if (dark) DarkStatusRed else LightStatusRed
                    },
                )
            }
        }
    }
}
