package com.whale.releaseboost.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.chip.Chip
import com.itos.coui.dialog.LoadingDialog
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar as CouiNavigationBar
import com.itos.coui.progressbar.CouiConicProgressRenderer
import com.itos.coui.progressbar.ProgressBar as CouiProgressBar
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.LocalCouiDarkTheme
import com.whale.releaseboost.MainViewModel
import com.whale.releaseboost.data.Asset
import com.whale.releaseboost.data.AssetRanker
import com.whale.releaseboost.data.AssetTag
import com.whale.releaseboost.data.PublicDownload
import com.whale.releaseboost.data.RankedAsset
import com.whale.releaseboost.data.Release
import com.whale.releaseboost.data.extractGithubUrl
import com.whale.releaseboost.data.parseRepoInput
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.service.DownloadTaskInfo
import com.whale.releaseboost.theme.ThemeMode
import com.whale.releaseboost.util.AppInstaller
import kotlinx.coroutines.launch

private enum class Tab { DOWNLOAD, FAVORITE, HISTORY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.DOWNLOAD) }
    var showSettings by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var showTokenCheck by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmCancelTask by remember { mutableStateOf<DownloadTaskInfo?>(null) }
    var expandedTag by remember { mutableStateOf<String?>(null) }
    // 更新日志的展开状态按版本独立保存，与资产列表的展开互不影响。
    var expandedNotesTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    val requestCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showScanner = true
        else scope.launch { snackbar.showSnackbar("需要相机权限才能扫码") }
    }
    val downloads by vm.downloads.collectAsState()
    val historyList by vm.history.collectAsState()
    val downloadTasks by DownloadService.tasks.collectAsState()
    // 凝光卡片配色：跟随 CouiTheme 的深浅状态，与财联社 CouiPageDefaults.themeColors 一致。
    // themeColors 本身是 @Composable，必须在组合作用域直接调用（不能塞进 remember 的 lambda）。
    // LocalCouiDarkTheme.current 返回 Boolean?，用 == true 归一为非空 Boolean。
    val couiDark = LocalCouiDarkTheme.current == true
    val couiColors = CouiPageDefaults.themeColors(couiDark)

    LaunchedEffect(ui.toast) { ui.toast?.let { snackbar.showSnackbar(it); vm.consumeToast() } }
    LaunchedEffect(ui.error) { ui.error?.let { snackbar.showSnackbar(it) } }

    if (showSettings) SettingsDialog(vm, onDismiss = { showSettings = false })
    if (showDownloads) {
        DownloadsDialog(
            vm = vm, files = downloads, onDismiss = { showDownloads = false },
            onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        )
    }
    if (showTokenCheck) TokenCheckDialog(
        vm,
        onDismiss = { showTokenCheck = false },
        onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
    )
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("清空下载历史") },
            text = { Text("将删除全部 ${historyList.size} 条历史记录，不影响已下载文件。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory(); confirmClearHistory = false
                    scope.launch { snackbar.showSnackbar("历史已清空") }
                }) { Text("确认") }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("取消") } },
        )
    }
    confirmCancelTask?.let { task ->
        AlertDialog(
            onDismissRequest = { confirmCancelTask = null },
            title = { Text("取消下载") },
            text = { Text("确定取消下载「${task.name}」吗？已下载的部分会被删除，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    DownloadService.cancel(context, task.id)
                    confirmCancelTask = null
                    scope.launch { snackbar.showSnackbar("已取消下载 ${task.name}") }
                }) { Text("确认取消") }
            },
            dismissButton = { TextButton(onClick = { confirmCancelTask = null }) { Text("继续下载") } },
        )
    }
    if (showScanner) {
        Dialog(onDismissRequest = { showScanner = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize()) {
                QrScanner(
                    onResult = { raw ->
                        showScanner = false
                        val url = extractGithubUrl(raw)
                        vm.onInputChange(url)
                        tab = Tab.DOWNLOAD
                        vm.loadReleases(force = false)
                        scope.launch { snackbar.showSnackbar("已从扫码填入链接") }
                    },
                    onClose = { showScanner = false },
                )
            }
        }
    }

    // COUI 凝光底栏需要正文背景源；正文节点挂到这个源上，底栏在源之外采样。
    // 与财联社电报同款：rememberCouiBackdrop() 直接创建，不初始化、不包 CouiTheme。
    val backdrop = rememberCouiBackdrop()
    val navItems = listOf(
        CouiNavigationItem("下载", Icons.Default.Download, Icons.Default.Download),
        CouiNavigationItem("收藏", Icons.Default.Star, Icons.Default.Star),
        CouiNavigationItem("历史", Icons.Default.History, Icons.Default.History),
    )

    // 与财联社 RootScreen 一致的结构：最外层 Box 放两个兄弟节点——
    // 采样源（Scaffold 的 content Box，挂 couiBackdrop + 底色）和悬浮底栏。
    // 底栏必须作为兄弟节点浮在源之上；放 Scaffold 的 bottomBar 槽会加默认容器背景、
    // 且破坏采样关系，采到空图层就出现黑块且凝光失效。
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(when (tab) {
                        Tab.DOWNLOAD -> "Release 加速下载"
                        Tab.FAVORITE -> "我的收藏"
                        Tab.HISTORY -> "下载历史"
                    }) },
                    // 按预览图收纳：下载/收藏页顶栏只留标题；历史页右上只放「清空」。
                    // 下载管理/检查更新/设置/Token 校验/清缓存统一放进收藏页工具区。
                    actions = {
                        if (tab == Tab.HISTORY && historyList.isNotEmpty()) {
                            TextButton(onClick = { confirmClearHistory = true }) { Text("清空") }
                        }
                    },
                )
            },
            // 提示卡抬到悬浮底栏上方，避免与底栏重叠/被遮挡；外观用圆角卡片，不再用默认黑条。
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier.padding(bottom = 96.dp, start = 24.dp, end = 24.dp),
                ) { data ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = couiColors.card,
                            contentColor = couiColors.title,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = couiColors.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .couiBackdrop(backdrop)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(bottom = 88.dp)
            ) {
            when (tab) {
                Tab.DOWNLOAD -> DownloadTab(
                    vm = vm, ui = ui, expandedTag = expandedTag, colors = couiColors,
                    onExpand = { expandedTag = if (expandedTag == it) null else it },
                    expandedNotesTags = expandedNotesTags,
                    onToggleNotes = { tag ->
                        expandedNotesTags = if (tag in expandedNotesTags) expandedNotesTags - tag else expandedNotesTags + tag
                    },
                    onLoadMore = { vm.loadMore() },
                    onScan = { requestCamera.launch(Manifest.permission.CAMERA) },
                    onPaste = { clipboard.getText()?.let { vm.onInputChange(it.text) } },
                    tasks = downloadTasks,
                    onCancel = { confirmCancelTask = it },
                    onDownload = { asset, version ->
                        val pair = parseRepoInput(ui.input)
                        vm.downloadAsset(
                            asset,
                            owner = pair?.first ?: "",
                            repoName = pair?.second ?: "",
                            siblings = ui.releases.firstOrNull { it.assets.any { a -> a.name == asset.name && a.size == asset.size } }?.assets ?: emptyList(),
                            version = version,
                        )
                    },
                )
                Tab.FAVORITE -> FavoriteTab(
                    vm, colors = couiColors, onGotoDownload = { tab = Tab.DOWNLOAD },
                    onTokenCheck = { showTokenCheck = true },
                    onDownloads = { vm.refreshDownloads(); showDownloads = true },
                    onSettings = { showSettings = true },
                    scope, snackbar,
                )
                Tab.HISTORY -> HistoryTab(vm, colors = couiColors, onGotoDownload = { tab = Tab.DOWNLOAD })
            }
            }
        }

        // 消费者：悬浮底栏，与采样源 Box 互为兄弟节点（不是 Scaffold 的 bottomBar）。
        CouiNavigationBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            items = navItems,
            selectedIndex = tab.ordinal,
            backdrop = backdrop,
            showSelectionIndicator = true,
            onSelection = { i: Int -> tab = Tab.entries[i] },
        )
    }
}

