package com.tvinstaller.ui.install

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvinstaller.util.Diag
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.InstallOutcome
import com.tvinstaller.adb.Installer
import com.tvinstaller.data.RecentInstall
import com.tvinstaller.ime.ImeInstaller
import com.tvinstaller.ime.ImePack
import com.tvinstaller.ime.ImePresence
import com.tvinstaller.ui.components.AppSheet
import com.tvinstaller.ui.theme.DarkStatusGreen
import com.tvinstaller.ui.theme.DarkStatusRed
import com.tvinstaller.ui.theme.LightStatusGreen
import com.tvinstaller.ui.theme.LightStatusRed
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface InstallUiState {
    data object Idle : InstallUiState
    data object Installing : InstallUiState
    data class Success(val text: String) : InstallUiState
    data class Failed(val text: String) : InstallUiState
}

private data class ParsedApk(
    val fileName: String,
    val packageName: String,
    val versionName: String?,
    val sizeBytes: Long,
)

/**
 * 安装弹层（底部 Sheet）：选 APK → 解析包名/版本/大小 → 安装；
 * 签名冲突时提示卸载重装；最近安装可一键重装。安装中不允许关闭弹层。
 */
@Composable
fun InstallSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = LocalIsDarkTheme.current
    val adbState by AppGraph.adb.state.collectAsState()

    var selectedFile by remember { mutableStateOf<File?>(null) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var parsed by remember { mutableStateOf<ParsedApk?>(null) }
    var uiState by remember { mutableStateOf<InstallUiState>(InstallUiState.Idle) }
    var stageText by remember { mutableStateOf("") }
    var pendingSignatureConflict by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(AppGraph.prefs.getRecentInstalls()) }

    // ---- 内置的卡喵输入法：检查 / 安装 ----
    var imePresence by remember { mutableStateOf<ImePresence?>(null) }
    var imeProbing by remember { mutableStateOf(false) }
    var imeBusy by remember { mutableStateOf(false) }
    var imeStage by remember { mutableStateOf("") }
    var imeTip by remember { mutableStateOf<String?>(null) }
    var imeTipOk by remember { mutableStateOf(false) }

    LaunchedEffect(adbState) {
        if (adbState != AdbState.Connected) {
            imePresence = null
            return@LaunchedEffect
        }
        imeProbing = true
        imePresence = AppGraph.adb.withConnection { ImePack.probe(it) }
        imeProbing = false
    }

    fun installIme() {
        if (imeBusy || adbState != AdbState.Connected) return
        imeBusy = true
        imeTip = null
        imeStage = "正在连接电视…"
        scope.launch {
            // 装/切的分支判断收在 ImeInstaller 里，这里只管把结果翻成文案
            val res = AppGraph.adb.withConnection { dadb ->
                ImeInstaller.ensure(context, dadb, imePresence) { s -> imeStage = s }
            }
            imeBusy = false
            imeStage = ""
            when (res) {
                null -> {
                    imeTipOk = false
                    imeTip = "连接已断开，请重连后重试"
                }
                ImeInstaller.Result.Ready -> {
                    imePresence = AppGraph.adb.withConnection { ImePack.probe(it) }
                    imeTipOk = true
                    imeTip = "卡喵输入法已装好并设为默认"
                }
                ImeInstaller.Result.NeedManualSwitch -> {
                    imePresence = AppGraph.adb.withConnection { ImePack.probe(it) }
                    imeTipOk = false
                    imeTip = ImePack.MANUAL_TIP
                }
                is ImeInstaller.Result.Failed -> {
                    imeTipOk = false
                    imeTip = res.message
                }
            }
        }
    }

    val installing = uiState is InstallUiState.Installing

    val openApk = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            // 拷贝在 IO 线程做：这是 ActivityResult 回调，本来就在主线程上
            scope.launch {
                prepareApk(
                    context = context,
                    uri = uri,
                    onReady = { file, info, srcUri ->
                        selectedFile = file
                        selectedUri = srcUri
                        parsed = info
                        uiState = InstallUiState.Idle
                    },
                    onError = { msg -> uiState = InstallUiState.Failed(msg) },
                )
            }
        }
    }

    fun installNow(file: File, info: ParsedApk, srcUri: Uri?) {
        if (adbState != AdbState.Connected) {
            uiState = InstallUiState.Failed("未连接电视，请先连接")
            return
        }
        uiState = InstallUiState.Installing
        scope.launch {
            val outcome = AppGraph.adb.withConnection {
                Installer.install(it, file, info.packageName) { s -> stageText = s }
            }
            when (outcome) {
                null -> uiState = InstallUiState.Failed("连接已断开，请重连后重试")
                is InstallOutcome.Success -> {
                    uiState = InstallUiState.Success("安装成功：${outcome.packageName}")
                    AppGraph.prefs.addRecentInstall(
                        RecentInstall(
                            info.fileName, info.packageName, "成功",
                            System.currentTimeMillis(), srcUri?.toString(),
                        ),
                    )
                    recent = AppGraph.prefs.getRecentInstalls()
                    file.delete()
                }
                is InstallOutcome.SignatureConflict -> pendingSignatureConflict = true
                is InstallOutcome.Failure -> {
                    uiState = InstallUiState.Failed(outcome.message)
                    AppGraph.prefs.addRecentInstall(
                        RecentInstall(
                            info.fileName, info.packageName, "失败",
                            System.currentTimeMillis(), srcUri?.toString(),
                        ),
                    )
                    recent = AppGraph.prefs.getRecentInstalls()
                    file.delete()
                }
            }
        }
    }

    fun reinstallAfterUninstall(file: File, info: ParsedApk, srcUri: Uri?) {
        pendingSignatureConflict = false
        uiState = InstallUiState.Installing
        scope.launch {
            val outcome = AppGraph.adb.withConnection {
                Installer.reinstallAfterUninstall(it, file, info.packageName) { s -> stageText = s }
            }
            when (outcome) {
                null -> uiState = InstallUiState.Failed("连接已断开，请重连后重试")
                is InstallOutcome.Success -> {
                    uiState = InstallUiState.Success("卸载后重装成功：${outcome.packageName}")
                    AppGraph.prefs.addRecentInstall(
                        RecentInstall(
                            info.fileName, info.packageName, "成功",
                            System.currentTimeMillis(), srcUri?.toString(),
                        ),
                    )
                    recent = AppGraph.prefs.getRecentInstalls()
                    file.delete()
                }
                else -> {
                    uiState = InstallUiState.Failed(
                        (outcome as? InstallOutcome.Failure)?.message ?: "卸载重装失败",
                    )
                    file.delete()
                }
            }
        }
    }

    fun reinstallFromRecent(item: RecentInstall) {
        val uri = item.uri?.let { Uri.parse(it) } ?: return
        scope.launch {
            prepareApk(
                context = context,
                uri = uri,
                onReady = { file, info, srcUri -> installNow(file, info, srcUri) },
                onError = { msg -> uiState = InstallUiState.Failed(msg) },
            )
        }
    }

    AppSheet(onDismiss = { if (!installing) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // 标题行：标题 + 关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "安装 APK",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { if (!installing) onDismiss() }, enabled = !installing) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            // 内置卡喵输入法：不用选文件，一键装到电视并设为默认
            val imeInstalled = imePresence is ImePresence.Installed
            val imeTone = when {
                imeBusy -> "正在安装…"
                imeProbing -> "正在检查电视…"
                imePresence is ImePresence.Installed && (imePresence as ImePresence.Installed).isDefault ->
                    "已装好且是默认输入法 · 点一下可更新"
                imePresence is ImePresence.Installed -> "已装好，还不是默认输入法 · 点一下切换"
                imePresence is ImePresence.Missing -> "电视上还没装 · 点一下自动装好并设为默认"
                else -> "未连接电视"
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = adbState == AdbState.Connected && !imeBusy && !installing) {
                        installIme()
                    },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (imeInstalled) "卡喵输入法（电视端）" else "安装卡喵输入法到电视",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        // 先说清它是干什么的：手机打电视的字全靠它
                        Text(
                            text = "手机跨屏输入依赖这个输入法",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        // 这一行会随探测结果变化（"正在检查电视…" 只有一行，"已装好，还不是默认输入法 ·
                        // 点一下切换" 会折成两行）。留 2 行最小高度，进场时卡片高度就固定，
                        // 探测结果回来只换字，不再把弹层撑高、也不会让 AppSheet 的位移动画中途跳一下。
                        Text(
                            text = imeStage.ifBlank { imeTone },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            minLines = 2,
                        )
                    }
                }
            }
            if (imeTip != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = imeTip!!,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (imeTipOk) {
                        if (dark) DarkStatusGreen else LightStatusGreen
                    } else {
                        if (dark) DarkStatusRed else LightStatusRed
                    },
                )
            }

            Spacer(Modifier.height(12.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !installing) { openApk.launch(arrayOf("*/*")) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = parsed?.fileName ?: "点击选择 APK 文件",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (parsed != null) {
                Spacer(Modifier.height(10.dp))
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        InfoRow("包名", parsed!!.packageName)
                        InfoRow("版本", parsed!!.versionName ?: "未知")
                        InfoRow("大小", formatSize(parsed!!.sizeBytes))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    selectedFile?.let { f -> parsed?.let { installNow(f, it, selectedUri) } }
                },
                enabled = selectedFile != null && adbState == AdbState.Connected && !installing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("开始安装", style = MaterialTheme.typography.titleMedium)
            }

            if (installing) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stageText.ifBlank { "安装中…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (uiState as? InstallUiState.Success)?.let {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = it.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (dark) DarkStatusGreen else LightStatusGreen,
                )
            }
            (uiState as? InstallUiState.Failed)?.let {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = it.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (dark) DarkStatusRed else LightStatusRed,
                )
            }

            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "最近安装",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                recent.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.apkName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${item.result} · ${formatTime(item.timestamp)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.uri != null) {
                            OutlinedButton(
                                onClick = { reinstallFromRecent(item) },
                                enabled = adbState == AdbState.Connected && !installing,
                            ) {
                                Text("重装")
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingSignatureConflict) {
        fun cancelConflict() {
            pendingSignatureConflict = false
            selectedFile?.delete()
            selectedFile = null
            selectedUri = null
            parsed = null
        }
        AlertDialog(
            onDismissRequest = { cancelConflict() },
            title = { Text("签名不一致") },
            text = { Text("电视上已存在相同包名的应用，但签名不一致。需要卸载旧版后重新安装（应用数据会丢失）。是否继续？") },
            confirmButton = {
                TextButton(onClick = {
                    selectedFile?.let { f -> parsed?.let { reinstallAfterUninstall(f, it, selectedUri) } }
                }) { Text("卸载并重装") }
            },
            dismissButton = {
                TextButton(onClick = { cancelConflict() }) { Text("取消") }
            },
        )
    }
}

