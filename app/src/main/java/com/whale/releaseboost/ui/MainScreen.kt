package com.whale.releaseboost.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.dialog.LoadingDialog
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar as CouiNavigationBar
import com.itos.coui.progressbar.CouiConicProgressRenderer
import com.itos.coui.progressbar.ProgressBar as CouiProgressBar
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.switch.Switch as CouiSwitch
import com.itos.coui.textfield.UnderlinedTextField
import com.itos.coui.theme.LocalCouiDarkTheme
import com.whale.releaseboost.BuildConfig
import com.whale.releaseboost.MainUiState
import com.whale.releaseboost.MainViewModel
import com.whale.releaseboost.SelfUpdateState
import com.whale.releaseboost.data.Asset
import com.whale.releaseboost.data.AssetRanker
import com.whale.releaseboost.data.AssetTag
import com.whale.releaseboost.data.FavoriteRepo
import com.whale.releaseboost.data.HistoryEntry
import com.whale.releaseboost.data.PublicDownload
import com.whale.releaseboost.data.RankedAsset
import com.whale.releaseboost.data.Release
import com.whale.releaseboost.data.RepoStore.TokenRepo
import com.whale.releaseboost.data.extractGithubUrl
import com.whale.releaseboost.data.parseRepoInput
import com.whale.releaseboost.service.DownloadService
import com.whale.releaseboost.service.DownloadTaskInfo
import com.whale.releaseboost.theme.ThemeMode
import com.whale.releaseboost.util.AppInstaller
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Tab { DOWNLOAD, FAVORITE, HISTORY }

private enum class HistorySegment { RECORDS, FILES }

/** 设置页的子页面；NONE 表示设置根页。 */
private enum class SettingsSub { NONE, TOKEN, UPDATE }

/** Snackbar 提示类型：决定左侧图标与颜色（错误不再配成功对勾）。 */
private enum class NoticeKind { OK, INFO, ERROR }

private class NoticeVisuals(
    override val message: String,
    val kind: NoticeKind,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = SnackbarDuration.Short
}

private suspend fun SnackbarHostState.notify(message: String, kind: NoticeKind = NoticeKind.OK) {
    showSnackbar(NoticeVisuals(message, kind))
}

private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault())
private val FULL_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

/**
 * 悬浮底栏给正文留的净空（胶囊 56dp + 内边距 16dp + 底距 12dp + 8dp 兜底，取 88dp）。
 * 这段留白必须放在各页 LazyColumn 的 contentPadding 里，不能在外层 Box 上 padding：
 * 外层 padding 会把正文视口裁在胶囊上沿，玻璃底下永远只有纯页面底色，凝光就退化成实心白胶囊。
 */
private val BottomBarClearance = 88.dp

/** 三个底栏页统一的列表内边距：滚到底时末项停在胶囊上方（88 + 16），滚动途中内容从玻璃胶囊下面穿过。 */
private val TabListPadding = PaddingValues(top = 2.dp, bottom = BottomBarClearance + 16.dp)

private fun formatTime(millis: Long, fmt: DateTimeFormatter): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fmt)

/**
 * 把 Release 原文里的 Markdown 标记清成可读纯文本（只用于展示，不改数据）。
 * 标题井号、列表符号、加粗/斜体、行内代码、链接与图片、HTML 标签、代码围栏都去掉，
 * 列表项换成「· 」，避免卡片预览里满屏 ## / ###。
 */
private fun plainNotes(raw: String): String {
    if (raw.isBlank()) return ""
    val lines = ArrayList<String>()
    var inCode = false
    for (line in raw.lines()) {
        val t = line.trim()
        if (t.startsWith("```")) { inCode = !inCode; continue }
        if (inCode) { if (t.isNotEmpty()) lines.add(t); continue }
        if (t.isEmpty()) { if (lines.isNotEmpty() && lines.last().isNotEmpty()) lines.add(""); continue }
        // 分隔线（--- / *** / ___）整行丢掉
        if (t.matches(Regex("^[-*_]{3,}$"))) continue
        var s = t
        s = s.replace(Regex("^#{1,6}\\s*"), "")
        s = s.replace(Regex("^>\\s*"), "")
        s = s.replace(Regex("^[-*+]\\s+"), "· ")
        s = s.replace(Regex("^\\d+[.)]\\s+"), "")
        s = s.replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
        s = s.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "\$1")
        s = s.replace(Regex("`([^`]*)`"), "\$1")
        s = s.replace(Regex("(\\*\\*|__|~~|\\*|_)"), "")
        s = s.replace(Regex("<[^>]+>"), "")
        s = s.trim()
        if (s.isNotEmpty()) lines.add(s)
    }
    // 连续空行只留一个
    val out = StringBuilder()
    for (l in lines) {
        if (l.isEmpty()) {
            if (out.isNotEmpty() && !out.endsWith("\n\n")) out.append('\n')
        } else {
            if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
            out.append(l)
        }
    }
    return out.toString().trim()
}

/** 配色集合：正文用 COUI 页面配色，状态色/渐变为设计稿新增的少量扩展色。 */
@Immutable
private data class AppColors(
    val dark: Boolean,
    val page: CouiPageColors,
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val teal: Color,
) {
    val title: Color get() = page.title
    val summary: Color get() = page.summary
    val accent: Color get() = page.accent
    val card: Color get() = page.card
    val divider: Color get() = page.divider
    val faint: Color get() = page.summary.copy(alpha = 0.62f)
    val well: Color get() = page.title.copy(alpha = if (dark) 0.07f else 0.045f)
    val accentSoft: Color get() = page.accent.copy(alpha = if (dark) 0.18f else 0.11f)
    val okSoft: Color get() = ok.copy(alpha = if (dark) 0.16f else 0.12f)
    val warnSoft: Color get() = warn.copy(alpha = if (dark) 0.18f else 0.14f)
    val dangerSoft: Color get() = danger.copy(alpha = if (dark) 0.16f else 0.10f)
    val gradient: Brush = Brush.linearGradient(listOf(page.accent, teal))
}

private fun buildAppColors(dark: Boolean, page: CouiPageColors) = AppColors(
    dark = dark,
    page = page,
    ok = if (dark) Color(0xFF3DDC97) else Color(0xFF12A35C),
    warn = if (dark) Color(0xFFFFB057) else Color(0xFFE8833A),
    danger = if (dark) Color(0xFFFF6B70) else Color(0xFFE5484D),
    teal = if (dark) Color(0xFF2FE0CE) else Color(0xFF16C8B6),
)

private val AvatarGradients = listOf(
    listOf(Color(0xFF1B7BFF), Color(0xFF16C8B6)),
    listOf(Color(0xFF7B61FF), Color(0xFF4DA3FF)),
    listOf(Color(0xFFF59E0B), Color(0xFFF97362)),
    listOf(Color(0xFF10B981), Color(0xFF22D3EE)),
)

private fun avatarBrush(key: String): Brush {
    val idx = (key.hashCode() and 0x7fffffff) % AvatarGradients.size
    return Brush.linearGradient(AvatarGradients[idx])
}

/** 高亮/推荐态用渐变底，普通态用中性底色；两分支类型不同（Brush / Color），不能直接写进 background(if ...)。 */
private fun Modifier.tintBackground(colors: AppColors, gradient: Boolean): Modifier =
    then(if (gradient) Modifier.background(colors.gradient) else Modifier.background(colors.well))