@Composable
private fun DownloadTab(
    vm: MainViewModel,
    ui: com.whale.releaseboost.MainUiState,
    expandedTag: String?,
    colors: CouiPageColors,
    onExpand: (String) -> Unit,
    expandedNotesTags: Set<String>,
    onToggleNotes: (String) -> Unit,
    onLoadMore: () -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
    tasks: List<DownloadTaskInfo>,
    onCancel: (DownloadTaskInfo) -> Unit,
    onDownload: (Asset, String) -> Unit,
) {
    val listState = rememberLazyListState()
    // 流体云（Live Update）依赖两个系统开关：通知总开关 + 实时通知开关。
    // 任一被关（系统自动关或用户手动关），下载就只能在 App 内看进度，需引导一键去开启。
    val context = LocalContext.current
    var notificationsOn by remember { mutableStateOf(AppInstaller.notificationsEnabled(context)) }
    var promotedOn by remember { mutableStateOf(AppInstaller.canPostPromoted(context)) }
    LifecycleResumeEffect(context) {
        notificationsOn = AppInstaller.notificationsEnabled(context)
        promotedOn = AppInstaller.canPostPromoted(context)
        onPauseOrDispose { }
    }
    // COUI 加载弹窗：查询 Release 时居中显示，替代卡片里的行内转圈。
    LoadingDialog(visible = ui.loading, message = "正在查询 Release…")
    // 上滑接近底部时自动放行下一页，配合底部「加载更多」按钮，两条路都能加载旧版本。
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= info.totalItemsCount - 3
        }
    }
    // 只有用户真正上滑过才自动翻页，避免刚进页面就把全部版本一口气加载出来。
    val hasScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    LaunchedEffect(nearEnd, hasScrolled, ui.visibleCount, ui.releases.size) {
        if (nearEnd && hasScrolled && ui.visibleCount < ui.releases.size) onLoadMore()
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            UnderlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = ui.input,
                onValueChange = vm::onInputChange,
                title = "GitHub 仓库或 Release 链接",
                placeholder = "github.com/owner/repo 或 releases/tag/v1.0",
                minLines = 1,
                maxLines = 1,
                clearable = true,
                clearContentDescription = "清空链接",
                leading = {
                    Icon(CouiIcons.Outlined.Search, contentDescription = null, tint = colors.summary, modifier = Modifier.size(20.dp))
                },
                trailing = {
                    Row {
                        IconButton(onClick = onScan) {
                            Icon(CouiIcons.Outlined.Scan, contentDescription = "扫码填入链接", tint = colors.summary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onPaste) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "粘贴", tint = colors.summary, modifier = Modifier.size(20.dp))
                        }
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.loadReleases(false) }, modifier = Modifier.weight(1f), enabled = !ui.loading) { Text("查找 Release") }
                OutlinedButton(onClick = { vm.loadReleases(true) }, modifier = Modifier.weight(1f), enabled = !ui.loading) { Text("强制刷新") }
            }
            // 当前仓库收藏切换
            val pair = parseRepoInput(ui.input)
            if (pair != null) {
                val fav = vm.isFavorite(pair.first, pair.second)
                OutlinedButton(onClick = { vm.toggleFavorite(pair.first, pair.second); }, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (fav) Icons.Default.Star else Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (fav) "已收藏此仓库 · 点击取消" else "收藏此仓库")
                }
            }
            if (ui.loading) {
                Text("正在查询…", style = MaterialTheme.typography.bodySmall, color = colors.summary)
            }
            if (ui.querySource.isNotBlank() && !ui.loading) {
                Text(ui.querySource, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // 流体云 / 实时通知被系统关闭时给出提示 + 一键去开启（正常时不显示，不占地方）。
            if (!promotedOn || !notificationsOn) {
                Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (!notificationsOn) "通知权限已关闭" else "流体云 / 实时更新已关闭",
                                style = MaterialTheme.typography.titleSmall, color = colors.title,
                            )
                            Text(
                                if (!notificationsOn) "系统收不到下载通知，进度无法显示在通知栏和流体云"
                                else "到系统设置开启后，下载进度才会显示在状态栏胶囊 / 流体云",
                                style = MaterialTheme.typography.bodySmall, color = colors.summary,
                            )
                        }
                        TextButton(onClick = {
                            if (!notificationsOn) AppInstaller.openNotificationSettings(context)
                            else AppInstaller.openPromotedSettings(context)
                        }) { Text("去开启", color = colors.accent) }
                    }
                }
            }
            tasks.forEach { task ->
                key(task.id) {
                    DownloadTaskCard(task = task, colors = colors, onCancel = onCancel)
                }
            }
        }
        val visibleReleases = ui.releases.take(ui.visibleCount)
        items(visibleReleases, key = { it.tag }) { release ->
            ReleaseCard(
                release = release,
                expanded = expandedTag == release.tag,
                colors = colors,
                notesExpanded = release.tag in expandedNotesTags,
                onToggleNotes = { onToggleNotes(release.tag) },
                onToggle = { onExpand(release.tag) },
                onDownload = { asset -> onDownload(asset, release.tag) },
            )
        }
        if (ui.visibleCount < ui.releases.size) {
            item {
                OutlinedButton(
                    onClick = onLoadMore,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("加载更多版本（还有 ${ui.releases.size - ui.visibleCount} 个）")
                }
            }
        }
    }
}

