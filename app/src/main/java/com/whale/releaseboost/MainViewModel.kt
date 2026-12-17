package com.whale.releaseboost

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whale.releaseboost.data.Asset
import com.whale.releaseboost.data.DownloadEngine
import com.whale.releaseboost.data.Outcome
import com.whale.releaseboost.data.PublicDownload
import com.whale.releaseboost.data.PublicDownloads
import com.whale.releaseboost.data.Release
import com.whale.releaseboost.data.ReleaseRepository
import com.whale.releaseboost.data.SelfUpdater
import com.whale.releaseboost.data.parseReleaseUrl
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

data class MainUiState(
    val input: String = "",
    val releases: List<Release> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val querySource: String = "",
    val toast: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ReleaseRepository(app)
    private val self = SelfUpdater(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui

    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.SYSTEM }
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor

    private val ctx: Application get() = getApplication()

    private val _downloads = MutableStateFlow<List<PublicDownload>>(PublicDownloads.list(ctx))
    val downloads: StateFlow<List<PublicDownload>> = _downloads

    fun refreshDownloads() { _downloads.value = PublicDownloads.list(ctx) }

    fun deleteDownload(item: PublicDownload): Boolean {
        val ok = PublicDownloads.delete(ctx, item)
        refreshDownloads()
        return ok
    }

    fun clearDownloads(): Int {
        val n = PublicDownloads.clearAll(ctx)
        refreshDownloads()
        return n
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putInt("theme", mode.ordinal).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic", enabled).apply()
    }

    var token: String
        get() = repo.token
        set(value) { repo.token = value }

    fun onInputChange(s: String) { _ui.value = _ui.value.copy(input = s) }

    fun consumeToast() { _ui.value = _ui.value.copy(toast = null) }

    fun loadReleases(force: Boolean = false) {
        val parsed = parseReleaseUrl(_ui.value.input)
        if (parsed == null) {
            _ui.value = _ui.value.copy(error = "无法识别链接，请输入 github.com/owner/repo 或 Release 链接")
            return
        }
        _ui.value = _ui.value.copy(loading = true, error = null)
        viewModelScope.launch {
            when (val result = repo.releases(parsed.owner, parsed.repo, force)) {
                is Outcome.Success -> {
                    // 链接里带 tag 就只留那一个版本
                    val filtered = parsed.tag?.let { tag ->
                        result.data.filter { it.tag == tag || it.versionName == tag }
                    } ?: result.data
                    _ui.value = _ui.value.copy(
                        loading = false,
                        releases = filtered,
                        querySource = if (parsed.tag != null && filtered.isEmpty())
                            "没有找到 $parsed.tag 这个版本"
                        else "已加载 ${filtered.size} 个 Release",
                    )
                }
                is Outcome.Error -> _ui.value = _ui.value.copy(loading = false, error = result.message)
            }
        }
    }

    fun downloadAsset(
        asset: Asset,
        owner: String,
        repoName: String,
        isUpdate: Boolean = false,
        siblings: List<Asset> = emptyList(),
    ) {
        val app = getApplication<Application>()
        val dir = File(app.filesDir, if (isUpdate) "updates" else "downloads")
        val dest = File(dir, sanitize(asset.name))
        viewModelScope.launch {
            // 所有下载都尽量拿摘要（API digest 或同名 .sha256），拿不到才退化为只校验长度。
            val sha = DownloadEngine(app).digestFor(asset, siblings)
            // 私有仓库：用户主动下载、填了 Token、且资产带 id 时走鉴权直连。
            // 自更新（isUpdate）查的是本 App 的公开仓库，绝不走 Token 通道。
            val currentToken = repo.token
            val privateMode = !isUpdate && currentToken.isNotBlank() && asset.id > 0 &&
                owner.isNotBlank() && repoName.isNotBlank()
            if (privateMode) {
                DownloadService.start(
                    app, asset.downloadUrl, dest, asset.name, asset.size, sha, isUpdate,
                    token = currentToken, owner = owner, repoName = repoName, assetId = asset.id,
                )
                _ui.value = _ui.value.copy(toast = "已开始鉴权下载 ${asset.name}（私有附件走直连，不加速）")
            } else {
                DownloadService.start(app, asset.downloadUrl, dest, asset.name, asset.size, sha, isUpdate)
                _ui.value = _ui.value.copy(toast = "已开始下载 ${asset.name}，通知栏可看进度")
            }
        }
    }

    fun checkSelfUpdate() {
        _ui.value = _ui.value.copy(loading = true, error = null)
        viewModelScope.launch {
            when (val result = self.checkLatest()) {
                is Outcome.Error -> _ui.value = _ui.value.copy(loading = false, error = result.message)
                is Outcome.Success -> {
                    val pair = result.data
                    _ui.value = _ui.value.copy(loading = false)
                    if (pair == null) {
                        _ui.value = _ui.value.copy(toast = "还没有发布版本")
                    } else if (self.isNewer(pair.first.versionName)) {
                        downloadAsset(
                            pair.second, "", "",
                            isUpdate = true, siblings = pair.first.assets,
                        )
                    } else {
                        _ui.value = _ui.value.copy(toast = "已是最新版本 ${BuildConfig.VERSION_NAME}")
                    }
                }
            }
        }
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "download" }
}
