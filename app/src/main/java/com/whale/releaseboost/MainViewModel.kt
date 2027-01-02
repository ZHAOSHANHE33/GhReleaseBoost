package com.whale.releaseboost

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whale.releaseboost.data.Asset
import com.whale.releaseboost.data.CacheCleaner
import com.whale.releaseboost.data.DownloadEngine
import com.whale.releaseboost.data.FavoriteRepo
import com.whale.releaseboost.data.HistoryEntry
import com.whale.releaseboost.data.MirrorRepository
import com.whale.releaseboost.data.Outcome
import com.whale.releaseboost.data.PublicDownload
import com.whale.releaseboost.data.PublicDownloads
import com.whale.releaseboost.data.Release
import com.whale.releaseboost.data.ReleaseRepository
import com.whale.releaseboost.data.RepoStore
import com.whale.releaseboost.data.SelfUpdater
import com.whale.releaseboost.data.parseReleaseUrl
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.service.FinishedDownload
import com.whale.releaseboost.theme.ThemeMode
import com.whale.releaseboost.util.AppInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Release 列表默认只显示最新版本数，上滑/点「加载更多」再逐页放行旧版本。 */
private const val RELEASE_PAGE_SIZE = 5

data class MainUiState(
    val input: String = "",
    val releases: List<Release> = emptyList(),
    /** 当前展示前 N 个版本；releases 仍是全量，避免重复请求。 */
    val visibleCount: Int = RELEASE_PAGE_SIZE,
    val loading: Boolean = false,
    val error: String? = null,
    val querySource: String = "",
    val toast: String? = null,
    /** 列表对应的仓库（owner/repo 小写）：换仓库时先清空旧列表，刷新同一仓库时保留。 */
    val loadedKey: String = "",
    /** 列表对应的仓库原始写法（保留大小写），下载/收藏都以它为准，不读可能被改过的输入框。 */
    val loadedRepo: String = "",
    /** 加载当前列表时用的原始链接（可能带 /releases/tag/vX），强制刷新以它为准，输入框清空也不受影响。 */
    val loadedInput: String = "",
    /** 链接带 tag 只筛出单个版本：此时不把该版本标成「最新」。 */
    val singleTag: Boolean = false,
)

/** 软件更新页的状态机：检查 → 发现新版本 → 下载 → 待安装 / 失败。 */
sealed interface SelfUpdateState {
    data object Idle : SelfUpdateState
    data object Checking : SelfUpdateState
    /** 已是最新；release 为远端最新版本（网络没返回版本时可能为 null）。 */
    data class UpToDate(val release: Release?) : SelfUpdateState
    data class Available(val release: Release, val asset: Asset) : SelfUpdateState
    data class Downloading(val release: Release, val asset: Asset) : SelfUpdateState
    /** 下载完成，待用户点「安装更新」；uri 为公共 Download 或 FileProvider 的地址。 */
    data class Ready(val release: Release, val asset: Asset, val uri: String) : SelfUpdateState
    /**
     * 检查失败或下载失败 / 取消：检查失败时 release、asset 为空；
     * 下载失败或取消时带着 release + asset，更新页可以直接「重新下载」。
     */
    data class Failed(val message: String, val release: Release? = null, val asset: Asset? = null) : SelfUpdateState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ReleaseRepository(app)
    private val self = SelfUpdater(app)
    private val store = RepoStore(app)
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

    private var loadJob: Job? = null
    private var favoriteJob: Job? = null
    private var tokenJob: Job? = null

    // 注意：init 块必须放在所有 StateFlow 属性之后。
    // Kotlin 按源码顺序初始化，若此处提前 launch，Dispatchers.Main.immediate
    // 会同步执行协程体，访问尚未初始化的 _cacheInfo 导致启动即 NPE。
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

    // ---------- 收藏 ----------
    private val _favorites = MutableStateFlow<List<FavoriteRepo>>(store.favorites())
    val favorites: StateFlow<List<FavoriteRepo>> = _favorites

    private fun refreshFavorites() { _favorites.value = store.favorites() }

    fun toggleFavorite(owner: String, repoName: String, version: String = ""): Boolean {
        val added = store.toggleFavorite(owner, repoName, version)
        refreshFavorites()
        return added
    }

    fun isFavorite(owner: String, repoName: String): Boolean = store.isFavorite(owner, repoName)

    fun clearFavorites() { favorites.value.forEach { store.removeFavorite(it.owner, it.repo) }; refreshFavorites() }