@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.DOWNLOAD) }
    var historySegment by remember { mutableStateOf(HistorySegment.RECORDS) }
    var settingsOpen by remember { mutableStateOf(false) }
    // 设置页当前打开的子页：Token 校验与仓库列表 / 软件更新 / 无（设置根页）
    var settingsSub by remember { mutableStateOf(SettingsSub.NONE) }
    var showScanner by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmClearFiles by remember { mutableStateOf(false) }
    var confirmCancelTask by remember { mutableStateOf<DownloadTaskInfo?>(null) }
    // 版本展开状态：默认展开最新版资产；日志展开按版本独立保存，与资产展开互不影响。
    var expandedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedNotesTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 上一次重置展开状态时对应的仓库：同仓库刷新保持用户的展开状态，换仓库才重置。
    var expandedForRepo by remember { mutableStateOf("") }

    val requestCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showScanner = true
        else scope.launch { snackbar.notify("需要相机权限才能扫码", NoticeKind.ERROR) }
    }
    val downloads by vm.downloads.collectAsState()
    val historyList by vm.history.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val downloadTasks by DownloadService.tasks.collectAsState()
    val downloadError by DownloadService.error.collectAsState()
    // 凝光卡片配色：跟随 CouiTheme 的深浅状态，与财联社 CouiPageDefaults.themeColors 一致。
    // themeColors 本身是 @Composable，必须在组合作用域直接调用（不能塞进 remember 的 lambda）。
    val couiDark = LocalCouiDarkTheme.current == true
    val couiColors = CouiPageDefaults.themeColors(couiDark)
    val colors = remember(couiDark, couiColors) { buildAppColors(couiDark, couiColors) }

    LaunchedEffect(ui.toast) { ui.toast?.let { snackbar.notify(it, NoticeKind.OK); vm.consumeToast() } }
    LaunchedEffect(ui.error) {
        ui.error?.let {
            snackbar.notify(it, NoticeKind.ERROR)
            // 弹完即清空：否则同样的错误第二次出现时 StateFlow 值没变，不会再弹提示。
            vm.consumeError()
        }
    }
    LaunchedEffect(downloadError) {
        downloadError?.let {
            // 正在下载自更新时把失败同步到更新页状态，避免更新页一直停在「下载中」。
            vm.onDownloadFailed(it)
            snackbar.notify("下载失败：$it", NoticeKind.ERROR)
            DownloadService.clearError()
        }
    }
    // 换仓库（loadedKey 变化）时默认展开最新版资产并清空日志展开；同仓库刷新保持用户原来的展开状态。
    LaunchedEffect(ui.loadedKey, ui.releases) {
        val first = ui.releases.firstOrNull() ?: return@LaunchedEffect
        if (ui.loadedKey != expandedForRepo) {
            expandedTags = setOf(first.tag)
            expandedNotesTags = emptySet()
            expandedForRepo = ui.loadedKey
        } else if (expandedTags.none { tag -> ui.releases.any { it.tag == tag } }) {
            expandedTags = setOf(first.tag)
        }
    }

    BackHandler(enabled = settingsOpen) {
        if (settingsSub != SettingsSub.NONE) settingsSub = SettingsSub.NONE else settingsOpen = false
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("清空下载记录") },
            text = { Text("将删除全部 ${historyList.size} 条下载记录，不影响已下载文件。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory(); confirmClearHistory = false
                    scope.launch { snackbar.notify("下载记录已清空", NoticeKind.OK) }
                }) { Text("确认") }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("取消") } },
        )
    }
    if (confirmClearFiles) {
        AlertDialog(
            onDismissRequest = { confirmClearFiles = false },
            title = { Text("清空全部下载") },
            text = { Text("将删除 ${downloads.size} 个已下载文件，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    val n = vm.clearDownloads(); confirmClearFiles = false
                    scope.launch { snackbar.notify("已删除 $n 个文件", NoticeKind.OK) }
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { confirmClearFiles = false }) { Text("取消") } },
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
                    // 取消的是自更新包时同步结束「下载中」状态，更新页才能重新点下载。
                    if (task.isUpdate) vm.onDownloadFailed("已取消下载")
                    confirmCancelTask = null
                    scope.launch { snackbar.notify("已取消下载 ${task.name}", NoticeKind.INFO) }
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
                        settingsOpen = false
                        vm.loadReleases(force = false)
                        scope.launch { snackbar.notify("已从扫码填入链接", NoticeKind.INFO) }
                    },
                    onClose = { showScanner = false },
                )
            }
        }
    }

    // COUI 凝光底栏需要正文背景源；正文节点挂到这个源上，底栏在源之外采样。
    val backdrop = rememberCouiBackdrop()
    val navItems = listOf(
        CouiNavigationItem("下载", Icons.Default.Download, Icons.Default.Download),
        CouiNavigationItem("收藏", Icons.Default.Star, Icons.Default.Star),
        CouiNavigationItem("历史", Icons.Default.Schedule, Icons.Default.Schedule),
    )

    val updatesCount = favorites.count { it.latestVersion.isNotBlank() && it.latestVersion != it.lastVersion }
    val favoritesSubtitle = when {
        favorites.isEmpty() -> "还没有收藏的仓库"
        updatesCount > 0 -> "${favorites.size} 个仓库 · $updatesCount 个有新版本"
        else -> "${favorites.size} 个仓库 · 暂无新版本"
    }
    val historyActionLabel = when {
        historySegment == HistorySegment.RECORDS && historyList.isNotEmpty() -> "清空"
        historySegment == HistorySegment.FILES && downloads.isNotEmpty() -> "清空全部"
        else -> null
    }
    val historyActionColor = if (historySegment == HistorySegment.FILES) colors.danger else colors.summary

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.page.background,
            topBar = {
                when {
                    settingsOpen -> SettingsHeader(
                        colors = colors,
                        title = when (settingsSub) {
                            SettingsSub.TOKEN -> "Token 校验与仓库列表"
                            SettingsSub.UPDATE -> "软件更新"
                            SettingsSub.NONE -> "设置"
                        },
                        onBack = {
                            if (settingsSub != SettingsSub.NONE) settingsSub = SettingsSub.NONE else settingsOpen = false
                        },
                    )
                    tab == Tab.DOWNLOAD -> DownloadHeader(colors)
                    tab == Tab.FAVORITE -> FavoritesHeader(colors, favoritesSubtitle) {
                        settingsOpen = true
                        settingsSub = SettingsSub.NONE
                    }
                    else -> HistoryHeader(colors, historyActionLabel, historyActionColor) {
                        if (historySegment == HistorySegment.RECORDS) confirmClearHistory = true else confirmClearFiles = true
                    }
                }
            },
            // 提示卡抬到悬浮底栏上方，避免与底栏重叠/被遮挡；外观用圆角卡片，不再用默认黑条。
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier.padding(bottom = if (settingsOpen) 16.dp else 96.dp, start = 24.dp, end = 24.dp),
                ) { data ->
                    // 提示类型决定左侧图标与颜色：错误用警示三角 + 警示色，不再套成功对勾。
                    val kind = (data.visuals as? NoticeVisuals)?.kind ?: NoticeKind.OK
                    val icon = when (kind) {
                        NoticeKind.OK -> Icons.Default.CheckCircle
                        NoticeKind.INFO -> CouiIcons.Filled.Info
                        NoticeKind.ERROR -> Icons.Default.Warning
                    }
                    val iconTint = when (kind) {
                        NoticeKind.OK -> colors.ok
                        NoticeKind.INFO -> colors.accent
                        NoticeKind.ERROR -> colors.danger
                    }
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
                                icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
        ) { padding ->
            // 采样源要覆盖整个正文视口（含悬浮底栏下方）：正文不再在外层留白，
            // 底栏净空交给各页 LazyColumn 的 contentPadding，这样列表能滚到胶囊底下，
            // 凝光材质才有真实内容可采样，胶囊轮廓也能完整地压在内容之上。
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .couiBackdrop(backdrop)
                    .background(colors.page.background)
            ) {
                if (settingsOpen) {
                    when (settingsSub) {
                        SettingsSub.TOKEN -> TokenScreen(
                            vm = vm,
                            colors = colors,
                            onMessage = { msg -> scope.launch { snackbar.notify(msg, NoticeKind.OK) } },
                            onAutoFill = { fullName ->
                                // 从 Token 子页一步回到下载页：填好链接并立即查询，不再跳出 App。
                                vm.onInputChange("https://github.com/$fullName")
                                settingsSub = SettingsSub.NONE
                                settingsOpen = false
                                tab = Tab.DOWNLOAD
                                vm.loadReleases(force = false)
                            },
                        )
                        SettingsSub.UPDATE -> UpdateScreen(
                            vm = vm,
                            colors = colors,
                            tasks = downloadTasks,
                            onMessage = { msg -> scope.launch { snackbar.notify(msg, NoticeKind.ERROR) } },
                        )
                        SettingsSub.NONE -> SettingsScreen(
                            vm = vm,
                            colors = colors,
                            onOpenToken = { settingsSub = SettingsSub.TOKEN },
                            onOpenUpdate = { settingsSub = SettingsSub.UPDATE },
                            onMessage = { msg -> scope.launch { snackbar.notify(msg, NoticeKind.OK) } },
                        )
                    }
                } else {
                    when (tab) {
                        Tab.DOWNLOAD -> DownloadTab(
                            vm = vm,
                            ui = ui,
                            colors = colors,
                            favorites = favorites,
                            expandedTags = expandedTags,
                            onToggleRelease = { tag ->
                                expandedTags = if (tag in expandedTags) expandedTags - tag else expandedTags + tag
                            },
                            expandedNotesTags = expandedNotesTags,
                            onToggleNotes = { tag ->
                                expandedNotesTags = if (tag in expandedNotesTags) expandedNotesTags - tag else expandedNotesTags + tag
                            },
                            onLoadMore = { vm.loadMore() },
                            onScan = { requestCamera.launch(Manifest.permission.CAMERA) },
                            onPaste = {
                                val text = clipboard.getText()?.text
                                if (text.isNullOrBlank()) {
                                    scope.launch { snackbar.notify("剪贴板里没有链接", NoticeKind.INFO) }
                                } else {
                                    vm.onInputChange(extractGithubUrl(text))
                                    vm.loadReleases(force = false)
                                }
                            },
                            onToggleFavorite = { owner, repoName, version ->
                                val added = vm.toggleFavorite(owner, repoName, version)
                                scope.launch {
                                    snackbar.notify(
                                        if (added) "已收藏 $owner/$repoName" else "已取消收藏 $owner/$repoName",
                                        NoticeKind.OK,
                                    )
                                }
                            },
                            onRefresh = { vm.refreshLoaded() },
                            tasks = downloadTasks,
                            onCancel = { confirmCancelTask = it },
                            onDownload = { asset, version ->
                                // 用列表实际加载的仓库，而不是可能被用户改过的输入框。
                                val pair = parseRepoInput(ui.loadedRepo)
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
                            favorites = favorites,
                            colors = colors,
                            onOpen = { f ->
                                vm.onInputChange("https://github.com/${f.owner}/${f.repo}")
                                tab = Tab.DOWNLOAD
                                vm.loadReleases(force = false)
                            },
                            onCheck = { f -> vm.checkFavoriteUpdate(f) },
                            onRemove = { f ->
                                vm.toggleFavorite(f.owner, f.repo)
                                scope.launch { snackbar.notify("已取消收藏 ${f.owner}/${f.repo}", NoticeKind.OK) }
                            },
                        )
                        Tab.HISTORY -> HistoryTab(
                            vm = vm,
                            segment = historySegment,
                            onSegment = { historySegment = it },
                            history = historyList,
                            files = downloads,
                            colors = colors,
                            onOpenHistory = { h ->
                                vm.onInputChange("https://github.com/${h.owner}/${h.repo}")
                                tab = Tab.DOWNLOAD
                                vm.loadReleases(force = false)
                            },
                            onMessage = { msg -> scope.launch { snackbar.notify(msg, NoticeKind.OK) } },
                        )
                    }
                }
            }
        }

        // 消费者：悬浮底栏，与采样源 Box 互为兄弟节点（不是 Scaffold 的 bottomBar）。
        if (!settingsOpen) {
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

    // COUI 加载弹窗：查询 Release / 收藏查更新时显示；设置页里的自更新不弹窗，用提示卡反馈。
    LoadingDialog(visible = ui.loading && !settingsOpen, message = "正在查询 Release…")
}

// ============================ 顶栏 ============================

