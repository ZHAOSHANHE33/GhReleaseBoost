package com.whale.releaseboost.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** 公共下载目录里的一个文件（系统文件管理器可见）。 */
data class PublicDownload(
    val uri: Uri,
    val name: String,
    val size: Long,
    /** 文件生成/最后修改时间，毫秒级 Unix 时间戳（与 HistoryEntry.time 一致）。 */
    val lastModified: Long,
    val fromUpdate: Boolean,
)

/**
 * 把下载成品发布到公共 Download/GhReleaseBoost，使系统文件管理器、电脑传文件都能看到。
 * Android 10+ 分区存储下必须通过 MediaStore 写入，应用对自己创建的文件无需任何存储权限。
 */
object PublicDownloads {

    const val SUBDIR = "GhReleaseBoost"
    val RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/$SUBDIR"

    private const val MARK = "GhReleaseBoost"
    private const val MARK_UPDATE = "GhReleaseBoost/update"

    private val COL_ID = MediaStore.MediaColumns._ID
    private val COL_NAME = MediaStore.MediaColumns.DISPLAY_NAME
    private val COL_SIZE = MediaStore.MediaColumns.SIZE
    private val COL_DATE = MediaStore.MediaColumns.DATE_MODIFIED
    private const val COL_DESC = "description"
    private val COL_RELPATH = MediaStore.MediaColumns.RELATIVE_PATH
    private val COL_MIME = MediaStore.MediaColumns.MIME_TYPE
    private val COL_PENDING = MediaStore.MediaColumns.IS_PENDING

    /**
     * 把私有目录里下载完成的文件复制发布到公共目录，返回 MediaStore Uri。
     * 同名文件先删再插，避免重复下载在下载目录里堆出一堆 (1)(2)。
     */
    fun publish(context: Context, source: File, isUpdate: Boolean): Uri? {
        if (!source.exists()) return null
        findByName(context, source.name)?.let { context.contentResolver.delete(it.uri, null, null) }

        val cr = context.contentResolver
        val values = ContentValues().apply {
            put(COL_NAME, source.name)
            put(COL_MIME, mimeFor(source.name))
            put(COL_RELPATH, RELATIVE_PATH)
            put(COL_DESC, if (isUpdate) MARK_UPDATE else MARK)
            put(COL_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            cr.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw java.io.IOException("无法打开输出流")
            // DATE_MODIFIED 是秒级时间戳；显式写当前秒，确保下载管理显示的是文件生成时刻。
            val done = ContentValues().apply {
                put(COL_PENDING, 0)
                put(COL_DATE, System.currentTimeMillis() / 1000)
            }
            cr.update(uri, done, null, null)
            uri
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            null
        }
    }

    /** 按文件名查一个已发布的文件；size>0 时还要求大小一致。 */
    fun find(context: Context, name: String, size: Long = 0): PublicDownload? =
        list(context).firstOrNull { it.name == name && (size <= 0 || it.size == size) }

    private fun findByName(context: Context, name: String): PublicDownload? = find(context, name, 0)

    fun list(context: Context): List<PublicDownload> {
        val projection = arrayOf(COL_ID, COL_NAME, COL_SIZE, COL_DATE, COL_DESC)
        // 只查本 App 打过标记的文件，避免混入用户手动放进该文件夹的其它文件。
        val selection = "$COL_DESC LIKE ?"
        val args = arrayOf("$MARK%")
        val out = mutableListOf<PublicDownload>()
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            "$COL_DATE DESC",
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(COL_ID)
            val iName = c.getColumnIndexOrThrow(COL_NAME)
            val iSize = c.getColumnIndexOrThrow(COL_SIZE)
            val iDate = c.getColumnIndexOrThrow(COL_DATE)
            val iDesc = c.getColumnIndex(COL_DESC)
            while (c.moveToNext()) {
                out += PublicDownload(
                    uri = Uri.withAppendedPath(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        c.getString(iId),
                    ),
                    name = c.getString(iName) ?: "download",
                    size = c.getLong(iSize),
                    // MediaStore 的 DATE_MODIFIED 是秒，转毫秒后才能直接交给 java.util.Date 格式化。
                    lastModified = c.getLong(iDate) * 1000L,
                    fromUpdate = iDesc >= 0 && c.getString(iDesc) == MARK_UPDATE,
                )
            }
        }
        return out
    }

    fun delete(context: Context, item: PublicDownload): Boolean = runCatching {
        context.contentResolver.delete(item.uri, null, null) > 0
    }.getOrDefault(false)

    fun clearAll(context: Context): Int {
        var count = 0
        list(context).forEach { if (delete(context, it)) count++ }
        return count
    }

    private fun mimeFor(name: String): String = when {
        name.endsWith(".apk", true) -> "application/vnd.android.package-archive"
        name.endsWith(".zip", true) -> "application/zip"
        name.endsWith(".tar.gz", true) -> "application/gzip"
        else -> "application/octet-stream"
    }
}