/**
 * 单个下载任务卡。容器用 COUI Group 卡片而不用 couiGlassPanel：
 * 玻璃面板要求采样源不包含面板自身，而任务卡位于页面背景源（Scaffold content + couiBackdrop）内部，
 * 面板嵌在源里会在绘制时反向采样正在录制的图层导致闪退。
 * 进度条保留 COUI 锥光 ProgressBar，并用 runCatching 兜底着色器编译失败。
 */
@Composable
private fun DownloadTaskCard(
    task: DownloadTaskInfo,
    colors: CouiPageColors,
    onCancel: (DownloadTaskInfo) -> Unit,
) {
    val context = LocalContext.current
    val progress = task.progress
    val couiDark = LocalCouiDarkTheme.current == true
    // 锥光着色器在个别设备上可能编译失败：失败就退回普通进度条，不让整个 App 崩掉。
    val coneRenderer = remember { runCatching { CouiConicProgressRenderer() } }
    Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${task.name} · ${progress.percent}%", style = MaterialTheme.typography.titleSmall, color = colors.title, maxLines = 1)
                }
                if (progress.bytesPerSecond > 0) {
                    Text("${progress.bytesPerSecond / 1024} KB/s", style = MaterialTheme.typography.bodySmall, color = colors.summary)
                }
                // 取消按钮：小 x，点击后由上层弹二次确认。
                IconButton(onClick = { onCancel(task) }, modifier = Modifier.size(32.dp)) {
                    Icon(CouiIcons.Filled.Close, contentDescription = "取消下载", tint = colors.summary, modifier = Modifier.size(18.dp))
                }
            }
            CouiProgressBar(
                modifier = Modifier.fillMaxWidth().height(24.dp),
                progress = progress.percent.coerceIn(0, 100) / 100f,
                playing = progress.percent < 100,
                showConicLight = couiDark && coneRenderer.isSuccess,
                renderer = coneRenderer.getOrNull(),
            )
            Text(
                buildString {
                    append("来源：${progress.source}")
                    if (progress.resumed) append(" · 断点续传")
                    if (progress.totalBytes > 0) append(" · ${Formatter.formatShortFileSize(context, progress.downloadedBytes)}/${Formatter.formatShortFileSize(context, progress.totalBytes)}")
                },
                style = MaterialTheme.typography.bodySmall, color = colors.summary,
            )
        }
    }
}

