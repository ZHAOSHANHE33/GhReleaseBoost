package com.whale.releaseboost.data

import android.content.Context
import com.whale.releaseboost.service.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 清理下载引擎遗留的临时/残留文件。保留公共目录里已发布的文件不动。 */
object CacheCleaner {
    data class Result(val files: Int, val bytes: Long, val cacheFiles: Int)

    suspend fun clean(context: Context): Result = withContext(Dispatchers.IO) {
        var files = 0
        var bytes = 0L
        // 有任务在下载时，.part 分片还在被写入，不能删。
        val downloading = DownloadService.active.value
        // 私有目录下的 .part 残留和未发布成品；updates 目录整体可清（自更新用完即可）。
        for (dirName in listOf("downloads", "updates")) {
            val dir = File(context.filesDir, dirName)
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                if (downloading && f.name.endsWith(".part")) return@forEach
                bytes += f.length()
                if (f.delete()) files++
            }
        }
        // API 缓存也计入
        var cacheFiles = 0
        val cache = File(context.filesDir, "release-cache.json")
        if (cache.exists()) {
            bytes += cache.length()
            if (cache.delete()) cacheFiles++
        }
        // 缓存目录下其它 json
        context.filesDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { f ->
            bytes += f.length()
            if (f.delete()) cacheFiles++
        }
        Result(files, bytes, cacheFiles)
    }

    suspend fun size(context: Context): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var count = 0
        var bytes = 0L
        for (dirName in listOf("downloads", "updates")) {
            File(context.filesDir, dirName).listFiles()?.forEach { f ->
                if (f.isFile) { count++; bytes += f.length() }
            }
        }
        File(context.filesDir, "release-cache.json").takeIf { it.exists() }?.let {
            count++; bytes += it.length()
        }
        count to bytes
    }
}
