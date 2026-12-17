package com.whale.releaseboost

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.itos.coui.theme.CouiTheme
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.theme.GhReleaseBoostTheme
import com.whale.releaseboost.ui.MainScreen
import com.whale.releaseboost.util.AppInstaller

class MainActivity : ComponentActivity() {

    private lateinit var vm: MainViewModel

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* 权限结果不需要特殊处理，下载/安装处会再次检查 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[MainViewModel::class.java]

        requestNeededPermissions()
        handleIncomingIntent(intent)

        setContent {
            // 与财联社电报一致：最外层用 CouiTheme 提供 COUI 组件（凝光底栏）的配色/暗色上下文，
            // 内层 GhReleaseBoostTheme 负责 Material 3 正文主题。两者职责不同，可安全叠加。
            CouiTheme {
                val mode by vm.themeMode.collectAsState()
                val dynamic by vm.dynamicColor.collectAsState()
                val finished by DownloadService.finished.collectAsState()

                GhReleaseBoostTheme(mode = mode, dynamicColor = dynamic) {
                    MainScreen(vm)
                }

                finished?.let { done ->
                    androidx.compose.runtime.LaunchedEffect(done.uriString) {
                        vm.refreshDownloads()
                        if (done.name.endsWith(".apk", true)) {
                            if (!AppInstaller.canInstall(this@MainActivity)) {
                                AppInstaller.openInstallPermission(this@MainActivity)
                            } else {
                                AppInstaller.installUri(this@MainActivity, Uri.parse(done.uriString))
                            }
                        }
                        DownloadService.clearEvents()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val url = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme == "https" }?.toString()
            else -> null
        }
        if (!url.isNullOrBlank() && url.contains("github.com", true)) {
            vm.onInputChange(url.extractUrl())
        }
    }

    private fun String.extractUrl(): String =
        Regex("https?://[^\\s]+github\\.com/[^\\s]+").find(this)?.value ?: this

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        if (needed.isNotEmpty()) requestPermissions.launch(needed.toTypedArray())
    }
}