@Composable
private fun FavoriteTab(
    vm: MainViewModel,
    colors: CouiPageColors,
    onGotoDownload: () -> Unit,
    onTokenCheck: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbar: SnackbarHostState,
) {
    val favorites by vm.favorites.collectAsState()
    val cache by vm.cacheInfo.collectAsState()
    val context = LocalContext.current
    // 收藏列表默认折叠：超过阈值时只显示前几项，点标题切换展开/收起。
    var favoritesExpanded by remember { mutableStateOf(false) }
    val collapsedCount = 3
    val showAll = favoritesExpanded || favorites.size <= collapsedCount
    val visibleFavorites = if (showAll) favorites else favorites.take(collapsedCount)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().clickable(enabled = favorites.size > collapsedCount) {
                    favoritesExpanded = !favoritesExpanded
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("收藏的仓库（${favorites.size}）", style = MaterialTheme.typography.titleMedium, color = colors.title)
                if (favorites.size > collapsedCount) {
                    Spacer(Modifier.weight(1f))
                    Icon(
                        if (favoritesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (favoritesExpanded) "收起" else "展开",
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (favorites.isEmpty()) {
            item {
                Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有收藏", style = MaterialTheme.typography.bodyMedium, color = colors.title)
                        Text("在「下载」页查询仓库后点收藏，下次一键查更新", style = MaterialTheme.typography.bodySmall, color = colors.summary)
                    }
                }
            }
        }
        items(visibleFavorites, key = { "${it.owner}/${it.repo}" }) { f ->
            Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${f.owner}/${f.repo}", style = MaterialTheme.typography.titleSmall, color = colors.title)
                    Text("上次版本 ${f.lastVersion.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = colors.summary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.checkFavoriteUpdate(f); onGotoDownload() }) { Text("查更新") }
                        OutlinedButton(onClick = { vm.toggleFavorite(f.owner, f.repo) }) { Text("取消收藏") }
                    }
                }
            }
        }
        item {
            Text("工具", style = MaterialTheme.typography.titleMedium, color = colors.title, modifier = Modifier.padding(top = 8.dp))
            Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
                Column {
                    ToolRow("下载管理 · 打开/安装已下载文件", Icons.Default.FolderOpen, colors) { onDownloads() }
                    HorizontalDivider(color = colors.divider)
                    ToolRow("校验 Token · 查看可访问仓库", CouiIcons.Outlined.Setting, colors) { onTokenCheck() }
                    HorizontalDivider(color = colors.divider)
                    ToolRow("清空缓存（${cache.first} 项 · ${Formatter.formatShortFileSize(context, cache.second)}）", CouiIcons.Outlined.Delete, colors) {
                        scope.launch {
                            val r = vm.clearCache()
                            snackbar.showSnackbar("已清理 ${r.files} 个临时文件")
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                    ToolRow("检查更新", Icons.Default.Refresh, colors) { vm.checkSelfUpdate() }
                    HorizontalDivider(color = colors.divider)
                    ToolRow("设置 · Token/主题/通知", CouiIcons.Outlined.Setting, colors) { onSettings() }
                }
            }
        }
    }
}

