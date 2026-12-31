package com.whale.releaseboost.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 收藏的仓库。lastVersion 是「上次下载」的版本，latestVersion 是最近一次「查更新」看到的最新版本。 */
@Serializable
data class FavoriteRepo(
    val owner: String,
    val repo: String,
    val lastVersion: String = "",
    val lastCheck: Long = 0L,
    val latestVersion: String = "",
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
        // 刚收藏还没查过更新：lastCheck 保持 0，卡片显示「待检查」而不是「暂无版本」。
        else current.add(0, FavoriteRepo(owner, repo, lastVersion))
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
        return idx < 0
    }

    fun removeFavorite(owner: String, repo: String) {
        val current = favorites().filterNot { it.owner.equals(owner, true) && it.repo.equals(repo, true) }
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
    }

    /** 「查更新」看到的最新版本：只更新 latestVersion，不动「上次下载」的 lastVersion。 */
    fun updateFavoriteVersion(owner: String, repo: String, version: String) {
        val current = favorites().map {
            if (it.owner.equals(owner, true) && it.repo.equals(repo, true))
                it.copy(latestVersion = version, lastCheck = System.currentTimeMillis())
            else it
        }
        prefs.edit().putString("favorites", json.encodeToString(current)).apply()
    }

    /** 下载了收藏仓库的某个版本：更新「上次下载」；已同步到最新时把 latestVersion 对齐，避免显示「暂无版本」。 */
    fun markFavoriteDownloaded(owner: String, repo: String, version: String) {
        val v = version.removePrefix("v").removePrefix("V")
        if (v.isBlank()) return
        val current = favorites().map {
            if (it.owner.equals(owner, true) && it.repo.equals(repo, true))
                it.copy(
                    lastVersion = v,
                    latestVersion = if (it.latestVersion.isBlank() || it.latestVersion == v) v else it.latestVersion,
                    lastCheck = System.currentTimeMillis(),
                )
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

    /** 删除单条历史：用 time + name 精确匹配（同一时刻下载多个文件时 name 不同）。 */
    fun removeHistory(entry: HistoryEntry) {
        val current = history().filterNot {
            it.time == entry.time && it.name == entry.name && it.owner.equals(entry.owner, true) && it.repo.equals(entry.repo, true)
        }
        prefs.edit().putString("history", json.encodeToString(current)).apply()
    }

    fun clearHistory() { prefs.edit().remove("history").apply() }

    // ---------- Token 校验 ----------
    /** 可访问仓库：fullName 为 owner/repo，private 标记是否私有。 */
    data class TokenRepo(val fullName: String, val private: Boolean)

    /**
     * Token 可访问的「私有仓库」白名单。校验成功后写入，Token 变更时清空。
     * 下载时只有命中白名单才走鉴权直连；公开仓库即使填了 Token 也走多源加速。
     * 这样从源头避免「填了 Token 就全部不走加速」的问题。
     */
    fun savePrivateRepos(repos: List<TokenRepo>) {
        val names = repos.filter { it.private }.map { it.fullName.lowercase() }
        prefs.edit().putString("private_repos", json.encodeToString(names)).apply()
    }

    fun isPrivateRepo(owner: String, repo: String): Boolean {
        if (owner.isBlank() || repo.isBlank()) return false
        val names = runCatching {
            json.decodeFromString<List<String>>(prefs.getString("private_repos", "[]")!!)
        }.getOrDefault(emptyList())
        return "$owner/$repo".lowercase() in names
    }

    fun clearPrivateRepos() { prefs.edit().remove("private_repos").apply() }

    data class TokenInfo(
        val login: String,
        val repos: List<TokenRepo>,
        /** Classic Token 的 scope 列表（来自 X-OAuth-Scopes）；细粒度 Token 为空。 */
        val scopes: String,
        val error: String?,
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 直连 api.github.com 校验 token，列出可访问仓库（含私有）。凭据绝不走镜像。 */
    suspend fun verifyToken(token: String): TokenInfo = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext TokenInfo("", emptyList(), "", "请先填写 Token")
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
                    return@withContext TokenInfo("", emptyList(), "", "Token 无效或过期（HTTP ${resp.code}）")
                }
                // 只在直连 api.github.com 读取 scope；凭据绝不经过镜像。
                val scopes = resp.header("X-OAuth-Scopes").orEmpty()
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                val login = obj?.get("login")?.jsonPrimitive?.content.orEmpty()
                val repos = mutableListOf<TokenRepo>()
                var page = 1
                while (page <= 10) {
                    val repoReq = auth("user/repos?per_page=100&page=$page&sort=updated")
                    http.newCall(repoReq).execute().use { r ->
                        if (!r.isSuccessful) return@withContext TokenInfo(login, repos, scopes, "读取仓库列表失败（HTTP ${r.code}）")
                        val arr = json.parseToJsonElement(r.body?.string().orEmpty()).jsonArray
                        if (arr.isEmpty()) return@withContext TokenInfo(login, repos, scopes, null)
                        arr.forEach { el ->
                            val full = el.jsonObject["full_name"]?.jsonPrimitive?.content.orEmpty()
                            val priv = el.jsonObject["private"]?.jsonPrimitive?.content == "true"
                            if (full.isNotBlank()) repos.add(TokenRepo(full, priv))
                        }
                        if (arr.size < 100) return@withContext TokenInfo(login, repos, scopes, null)
                    }
                    page++
                }
                TokenInfo(login, repos, scopes, null)
            }
        } catch (e: Exception) {
            TokenInfo("", emptyList(), "", "校验失败：${e.message ?: "网络错误"}")
        }
    }
}
