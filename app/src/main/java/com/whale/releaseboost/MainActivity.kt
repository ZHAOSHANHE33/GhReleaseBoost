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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.itos.coui.theme.CouiTheme
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.theme.GhReleaseBoostTheme
import com.whale.releaseboost.theme.ThemeMode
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
            val mode by vm.themeMode.collectAsState()
            val dynamic by vm.dynamicColor.collectAsState()
            val finished by DownloadService.finished.collectAsState()
            // 深浅只算一次，同时喂给 CouiTheme（凝光底栏/卡片）和 GhReleaseBoostTheme（M3 正文），
            // 保证 App 主题模式切换时两者一起变色，真正跟随主题。
            val systemDark = isSystemInDarkTheme()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // 状态栏/手势条图标明暗必须跟随 App 实际主题，而不是系统 uiMode。
            // 用户可在 App 内单独切浅色/深色，values-night 不会随之切换；
            // 不设置的话浅色背景上会渲染白色图标，时间/电量完全看不清。
            LaunchedEffect(dark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }

            CouiTheme(darkTheme = dark) {
                GhReleaseBoostTheme(mode = mode, dynamicColor = dynamic) {
                    MainScreen(vm)
                }

                finished?.let { done ->
                    androidx.compose.runtime.LaunchedEffect(done) {
                        vm.refreshDownloads()
                        if (done.isUpdate) {
                            // 更新包交给「软件更新」页的待安装状态，不自动弹系统安装器。
                            vm.onSelfUpdateFinished(done)
                        } else if (done.name.endsWith(".apk", true)) {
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
            // 从浏览器分享/点链接进来时直接开始查询，省掉再点一次「解析链接」。
            vm.loadReleases(force = false)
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