    /** 收藏页「查更新」：只刷新该收藏的版本状态与提示，不劫持下载页的输入框和列表。 */
    fun checkFavoriteUpdate(item: FavoriteRepo) {
        val full = "${item.owner}/${item.repo}"
        favoriteJob?.cancel()
        _ui.value = _ui.value.copy(loading = true, error = null)
        favoriteJob = viewModelScope.launch {
            when (val result = repo.releases(item.owner, item.repo, force = true)) {
                is Outcome.Success -> {
                    val newest = (result.data.firstOrNull { !it.prerelease } ?: result.data.firstOrNull())
                        ?.versionName.orEmpty()
                    store.updateFavoriteVersion(item.owner, item.repo, newest)
                    refreshFavorites()
                    val last = item.lastVersion.removePrefix("v").removePrefix("V")
                    val msg = when {
                        newest.isBlank() -> "$full 还没有发布版本"
                        newest == last -> "$full 已是最新 v$newest"
                        else -> "$full 最新版本 v$newest"
                    }
                    _ui.value = _ui.value.copy(loading = false, toast = msg)
                }
                is Outcome.Error -> _ui.value = _ui.value.copy(
                    loading = false, error = "检查 $full 失败：${result.message}",
                )
            }
        }
    }

    // ---------- 下载历史 ----------
    private val _history = MutableStateFlow<List<HistoryEntry>>(store.history())
    val history: StateFlow<List<HistoryEntry>> = _history

    private fun refreshHistory() { _history.value = store.history() }

    fun removeHistory(entry: HistoryEntry) { store.removeHistory(entry); refreshHistory() }

    fun clearHistory() { store.clearHistory(); refreshHistory() }

    // ---------- Token 校验 ----------
    data class TokenCheckState(
        val checking: Boolean = false,
        val login: String = "",
        val repos: List<RepoStore.TokenRepo> = emptyList(),
        val scopes: String = "",
        val error: String? = null,
    )
    private val _tokenCheck = MutableStateFlow(TokenCheckState())
    val tokenCheck: StateFlow<TokenCheckState> = _tokenCheck

    fun verifyToken() {
        tokenJob?.cancel()
        _tokenCheck.value = TokenCheckState(checking = true)
        tokenJob = viewModelScope.launch {
            val info = store.verifyToken(repo.token)
            if (info.error == null) store.savePrivateRepos(info.repos)
            _tokenCheck.value = TokenCheckState(
                checking = false,
                login = info.login,
                repos = info.repos,
                scopes = info.scopes,
                error = info.error,
            )
        }
    }

    // ---------- 缓存清理 ----------
    private val _cacheInfo = MutableStateFlow<Pair<Int, Long>>(0 to 0L)
    val cacheInfo: StateFlow<Pair<Int, Long>> = _cacheInfo

    fun refreshCacheInfo() {
        viewModelScope.launch { _cacheInfo.value = CacheCleaner.size(ctx) }
    }

    suspend fun clearCache(): CacheCleaner.Result {
        val result = CacheCleaner.clean(ctx)
        refreshCacheInfo()
        return result
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putInt("theme", mode.ordinal).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic", enabled).apply()
    }

    /** Token 只读：写入统一走 [saveToken]。 */
    val token: String
        get() = repo.token

    /** 保存 Token 并清掉旧的私有仓库白名单，由调用方随后用 verifyToken 刷新账号与仓库状态。 */
    fun saveToken(value: String) {
        val v = value.trim()
        if (v != repo.token) store.clearPrivateRepos()
        repo.token = v
    }

    fun onInputChange(s: String) { _ui.value = _ui.value.copy(input = s) }

    fun consumeToast() { _ui.value = _ui.value.copy(toast = null) }

    fun consumeError() { _ui.value = _ui.value.copy(error = null) }

    /** 加载更多旧版本：每次放行一页，不重复请求网络。 */
    fun loadMore() {
        val total = _ui.value.releases.size
        val next = (_ui.value.visibleCount + RELEASE_PAGE_SIZE).coerceAtMost(total)
        if (next != _ui.value.visibleCount) _ui.value = _ui.value.copy(visibleCount = next)
    }

    fun loadReleases(force: Boolean = false) {
        startLoad(_ui.value.input, force = force, announce = false)
    }

    /**
     * 强制刷新当前已加载的仓库：以加载时记录的链接为准（输入框被清空或改填别的内容都不受影响），
     * 绕过 10 分钟缓存走网络；只在同仓库内刷新，不改变已加载列表对应的仓库。
     */
    fun refreshLoaded() {
        val current = _ui.value
        val raw = when {
            current.loadedInput.isNotBlank() -> current.loadedInput
            current.loadedRepo.isNotBlank() -> "https://github.com/${current.loadedRepo}"
            current.loadedKey.isNotBlank() -> "https://github.com/${current.loadedKey}"
            else -> current.input
        }
        if (raw.isBlank()) {
            _ui.value = current.copy(error = "还没有可刷新的仓库，先粘贴链接查询")
            return
        }
        startLoad(raw, force = true, announce = true)
    }