@Composable
private fun ToolRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, colors: CouiPageColors, onClick: () -> Unit) {
    // 整行可点，右侧用「>」表示进入；不再用方形外链图标（容易被误认为分享）。
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.accent)
        Spacer(Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.title, modifier = Modifier.weight(1f))
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.summary)
    }
}

@Composable
private fun HistoryTab(
    vm: MainViewModel,
    colors: CouiPageColors,
    onGotoDownload: () -> Unit,
) {
    val history by vm.history.collectAsState()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(Modifier.height(4.dp))
            Text("下载历史", style = MaterialTheme.typography.titleMedium, color = colors.title)
        }
        items(history, key = { "${it.owner}/${it.repo}|${it.version}|${it.name}|${it.time}" }) { h ->
            Group(colors = colors, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickableRow {
                            vm.onInputChange("https://github.com/${h.owner}/${h.repo}")
                            onGotoDownload()
                            vm.loadReleases(force = false)
                        }
                    ) {
                        Text("${h.owner}/${h.repo}", style = MaterialTheme.typography.titleSmall, color = colors.title)
                        Text(
                            "${h.version} · ${h.name} · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(h.time))}",
                            style = MaterialTheme.typography.bodySmall, color = colors.summary,
                        )
                    }
                    // 单条删除：不影响其它历史，也不删除已下载文件。
                    IconButton(onClick = { vm.removeHistory(h) }) {
                        Icon(Icons.Default.Close, contentDescription = "删除这条历史", tint = colors.summary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (history.isEmpty()) {
            item { Text("还没有下载历史", style = MaterialTheme.typography.bodyMedium, color = colors.summary) }
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

@Composable
private fun ReleaseCard(
    release: Release,
    expanded: Boolean,
    colors: CouiPageColors,
    notesExpanded: Boolean,
    onToggleNotes: () -> Unit,
    onToggle: () -> Unit,
    onDownload: (Asset) -> Unit,
) {
    Group(colors = colors, modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(release.title, style = MaterialTheme.typography.titleMedium, color = colors.title)
                    Text(
                        buildString {
                            append(release.tag)
                            if (release.prerelease) append(" · 预发布")
                            if (release.publishedAt.isNotBlank()) append(" · ${release.publishedAt.take(10)}")
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.summary,
                    )
                }
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = colors.title)
            }
            if (release.notes.isNotBlank()) {
                // 日志过长才需要折叠按钮：短日志直接全显示，不打扰用户。
                val longNotes = release.notes.length > 160 || release.notes.lines().size > 5
                Text(
                    text = release.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.summary,
                    maxLines = if (notesExpanded || !longNotes) Int.MAX_VALUE else 4,
                )
                if (longNotes) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleNotes)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = if (notesExpanded) "收起更新日志" else "展开完整更新日志",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                        )
                        Icon(
                            if (notesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            if (expanded) {
                val ranked = AssetRanker.rank(release.assets)
                val recommendedCount = ranked.count { it.tag == AssetTag.RECOMMENDED }
                Text("资产（${release.assets.size}）", style = MaterialTheme.typography.labelLarge, color = colors.title)
                ranked.forEach { ra -> AssetRow(ra, colors, onDownload) }
                if (recommendedCount > 0) {
                    Text("已为你高亮推荐当前设备的安装包，其它包同样可下载", style = MaterialTheme.typography.bodySmall, color = colors.summary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun AssetRow(ra: RankedAsset, colors: CouiPageColors, onDownload: (Asset) -> Unit) {
    val asset = ra.asset
    val context = LocalContext.current
    val recommended = ra.tag == AssetTag.RECOMMENDED
    Group(
        colors = colors,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(if (recommended) Modifier.background(colors.accent.copy(alpha = 0.10f), RoundedCornerShape(12.dp)) else Modifier),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        asset.name, style = MaterialTheme.typography.bodyMedium,
                        color = if (recommended) colors.accent else colors.title,
                        modifier = Modifier.weight(1f),
                    )
                    when (ra.tag) {
                        AssetTag.RECOMMENDED -> TagBadge("推荐本机", colors, colors.accent)
                        AssetTag.UNIVERSAL -> TagBadge("通用", colors)
                        AssetTag.NON_APK -> TagBadge("非安装包", colors)
                        else -> Unit
                    }
                }
                Text(
                    buildString {
                        if (asset.size > 0) append(Formatter.formatShortFileSize(context, asset.size))
                        if (asset.downloadCount > 0) append(" · ${asset.downloadCount} 次下载")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.summary,
                )
            }
            IconButton(onClick = { onDownload(asset) }) { Icon(Icons.Default.Download, contentDescription = "下载", tint = colors.accent) }
        }
    }
}

@Composable
private fun TagBadge(text: String, colors: CouiPageColors, fg: androidx.compose.ui.graphics.Color = colors.title) {
    // COUI Chip 作为静态标签使用：关闭交互只保留胶囊外观与文字。
    Chip(onClick = {}, enabled = false) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

@Composable
private fun DownloadsDialog(vm: MainViewModel, files: List<PublicDownload>, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部下载") },
            text = { Text("将删除 ${files.size} 个已下载文件，此操作不可撤销。") },
            confirmButton = { TextButton(onClick = { val n = vm.clearDownloads(); confirmClear = false; onMessage("已删除 $n 个文件") }) { Text("确认删除") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("下载管理") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (files.isEmpty()) {
                    Text("还没有已下载的文件", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("共 ${files.size} 个文件 · ${Formatter.formatShortFileSize(context, files.sumOf { it.size })}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    LazyColumn(Modifier.fillMaxWidth().sizeIn(maxHeight = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(files, key = { it.uri.toString() }) { item ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        buildString {
                                            append(Formatter.formatShortFileSize(context, item.size))
                                            append(" · ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.lastModified))}")
                                            if (item.fromUpdate) append(" · 更新包")
                                        },
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    if (item.name.endsWith(".apk", true)) {
                                        if (!AppInstaller.canInstall(context)) AppInstaller.openInstallPermission(context)
                                        else AppInstaller.installUri(context, item.uri)
                                    } else AppInstaller.openUri(context, item.uri)
                                }) { Icon(Icons.Default.OpenInNew, contentDescription = "打开/安装") }
                                IconButton(onClick = { if (vm.deleteDownload(item)) onMessage("已删除 ${item.name}") }) { Icon(CouiIcons.Outlined.Delete, contentDescription = "删除") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { if (files.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("清空全部") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun TokenCheckDialog(
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val state by vm.tokenCheck.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { vm.verifyToken() }
    LoadingDialog(visible = state.checking, message = "正在校验 Token…")

    fun copy(text: String, label: String) {
        clipboard.setText(AnnotatedString(text))
        onMessage("已复制$label")
    }
    fun openReleases(fullName: String, isPrivate: Boolean) {
        // 私有仓库带 token 打开网页需要浏览器自带登录态；这里只负责打开仓库页，提示用户自行登录。
        val url = "https://github.com/$fullName/releases"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { onMessage("无法打开浏览器，请手动访问 $url") }
        if (isPrivate) onMessage("私有仓库请在浏览器登录同一账号后查看")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Token 校验") },
        text = {
            Column(Modifier.fillMaxWidth().sizeIn(maxHeight = 480.dp)) {
                when {
                    state.checking -> Text("正在校验…", style = MaterialTheme.typography.bodyMedium)
                    state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error)
                    else -> {
                        Text("已登录：${state.login}", style = MaterialTheme.typography.titleSmall)

                        // 权限范围说明：能否列私有仓库取决于 Token 的 scope。
                        val scopes = state.scopes.split(',').map { it.trim() }.filter { it.isNotBlank() }
                        val hasFullRepo = "repo" in scopes
                        val hasPublicRepo = "public_repo" in scopes
                        val scopeHint = when {
                            hasFullRepo -> "完整仓库权限（含私有）"
                            hasPublicRepo -> "仅公开仓库权限（private 不会列出）"
                            scopes.isNotEmpty() -> scopes.joinToString(" · ")
                            else -> "细粒度 Token 或权限未公开"
                        }
                        Text("权限范围：$scopeHint", style = MaterialTheme.typography.bodySmall,
                            color = if (hasFullRepo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp))
                        Text(
                            "看不到私有仓库？Classic Token 需勾选 repo；细粒度 Token 需把该私有仓库加入 Repository access 并给 Contents 只读。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )

                        Row(
                            Modifier.fillMaxWidth().padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("可访问仓库（${state.repos.size}）：", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = {
                                copy(state.repos.joinToString("\n") { it.fullName }, "全部仓库名")
                            }) { Text("复制全部") }
                        }
                        LazyColumn(Modifier.fillMaxWidth()) {
                            items(state.repos, key = { it.fullName }) { r ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { openReleases(r.fullName, r.private) }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${r.fullName}${if (r.private) " · 私有" else ""}",
                                            style = MaterialTheme.typography.bodySmall)
                                        Text("点按打开 Releases", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { copy(r.fullName, "仓库名") }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "复制 ${r.fullName}",
                                            modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.verifyToken() }) { Text("重新校验") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun SettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf(vm.token) }
    val mode by vm.themeMode.collectAsState()
    val dynamic by vm.dynamicColor.collectAsState()
    val context = LocalContext.current
    var promotedAllowed by remember { mutableStateOf(AppInstaller.canPostPromoted(context)) }
    // 从系统设置返回后刷新开关状态，避免一直显示旧值。
    LifecycleResumeEffect(context) {
        promotedAllowed = AppInstaller.canPostPromoted(context)
        onPauseOrDispose { }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                UnderlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = token,
                    onValueChange = { token = it },
                    title = "GitHub Token（可选）",
                    placeholder = "提高 API 额度 / 下载私有仓库",
                    minLines = 1,
                    maxLines = 1,
                    clearable = true,
                )
                Text("仅保存在本机。私有仓库请用细粒度 Token（Contents 只读、指定仓库）；私有附件走鉴权直连，不经过镜像加速。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("外观", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        val label = when (m) { ThemeMode.SYSTEM -> "跟随系统"; ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色" }
                        if (mode == m) Button(onClick = { vm.setThemeMode(m) }) { Text(label) }
                        else OutlinedButton(onClick = { vm.setThemeMode(m) }) { Text(label) }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("实时通知 Live Update", style = MaterialTheme.typography.bodyMedium)
                        Text(if (promotedAllowed) "已开启 · 进度显示在状态栏胶囊" else "未开启 · 点此到系统设置打开", style = MaterialTheme.typography.bodySmall, color = if (promotedAllowed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                    }
                    androidx.compose.material3.Switch(checked = promotedAllowed, onCheckedChange = { AppInstaller.openPromotedSettings(context); promotedAllowed = AppInstaller.canPostPromoted(context) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("跟随壁纸取色", style = MaterialTheme.typography.bodyMedium)
                        Text("Android 12+ 用系统动态配色", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = dynamic, onCheckedChange = { vm.setDynamicColor(it) })
                }
                Text("版本 ${com.whale.releaseboost.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveTokenAndVerify(token); onDismiss() }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
