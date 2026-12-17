package com.whale.releaseboost.ui

import android.Manifest
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar as CouiNavigationBar
import com.whale.releaseboost.CouiGate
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
    var expandedTag by remember { mutableStateOf<String?>(null) }
    val requestCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showScanner = true
        else scope.launch { snackbar.showSnackbar("需要相机权限才能扫码") }
    }
    val downloads by vm.downloads.collectAsState()
    val downloading by DownloadService.active.collectAsState()
    val progress by DownloadService.progress.collectAsState()

    LaunchedEffect(ui.toast) { ui.toast?.let { snackbar.showSnackbar(it); vm.consumeToast() } }
    LaunchedEffect(ui.error) { ui.error?.let { snackbar.showSnackbar(it) } }

    if (showSettings) SettingsDialog(vm, onDismiss = { showSettings = false })
    if (showDownloads) {
        DownloadsDialog(
            vm = vm, files = downloads, onDismiss = { showDownloads = false },
            onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        )
    }
    if (showTokenCheck) TokenCheckDialog(vm, onDismiss = { showTokenCheck = false })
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
    val backdrop = rememberCouiBackdropSafe()
    val navItems = listOf(
        CouiNavigationItem("下载", Icons.Default.Download, Icons.Default.Download),
        CouiNavigationItem("收藏", Icons.Default.Star, Icons.Default.Star),
        CouiNavigationItem("历史", Icons.Default.History, Icons.Default.History),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Release 加速下载") },
                actions = {
                    IconButton(onClick = { vm.refreshDownloads(); showDownloads = true }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "下载管理")
                    }
                    IconButton(onClick = { vm.checkSelfUpdate() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "检查更新")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            val canUseCoui = CouiGate.enabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                backdrop != null
            if (canUseCoui && backdrop != null) {
                val renderer = remember {
                    runCatching { com.itos.coui.effect.CouiFloatingRenderer() }
                        .getOrElse { CouiGate.disable("CouiFloatingRenderer 构造失败", it); null }
                }
                if (renderer != null) {
                    try {
                        CouiNavigationBar(
                            items = navItems,
                            selectedIndex = tab.ordinal,
                            backdrop = backdrop,
                            renderer = renderer,
                            visible = true,
                            onSelection = { i: Int -> tab = Tab.entries[i] },
                        )
                    } catch (t: Throwable) {
                        CouiGate.disable("CouiNavigationBar 渲染失败", t)
                        FallbackBottomBar(tab, onSelect = { tab = it })
                    }
                } else {
                    FallbackBottomBar(tab, onSelect = { tab = it })
                }
            } else {
                FallbackBottomBar(tab, onSelect = { tab = it })
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .then(if (CouiGate.enabled && backdrop != null) {
                    runCatching { Modifier.couiBackdrop(backdrop) }
                        .getOrElse { CouiGate.disable("couiBackdrop 应用失败", it); Modifier }
                } else Modifier)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (tab) {
                Tab.DOWNLOAD -> DownloadTab(
                    vm = vm, ui = ui, expandedTag = expandedTag,
                    onExpand = { expandedTag = if (expandedTag == it) null else it },
                    onScan = { requestCamera.launch(Manifest.permission.CAMERA) },
                    onPaste = { clipboard.getText()?.let { vm.onInputChange(it.text) } },
                    downloading = downloading, progress = progress,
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
                Tab.FAVORITE -> FavoriteTab(vm, onGotoDownload = { tab = Tab.DOWNLOAD }, onTokenCheck = { showTokenCheck = true }, scope, snackbar)
                Tab.HISTORY -> HistoryTab(vm, onGotoDownload = { tab = Tab.DOWNLOAD }, scope, snackbar)
            }
        }
    }
}

@Composable
private fun rememberCouiBackdropSafe(): CouiBackdrop? {
    if (!CouiGate.enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    return try {
        rememberCouiBackdrop()
    } catch (t: Throwable) {
        CouiGate.disable("rememberCouiBackdrop 失败", t)
        null
    }
}

@Composable
private fun FallbackBottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar {
        Tab.entries.forEach { t ->
            val label = when (t) { Tab.DOWNLOAD -> "下载"; Tab.FAVORITE -> "收藏"; Tab.HISTORY -> "历史" }
            NavigationBarItem(
                selected = current == t,
                onClick = { onSelect(t) },
                icon = {
                    Icon(
                        when (t) { Tab.DOWNLOAD -> Icons.Default.Download; Tab.FAVORITE -> Icons.Default.Star; Tab.HISTORY -> Icons.Default.History },
                        contentDescription = null,
                    )
                },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun DownloadTab(
    vm: MainViewModel,
    ui: com.whale.releaseboost.MainUiState,
    expandedTag: String?,
    onExpand: (String) -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
    downloading: Boolean,
    progress: com.whale.releaseboost.data.DownloadProgress,
    onDownload: (Asset, String) -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = ui.input,
                onValueChange = vm::onInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("GitHub 仓库或 Release 链接") },
                placeholder = { Text("github.com/owner/repo 或 releases/tag/v1.0") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        IconButton(onClick = onScan) { Icon(Icons.Default.QrCodeScanner, contentDescription = "扫码填入链接") }
                        if (ui.input.isNotEmpty()) {
                            IconButton(onClick = { vm.onInputChange("") }) { Icon(Icons.Default.Close, contentDescription = "清空链接") }
                        }
                        IconButton(onClick = onPaste) { Icon(Icons.Default.ContentPaste, contentDescription = "粘贴") }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(8.dp))
                    Text("正在查询…")
                }
            }
            if (ui.querySource.isNotBlank() && !ui.loading) {
                Text(ui.querySource, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (downloading) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("正在下载 ${progress.percent}%", style = MaterialTheme.typography.titleSmall)
                            if (progress.bytesPerSecond > 0) {
                                Text("${progress.bytesPerSecond / 1024} KB/s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        LinearProgressIndicator(progress = { progress.percent.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth())
                        Text(
                            buildString {
                                append("来源：${progress.source}")
                                if (progress.resumed) append(" · 断点续传")
                                if (progress.totalBytes > 0) append(" · ${Formatter.formatShortFileSize(context, progress.downloadedBytes)}/${Formatter.formatShortFileSize(context, progress.totalBytes)}")
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        items(ui.releases, key = { it.tag }) { release ->
            ReleaseCard(
                release = release,
                expanded = expandedTag == release.tag,
                onToggle = { onExpand(release.tag) },
                onDownload = { asset -> onDownload(asset, release.tag) },
            )
        }
    }
}

@Composable
private fun FavoriteTab(
    vm: MainViewModel,
    onGotoDownload: () -> Unit,
    onTokenCheck: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbar: SnackbarHostState,
) {
    val favorites by vm.favorites.collectAsState()
    val cache by vm.cacheInfo.collectAsState()
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(4.dp)); Text("收藏的仓库", style = MaterialTheme.typography.titleMedium) }
        if (favorites.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有收藏", style = MaterialTheme.typography.bodyMedium)
                        Text("在「下载」页查询仓库后点收藏，下次一键查更新", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(favorites, key = { "${it.owner}/${it.repo}" }) { f ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${f.owner}/${f.repo}", style = MaterialTheme.typography.titleSmall)
                    Text("上次版本 ${f.lastVersion.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.checkFavoriteUpdate(f); onGotoDownload() }) { Text("查更新") }
                        OutlinedButton(onClick = { vm.toggleFavorite(f.owner, f.repo) }) { Text("取消收藏") }
                    }
                }
            }
        }
        item {
            Text("工具", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    ToolRow("校验 Token · 查看可访问仓库", Icons.Default.Settings) { onTokenCheck() }
                    HorizontalDivider()
                    ToolRow("清空缓存（${cache.first} 项 · ${Formatter.formatShortFileSize(context, cache.second)}）", Icons.Default.Delete) {
                        scope.launch {
                            val r = vm.clearCache()
                            snackbar.showSnackbar("已清理 ${r.files} 个临时文件")
                        }
                    }
                    HorizontalDivider()
                    ToolRow("检查更新", Icons.Default.Refresh) { vm.checkSelfUpdate() }
                }
            }
        }
    }
}

@Composable
private fun ToolRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = onClick) { Icon(Icons.Default.OpenInNew, contentDescription = label) }
    }
}

