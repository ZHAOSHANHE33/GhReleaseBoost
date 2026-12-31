package com.whale.releaseboost.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 查询 Release：优先 GitHub API，失败/限流时退回网页端点（releases.atom +
 * expanded_assets），后者不消耗 API 额度。结果缓存 10 分钟。
 */
class ReleaseRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val cacheFile: File get() = File(context.filesDir, "release-cache.json")
    private val tokenPrefs by lazy { context.getSharedPreferences("gh_auth", Context.MODE_PRIVATE) }

    var token: String
        get() = tokenPrefs.getString("token", "").orEmpty()
        set(value) = tokenPrefs.edit().putString("token", value.trim()).apply()

    suspend fun releases(owner: String, repo: String, force: Boolean = false): Outcome<List<Release>> =
        withContext(Dispatchers.IO) {
            val cached = readCache(owner, repo)
            if (!force && cached != null && System.currentTimeMillis() - cached.fetchedAt < CACHE_TTL_MS) {
                return@withContext Outcome.Success(cached.releases.map { it.toRelease() })
            }

            val fromApi = fetchFromApi(owner, repo)
            if (fromApi is Outcome.Success) {
                writeCache(owner, repo, fromApi.data.map { it.toDto() })
                return@withContext fromApi
            }
            val apiError = (fromApi as Outcome.Error).message

            val fromWeb = fetchFromWeb(owner, repo)
            if (fromWeb is Outcome.Success) {
                writeCache(owner, repo, fromWeb.data.map { it.toDto() })
                return@withContext fromWeb
            }

            // 只有非强制刷新才在失败时退回旧缓存；手动刷新/查更新失败要明确报错，不能拿旧数据装「已是最新」。
            if (!force && cached != null && cached.releases.isNotEmpty()) {
                return@withContext Outcome.Success(cached.releases.map { it.toRelease() })
            }
            Outcome.Error("$apiError；网页端点也失败：${(fromWeb as Outcome.Error).message}")
        }

    private fun fetchFromApi(owner: String, repo: String): Outcome<List<Release>> {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo/releases?per_page=30")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "GhReleaseBoost")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Outcome.Error(describeHttpError(response.code, response.header("X-RateLimit-Reset")))
                }
                val body = response.body?.string().orEmpty()
                val arr = json.parseToJsonElement(body).jsonArray
                val releases = arr.mapNotNull { element -> parseApiRelease(element.jsonObject) }
                Outcome.Success(releases)
            }
        } catch (e: Exception) {
            Outcome.Error("API 请求失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun parseApiRelease(o: JsonObject): Release? {
        val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: return null
        val assets = (o["assets"] as? JsonArray).orEmpty().mapNotNull { a ->
            val ao = a as? JsonObject ?: return@mapNotNull null
            val name = ao["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: return@mapNotNull null
            Asset(
                name = name,
                size = ao["size"]?.jsonPrimitive?.longOrNull ?: 0,
                downloadUrl = ao["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                digest = ao["digest"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadCount = ao["download_count"]?.jsonPrimitive?.longOrNull ?: 0,
                id = ao["id"]?.jsonPrimitive?.longOrNull ?: 0,
            )
        }
        return Release(
            tag = tag,
            versionName = tag.removePrefix("v").removePrefix("V"),
            title = o["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { tag } ?: tag,
            notes = o["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            pageUrl = o["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            publishedAt = o["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            prerelease = o["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false,
            assets = assets,
        )
    }

    /** atom 不占 API 额度：版本列表和正文来自 releases.atom，资产来自 expanded_assets。 */
    private fun fetchFromWeb(owner: String, repo: String): Outcome<List<Release>> {
        val atom = try {
            val req = Request.Builder()
                .url("https://github.com/$owner/$repo/releases.atom")
                .header("User-Agent", "GhReleaseBoost")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return Outcome.Error("atom HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        } catch (e: Exception) {
            return Outcome.Error("atom 失败：${e.message ?: e.javaClass.simpleName}")
        }
        val entries = parseAtom(atom)
        if (entries.isEmpty()) return Outcome.Error("atom 里没有 Release")

        val releases = entries.map { entry ->
            Release(
                tag = entry.tag,
                versionName = entry.tag.removePrefix("v").removePrefix("V"),
                title = entry.title,
                notes = entry.notes,
                pageUrl = "https://github.com/$owner/$repo/releases/tag/${entry.tag}",
                publishedAt = entry.updated,
                prerelease = false,
                assets = fetchExpandedAssets(owner, repo, entry.tag),
            )
        }
        return Outcome.Success(releases)
    }

    private fun fetchExpandedAssets(owner: String, repo: String, tag: String): List<Asset> {
        val req = Request.Builder()
            .url("https://github.com/$owner/$repo/releases/expanded_assets/${java.net.URLEncoder.encode(tag, "UTF-8")}")
            .header("User-Agent", "GhReleaseBoost")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                val pattern = Regex("/$owner/$repo/releases/download/([^/]+)/([^\"?#<]+)")
                pattern.findAll(html).map { m ->
                    val name = java.net.URLDecoder.decode(m.groupValues[2], "UTF-8")
                    Asset(
                        name = name,
                        size = 0,
                        downloadUrl = "https://github.com/$owner/$repo/releases/download/${m.groupValues[1]}/${
                            java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
                        }",
                    )
                }.toList().distinctBy { it.name }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private data class AtomEntry(val tag: String, val title: String, val notes: String, val updated: String)

    private fun parseAtom(xml: String): List<AtomEntry> {
        val out = mutableListOf<AtomEntry>()
        val entryRegex = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        for (match in entryRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val href = Regex("<link[^>]*href=\"([^\"]+)\"[^>]*/>")
                .find(block)?.groupValues?.get(1)
                ?: Regex("<link[^>]*href=\"([^\"]+)\"")
                    .find(block)?.groupValues?.get(1)
                    .orEmpty()
            val tag = href.trim().substringAfterLast("/")
            if (tag.isBlank()) continue
            val title = unescapeXml(
                Regex("<title[^>]*>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                    .find(block)?.groupValues?.get(1).orEmpty()
            )
            val content = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1).orEmpty()
            val notes = stripHtml(unescapeXml(content))
            val updated = Regex("<updated>(.*?)</updated>").find(block)?.groupValues?.get(1).orEmpty()
            out += AtomEntry(tag, title, notes, updated)
        }
        return out
    }

    private fun unescapeXml(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&amp;", "&")

    private fun stripHtml(s: String): String = s
        .replace(Regex("<[^>]+>"), "")
        .lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private fun describeHttpError(code: Int, reset: String?): String = when (code) {
        403, 429 -> {
            val resetAt = reset?.toLongOrNull()?.times(1000) ?: 0
            val time = if (resetAt > System.currentTimeMillis())
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(resetAt)) else "稍后"
            "GitHub 接口额度已用完，$time 后可重试（也可在设置里填 Token）"
        }
        404 -> "仓库或 Releases 不存在"
        else -> "API HTTP $code"
    }

    private fun readCache(owner: String, repo: String): ReleaseCache? = runCatching {
        if (!cacheFile.exists()) return null
        val c = json.decodeFromString<ReleaseCache>(cacheFile.readText())
        if (c.owner.equals(owner, true) && c.repo.equals(repo, true)) c else null
    }.getOrNull()

    private fun writeCache(owner: String, repo: String, releases: List<ReleaseDto>) {
        runCatching {
            cacheFile.writeText(json.encodeToString(ReleaseCache(
                fetchedAt = System.currentTimeMillis(), owner = owner, repo = repo, releases = releases
            )))
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
    }
}
