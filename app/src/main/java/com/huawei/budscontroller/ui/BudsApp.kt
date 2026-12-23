package com.huawei.budscontroller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.BudsRepository
import com.huawei.budscontroller.data.EarSide
import com.huawei.budscontroller.data.GestureType
import com.huawei.budscontroller.data.UpdatePrompt
import com.huawei.budscontroller.data.UpdateRepository
import com.huawei.budscontroller.data.UpdateRules
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.screens.AboutScreen
import com.huawei.budscontroller.ui.screens.EqualizerScreen
import com.huawei.budscontroller.ui.screens.FindScreen
import com.huawei.budscontroller.ui.screens.GesturesScreen
import com.huawei.budscontroller.ui.screens.HomeScreen
import com.huawei.budscontroller.ui.screens.InfoScreen
import com.huawei.budscontroller.ui.screens.LinkShareDialog
import com.huawei.budscontroller.ui.screens.NoiseScreen
import com.huawei.budscontroller.ui.screens.ScanScreen
import com.huawei.budscontroller.ui.screens.UpdatePromptDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 应用主入口：管理页面栈与全局提示，各页面独立收集状态。 */
@Composable
fun BudsApp() {
    val context = LocalContext.current
    val repo = remember { BudsRepository(context) }
    val updateRepo = remember { UpdateRepository(context) }
    val toast by repo.toast.collectAsState()
    val updatePrompt by updateRepo.prompt.collectAsState()
    val backStack = remember { mutableStateListOf("home") }
    val current = backStack.last()
    var gestureTarget by remember { mutableStateOf<Pair<EarSide, GestureType>?>(null) }
    var lanzouShare by remember { mutableStateOf<Pair<String, String>?>(null) }
    var officialSiteOpen by remember { mutableStateOf(false) }
    var gitHubOpen by remember { mutableStateOf(false) }

    fun navigate(route: String) {
        gestureTarget = null
        if (route != current) backStack.add(route)
    }

    fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(1800)
            repo.consumeToast()
        }
    }

    // 进入软件后后台检测更新，有新版本时弹窗询问是否更新
    LaunchedEffect(Unit) {
        delay(1200)
        updateRepo.checkForUpdate()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .hierarchicalFocusGroup(active = true)
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = if (current == "home") Modifier.fillMaxSize()
            else Modifier.fillMaxSize().padding(top = 48.dp)
        ) {
            when (current) {
                "home" -> HomeRoute(repo) { navigate(it) }
                "noise" -> NoiseRoute(repo)
                "equalizer" -> EqualizerRoute(repo)
                "gestures" -> GesturesRoute(repo, gestureTarget) { gestureTarget = it }
                "info" -> InfoRoute(repo)
                "scan" -> ScanRoute(repo) { back() }
                "find" -> FindRoute(repo)
                "about" -> AboutRoute(
                    repo = repo,
                    updateRepo = updateRepo,
                    onOpenLanzou = { url, code -> lanzouShare = url to code },
                    onOpenOfficialSite = { officialSiteOpen = true },
                    onOpenGitHub = { gitHubOpen = true }
                )
                else -> HomeRoute(repo) { navigate(it) }
            }
        }

        if (current != "home") {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
            ) {
                FastButton(
                    onClick = { back() },
                    modifier = Modifier.size(width = 120.dp, height = 40.dp)
                ) {
                    Text("‹  返回")
                }
            }
        }

        if (!toast.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Text(
                    text = toast.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (officialSiteOpen) {
            LinkShareDialog(
                title = "官网",
                url = UpdateRules.OFFICIAL_SITE_URL,
                onDismiss = { officialSiteOpen = false }
            )
        }

        lanzouShare?.let { (url, code) ->
            LinkShareDialog(
                title = "蓝奏云分享",
                url = url,
                extractCode = code,
                onDismiss = { lanzouShare = null }
            )
        }

        if (gitHubOpen) {
            LinkShareDialog(
                title = "GitHub",
                url = UpdateRules.GITHUB_REPO_URL,
                copyLabel = "复制链接",
                onDismiss = { gitHubOpen = false }
            )
        }

        updatePrompt?.let { prompt ->
            when (prompt) {
                is UpdatePrompt.Available -> {
                    val info = prompt.info
                    UpdatePromptDialog(
                        title = "发现新版本",
                        versionText = "v${info.versionName} · ${formatApkSize(info.size)}",
                        message = buildString {
                            append("是否立即下载并更新？")
                            if (info.releaseNotes.isNotBlank()) {
                                append("\n").append(info.releaseNotes)
                            }
                        },
                        confirmLabel = "立即更新",
                        onConfirm = updateRepo::confirmUpdate,
                        onDismiss = updateRepo::dismissPrompt
                    )
                }
                is UpdatePrompt.DownloadComplete -> {
                    UpdatePromptDialog(
                        title = "下载完成",
                        versionText = "v${prompt.info.versionName} · 已校验",
                        message = "是否保存安装包到「下载」目录并安装？",
                        confirmLabel = "保存安装包",
                        onConfirm = updateRepo::saveDownloadedPackage,
                        onDismiss = updateRepo::dismissPrompt
                    )
                }
            }
        }
    }
}

