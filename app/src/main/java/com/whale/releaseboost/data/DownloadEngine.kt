package com.whale.releaseboost.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 通用下载引擎：多源并发测速 → 按实测速率排序 → 慢速自动换源 → Range 断点续传 →
 * SHA-256 校验。三个项目（Mei / LumaGA / CirrusMusic）的自更新逻辑在这里合并。
 */
class DownloadEngine(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val probeClient = client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    // 镜像列表来自远程巡检下发（失败回退本地缓存 / APK 内置），顺序由每次下载实测决定。

    suspend fun download(
        url: String,
        destination: File,
        expectedSize: Long = 0,
        sha256Hex: String = "",
        onProgress: (DownloadProgress) -> Unit,
    ): Outcome<File> = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val part = File(destination.absolutePath + ".part")

        if (isComplete(destination, expectedSize, sha256Hex)) {
            onProgress(DownloadProgress(100, 0, "本地已有文件", destination.length(), destination.length()))
            return@withContext Outcome.Success(destination)
        }
        if (isComplete(part, expectedSize, sha256Hex)) {
            finishPart(part, destination)
            onProgress(DownloadProgress(100, 0, "已下载完成", destination.length(), destination.length()))
            return@withContext Outcome.Success(destination)
        }

        val sources = buildSources(url)
        val ranked = rankSources(sources)
        var lastError = "没有可用的下载源"

        ranked.forEachIndexed { index, source ->
            when (val result = trySource(source, part, expectedSize, index, ranked.size, onProgress)) {
                TryResult.Done -> {
                    if (expectedSize > 0 && part.length() != expectedSize) {
                        lastError = "下载不完整（${part.length()} / $expectedSize 字节）"
                        return@forEachIndexed
                    }
                    if (sha256Hex.isNotBlank() && !sha256Matches(part, sha256Hex)) {
                        lastError = "SHA-256 校验失败，文件可能被篡改"
                        // 校验失败不再换源重试：镜像不可信，继续试只会碰运气。
                        part.delete()
                        return@withContext Outcome.Error(lastError)
                    }
                    finishPart(part, destination)
                    onProgress(DownloadProgress(100, 0, source.label, destination.length(), destination.length()))
                    return@withContext Outcome.Success(destination)
                }
                is TryResult.Switch -> {
                    lastError = result.reason
                }
            }
        }
        Outcome.Error(lastError)
    }

    /**
     * 鉴权直连下载：用于私有仓库附件。
     * 用 Token 调 GitHub API 的 asset 端点换一个短期签名直链（Accept: application/octet-stream），
     * 只走这一个官方源，绝不把 Token 拼进镜像 URL。
     * 签名直链每次请求都会重新生成、且带时效，故不复用 .part 续传，从头下载到临时文件。
     * OkHttp 跟随 302 到 CDN（跨 host）时会自动剥离 Authorization，凭据不会外泄。
     */
    suspend fun downloadPrivate(
        owner: String,
        repoName: String,
        assetId: Long,
        token: String,
        destination: File,
        expectedSize: Long = 0,
        sha256Hex: String = "",
        onProgress: (DownloadProgress) -> Unit,
    ): Outcome<File> = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val part = File(destination.absolutePath + ".part")

        if (isComplete(destination, expectedSize, sha256Hex)) {
            onProgress(DownloadProgress(100, 0, "本地已有文件", destination.length(), destination.length()))
            return@withContext Outcome.Success(destination)
        }
        if (part.exists()) part.delete()

        if (owner.isBlank() || repoName.isBlank() || assetId <= 0 || token.isBlank()) {
            return@withContext Outcome.Error("鉴权信息不完整，无法下载私有附件")
        }

        val apiUrl = "https://api.github.com/repos/$owner/$repoName/releases/assets/$assetId"
        val request = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/octet-stream")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "GhReleaseBoost")
            .build()
        val source = "GitHub 鉴权直连"
        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 401 || resp.code == 403 || resp.code == 404)
                        "，请检查 Token 是否授权该私有仓库、且具备 Contents 读取权限" else ""
                    return@withContext Outcome.Error("鉴权下载失败 HTTP ${resp.code}$hint")
                }
                val total = if (expectedSize > 0) expectedSize
                            else resp.body?.contentLength()?.takeIf { it > 0 } ?: -1L
                var written = 0L
                var windowAt = System.currentTimeMillis()
                var windowBytes = 0L
                var lastPercent = -1
                var lastSpeed = 0L
                val raf = RandomAccessFile(part, "rw")
                try {
                    raf.setLength(0)
                    resp.body?.byteStream()?.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive() // 响应取消
                            val n = input.read(buf)
                            if (n < 0) break
                            raf.write(buf, 0, n)
                            written += n
                            windowBytes += n
                            val percent = if (total > 0) ((written * 100) / total).toInt().coerceIn(0, 100) else 0
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(DownloadProgress(percent, lastSpeed, source, written, total))
                            }
                            if (now - windowAt >= SPEED_WINDOW_MS) {
                                val speed = windowBytes * 1000 / (now - windowAt).coerceAtLeast(1)
                                lastSpeed = speed
                                onProgress(DownloadProgress(percent, speed, source, written, total))
                                windowAt = now
                                windowBytes = 0L
                            }
                        }
                    }
                } finally {
                    raf.close()
                }
                if (expectedSize > 0 && written != expectedSize) {
                    part.delete()
                    return@withContext Outcome.Error("下载不完整（$written / $expectedSize 字节）")
                }
                if (sha256Hex.isNotBlank() && !sha256Matches(part, sha256Hex)) {
                    part.delete()
                    return@withContext Outcome.Error("SHA-256 校验失败，文件可能被篡改")
                }
                finishPart(part, destination)
                onProgress(DownloadProgress(100, 0, source, destination.length(), destination.length()))
                Outcome.Success(destination)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Outcome.Error("网络中断：${e.message ?: "IO 异常"}")
        } catch (e: Exception) {
            Outcome.Error("鉴权下载失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun buildSources(url: String): List<Source> {
        val mirrors = MirrorRepository.currentMirrors(context)
        // 若传入的已经是镜像前缀链接，先还原成官方直连再展开，避免套娃。
        val official = mirrors.firstOrNull { (_, prefix) -> url.startsWith(prefix) }
            ?.let { (_, prefix) -> url.removePrefix(prefix) } ?: url
        return mirrors.map { (label, prefix) -> Source(label, prefix + official) } +
            Source(MirrorRepository.DIRECT_LABEL, official)
    }

    private suspend fun rankSources(sources: List<Source>): List<Source> = coroutineScope {
        // 10 分钟内探测失败的镜像不再重复测速（省掉每个 6 秒超时），但保留在队尾兜底。
        val (blocked, active) = sources.partition { MirrorRepository.isDead(context, it.label) }
        val measured = active.map { s -> async(Dispatchers.IO) { s to probe(s) } }.awaitAll()
        measured.forEach { (source, speed) ->
            if (speed > 0) MirrorRepository.clearDead(context, source.label)
            else MirrorRepository.markDead(context, source.label)
        }
        val alive = measured.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        val dead = measured.filter { it.second <= 0 }.map { it.first }
        alive + dead + blocked
    }

    /** 读 PROBE_BYTES 并折算成 B/s：只数字节会让慢源也读满窗口，排序失去区分度。 */
    private suspend fun probe(source: Source): Long = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(source.url)
                .header("User-Agent", "GhReleaseBoost")
                .header("Range", "bytes=0-${PROBE_BYTES - 1}")
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext 0L
                val start = System.currentTimeMillis()
                var got = 0L
                val buf = ByteArray(16 * 1024)
                resp.body?.byteStream()?.use { input ->
                    while (got < PROBE_BYTES) {
                        currentCoroutineContext().ensureActive() // 响应取消
                        val n = input.read(buf)
                        if (n < 0) break
                        got += n
                    }
                }
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1)
                if (got < MIN_PROBE_BYTES) 0L else got * 1000 / elapsed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            0L
        }
    }

    private sealed interface TryResult {
        data object Done : TryResult
        data class Switch(val reason: String) : TryResult
    }

    private suspend fun trySource(
        source: Source,
        part: File,
        expected: Long,
        index: Int,
        count: Int,
        onProgress: (DownloadProgress) -> Unit,
    ): TryResult = withContext(Dispatchers.IO) {
        var existing = if (part.exists()) part.length() else 0L
        if (expected > 0 && existing > expected) {
            part.delete()
            existing = 0L
        }
        val builder = Request.Builder().url(source.url).header("User-Agent", "GhReleaseBoost")
        if (existing > 0) builder.header("Range", "bytes=$existing-")

        try {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext TryResult.Switch("HTTP ${resp.code}")
                val append = resp.code == 206 && existing > 0
                // -1 表示服务器没给长度；统一成非空 Long，后面比较才安全。
                val remaining = resp.body?.contentLength() ?: -1L
                val total = when {
                    expected > 0 -> expected
                    append && remaining > 0 -> existing + remaining
                    else -> remaining
                }
                var written = if (append) existing else 0L
                val raf = RandomAccessFile(part, "rw")
                try {
                    if (append) raf.seek(existing) else raf.setLength(0)
                    var windowAt = System.currentTimeMillis()
                    var windowBytes = 0L
                    var lastPercent = -1
                    var lastSpeed = 0L

                    resp.body?.byteStream()?.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive() // 响应取消
                            val n = input.read(buf)
                            if (n < 0) break
                            raf.write(buf, 0, n)
                            written += n
                            windowBytes += n

                            val percent = if (total > 0) ((written * 100) / total).toInt().coerceIn(0, 100) else 0
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(DownloadProgress(percent, lastSpeed, source.label, written, total, append))
                            }
                            if (now - windowAt >= SPEED_WINDOW_MS) {
                                val speed = windowBytes * 1000 / (now - windowAt).coerceAtLeast(1)
                                lastSpeed = speed
                                onProgress(DownloadProgress(percent, speed, source.label, written, total, append))
                                val hasFallback = index < count - 1
                                val unfinished = total <= 0 || written < total
                                if (hasFallback && unfinished && speed < MIN_SPEED_BPS) {
                                    return@withContext TryResult.Switch("当前源过慢（${speed / 1024} KB/s）")
                                }
                                windowAt = now
                                windowBytes = 0
                            }
                        }
                    }
                } finally {
                    raf.close()
                }

                if (total > 0 && written < total) {
                    return@withContext TryResult.Switch("连接中断（$written / $total）")
                }
                TryResult.Done
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            TryResult.Switch("网络中断：${e.message ?: "IO 异常"}")
        }
    }

    private fun isComplete(file: File, expected: Long, sha256Hex: String): Boolean {
        if (!file.exists() || file.length() <= 0) return false
        if (expected > 0 && file.length() != expected) return false
        if (sha256Hex.isNotBlank() && !sha256Matches(file, sha256Hex)) return false
        return true
    }

    private fun finishPart(part: File, destination: File) {
        if (destination.exists()) destination.delete()
        if (!part.renameTo(destination)) {
            part.copyTo(destination, overwrite = true)
            part.delete()
        }
    }

    private fun sha256Matches(file: File, hex: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val expected = hex.removePrefix("sha256:").trim().lowercase()
        if (expected.length != 64) return true // 非法摘要当作未提供，避免误判
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) } == expected
    }

    /** 从 Asset 的 digest 或同名 .sha256 推导摘要（会发起网络请求，必须在 IO 线程调用）。 */
    suspend fun digestFor(asset: Asset, siblings: List<Asset>): String = withContext(Dispatchers.IO) {
        if (asset.digest.startsWith("sha256:", true)) return@withContext asset.digest
        val checksum = siblings.firstOrNull { it.name.equals(asset.name + ".sha256", true) }
            ?: return@withContext ""
        try {
            val req = Request.Builder().url(checksum.downloadUrl)
                .header("User-Agent", "GhReleaseBoost").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ""
                val text = resp.body?.string().orEmpty().trim().substringBefore(" ").trim()
                if (text.length == 64) "sha256:$text" else ""
            }
        } catch (e: Exception) {
            ""
        }
    }

    private data class Source(val label: String, val url: String)

    companion object {
        private const val PROBE_BYTES = 48L * 1024
        private const val MIN_PROBE_BYTES = 8L * 1024
        private const val SPEED_WINDOW_MS = 8_000L
        private const val MIN_SPEED_BPS = 12L * 1024
    }
}
