package net.rainview.colortweaks.ui.screens

import com.quicktoolbox.kt.ui.swipeTabs
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingTabBar
import com.quicktoolbox.kt.guard.ui.components.CouiTabItem
import com.quicktoolbox.kt.guard.ui.icons.rounded.Download
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdate
import com.quicktoolbox.kt.guard.ui.icons.rounded.Verified

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.icons.rounded.Download
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.download.DownloadActions
import net.rainview.colortweaks.download.DownloadEngine
import net.rainview.colortweaks.download.DownloadKind
import net.rainview.colortweaks.download.DownloadSettings
import net.rainview.colortweaks.download.DownloadSettingsData
import net.rainview.colortweaks.download.DownloadStatus
import net.rainview.colortweaks.download.DownloadStore
import net.rainview.colortweaks.download.DownloadTask
import net.rainview.colortweaks.download.SocialPlatform
import net.rainview.colortweaks.download.SocialSession
import net.rainview.colortweaks.download.GitHubUpdates
import net.rainview.colortweaks.download.InstalledAppChoice
import net.rainview.colortweaks.download.ReleaseAsset
import net.rainview.colortweaks.download.TrackedApp
import net.rainview.colortweaks.download.VideoEngineClient
import net.rainview.colortweaks.download.VideoQuality
import net.rainview.colortweaks.download.formatDownloadBytes
import net.rainview.colortweaks.download.formatEta
import net.rainview.colortweaks.download.formatEtaSeconds
import net.rainview.colortweaks.ui.CouiPage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DownloadTab { DOWNLOADS, UPDATES, DONE }
private enum class AddDialog { NONE, LINK, STREAM, GITHUB, VIDEO_INSTALL, VIDEO_QUALITY }

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    sharedText: String = "",
    sharedNonce: Int = 0,
    initialTab: String = "",
    initialSettings: Boolean = false,
    initialNonce: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        DownloadStore.init(context)
    }
    val remotePrefs = XposedBridgeState.remotePrefs
    LaunchedEffect(remotePrefs) {
        if (remotePrefs != null) syncInstallerFromInxLocker(context)
    }

    val tasks by DownloadStore.tasks.collectAsState()
    val trackedApps by DownloadStore.trackedApps.collectAsState()
    val speeds by DownloadEngine.speeds.collectAsState()
    val videoEngineState by VideoEngineClient.state.collectAsState()
    val updateStates = remember(context, trackedApps) {
        trackedApps.associate { it.id to GitHubUpdates.updateState(context, it) }
    }
    val installedVersions = remember(context, trackedApps) {
        trackedApps.associate { it.id to GitHubUpdates.installedVersion(context, it) }
    }

    var tab by rememberSaveable {
        mutableStateOf(
            when (initialTab.lowercase(Locale.ROOT)) {
                "updates" -> DownloadTab.UPDATES
                "done" -> DownloadTab.DONE
                else -> DownloadTab.DOWNLOADS
            },
        )
    }
    var showSettings by rememberSaveable { mutableStateOf(initialSettings) }
    var addDialog by rememberSaveable { mutableStateOf(AddDialog.NONE) }
    var input by rememberSaveable { mutableStateOf("") }
    var includePrerelease by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(DownloadSettings.load(context)) }
    var linkTarget by remember { mutableStateOf<TrackedApp?>(null) }
    var assetTarget by remember { mutableStateOf<TrackedApp?>(null) }
    var removeTarget by remember { mutableStateOf<TrackedApp?>(null) }
    var deleteTaskTarget by remember { mutableStateOf<DownloadTask?>(null) }
    var pendingVideoUrl by rememberSaveable { mutableStateOf("") }
    var selectedVideoQuality by remember { mutableStateOf(VideoQuality.BEST) }
    var companionInstallOpened by remember { mutableStateOf(false) }
    var loginPlatform by rememberSaveable { mutableStateOf<SocialPlatform?>(null) }
    var loginTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var socialSessionVersion by remember { mutableStateOf(0) }
    var companionPollDeadline by remember { mutableStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val currentShowSettings by rememberUpdatedState(showSettings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = event == Lifecycle.Event.ON_RESUME ||
                (isResumed && event != Lifecycle.Event.ON_PAUSE &&
                    event != Lifecycle.Event.ON_STOP && event != Lifecycle.Event.ON_DESTROY)
            if (event == Lifecycle.Event.ON_RESUME) {
                VideoEngineClient.refresh(context, requestStatus = true)
                if (currentShowSettings) settings = DownloadSettings.load(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var handledInitialNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(initialNonce) {
        if (initialNonce <= 0 || initialNonce == handledInitialNonce) return@LaunchedEffect
        handledInitialNonce = initialNonce
        tab = when (initialTab.lowercase(Locale.ROOT)) {
            "updates" -> DownloadTab.UPDATES
            "done" -> DownloadTab.DONE
            else -> DownloadTab.DOWNLOADS
        }
        showSettings = initialSettings
        if (showSettings) {
            settings = DownloadSettings.load(context)
            VideoEngineClient.refresh(context, requestStatus = true)
        }
    }

    LaunchedEffect(Unit) {
        VideoEngineClient.refresh(context, requestStatus = true)
        VideoEngineClient.reattachRunningTasks(context)
    }
    DisposableEffect(Unit) {
        onDispose { VideoEngineClient.releaseIfIdle() }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Chống thông báo lặp: bấm nhiều lần cùng một nút chỉ hiện một
    // snackbar, thông báo mới thay thông báo cũ thay vì xếp hàng.
    var messageJob by remember { mutableStateOf<Job?>(null) }
    var lastMessage by remember { mutableStateOf("") }
    var lastMessageAt by remember { mutableStateOf(0L) }

    fun showMessage(message: String) {
        val now = System.currentTimeMillis()
        if (message == lastMessage && now - lastMessageAt < 2_500L) return
        lastMessage = message
        lastMessageAt = now
        messageJob?.cancel()
        messageJob = scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun enqueueDownload(
        url: String,
        fileName: String = "",
        trackedId: String = "",
        sourceLabel: String = "",
        expectedSha256: String = "",
    ) {
        requestNotificationPermissionIfNeeded()
        DownloadEngine.enqueue(
            context = context,
            url = url,
            fileName = fileName,
            trackedId = trackedId,
            sourceLabel = sourceLabel,
            expectedSha256 = expectedSha256,
        )
        tab = DownloadTab.DOWNLOADS
    }

    fun openVideoQuality(url: String) {
        pendingVideoUrl = url
        selectedVideoQuality = VideoQuality.BEST
        addDialog = AddDialog.VIDEO_QUALITY
    }

    fun handleVideoLink(url: String) {
        pendingVideoUrl = url
        val engine = VideoEngineClient.refresh(context, requestStatus = true)
        if (engine.installed && engine.signatureMatches) {
            openVideoQuality(url)
        } else {
            companionInstallOpened = false
            addDialog = AddDialog.VIDEO_INSTALL
        }
    }

    fun handleUnifiedLink(rawInput: String) {
        val url = DownloadEngine.extractUrl(rawInput)
        if (url == null) {
            // Cho phép nhập owner/repo không có https:// như dialog GitHub cũ.
            if (GitHubUpdates.parseRepo(rawInput) != null) {
                input = rawInput.trim()
                addDialog = AddDialog.GITHUB
            } else {
                showMessage(context.getString(R.string.ct_dl_invalid_link))
            }
            return
        }
        when {
            GitHubUpdates.isRepoUrl(url) -> {
                input = url
                addDialog = AddDialog.GITHUB
            }
            VideoEngineClient.isVideoUrl(url) -> handleVideoLink(url)
            else -> {
                enqueueDownload(url)
                addDialog = AddDialog.NONE
                input = ""
            }
        }
    }

    val companionFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = VideoEngineClient.installFromUri(context, uri)
            busy = false
            result.onSuccess {
                companionInstallOpened = true
                companionPollDeadline = System.currentTimeMillis() + 180_000L
                showMessage(context.getString(R.string.ct_dl_companion_update_started))
            }.onFailure {
                showMessage(errorText(context, it.message))
            }
        }
    }

    fun installCompanion() {
        if (busy) return
        companionFilePicker.launch(
            arrayOf("application/vnd.android.package-archive", "*/*"),
        )
    }

    fun installTask(task: DownloadTask) {
        if (task.signatureMatches == false) {
            showMessage(context.getString(R.string.ct_dl_signature_mismatch))
            return
        }
        val currentSettings = DownloadSettings.load(context)
        val usesChosenInstaller = currentSettings.installerEnabled &&
            currentSettings.installerPackage.isNotBlank()
        if (!usesChosenInstaller &&
            Build.VERSION.SDK_INT >= 26 &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            showMessage(context.getString(R.string.ct_dl_install_permission_needed))
            DownloadActions.openInstallPermissionSettings(context)
            return
        }
        DownloadActions.installApk(context, task).onFailure {
            showMessage(
                context.getString(
                    R.string.ct_dl_action_failed,
                    it.message ?: it.javaClass.simpleName,
                ),
            )
        }
    }

    LaunchedEffect(sharedNonce) {
        if (sharedNonce <= 0 || sharedText.isBlank()) return@LaunchedEffect
        val url = DownloadEngine.extractUrl(sharedText) ?: return@LaunchedEffect
        input = url
        tab = DownloadTab.DOWNLOADS
        addDialog = AddDialog.LINK
    }

    // Trong lúc dialog cài companion đang mở, chỉ kiểm tra khi màn hình đang
    // RESUMED và tối đa 3 phút cho một lượt mở dialog/cài đặt. Cài xong thì
    // tự chuyển sang chọn chất lượng; hết hạn vẫn còn nút kiểm tra thủ công.
    LaunchedEffect(addDialog) {
        if (addDialog == AddDialog.VIDEO_INSTALL) {
            companionPollDeadline = System.currentTimeMillis() + 180_000L
        }
    }
    LaunchedEffect(addDialog, isResumed, companionInstallOpened) {
        if (addDialog != AddDialog.VIDEO_INSTALL || !isResumed) return@LaunchedEffect
        if (companionPollDeadline <= 0L) {
            companionPollDeadline = System.currentTimeMillis() + 180_000L
        }
        while (isResumed && System.currentTimeMillis() < companionPollDeadline) {
            delay(2_000L)
            if (!isResumed) break
            val engine = VideoEngineClient.refresh(context, requestStatus = true)
            if (engine.installed && engine.signatureMatches) {
                companionInstallOpened = false
                companionPollDeadline = 0L
                if (pendingVideoUrl.isNotBlank()) {
                    openVideoQuality(pendingVideoUrl)
                } else {
                    addDialog = AddDialog.NONE
                    showMessage(
                        context.getString(R.string.ct_dl_companion_installed_message),
                    )
                }
                break
            }
        }
    }

    LaunchedEffect(Unit) {
        val current = DownloadSettings.load(context)
        settings = current
        if (current.checkOnOpen && DownloadStore.trackedApps.value.isNotEmpty()) {
            val stale = DownloadStore.trackedApps.value.any {
                System.currentTimeMillis() - it.lastCheckedAt > 15L * 60L * 1000L
            }
            if (stale) {
                checking = true
                GitHubUpdates.checkAll(context)
                checking = false
            }
        }
    }

    val initiallyCompleted = remember {
        DownloadStore.tasks.value
            .filter { it.status == DownloadStatus.COMPLETED }
            .map { it.id }
            .toMutableSet()
    }
    LaunchedEffect(tasks, settings.autoInstallApk) {
        val newlyCompleted = tasks.firstOrNull {
            it.status == DownloadStatus.COMPLETED &&
                it.isApk &&
                it.error.isBlank() &&
                it.signatureMatches != false &&
                it.id !in initiallyCompleted
        }
        if (newlyCompleted != null) {
            initiallyCompleted += newlyCompleted.id
            if (settings.autoInstallApk) installTask(newlyCompleted)
        }
    }

    BackHandler(enabled = showSettings) { showSettings = false }

    Box(modifier.fillMaxSize()) {
        if (showSettings) {
            DownloadSettingsPage(
                settings = settings,
                onSettingsChange = { updated ->
                    settings = updated
                    DownloadSettings.save(context, updated)
                },
                onBack = { showSettings = false },
                snackbarHostState = snackbarHostState,
                onShowMessage = ::showMessage,
                socialSessionVersion = socialSessionVersion,
                onOpenLogin = { platform ->
                    loginTaskId = null
                    loginPlatform = platform
                },
            )
        } else {
            CouiPage(
                title = stringResource(R.string.ct_dl_name),
                subtitle = stringResource(R.string.ct_dl_subtitle),
                modifier = Modifier.fillMaxSize()
                    .swipeTabs { dir ->
                        val tabs = DownloadTab.entries
                        tab = tabs[(tabs.indexOf(tab) + dir).coerceIn(0, tabs.lastIndex)]
                    },
                onBack = onBack,
                snackbarHostState = snackbarHostState,
                actions = {
                    IconButton(onClick = {
                        input = clipboardUrl(context).orEmpty()
                        addDialog = AddDialog.LINK
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.ct_dl_add),
                            tint = COUITheme.colorScheme.labelPrimary,
                        )
                    }
                    IconButton(onClick = {
                        settings = DownloadSettings.load(context)
                        showSettings = true
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.ct_dl_settings),
                            tint = COUITheme.colorScheme.labelPrimary,
                        )
                    }
                },
            ) {
                item(key = "tabs") {
                    DownloadTabs(tab = tab, onTabChange = { tab = it })
                }

                when (tab) {
                    DownloadTab.DOWNLOADS -> {
                        val activeTasks = tasks.filter {
                            it.status != DownloadStatus.COMPLETED
                        }
                        item(key = "download_summary") {
                            DownloadSummaryCard(
                                activeCount = activeTasks.count {
                                    it.status == DownloadStatus.RUNNING ||
                                        it.status == DownloadStatus.QUEUED
                                },
                                totalSpeed = speeds.values.sum(),
                            )
                        }
                        if (activeTasks.isEmpty()) {
                            item(key = "download_empty") {
                                EmptyCard(
                                    title = stringResource(R.string.ct_dl_empty_downloads),
                                    summary = stringResource(
                                        R.string.ct_dl_empty_downloads_summary,
                                    ),
                                )
                            }
                        } else {
                            items(activeTasks, key = { "task_${it.id}" }) { task ->
                                DownloadTaskCard(
                                    task = task,
                                    speed = speeds[task.id] ?: 0L,
                                    onPause = { DownloadEngine.pause(task.id) },
                                    onResume = {
                                        requestNotificationPermissionIfNeeded()
                                        DownloadEngine.resume(context, task.id)
                                    },
                                    onCancel = { deleteTaskTarget = task },
                                    onSocialLogin = { platform ->
                                        loginTaskId = task.id
                                        loginPlatform = platform
                                    },
                                )
                            }
                        }
                        item(key = "add_download") {
                            AddCard(
                                title = stringResource(R.string.ct_dl_add_link),
                                summary = stringResource(R.string.ct_dl_add_link_summary),
                                onClick = {
                                    input = clipboardUrl(context).orEmpty()
                                    addDialog = AddDialog.LINK
                                },
                            )
                        }
                        item(key = "add_stream") {
                            AddCard(
                                title = stringResource(R.string.ct_dl_add_stream),
                                summary = stringResource(R.string.ct_dl_add_stream_summary),
                                onClick = {
                                    input = clipboardUrl(context).orEmpty()
                                    addDialog = AddDialog.STREAM
                                },
                            )
                        }
                    }

                    DownloadTab.UPDATES -> {
                        item(key = "check_updates") {
                            ActionButton(
                                text = stringResource(
                                    if (checking) {
                                        R.string.ct_dl_checking_updates
                                    } else {
                                        R.string.ct_dl_check_updates
                                    },
                                ),
                                primary = true,
                                enabled = !checking,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                onClick = {
                                    checking = true
                                    scope.launch {
                                        val result = GitHubUpdates.checkAll(context)
                                        checking = false
                                        result.onSuccess {
                                            showMessage(
                                                context.getString(
                                                    R.string.ct_dl_checked_updates,
                                                    it,
                                                ),
                                            )
                                        }.onFailure {
                                            showMessage(errorText(context, it.message))
                                        }
                                    }
                                },
                            )
                        }

                        val withUpdates = trackedApps.filter {
                            updateStates[it.id] == GitHubUpdates.UpdateState.UPDATE_AVAILABLE ||
                                updateStates[it.id] == GitHubUpdates.UpdateState.NOT_INSTALLED
                        }
                        val others = trackedApps.filterNot { it in withUpdates }

                        if (trackedApps.isEmpty()) {
                            item(key = "updates_empty") {
                                EmptyCard(
                                    title = stringResource(R.string.ct_dl_empty_updates),
                                    summary = stringResource(
                                        R.string.ct_dl_empty_updates_summary,
                                    ),
                                )
                            }
                        }
                        if (withUpdates.isNotEmpty()) {
                            item(key = "updates_available_title") {
                                SmallTitle(
                                    text = stringResource(R.string.ct_dl_updates_available),
                                )
                            }
                            items(withUpdates, key = { "tracked_${it.id}" }) { tracked ->
                                TrackedAppCard(
                                    tracked = tracked,
                                    state = updateStates[tracked.id]
                                        ?: GitHubUpdates.UpdateState.UNKNOWN,
                                    installedVersion = installedVersions[tracked.id].orEmpty(),
                                    onUpdate = {
                                        enqueueDownload(
                                            url = tracked.assetUrl,
                                            fileName = tracked.assetName,
                                            trackedId = tracked.id,
                                            sourceLabel = tracked.repoPath,
                                            expectedSha256 = tracked.assetSha256,
                                        )
                                    },
                                    onChooseAsset = { assetTarget = tracked },
                                    onLinkApp = { linkTarget = tracked },
                                    onRemove = { removeTarget = tracked },
                                    onPrereleaseChange = { enabled ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.includePrerelease = enabled
                                            it.etag = ""
                                        }
                                        scope.launch {
                                            GitHubUpdates.check(context, tracked.id)
                                        }
                                    },
                                    onCheckChange = { enabled ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.checkEnabled = enabled
                                        }
                                        if (enabled) {
                                            scope.launch {
                                                GitHubUpdates.check(context, tracked.id)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                        if (others.isNotEmpty()) {
                            item(key = "tracking_title") {
                                SmallTitle(text = stringResource(R.string.ct_dl_tracking))
                            }
                            items(others, key = { "tracked_${it.id}" }) { tracked ->
                                TrackedAppCard(
                                    tracked = tracked,
                                    state = updateStates[tracked.id]
                                        ?: GitHubUpdates.UpdateState.UNKNOWN,
                                    installedVersion = installedVersions[tracked.id].orEmpty(),
                                    onUpdate = {
                                        enqueueDownload(
                                            url = tracked.assetUrl,
                                            fileName = tracked.assetName,
                                            trackedId = tracked.id,
                                            sourceLabel = tracked.repoPath,
                                            expectedSha256 = tracked.assetSha256,
                                        )
                                    },
                                    onChooseAsset = { assetTarget = tracked },
                                    onLinkApp = { linkTarget = tracked },
                                    onRemove = { removeTarget = tracked },
                                    onPrereleaseChange = { enabled ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.includePrerelease = enabled
                                            it.etag = ""
                                        }
                                        scope.launch {
                                            GitHubUpdates.check(context, tracked.id)
                                        }
                                    },
                                    onCheckChange = { enabled ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.checkEnabled = enabled
                                        }
                                        if (enabled) {
                                            scope.launch {
                                                GitHubUpdates.check(context, tracked.id)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                        item(key = "add_github") {
                            AddCard(
                                title = stringResource(R.string.ct_dl_add_github),
                                summary = stringResource(R.string.ct_dl_add_github_summary),
                                onClick = {
                                    input = clipboardUrl(context).orEmpty()
                                    addDialog = AddDialog.GITHUB
                                },
                            )
                        }
                    }

                    DownloadTab.DONE -> {
                        val doneTasks = tasks.filter {
                            it.status == DownloadStatus.COMPLETED
                        }
                        if (doneTasks.isEmpty()) {
                            item(key = "done_empty") {
                                EmptyCard(
                                    title = stringResource(R.string.ct_dl_empty_done),
                                    summary = stringResource(R.string.ct_dl_empty_done_summary),
                                )
                            }
                        } else {
                            items(doneTasks, key = { "done_${it.id}" }) { task ->
                                CompletedTaskCard(
                                    task = task,
                                    onInstall = { installTask(task) },
                                    onOpen = {
                                        DownloadActions.openFile(context, task).onFailure {
                                            showMessage(
                                                context.getString(
                                                    R.string.ct_dl_action_failed,
                                                    it.message ?: it.javaClass.simpleName,
                                                ),
                                            )
                                        }
                                    },
                                    onUnzip = {
                                        scope.launch {
                                            showMessage(
                                                context.getString(R.string.ct_dl_unzipping),
                                            )
                                            runCatching {
                                                DownloadActions.unzip(context, task)
                                            }.onSuccess { count ->
                                                DownloadStore.updateTask(task.id) {
                                                    it.note = "unzipped"
                                                }
                                                showMessage(
                                                    context.getString(
                                                        R.string.ct_dl_unzipped,
                                                        count,
                                                    ),
                                                )
                                            }.onFailure {
                                                showMessage(errorText(context, it.message))
                                            }
                                        }
                                    },
                                    onShare = {
                                        DownloadActions.shareFile(context, task).onFailure {
                                            showMessage(
                                                context.getString(
                                                    R.string.ct_dl_action_failed,
                                                    it.message ?: it.javaClass.simpleName,
                                                ),
                                            )
                                        }
                                    },
                                    onFolder = {
                                        DownloadActions.openDownloadsFolder(context, task)
                                            .onFailure {
                                                showMessage(
                                                    context.getString(
                                                        R.string.ct_dl_folder_failed,
                                                    ),
                                                )
                                            }
                                    },
                                    onDelete = { deleteTaskTarget = task },
                                )
                            }
                        }
                        item(key = "done_note") {
                            Text(
                                text = stringResource(R.string.ct_dl_saved_location),
                                color = COUITheme.colorScheme.labelSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        when (addDialog) {
            AddDialog.NONE -> Unit
            AddDialog.LINK -> InputDialog(
                title = stringResource(R.string.ct_dl_add_link),
                label = stringResource(R.string.ct_dl_link_label),
                value = input,
                onValueChange = { input = it },
                confirmText = stringResource(R.string.ct_dl_continue),
                busy = busy,
                extra = {
                    Text(
                        text = stringResource(R.string.ct_dl_link_dialog_summary),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                    )
                },
                onDismiss = { if (!busy) addDialog = AddDialog.NONE },
                onConfirm = { handleUnifiedLink(input) },
            )
            AddDialog.STREAM -> InputDialog(
                title = stringResource(R.string.ct_dl_add_stream),
                label = stringResource(R.string.ct_dl_stream_label),
                value = input,
                onValueChange = { input = it },
                confirmText = stringResource(R.string.ct_dl_continue),
                busy = busy,
                extra = {
                    Text(
                        text = stringResource(R.string.ct_dl_stream_dialog_summary),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                    )
                },
                onDismiss = { if (!busy) addDialog = AddDialog.NONE },
                onConfirm = {
                    val url = DownloadEngine.extractUrl(input)
                    if (url == null || !VideoEngineClient.isStreamUrl(url)) {
                        showMessage(context.getString(R.string.ct_dl_invalid_stream))
                    } else {
                        handleVideoLink(url)
                    }
                },
            )
            AddDialog.VIDEO_INSTALL -> VideoEngineInstallDialog(
                state = videoEngineState,
                busy = busy,
                installOpened = companionInstallOpened,
                onDismiss = {
                    if (!busy) {
                        addDialog = AddDialog.NONE
                        pendingVideoUrl = ""
                        companionInstallOpened = false
                    }
                },
                onInstall = ::installCompanion,
                onCheckAgain = {
                    val engine = VideoEngineClient.refresh(
                        context,
                        requestStatus = true,
                    )
                    if (engine.installed && engine.signatureMatches) {
                        companionInstallOpened = false
                        if (pendingVideoUrl.isNotBlank()) {
                            openVideoQuality(pendingVideoUrl)
                        } else {
                            addDialog = AddDialog.NONE
                        }
                    } else {
                        showMessage(
                            errorText(
                                context,
                                engine.lastError.ifBlank {
                                    "video_engine_not_installed"
                                },
                            ),
                        )
                    }
                },
            )
            AddDialog.VIDEO_QUALITY -> VideoQualityDialog(
                selected = selectedVideoQuality,
                onSelect = { selectedVideoQuality = it },
                onDismiss = {
                    addDialog = AddDialog.NONE
                    pendingVideoUrl = ""
                },
                onConfirm = {
                    val url = pendingVideoUrl
                    if (url.isNotBlank()) {
                        requestNotificationPermissionIfNeeded()
                        VideoEngineClient.enqueue(
                            context = context,
                            url = url,
                            quality = selectedVideoQuality,
                        )
                        tab = DownloadTab.DOWNLOADS
                    }
                    addDialog = AddDialog.NONE
                    pendingVideoUrl = ""
                    input = ""
                },
            )
            AddDialog.GITHUB -> InputDialog(
                title = stringResource(R.string.ct_dl_add_github),
                label = stringResource(R.string.ct_dl_github_label),
                value = input,
                onValueChange = { input = it },
                confirmText = stringResource(R.string.ct_dl_add_and_check),
                busy = busy,
                extra = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ct_dl_include_prerelease),
                                color = COUITheme.colorScheme.labelPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = stringResource(
                                    R.string.ct_dl_include_prerelease_summary,
                                ),
                                color = COUITheme.colorScheme.labelSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        CouiSwitch(
                            checked = includePrerelease,
                            onCheckedChange = { includePrerelease = it },
                        )
                    }
                },
                onDismiss = { if (!busy) addDialog = AddDialog.NONE },
                onConfirm = {
                    if (GitHubUpdates.parseRepo(input) == null) {
                        showMessage(context.getString(R.string.ct_dl_invalid_github))
                    } else {
                        busy = true
                        scope.launch {
                            val result = GitHubUpdates.addAndCheck(
                                context,
                                input,
                                includePrerelease,
                            )
                            busy = false
                            result.onSuccess {
                                addDialog = AddDialog.NONE
                                input = ""
                                tab = DownloadTab.UPDATES
                                showMessage(
                                    context.getString(R.string.ct_dl_github_added, it.name),
                                )
                            }.onFailure {
                                showMessage(errorText(context, it.message))
                            }
                        }
                    }
                },
            )
        }

        linkTarget?.let { tracked ->
            LinkAppDialog(
                tracked = tracked,
                onDismiss = { linkTarget = null },
                onSelect = { app ->
                    DownloadStore.updateTracked(tracked.id) {
                        it.packageName = app.packageName
                        it.name = app.label
                    }
                    linkTarget = null
                },
                onUnlink = {
                    DownloadStore.updateTracked(tracked.id) { it.packageName = "" }
                    linkTarget = null
                },
            )
        }

        assetTarget?.let { tracked ->
            AssetDialog(
                tracked = tracked,
                onDismiss = { assetTarget = null },
                onSelect = { asset ->
                    DownloadStore.updateTracked(tracked.id) {
                        it.assetName = asset.name
                        it.assetUrl = asset.url
                        it.assetSizeBytes = asset.sizeBytes
                        it.assetSha256 = asset.sha256
                    }
                    assetTarget = null
                },
            )
        }

        removeTarget?.let { tracked ->
            ConfirmDialog(
                title = stringResource(R.string.ct_dl_remove_tracking_title),
                message = stringResource(
                    R.string.ct_dl_remove_tracking_summary,
                    tracked.name,
                ),
                confirmText = stringResource(R.string.ct_dl_remove),
                onDismiss = { removeTarget = null },
                onConfirm = {
                    DownloadStore.removeTracked(tracked.id)
                    removeTarget = null
                },
            )
        }

        loginPlatform?.let { platform ->
            SocialLoginPage(
                platform = platform,
                onClose = {
                    loginPlatform = null
                    loginTaskId = null
                },
                onSuccess = {
                    loginPlatform = null
                    socialSessionVersion++
                    showMessage(
                        context.getString(
                            R.string.ct_dl_account_login_success,
                            platform.label,
                        ),
                    )
                    // Đăng nhập xong tự thử tải lại task đang chờ.
                    loginTaskId?.let { taskId ->
                        requestNotificationPermissionIfNeeded()
                        DownloadEngine.resume(context, taskId)
                    }
                    loginTaskId = null
                },
            )
        }
        deleteTaskTarget?.let { task ->
            ConfirmDialog(
                title = stringResource(
                    if (task.status == DownloadStatus.COMPLETED) {
                        R.string.ct_dl_delete_file_title
                    } else {
                        R.string.ct_dl_cancel_download_title
                    },
                ),
                message = stringResource(
                    R.string.ct_dl_delete_file_summary,
                    task.fileName.ifBlank { task.url },
                ),
                confirmText = stringResource(
                    if (task.status == DownloadStatus.COMPLETED) {
                        R.string.ct_dl_delete
                    } else {
                        R.string.ct_dl_cancel
                    },
                ),
                onDismiss = { deleteTaskTarget = null },
                onConfirm = {
                    if (task.status == DownloadStatus.COMPLETED) {
                        DownloadEngine.delete(context, task.id)
                    } else {
                        DownloadEngine.cancel(context, task.id)
                    }
                    deleteTaskTarget = null
                },
            )
        }
    }
}

@Composable
private fun DownloadTabs(tab: DownloadTab, onTabChange: (DownloadTab) -> Unit) {
    // Thanh tab con COUI chuẩn Coogle (FloatingNavigationBar gốc).
    val tabs = listOf(
        DownloadTab.DOWNLOADS to CouiTabItem(stringResource(R.string.ct_dl_tab_downloads), Icons.Rounded.Download),
        DownloadTab.UPDATES to CouiTabItem(stringResource(R.string.ct_dl_tab_updates), Icons.Rounded.SystemUpdate),
        DownloadTab.DONE to CouiTabItem(stringResource(R.string.ct_dl_tab_done), Icons.Rounded.Verified),
    )
    CouiFloatingTabBar(
        items = tabs.map { it.second },
        selectedIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0),
        onSelect = { onTabChange(tabs[it].first) }
    )
}

@Composable
private fun DownloadSummaryCard(activeCount: Int, totalSpeed: Long) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ct_dl_total_speed),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
                Text(
                    text = if (totalSpeed > 0) {
                        "${formatDownloadBytes(totalSpeed)}/s"
                    } else {
                        stringResource(R.string.ct_dl_no_active_download)
                    },
                    color = COUITheme.colorScheme.labelPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.ct_dl_downloading_count),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
                Text(
                    text = activeCount.toString(),
                    color = COUITheme.colorScheme.labelPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    speed: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onSocialLogin: (SocialPlatform) -> Unit = {},
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileBadge(task.fileName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = task.title.ifBlank {
                            task.fileName.ifBlank {
                                stringResource(R.string.ct_dl_preparing_file)
                            }
                        },
                        color = COUITheme.colorScheme.labelPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOf(
                            task.sourceLabel.ifBlank { hostOf(task.url) },
                            if (task.kind == DownloadKind.VIDEO &&
                                task.quality.isNotBlank()
                            ) {
                                videoQualityLabel(task.quality)
                            } else {
                                ""
                            },
                            if (task.kind == DownloadKind.DIRECT &&
                                task.segments.size > 1
                            ) {
                                stringResource(
                                    R.string.ct_dl_segment_count,
                                    task.segments.size,
                                )
                            } else {
                                ""
                            },
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (task.totalBytes > 0 || task.kind == DownloadKind.VIDEO) {
                    Text(
                        text = "${(task.progress * 100).toInt()}%",
                        color = COUITheme.colorScheme.labelPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            ProgressBar(
                progress = task.progress,
                indeterminate = task.kind == DownloadKind.DIRECT &&
                    task.totalBytes <= 0,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = buildString {
                        append(formatDownloadBytes(task.downloadedBytes))
                        if (task.totalBytes > 0) {
                            append(" / ")
                            append(formatDownloadBytes(task.totalBytes))
                        }
                    },
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when (task.status) {
                        DownloadStatus.RUNNING -> {
                            val eta = if (task.kind == DownloadKind.VIDEO) {
                                formatEtaSeconds(task.etaSeconds)
                            } else {
                                formatEta(task.totalBytes, task.downloadedBytes, speed)
                            }
                            listOf(
                                if (speed > 0) "${formatDownloadBytes(speed)}/s" else "",
                                if (eta.isNotBlank()) {
                                    stringResource(R.string.ct_dl_eta, eta)
                                } else {
                                    ""
                                },
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                        }
                        DownloadStatus.QUEUED ->
                            stringResource(R.string.ct_dl_status_queued)
                        DownloadStatus.PAUSED -> errorText(context, task.error)
                        DownloadStatus.FAILED -> errorText(context, task.error)
                        DownloadStatus.COMPLETED ->
                            stringResource(R.string.ct_dl_status_completed)
                    },
                    color = if (task.status == DownloadStatus.FAILED) {
                        COUITheme.colorScheme.error
                    } else {
                        COUITheme.colorScheme.labelSecondary
                    },
                    fontSize = 12.sp,
                )
            }

            if (task.kind == DownloadKind.VIDEO && task.phase.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = videoPhaseLabel(task.phase),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (task.status) {
                    DownloadStatus.RUNNING -> ActionButton(
                        text = stringResource(R.string.ct_dl_pause),
                        primary = true,
                        onClick = onPause,
                    )
                    DownloadStatus.QUEUED -> ActionButton(
                        text = stringResource(R.string.ct_dl_pause),
                        primary = false,
                        onClick = onPause,
                    )
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> ActionButton(
                        text = stringResource(
                            if (task.downloadedBytes > 0 ||
                                task.progressPercent > 0f
                            ) {
                                R.string.ct_dl_resume
                            } else {
                                R.string.ct_dl_retry
                            },
                        ),
                        primary = true,
                        onClick = onResume,
                    )
                    DownloadStatus.COMPLETED -> Unit
                }
                ActionButton(
                    text = stringResource(R.string.ct_dl_cancel),
                    primary = false,
                    onClick = onCancel,
                )
                // Task cần đăng nhập/chặn bot: nút đăng nhập đúng nền
                // tảng của link, xong tự thử tải lại.
                val loginPlatform = SocialPlatform.fromLabel(task.sourceLabel)
                if (loginPlatform != null &&
                    (task.status == DownloadStatus.FAILED ||
                        task.status == DownloadStatus.PAUSED) &&
                    (task.error.startsWith("login_required") ||
                        task.error.startsWith("private_video"))
                ) {
                    ActionButton(
                        text = stringResource(
                            R.string.ct_dl_account_login_title,
                            loginPlatform.label,
                        ),
                        primary = false,
                        onClick = { onSocialLogin(loginPlatform) },
                    )
                }
            }
        }
    }
}

/**
 * Màn đăng nhập nền tảng bằng WebView ngay trong app: người dùng tự
 * nhập tài khoản/mật khẩu/2FA trên trang của nền tảng, app không lưu
 * mật khẩu. Đăng nhập xong (có cookie phiên) tự lưu cookie mã hoá và
 * đóng màn hình.
 */
@Composable
private fun SocialLoginPage(
    platform: SocialPlatform,
    onClose: () -> Unit,
    onSuccess: () -> Unit,
) {
    val context = LocalContext.current
    var finished by remember(platform) { mutableStateOf(false) }
    var loading by remember(platform) { mutableStateOf(true) }
    var loadError by remember(platform) { mutableStateOf<String?>(null) }
    var webView by remember(platform) { mutableStateOf<WebView?>(null) }
    BackHandler {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else onClose()
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(COUITheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.ct_dl_account_login_title,
                        platform.label,
                    ),
                    color = COUITheme.colorScheme.labelPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.ct_dl_account_login_summary),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
            }
            ActionButton(
                text = stringResource(R.string.ct_dl_close),
                primary = false,
                onClick = onClose,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        webView = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        // Trang chứa mật khẩu/2FA: chỉ https, không mixed
                        // content, JS không tự mở cửa sổ, không truy cập file.
                        settings.mixedContentMode =
                            WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        // User-agent Chrome di động bình thường để trang
                        // đăng nhập Facebook hiển thị đúng, không bị
                        // chặn như WebView mặc định.
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8) " +
                            "AppleWebKit/537.36 (KHTML, like Gecko) " +
                            "Chrome/126.0.6478.122 Mobile Safari/537.36"
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        // Đăng nhập/2FA Facebook là first-party trên
                        // facebook.com nên tắt cookie bên thứ ba; nếu
                        // checkpoint/captcha trên máy thật bị chặn vì việc
                        // này thì phải cân nhắc bật lại (đánh đổi riêng tư).
                        cookieManager.setAcceptThirdPartyCookies(this, false)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(
                                view: WebView?,
                                newProgress: Int,
                            ) {
                                if (newProgress >= 100) loading = false
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            private fun checkLoggedIn() {
                                if (finished) return
                                val entries =
                                    SocialSession.collectFromWebView(platform)
                                if (entries.isNotBlank()) {
                                    finished = true
                                    SocialSession.save(context, platform, entries)
                                    cookieManager.flush()
                                    onSuccess()
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url
                                val host = uri?.host.orEmpty().lowercase()
                                // Chỉ điều hướng https tới facebook.com (gồm
                                // redirect/checkpoint/2FA) ở lại trong
                                // WebView; http, host lạ, scheme lạ đều chặn
                                // để trang mật khẩu không bị dẫn đi nơi khác.
                                val allowed = uri?.scheme == "https" &&
                                    (host == "facebook.com" ||
                                        host.endsWith(".facebook.com"))
                                return !allowed
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?,
                            ) {
                                loading = true
                                loadError = null
                            }

                            override fun onPageFinished(
                                view: WebView?,
                                url: String?,
                            ) {
                                loading = false
                                checkLoggedIn()
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean,
                            ) {
                                checkLoggedIn()
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loading = false
                                    loadError = error?.description?.toString()
                                        ?: "ERROR"
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                if (request?.isForMainFrame == true &&
                                    (errorResponse?.statusCode ?: 0) >= 500
                                ) {
                                    loading = false
                                    loadError =
                                        "HTTP ${errorResponse?.statusCode}"
                                }
                            }
                        }
                        loadUrl(platform.loginUrl)
                    }
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.webChromeClient = null
                    view.webViewClient = WebViewClient()
                    view.removeAllViews()
                    view.destroy()
                    if (webView === view) webView = null
                },
            )
            if (loading && loadError == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(
                            R.string.ct_dl_account_login_loading,
                        ),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
            loadError?.let { detail ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(
                            R.string.ct_dl_account_login_load_error,
                        ),
                        color = COUITheme.colorScheme.labelPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail,
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton(
                        text = stringResource(R.string.ct_dl_retry),
                        primary = true,
                        onClick = {
                            loadError = null
                            loading = true
                            val view = webView
                            if (view == null) {
                                loadError = "ERROR"
                                loading = false
                            } else if (view.url.isNullOrBlank() ||
                                view.url == "about:blank"
                            ) {
                                view.loadUrl(platform.loginUrl)
                            } else {
                                view.reload()
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackedAppCard(
    tracked: TrackedApp,
    state: GitHubUpdates.UpdateState,
    installedVersion: String,
    onUpdate: () -> Unit,
    onChooseAsset: () -> Unit,
    onLinkApp: () -> Unit,
    onRemove: () -> Unit,
    onPrereleaseChange: (Boolean) -> Unit,
    onCheckChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(COUITheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tracked.name.firstOrNull()?.uppercase() ?: "G",
                        color = COUITheme.colorScheme.onPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tracked.name.ifBlank { tracked.repo },
                        color = COUITheme.colorScheme.labelPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tracked.repoPath,
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(state)
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    tracked.error.isNotBlank() -> errorText(context, tracked.error)
                    installedVersion.isNotBlank() && tracked.latestTag.isNotBlank() ->
                        stringResource(
                            R.string.ct_dl_version_change,
                            installedVersion,
                            tracked.latestTag,
                            formatDownloadBytes(tracked.assetSizeBytes),
                        )
                    tracked.latestTag.isNotBlank() -> stringResource(
                        R.string.ct_dl_latest_version,
                        tracked.latestTag,
                        formatDownloadBytes(tracked.assetSizeBytes),
                    )
                    else -> stringResource(R.string.ct_dl_not_checked)
                },
                color = if (tracked.error.isNotBlank()) {
                    COUITheme.colorScheme.error
                } else {
                    COUITheme.colorScheme.labelSecondary
                },
                fontSize = 12.5.sp,
            )
            if (tracked.assetName.isNotBlank()) {
                Text(
                    text = tracked.assetName,
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tracked.packageName.isBlank()) {
                Text(
                    text = stringResource(R.string.ct_dl_not_linked),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tracked.assetUrl.isNotBlank() &&
                    state != GitHubUpdates.UpdateState.UP_TO_DATE
                ) {
                    ActionButton(
                        text = stringResource(
                            if (state == GitHubUpdates.UpdateState.NOT_INSTALLED) {
                                R.string.ct_dl_download_install
                            } else {
                                R.string.ct_dl_update
                            },
                        ),
                        primary = true,
                        onClick = onUpdate,
                    )
                }
                if (tracked.assets.count {
                        it.name.endsWith(".apk", ignoreCase = true)
                    } > 1
                ) {
                    ActionButton(
                        text = stringResource(R.string.ct_dl_choose_file),
                        primary = false,
                        onClick = onChooseAsset,
                    )
                }
                ActionButton(
                    text = stringResource(R.string.ct_dl_link_app),
                    primary = false,
                    onClick = onLinkApp,
                )
                ActionButton(
                    text = stringResource(R.string.ct_dl_remove),
                    primary = false,
                    onClick = onRemove,
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ct_dl_check_enabled),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f),
                )
                CouiSwitch(
                    checked = tracked.checkEnabled,
                    onCheckedChange = onCheckChange,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ct_dl_include_prerelease),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f),
                )
                CouiSwitch(
                    checked = tracked.includePrerelease,
                    onCheckedChange = onPrereleaseChange,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedTaskCard(
    task: DownloadTask,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
    onUnzip: () -> Unit,
    onShare: () -> Unit,
    onFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileBadge(task.fileName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = task.title.ifBlank { task.fileName },
                        color = COUITheme.colorScheme.labelPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOf(
                            stringResource(
                                R.string.ct_dl_completed_size,
                                formatDownloadBytes(task.totalBytes),
                            ),
                            if (task.kind == DownloadKind.VIDEO) {
                                listOf(
                                    task.sourceLabel,
                                    videoQualityLabel(task.quality),
                                ).filter { it.isNotBlank() }.joinToString(" · ")
                            } else {
                                ""
                            },
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                    )
                    if (task.apkPackage.isNotBlank()) {
                        Text(
                            text = listOf(task.apkPackage, task.apkVersionName)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val warning = when {
                task.error == "signature_mismatch" ->
                    stringResource(R.string.ct_dl_signature_mismatch)
                task.error == "apk_invalid" ->
                    stringResource(R.string.ct_dl_apk_invalid)
                task.error == "apk_package_mismatch" ->
                    stringResource(R.string.ct_dl_apk_package_mismatch)
                task.error == "sha256_mismatch" ->
                    stringResource(R.string.ct_dl_sha256_mismatch)
                task.note == "unzipped" -> stringResource(R.string.ct_dl_unzipped_note)
                task.note == "unzip_failed" -> stringResource(R.string.ct_dl_unzip_failed)
                else -> ""
            }
            if (warning.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = warning,
                    color = if (task.error.isNotBlank()) {
                        COUITheme.colorScheme.error
                    } else {
                        COUITheme.colorScheme.primary
                    },
                    fontSize = 12.5.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (task.isApk) {
                    ActionButton(
                        text = stringResource(R.string.ct_dl_install),
                        primary = true,
                        enabled = task.signatureMatches != false,
                        onClick = onInstall,
                    )
                } else {
                    ActionButton(
                        text = stringResource(R.string.ct_dl_open),
                        primary = true,
                        onClick = onOpen,
                    )
                }
                if (task.isZip) {
                    ActionButton(
                        text = stringResource(R.string.ct_dl_unzip),
                        primary = false,
                        onClick = onUnzip,
                    )
                }
                ActionButton(
                    text = stringResource(R.string.ct_dl_share),
                    primary = false,
                    onClick = onShare,
                )
                ActionButton(
                    text = stringResource(R.string.ct_dl_open_folder),
                    primary = false,
                    onClick = onFolder,
                )
                ActionButton(
                    text = stringResource(R.string.ct_dl_delete),
                    primary = false,
                    onClick = onDelete,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadSettingsPage(
    settings: DownloadSettingsData,
    onSettingsChange: (DownloadSettingsData) -> Unit,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onShowMessage: (String) -> Unit,
    socialSessionVersion: Int = 0,
    onOpenLogin: (SocialPlatform) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val videoEngineState by VideoEngineClient.state.collectAsState()
    var socialLoggedIn by remember(socialSessionVersion) {
        mutableStateOf(
            SocialPlatform.entries.associateWith {
                SocialSession.isLoggedIn(context, it)
            },
        )
    }
    val segmentOptions = listOf(1, 2, 4, 8, 16)
    val ytDlpChannels = listOf("stable", "nightly")

    var installingCompanion by remember { mutableStateOf(false) }
    val companionFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || installingCompanion) return@rememberLauncherForActivityResult
        installingCompanion = true
        scope.launch {
            val result = VideoEngineClient.installFromUri(context, uri)
            installingCompanion = false
            result.onSuccess {
                onShowMessage(
                    context.getString(R.string.ct_dl_companion_update_started),
                )
            }.onFailure {
                onShowMessage(errorText(context, it.message))
            }
        }
    }
    LaunchedEffect(Unit) {
        VideoEngineClient.refresh(context, requestStatus = true)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Quay lại từ trình cài đặt/gỡ companion: đọc lại trạng thái thật.
                VideoEngineClient.refresh(context, requestStatus = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var wasUpdatingYtDlp by remember { mutableStateOf(false) }
    LaunchedEffect(videoEngineState.updating) {
        if (wasUpdatingYtDlp && !videoEngineState.updating) {
            onShowMessage(
                if (videoEngineState.lastError.isBlank()) {
                    context.getString(R.string.ct_dl_ytdlp_updated)
                } else {
                    errorText(context, videoEngineState.lastError)
                },
            )
        }
        wasUpdatingYtDlp = videoEngineState.updating
    }
    val batteryExempt = remember {
        val power = context.getSystemService(PowerManager::class.java)
        power?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    CouiPage(
        title = stringResource(R.string.ct_dl_settings_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) {
        item(key = "download_settings_title") {
            SmallTitle(text = stringResource(R.string.ct_dl_settings_downloads))
        }
        item(key = "download_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_dl_wifi_only),
                    summary = stringResource(R.string.ct_dl_wifi_only_summary),
                    checked = settings.wifiOnly,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(wifiOnly = it))
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.ct_dl_segments),
                    summary = stringResource(R.string.ct_dl_segments_summary),
                    items = segmentOptions.map {
                        stringResource(R.string.ct_dl_segment_count, it)
                    },
                    selectedIndex = segmentOptions.indexOf(settings.segmentCount)
                        .takeIf { it >= 0 } ?: 3,
                    onSelectedIndexChange = { index ->
                        onSettingsChange(
                            settings.copy(segmentCount = segmentOptions[index]),
                        )
                    },
                )
                BasicComponent(
                    title = stringResource(R.string.ct_dl_save_folder),
                    summary = "Download/OnePlusAce3V",
                )
                ArrowPreference(
                    title = stringResource(R.string.ct_dl_battery_title),
                    summary = stringResource(
                        if (batteryExempt) {
                            R.string.ct_dl_battery_allowed
                        } else {
                            R.string.ct_dl_battery_summary
                        },
                    ),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                )
            }
        }

        item(key = "video_engine_settings_title") {
            SmallTitle(text = stringResource(R.string.ct_dl_video_engine_title))
        }
        item(key = "video_engine_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                BasicComponent(
                    title = stringResource(R.string.ct_dl_video_engine_title),
                    summary = when {
                        !videoEngineState.installed ->
                            stringResource(R.string.ct_dl_video_engine_not_installed)
                        else -> listOf(
                            stringResource(
                                R.string.ct_dl_video_engine_installed,
                                videoEngineState.versionName.ifBlank {
                                    videoEngineState.versionCode.toString()
                                },
                            ),
                            if (videoEngineState.ytDlpVersion.isNotBlank()) {
                                stringResource(
                                    R.string.ct_dl_video_engine_yt_dlp,
                                    videoEngineState.ytDlpVersion,
                                )
                            } else {
                                stringResource(
                                    R.string.ct_dl_video_engine_yt_dlp_unknown,
                                )
                            },
                        ).joinToString(" · ")
                    },
                )
                if (videoEngineState.lastError.isNotBlank()) {
                    Text(
                        text = errorText(context, videoEngineState.lastError),
                        color = COUITheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                if (videoEngineState.diagnostic.isNotBlank() ||
                    videoEngineState.lastCheckAt > 0L
                ) {
                    Text(
                        text = listOfNotNull(
                            videoEngineState.diagnostic.takeIf { it.isNotBlank() }
                                ?.let {
                                    stringResource(R.string.ct_dl_diagnostic, it)
                                },
                            videoEngineState.lastCheckAt.takeIf { it > 0L }?.let {
                                stringResource(
                                    R.string.ct_dl_diagnostic_checked_at,
                                    SimpleDateFormat(
                                        "HH:mm:ss",
                                        Locale.getDefault(),
                                    ).format(Date(it)),
                                )
                            },
                            videoEngineState.engineInitialized?.let { ready ->
                                stringResource(
                                    if (ready) {
                                        R.string.ct_dl_engine_initialized
                                    } else {
                                        R.string.ct_dl_engine_not_initialized
                                    },
                                )
                            },
                            videoEngineState.nativeLibsOk?.let { ok ->
                                stringResource(
                                    if (ok) {
                                        R.string.ct_dl_native_libs_ok
                                    } else {
                                        R.string.ct_dl_native_libs_failed
                                    },
                                )
                            },
                            videoEngineState.ytDlpVersion.takeIf { it.isNotBlank() }
                                ?.let {
                                    stringResource(
                                        R.string.ct_dl_video_engine_yt_dlp,
                                        it,
                                    )
                                },
                            videoEngineState.lastEngineError
                                .takeIf { it.isNotBlank() }
                                ?.let {
                                    stringResource(
                                        R.string.ct_dl_engine_last_error,
                                        it,
                                    )
                                },
                        ).joinToString(" · "),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                OverlayDropdownPreference(
                    title = stringResource(R.string.ct_dl_ytdlp_channel),
                    summary = stringResource(R.string.ct_dl_ytdlp_channel_summary),
                    items = listOf(
                        stringResource(R.string.ct_dl_ytdlp_stable),
                        stringResource(R.string.ct_dl_ytdlp_nightly),
                    ),
                    selectedIndex = ytDlpChannels
                        .indexOf(settings.videoYtDlpChannel)
                        .takeIf { it >= 0 } ?: 0,
                    onSelectedIndexChange = { index ->
                        onSettingsChange(
                            settings.copy(videoYtDlpChannel = ytDlpChannels[index]),
                        )
                    },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    ActionButton(
                        text = stringResource(
                            if (videoEngineState.checking) {
                                R.string.ct_dl_checking_connection
                            } else {
                                R.string.ct_dl_check_connection
                            },
                        ),
                        primary = false,
                        enabled = videoEngineState.installed &&
                            !videoEngineState.checking,
                        onClick = { VideoEngineClient.testConnection(context) },
                    )
                    ActionButton(
                        text = stringResource(
                            R.string.ct_dl_install_companion_from_file,
                        ),
                        primary = true,
                        enabled = !installingCompanion,
                        onClick = {
                            companionFilePicker.launch(
                                arrayOf(
                                    "application/vnd.android.package-archive",
                                    "*/*",
                                ),
                            )
                        },
                    )
                    ActionButton(
                        text = stringResource(
                            if (videoEngineState.updating) {
                                R.string.ct_dl_updating_downloader
                            } else {
                                R.string.ct_dl_update_downloader
                            },
                        ),
                        primary = false,
                        enabled = videoEngineState.installed &&
                            !videoEngineState.updating,
                        onClick = {
                            VideoEngineClient.updateYtDlp(
                                context,
                                settings.videoYtDlpChannel,
                            )
                        },
                    )
                    if (videoEngineState.installed) {
                        ActionButton(
                            text = stringResource(R.string.ct_dl_uninstall_companion),
                            primary = false,
                            onClick = {
                                VideoEngineClient.uninstallCompanion(context)
                                    .onFailure {
                                        onShowMessage(errorText(context, it.message))
                                    }
                            },
                        )
                    }
                }
            }
        }

        item(key = "accounts_title") {
            SmallTitle(text = stringResource(R.string.ct_dl_accounts))
        }
        item(key = "accounts") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SocialPlatform.entries.forEach { platform ->
                    val loggedIn = socialLoggedIn[platform] == true
                    BasicComponent(
                        title = platform.label,
                        summary = stringResource(
                            if (loggedIn) {
                                R.string.ct_dl_account_logged_in
                            } else {
                                R.string.ct_dl_account_logged_out
                            },
                        ),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(
                            horizontal = 16.dp,
                            vertical = 8.dp,
                        ),
                    ) {
                        ActionButton(
                            text = stringResource(R.string.ct_dl_account_login),
                            primary = !loggedIn,
                            onClick = { onOpenLogin(platform) },
                        )
                        if (loggedIn) {
                            ActionButton(
                                text = stringResource(
                                    R.string.ct_dl_account_logout,
                                ),
                                primary = false,
                                onClick = {
                                    SocialSession.clear(context, platform)
                                    socialLoggedIn = SocialPlatform.entries
                                        .associateWith {
                                            SocialSession.isLoggedIn(context, it)
                                        }
                                    onShowMessage(
                                        context.getString(
                                            R.string.ct_dl_account_logout_done,
                                            platform.label,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "after_settings_title") {
            SmallTitle(text = stringResource(R.string.ct_dl_settings_after))
        }
        item(key = "after_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_dl_auto_install),
                    summary = stringResource(R.string.ct_dl_auto_install_summary),
                    checked = settings.autoInstallApk,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(autoInstallApk = it))
                    },
                )
                SwitchPreference(
                    title = stringResource(R.string.ct_dl_auto_unzip),
                    summary = stringResource(R.string.ct_dl_auto_unzip_summary),
                    checked = settings.autoUnzip,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(autoUnzip = it))
                    },
                )
                BasicComponent(
                    title = stringResource(R.string.ct_dl_installer_title),
                    summary = if (settings.installerEnabled &&
                        settings.installerPackage.isNotBlank()
                    ) {
                        stringResource(
                            R.string.ct_dl_installer_selected,
                            settings.installerPackage,
                        )
                    } else {
                        stringResource(R.string.ct_dl_installer_system)
                    },
                )
            }
        }

        item(key = "update_settings_title") {
            SmallTitle(text = stringResource(R.string.ct_dl_settings_updates))
        }
        item(key = "update_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_dl_check_on_open),
                    summary = stringResource(R.string.ct_dl_check_on_open_summary),
                    checked = settings.checkOnOpen,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(checkOnOpen = it))
                    },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ct_dl_verify_signature),
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.ct_dl_verify_signature_summary),
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    CouiSwitch(
                        checked = true,
                        onCheckedChange = {},
                        enabled = false,
                    )
                }
            }
        }
    }
}


@Composable
private fun VideoEngineInstallDialog(
    state: net.rainview.colortweaks.download.VideoEngineState,
    busy: Boolean,
    installOpened: Boolean,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onCheckAgain: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = stringResource(R.string.ct_dl_install_video_engine_title),
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.ct_dl_install_video_engine_summary),
                    color = colors.labelSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.ct_dl_install_companion_once),
                    color = colors.labelSecondary,
                    fontSize = 12.sp,
                )
                if (installOpened) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(
                            R.string.ct_dl_waiting_companion_install,
                        ),
                        color = colors.labelSecondary,
                        fontSize = 12.sp,
                    )
                }
                if (state.lastError.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = errorText(LocalContext.current, state.lastError),
                        color = colors.error,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            if (installOpened) {
                TextButton(onClick = onCheckAgain, enabled = !busy) {
                    MaterialText(
                        text = stringResource(R.string.ct_dl_check_companion_again),
                        color = colors.primary,
                    )
                }
            } else {
                TextButton(
                    onClick = onInstall,
                    enabled = !busy,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    MaterialText(
                        text = stringResource(R.string.ct_dl_install_companion_from_file),
                        color = colors.primary,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
            ) {
                MaterialText(
                    text = stringResource(R.string.ct_dl_later),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun VideoQualityDialog(
    selected: VideoQuality,
    onSelect: (VideoQuality) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    val options = listOf(
        VideoQuality.BEST to
            (R.string.ct_dl_quality_best to R.string.ct_dl_quality_best_summary),
        VideoQuality.P1080 to
            (R.string.ct_dl_quality_1080 to R.string.ct_dl_quality_1080_summary),
        VideoQuality.P720 to
            (R.string.ct_dl_quality_720 to R.string.ct_dl_quality_720_summary),
        VideoQuality.P480 to
            (R.string.ct_dl_quality_480 to R.string.ct_dl_quality_480_summary),
        VideoQuality.AUDIO to
            (R.string.ct_dl_quality_audio to R.string.ct_dl_quality_audio_summary),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = stringResource(R.string.ct_dl_choose_quality),
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.ct_dl_choose_quality_summary),
                    color = colors.labelSecondary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                options.forEach { (quality, labels) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(quality) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(labels.first),
                                color = colors.labelPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = stringResource(labels.second),
                                color = colors.labelSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        if (quality == selected) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2ECC71)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                MaterialText(
                    text = stringResource(R.string.ct_dl_start_video_download),
                    color = colors.primary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                MaterialText(
                    text = stringResource(R.string.ct_common_cancel),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun InputDialog(
    title: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    confirmText: String,
    busy: Boolean,
    extra: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = title,
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { MaterialText(label) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.labelPrimary,
                        unfocusedTextColor = colors.labelPrimary,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.labelSecondary,
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.labelSecondary,
                        cursorColor = colors.primary,
                    ),
                )
                if (extra != null) {
                    Spacer(Modifier.height(14.dp))
                    extra()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                MaterialText(text = confirmText, color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                MaterialText(
                    text = stringResource(R.string.ct_common_cancel),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun LinkAppDialog(
    tracked: TrackedApp,
    onDismiss: () -> Unit,
    onSelect: (InstalledAppChoice) -> Unit,
    onUnlink: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<InstalledAppChoice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { GitHubUpdates.installedApps(context) }
        loading = false
    }
    val filtered = remember(apps, query) {
        val key = query.trim().lowercase(Locale.ROOT)
        if (key.isBlank()) apps else apps.filter {
            it.label.lowercase(Locale.ROOT).contains(key) ||
                it.packageName.lowercase(Locale.ROOT).contains(key)
        }
    }
    val colors = COUITheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = stringResource(R.string.ct_dl_link_app_title, tracked.name),
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { MaterialText(stringResource(R.string.ct_dl_search_app)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.labelPrimary,
                        unfocusedTextColor = colors.labelPrimary,
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.labelSecondary,
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.labelSecondary,
                        cursorColor = colors.primary,
                    ),
                )
                Spacer(Modifier.height(10.dp))
                if (loading) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(app) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        color = colors.labelPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOf(app.packageName, app.versionName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        color = colors.labelSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (app.packageName == tracked.packageName) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF2ECC71)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (tracked.packageName.isNotBlank()) {
                TextButton(onClick = onUnlink) {
                    MaterialText(
                        text = stringResource(R.string.ct_dl_unlink_app),
                        color = colors.error,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                MaterialText(
                    text = stringResource(R.string.ct_common_cancel),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun AssetDialog(
    tracked: TrackedApp,
    onDismiss: () -> Unit,
    onSelect: (ReleaseAsset) -> Unit,
) {
    val colors = COUITheme.colorScheme
    val assets = tracked.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = stringResource(R.string.ct_dl_choose_file_title),
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                items(assets, key = { it.url }) { asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(asset) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = asset.name,
                                color = colors.labelPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatDownloadBytes(asset.sizeBytes),
                                color = colors.labelSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        if (asset.name == tracked.assetName) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2ECC71)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                MaterialText(
                    text = stringResource(R.string.ct_common_cancel),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ép nền hộp thoại đục hẳn (surface có thể là lớp mờ ở một số
        // kiểu/chủ đề): trộn lên nền trang rồi đặt alpha 1.
        containerColor = colors.surface.compositeOver(colors.background)
            .copy(alpha = 1f),
        title = {
            MaterialText(
                text = title,
                color = colors.labelPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            MaterialText(text = message, color = colors.labelSecondary)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                MaterialText(text = confirmText, color = colors.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                MaterialText(
                    text = stringResource(R.string.ct_common_cancel),
                    color = colors.primary,
                )
            }
        },
    )
}

@Composable
private fun EmptyCard(title: String, summary: String) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        BasicComponent(title = title, summary = summary)
    }
}

@Composable
private fun AddCard(title: String, summary: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        ArrowPreference(
            title = title,
            summary = summary,
            startAction = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(COUITheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = COUITheme.colorScheme.primary,
                    )
                }
            },
            onClick = onClick,
        )
    }
}

@Composable
private fun ActionButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = COUITheme.colorScheme
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) colors.primary else colors.secondaryContainer)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) colors.onPrimary else colors.labelPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ProgressBar(progress: Float, indeterminate: Boolean) {
    val colors = COUITheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(CircleShape)
            .background(colors.secondaryContainer),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(if (indeterminate) 0.35f else progress.coerceIn(0f, 1f))
                .height(7.dp)
                .clip(CircleShape)
                .background(colors.primary),
        )
    }
}

@Composable
private fun FileBadge(fileName: String) {
    val extension = fileName.substringAfterLast('.', "")
        .uppercase(Locale.ROOT)
        .take(4)
        .ifBlank { "FILE" }
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(COUITheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        if (extension == "FILE") {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = COUITheme.colorScheme.onPrimary,
            )
        } else {
            Text(
                text = extension,
                color = COUITheme.colorScheme.onPrimary,
                fontSize = if (extension.length > 3) 10.sp else 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun StatusBadge(state: GitHubUpdates.UpdateState) {
    val labelRes = when (state) {
        GitHubUpdates.UpdateState.UPDATE_AVAILABLE -> R.string.ct_dl_badge_new
        GitHubUpdates.UpdateState.UP_TO_DATE -> R.string.ct_dl_badge_latest
        GitHubUpdates.UpdateState.NOT_INSTALLED -> R.string.ct_dl_badge_not_installed
        GitHubUpdates.UpdateState.DOWNLOADED -> R.string.ct_dl_badge_downloaded
        GitHubUpdates.UpdateState.UNKNOWN -> R.string.ct_dl_badge_unknown
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(COUITheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            color = COUITheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun videoQualityLabel(quality: String): String = stringResource(
    when (quality) {
        VideoQuality.P1080.value -> R.string.ct_dl_quality_1080
        VideoQuality.P720.value -> R.string.ct_dl_quality_720
        VideoQuality.P480.value -> R.string.ct_dl_quality_480
        VideoQuality.AUDIO.value -> R.string.ct_dl_quality_audio
        else -> R.string.ct_dl_quality_best
    },
)

@Composable
private fun videoPhaseLabel(phase: String): String = stringResource(
    when (phase.lowercase(Locale.ROOT)) {
        "queued", "waiting" -> R.string.ct_dl_video_phase_queued
        "preparing", "extracting", "analyzing" ->
            R.string.ct_dl_video_phase_preparing
        "merging" -> R.string.ct_dl_video_phase_merging
        "extracting_audio", "extract_audio" ->
            R.string.ct_dl_video_phase_extracting_audio
        "downloaded" -> R.string.ct_dl_video_phase_downloaded
        "saving", "publishing", "copying" -> R.string.ct_dl_video_phase_saving
        "processing", "postprocessing", "converting" ->
            R.string.ct_dl_video_phase_processing
        else -> R.string.ct_dl_video_phase_downloading
    },
)

private fun syncInstallerFromInxLocker(context: Context) {
    val prefs = XposedBridgeState.remotePrefs ?: return
    DownloadSettings.saveInstaller(
        context = context,
        packageName = prefs.getString("inx_installer_pkg", "") ?: "",
        activityName = prefs.getString("inx_installer_activity", "") ?: "",
        enabled = prefs.getBoolean("inx_enabled", false),
        forceComponent = prefs.getBoolean("inx_force_component", false),
    )
}

private fun clipboardUrl(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val text = clipboard.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        .orEmpty()
    return DownloadEngine.extractUrl(text)
}

private fun hostOf(url: String): String =
    runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")

/** Hiện thêm chi tiết lỗi thật sau dấu hai chấm nếu companion gửi kèm. */
private fun withDetail(context: Context, resId: Int, value: String): String {
    val base = context.getString(resId)
    val detail = value.substringAfter(':', "").trim()
    return if (detail.isBlank()) base else "$base\n$detail"
}

private fun errorText(context: Context, raw: String?): String {
    val value = raw.orEmpty()
    return when {
        value.isBlank() || value == "paused" ->
            context.getString(R.string.ct_dl_status_paused)
        value == "interrupted" -> context.getString(R.string.ct_dl_status_interrupted)
        value == "wifi_only" -> context.getString(R.string.ct_dl_status_wifi_only)
        value == "signature_mismatch" ->
            context.getString(R.string.ct_dl_signature_mismatch)
        value == "apk_invalid" -> context.getString(R.string.ct_dl_apk_invalid)
        value == "apk_package_mismatch" ->
            context.getString(R.string.ct_dl_apk_package_mismatch)
        value == "service_start_failed" ->
            context.getString(R.string.ct_dl_service_start_failed)
        value == "login_required" || value.startsWith("login_required:") ->
            withDetail(context, R.string.ct_dl_video_error_login_required, value)
        value == "private_video" || value.startsWith("private_video:") ->
            withDetail(context, R.string.ct_dl_video_error_private, value)
        value == "unsupported_url" || value.startsWith("unsupported_url:") ->
            withDetail(context, R.string.ct_dl_video_error_unsupported, value)
        value == "network_error" || value.startsWith("network_error:") ->
            withDetail(context, R.string.ct_dl_video_error_network, value)
        value == "drm_protected" || value.startsWith("drm_protected:") ->
            withDetail(context, R.string.ct_dl_video_error_drm, value)
        value == "stream_expired" || value.startsWith("stream_expired:") ->
            withDetail(context, R.string.ct_dl_video_error_stream_expired, value)
        value == "init_failed" || value.startsWith("init_failed:") ||
            value.startsWith("engine_init_failed") ->
            withDetail(context, R.string.ct_dl_video_error_init_failed, value)
        value == "update_failed" || value.startsWith("update_failed:") ->
            withDetail(context, R.string.ct_dl_video_error_update_failed, value)
        value == "cancelled" || value == "canceled" ->
            context.getString(R.string.ct_dl_video_error_cancelled)
        value.startsWith("engine_error:") ->
            context.getString(
                R.string.ct_dl_video_error_engine,
                value.substringAfter(':').trim().ifBlank { value },
            )
        value == "engine_error" ->
            context.getString(R.string.ct_dl_video_error_engine_generic)
        value == "video_engine_not_installed" ->
            context.getString(R.string.ct_dl_video_engine_not_installed_error)
        value == "video_engine_signature_mismatch" ->
            context.getString(R.string.ct_dl_video_engine_signature_error)
        value == "video_engine_protocol_mismatch" ->
            context.getString(R.string.ct_dl_video_engine_protocol_error)
        value == "video_engine_start_failed" ->
            context.getString(R.string.ct_dl_video_engine_start_failed)
        value == "video_engine_bind_failed" ->
            context.getString(R.string.ct_dl_video_engine_bind_failed)
        value == "video_engine_send_failed" ->
            context.getString(R.string.ct_dl_video_engine_send_failed)
        value == "video_engine_disconnected" ->
            context.getString(R.string.ct_dl_video_engine_disconnected)
        value == "video_engine_timeout" ->
            context.getString(R.string.ct_dl_video_engine_timeout)
        value == "video_engine_update_timeout" ->
            context.getString(R.string.ct_dl_video_engine_update_timeout)
        value == "video_engine_binding_died" ->
            context.getString(R.string.ct_dl_video_engine_binding_died)
        value == "video_engine_null_binding" ->
            context.getString(R.string.ct_dl_video_engine_null_binding)
        value == "video_engine_disabled" ->
            context.getString(R.string.ct_dl_video_engine_disabled_error)
        value == "video_engine_unavailable" ->
            context.getString(R.string.ct_dl_video_engine_unavailable_error)
        value == "video_engine_file_unreadable" ->
            context.getString(R.string.ct_dl_video_engine_file_unreadable)
        value == "video_engine_file_too_large" ->
            context.getString(R.string.ct_dl_video_engine_file_too_large)
        value == "video_engine_version_too_old" ->
            context.getString(R.string.ct_dl_video_engine_version_too_old)
        value == "video_engine_install_in_progress" ->
            context.getString(R.string.ct_dl_video_engine_install_in_progress)
        value == "install_permission_needed" ->
            context.getString(R.string.ct_dl_install_permission_needed)
        value == "video_engine_apk_invalid" ->
            context.getString(R.string.ct_dl_video_engine_apk_invalid)
        value == "video_engine_package_mismatch" ->
            context.getString(R.string.ct_dl_video_engine_package_mismatch)
        value.startsWith("video_engine_") &&
            value != "video_engine_update_failed" ->
            context.getString(R.string.ct_dl_video_engine_generic_error, value)
        value == "video_engine_update_failed" ||
            value.startsWith("yt_dlp_update_") ->
            context.getString(R.string.ct_dl_video_engine_update_failed, value)
        value == "video_download_failed" ->
            context.getString(R.string.ct_dl_video_download_failed, value)
        value == "sha256_mismatch" -> context.getString(R.string.ct_dl_sha256_mismatch)
        value == "github_rate_limited" ->
            context.getString(R.string.ct_dl_github_rate_limited)
        value == "github_no_stable_release" ->
            context.getString(R.string.ct_dl_github_no_stable)
        value == "github_no_release" -> context.getString(R.string.ct_dl_github_no_release)
        value == "github_no_apk_asset" -> context.getString(R.string.ct_dl_github_no_apk)
        value == "invalid_github_repo" -> context.getString(R.string.ct_dl_invalid_github)
        value.startsWith("http_") || value.startsWith("github_http_") ->
            context.getString(
                R.string.ct_dl_http_error,
                value.substringAfterLast('_'),
            )
        value == "incomplete_download" ->
            context.getString(R.string.ct_dl_incomplete)
        value == "connection_closed_early" ->
            context.getString(R.string.ct_dl_connection_closed)
        else -> context.getString(R.string.ct_dl_action_failed, value)
    }
}