@Composable
private fun DownloadHeader(colors: AppColors) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
    ) {
        Text(
            "加速下载", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp, color = colors.title, lineHeight = 32.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text("GitHub Release · 多源自动测速", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.summary)
    }
}

/** 设置入口收在收藏页右上角，全局唯一。 */
@Composable
private fun FavoritesHeader(colors: AppColors, subtitle: String, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "我的收藏", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp, color = colors.title, lineHeight = 32.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.summary)
        }
        CircleIconButton(
            icon = CouiIcons.Filled.Setting, contentDescription = "设置", colors = colors,
            size = 40.dp, bg = colors.card, tint = colors.title, iconSize = 20.dp, onClick = onSettings,
        )
    }
}

@Composable
private fun HistoryHeader(colors: AppColors, actionLabel: String?, actionColor: Color, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "历史与文件", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp, color = colors.title, lineHeight = 32.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("下载记录 · 本地文件", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.summary)
        }
        if (actionLabel != null) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(actionLabel, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = actionColor)
            }
        }
    }
}

@Composable
private fun SettingsHeader(colors: AppColors, title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = CouiIcons.Filled.Back, contentDescription = "返回", colors = colors,
            size = 40.dp, bg = colors.card, tint = colors.title, iconSize = 20.dp, onClick = onBack,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
            color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// ============================ 下载页 ============================

@Composable
private fun DownloadTab(
    vm: MainViewModel,
    ui: MainUiState,
    colors: AppColors,
    favorites: List<FavoriteRepo>,
    expandedTags: Set<String>,
    onToggleRelease: (String) -> Unit,
    expandedNotesTags: Set<String>,
    onToggleNotes: (String) -> Unit,
    onLoadMore: () -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
    onToggleFavorite: (String, String, String) -> Unit,
    onRefresh: () -> Unit,
    tasks: List<DownloadTaskInfo>,
    onCancel: (DownloadTaskInfo) -> Unit,
    onDownload: (Asset, String) -> Unit,
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    // 流体云（Live Update）依赖两个系统开关：通知总开关 + 实时通知开关。
    var notificationsOn by remember { mutableStateOf(AppInstaller.notificationsEnabled(context)) }
    var promotedOn by remember { mutableStateOf(AppInstaller.canPostPromoted(context)) }
    LifecycleResumeEffect(context) {
        notificationsOn = AppInstaller.notificationsEnabled(context)
        promotedOn = AppInstaller.canPostPromoted(context)
        onPauseOrDispose { }
    }
    // 上滑接近底部自动放行下一页，配合底部「加载更多」按钮；只有用户真正上滑过才自动翻页。
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= info.totalItemsCount - 3
        }
    }
    val hasScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    LaunchedEffect(nearEnd, hasScrolled, ui.visibleCount, ui.releases.size) {
        if (nearEnd && hasScrolled && ui.visibleCount < ui.releases.size) onLoadMore()
    }

    val hasResult = ui.releases.isNotEmpty()
    val liveSynced = promotedOn && notificationsOn

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        state = listState,
        contentPadding = TabListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "search") {
            if (hasResult) {
                CompactSearchBar(
                    ui = ui, colors = colors, onInputChange = vm::onInputChange,
                    onScan = onScan, onPaste = onPaste, onSearch = { vm.loadReleases(false) },
                )
            } else {
                BigSearchCard(ui = ui, colors = colors, onInputChange = vm::onInputChange, onScan = onScan, onPaste = onPaste, onParse = { vm.loadReleases(false) })
            }
        }

        if (!hasResult) {
            // 没有解析结果时，正在下载的任务仍然置顶可见（比如清空了输入框）。
            tasks.forEach { task ->
                item(key = "task-${task.id}") {
                    DownloadTaskCard(task = task, colors = colors, liveSynced = liveSynced, onCancel = onCancel)
                }
            }
            if (ui.querySource.isNotBlank() && !ui.loading) {
                item(key = "query-source") {
                    Text(ui.querySource, fontSize = 12.sp, color = colors.summary, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            item(key = "empty") { EmptyState(colors) }
        } else {
            item(key = "repo") {
                // 仓库名取实际加载结果（输入框可能已被编辑），避免头卡与列表对不上。
                val fullName = ui.loadedRepo.ifBlank {
                    parseRepoInput(ui.input)?.let { "${it.first}/${it.second}" } ?: ui.input
                }
                val repoParts = fullName.split("/")
                val isFav = repoParts.size == 2 && favorites.any {
                    it.owner.equals(repoParts[0], true) && it.repo.equals(repoParts[1], true)
                }
                val latest = ui.releases.firstOrNull()
                RepoHeaderCard(
                    fullName = fullName,
                    latestVersion = if (ui.singleTag) "" else latest?.versionName.orEmpty(),
                    releaseCount = ui.releases.size,
                    isFavorite = isFav,
                    colors = colors,
                    onToggleFavorite = {
                        if (repoParts.size == 2) onToggleFavorite(repoParts[0], repoParts[1], latest?.versionName.orEmpty())
                    },
                    onRefresh = onRefresh,
                )
            }
            if (!promotedOn || !notificationsOn) {
                item(key = "live-banner") {
                    LiveBanner(colors = colors, notificationsOn = notificationsOn, onOpen = {
                        if (!notificationsOn) AppInstaller.openNotificationSettings(context)
                        else AppInstaller.openPromotedSettings(context)
                    })
                }
            }
            tasks.forEach { task ->
                item(key = "task-${task.id}") {
                    DownloadTaskCard(task = task, colors = colors, liveSynced = liveSynced, onCancel = onCancel)
                }
            }
            val visibleReleases = ui.releases.take(ui.visibleCount)
            itemsIndexed(visibleReleases, key = { _, r -> r.tag }) { index, release ->
                ReleaseCard(
                    release = release,
                    // 链接只筛了某个旧 tag 时，列表第一项不是最新版，不挂「最新」徽章。
                    isLatest = index == 0 && !ui.singleTag,
                    expanded = release.tag in expandedTags,
                    colors = colors,
                    notesExpanded = release.tag in expandedNotesTags,
                    onToggleNotes = { onToggleNotes(release.tag) },
                    onToggle = { onToggleRelease(release.tag) },
                    onDownload = { asset -> onDownload(asset, release.tag) },
                )
            }
            if (ui.visibleCount < ui.releases.size) {
                item(key = "load-more") {
                    LoadMoreButton(remaining = ui.releases.size - ui.visibleCount, colors = colors, onClick = onLoadMore)
                }
            }
        }
    }
}

@Composable
private fun BigSearchCard(
    ui: MainUiState,
    colors: AppColors,
    onInputChange: (String) -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
    onParse: () -> Unit,
) {
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(CouiIcons.Outlined.Search, contentDescription = null, tint = colors.summary, modifier = Modifier.size(20.dp))
                BasicTextField(
                    value = ui.input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.title),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onParse() }),
                    decorationBox = { inner ->
                        Box {
                            if (ui.input.isEmpty()) {
                                Text("粘贴仓库或 Release 链接", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            inner()
                        }
                    },
                )
                if (ui.input.isNotEmpty()) {
                    CircleIconButton(CouiIcons.Filled.Close, "清空链接", colors, size = 28.dp, bg = colors.well, tint = colors.summary, iconSize = 14.dp) { onInputChange("") }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundTool("扫码", CouiIcons.Outlined.Scan, colors, onScan)
                RoundTool("粘贴", Icons.Default.ContentPaste, colors, onPaste)
                Spacer(Modifier.weight(1f))
                GradientButton("解析链接", colors, enabled = ui.input.isNotBlank() && !ui.loading, onClick = onParse)
            }
        }
    }
}

@Composable
private fun CompactSearchBar(
    ui: MainUiState,
    colors: AppColors,
    onInputChange: (String) -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
    onSearch: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(50)).background(colors.card)
            .padding(start = 15.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(CouiIcons.Outlined.Search, contentDescription = null, tint = colors.summary, modifier = Modifier.size(17.dp))
        BasicTextField(
            value = ui.input,
            onValueChange = onInputChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus(); onSearch() }),
            decorationBox = { inner ->
                Box {
                    if (ui.input.isEmpty()) {
                        Text("粘贴仓库或 Release 链接", fontSize = 13.5.sp, color = colors.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        if (ui.input.isEmpty()) {
            // 输入框为空时直接给粘贴入口，清空后想换仓库不必长按输入框。
            CircleIconButton(Icons.Default.ContentPaste, "粘贴链接", colors, size = 32.dp, bg = Color.Transparent, tint = colors.summary, iconSize = 16.dp, onClick = onPaste)
        } else {
            CircleIconButton(CouiIcons.Filled.Close, "清空链接", colors, size = 30.dp, bg = Color.Transparent, tint = colors.faint, iconSize = 15.dp) { onInputChange("") }
        }
        CircleIconButton(CouiIcons.Outlined.Scan, "扫码填入链接", colors, size = 32.dp, bg = Color.Transparent, tint = colors.faint, iconSize = 17.dp, onClick = onScan)
    }
}

@Composable
private fun RoundTool(label: String, icon: ImageVector, colors: AppColors, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(colors.well).clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.summary, modifier = Modifier.size(17.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title)
    }
}

@Composable
private fun EmptyState(colors: AppColors) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("还没有解析任何仓库", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.title)
        Spacer(Modifier.height(6.dp))
        Text(
            "粘贴链接或扫一扫，自动列出全部 Release 和安装包，并为本机高亮推荐。",
            fontSize = 13.sp, color = colors.summary, textAlign = TextAlign.Center, lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepItem(1, "粘贴链接、扫码或从浏览器分享导入", "仓库地址 / tag / 单文件直链都能识别", colors)
            StepItem(2, "展开版本，挑一个安装包", "按本机 ABI 高亮「推荐本机」，其他包也能下", colors)
            StepItem(3, "多镜像并发测速，自动选最快的下载", "支持断点续传与 SHA-256 校验，死源自动跳过", colors)
        }
    }
}