@Composable
private fun HistoryTab(
    vm: MainViewModel,
    onGotoDownload: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbar: SnackbarHostState,
) {
    val history by vm.history.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("清空下载历史") },
            text = { Text("将删除全部 ${history.size} 条历史记录，不影响已下载文件。") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirm = false; scope.launch { snackbar.showSnackbar("历史已清空") } }) { Text("确认") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
        )
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("下载历史", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (history.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("清空") }
            }
        }
        items(history, key = { "${it.owner}/${it.repo}|${it.version}|${it.name}|${it.time}" }) { h ->
            Card(Modifier.fillMaxWidth().clickableRow {
                vm.onInputChange("https://github.com/${h.owner}/${h.repo}")
                onGotoDownload()
                vm.loadReleases(force = false)
            }) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("${h.owner}/${h.repo}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${h.version} · ${h.name} · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(h.time))}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (history.isEmpty()) {
            item { Text("还没有下载历史", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

@Composable
private fun ReleaseCard(
    release: Release,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDownload: (Asset) -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(release.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildString {
                            append(release.tag)
                            if (release.prerelease) append(" · 预发布")
                            if (release.publishedAt.isNotBlank()) append(" · ${release.publishedAt.take(10)}")
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
            if (release.notes.isNotBlank()) {
                Text(release.notes.take(300), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4)
            }
            if (expanded) {
                val ranked = AssetRanker.rank(release.assets)
                val recommendedCount = ranked.count { it.tag == AssetTag.RECOMMENDED }
                Text("资产（${release.assets.size}）", style = MaterialTheme.typography.labelLarge)
                ranked.forEach { ra -> AssetRow(ra, onDownload) }
                if (recommendedCount > 0) {
                    Text("已为你高亮推荐当前设备的安装包，其它包同样可下载", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun AssetRow(ra: RankedAsset, onDownload: (Asset) -> Unit) {
    val asset = ra.asset
    val context = LocalContext.current
    val recommended = ra.tag == AssetTag.RECOMMENDED
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (recommended) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        border = if (recommended) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        asset.name, style = MaterialTheme.typography.bodyMedium,
                        color = if (recommended) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    when (ra.tag) {
                        AssetTag.RECOMMENDED -> TagBadge("推荐本机", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                        AssetTag.UNIVERSAL -> TagBadge("通用", MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
                        AssetTag.NON_APK -> TagBadge("非安装包", MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.surface)
                        else -> Unit
                    }
                }
                Text(
                    buildString {
                        if (asset.size > 0) append(Formatter.formatShortFileSize(context, asset.size))
                        if (asset.downloadCount > 0) append(" · ${asset.downloadCount} 次下载")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (recommended) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onDownload(asset) }) { Icon(Icons.Default.Download, contentDescription = "下载") }
        }
    }
}

@Composable
private fun TagBadge(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = fg,
        modifier = Modifier.background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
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
                                            append(" · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.lastModified))}")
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
                                IconButton(onClick = { if (vm.deleteDownload(item)) onMessage("已删除 ${item.name}") }) { Icon(Icons.Default.Delete, contentDescription = "删除") }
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
private fun TokenCheckDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val state by vm.tokenCheck.collectAsState()
    LaunchedEffect(Unit) { vm.verifyToken() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Token 校验") },
        text = {
            Column(Modifier.fillMaxWidth().sizeIn(maxHeight = 420.dp)) {
                when {
                    state.checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(8.dp)); Text("正在校验…")
                    }
                    state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error)
                    else -> {
                        Text("已登录：${state.login}", style = MaterialTheme.typography.titleSmall)
                        Text("可访问仓库（${state.repos.size}）：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                        LazyColumn(Modifier.fillMaxWidth()) {
                            items(state.repos) { r -> Text("· $r", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = token, onValueChange = { token = it },
                    label = { Text("GitHub Token（可选）") },
                    placeholder = { Text("提高 API 额度 / 下载私有仓库") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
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
        confirmButton = { TextButton(onClick = { vm.token = token; onDismiss() }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