    private fun startLoad(raw: String, force: Boolean, announce: Boolean) {
        val parsed = parseReleaseUrl(raw)
        if (parsed == null) {
            _ui.value = _ui.value.copy(error = "无法识别链接，请输入 github.com/owner/repo 或 Release 链接")
            return
        }
        val key = "${parsed.owner}/${parsed.repo}".lowercase()
        val sameRepo = _ui.value.loadedKey == key
        // 取消上一次未完成的查询，避免旧请求晚到覆盖新结果。
        loadJob?.cancel()
        _ui.value = _ui.value.copy(
            loading = true,
            error = null,
            // 换仓库先清空旧列表，避免失败时还展示上一个仓库的 Release；同仓库刷新则保留旧列表。
            releases = if (sameRepo) _ui.value.releases else emptyList(),
            visibleCount = if (sameRepo) _ui.value.visibleCount else RELEASE_PAGE_SIZE,
            querySource = if (sameRepo) _ui.value.querySource else "",
            loadedKey = key,
            loadedRepo = if (sameRepo) _ui.value.loadedRepo else "",
            loadedInput = if (sameRepo) _ui.value.loadedInput else raw,
        )
        loadJob = viewModelScope.launch {
            when (val result = repo.releases(parsed.owner, parsed.repo, force)) {
                is Outcome.Success -> {
                    // 链接里带 tag 就只留那一个版本
                    val filtered = parsed.tag?.let { tag ->
                        result.data.filter { it.tag == tag || it.versionName == tag }
                    } ?: result.data
                    val next = _ui.value.copy(
                        loading = false,
                        releases = filtered,
                        visibleCount = RELEASE_PAGE_SIZE,
                        loadedRepo = "${parsed.owner}/${parsed.repo}",
                        loadedInput = raw,
                        singleTag = parsed.tag != null,
                        querySource = if (parsed.tag != null && filtered.isEmpty())
                            "没有找到 ${parsed.tag} 这个版本"
                        else "已加载 ${filtered.size} 个版本 · 默认显示最新",
                    )
                    _ui.value = if (announce) next.copy(toast = "已强制刷新 · ${filtered.size} 个版本") else next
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
        version: String = "",
    ) {
        val app = getApplication<Application>()
        val dir = File(app.filesDir, if (isUpdate) "updates" else "downloads")
        val dest = File(dir, sanitize(asset.name))
        // 记录下载历史（自更新不算）；收藏仓库顺手更新「上次下载」版本与新版本提示。
        if (!isUpdate && owner.isNotBlank() && repoName.isNotBlank()) {
            store.addHistory(owner, repoName, version, asset.name)
            refreshHistory()
            if (version.isNotBlank() && store.isFavorite(owner, repoName)) {
                store.markFavoriteDownloaded(owner, repoName, version)
                refreshFavorites()
            }
        }
        viewModelScope.launch {
            // 所有下载都尽量拿摘要（API digest 或同名 .sha256），拿不到才退化为只校验长度。
            val sha = DownloadEngine(app).digestFor(asset, siblings)
            // 只有命中「私有仓库白名单」才走 Token 鉴权直连；其余（含公开仓库）一律多源加速。
            // 白名单来自 Token 校验时 /user/repos 返回的 private 标记，因此填了 Token 也不会
            // 影响公开包的加速。自更新（isUpdate）查的是本 App 的公开仓库，绝不携带 Token。
            val currentToken = repo.token
            val isPrivate = !isUpdate && currentToken.isNotBlank() && asset.id > 0 &&
                store.isPrivateRepo(owner, repoName)
            if (isPrivate) {
                DownloadService.start(
                    app, asset.downloadUrl, dest, asset.name, asset.size, sha, isUpdate,
                    token = currentToken, owner = owner, repoName = repoName, assetId = asset.id,
                )
                _ui.value = _ui.value.copy(toast = "私有仓库 ${asset.name}，用 Token 鉴权直连")
            } else {
                DownloadService.start(app, asset.downloadUrl, dest, asset.name, asset.size, sha, isUpdate)
                _ui.value = _ui.value.copy(toast = "已开始下载 ${asset.name}，多源加速中")
            }
        }
    }

    // ---------- 自更新（软件更新页） ----------
    private val _selfUpdate = MutableStateFlow<SelfUpdateState>(SelfUpdateState.Idle)
    val selfUpdate: StateFlow<SelfUpdateState> = _selfUpdate
    private var selfUpdateJob: Job? = null

    /**
     * 检查更新：只查询并落到「已是最新 / 发现新版本 / 失败」，下载交给用户在更新页点按。
     * 已下载待安装时若远端还是同一个版本，保留「待安装」状态，不把安装入口冲掉。
     */
    fun checkSelfUpdate() {
        val cur = _selfUpdate.value
        if (cur == SelfUpdateState.Checking || cur is SelfUpdateState.Downloading) return
        selfUpdateJob?.cancel()
        _selfUpdate.value = SelfUpdateState.Checking
        selfUpdateJob = viewModelScope.launch {
            when (val result = self.checkLatest()) {
                is Outcome.Error -> {
                    if (cur is SelfUpdateState.Ready) {
                        // 已下载待安装时检查更新失败：保留「安装更新」入口，只提示失败，不能把待安装状态冲掉。
                        _selfUpdate.value = cur
                        _ui.value = _ui.value.copy(error = "检查更新失败：${result.message}")
                    } else {
                        _selfUpdate.value = SelfUpdateState.Failed(result.message)
                    }
                }
                is Outcome.Success -> {
                    val pair = result.data
                    val prevReady = cur as? SelfUpdateState.Ready
                    val latest = pair?.first
                    val sameAsDownloaded = prevReady != null && latest != null &&
                        SelfUpdater.compareVersions(prevReady.release.versionName, latest.versionName) == 0
                    _selfUpdate.value = when {
                        pair == null -> SelfUpdateState.Failed("还没有发布版本")
                        sameAsDownloaded -> prevReady!!
                        self.isNewer(pair.first.versionName) -> {
                            val asset = pair.second
                            // App 重启会丢掉内存里的「已下载待安装」：公共下载目录里若还留着同版本更新包，直接恢复成待安装，不再重复下载。
                            val downloaded = withContext(Dispatchers.IO) {
                                PublicDownloads.list(ctx).firstOrNull {
                                    it.fromUpdate && it.name == asset.name &&
                                        (asset.size <= 0 || it.size == asset.size)
                                }
                            }
                            if (downloaded != null) SelfUpdateState.Ready(pair.first, asset, downloaded.uri.toString())
                            else SelfUpdateState.Available(pair.first, asset)
                        }
                        else -> SelfUpdateState.UpToDate(pair.first)
                    }
                }
            }
        }
    }

    /** 下载新版本：走现有下载服务（isUpdate = true），进度从 DownloadService.tasks 读取；下载失败 / 取消后也可直接重试。 */
    fun downloadSelfUpdate() {
        val target: Pair<Release, Asset> = when (val cur = _selfUpdate.value) {
            is SelfUpdateState.Available -> cur.release to cur.asset
            is SelfUpdateState.Failed ->
                if (cur.release != null && cur.asset != null) cur.release to cur.asset else return
            else -> return
        }
        _selfUpdate.value = SelfUpdateState.Downloading(target.first, target.second)
        downloadAsset(target.second, "", "", isUpdate = true, siblings = target.first.assets)
    }

    /** 更新包下载完成（MainActivity 的完成事件转来）：进入待安装状态，不自动弹系统安装器。 */
    fun onSelfUpdateFinished(done: FinishedDownload) {
        val cur = _selfUpdate.value as? SelfUpdateState.Downloading ?: return
        _selfUpdate.value = SelfUpdateState.Ready(cur.release, cur.asset, done.uriString)
        _ui.value = _ui.value.copy(toast = "新版本已下载，可在软件更新页安装")
    }

    /** 下载失败或取消：仅当正在下载自更新时反映到更新页（带上 release + asset 以便直接重试）。 */
    fun onDownloadFailed(message: String) {
        val cur = _selfUpdate.value as? SelfUpdateState.Downloading ?: return
        _selfUpdate.value = SelfUpdateState.Failed(message, cur.release, cur.asset)
    }

    /** 安装已下载的更新包（需「安装未知应用」权限）；无法调起系统安装器时返回 false。 */
    fun installSelfUpdate(context: Context): Boolean {
        val cur = _selfUpdate.value as? SelfUpdateState.Ready ?: return false
        return AppInstaller.installUri(context, android.net.Uri.parse(cur.uri))
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "download" }

    // 放在最后：确保所有 StateFlow 属性都已初始化后再启动协程。
    init {
        refreshCacheInfo()
        // 异步刷新远程镜像列表（6 小时内只拉一次；失败静默沿用缓存/内置列表）。
        viewModelScope.launch { runCatching { MirrorRepository.refreshIfStale(ctx) } }
        // 老用户升级 / App 重启后，若存有 Token 则静默重建私有仓库白名单。
        if (repo.token.isNotBlank()) {
            viewModelScope.launch {
                val info = store.verifyToken(repo.token)
                if (info.error == null) store.savePrivateRepos(info.repos)
            }
        }
    }
}