@Composable
private fun StepItem(index: Int, title: String, subtitle: String, colors: AppColors) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.card).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(9.dp)).background(colors.accentSoft), contentAlignment = Alignment.Center) {
            Text("$index", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = colors.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.title)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.5.sp, color = colors.summary, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun RepoHeaderCard(
    fullName: String,
    latestVersion: String,
    releaseCount: Int,
    isFavorite: Boolean,
    colors: AppColors,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
) {
    AppCard(colors) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RepoAvatar(fullName, colors)
            Column(Modifier.weight(1f)) {
                Text(fullName, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        if (latestVersion.isNotBlank()) append("最新 v$latestVersion")
                        if (releaseCount > 0) {
                            if (latestVersion.isNotBlank()) append(" · ")
                            append("$releaseCount 个版本")
                        }
                    },
                    fontSize = 12.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            CircleIconButton(
                icon = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = if (isFavorite) "取消收藏" else "收藏此仓库",
                colors = colors, size = 36.dp,
                bg = if (isFavorite) colors.accentSoft else colors.well,
                tint = if (isFavorite) colors.accent else colors.summary,
                iconSize = 18.dp, onClick = onToggleFavorite,
            )
            // 刷新给底色与主色图标，和旁边的星标按钮份量对等，一眼能看出是「强制刷新」入口。
            CircleIconButton(
                icon = Icons.Default.Refresh, contentDescription = "强制刷新", colors = colors,
                size = 36.dp, bg = colors.well, tint = colors.accent, iconSize = 18.dp, onClick = onRefresh,
            )
        }
    }
}

@Composable
private fun LiveBanner(colors: AppColors, notificationsOn: Boolean, onOpen: () -> Unit) {
    AppCard(colors) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (!notificationsOn) "通知权限已关闭" else "流体云 / 实时更新已关闭",
                    fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (!notificationsOn) "系统收不到下载通知，进度无法显示在通知栏和流体云"
                    else "到系统设置开启后，下载进度才会显示在状态栏胶囊 / 流体云",
                    fontSize = 11.5.sp, color = colors.summary, lineHeight = 16.sp,
                )
            }
            PillButton("去开启", colors) { onOpen() }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskInfo,
    colors: AppColors,
    liveSynced: Boolean,
    onCancel: (DownloadTaskInfo) -> Unit,
) {
    val context = LocalContext.current
    val p = task.progress
    // 锥光着色器在个别设备上可能编译失败：失败就退回普通进度条，不让整个 App 崩掉。
    val coneRenderer = remember { runCatching { CouiConicProgressRenderer() } }
    val totalText = if (p.totalBytes > 0) "总 ${Formatter.formatShortFileSize(context, p.totalBytes)}" else "大小未知"
    val speedText = if (p.bytesPerSecond > 0) "${Formatter.formatShortFileSize(context, p.bytesPerSecond)}/s" else "测速中…"
    val remaining = if (p.bytesPerSecond > 0 && p.totalBytes > p.downloadedBytes) {
        val secs = ((p.totalBytes - p.downloadedBytes) / p.bytesPerSecond).coerceAtLeast(1)
        if (secs < 60) "剩余约 $secs 秒" else "剩余约 ${secs / 60} 分 ${secs % 60} 秒"
    } else ""

    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(colors.teal))
                    Text("下载中", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.accent)
                }
                Spacer(Modifier.weight(1f))
                if (liveSynced) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = colors.teal, modifier = Modifier.size(15.dp))
                        Text("已同步流体云", fontSize = 11.5.sp, color = colors.summary)
                    }
                    Spacer(Modifier.width(2.dp))
                }
                CircleIconButton(
                    icon = CouiIcons.Filled.Close, contentDescription = "取消下载", colors = colors,
                    size = 28.dp, bg = Color.Transparent, tint = colors.summary, iconSize = 15.dp,
                    onClick = { onCancel(task) },
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(task.name, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text("$totalText · 支持断点续传", fontSize = 12.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "${p.percent}%", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp, color = colors.accent, maxLines = 1,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append(speedText)
                        if (remaining.isNotBlank()) append(" · $remaining")
                    },
                    fontSize = 12.sp, color = colors.summary, fontWeight = FontWeight.Medium,
                )
                if (p.totalBytes > 0) {
                    Text(
                        "${Formatter.formatShortFileSize(context, p.downloadedBytes)} / ${Formatter.formatShortFileSize(context, p.totalBytes)}",
                        fontSize = 12.sp, color = colors.summary,
                    )
                }
            }
            CouiProgressBar(
                modifier = Modifier.fillMaxWidth().height(22.dp),
                progress = p.percent.coerceIn(0, 100) / 100f,
                playing = p.percent < 100,
                showConicLight = colors.dark && coneRenderer.isSuccess,
                renderer = coneRenderer.getOrNull(),
                dark = colors.dark,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p.source.isNotBlank() && p.source != "准备中") {
                    Pill("来源 ${p.source}", colors.accentSoft, colors.accent)
                }
                if (p.resumed) Pill("断点续传", colors.well, colors.summary)
                Spacer(Modifier.weight(1f))
                Text("点 × 可取消", fontSize = 11.5.sp, color = colors.faint)
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: Release,
    isLatest: Boolean,
    expanded: Boolean,
    colors: AppColors,
    notesExpanded: Boolean,
    onToggleNotes: () -> Unit,
    onToggle: () -> Unit,
    onDownload: (Asset) -> Unit,
) {
    // 日志先清掉 Markdown 标记再展示，避免卡片预览里满屏 ## / ###。
    val notes = remember(release.notes) { plainNotes(release.notes) }
    val longNotes = notes.length > 160 || notes.lines().size > 5
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)) {
            // 只有标题区负责展开/收起资产，日志展开是独立热区，不再揉在一起。
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            release.tag.ifBlank { "v${release.versionName}" },
                            fontSize = if (isLatest) 19.sp else 16.sp, fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (isLatest) Pill("最新", colors.gradient, Color.White)
                        if (release.prerelease) Pill("预发布", colors.warnSoft, colors.warn)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        buildString {
                            if (release.publishedAt.isNotBlank()) append(release.publishedAt.take(10))
                            if (release.assets.isNotEmpty()) {
                                if (release.publishedAt.isNotBlank()) append(" · ")
                                append("${release.assets.size} 个文件")
                            }
                        },
                        fontSize = 12.sp, color = colors.summary,
                    )
                }
                Box(Modifier.size(32.dp).clip(CircleShape).background(colors.well), contentAlignment = Alignment.Center) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = colors.summary, modifier = Modifier.size(17.dp),
                    )
                }
            }
            if (notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = notes,
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                    color = colors.title.copy(alpha = 0.78f),
                    maxLines = when {
                        notesExpanded -> Int.MAX_VALUE
                        expanded -> 3
                        else -> 1
                    },
                    overflow = TextOverflow.Ellipsis,
                )
                if (expanded && longNotes) {
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggleNotes).padding(top = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            if (notesExpanded) "收起更新日志" else "展开完整更新日志",
                            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.accent,
                        )
                        Icon(
                            if (notesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null, tint = colors.accent, modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.divider)
                Spacer(Modifier.height(10.dp))
                val ranked = AssetRanker.rank(release.assets)
                Text(
                    "安装包 · ${release.assets.size} 个文件",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.summary,
                    letterSpacing = 0.6.sp, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
                )
                if (ranked.isEmpty()) {
                    Text(
                        "该版本没有上传附件",
                        fontSize = 12.sp, color = colors.faint,
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
                    )
                }
                ranked.forEach { ra -> AssetRow(ra, colors, onDownload) }
            }
        }
    }
}

