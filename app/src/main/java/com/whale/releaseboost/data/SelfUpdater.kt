package com.whale.releaseboost.data

import android.content.Context
import com.whale.releaseboost.BuildConfig
import java.io.File

/** 自更新：查自己仓库的 Release，挑 APK，交给下载引擎，全程复用同一套逻辑。 */
class SelfUpdater(private val context: Context) {
    private val repo = ReleaseRepository(context)
    private val parts = BuildConfig.UPDATE_REPO.split("/").takeIf { it.size == 2 }

    suspend fun checkLatest(): Outcome<Pair<Release, Asset>?> {
        val (owner, name) = parts ?: return Outcome.Error("自更新仓库未配置")
        return when (val result = repo.releases(owner, name)) {
            is Outcome.Error -> Outcome.Error(result.message)
            is Outcome.Success -> {
                val latest = result.data.firstOrNull { !it.prerelease }
                    ?: result.data.firstOrNull()
                if (latest == null) {
                    Outcome.Success(null)
                } else {
                    val apk = pickApk(latest.assets)
                    if (apk == null) Outcome.Error("最新 Release 里没有 APK 资产")
                    else Outcome.Success(latest to apk)
                }
            }
        }
    }

    fun isNewer(remote: String): Boolean = compareVersions(remote, BuildConfig.VERSION_NAME) > 0

    fun downloadDir(): File = File(context.filesDir, "updates").apply { mkdirs() }

    private fun pickApk(assets: List<Asset>): Asset? =
        assets.filter { it.name.endsWith(".apk", true) }
            .let { apks ->
                val abi = when {
                    android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a") -> "arm64"
                    android.os.Build.SUPPORTED_ABIS.contains("x86_64") -> "x86_64"
                    else -> null
                }
                apks.firstOrNull { abi != null && it.name.contains(abi, true) } ?: apks.firstOrNull()
            }

    companion object {
        fun compareVersions(lhs: String, rhs: String): Int {
            fun parts(s: String) = s.trim().removePrefix("v").removePrefix("V")
                .takeWhile { it.isDigit() || it == '.' }
                .split('.').map { it.toIntOrNull() ?: 0 }
            val a = parts(lhs); val b = parts(rhs)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
                if (x != y) return x.compareTo(y)
            }
            return 0
        }
    }
}
