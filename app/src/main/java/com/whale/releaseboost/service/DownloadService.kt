package com.whale.releaseboost.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.whale.releaseboost.MainActivity
import com.whale.releaseboost.R
import com.whale.releaseboost.data.DownloadEngine
import com.whale.releaseboost.data.DownloadProgress
import com.whale.releaseboost.data.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * 前台服务 + 通知栏实时进度（Android 15/16 的 live update 进度条）。
 * 下载放在服务里，退出 App 仍继续，通知栏常驻显示百分比、速度和当前源。
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL).orEmpty()
        val path = intent?.getStringExtra(EXTRA_PATH).orEmpty()
        val name = intent?.getStringExtra(EXTRA_NAME) ?: "download"
        val size = intent?.getLongExtra(EXTRA_SIZE, 0) ?: 0
        val sha = intent?.getStringExtra(EXTRA_SHA).orEmpty()
        val isUpdate = intent?.getBooleanExtra(EXTRA_IS_UPDATE, false) ?: false

        if (url.isBlank() || path.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification(name, 0, 0, "准备中", false))
        _progress.value = DownloadProgress(0, 0, "准备中", 0, size)

        scope.launch {
            val engine = DownloadEngine(applicationContext)
            val result = engine.download(url, File(path), size, sha) { p ->
                _progress.value = p
                nm.notify(NOTIFICATION_ID, buildNotification(
                    name, p.percent, p.bytesPerSecond, p.source, true,
                ))
            }
            when (result) {
                is Outcome.Success -> {
                    _finished.value = result.data.absolutePath to isUpdate
                    nm.notify(NOTIFICATION_ID, buildNotification(name, 100, 0, "下载完成，点击安装", false))
                }
                is Outcome.Error -> {
                    _error.value = result.message
                    nm.notify(NOTIFICATION_ID, buildNotification(name, -1, 0, "下载失败：${result.message}", false))
                }
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(
        name: String,
        percent: Int,
        speed: Long,
        source: String,
        ongoing: Boolean,
    ): android.app.Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
        )
        val title = if (percent < 0) "下载失败" else if (percent >= 100) "下载完成 · $name" else "下载中 · $name"
        val text = buildString {
            if (percent in 0..100) append("$percent%  ")
            if (speed > 0) append("${speed / 1024} KB/s  ")
            append(source)
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (percent in 0..100) builder.setProgress(100, percent, false)
        return builder.build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "下载进度", NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Release 下载的实时进度" }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "download_progress"
        private const val NOTIFICATION_ID = 1001
        private const val EXTRA_URL = "url"
        private const val EXTRA_PATH = "path"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_SHA = "sha"
        private const val EXTRA_IS_UPDATE = "is_update"

        private val _progress = MutableStateFlow(DownloadProgress(0, 0, "", 0, 0))
        val progress: StateFlow<DownloadProgress> = _progress
        private val _finished = MutableStateFlow<Pair<String, Boolean>?>(null)
        val finished: StateFlow<Pair<String, Boolean>?> = _finished
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error

        var instance: DownloadService? = null
            private set

        fun start(
            context: Context, url: String, destination: File, name: String,
            size: Long = 0, sha256: String = "", isUpdate: Boolean = false,
        ) {
            val intent = Intent(context, DownloadService::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_PATH, destination.absolutePath)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_SIZE, size)
                putExtra(EXTRA_SHA, sha256)
                putExtra(EXTRA_IS_UPDATE, isUpdate)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun clearEvents() {
            _finished.value = null
            _error.value = null
        }
    }
}
