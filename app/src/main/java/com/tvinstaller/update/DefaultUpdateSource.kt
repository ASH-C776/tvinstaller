package com.tvinstaller.update

import android.content.Context
import com.tvinstaller.update.model.UpdateInfo
import com.tvinstaller.update.model.pickLatestUpdate
import com.tvinstaller.update.model.parseVersionCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 双端 Release 数据源：Gitee + GitHub 并发请求，任一端失败不影响另一端。
 * 用独立干净的 OkHttpClient，不复用业务客户端（业务侧挂着 ADB/NAS 相关拦截器）。
 */
class DefaultUpdateSource(context: Context) {

    private val appContext = context.applicationContext

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)   // 后台任务，网络不通不能拖
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 自动检测用：只返回最新版本，任何失败都静默为 null（更新检测是锦上添花）。 */
    suspend fun fetchLatest(currentCode: Int): UpdateInfo? =
        fetchLatestOutcome(currentCode).info

    /** 手动检查用：额外返回是否至少有一端请求成功，以区分“已是最新”和“网络失败”。 */
    suspend fun fetchLatestOutcome(currentCode: Int): FetchOutcome = withContext(Dispatchers.IO) {
        val giteeDeferred = async { runCatching { fetchReleases(UpdateConfig.GITEE_RELEASES_API, "gitee") } }
        val githubDeferred = async { runCatching { fetchReleases(UpdateConfig.GITHUB_RELEASES_API, "github") } }
        val gitee = giteeDeferred.await()
        val github = githubDeferred.await()
        val anySuccess = gitee.isSuccess || github.isSuccess
        val candidates = gitee.getOrNull().orEmpty() + github.getOrNull().orEmpty()
        FetchOutcome(pickLatestUpdate(candidates, currentCode), anySuccess)
    }

    /** 双端拉取结果：info 为选出的最新版本（可能为 null），anySuccess 表示至少一端请求成功。 */
    data class FetchOutcome(val info: UpdateInfo?, val anySuccess: Boolean)

    /** 解析单个 Release 列表接口，只认正式版（非 prerelease/draft）且带 .apk 附件的条目。 */
    private fun fetchReleases(apiUrl: String, source: String): List<UpdateInfo> {
        val request = Request.Builder()
            .url(apiUrl)
            // GitHub 匿名 API 必须带 User-Agent，否则 403；Gitee 带上也无害
            .header("User-Agent", "TVAssistant-Update")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = JSONArray(body)
            val result = ArrayList<UpdateInfo>()
            for (i in 0 until arr.length()) {
                val release = arr.optJSONObject(i) ?: continue
                if (release.optBoolean("prerelease") || release.optBoolean("draft")) continue

                val tag = release.optString("tag_name")
                val code = parseVersionCode(tag) ?: continue

                val apkUrl = findApkUrl(release) ?: continue
                val versionName = tag.trim().removePrefix("v").removePrefix("V")
                result.add(
                    UpdateInfo(
                        versionName = versionName,
                        versionCode = code,
                        downloadUrl = apkUrl,
                        source = source,
                        releaseNotes = release.optString("body"),
                    )
                )
            }
            return result
        }
    }

    /** 在 assets / attach_files 里找第一个 .apk 附件的直链，排除 source.zip/tar.gz。 */
    private fun findApkUrl(release: JSONObject): String? {
        val assets: JSONArray? = release.optJSONArray("assets")
            ?: release.optJSONArray("attach_files")
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
                .ifBlank { asset.optString("download_url") }
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                return url
            }
        }
        return null
    }

    /**
     * 下载 APK 到 filesDir/update/，64KB 缓冲逐块写并按整数百分比回调进度。
     * 两道校验：Content-Length 对得上 + 最小 1KB；失败删半截文件并抛异常。
     */
    suspend fun download(info: UpdateInfo, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(appContext.filesDir, "update").apply { mkdirs() }
            val file = File(dir, "tvinstaller-${info.versionName}.apk")

            val request = Request.Builder().url(info.downloadUrl).build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("下载失败：HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("下载响应为空")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(file).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastPercent = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val percent = (downloaded * 100 / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        out.flush()
                    }
                }
                if (file.length() < 1024L) {
                    file.delete()
                    throw IOException("下载文件过小，疑似错误页")
                }
                if (total > 0 && file.length() != total) {
                    file.delete()
                    throw IOException("下载不完整：${file.length()}/$total")
                }
            }
            file
        }
}
