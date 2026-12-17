package com.whale.releaseboost.ui

import android.Manifest
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Settings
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
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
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

    LaunchedEffect(ui.toast) {
        ui.toast?.let { snackbar.showSnackbar(it); vm.consumeToast() }
    }
    LaunchedEffect(ui.error) {
        ui.error?.let { snackbar.showSnackbar(it) }
    }

    if (showSettings) {
        SettingsDialog(vm, onDismiss = { showSettings = false })
    }
    if (showDownloads) {
        DownloadsDialog(
            vm = vm,
            files = downloads,
            onDismiss = { showDownloads = false },
            onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        )
    }
    if (showScanner) {
        Dialog(
            onDismissRequest = { showScanner = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                QrScanner(
                    onResult = { raw ->
                        showScanner = false
                        val url = extractGithubUrl(raw)
                        vm.onInputChange(url)
                        vm.loadReleases(force = false)
                        scope.launch { snackbar.showSnackbar("已从扫码填入链接") }
                    },
                    onClose = { showScanner = false },
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Release 加速下载") },
                actions = {
                    IconButton(onClick = {
                        vm.refreshDownloads()
                        showDownloads = true
                    }) {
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
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = ui.input,
                    onValueChange = vm::onInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("GitHub 仓库或 Release 链接") },
                    placeholder = { Text("github.com/owner/repo 或 releases/tag/v1.0") },
                    singleLine = true,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { requestCamera.launch(Manifest.permission.CAMERA) }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "扫码填入链接")
                            }
                            if (ui.input.isNotEmpty()) {
                                IconButton(onClick = { vm.onInputChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "清空链接")
                                }
                            }
                            IconButton(onClick = {
                                clipboard.getText()?.let {
                                    vm.onInputChange(it.text)
                                }
                            }) { Icon(Icons.Default.ContentPaste, contentDescription = "粘贴") }
                        }
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.loadReleases(force = false) },
                        modifier = Modifier.weight(1f),
                        enabled = !ui.loading,
                    ) { Text("查找 Release") }
                    OutlinedButton(
                        onClick = { vm.loadReleases(force = true) },
                        modifier = Modifier.weight(1f),
                        enabled = !ui.loading,
                    ) { Text("强制刷新") }
                }
                if (ui.loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(8.dp))
                        Text("正在查询…")
                    }
                }
                if (ui.querySource.isNotBlank() && !ui.loading) {
                    Text(ui.querySource, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // App 内实时进度卡片：和通知栏 Live Update 同步，方便前台时直接看。
                if (downloading) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("正在下载 ${progress.percent}%", style = MaterialTheme.typography.titleSmall)
                                if (progress.bytesPerSecond > 0) {
                                    Text("${progress.bytesPerSecond / 1024} KB/s",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (progress.percent.coerceIn(0, 100) / 100f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                buildString {
                                    append("来源：${progress.source}")
                                    if (progress.resumed) append(" · 断点续传")
                                    if (progress.totalBytes > 0) {
                                        append(" · ${Formatter.formatShortFileSize(context, progress.downloadedBytes)}" +
                                            "/${Formatter.formatShortFileSize(context, progress.totalBytes)}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            items(ui.releases, key = { it.tag }) { release ->
                ReleaseCard(
                    release = release,
                    expanded = expandedTag == release.tag,
                    onToggle = { expandedTag = if (expandedTag == release.tag) null else release.tag },
                    onDownload = { asset ->
                        val pair = parseRepoInput(ui.input)
                        vm.downloadAsset(
                            asset,
                            owner = pair?.first ?: "",
                            repoName = pair?.second ?: "",
                            siblings = release.assets,
                        )
                    },
                )
            }
        }
    }
}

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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                )
            }
            if (release.notes.isNotBlank()) {
                Text(
                    release.notes.take(300),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                )
            }
            if (expanded) {
                val ranked = AssetRanker.rank(release.assets)
                val recommendedCount = ranked.count { it.tag == AssetTag.RECOMMENDED }
                Text("资产（${release.assets.size}）", style = MaterialTheme.typography.labelLarge)
                ranked.forEach { ra ->
                    AssetRow(ra, onDownload)
                }
                if (recommendedCount > 0) {
                    Text(
                        "已为你高亮推荐当前设备的安装包，其它包同样可下载",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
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
    val surface = MaterialTheme.colorScheme.surface
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (recommended) MaterialTheme.colorScheme.primaryContainer else surface,
        ),
        border = if (recommended) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        asset.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (recommended) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    when (ra.tag) {
                        AssetTag.RECOMMENDED -> TagBadge("推荐本机", MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.onPrimary)
                        AssetTag.UNIVERSAL -> TagBadge("通用", MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.onSecondary)
                        AssetTag.NON_APK -> TagBadge("非安装包", MaterialTheme.colorScheme.outline,
                            MaterialTheme.colorScheme.surface)
                        else -> Unit
                    }
                }
                Text(
                    buildString {
                        if (asset.size > 0) append(Formatter.formatShortFileSize(context, asset.size))
                        if (asset.downloadCount > 0) append(" · ${asset.downloadCount} 次下载")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (recommended) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onDownload(asset) }) {
                Icon(Icons.Default.Download, contentDescription = "下载")
            }
        }
    }
}