@Composable
private fun AssetRow(ra: RankedAsset, colors: AppColors, onDownload: (Asset) -> Unit) {
    val asset = ra.asset
    val context = LocalContext.current
    val recommended = ra.tag == AssetTag.RECOMMENDED
    val rowBg = if (recommended) Modifier.clip(RoundedCornerShape(16.dp)).background(colors.accentSoft) else Modifier
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).then(rowBg).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).tintBackground(colors, recommended),
            contentAlignment = Alignment.Center,
        ) {
            if (asset.name.endsWith(".apk", true)) {
                Text("APK", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = if (recommended) Color.White else colors.summary, letterSpacing = 0.4.sp)
            } else {
                Icon(Icons.Default.Inventory2, contentDescription = null, tint = if (recommended) Color.White else colors.summary, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                asset.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp,
                color = if (recommended) colors.accent else colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    if (asset.size > 0) append(Formatter.formatShortFileSize(context, asset.size))
                    if (asset.downloadCount > 0) {
                        if (asset.size > 0) append(" · ")
                        append("${asset.downloadCount} 次下载")
                    }
                    if (ra.tag == AssetTag.NON_APK) {
                        if (isNotEmpty()) append(" · ")
                        append("校验/附件 · 不安装")
                    }
                },
                fontSize = 11.5.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            when (ra.tag) {
                AssetTag.RECOMMENDED, AssetTag.UNIVERSAL, AssetTag.OTHER_APK, AssetTag.NON_APK -> {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        when (ra.tag) {
                            AssetTag.RECOMMENDED -> Pill("推荐本机", colors.accentSoft, colors.accent)
                            AssetTag.UNIVERSAL -> Pill("通用", colors.well, colors.summary)
                            AssetTag.OTHER_APK -> Pill("其它架构", colors.well, colors.summary)
                            AssetTag.NON_APK -> Pill("非安装包", colors.well, colors.summary)
                            else -> Unit
                        }
                    }
                }
                else -> Unit
            }
        }
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(14.dp))
                .tintBackground(colors, recommended)
                .clickable { onDownload(asset) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Download, contentDescription = "下载 ${asset.name}",
                tint = if (recommended) Color.White else colors.summary, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LoadMoreButton(remaining: Int, colors: AppColors, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
            .background(colors.card.copy(alpha = 0.55f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text("加载更多版本（还有 $remaining 个）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.summary)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Default.ExpandMore, contentDescription = null, tint = colors.summary, modifier = Modifier.size(17.dp))
    }
}

// ============================ 收藏页 ============================

@Composable
private fun FavoriteTab(
    favorites: List<FavoriteRepo>,
    colors: AppColors,
    onOpen: (FavoriteRepo) -> Unit,
    onCheck: (FavoriteRepo) -> Unit,
    onRemove: (FavoriteRepo) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = TabListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (favorites.isEmpty()) {
            item(key = "fav-empty") {
                EmptyHintCard(
                    title = "还没有收藏",
                    subtitle = "在下载页查询仓库后点星标收藏，下次回来一键查更新",
                    colors = colors,
                )
            }
        }
        items(favorites, key = { "${it.owner}/${it.repo}" }) { f ->
            FavoriteCard(f, colors, onOpen = { onOpen(f) }, onCheck = { onCheck(f) }, onRemove = { onRemove(f) })
        }
    }
}

@Composable
private fun FavoriteCard(
    f: FavoriteRepo,
    colors: AppColors,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    val hasUpdate = f.latestVersion.isNotBlank() && f.latestVersion != f.lastVersion
    val checked = f.lastCheck > 0
    val fullName = "${f.owner}/${f.repo}"
    AppCard(colors) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onOpen)
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RepoAvatar(fullName, colors)
            Column(Modifier.weight(1f)) {
                Text(fullName, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.1).sp, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append("上次下载 ")
                        append(if (f.lastVersion.isBlank()) "—" else "v${f.lastVersion}")
                        append(" · ")
                        append(if (f.lastCheck > 0) formatTime(f.lastCheck, DATE_FMT) else "尚未检查")
                    },
                    fontSize = 12.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    when {
                        hasUpdate -> Pill("有新版本 v${f.latestVersion}", colors.accentSoft, colors.accent)
                        checked && f.latestVersion.isNotBlank() -> Pill("已是最新", colors.okSoft, colors.ok)
                        checked -> Pill("暂无版本", colors.well, colors.summary)
                        else -> Pill("待检查", colors.well, colors.summary)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasUpdate) {
                    GradientButton("查更新", colors, small = true, onClick = onCheck)
                } else {
                    PillButton("查更新", colors, small = true, onClick = onCheck)
                }
                CircleIconButton(
                    icon = Icons.Default.Star, contentDescription = "取消收藏 $fullName", colors = colors,
                    size = 28.dp, bg = Color.Transparent, tint = colors.accent, iconSize = 18.dp, onClick = onRemove,
                )
            }
        }
    }
}

// ============================ 历史与文件 ============================

@Composable
private fun HistoryTab(
    vm: MainViewModel,
    segment: HistorySegment,
    onSegment: (HistorySegment) -> Unit,
    history: List<HistoryEntry>,
    files: List<PublicDownload>,
    colors: AppColors,
    onOpenHistory: (HistoryEntry) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(segment) { if (segment == HistorySegment.FILES) vm.refreshDownloads() }
    val startOfToday = remember { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val today = history.filter { it.time >= startOfToday }
    val earlier = history.filter { it.time < startOfToday }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = TabListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "seg") {
            SegmentedControl(
                modifier = Modifier.fillMaxWidth(),
                labels = listOf("下载记录", "本地文件"),
                selectedIndex = segment.ordinal,
                onSelected = { onSegment(HistorySegment.entries[it]) },
                dark = colors.dark,
            )
        }

        if (segment == HistorySegment.RECORDS) {
            if (history.isEmpty()) {
                item(key = "records-empty") {
                    EmptyHintCard(
                        title = "还没有下载记录",
                        subtitle = "下载过的 Release 会记录在这里，点按可快速回到该仓库",
                        colors = colors,
                    )
                }
            }
            if (today.isNotEmpty()) {
                item(key = "label-today") { SectionLabel("今天", colors) }
                item(key = "records-today") {
                    HistoryGroupCard(today, colors, onOpenHistory, onDelete = { h -> vm.removeHistory(h) })
                }
            }
            if (earlier.isNotEmpty()) {
                item(key = "label-earlier") { SectionLabel("更早", colors) }
                item(key = "records-earlier") {
                    HistoryGroupCard(earlier, colors, onOpenHistory, onDelete = { h -> vm.removeHistory(h) })
                }
            }
            if (history.isNotEmpty()) {
                item(key = "records-hint") { FooterHint("点按任意记录，直接回到下载页并重新查询该仓库", colors) }
            }
        } else {
            if (files.isEmpty()) {
                item(key = "files-empty") {
                    EmptyHintCard(
                        title = "还没有本地文件",
                        subtitle = "下载完成的文件会出现在 Download/GhReleaseBoost，系统文件管理器可见",
                        colors = colors,
                    )
                }
            } else {
                item(key = "files-summary") { FilesSummaryStrip(files, colors) }
                item(key = "files-list") {
                    FilesListCard(
                        files = files,
                        colors = colors,
                        onAction = { item ->
                            if (item.name.endsWith(".apk", true)) {
                                if (!AppInstaller.canInstall(context)) AppInstaller.openInstallPermission(context)
                                else AppInstaller.installUri(context, item.uri)
                            } else AppInstaller.openUri(context, item.uri)
                        },
                        onDelete = { item ->
                            if (vm.deleteDownload(item)) onMessage("已删除 ${item.name}")
                        },
                    )
                }
                item(key = "files-hint") { FooterHint("APK 直接「安装」；其它文件「打开」交给系统选择应用。删除文件不会动下载历史", colors) }
            }
        }
    }
}

@Composable
private fun HistoryGroupCard(
    entries: List<HistoryEntry>,
    colors: AppColors,
    onOpen: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
) {
    AppCard(colors) {
        Column(Modifier.fillMaxWidth()) {
            entries.forEachIndexed { i, h ->
                if (i > 0) HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 12.dp))
                val isToday = h.time >= LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RepoAvatar("${h.owner}/${h.repo}", colors, size = 34.dp, radius = 12.dp)
                    Column(Modifier.weight(1f).clickable { onOpen(h) }) {
                        Text("${h.owner}/${h.repo}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text("${h.version} · ${h.name}", fontSize = 11.5.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatTime(h.time, if (isToday) TIME_FMT else DATE_FMT), fontSize = 11.5.sp, color = colors.faint)
                    CircleIconButton(
                        icon = CouiIcons.Filled.Close, contentDescription = "删除这条记录", colors = colors,
                        size = 28.dp, bg = Color.Transparent, tint = colors.summary, iconSize = 15.dp,
                        onClick = { onDelete(h) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesSummaryStrip(files: List<PublicDownload>, colors: AppColors) {
    AppCard(colors) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("共 ${files.size} 个文件 · ${Formatter.formatShortFileSize(LocalContext.current, files.sumOf { it.size })}", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = colors.title)
                Spacer(Modifier.height(2.dp))
                Text("保存在 Download/GhReleaseBoost", fontSize = 11.5.sp, color = colors.summary)
            }
            Pill("系统文件管理器可见", colors.okSoft, colors.ok)
        }
    }
}

@Composable
private fun FilesListCard(
    files: List<PublicDownload>,
    colors: AppColors,
    onAction: (PublicDownload) -> Unit,
    onDelete: (PublicDownload) -> Unit,
) {
    val context = LocalContext.current
    AppCard(colors) {
        Column(Modifier.fillMaxWidth()) {
            files.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 12.dp))
                val isApk = item.name.endsWith(".apk", true)
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FileBadgeBox(item.name, colors, highlight = isApk)
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${Formatter.formatShortFileSize(context, item.size)} · ${formatTime(item.lastModified, FULL_FMT)}",
                            fontSize = 11.5.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (item.fromUpdate) {
                            Spacer(Modifier.height(5.dp))
                            Pill("更新包", colors.accentSoft, colors.accent)
                        }
                    }
                    if (isApk) {
                        GradientButton("安装", colors, small = true, onClick = { onAction(item) })
                    } else {
                        PillButton("打开", colors, small = true, onClick = { onAction(item) })
                    }
                    CircleIconButton(
                        icon = CouiIcons.Filled.Delete, contentDescription = "删除 ${item.name}", colors = colors,
                        size = 30.dp, bg = Color.Transparent, tint = colors.summary, iconSize = 16.dp,
                        onClick = { onDelete(item) },
                    )
                }
            }
        }
    }
}

private fun fileBadge(name: String): String? {
    if (name.endsWith(".apk", true)) return "APK"
    val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
    return if (ext.length in 2..4) ext else null
}

@Composable
private fun FileBadgeBox(name: String, colors: AppColors, highlight: Boolean) {
    val badge = fileBadge(name)
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).tintBackground(colors, highlight),
        contentAlignment = Alignment.Center,
    ) {
        if (badge != null) {
            Text(badge, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = if (highlight) Color.White else colors.summary, letterSpacing = 0.4.sp)
        } else {
            Icon(Icons.Default.Inventory2, contentDescription = null, tint = if (highlight) Color.White else colors.summary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String, colors: AppColors) {
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.summary,
        letterSpacing = 0.6.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun FooterHint(text: String, colors: AppColors) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(CouiIcons.Filled.Info, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 12.sp, color = colors.summary, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun EmptyHintCard(title: String, subtitle: String, colors: AppColors) {
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.title)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, fontSize = 12.5.sp, color = colors.summary, textAlign = TextAlign.Center, lineHeight = 19.sp)
        }
    }
}

// ============================ 设置（全屏页） ============================

