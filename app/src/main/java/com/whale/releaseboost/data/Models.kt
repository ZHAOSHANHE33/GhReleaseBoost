package com.whale.releaseboost.data

import kotlinx.serialization.Serializable

/** 一个 Release，.reduce 到界面只需要这些字段。 */
data class Release(
    val tag: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val publishedAt: String,
    val prerelease: Boolean,
    val assets: List<Asset>,
)

data class Asset(
    val name: String,
    val size: Long,
    val downloadUrl: String,
    /** 形如 sha256:xxxx，可能为空。 */
    val digest: String = "",
    val downloadCount: Long = 0,
    /** GitHub API 的 asset id；私有仓库靠它换带鉴权的签名直链，网页端点拿不到则为 0。 */
    val id: Long = 0,
) {
    val sizeText: String
        get() = if (size <= 0) "" else String.format("%.1f MB", size / 1024.0 / 1024.0)
}

/** 下载进度。慢网下界面要看到速度和当前源，否则分不清是在走还是卡死。 */
data class DownloadProgress(
    val percent: Int,
    val bytesPerSecond: Long,
    val source: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val resumed: Boolean = false,
)

sealed interface Outcome<out T> {
    data class Success<T>(val data: T) : Outcome<T>
    data class Error(val message: String) : Outcome<Nothing>
}

/** 查询缓存快照（写入 app 私有目录）。 */
@Serializable
data class ReleaseCache(
    val fetchedAt: Long = 0,
    val owner: String = "",
    val repo: String = "",
    val releases: List<ReleaseDto> = emptyList(),
)

@Serializable
data class ReleaseDto(
    val tag: String = "",
    val title: String = "",
    val notes: String = "",
    val pageUrl: String = "",
    val publishedAt: String = "",
    val prerelease: Boolean = false,
    val assets: List<AssetDto> = emptyList(),
)

@Serializable
data class AssetDto(
    val name: String = "",
    val size: Long = 0,
    val downloadUrl: String = "",
    val digest: String = "",
    val downloadCount: Long = 0,
    val id: Long = 0,
)

fun ReleaseDto.toRelease() = Release(
    tag = tag,
    versionName = tag.removePrefix("v").removePrefix("V"),
    title = title.ifBlank { tag },
    notes = notes,
    pageUrl = pageUrl,
    publishedAt = publishedAt,
    prerelease = prerelease,
    assets = assets.map {
        Asset(it.name, it.size, it.downloadUrl, it.digest, it.downloadCount, it.id)
    },
)

fun Release.toDto() = ReleaseDto(
    tag, title, notes, pageUrl, publishedAt, prerelease,
    assets.map { AssetDto(it.name, it.size, it.downloadUrl, it.digest, it.downloadCount, it.id) },
)

fun parseRepoInput(input: String): Pair<String, String>? {
    val s = input.trim()
        .removePrefix("https://").removePrefix("http://").removeSuffix("/")
        .removeSuffix(".git")
    val parts = s.split("/").filter { it.isNotBlank() }
    val idx = parts.indexOfFirst { it == "github.com" || it == "www.github.com" }
    val ownerRepo: List<String> = when {
        idx >= 0 && parts.size >= idx + 3 -> listOf(parts[idx + 1], parts[idx + 2])
        parts.size == 2 && !s.contains(".") -> parts
        else -> return null
    }
    val owner = ownerRepo[0]
    val repo = ownerRepo[1].substringBefore("?").substringBefore("#")
    if (owner.isBlank() || repo.isBlank()) return null
    return owner to repo
}

/** 从任意文本（扫码/分享常带说明文字）里剥出第一个 GitHub 链接。 */
fun extractGithubUrl(text: String): String =
    Regex("https?://[^\\s]+github\\.com/[^\\s]+", RegexOption.IGNORE_CASE)
        .find(text)?.value ?: text.trim()

/** 从任意 release 链接里剥出 owner/repo 和可选 tag。 */
fun parseReleaseUrl(input: String): ParsedLink? {
    val s = input.trim()
    val pair = parseRepoInput(s) ?: return null
    val tag = Regex("/releases/(?:tag|download)/([^/?#]+)")
        .find(s)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }
    // 直接指向单个资产文件
    val asset = Regex("/releases/download/([^/]+)/([^?#]+)")
        .find(s)?.let { it.groupValues[1] to it.groupValues[2] }
    return ParsedLink(pair.first, pair.second, tag, asset?.second)
}

data class ParsedLink(
    val owner: String,
    val repo: String,
    val tag: String? = null,
    val assetName: String? = null,
)
