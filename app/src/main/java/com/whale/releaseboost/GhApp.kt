package com.whale.releaseboost

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 应用入口：唯一职责是捕获崩溃并把堆栈写到公共 Download 目录，
 * 方便在没有 adb 的设备上排查闪退（文件管理器 Download/ 下可见）。
 * 这里不初始化任何 COUI —— COUI 组件走库自身原生预设即可。
 */
class GhApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashLog(thread, throwable) }
            // 保留系统默认处理（弹出"应用已停止"），行为与平时一致
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashLog(thread: Thread, throwable: Throwable) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())
        val fileName = "GhReleaseBoost-crash-$stamp.txt"
        val header = buildString {
            append("GhReleaseBoost 崩溃日志\n")
            append("时间: ").append(stamp).append('\n')
            append("设备: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("系统: Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("线程: ").append(thread.name).append('\n')
            append("版本: ").append(BuildConfig.VERSION_NAME).append('\n')
            append("────────────────────────\n")
        }
        val text = header + throwable.stackTraceToString()

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            contentResolver.update(uri, done, null, null)
        }
    }
}
