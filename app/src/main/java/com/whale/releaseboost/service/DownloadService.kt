package com.whale.releaseboost.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.whale.releaseboost.MainActivity
import com.whale.releaseboost.R
import com.whale.releaseboost.data.DownloadEngine
import com.whale.releaseboost.data.DownloadProgress
import com.whale.releaseboost.data.Outcome
import com.whale.releaseboost.data.PublicDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 一次下载完成的结果：文件 Uri（公共 MediaStore 或回退的 FileProvider）+ 名称 + 是否更新包 + 完成时刻。 */
data class FinishedDownload(
    val uriString: String,
    val name: String,
    val isUpdate: Boolean,
    /** 完成时间戳：同名文件重复下载时用来保证每次完成事件都被界面重新处理。 */
    val at: Long = System.currentTimeMillis(),
)

/** 一个正在进行的下载任务快照，供界面展示多个并发进度卡片。 */
data class DownloadTaskInfo(
    val id: Int,
    val name: String,
    val progress: DownloadProgress,
    /** 是否为软件更新包：更新页只认自己的那个任务来展示进度。 */
    val isUpdate: Boolean = false,
)

/**
 * 前台服务 + 通知栏实时进度。支持多个下载任务并发：每个任务独立 Job、独立通知 ID、
 * 独立进度快照，互不干扰；任一任务结束不会取消其它任务。
 * - Android 15+：Notification.ProgressStyle 胶囊进度条
 * - Android 16+：requestPromotedOngoing 提升为系统 Live Update
 * - 低版本：传统 setProgress 进度条
 * 下载放在服务里，退出 App 仍继续。
 */
class DownloadService : Service() {

    // SupervisorJob：单个任务失败/取消不牵连其它任务。
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private val jobs = mutableMapOf<Int, Job>()
    private val parts = mutableMapOf<Int, File>()
    private var nextId = 1

    override fun onCreate() {
        super.onCreate()
        createChannel()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        parts.clear()
        _tasks.value = emptyList()
        _active.value = false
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
        // 私有仓库鉴权参数：只有 token + assetId 齐全时才走鉴权直连通道。
        val token = intent?.getStringExtra(EXTRA_TOKEN).orEmpty()
        val authOwner = intent?.getStringExtra(EXTRA_OWNER).orEmpty()
        val authRepo = intent?.getStringExtra(EXTRA_REPO).orEmpty()
        val assetId = intent?.getLongExtra(EXTRA_ASSET_ID, 0L) ?: 0L

        if (path.isBlank() || (url.isBlank() && !(token.isNotBlank() && assetId > 0))) {
            if (jobs.isEmpty()) stopSelf()
            return START_NOT_STICKY
        }

        val taskId = nextId++
        val notifId = NOTIFICATION_ID_BASE + taskId
        val partFile = File(path + ".part")
        parts[taskId] = partFile
        _active.value = true
        setTask(taskId, DownloadTaskInfo(taskId, name, DownloadProgress(0, 0, "准备中", 0, size), isUpdate))
        startForeground(notifId, buildNotification(name, 0, 0, "准备中", true))

        val job = scope.launch {
            try {
                val engine = DownloadEngine(applicationContext)
                // 是否走鉴权由 ViewModel 的「私有仓库白名单」决定，Service 只按传入参数执行：
                // - 白名单命中（私有包）→ 传了 token，直接鉴权直连，不浪费镜像测速的超时时间；
                // - 其余（公开包/自更新）→ 不传 token，走多源加速。凭据绝不拼进镜像 URL。
                val privateMode = token.isNotBlank() && assetId > 0 &&
                    authOwner.isNotBlank() && authRepo.isNotBlank()
                fun report(p: DownloadProgress) {
                    setTask(taskId, DownloadTaskInfo(taskId, name, p, isUpdate))
                    nm.notify(notifId, buildNotification(
                        name, p.percent, p.bytesPerSecond, p.source, true,
                    ))
                }
                val result = if (privateMode) {
                    engine.downloadPrivate(authOwner, authRepo, assetId, token, File(path), size, sha) { report(it) }
                } else {
                    engine.download(url, File(path), size, sha) { report(it) }
                }
                when (result) {
                    is Outcome.Success -> {
                        // 发布到公共 Download/GhReleaseBoost，让系统文件管理器可见；失败则保留私有文件。
                        // 复制成品是磁盘 IO：放到 IO 线程，避免在主线程复制大文件卡住界面甚至 ANR。
                        val targetUri: Uri = withContext(Dispatchers.IO) {
                            val publicUri = PublicDownloads.publish(applicationContext, result.data, isUpdate)
                            if (publicUri != null) {
                                result.data.delete()
                                publicUri
                            } else {
                                FileProvider.getUriForFile(
                                    applicationContext,
                                    "${packageName}.fileprovider",
                                    result.data,
                                )
                            }
                        }
                        _finished.value = FinishedDownload(targetUri.toString(), name, isUpdate)
                        nm.notify(notifId, buildNotification(name, 100, 0, "下载完成 · 已存入 Download/${PublicDownloads.SUBDIR}", false))
                    }
                    is Outcome.Error -> {
                        _error.value = result.message
                        nm.notify(notifId, buildNotification(name, -1, 0, "下载失败：${result.message}", false))
                    }
                }
            } catch (e: CancellationException) {
                // 用户取消：引擎在读取循环里检测到协程取消后抛出，清理临时分片。
                parts[taskId]?.delete()
                nm.notify(notifId, buildNotification(name, CANCELLED_PERCENT, 0, "已取消下载", false))
            } catch (e: Exception) {
                // 兜底：发布文件等非网络异常也要反馈给用户，不能把未捕获异常抛到主线程导致闪退。
                val msg = e.message ?: e.javaClass.simpleName
                _error.value = msg
                nm.notify(notifId, buildNotification(name, -1, 0, "下载失败：$msg", false))
            } finally {
                parts.remove(taskId)
                jobs.remove(taskId)
                removeTask(taskId)
                // 仅当没有任何任务在跑时才停止服务；否则其它任务继续。
                if (jobs.isEmpty()) {
                    _active.value = false
                    stopSelf()
                }
            }
        }
        jobs[taskId] = job
        return START_NOT_STICKY
    }

