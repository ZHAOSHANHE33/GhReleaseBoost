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

/** 收藏的仓库。 */
@Serializable
data class FavoriteRepo(
    val owner: String,
    val repo: String,
    val lastVersion: String = "",
    val lastCheck: Long = 0L,
)

/** 一条下载历史。 */
@Serializable
data class HistoryEntry(
    val owner: String,
    val repo: String,
    val version: String,
    val name: String,
    val time: Long,
)

/** 收藏 / 下载历史 / Token 可访问仓库列表，SharedPreferences + kotlinx.serialization 持久化。 */
class RepoStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs by lazy { context.getSharedPreferences("repo_store", Context.MODE_PRIVATE) }

    // ---------- 收藏 ----------
    fun favorites(): List<FavoriteRepo> =
        runCatching { json.decodeFromString<List<FavoriteRepo>>(prefs.getString("favorites", "[]")!!) }
            .getOrDefault(emptyList())

    fun isFavorite(owner: String, repo: String): Boolean =
        favorites().any { it.owner.equals(owner, true) && it.repo.equals(repo, true) }

    fun toggleFavorite(owner: String, repo: String, lastVersion: String = ""): Boolean {
        if (owner.isBlank() || repo.isBlank()) return false
        val current = favorites().toMutableList()
        val idx = current.indexOfFirst { it.owner.equals(owner, true) && it.repo.equals(repo, true) }
        if (idx >= 0) current.removeAt(idx)
        else current.add(0, FavoriteRepo(owner, repo, lastVersion, System.currentTimeMillis()))
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
        return idx < 0
    }

    fun removeFavorite(owner: String, repo: String) {
        val current = favorites().filterNot { it.owner.equals(owner, true) && it.repo.equals(repo, true) }
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
    }

    fun updateFavoriteVersion(owner: String, repo: String, version: String) {
        val current = favorites().map {
            if (it.owner.equals(owner, true) && it.repo.equals(repo, true))
                it.copy(lastVersion = version, lastCheck = System.currentTimeMillis())
            else it
        }
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
    }

    // ---------- 下载历史 ----------
    fun history(): List<HistoryEntry> =
        runCatching { json.decodeFromString<List<HistoryEntry>>(prefs.getString("history", "[]")!!) }
            .getOrDefault(emptyList())

    fun addHistory(owner: String, repo: String, version: String, name: String) {
        if (owner.isBlank() || repo.isBlank()) return
        val entry = HistoryEntry(owner, repo, version, name, System.currentTimeMillis())
        val current = (listOf(entry) + history()).distinctBy { "${it.owner}/${it.repo}|${it.version}|${it.name}" }.take(100)
        prefs.edit().putString("history", json.encodeToString(current)).apply()
    }

    fun clearHistory() { prefs.edit().remove("history").apply() }

    // ---------- Token 校验 ----------
    data class TokenInfo(val login: String, val repos: List<String>, val error: String?)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 直连 api.github.com 校验 token，列出可访问仓库（含私有）。凭据绝不走镜像。 */
    suspend fun verifyToken(token: String): TokenInfo = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext TokenInfo("", emptyList(), "请先填写 Token")
        fun auth(code: String) = Request.Builder()
            .url("https://api.github.com/$code")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "GhReleaseBoost")
            .build()
        try {
            val userReq = auth("user")
            http.newCall(userReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext TokenInfo("", emptyList(), "Token 无效或过期（HTTP ${resp.code}）")
                }
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).kotlinx.serialization.json.jsonObject }
                    .getOrNull()
                val login = obj?.get("login")?.kotlinx.serialization.json.jsonPrimitive?.content.orEmpty()
                val repos = mutableListOf<String>()
                var page = 1
                while (page <= 5) {
                    val repoReq = auth("user/repos?per_page=100&page=$page&sort=updated")
                    http.newCall(repoReq).execute().use { r ->
                        if (!r.isSuccessful) return@withContext TokenInfo(login, repos, "读取仓库列表失败（HTTP ${r.code}）")
                        val arr = json.parseToJsonElement(r.body?.string().orEmpty()).kotlinx.serialization.json.jsonArray
                        if (arr.isEmpty()) return@withContext TokenInfo(login, repos, null)
                        arr.forEach { el ->
                            val full = el.kotlinx.serialization.json.jsonObject["full_name"]
                                ?.kotlinx.serialization.json.jsonPrimitive?.content.orEmpty()
                            val priv = el.kotlinx.serialization.json.jsonObject["private"]
                                ?.kotlinx.serialization.json.jsonPrimitive?.content
                            if (full.isNotBlank()) repos.add(full + if (priv == "true") " (私有)" else "")
                        }
                        if (arr.size < 100) return@withContext TokenInfo(login, repos, null)
                    }
                    page++
                }
                TokenInfo(login, repos, null)
            }
        } catch (e: Exception) {
            TokenInfo("", emptyList(), "校验失败：${e.message ?: "网络错误"}")
        }
    }
}
