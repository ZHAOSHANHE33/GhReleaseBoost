package com.whale.releaseboost.data

import android.content.Context
import java.io.File

/** 一个已下载完成的文件（扫描 App 私有下载目录得到）。 */
data class DownloadedFile(
    val file: File,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val fromUpdate: Boolean,
)

/** 扫描 / 删除 / 清空已下载文件。文件都在 App 私有目录，无需存储权限。 */
class DownloadedFiles(private val context: Context) {

    private val dirs: List<Pair<File, Boolean>>
        get() = listOf(
            File(context.filesDir, "downloads") to false,
            File(context.filesDir, "updates") to true,
        )

    fun list(): List<DownloadedFile> = dirs.flatMap { (dir, fromUpdate) ->
        (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && !it.name.endsWith(".part") }
            .map {
                DownloadedFile(
                    file = it,
                    name = it.name,
                    size = it.length(),
                    lastModified = it.lastModified(),
                    fromUpdate = fromUpdate,
                )
            }
    }.sortedByDescending { it.lastModified }

    fun delete(item: DownloadedFile): Boolean = runCatching {
        if (item.file.exists()) item.file.delete() else true
    }.getOrDefault(false)

    fun clearAll(): Int {
        var count = 0
        dirs.forEach { (dir, _) ->
            (dir.listFiles() ?: emptyArray()).forEach { f ->
                if (f.isFile && f.delete()) count++
            }
        }
        return count
    }

    fun totalSize(): Long = list().sumOf { it.size }
}