/**
 * 把选中的 APK 落到 cacheDir 里一份，供后面走 `Installer.install`。
 *
 * 两条必须守住：
 * 1) **整份拷贝不能上主线程。** 原来这里是直接跑的，而它挂在 `OpenDocument` 的 ActivityResult
 *    回调上 —— 一个 100MB 的包就是主线程上几百毫秒到几秒的卡死（白屏、掉帧、滑动手感和震动全断）。
 * 2) **cacheDir 里不能越攒越多。** `pending_install_*.apk` 原来只在装成功/装失败/取消签名冲突时删，
 *    选了一个又换一个、或者选了不装直接退出、或者装到一半 App 被杀，就永久留在 cache 里。
 *    现在每回落新包之前先把旧的清掉。
 */
private suspend fun prepareApk(
    context: Context,
    uri: Uri,
    onReady: (File, ParsedApk, Uri) -> Unit,
    onError: (String) -> Unit,
) = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var cacheFile: File? = null
    try {
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        // 一次 query 同时取名字和大小：原来分两次查同样两列，等于两倍的 provider IPC
        var fileName = "selected.apk"
        var size = -1L
        runCatching {
            resolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx)?.let { fileName = it }
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }

        // 先清上次选包留下的临时文件（此时本次的新文件还没建，不会误删）
        purgePendingInstalls(context.cacheDir)

        cacheFile = File(context.cacheDir, "pending_install_${System.currentTimeMillis()}.apk")
        val copied = runCatching {
            val input = resolver.openInputStream(uri) ?: return@runCatching false
            input.use { i -> cacheFile!!.outputStream().use { o -> i.copyTo(o) } }
            true
        }.getOrDefault(false)
        if (!copied) {
            runCatching { cacheFile!!.delete() }
            onError("无法读取所选 APK 文件")
            return@withContext
        }

        var packageName = ""
        var versionName: String? = null
        runCatching {
            val info = context.packageManager.getPackageArchiveInfo(cacheFile!!.absolutePath, 0)
            packageName = info?.packageName.orEmpty()
            versionName = info?.versionName
        }

        // 埋点：落包之后 cacheDir 的真实占用。P3 修完之后这里应该稳定在「一个包」的量级，
        // 以后再看这个数就能直接判断临时文件有没有又开始攒（`adb logcat -s MaomaoDiag`）
        Diag.w("cache", "size=${cacheDirSizeMb(context.cacheDir)}MB 文件数=${context.cacheDir.listFiles()?.size ?: 0}")

        onReady(
            cacheFile!!,
            ParsedApk(
                fileName = fileName,
                packageName = packageName,
                versionName = versionName,
                sizeBytes = if (size > 0) size else cacheFile!!.length(),
            ),
            uri,
        )
    } catch (e: Exception) {
        runCatching { cacheFile?.delete() }
        onError("无法读取所选 APK 文件（${e.message ?: "未知错误"}）")
    }
}

/** 清掉之前选包留在 cacheDir 的临时 APK */
private fun purgePendingInstalls(cacheDir: File) {
    runCatching {
        cacheDir.listFiles()
            ?.filter { it.name.startsWith("pending_install_") && it.name.endsWith(".apk") }
            ?.forEach { runCatching { it.delete() } }
    }
}

/** cacheDir 当前总占用（MB，一位小数），只用于埋点 */
private fun cacheDirSizeMb(dir: File): String {
    val bytes = runCatching { dir.listFiles()?.sumOf { it.length() } ?: 0L }.getOrDefault(0L)
    return String.format(java.util.Locale.US, "%.1f", bytes / 1024.0 / 1024.0)
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024 / 1024)
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024)
    else -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}

private fun formatTime(ts: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