@Composable
private fun SettingsScreen(
    vm: MainViewModel,
    colors: AppColors,
    onOpenToken: () -> Unit,
    onOpenUpdate: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val cache by vm.cacheInfo.collectAsState()
    val mode by vm.themeMode.collectAsState()
    val dynamic by vm.dynamicColor.collectAsState()
    val tokenState by vm.tokenCheck.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var promotedAllowed by remember { mutableStateOf(AppInstaller.canPostPromoted(context)) }
    var notificationsOn by remember { mutableStateOf(AppInstaller.notificationsEnabled(context)) }
    // 从系统设置返回后刷新开关状态，避免一直显示旧值。
    LifecycleResumeEffect(context) {
        promotedAllowed = AppInstaller.canPostPromoted(context)
        notificationsOn = AppInstaller.notificationsEnabled(context)
        onPauseOrDispose { }
    }
    val loggedIn = tokenState.login.isNotBlank()
    val scopeText = tokenState.scopes.split(',').map { it.trim() }.filter { it.isNotBlank() }.take(3).joinToString(" · ")
    val liveOn = notificationsOn && promotedAllowed
    val liveSubtitle = when {
        !notificationsOn -> "通知权限已关闭 · 点此去开启"
        !promotedAllowed -> "未开启 · 点此到系统设置打开"
        else -> "已开启 · 下载进度显示在状态栏胶囊 / 流体云"
    }
    val liveColor = if (liveOn) colors.ok else colors.danger
    val chevron: @Composable () -> Unit = {
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = colors.faint, modifier = Modifier.size(18.dp))
    }
    val scopeChip: (@Composable () -> Unit)? = if (loggedIn && scopeText.isNotBlank()) {
        { Pill(scopeText, colors.accentSoft, colors.accent) }
    } else null

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "sec-account") { SectionLabel("GitHub 账号", colors) }
        item(key = "card-account") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth()) {
                    SettingRow(
                        icon = CouiIcons.Filled.UserCircle,
                        title = if (loggedIn) tokenState.login else if (vm.token.isNotBlank()) "Token 已保存" else "未登录 GitHub",
                        titleExtra = scopeChip,
                        subtitle = when {
                            loggedIn -> "已登录 · 可访问 ${tokenState.repos.size} 个仓库（含 ${tokenState.repos.count { it.private }} 个私有）"
                            vm.token.isNotBlank() -> "点此校验 Token 并查看可访问仓库"
                            else -> "填写 Token 后可访问私有仓库"
                        },
                        colors = colors,
                        onClick = onOpenToken,
                        trailing = chevron,
                    )
                    HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        icon = Icons.Default.Key,
                        title = "Token 校验与仓库列表",
                        subtitle = "查看可访问仓库、权限范围，一键复制",
                        colors = colors,
                        iconBg = colors.well,
                        iconTint = colors.summary,
                        onClick = onOpenToken,
                        trailing = chevron,
                    )
                }
            }
        }

        item(key = "sec-appearance") { SectionLabel("外观", colors) }
        item(key = "card-appearance") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth()) {
                    SettingRow(
                        icon = Icons.Default.Palette,
                        title = "主题",
                        subtitle = "系统 / 浅色 / 深色",
                        colors = colors,
                        trailing = {
                            SegmentedControl(
                                modifier = Modifier.width(156.dp),
                                labels = listOf("跟随", "浅色", "深色"),
                                selectedIndex = mode.ordinal,
                                onSelected = { vm.setThemeMode(ThemeMode.entries[it]) },
                                dark = colors.dark,
                                small = true,
                            )
                        },
                    )
                    HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        icon = Icons.Default.AutoAwesome,
                        title = "跟随壁纸取色",
                        subtitle = "使用系统 Material You 动态配色，关闭后使用默认主题",
                        colors = colors,
                        iconBg = colors.warnSoft,
                        iconTint = colors.warn,
                        trailing = {
                            CouiSwitch(
                                checked = dynamic,
                                onCheckedChange = { vm.setDynamicColor(it) },
                                dark = colors.dark,
                            )
                        },
                    )
                }
            }
        }

        item(key = "sec-notify") { SectionLabel("下载与通知", colors) }
        item(key = "card-notify") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth()) {
                    SettingRow(
                        icon = CouiIcons.Filled.Bell,
                        title = "实时通知 Live Update",
                        subtitle = liveSubtitle,
                        subtitleColor = liveColor,
                        colors = colors,
                        iconBg = if (liveOn) colors.okSoft else colors.warnSoft,
                        iconTint = if (liveOn) colors.ok else colors.warn,
                        trailing = {
                            CouiSwitch(
                                checked = liveOn,
                                onCheckedChange = {
                                    if (!notificationsOn) AppInstaller.openNotificationSettings(context)
                                    else AppInstaller.openPromotedSettings(context)
                                },
                                dark = colors.dark,
                            )
                        },
                    )
                    HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        icon = Icons.Default.Folder,
                        title = "下载目录",
                        subtitle = "Download/GhReleaseBoost · 系统文件管理器可见",
                        colors = colors,
                        iconBg = colors.well,
                        iconTint = colors.summary,
                    )
                }
            }
        }

        item(key = "sec-storage") { SectionLabel("存储与更新", colors) }
        item(key = "card-storage") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth()) {
                    SettingRow(
                        icon = CouiIcons.Filled.Delete,
                        title = "临时文件缓存",
                        subtitle = "${cache.first} 项 · ${Formatter.formatShortFileSize(context, cache.second)}",
                        colors = colors,
                        iconBg = colors.well,
                        iconTint = colors.summary,
                        trailing = {
                            PillButton("清理", colors, bg = colors.well, fg = colors.summary) {
                                scope.launch {
                                    val r = vm.clearCache()
                                    onMessage("已清理 ${r.files} 个临时文件")
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        // 同更新页：AppUpdate 多色圆图标被 tint 压成实心圆点，这里也换单色矢量图标。
                        icon = Icons.Default.SystemUpdate,
                        title = "软件更新",
                        subtitle = "当前 v${BuildConfig.VERSION_NAME} · 检查新版本与更新日志",
                        colors = colors,
                        iconBg = colors.accentSoft,
                        iconTint = colors.accent,
                        onClick = onOpenUpdate,
                        trailing = chevron,
                    )
                    HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingRow(
                        icon = CouiIcons.Filled.Info,
                        title = "关于 GhReleaseBoost",
                        subtitle = "Android 16+ · COUI-Kit 17.0.3 · MIT",
                        colors = colors,
                        iconBg = colors.well,
                        iconTint = colors.summary,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ZHAOSHANHE33/GhReleaseBoost")))
                            }.onFailure { onMessage("无法打开浏览器") }
                        },
                        trailing = chevron,
                    )
                }
            }
        }
        item(key = "note") {
            Text(
                "Token 仅保存在本机；私有仓库附件走鉴权直连，不经过镜像加速。",
                fontSize = 11.5.sp, color = colors.summary, lineHeight = 18.sp,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    titleExtra: (@Composable () -> Unit)? = null,
    subtitleColor: Color = colors.summary,
    iconTint: Color = colors.accent,
    iconBg: Color = colors.accentSoft,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier.fillMaxWidth().then(clickModifier).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(iconBg), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                titleExtra?.invoke()
            }
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.5.sp, color = subtitleColor, lineHeight = 16.5.sp)
        }
        trailing?.invoke()
    }
}

// ============================ 软件更新页 ============================

private fun vLabel(version: String): String = "v" + version.trim().removePrefix("v").removePrefix("V")

/**
 * 软件更新页：布局参照 LumaGA 的更新页（渐变横幅 → 版本信息卡 → 下载进度 → 更新日志 → 底部三颗动作），
 * 样式融入 COUI 的卡片 / 胶囊 / 锥光进度条；自更新逻辑仍走本应用自己的 SelfUpdater + 下载服务。
 */