@Composable
private fun TagBadge(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier.background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun DownloadsDialog(
    vm: MainViewModel,
    files: List<PublicDownload>,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部下载") },
            text = { Text("将删除 ${files.size} 个已下载文件，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    val n = vm.clearDownloads()
                    confirmClear = false
                    onMessage("已删除 $n 个文件")
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("下载管理") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (files.isEmpty()) {
                    Text("还没有已下载的文件", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(
                        "共 ${files.size} 个文件 · ${Formatter.formatShortFileSize(context, files.sumOf { it.size })}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    LazyColumn(Modifier.fillMaxWidth().sizeIn(maxHeight = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(files, key = { it.uri.toString() }) { item ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        buildString {
                                            append(Formatter.formatShortFileSize(context, item.size))
                                            append(" · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.lastModified))}")
                                            if (item.fromUpdate) append(" · 更新包")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    if (item.name.endsWith(".apk", true)) {
                                        if (!AppInstaller.canInstall(context)) {
                                            AppInstaller.openInstallPermission(context)
                                        } else {
                                            AppInstaller.installUri(context, item.uri)
                                        }
                                    } else {
                                        AppInstaller.openUri(context, item.uri)
                                    }
                                }) { Icon(Icons.Default.OpenInNew, contentDescription = "打开/安装") }
                                IconButton(onClick = {
                                    if (vm.deleteDownload(item)) onMessage("已删除 ${item.name}")
                                }) { Icon(Icons.Default.Delete, contentDescription = "删除") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (files.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("清空全部") }
            }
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
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("GitHub Token（可选）") },
                    placeholder = { Text("提高 API 额度 / 下载私有仓库") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Text(
                    "仅保存在本机。私有仓库请用细粒度 Token（Contents 只读、指定仓库）；" +
                        "私有附件走鉴权直连，不经过镜像加速，凭据不会外泄。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("外观", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        val label = when (m) {
                            ThemeMode.SYSTEM -> "跟随系统"
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                        }
                        if (mode == m) {
                            Button(onClick = { vm.setThemeMode(m) }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { vm.setThemeMode(m) }) { Text(label) }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("实时通知 Live Update", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (promotedAllowed) "已开启 · 下载进度显示在状态栏胶囊" else "未开启 · 点此到系统设置打开",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (promotedAllowed) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.error,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = promotedAllowed,
                        onCheckedChange = {
                            AppInstaller.openPromotedSettings(context)
                            promotedAllowed = AppInstaller.canPostPromoted(context)
                        },
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("跟随壁纸取色", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Android 12+ 用系统动态配色",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = dynamic,
                        onCheckedChange = { vm.setDynamicColor(it) },
                    )
                }

                Text(
                    "版本 ${com.whale.releaseboost.BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.token = token; onDismiss() }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
