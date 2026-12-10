package com.whale.releaseboost.data

import android.os.Build

/** 资产推荐标签：给 Release 里的多个安装包排队、打标。 */
enum class AssetTag {
    RECOMMENDED, // 命中本机首选 ABI
    UNIVERSAL,   // 通用包
    UNKNOWN,     // 文件名无 ABI 关键词，无法判断
    OTHER_APK,   // 其它架构的 APK
    NON_APK,     // 非安装包
}

data class RankedAsset(val asset: Asset, val tag: AssetTag)

object AssetRanker {
    /** 本机首选 ABI，归一化到常见写法。 */
    private val devicePreferred: String
        get() = normalize(Build.SUPPORTED_ABIS.firstOrNull().orEmpty())

    private fun normalize(abi: String): String = when {
        abi.startsWith("arm64", true) -> "arm64-v8a"
        abi.startsWith("x86_64", true) || abi.startsWith("amd64", true) -> "x86_64"
        abi.startsWith("armeabi", true) || abi.startsWith("armv7", true) -> "armeabi-v7a"
        abi.startsWith("x86", true) || abi.startsWith("i386", true) -> "x86"
        else -> abi
    }

    /** 从文件名推断 ABI 类别；无法判断返回 null。 */
    private fun abiOf(name: String): String? {
        val n = name.lowercase()
        return when {
            Regex("arm64[-_]?v8a|aarch64|arm64").containsMatchIn(n) -> "arm64-v8a"
            Regex("x86[-_]?64|amd64").containsMatchIn(n) -> "x86_64"
            Regex("armeabi[-_]?v7a|armv7|armeabi").containsMatchIn(n) -> "armeabi-v7a"
            Regex("x86|i386").containsMatchIn(n) -> "x86"
            Regex("universal|noarch|\\ball\\b").containsMatchIn(n) -> "universal"
            else -> null
        }
    }

    private fun weight(tag: AssetTag) = when (tag) {
        AssetTag.RECOMMENDED -> 0
        AssetTag.UNIVERSAL -> 1
        AssetTag.UNKNOWN -> 2
        AssetTag.OTHER_APK -> 3
        AssetTag.NON_APK -> 4
    }

    /**
     * 排序并打标签：推荐 → 通用 → 不确定 → 其它架构 → 非安装包。
     * 只有多 APK 时才做 ABI 高亮；单一 APK 归为 UNKNOWN，不出现孤零零的"推荐"徽章。
     * 非 APK 文件照常保留，只打灰标签，不阻拦下载。
     */
    fun rank(assets: List<Asset>): List<RankedAsset> {
        val apkCount = assets.count { it.name.endsWith(".apk", true) }
        val many = apkCount > 1
        val preferred = devicePreferred
        return assets.map { asset ->
            val tag = when {
                !asset.name.endsWith(".apk", true) -> AssetTag.NON_APK
                !many -> AssetTag.UNKNOWN
                else -> when (val abi = abiOf(asset.name)) {
                    "universal" -> AssetTag.UNIVERSAL
                    null -> AssetTag.UNKNOWN
                    preferred -> AssetTag.RECOMMENDED
                    else -> AssetTag.OTHER_APK
                }
            }
            RankedAsset(asset, tag)
        }.sortedBy { weight(it.tag) }
    }

    /** 自更新复用：挑最合适的 APK（排序后第一个非非安装包）。 */
    fun pickBestApk(assets: List<Asset>): Asset? =
        rank(assets).firstOrNull { it.tag != AssetTag.NON_APK }?.asset
}