@Composable
private fun UpdateScreen(
    vm: MainViewModel,
    colors: AppColors,
    tasks: List<DownloadTaskInfo>,
    onMessage: (String) -> Unit,
) {
    val state by vm.selfUpdate.collectAsState()
    val context = LocalContext.current
    // 进入页面自动检查一次；已有状态（已是最新 / 发现新版本 / 下载中 / 已下载）就沿用，不打断；
    // 上次检查失败（没有 release）时进门自动重试，不用用户再点一下。
    LaunchedEffect(Unit) {
        val s = state
        if (s == SelfUpdateState.Idle || (s is SelfUpdateState.Failed && s.release == null)) vm.checkSelfUpdate()
    }
    // 从系统设置授权「安装未知应用」回来时刷新权限状态。
    var canInstall by remember { mutableStateOf(AppInstaller.canInstall(context)) }
    LifecycleResumeEffect(context) {
        canInstall = AppInstaller.canInstall(context)
        onPauseOrDispose { }
    }

    val release = when (val s = state) {
        is SelfUpdateState.Available -> s.release
        is SelfUpdateState.Downloading -> s.release
        is SelfUpdateState.Ready -> s.release
        is SelfUpdateState.UpToDate -> s.release
        is SelfUpdateState.Failed -> s.release
        else -> null
    }
    val downloading = state as? SelfUpdateState.Downloading
    val failed = state as? SelfUpdateState.Failed
    val updateTask = downloading?.let { d ->
        tasks.firstOrNull { it.isUpdate && it.name == d.asset.name } ?: tasks.firstOrNull { it.isUpdate }
    }
    val hasUpdate = state is SelfUpdateState.Available ||
        state is SelfUpdateState.Downloading || state is SelfUpdateState.Ready ||
        failed?.release != null
    // 日志在组合作用域里一次算好（LazyColumn 的 content lambda 不是 @Composable，不能在里面 remember）。
    val notes = remember(release?.notes) { plainNotes(release?.notes.orEmpty()) }

    val statusText = when (val s = state) {
        SelfUpdateState.Idle, SelfUpdateState.Checking -> "检查中…"
        is SelfUpdateState.UpToDate -> "已是最新"
        is SelfUpdateState.Available -> "发现新版本"
        is SelfUpdateState.Downloading -> "下载中"
        is SelfUpdateState.Ready -> "已下载，待安装"
        is SelfUpdateState.Failed -> when {
            s.release == null -> "检查失败"
            s.message.contains("取消") -> "已取消"
            else -> "下载失败"
        }
    }
    val statusColor = when (state) {
        is SelfUpdateState.UpToDate, is SelfUpdateState.Ready -> colors.ok
        is SelfUpdateState.Available, is SelfUpdateState.Downloading -> colors.accent
        is SelfUpdateState.Failed -> colors.danger
        else -> colors.summary
    }
    val statusBg = when (state) {
        is SelfUpdateState.UpToDate, is SelfUpdateState.Ready -> colors.okSoft
        is SelfUpdateState.Available, is SelfUpdateState.Downloading -> colors.accentSoft
        is SelfUpdateState.Failed -> colors.dangerSoft
        else -> colors.well
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "banner") { UpdateBanner(colors) }
            item(key = "info") {
                UpdateInfoCard(
                    current = BuildConfig.VERSION_NAME,
                    latest = release?.versionName?.takeIf { it.isNotBlank() },
                    statusText = statusText,
                    statusColor = statusColor,
                    statusBg = statusBg,
                    colors = colors,
                )
            }
            if (downloading != null) {
                item(key = "progress") {
                    UpdateProgressCard(
                        assetName = downloading.asset.name,
                        assetSize = downloading.asset.size,
                        task = updateTask,
                        colors = colors,
                    )
                }
            }
            if (notes.isNotBlank()) {
                item(key = "notes") {
                    UpdateNotesCard(
                        title = if (hasUpdate) "更新日志" else "当前版本日志",
                        version = release?.versionName.orEmpty(),
                        notes = notes,
                        colors = colors,
                    )
                }
            }
            if (failed != null) {
                item(key = "failed") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.dangerSoft)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Text(failed.message, fontSize = 12.5.sp, color = colors.danger, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (state is SelfUpdateState.Ready && !canInstall) {
                item(key = "perm") {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.warnSoft)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            "还需允许「安装未知应用」：点「安装更新」会先跳到系统设置，授权后回来再点一次。",
                            fontSize = 12.sp, color = colors.warn, lineHeight = 18.sp,
                        )
                    }
                }
            }
            item(key = "foot") {
                Text(
                    "更新来自本应用的 GitHub Releases；首次安装需允许「安装未知应用」，最后一步的安装确认由系统弹窗完成。",
                    fontSize = 11.5.sp, color = colors.summary, lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 20.dp))
        // 底部三颗圆形动作固定，不随内容滚动：检查更新 / 下载或安装 / GitHub。
        UpdateActions(
            state = state,
            percent = updateTask?.progress?.percent ?: 0,
            colors = colors,
            onCheck = { vm.checkSelfUpdate() },
            onDownload = { vm.downloadSelfUpdate() },
            onInstall = {
                if (!AppInstaller.canInstall(context)) AppInstaller.openInstallPermission(context)
                else if (!vm.installSelfUpdate(context)) onMessage("无法调起系统安装器")
            },
            onRepo = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases"))
                    )
                }.onFailure { onMessage("无法打开浏览器") }
            },
        )
    }
}

/** 顶部渐变横幅：应用名与标语放在左下角，右侧半透明更新图标做装饰。 */
@Composable
private fun UpdateBanner(colors: AppColors) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(2.1f).clip(RoundedCornerShape(24.dp)).background(colors.gradient),
    ) {
        // 用单色矢量图标（SystemUpdate）做水印：CouiIcons.Filled.AppUpdate 是多色实心圆图标，
        // 上 tint 后会被压成一个半透明大圆片，看不出是更新图标。
        Icon(
            Icons.Default.SystemUpdate, contentDescription = null,
            tint = Color.White.copy(alpha = 0.20f),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(92.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 18.dp)) {
            Text(
                "GhReleaseBoost", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp, color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "加速下载 · 多源自动测速", fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.86f),
            )
        }
    }
}

@Composable
private fun UpdateInfoCard(
    current: String,
    latest: String?,
    statusText: String,
    statusColor: Color,
    statusBg: Color,
    colors: AppColors,
) {
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            UpdateInfoRow("当前版本", colors) {
                Text(vLabel(current), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title)
            }
            HorizontalDivider(color = colors.divider)
            if (latest != null) {
                UpdateInfoRow("最新版本", colors) {
                    Text(vLabel(latest), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.accent)
                }
                HorizontalDivider(color = colors.divider)
            }
            UpdateInfoRow("状态", colors) { Pill(statusText, statusBg, statusColor) }
        }
    }
}

@Composable
private fun UpdateInfoRow(label: String, colors: AppColors, value: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = colors.summary, modifier = Modifier.weight(1f))
        value()
    }
}

/** 更新包下载进度：复用 COUI 锥光进度条，和下载任务卡同一套语言。 */
@Composable
private fun UpdateProgressCard(
    assetName: String,
    assetSize: Long,
    task: DownloadTaskInfo?,
    colors: AppColors,
) {
    val context = LocalContext.current
    val coneRenderer = remember { runCatching { CouiConicProgressRenderer() } }
    val p = task?.progress
    val percent = p?.percent ?: 0
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("正在下载新版本", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.title)
                    Spacer(Modifier.height(2.dp))
                    Text(assetName, fontSize = 12.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "$percent%", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp, color = colors.accent,
                )
            }
            CouiProgressBar(
                modifier = Modifier.fillMaxWidth().height(22.dp),
                progress = percent.coerceIn(0, 100) / 100f,
                playing = percent < 100,
                showConicLight = colors.dark && coneRenderer.isSuccess,
                renderer = coneRenderer.getOrNull(),
                dark = colors.dark,
            )
            val detail = buildString {
                if (p != null && p.totalBytes > 0) {
                    append("${Formatter.formatShortFileSize(context, p.downloadedBytes)} / ${Formatter.formatShortFileSize(context, p.totalBytes)}")
                } else if (assetSize > 0) {
                    append("共 ${Formatter.formatShortFileSize(context, assetSize)}")
                }
                if (p != null && p.bytesPerSecond > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("${Formatter.formatShortFileSize(context, p.bytesPerSecond)}/s")
                }
                if (p != null && p.source.isNotBlank() && p.source != "准备中") {
                    if (isNotEmpty()) append(" · ")
                    append("来源 ${p.source}")
                }
                if (isEmpty()) append("正在准备下载…")
            }
            Text(detail, fontSize = 11.5.sp, color = colors.summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun UpdateNotesCard(title: String, version: String, notes: String, colors: AppColors) {
    val trimmed = if (notes.length > 2400) notes.take(2400).trimEnd() + "\n…" else notes
    AppCard(colors) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.title, modifier = Modifier.weight(1f))
                if (version.isNotBlank()) Pill(vLabel(version), colors.accentSoft, colors.accent)
            }
            Spacer(Modifier.height(10.dp))
            Text(trimmed, fontSize = 12.5.sp, lineHeight = 20.sp, color = colors.title.copy(alpha = 0.78f))
        }
    }
}

/** 底部三颗圆形动作：检查更新 / 下载（或安装）/ GitHub。 */
@Composable
private fun UpdateActions(
    state: SelfUpdateState,
    percent: Int,
    colors: AppColors,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onRepo: () -> Unit,
) {
    val checking = state == SelfUpdateState.Checking || state == SelfUpdateState.Idle
    val downloading = state is SelfUpdateState.Downloading
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleAction(
            label = if (checking) "检查中…" else "检查更新",
            icon = Icons.Default.Refresh,
            colors = colors, primary = false, enabled = !checking && !downloading,
            onClick = onCheck,
        )
        when {
            downloading -> CircleAction(
                label = if (percent > 0) "$percent%" else "准备中",
                icon = Icons.Default.Download,
                colors = colors, primary = true, enabled = false, onClick = {},
            )
            // 下载完成：不再换用 CouiIcons.Filled.AppUpdate —— 它是「整圆底 + 白圈 + 箭头」的多色图标，
            // 被 Icon 的 tint 压成单色后会变成一个实心大白圆（大圈）；直接让充能按钮亮起渐变 + 普通单色箭头图标。
            state is SelfUpdateState.Ready -> CircleAction(
                label = "安装更新",
                icon = Icons.Default.SystemUpdate,
                colors = colors, primary = true, enabled = true, onClick = onInstall,
            )
            state is SelfUpdateState.Available -> CircleAction(
                label = "下载更新",
                icon = Icons.Default.Download,
                colors = colors, primary = true, enabled = true, onClick = onDownload,
            )
            // 下载失败 / 取消后带着 release + asset：直接给「重新下载」，不用先点检查更新。
            state is SelfUpdateState.Failed && state.release != null && state.asset != null -> CircleAction(
                label = "重新下载",
                icon = Icons.Default.Download,
                colors = colors, primary = true, enabled = true, onClick = onDownload,
            )
            else -> CircleAction(
                label = "下载更新",
                icon = Icons.Default.Download,
                colors = colors, primary = false, enabled = false, onClick = {},
            )
        }
        CircleAction(
            label = "GitHub",
            icon = CouiIcons.Filled.Share,
            colors = colors, primary = false, enabled = true, onClick = onRepo,
        )
    }
}

@Composable
private fun CircleAction(
    label: String,
    icon: ImageVector,
    colors: AppColors,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(60.dp).clip(CircleShape)
                .then(
                    when {
                        primary && enabled -> Modifier.background(colors.gradient)
                        enabled -> Modifier.background(colors.card)
                        else -> Modifier.background(colors.well)
                    }
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon, contentDescription = label,
                tint = when {
                    !enabled -> colors.faint
                    primary -> Color.White
                    else -> colors.title
                },
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 11.5.sp,
            fontWeight = if (primary && enabled) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                !enabled -> colors.faint
                primary -> colors.accent
                else -> colors.summary
            },
        )
    }
}

/** Token 页仓库列表的筛选维度。 */
private enum class RepoFilter(val label: String) {
    ALL("全部"),
    PRIVATE("私有"),
    PUBLIC("公开"),
}

