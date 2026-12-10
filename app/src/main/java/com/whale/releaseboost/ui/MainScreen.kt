package com.whale.releaseboost.ui

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckForUpdate
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.whale.releaseboost.MainViewModel
import com.whale.releaseboost.R
import com.whale.releaseboost.data.Asset
import com.whale.releaseboost.data.Release
import com.whale.releaseboost.data.parseRepoInput
import com.whale.releaseboost.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var expandedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ui.toast) {
        ui.toast?.let { snackbar.showSnackbar(it); vm.consumeToast() }
    }
    LaunchedEffect(ui.error) {
        ui.error?.let { snackbar.showSnackbar(it) }
    }

    if (showSettings) {
        SettingsDialog(vm, onDismiss = { showSettings = false })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Release 加速下载") },
                actions = {
                    IconButton(onClick = { vm.checkSelfUpdate() }) {
                        Icon(Icons.Default.CheckForUpdate, contentDescription = "检查更新")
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
                        IconButton(onClick = {
                            clipboard.getText()?.let {
                                vm.onInputChange(it.text)
                            }
                        }) { Icon(Icons.Default.ContentPaste, contentDescription = "粘贴") }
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
                Text("资产（${release.assets.size}）", style = MaterialTheme.typography.labelLarge)
                release.assets.forEach { asset ->
                    AssetRow(asset, onDownload)
                }
            }
        }
    }
}

@Composable
private fun AssetRow(asset: Asset, onDownload: (Asset) -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(asset.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                buildString {
                    if (asset.size > 0) append(Formatter.formatShortFileSize(context, asset.size))
                    if (asset.downloadCount > 0) append(" · ${asset.downloadCount} 次下载")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onDownload(asset) }) {
            Icon(Icons.Default.Download, contentDescription = "下载")
        }
    }
}

@Composable
private fun SettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf(vm.token) }
    val mode by vm.themeMode.collectAsState()
    val dynamic by vm.dynamicColor.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("GitHub Token（可选）") },
                    placeholder = { Text("提高 API 额度，仅保存在本机") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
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
