package com.whale.releaseboost.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class MirrorEntry(val label: String, val prefix: String)

@Serializable
data class MirrorConfig(
    val version: Int = 0,
    val updatedAt: String = "",
    val mirrors: List<MirrorEntry> = emptyList(),
)

/**
 * 镜像列表与健康状态：
 * - 远程列表 mirrors.json 每天由 GitHub Actions 巡检更新，App 启动时异步刷新、本地缓存；
 * - 拉不到远程就用上次缓存，再不行用 APK 内置列表；
 * - 探测失败的镜像 10 分钟内不再重复测速，但保留在队尾兜底。
 */
object MirrorRepository {
    const val DIRECT_LABEL = "GitHub 直连"
    private const val PREFS = "mirror_store"
    private const val KEY_JSON = "config_json"
    private const val KEY_FETCHED_AT = "fetched_at"
    private const val KEY_VERSION = "version"
    private const val KEY_DEAD_PREFIX = "dead_"
    private const val REFRESH_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val DEAD_TTL_MS = 10 * 60 * 1000L

    private const val RAW_URL = "https://raw.githubusercontent.com/ZHAOSHANHE33/GhReleaseBoost/main/mirrors.json"
    private const val JSDELIVR_URL = "https://cdn.jsdelivr.net/gh/ZHAOSHANHE33/GhReleaseBoost@main/mirrors.json"

    /** APK 内置兜底：远程列表与缓存都不可用时的最后保障（2026-12-31 实测存活）。 */
    val BUILTIN_MIRRORS = listOf(
        MirrorEntry("gh-proxy.com", "https://gh-proxy.com/"),
        MirrorEntry("ghproxy.net", "https://ghproxy.net/"),
        MirrorEntry("gh.catmak.name", "https://gh.catmak.name/"),
        MirrorEntry("ghproxy.xzhouqd.com", "https://ghproxy.xzhouqd.com/"),
        MirrorEntry("hub.ddayh.com", "https://hub.ddayh.com/"),
        MirrorEntry("gh.idayer.com", "https://gh.idayer.com/"),
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val fetchClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentMirrors(context: Context): List<Pair<String, String>> {
        val raw = prefs(context).getString(KEY_JSON, null)
        val parsed = raw?.let { runCatching { json.decodeFromString<MirrorConfig>(it) }.getOrNull() }
        val cached = parsed?.mirrors?.filter {
            it.label.isNotBlank() && it.prefix.startsWith("http") && it.prefix.length > 8
        }
        val source = if (!cached.isNullOrEmpty()) cached else BUILTIN_MIRRORS
        return source.map { it.label to ensureSlash(it.prefix) }
    }

    /** 启动时异步刷新远程镜像列表；6 小时内不重复请求，失败静默保留旧缓存。 */
    suspend fun refreshIfStale(context: Context) = withContext(Dispatchers.IO) {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        if (now - p.getLong(KEY_FETCHED_AT, 0L) < REFRESH_INTERVAL_MS) return@withContext
        val cachedVersion = p.getInt(KEY_VERSION, 0)
        val urls = buildList {
            add(RAW_URL)
            add(JSDELIVR_URL)
            // 已有镜像前缀也能代理 raw.githubusercontent 链接，远程拉不到时兜底
            currentMirrors(context).take(2).forEach { (_, prefix) -> add(prefix + RAW_URL) }
        }
        for (url in urls) {
            val body = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "GhReleaseBoost")
                    .build()
                fetchClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull() ?: continue
            val parsed = runCatching { json.decodeFromString<MirrorConfig>(body) }.getOrNull() ?: continue
            val valid = parsed.mirrors.mapNotNull { e ->
                val prefix = ensureSlash(e.prefix.trim())
                if (!prefix.startsWith("http") || prefix.length <= 8) return@mapNotNull null
                val label = e.label.trim().ifBlank {
                    prefix.removePrefix("https://").removePrefix("http://").substringBefore("/")
                }
                MirrorEntry(label, prefix)
            }
            if (valid.isEmpty()) continue
            // 版本号不倒退；相同版本也刷新 fetchedAt，避免每次启动都重新请求。
            if (parsed.version > 0 && parsed.version < cachedVersion) continue
            p.edit()
                .putString(KEY_JSON, json.encodeToString(MirrorConfig(parsed.version, parsed.updatedAt, valid)))
                .putInt(KEY_VERSION, parsed.version)
                .putLong(KEY_FETCHED_AT, now)
                .apply()
            return@withContext
        }
        // 全部源都拉不到：也记下时间，避免每次启动都白等几个 6 秒超时。
        p.edit().putLong(KEY_FETCHED_AT, now).apply()
    }

    fun isDead(context: Context, label: String): Boolean {
        if (label == DIRECT_LABEL) return false
        return prefs(context).getLong(KEY_DEAD_PREFIX + label, 0L) > System.currentTimeMillis()
    }

    fun markDead(context: Context, label: String) {
        if (label == DIRECT_LABEL) return
        prefs(context).edit()
            .putLong(KEY_DEAD_PREFIX + label, System.currentTimeMillis() + DEAD_TTL_MS)
            .apply()
    }

    fun clearDead(context: Context, label: String) {
        if (label == DIRECT_LABEL) return
        prefs(context).edit().remove(KEY_DEAD_PREFIX + label).apply()
    }

    private fun ensureSlash(prefix: String): String = if (prefix.endsWith("/")) prefix else "$prefix/"
}