    private fun cancelTask(id: Int) {
        jobs[id]?.cancel()
    }

    private fun setTask(id: Int, info: DownloadTaskInfo) {
        _tasks.value = (_tasks.value.filterNot { it.id == id } + info).sortedBy { it.id }
    }

    private fun removeTask(id: Int) {
        _tasks.value = _tasks.value.filterNot { it.id == id }
    }

    private fun buildNotification(
        name: String,
        percent: Int,
        speed: Long,
        source: String,
        ongoing: Boolean,
    ): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
        )
        val title = when {
            percent == CANCELLED_PERCENT -> "已取消下载 · $name"
            percent < 0 -> "下载失败"
            percent >= 100 -> "下载完成 · $name"
            else -> "下载中 · $name"
        }
        val text = buildString {
            if (percent in 0..100) append("$percent%  ")
            if (speed > 0) append("${speed / 1024} KB/s  ")
            append(source)
        }
        // 下载进行中：ProgressStyle + 请求提升为系统 Live Update（Android 16 原生）。
        // ColorOS 流体云胶囊只渲染单色 smallIcon（用下载箭头），这是最稳的组合；
        // ProgressStyle 分段长度默认求和为 100，setProgress 直接传 0..100 即可。
        if (ongoing && percent in 0..100) {
            val progressStyle = Notification.ProgressStyle()
                .setProgress(percent.coerceIn(0, 100))
                .setStyledByProgress(false)
            val builder = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setStyle(progressStyle)
                // 状态栏胶囊上的短文案（≤7 字符显示全文）
                .setShortCriticalText("$percent%")
            // 关键：请求系统提升为 Live Update。platform Builder 用 extras 传这个布尔值。
            builder.extras.putBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING, true)
            return builder.build()
        }

        // 完成 / 失败 / 取消：普通通知，不请求提升。
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
        return builder.build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "下载进度（实时）", NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Release 下载的实时进度（Live Update）"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        // 换了新的 channel id，避免旧渠道的 IMPORTANCE_LOW 设置残留导致无法提升。
        private const val CHANNEL_ID = "download_progress_live"
        private const val NOTIFICATION_ID_BASE = 1000
        private const val CANCELLED_PERCENT = -2
        private const val EXTRA_URL = "url"
        private const val EXTRA_PATH = "path"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_SHA = "sha"
        private const val EXTRA_IS_UPDATE = "is_update"
        private const val EXTRA_TOKEN = "auth_token"
        private const val EXTRA_OWNER = "auth_owner"
        private const val EXTRA_REPO = "auth_repo"
        private const val EXTRA_ASSET_ID = "asset_id"

        private val _tasks = MutableStateFlow<List<DownloadTaskInfo>>(emptyList())
        val tasks: StateFlow<List<DownloadTaskInfo>> = _tasks
        private val _active = MutableStateFlow(false)
        val active: StateFlow<Boolean> = _active
        private val _finished = MutableStateFlow<FinishedDownload?>(null)
        val finished: StateFlow<FinishedDownload?> = _finished
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error

        var instance: DownloadService? = null
            private set

        fun start(
            context: Context, url: String, destination: File, name: String,
            size: Long = 0, sha256: String = "", isUpdate: Boolean = false,
            token: String = "", owner: String = "", repoName: String = "", assetId: Long = 0,
        ) {
            val intent = Intent(context, DownloadService::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_PATH, destination.absolutePath)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_SIZE, size)
                putExtra(EXTRA_SHA, sha256)
                putExtra(EXTRA_IS_UPDATE, isUpdate)
                putExtra(EXTRA_TOKEN, token)
                putExtra(EXTRA_OWNER, owner)
                putExtra(EXTRA_REPO, repoName)
                putExtra(EXTRA_ASSET_ID, assetId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** 请求取消某个下载任务；直接走服务实例，避免后台 startService 限制。 */
        fun cancel(context: Context, taskId: Int) {
            instance?.cancelTask(taskId)
        }

        fun clearEvents() {
            _finished.value = null
            _error.value = null
        }

        /** 只清掉失败事件，供界面弹完提示后调用，不影响完成事件。 */
        fun clearError() {
            _error.value = null
        }
    }
}