@Composable
private fun TokenScreen(
    vm: MainViewModel,
    colors: AppColors,
    onMessage: (String) -> Unit,
    onAutoFill: (String) -> Unit,
) {
    val state by vm.tokenCheck.collectAsState()
    val clipboard = LocalClipboardManager.current
    var token by remember { mutableStateOf(vm.token) }
    // 当前打开操作对话框的仓库；null 表示未打开。
    var actionRepo by remember { mutableStateOf<TokenRepo?>(null) }
    var repoFilter by remember { mutableStateOf(RepoFilter.ALL) }
    var repoQuery by remember { mutableStateOf("") }
    var showPrivateHelp by remember { mutableStateOf(false) }
    val wideScreen = LocalConfiguration.current.screenWidthDp >= 600
    LaunchedEffect(Unit) { vm.verifyToken() }
    LoadingDialog(visible = state.checking, message = "正在校验 Token…")

    val filteredRepos = remember(state.repos, repoFilter, repoQuery) {
        val q = repoQuery.trim()
        state.repos.filter { r ->
            val matchFilter = when (repoFilter) {
                RepoFilter.ALL -> true
                RepoFilter.PRIVATE -> r.private
                RepoFilter.PUBLIC -> !r.private
            }
            matchFilter && (q.isEmpty() || r.fullName.contains(q, ignoreCase = true))
        }
    }

    fun copy(text: String, label: String) {
        clipboard.setText(AnnotatedString(text))
        onMessage("已复制$label")
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "sec-token") { SectionLabel("访问令牌", colors) }
        item(key = "card-token") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    UnderlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = token,
                        onValueChange = { token = it },
                        title = "GitHub Token（可选）",
                        placeholder = "提高 API 额度 / 下载私有仓库",
                        minLines = 1,
                        maxLines = 1,
                        clearable = true,
                        clearContentDescription = "清空 Token",
                        contentPadding = PaddingValues(top = 10.dp, bottom = 11.dp),
                    )
                    Text(
                        "仅保存在本机。私有仓库请用细粒度 Token（Contents 只读、指定仓库）；私有附件走鉴权直连，不经过镜像加速。",
                        fontSize = 11.5.sp, color = colors.summary, lineHeight = 17.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GradientButton("保存并校验", colors) {
                            vm.saveToken(token)
                            vm.verifyToken()
                        }
                    }
                }
            }
        }

        item(key = "sec-account-state") { SectionLabel("账号状态", colors) }
        item(key = "card-account-state") {
            AppCard(colors) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        state.checking -> Text("正在校验 Token…", fontSize = 13.sp, color = colors.summary)
                        state.error != null && vm.token.isBlank() ->
                            Text("尚未填写 Token，填写后点「保存并校验」", fontSize = 13.sp, color = colors.summary)
                        state.error != null -> Text(state.error!!, fontSize = 13.sp, color = colors.danger)
                        else -> {
                            Text("已登录：${state.login}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.title)
                            val scopes = state.scopes.split(',').map { it.trim() }.filter { it.isNotBlank() }
                            val hasFullRepo = "repo" in scopes
                            val hasPublicRepo = "public_repo" in scopes
                            val scopeHint = when {
                                hasFullRepo -> "完整仓库权限（含私有）"
                                hasPublicRepo -> "仅公开仓库权限（private 不会列出）"
                                scopes.isNotEmpty() -> scopes.joinToString(" · ")
                                else -> "细粒度 Token 或权限未公开"
                            }
                            Text("权限范围：$scopeHint", fontSize = 12.sp, color = if (hasFullRepo) colors.accent else colors.summary)
                            Column {
                                Row(
                                    Modifier.clip(RoundedCornerShape(10.dp))
                                        .clickable { showPrivateHelp = !showPrivateHelp }
                                        .padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text("看不到私有仓库？", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.accent)
                                    Icon(
                                        if (showPrivateHelp) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (showPrivateHelp) "收起说明" else "展开说明",
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (showPrivateHelp) {
                                    Text(
                                        "Classic Token 需勾选 repo；细粒度 Token 需把该私有仓库加入 Repository access 并给 Contents 只读。",
                                        fontSize = 11.5.sp, color = colors.summary, lineHeight = 17.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                            Column(
                                Modifier.fillMaxWidth().padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("可访问仓库（${state.repos.size}）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.summary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PillButton("复制全部", colors, bg = colors.well, fg = colors.summary) {
                                        copy(state.repos.joinToString("\n") { it.fullName }, "全部仓库名")
                                    }
                                    PillButton("重新校验", colors) { vm.verifyToken() }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!state.checking && state.error == null && state.repos.isNotEmpty()) {
            item(key = "repos-card") {
                AppCard(colors) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SegmentedControl(
                                modifier = Modifier.fillMaxWidth(),
                                labels = RepoFilter.entries.map { it.label },
                                selectedIndex = repoFilter.ordinal,
                                onSelected = { repoFilter = RepoFilter.entries[it] },
                                dark = colors.dark,
                                small = true,
                            )
                            UnderlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = repoQuery,
                                onValueChange = { repoQuery = it },
                                title = "搜索仓库",
                                placeholder = "按仓库名筛选",
                                minLines = 1,
                                maxLines = 1,
                                clearable = true,
                                clearContentDescription = "清空搜索",
                                contentPadding = PaddingValues(top = 8.dp, bottom = 9.dp),
                            )
                        }
                        HorizontalDivider(color = colors.divider)
                        if (filteredRepos.isEmpty()) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("没有匹配的仓库", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title)
                                Text("换个关键词，或切换筛选条件", fontSize = 11.5.sp, color = colors.summary)
                                Spacer(Modifier.height(2.dp))
                                PillButton("清除筛选", colors) {
                                    repoFilter = RepoFilter.ALL
                                    repoQuery = ""
                                }
                            }
                        } else {
                            filteredRepos.forEachIndexed { i, r ->
                                if (i > 0) HorizontalDivider(color = colors.divider, modifier = Modifier.padding(horizontal = 12.dp))
                                Row(
                                    Modifier.fillMaxWidth().clickable { actionRepo = r }
                                        .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    RepoAvatar(r.fullName, colors, size = 36.dp, radius = 12.dp)
                                    Row(
                                        Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            r.fullName, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.title,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (r.private) Pill("私有", colors.warnSoft, colors.warn)
                                    }
                                    Icon(
                                        Icons.Default.KeyboardArrowRight, contentDescription = null,
                                        tint = colors.faint, modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionRepo?.let { r ->
        RepoActionDialog(
            repo = r,
            colors = colors,
            wideScreen = wideScreen,
            onDismiss = { actionRepo = null },
            onCopy = {
                actionRepo = null
                copy("https://github.com/${r.fullName}", "仓库链接")
            },
            onAutoFill = {
                actionRepo = null
                onAutoFill(r.fullName)
                onMessage("已填入 ${r.fullName}，正在查询 Release")
            },
        )
    }
}

/**
 * 仓库操作对话框：用 COUI 库自带 Dialog（45dp 圆角、手机贴底/大屏居中、双按钮横排）。
 * 右上角 X 关闭，左「复制」拷贝仓库链接，右「自动填写」把链接带入下载页并立即查询 Release。
 */
@Composable
private fun RepoActionDialog(
    repo: TokenRepo,
    colors: AppColors,
    wideScreen: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onAutoFill: () -> Unit,
) {
    CouiDialog(
        onDismissRequest = onDismiss,
        dark = colors.dark,
        placement = if (wideScreen) CouiDialogPlacement.Center else CouiDialogPlacement.Bottom,
        confirmAction = CouiDialogAction(
            text = "自动填写",
            onClick = onAutoFill,
            style = CouiDialogActionStyle.Primary,
        ),
        dismissAction = CouiDialogAction(text = "复制", onClick = onCopy),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RepoAvatar(repo.fullName, colors, size = 44.dp, radius = 15.dp)
                Column(Modifier.weight(1f).padding(top = 1.dp)) {
                    Text(
                        repo.fullName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.title,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (repo.private) Pill("私有仓库", colors.warnSoft, colors.warn)
                        else Pill("公开仓库", colors.okSoft, colors.ok)
                        Text(
                            if (repo.private) "仅 Token 账号可见" else "支持多源加速",
                            fontSize = 11.sp, color = colors.faint, maxLines = 1,
                        )
                    }
                }
                CircleIconButton(
                    icon = CouiIcons.Filled.Close,
                    contentDescription = "关闭",
                    colors = colors,
                    size = 32.dp,
                    bg = colors.well,
                    tint = colors.summary,
                    iconSize = 14.dp,
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.well)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("仓库链接", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.faint, letterSpacing = 0.4.sp)
                Text(
                    "github.com/${repo.fullName}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.title,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "「自动填写」会把链接带到下载页并立即查询 Release 资产；「复制」则保留链接方便分享。",
                fontSize = 12.sp, color = colors.summary, lineHeight = 18.sp,
            )
        }
    }
}

// ============================ 通用小部件 ============================

@Composable
private fun AppCard(
    colors: AppColors,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.card),
        content = content,
    )
}

@Composable
private fun RepoAvatar(key: String, colors: AppColors, size: Dp = 40.dp, radius: Dp = 14.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(avatarBrush(key)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Inventory2, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, letterSpacing = 0.1.sp)
    }
}

@Composable
private fun Pill(text: String, bg: Brush, fg: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, letterSpacing = 0.1.sp)
    }
}

@Composable
private fun GradientButton(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(if (small) 32.dp else 40.dp).clip(shape)
            .then(if (enabled) Modifier.background(colors.gradient) else Modifier.background(colors.well))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 13.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) Color.White else colors.summary,
            fontSize = if (small) 12.5.sp else 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PillButton(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    bg: Color = colors.accentSoft,
    fg: Color = colors.accent,
    small: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier.height(if (small) 32.dp else 36.dp).clip(RoundedCornerShape(50)).background(bg)
            .clickable(onClick = onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    colors: AppColors,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    bg: Color = colors.well,
    tint: Color = colors.summary,
    iconSize: Dp = 18.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}