private fun formatApkSize(bytes: Long): String =
    if (bytes >= 1024L * 1024L) "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else "${bytes / 1024L} KB"

@Composable
private fun HomeRoute(repo: BudsRepository, onNavigate: (String) -> Unit) {
    val state by repo.state.collectAsState()
    HomeScreen(state = state, onAncSelect = repo::setAncMode, onNavigate = onNavigate)
}

@Composable
private fun NoiseRoute(repo: BudsRepository) {
    val state by repo.state.collectAsState()
    NoiseScreen(
        mode = state.ancMode,
        level = state.ancLevel,
        supported = state.capabilities.anc,
        onMode = repo::setAncMode,
        onLevel = repo::setAncLevel
    )
}

@Composable
private fun EqualizerRoute(repo: BudsRepository) {
    val state by repo.state.collectAsState()
    EqualizerScreen(
        current = state.eqPreset,
        supported = state.capabilities.supportedEq,
        onSelect = repo::setEq
    )
}

@Composable
private fun GesturesRoute(
    repo: BudsRepository,
    editingTarget: Pair<EarSide, GestureType>?,
    onEditTarget: (Pair<EarSide, GestureType>?) -> Unit
) {
    val state by repo.state.collectAsState()
    GesturesScreen(state, editingTarget, onEditTarget) { side, type, action ->
        repo.setGesture(side, type, action)
    }
}

@Composable
private fun InfoRoute(repo: BudsRepository) {
    val state by repo.state.collectAsState()
    InfoScreen(state, repo::setDualConnection, repo::setInEarDetection, repo::factoryReset)
}

@Composable
private fun ScanRoute(repo: BudsRepository, onBack: () -> Unit) {
    val devices by repo.scanned.collectAsState()
    val scanning by repo.scanning.collectAsState()
    val scope = rememberCoroutineScope()
    ScanScreen(
        devices = devices,
        scanning = scanning,
        onScan = { scope.launch { repo.startScan() } },
        onConnect = { device -> scope.launch { repo.connect(device); onBack() } },
        onDemo = { repo.enableDemo(); onBack() },
        onClipDemo = { repo.enableClipDemo(); onBack() },
        onAirPodsDemo = { repo.enableAirPodsDemo(); onBack() }
    )
}

@Composable
private fun FindRoute(repo: BudsRepository) {
    val state by repo.state.collectAsState()
    FindScreen(ringing = state.ringing, onToggle = repo::toggleFindBuds)
}

@Composable
private fun AboutRoute(
    repo: BudsRepository,
    updateRepo: UpdateRepository,
    onOpenLanzou: (String, String) -> Unit,
    onOpenOfficialSite: () -> Unit,
    onOpenGitHub: () -> Unit
) {
    val state by repo.state.collectAsState()
    val updateState by updateRepo.state.collectAsState()
    AboutScreen(
        state = state,
        updateState = updateState,
        onCheckUpdate = updateRepo::checkForUpdate,
        onDownloadUpdate = updateRepo::downloadUpdate,
        onInstallUpdate = updateRepo::installDownloaded,
        onCancelUpdate = updateRepo::cancelDownload,
        onDemo = repo::enableDemo,
        onClipDemo = repo::enableClipDemo,
        onAirPodsDemo = repo::enableAirPodsDemo,
        onDisconnect = repo::disconnect,
        onOpenLanzou = onOpenLanzou,
        onOpenOfficialSite = onOpenOfficialSite,
        onOpenGitHub = onOpenGitHub
    )
}
