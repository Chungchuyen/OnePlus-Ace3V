package net.rainview.colortweaks.ui.screens

import android.Manifest
import android.app.StatusBarManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.graphics.drawable.Icon as AndroidIcon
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.state.ToggleableState
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.icons.rounded.Download
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.Checkbox as CouiCheckbox
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.menu.OverlayContextMenu
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.TabRowWithContour
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import io.github.suqi8.coui.kmp.basic.Text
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
import net.rainview.colortweaks.download.assetLinkKey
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

// Cài đặt là tab con thứ 4 trong cùng thanh tab (Nguyễn chốt v1.5.2),
// không còn trang riêng mở bằng nút bánh răng.
private enum class DownloadTab { DOWNLOADS, UPDATES, DONE, SETTINGS }
private enum class AddDialog { NONE, LINK, STREAM, GITHUB, VIDEO_INSTALL, VIDEO_QUALITY }

/**
 * Màn Tải xuống & Cập nhật. Nay là tab chính "Tải xuống" của app chính
 * ([embedded] = true, không nút quay lại, chừa header/thanh tab chính qua
 * [topPadding]/[bottomPadding]); lối vào cũ trong ColorTweaks đã bỏ và
 * trỏ về tab này. [active] cho biết pane tab có đang hiện không (pane ẩn
 * giữ composition nhưng không nhận Back). [refreshKey] tăng khi bấm Làm
 * mới ở header app chính.
 */
@Composable
fun DownloadsScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    sharedText: String = "",
    sharedNonce: Int = 0,
    initialTab: String = "",
    initialSettings: Boolean = false,
    initialNonce: Int = 0,
    embedded: Boolean = false,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    active: Boolean = true,
    refreshKey: Int = 0,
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

    val tasks by DownloadStore.tasks.collectAsStateWithLifecycle()
    val trackedApps by DownloadStore.trackedApps.collectAsStateWithLifecycle()
    val speeds by DownloadEngine.speeds.collectAsStateWithLifecycle()
    val videoEngineState by VideoEngineClient.state.collectAsStateWithLifecycle()
    val updateStates = remember(context, trackedApps) {
        trackedApps.associate { it.id to GitHubUpdates.updateState(context, it) }
    }

    var tab by rememberSaveable {
        mutableStateOf(
            when {
                initialSettings -> DownloadTab.SETTINGS
                initialTab.lowercase(Locale.ROOT) == "updates" -> DownloadTab.UPDATES
                initialTab.lowercase(Locale.ROOT) == "done" -> DownloadTab.DONE
                initialTab.lowercase(Locale.ROOT) == "settings" -> DownloadTab.SETTINGS
                else -> DownloadTab.DOWNLOADS
            },
        )
    }
    // Segmented tabs with a pager (v1.5.4, Skill COUI): TabRowWithContour
    // gốc COUI (segmented tabs) + HorizontalPager gốc foundation như
    // Coogle/docs COUI "Using with Pager". Ấn tab phụ hiện ngay trang
    // đích (scrollToPage, không trượt), vuốt ngang thuộc tab chính nên
    // pager tắt userScroll; tab con giữ qua chuyển tab chính vì Pane
    // của khung giữ composition + pagerState/tab đều rememberSaveable.
    val pagerState = rememberPagerState(
        initialPage = tab.ordinal,
        pageCount = { DownloadTab.entries.size },
    )
    // Vị trí cuộn riêng từng trang con, giữ khi vuốt qua lại.
    val pageListStates = listOf(
        rememberLazyListState(),
        rememberLazyListState(),
        rememberLazyListState(),
        rememberLazyListState(),
    )
    var addDialog by rememberSaveable { mutableStateOf(AddDialog.NONE) }
    var input by rememberSaveable { mutableStateOf("") }
    var includePrerelease by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(DownloadSettings.load(context)) }
    var linkTarget by remember { mutableStateOf<Pair<TrackedApp, ReleaseAsset>?>(null) }
    // Dialog Liên kết giữ luôn composed + cờ show (Skill COUI): gỡ
    // linkTarget ngay khi ấn nút/Back cắt animation đóng, dialog giật
    // chồng mờ; chỉ gỡ dữ liệu ở onDismissFinished.
    var linkShow by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<TrackedApp?>(null) }
    var deleteTaskTarget by remember { mutableStateOf<DownloadTask?>(null) }
    // Chọn nhiều file tab Đã xong (v1.7.5): id các file đang chọn; rỗng
    // là chưa vào chế độ chọn. rememberSaveable để xoay màn hình không
    // mất lựa chọn.
    var selectedDoneIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    // Mục tiêu của ConfirmDialog xoá hàng loạt (null = không hiện).
    var deleteDoneTargets by remember { mutableStateOf<List<DownloadTask>?>(null) }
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
    val currentTab by rememberUpdatedState(tab)
    // Back trong chế độ chọn nhiều file thì thoát chế độ chọn, không
    // thoát màn; chỉ nhận khi khung Tải xuống đang hiển thị.
    BackHandler(enabled = active && selectedDoneIds.isNotEmpty()) {
        selectedDoneIds = emptySet()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = event == Lifecycle.Event.ON_RESUME ||
                (isResumed && event != Lifecycle.Event.ON_PAUSE &&
                    event != Lifecycle.Event.ON_STOP && event != Lifecycle.Event.ON_DESTROY)
            if (event == Lifecycle.Event.ON_RESUME) {
                VideoEngineClient.refresh(context, requestStatus = true)
                if (currentTab == DownloadTab.SETTINGS) {
                    settings = DownloadSettings.load(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Chuyển tab con: vào Cài đặt thì đọc lại cài đặt + trạng thái Video
    // Engine như nút bánh răng cũ; pager nhảy thẳng tới trang đích,
    // không trượt (ấn tab, route tìm kiếm/ô nhanh/thông báo/chia sẻ,
    // thêm link xong...).
    fun selectTab(newTab: DownloadTab) {
        if (newTab == DownloadTab.SETTINGS && tab != DownloadTab.SETTINGS) {
            settings = DownloadSettings.load(context)
            VideoEngineClient.refresh(context, requestStatus = true)
        }
        tab = newTab
        if (pagerState.targetPage != newTab.ordinal) {
            scope.launch { pagerState.scrollToPage(newTab.ordinal) }
        }
    }
    // Pager yên ở trang mới thì đồng bộ tab + tác dụng phụ vào Cài
    // đặt như ấn tab; settledPage chỉ đổi khi trang đã yên nên không
    // vòng lặp với scrollToPage ở selectTab.
    LaunchedEffect(pagerState.settledPage) {
        val settled = DownloadTab.entries[pagerState.settledPage]
        if (settled != tab) selectTab(settled)
    }

    var handledInitialNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(initialNonce) {
        if (initialNonce <= 0 || initialNonce == handledInitialNonce) return@LaunchedEffect
        handledInitialNonce = initialNonce
        // Route cũ (tìm kiếm/ô nhanh/thông báo/chia sẻ) vẫn truyền
        // initialTab + initialSettings: settings vào thẳng tab con
        // Cài đặt, còn lại vào đúng tab con như trước.
        selectTab(
            when {
                initialSettings -> DownloadTab.SETTINGS
                initialTab.lowercase(Locale.ROOT) == "updates" -> DownloadTab.UPDATES
                initialTab.lowercase(Locale.ROOT) == "done" -> DownloadTab.DONE
                initialTab.lowercase(Locale.ROOT) == "settings" -> DownloadTab.SETTINGS
                else -> DownloadTab.DOWNLOADS
            },
        )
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

    // Trạng thái của tab con Cài đặt (picker companion, đăng nhập mạng
    // xã hội, pin): giữ ở màn chính vì nội dung cài đặt nay là item
    // trong cùng danh sách cuộn với 3 tab con kia, không còn trang riêng.
    val downloadSettingsUi = rememberDownloadSettingsUiState(
        onShowMessage = ::showMessage,
        socialSessionVersion = socialSessionVersion,
    )

    fun enqueueDownload(
        url: String,
        fileName: String = "",
        trackedId: String = "",
        trackedAssetKey: String = "",
        sourceLabel: String = "",
        expectedSha256: String = "",
    ) {
        requestNotificationPermissionIfNeeded()
        DownloadEngine.enqueue(
            context = context,
            url = url,
            fileName = fileName,
            trackedId = trackedId,
            trackedAssetKey = trackedAssetKey,
            sourceLabel = sourceLabel,
            expectedSha256 = expectedSha256,
        )
        selectTab(DownloadTab.DOWNLOADS)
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
        selectTab(DownloadTab.DOWNLOADS)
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
                try {
                    GitHubUpdates.checkAll(context)
                } finally {
                    checking = false
                }
            }
        }
    }

    // Làm mới (nút header app chính/kéo xuống): đọc lại cài đặt +
    // Video Engine, kiểm tra cập nhật GitHub nếu người dùng bật kiểm
    // tra khi mở mục. Cờ checking/refreshing tắt chắc chắn ở finally.
    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    suspend fun doRefresh() {
        settings = DownloadSettings.load(context)
        VideoEngineClient.refresh(context, requestStatus = true)
        if (settings.checkOnOpen && DownloadStore.trackedApps.value.isNotEmpty()) {
            checking = true
            try {
                GitHubUpdates.checkAll(context)
            } finally {
                checking = false
            }
        }
    }
    LaunchedEffect(refreshKey) {
        if (refreshKey <= 0) return@LaunchedEffect
        refreshState.run { doRefresh() }
    }

    // Tự mở trình cài đặt chỉ khi một APK THẬT SỰ tải xong trong lúc
    // màn này đang mở (Nguyễn báo v1.5.7: vào tab Tải xuống cứ tự bật
    // cài OnePlusAce3V-v1.5.7.apk). Nguyên nhân cũ: mốc task đã xong
    // chụp bằng remember lúc composition đầu, trước khi
    // DownloadStore.init nạp danh sách từ đĩa, nên mốc rỗng; danh
    // sách nạp xong thì APK cũ đã xong từ trước bị coi là "mới xong"
    // và tự cài. Nay theo dõi chuyển trạng thái: lần phát danh sách
    // đầu chỉ ghi mốc, chỉ task chuyển từ chưa xong sang xong (hoặc
    // completedAt sau lúc mở màn) mới tự cài, và chỉ khi tab đang
    // hiện + app đang resumed. APK xong từ trước chỉ cài khi Nguyễn
    // ấn nút Cài đặt.
    val screenOpenedAt = remember { System.currentTimeMillis() }
    var seenTaskStatus by remember {
        mutableStateOf<Map<String, DownloadStatus>?>(null)
    }
    // collectAsStateWithLifecycle ngừng cập nhật tasks khi app xuống nền:
    // APK tải xong lúc nền chỉ hiện khi quay lại. Ghi mốc resumed gần
    // nhất (effect này đặt trước effect tự cài) để APK xong trước mốc
    // đó không tự bật trình cài lúc quay lại app.
    var resumedSince by remember { mutableStateOf(screenOpenedAt) }
    LaunchedEffect(isResumed) {
        if (isResumed) resumedSince = System.currentTimeMillis()
    }
    LaunchedEffect(tasks, settings.autoInstallApk, active, isResumed) {
        val previous = seenTaskStatus
        seenTaskStatus = tasks.associate { it.id to it.status }
        if (previous == null || !settings.autoInstallApk || !active || !isResumed) {
            return@LaunchedEffect
        }
        tasks.filter { task ->
            task.status == DownloadStatus.COMPLETED &&
                task.isApk &&
                task.error.isBlank() &&
                task.signatureMatches != false &&
                previous[task.id] != DownloadStatus.COMPLETED &&
                task.completedAt >= resumedSince &&
                (previous.containsKey(task.id) || task.completedAt > screenOpenedAt)
        }.forEach { installTask(it) }
    }

    // Back ở tab con Cài đặt như 3 tab con kia: khung chính xử lý
    // (về Tổng quan), không còn trang cài đặt riêng để đóng.
    Box(modifier.fillMaxSize()) {
            CouiPage(
                // Nhúng trong khung chính: bỏ thẻ tên mục riêng
                // ("Tải xuống & Cập nhật / Tính năng trong ColorTweaks")
                // và nút +/bánh răng cạnh nó (Nguyễn chốt v1.5.2); chỉ
                // còn thanh tab con 4 mục ngay dưới thẻ tên app của
                // khung. Không nhúng (mở độc lập) giữ thanh tiêu đề +
                // nút quay lại, vẫn không nút +/bánh răng.
                title = stringResource(R.string.ct_dl_name),
                modifier = Modifier.fillMaxSize(),
                onBack = onBack,
                topBarVisible = !embedded,
                embedded = embedded,
                embeddedTopInset = topPadding,
                embeddedBottomInset = bottomPadding,
                snackbarHostState = snackbarHostState,
                // Kéo-làm-mới nằm ở từng trang con của pager (dưới),
                // không gắn ở cấp trang nữa: một PullToRefresh bao cả
                // pager sẽ giành delta dọc của trang con.
                overlays = {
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
                        selectTab(DownloadTab.DOWNLOADS)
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
                                selectTab(DownloadTab.UPDATES)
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

        linkTarget?.let { (tracked, asset) ->
            LinkAppDialog(
                tracked = tracked,
                asset = asset,
                show = linkShow,
                onDismiss = { linkShow = false },
                onDismissFinished = { if (!linkShow) linkTarget = null },
                onSelect = { app ->
                    DownloadStore.updateTracked(tracked.id) {
                        it.setLinkFor(asset, app.packageName)
                    }
                    linkShow = false
                },
                onUnlink = {
                    DownloadStore.updateTracked(tracked.id) {
                        it.setLinkFor(asset, "")
                    }
                    linkShow = false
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
                destructive = true,
                onDismiss = { removeTarget = null },
                onConfirm = {
                    DownloadStore.removeTracked(tracked.id)
                    removeTarget = null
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
                        R.string.ct_dl_cancel_download_action
                    },
                ),
                // Trái "Giữ lại" đóng hộp thoại, phải mới huỷ/xoá thật:
                // trước đây cả hai cùng ghi "Huỷ" không phân biệt được.
                dismissText = stringResource(R.string.ct_dl_keep),
                destructive = true,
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
        // Xoá hàng loạt tab Đã xong (v1.7.5): cùng ConfirmDialog phá
        // hoại như xoá một file, chỉ khác là ghi rõ số file.
        deleteDoneTargets?.let { targets ->
            ConfirmDialog(
                title = stringResource(R.string.ct_dl_delete_file_title),
                message = stringResource(
                    R.string.ct_dl_delete_files_summary,
                    targets.size,
                ),
                confirmText = stringResource(R.string.ct_dl_delete),
                dismissText = stringResource(R.string.ct_dl_keep),
                destructive = true,
                onDismiss = { deleteDoneTargets = null },
                onConfirm = {
                    targets.forEach { DownloadEngine.delete(context, it.id) }
                    selectedDoneIds = emptySet()
                    deleteDoneTargets = null
                },
            )
        }
                },
                pagerContent = { insets, pageScrollBehavior ->
                    // Segmented tabs cố định ngay dưới thẻ tên app của
                    // khung (mẫu segmented tabs + pager của COUI), pager
                    // chiếm phần còn lại; từng trang con là LazyColumn
                    // riêng cuộn toàn bộ, đáy chừa qua thanh tab nổi +
                    // nút tìm kiếm nên nút cuối luôn cuộn lên ấn được.
                    // Chỉ thẻ tên app cố định kính mờ phía trên.
                    // Nguyễn chốt 28/12/2026: chỉ thẻ tên app cố định;
                    // segmented tab phụ cuộn theo nội dung từng trang
                    // (item đầu LazyColumn mỗi trang con), chỉ ấn để
                    // chuyển tab phụ, tắt vuốt pager phụ để vuốt ngang
                    // chuyển tab chính Tổng quan/Mạng/Tải xuống.
                    // Không đệm trên ở cột bao pager: đệm ở đây cắt
                    // viewport LazyColumn ngay dưới thẻ tên app, nội
                    // dung không bao giờ cuộn qua dưới thẻ nên kính mờ
                    // không có gì để mờ, thẻ trông như nền đen đặc và
                    // nội dung cắt sắc nét dưới thẻ (Nguyễn báo v1.5.7;
                    // vòng trước bỏ backdrop lồng nhưng chưa chạm chỗ
                    // cắt viewport này). Khoảng chừa đầu trang nằm
                    // trong contentPadding của từng LazyColumn trang
                    // con, viewport tràn lên dưới thẻ tên app như mọi
                    // trang khác.
                    Column(Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = false,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { page ->
                            com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
                                isRefreshing = refreshState.isRefreshing || checking,
                                onRefresh = {
                                    scope.launch { refreshState.run { doRefresh() } }
                                },
                                modifier = Modifier.fillMaxSize(),
                                topAppBarScrollBehavior = pageScrollBehavior,
                                indicatorTopPadding = insets.calculateTopPadding(),
                            ) {
                                LazyColumn(
                                    state = pageListStates[page],
                                    modifier = Modifier.fillMaxSize()
                                        .scrollEndHaptic()
                                        .overScrollVertical(),
                                    contentPadding = PaddingValues(
                                        top = insets.calculateTopPadding(),
                                        bottom = insets.calculateBottomPadding(),
                                    ),
                                ) {
                                    item(key = "segmented_tabs") {
                                        // Đang chọn nhiều file ở tab Đã xong
                                        // (v1.7.5): thanh chọn thay chỗ hàng
                                        // segmented tab cho tới khi thoát.
                                        if (page == DownloadTab.DONE.ordinal &&
                                            selectedDoneIds.isNotEmpty()
                                        ) {
                                            val selectedTasks = tasks.filter {
                                                it.status == DownloadStatus.COMPLETED &&
                                                    it.id in selectedDoneIds
                                            }
                                            DoneSelectionBar(
                                                count = selectedTasks.size,
                                                showInstall = selectedTasks.isNotEmpty() &&
                                                    selectedTasks.all { it.isApk },
                                                onInstall = {
                                                    selectedTasks.forEach { installTask(it) }
                                                    selectedDoneIds = emptySet()
                                                },
                                                onShare = {
                                                    DownloadActions.shareFiles(
                                                        context, selectedTasks,
                                                    )
                                                    selectedDoneIds = emptySet()
                                                },
                                                onDelete = {
                                                    deleteDoneTargets = selectedTasks
                                                },
                                                onClear = { selectedDoneIds = emptySet() },
                                            )
                                        } else {
                                            DownloadSegmentedTabs(
                                                selectedIndex = page,
                                                onSelect = {
                                                    selectTab(DownloadTab.entries[it])
                                                },
                                            )
                                        }
                                        Spacer(Modifier.height(12.dp))
                                    }
                when (DownloadTab.entries[page]) {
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
                                loading = checking,
                                // Nút chính hết chiều ngang dùng bậc thường
                                // COUI (không Small) cho chiều cao cân với
                                // chiều rộng; lề ngang 16dp như thẻ COUI.
                                large = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 12.dp),
                                onClick = {
                                    checking = true
                                    scope.launch {
                                        val result = try {
                                            GitHubUpdates.checkAll(context)
                                        } finally {
                                            checking = false
                                        }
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
                                PreferenceCategory(
                                    title = stringResource(R.string.ct_dl_updates_available),
                                    marginStartType = PreferenceCategoryMarginStartType.Small,
                                )
                            }
                            itemsIndexed(withUpdates, key = { _, it -> "tracked_${it.id}" }) { index, tracked ->
                                TrackedAppCard(
                                    tracked = tracked,
                                    state = updateStates[tracked.id]
                                        ?: GitHubUpdates.UpdateState.UNKNOWN,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < withUpdates.lastIndex,
                                    onMove = { direction ->
                                        DownloadStore.moveTracked(
                                            tracked.id,
                                            direction,
                                            withUpdates.map { it.id },
                                        )
                                    },
                                    onIgnoreAsset = { asset ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.ignoreAsset(asset)
                                        }
                                        showMessage(
                                            context.getString(
                                                R.string.ct_dl_unfollowed_asset,
                                                asset.name,
                                            ),
                                        )
                                    },
                                    onDownloadAsset = { asset ->
                                        enqueueDownload(
                                            url = asset.url,
                                            fileName = asset.name,
                                            trackedId = tracked.id,
                                            trackedAssetKey = assetLinkKey(asset.name),
                                            sourceLabel = tracked.repoPath,
                                            expectedSha256 = asset.sha256,
                                        )
                                    },
                                    onLinkAsset = { asset ->
                                        linkTarget = tracked to asset; linkShow = true
                                    },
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
                                PreferenceCategory(title = stringResource(R.string.ct_dl_tracking), marginStartType = PreferenceCategoryMarginStartType.Small)
                            }
                            itemsIndexed(others, key = { _, it -> "tracked_${it.id}" }) { index, tracked ->
                                TrackedAppCard(
                                    tracked = tracked,
                                    state = updateStates[tracked.id]
                                        ?: GitHubUpdates.UpdateState.UNKNOWN,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < others.lastIndex,
                                    onMove = { direction ->
                                        DownloadStore.moveTracked(
                                            tracked.id,
                                            direction,
                                            others.map { it.id },
                                        )
                                    },
                                    onIgnoreAsset = { asset ->
                                        DownloadStore.updateTracked(tracked.id) {
                                            it.ignoreAsset(asset)
                                        }
                                        showMessage(
                                            context.getString(
                                                R.string.ct_dl_unfollowed_asset,
                                                asset.name,
                                            ),
                                        )
                                    },
                                    onDownloadAsset = { asset ->
                                        enqueueDownload(
                                            url = asset.url,
                                            fileName = asset.name,
                                            trackedId = tracked.id,
                                            trackedAssetKey = assetLinkKey(asset.name),
                                            sourceLabel = tracked.repoPath,
                                            expectedSha256 = asset.sha256,
                                        )
                                    },
                                    onLinkAsset = { asset ->
                                        linkTarget = tracked to asset; linkShow = true
                                    },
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
                                    selectionMode = selectedDoneIds.isNotEmpty(),
                                    selected = task.id in selectedDoneIds,
                                    onToggleSelect = {
                                        selectedDoneIds =
                                            if (task.id in selectedDoneIds) {
                                                selectedDoneIds - task.id
                                            } else {
                                                selectedDoneIds + task.id
                                            }
                                    },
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

                    DownloadTab.SETTINGS -> downloadSettingsItems(
                        context = context,
                        settings = settings,
                        onSettingsChange = { updated ->
                            settings = updated
                            DownloadSettings.save(context, updated)
                        },
                        uiState = downloadSettingsUi,
                        videoEngineState = videoEngineState,
                        onShowMessage = ::showMessage,
                        onOpenLogin = { platform ->
                            loginTaskId = null
                            loginPlatform = platform
                        },
                        // Bỏ nút + ở đầu trang: Thêm link còn tới được
                        // ngay đầu tab Cài đặt (ngoài thẻ Thêm link sẵn
                        // có ở Đang tải/Cập nhật và lối chia sẻ/ô nhanh).
                        onAddLink = {
                            input = clipboardUrl(context).orEmpty()
                            addDialog = AddDialog.LINK
                        },
                    )
                }
                                    item(key = "dl_page_tail") {
                                        Spacer(Modifier.height(16.dp))
                                    }
                                }
                            }
                        }
                    }
                },
            )

        loginPlatform?.let { platform ->
            SocialLoginPage(
                platform = platform,
                active = active,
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
    }
}

/**
 * Thanh chọn nhiều file tab Đã xong (v1.7.5): thay chỗ hàng segmented
 * tab khi đang chọn; số file + nút chung, X thoát chế độ chọn. Nút
 * Cài đặt chỉ hiện khi mọi file chọn đều là APK (bố trí ở chỗ gọi).
 */
@Composable
private fun DoneSelectionBar(
    count: Int,
    showInstall: Boolean,
    onInstall: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onClear) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.ct_dl_close),
                tint = COUITheme.colorScheme.labelPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = stringResource(R.string.ct_dl_selected_count, count),
            style = COUITheme.textStyles.bodyM,
            color = COUITheme.colorScheme.labelPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (showInstall) {
            ActionButton(
                text = stringResource(R.string.ct_dl_install),
                primary = true,
                onClick = onInstall,
            )
        }
        ActionButton(
            text = stringResource(R.string.ct_dl_share),
            primary = false,
            onClick = onShare,
        )
        ActionButton(
            text = stringResource(R.string.ct_dl_delete),
            primary = false,
            onClick = onDelete,
        )
    }
}

@Composable
private fun DownloadSegmentedTabs(selectedIndex: Int, onSelect: (Int) -> Unit) {
    // Segmented tabs gốc COUI (TabRowWithContour: viên nang + chỉ báo
    // trượt của COUISegmentButtonLayout, Skill COUI mục Tabs), thay
    // FloatingNavigationBar dùng làm tab con trước đây. Chỉ báo theo
    // targetPage của pager nên vuốt ngang là viên chọn trượt theo;
    // ấn tab thì pager scrollToPage (hiện ngay) ở selectTab.
    TabRowWithContour(
        tabs = listOf(
            stringResource(R.string.ct_dl_tab_downloads),
            stringResource(R.string.ct_dl_tab_updates),
            stringResource(R.string.ct_dl_tab_done),
            stringResource(R.string.ct_dl_tab_settings),
        ),
        selectedTabIndex = selectedIndex,
        onTabSelected = onSelect,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}

@Composable
private fun DownloadSummaryCard(activeCount: Int, totalSpeed: Long) {
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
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
    // Nhấn giữ thẻ task đang tải (v1.7.5): menu sao chép link/tên
    // file. Tạm dừng/Hủy không đưa vào menu vì đã là nút hiện sẵn.
    OverlayContextMenu(
        entries = listOf(
            DropdownEntry(
                items = listOf(
                    DropdownItem(
                        text = stringResource(R.string.ct_dl_copy_download_link),
                        onClick = {
                            com.quicktoolbox.kt.guard.ui.components.copyTextToClipboard(
                                context, "link", task.url,
                            )
                        },
                    ),
                    DropdownItem(
                        text = stringResource(R.string.ct_dl_copy_file_name),
                        onClick = {
                            com.quicktoolbox.kt.guard.ui.components.copyTextToClipboard(
                                context, "file", task.fileName,
                            )
                        },
                    ),
                ),
            ),
        ),
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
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
    active: Boolean = true,
    onClose: () -> Unit,
    onSuccess: () -> Unit,
) {
    val context = LocalContext.current
    var finished by remember(platform) { mutableStateOf(false) }
    var loading by remember(platform) { mutableStateOf(true) }
    // Chỉ báo tải chỉ hiện lần đầu: redirect/checkpoint sau đó bật
    // tắt overlay liên tục làm màn nháy; trang tự hiện tiến trình.
    var firstLoadDone by remember(platform) { mutableStateOf(false) }
    var loadError by remember(platform) { mutableStateOf<String?>(null) }
    var webView by remember(platform) { mutableStateOf<WebView?>(null) }
    // Toàn màn hình bằng cửa sổ Dialog riêng (Nguyễn báo v1.5.7:
    // trang đăng nhập nằm trong pane Tải xuống nên thẻ tên app/thanh
    // tab nổi/nút tìm kiếm của khung chồng lên, và WebView nằm trong
    // vùng ghi backdrop kính mờ của khung nên màn nháy chớp/trắng
    // khi vẽ lại). Cửa sổ riêng phủ toàn màn hình, ngoài bản ghi
    // backdrop, WebView vẽ ổn định; cơ chế đăng nhập/cookie giữ
    // nguyên. Back: WebView lùi trang trước, hết lịch sử mới đóng.
    Dialog(
        onDismissRequest = {
            val view = webView
            if (view != null && view.canGoBack()) view.goBack() else onClose()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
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
                        setBackgroundColor(android.graphics.Color.WHITE)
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
                                if (newProgress >= 100) {
                                    loading = false
                                    firstLoadDone = true
                                }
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
                                firstLoadDone = true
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
            if (loading && !firstLoadDone && loadError == null) {
                com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(
                    modifier = Modifier.align(Alignment.Center),
                    text = stringResource(R.string.ct_dl_account_login_loading),
                )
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
}

@OptIn(ExperimentalLayoutApi::class)
/**
 * Bọc một khối nội dung trong menu sắp xếp của repo (nhấn giữ hiện Lên đầu /
 * Lên trên / Xuống dưới / Xuống cuối). Dùng cho mọi phần của TrackedAppCard
 * TRỪ dòng file — dòng file có menu gộp riêng (xem fileMenuEntries trong
 * TrackedAppCard) nên không được bọc chung cả thẻ: bọc chung làm nhấn giữ
 * dòng file kích hoạt cả hai menu cùng lúc, đè lên nhau.
 */
@Composable
private fun MoveContextMenu(
    moveItems: List<DropdownItem>,
    content: @Composable () -> Unit,
) {
    if (moveItems.isNotEmpty()) {
        OverlayContextMenu(
            entries = listOf(DropdownEntry(items = moveItems)),
        ) {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun TrackedAppCard(
    tracked: TrackedApp,
    state: GitHubUpdates.UpdateState,
    onDownloadAsset: (ReleaseAsset) -> Unit,
    onLinkAsset: (ReleaseAsset) -> Unit,
    onRemove: () -> Unit,
    onPrereleaseChange: (Boolean) -> Unit,
    onCheckChange: (Boolean) -> Unit,
    onMove: ((DownloadStore.MoveDirection) -> Unit)? = null,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onIgnoreAsset: ((ReleaseAsset) -> Unit)? = null,
) {
    val context = LocalContext.current
    var hiddenShow by remember { mutableStateOf(false) }
    // Ẩn hết file thì đóng dialog "File đã ẩn" (không còn gì để hiện lại).
    LaunchedEffect(tracked.ignoredAssets.isEmpty()) {
        if (tracked.ignoredAssets.isEmpty()) hiddenShow = false
    }
    // Menu sắp xếp thứ tự (v1.7.7): chỉ hiện khi còn di chuyển được trong nhóm.
    val moveItems = buildList {
        if (canMoveUp) {
            add(
                DropdownItem(
                    text = stringResource(R.string.ct_dl_move_to_top),
                    onClick = { onMove?.invoke(DownloadStore.MoveDirection.TOP) },
                ),
            )
            add(
                DropdownItem(
                    text = stringResource(R.string.ct_dl_move_up),
                    onClick = { onMove?.invoke(DownloadStore.MoveDirection.UP) },
                ),
            )
        }
        if (canMoveDown) {
            add(
                DropdownItem(
                    text = stringResource(R.string.ct_dl_move_down),
                    onClick = { onMove?.invoke(DownloadStore.MoveDirection.DOWN) },
                ),
            )
            add(
                DropdownItem(
                    text = stringResource(R.string.ct_dl_move_to_bottom),
                    onClick = { onMove?.invoke(DownloadStore.MoveDirection.BOTTOM) },
                ),
            )
        }
    }
    val unfollowAssetText = stringResource(R.string.ct_dl_unfollow_asset)
    val copyFileNameText = stringResource(R.string.ct_dl_copy_file_name)
    // Menu gộp cho một dòng file (v1.8.4): mục sắp xếp của repo + bỏ theo
    // dõi file này + sao chép tên file, trong MỘT menu duy nhất — hai nhóm
    // cách nhau bằng divider của COUI (một DropdownEntry mỗi nhóm). Mục bỏ
    // theo dõi là destructive nên alert = true: COUI tô tiêu đề bằng màu
    // error thay vì màu label thường (DropdownItem.alert, coui 2.3.0).
    fun fileMenuEntries(asset: ReleaseAsset): List<DropdownEntry> = buildList {
        if (moveItems.isNotEmpty()) add(DropdownEntry(items = moveItems))
        add(
            DropdownEntry(
                items = listOf(
                    DropdownItem(
                        text = unfollowAssetText,
                        alert = true,
                        onClick = { onIgnoreAsset?.invoke(asset) },
                    ),
                    DropdownItem(
                        text = copyFileNameText,
                        onClick = {
                            com.quicktoolbox.kt.guard.ui.components.copyTextToClipboard(
                                context, "file", asset.name,
                            )
                        },
                    ),
                ),
            ),
        )
    }
    val cardContent: @Composable () -> Unit = {
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
    ) {
        Column(Modifier.padding(15.dp)) {
            // Đầu thẻ (không phải dòng file): nhấn giữ chỉ hiện menu sắp xếp.
            MoveContextMenu(moveItems) {
            Column {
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
            if (tracked.error.isNotBlank()) {
                Text(
                    text = errorText(context, tracked.error),
                    color = COUITheme.colorScheme.error,
                    fontSize = 12.5.sp,
                )
            } else if (tracked.latestTag.isBlank()) {
                Text(
                    text = stringResource(R.string.ct_dl_not_checked),
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.5.sp,
                )
            }
            }
            } // hết MoveContextMenu (đầu thẻ)
            // Mỗi file trong Release một dòng riêng (Nguyễn chốt 2026-12-27):
            // trạng thái, nút tải và liên kết ứng dụng riêng theo từng file,
            // không còn nút Chọn file dùng chung cho cả repo.
            GitHubUpdates.displayAssets(tracked).forEach { asset ->
                val isApk = asset.name.endsWith(".apk", ignoreCase = true)
                val assetState = GitHubUpdates.assetState(context, tracked, asset)
                val linkedPkg = tracked.linkFor(asset)?.packageName.orEmpty()
                val installedVersion = if (isApk) {
                    GitHubUpdates.installedVersionFor(context, linkedPkg)
                } else {
                    ""
                }
                // Ấn giữ một dòng file: MỘT menu duy nhất gồm mục sắp xếp
                // của repo + bỏ theo dõi file này (đỏ) + sao chép tên file
                // (v1.8.4 — trước đây menu này lồng trong menu sắp xếp của
                // cả thẻ nên nhấn giữ mở cả hai menu đè lên nhau).
                OverlayContextMenu(
                    entries = fileMenuEntries(asset),
                ) {
                Column {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = asset.name,
                    color = COUITheme.colorScheme.labelPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        installedVersion.isNotBlank() && tracked.latestTag.isNotBlank() ->
                            stringResource(
                                R.string.ct_dl_version_change,
                                installedVersion,
                                tracked.latestTag,
                                formatDownloadBytes(asset.sizeBytes),
                            )
                        tracked.latestTag.isNotBlank() -> stringResource(
                            R.string.ct_dl_latest_version,
                            tracked.latestTag,
                            formatDownloadBytes(asset.sizeBytes),
                        )
                        else -> formatDownloadBytes(asset.sizeBytes)
                    },
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.sp,
                )
                if (isApk && linkedPkg.isBlank()) {
                    Text(
                        text = stringResource(R.string.ct_dl_not_linked),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (asset.url.isNotBlank() &&
                        (!isApk || assetState != GitHubUpdates.UpdateState.UP_TO_DATE)
                    ) {
                        ActionButton(
                            text = stringResource(
                                if (isApk &&
                                    assetState == GitHubUpdates.UpdateState.NOT_INSTALLED
                                ) {
                                    R.string.ct_dl_download_install
                                } else {
                                    R.string.ct_dl_update
                                },
                            ),
                            primary = true,
                            onClick = { onDownloadAsset(asset) },
                        )
                    }
                    if (isApk) {
                        ActionButton(
                            text = stringResource(R.string.ct_dl_link_app),
                            primary = false,
                            onClick = { onLinkAsset(asset) },
                        )
                    }
                }
                }
                }
            }

            // Cuối thẻ (không phải dòng file): nhấn giữ chỉ hiện menu sắp xếp.
            MoveContextMenu(moveItems) {
            Column {
            // File đã bỏ theo dõi riêng (v1.7.7): dòng xem lại + hiện lại.
            if (tracked.ignoredAssets.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.ct_dl_hidden_assets,
                            tracked.ignoredAssets.size,
                        ),
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    ActionButton(
                        text = stringResource(R.string.ct_dl_show_hidden),
                        primary = false,
                        onClick = { hiddenShow = true },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionButton(
                    text = stringResource(R.string.ct_dl_remove),
                    primary = false,
                    onClick = onRemove,
                )
            }

            Spacer(Modifier.height(8.dp))
            // Hàng công tắc nhịp COUI: đệm dọc để hai hàng không dính sát.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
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
            } // hết MoveContextMenu (cuối thẻ)
        }
    }
    }
    cardContent()
    if (hiddenShow) {
        com.quicktoolbox.kt.guard.ui.components.AppDialog(
            title = stringResource(
                R.string.ct_dl_hidden_assets_title,
                tracked.name,
            ),
            onDismiss = { hiddenShow = false },
            negativeText = stringResource(R.string.ct_common_cancel),
            onNegative = { hiddenShow = false },
            customContent = {
                Column {
                    tracked.ignoredAssets.forEach { ignored ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 6.dp),
                        ) {
                            Text(
                                text = ignored.displayName.ifBlank { ignored.assetKey },
                                color = COUITheme.colorScheme.labelPrimary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ActionButton(
                                text = stringResource(R.string.ct_dl_restore_asset),
                                primary = false,
                                onClick = {
                                    DownloadStore.updateTracked(tracked.id) {
                                        it.unignoreAsset(ignored.assetKey)
                                    }
                                },
                            )
                        }
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedTaskCard(
    task: DownloadTask,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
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
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        // Nhấn giữ vào chế độ chọn nhiều file (v1.7.5); trong chế độ
        // chọn, bấm thẻ cũng bật/tắt chọn. Ngoài chế độ chọn, thẻ
        // không có thao tác bấm (như trước).
        onClick = if (selectionMode) onToggleSelect else null,
        onLongPress = onToggleSelect,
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
                            // Giờ tải xong (v1.7.6): completedAt đã lưu sẵn
                            // lúc tải xong; file cũ không có giờ thì bỏ qua.
                            if (task.completedAt > 0) {
                                java.text.SimpleDateFormat(
                                    "HH:mm dd/MM",
                                    java.util.Locale.getDefault()
                                ).format(java.util.Date(task.completedAt))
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
                // Ô tick chỉ hiện trong chế độ chọn (cả thẻ đã chọn lẫn
                // chưa chọn); bấm ô tick tự nuốt chạm, không lan sang thẻ.
                if (selectionMode) {
                    Spacer(Modifier.width(12.dp))
                    CouiCheckbox(
                        state = if (selected) ToggleableState.On
                        else ToggleableState.Off,
                        onClick = onToggleSelect,
                    )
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

/**
 * Trạng thái tab con Cài đặt tải xuống. Nội dung cài đặt là item trong
 * cùng danh sách cuộn của màn Tải xuống (tab con thứ 4), nên phần có
 * trạng thái/launcher/effect phải giữ ở composable màn chính qua holder
 * này; [downloadSettingsItems] chỉ dựng item từ trạng thái đã có.
 */
private class DownloadSettingsUiState(
    socialLoggedIn: Map<SocialPlatform, Boolean>,
    batteryExempt: Boolean,
) {
    var socialLoggedIn by mutableStateOf(socialLoggedIn)
    var installingCompanion by mutableStateOf(false)
    var batteryExempt by mutableStateOf(batteryExempt)
    var launchCompanionPicker: () -> Unit = {}
}

@Composable
private fun rememberDownloadSettingsUiState(
    onShowMessage: (String) -> Unit,
    socialSessionVersion: Int,
): DownloadSettingsUiState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val videoEngineState by VideoEngineClient.state.collectAsStateWithLifecycle()
    val state = remember {
        DownloadSettingsUiState(
            socialLoggedIn = SocialPlatform.entries.associateWith {
                SocialSession.isLoggedIn(context, it)
            },
            batteryExempt = context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true,
        )
    }
    val companionFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || state.installingCompanion) {
            return@rememberLauncherForActivityResult
        }
        state.installingCompanion = true
        scope.launch {
            val result = try {
                VideoEngineClient.installFromUri(context, uri)
            } finally {
                state.installingCompanion = false
            }
            result.onSuccess {
                onShowMessage(
                    context.getString(R.string.ct_dl_companion_update_started),
                )
            }.onFailure {
                onShowMessage(errorText(context, it.message))
            }
        }
    }
    SideEffect {
        state.launchCompanionPicker = {
            companionFilePicker.launch(
                arrayOf(
                    "application/vnd.android.package-archive",
                    "*/*",
                ),
            )
        }
    }
    LaunchedEffect(socialSessionVersion) {
        state.socialLoggedIn = SocialPlatform.entries.associateWith {
            SocialSession.isLoggedIn(context, it)
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Quay lại từ cài đặt pin hệ thống: đọc lại trạng thái
                // thật (Video Engine/cài đặt đã có observer ở màn chính).
                state.batteryExempt =
                    context.getSystemService(PowerManager::class.java)
                        ?.isIgnoringBatteryOptimizations(context.packageName) == true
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
    return state
}

/** Item của tab con Cài đặt trong danh sách cuộn chung của Tải xuống. */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.downloadSettingsItems(
    context: Context,
    settings: DownloadSettingsData,
    onSettingsChange: (DownloadSettingsData) -> Unit,
    uiState: DownloadSettingsUiState,
    videoEngineState: net.rainview.colortweaks.download.VideoEngineState,
    onShowMessage: (String) -> Unit,
    onOpenLogin: (SocialPlatform) -> Unit,
    onAddLink: () -> Unit,
) {
    val segmentOptions = listOf(1, 2, 4, 8, 16)
    val ytDlpChannels = listOf("stable", "nightly")
        item(key = "settings_add_link") {
            AddCard(
                title = stringResource(R.string.ct_dl_add_link),
                summary = stringResource(R.string.ct_dl_add_link_summary),
                onClick = onAddLink,
            )
        }
        item(key = "download_settings_title") {
            PreferenceCategory(title = stringResource(R.string.ct_dl_settings_downloads), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "download_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_dl_wifi_only),
                            summary = stringResource(R.string.ct_dl_wifi_only_summary),
                            checked = settings.wifiOnly,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(wifiOnly = it))
                            },
                        )
                    }
                    item {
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
                    }
                    item {
                        BasicComponent(
                            title = stringResource(R.string.ct_dl_save_folder),
                            summary = "Download/OnePlusAce3V",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = stringResource(R.string.ct_dl_tile_title),
                            summary = stringResource(R.string.ct_dl_tile_summary),
                            onClick = { requestDownloadTile(context, onShowMessage) },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = stringResource(R.string.ct_dl_battery_title),
                            summary = stringResource(
                                if (uiState.batteryExempt) {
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
            }
        }

        item(key = "video_engine_settings_title") {
            PreferenceCategory(title = stringResource(R.string.ct_dl_video_engine_title), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "video_engine_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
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
                        loading = videoEngineState.checking,
                        onClick = { VideoEngineClient.testConnection(context) },
                    )
                    ActionButton(
                        text = stringResource(
                            R.string.ct_dl_install_companion_from_file,
                        ),
                        primary = true,
                        enabled = !uiState.installingCompanion,
                        loading = uiState.installingCompanion,
                        onClick = { uiState.launchCompanionPicker() },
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
                        loading = videoEngineState.updating,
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
            PreferenceCategory(title = stringResource(R.string.ct_dl_accounts), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "accounts") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                SocialPlatform.entries.forEach { platform ->
                    val loggedIn = uiState.socialLoggedIn[platform] == true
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
                                    uiState.socialLoggedIn = SocialPlatform.entries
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
            PreferenceCategory(title = stringResource(R.string.ct_dl_settings_after), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "after_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_dl_auto_install),
                            summary = stringResource(R.string.ct_dl_auto_install_summary),
                            checked = settings.autoInstallApk,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(autoInstallApk = it))
                            },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_dl_auto_unzip),
                            summary = stringResource(R.string.ct_dl_auto_unzip_summary),
                            checked = settings.autoUnzip,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(autoUnzip = it))
                            },
                        )
                    }
                    item {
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
            }
        }

        item(key = "update_settings_title") {
            PreferenceCategory(title = stringResource(R.string.ct_dl_settings_updates), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "update_settings") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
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
    // AppDialog dùng chung: OverlayDialog COUI + DialogButtonBar, blur
    // vật liệu qua LocalPanelMaterialBlur của trang/host.
    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = stringResource(R.string.ct_dl_install_video_engine_title),
        summary = stringResource(R.string.ct_dl_install_video_engine_summary),
        onDismiss = onDismiss,
        negativeText = stringResource(R.string.ct_dl_later),
        onNegative = onDismiss,
        negativeEnabled = !busy,
        positiveText = stringResource(
            if (installOpened) {
                R.string.ct_dl_check_companion_again
            } else {
                R.string.ct_dl_install_companion_from_file
            }
        ),
        onPositive = if (installOpened) onCheckAgain else onInstall,
        positiveEnabled = !busy,
        customContent = {
            Column {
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
    )
}

@Composable
private fun VideoQualityDialog(
    selected: VideoQuality,
    onSelect: (VideoQuality) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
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
    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = stringResource(R.string.ct_dl_choose_quality),
        summary = stringResource(R.string.ct_dl_choose_quality_summary),
        onDismiss = onDismiss,
        negativeText = stringResource(R.string.ct_common_cancel),
        onNegative = onDismiss,
        positiveText = stringResource(R.string.ct_dl_start_video_download),
        onPositive = onConfirm,
        customContent = {
            Column {
                options.forEach { (quality, labels) ->
                    io.github.suqi8.coui.kmp.preference.MarkPreference(
                        title = stringResource(labels.first),
                        summary = stringResource(labels.second),
                        checked = quality == selected,
                        onClick = { onSelect(quality) },
                        // AppDialog đã đệm ngang ruột 24dp theo Skill COUI;
                        // hàng bỏ đệm ngang riêng để chữ đúng lề 24dp như
                        // tiêu đề/tóm tắt, không đệm đôi thành 40dp.
                        insideMargin = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 0.dp,
                            vertical = 10.dp,
                        ),
                    )
                }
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
    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = title,
        onDismiss = onDismiss,
        // Đang bận thì ấn ngoài/Back không đóng (trước đây chặn bằng
        // onDismiss có điều kiện ở nơi gọi; helper nay chạy hết
        // animation đóng rồi mới gọi onDismiss nên phải khai rõ).
        allowDismiss = !busy,
        negativeText = stringResource(R.string.ct_common_cancel),
        onNegative = onDismiss,
        negativeEnabled = !busy,
        positiveText = confirmText,
        onPositive = onConfirm,
        positiveEnabled = !busy,
        customContent = {
            Column {
                com.quicktoolbox.kt.guard.ui.components.AppTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = label,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                if (extra != null) {
                    Spacer(Modifier.height(14.dp))
                    extra()
                }
            }
        },
    )
}

@Composable
private fun LinkAppDialog(
    tracked: TrackedApp,
    asset: ReleaseAsset,
    show: Boolean,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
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
    // Mở lại dialog (giữ composed) thì xoá từ khoá lọc cũ.
    LaunchedEffect(show) { if (show) query = "" }
    val currentPackage = tracked.linkFor(asset)?.packageName.orEmpty()
    // Danh sách chọn app dùng chung: app đang liên kết lên đầu, phần còn
    // lại xếp theo tên, AlphabetIndexBar nhảy theo chữ cái đầu; tìm kiếm
    // AppSearchField theo Skill COUI (Huỷ khi ấn thanh tìm kiếm).
    val entries = remember(apps, query, currentPackage) {
        val key = com.quicktoolbox.kt.guard.ui.components.foldAppName(query.trim())
        val matched = if (key.isBlank()) apps else apps.filter {
            com.quicktoolbox.kt.guard.ui.components.foldAppName(it.label).contains(key) ||
                it.packageName.lowercase(Locale.ROOT).contains(key)
        }
        com.quicktoolbox.kt.guard.ui.components.sortAppListEntries(
            matched.map { app ->
                com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                    key = app.packageName,
                    pkg = app.packageName,
                    label = app.label,
                    subtitle = listOf(app.packageName, app.versionName)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    selected = app.packageName == currentPackage,
                )
            }
        )
    }
    val colors = COUITheme.colorScheme

    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = stringResource(R.string.ct_dl_link_app_title, asset.name),
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
        negativeText = stringResource(R.string.ct_common_cancel),
        onNegative = onDismiss,
        neutralText = if (currentPackage.isNotBlank()) {
            stringResource(R.string.ct_dl_unlink_app)
        } else {
            null
        },
        onNeutral = onUnlink,
        customContent = {
            Column {
                com.quicktoolbox.kt.guard.ui.components.AppSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.ct_dl_search_app),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                if (loading) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress()
                    }
                } else {
                    com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                        entries = entries,
                        onToggle = { entry, _ ->
                            apps.firstOrNull { it.packageName == entry.key }
                                ?.let(onSelect)
                        },
                        // 380dp: tiêu đề + tìm kiếm + danh sách + hàng
                        // nút vừa trong panel dialog 600dp, panel không
                        // tự cuộn lồng với danh sách gây giật cuộn.
                        maxHeight = 380.dp,
                        trailingMode =
                            com.quicktoolbox.kt.guard.ui.components.AppListTrailingMode.MARK,
                        emptyText = "Không tìm thấy ứng dụng",
                    )
                }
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
    dismissText: String? = null,
    destructive: Boolean = false,
) {
    // Hành động nguy hiểm (xoá/huỷ tải/bỏ theo dõi) ở neutral màu error,
    // nút giữ lại/huỷ ở negative; nhãn giữ nguyên như trước.
    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = title,
        summary = message,
        onDismiss = onDismiss,
        negativeText = dismissText ?: stringResource(R.string.ct_common_cancel),
        onNegative = onDismiss,
        positiveText = if (destructive) null else confirmText,
        onPositive = onConfirm,
        neutralText = if (destructive) confirmText else null,
        onNeutral = onConfirm,
    )
}

@Composable
private fun EmptyCard(title: String, summary: String) {
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
    ) {
        CardListGroup {
            item {
                BasicComponent(title = title, summary = summary)
            }
        }
    }
}

@Composable
private fun AddCard(title: String, summary: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
    ) {
        CardListGroup {
            item {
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
    }
}

@Composable
private fun ActionButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    large: Boolean = false,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    // Nút theo Skill COUI: AppButton gốc COUI, bậc Small cho nút trong thẻ,
    // bậc thường cho nút chính hết chiều ngang (chiều cao cân chiều rộng).
    // Đang chạy (kiểm tra cập nhật): CompProgressIndicator COUI ở đầu
    // nút, hết chạy thì thôi.
    // Không fillMaxWidth: nút nhỏ trong FlowRow phải giữ bề rộng theo
    // chữ như trước; chỉ nút large mới hết chiều ngang.
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        com.quicktoolbox.kt.guard.ui.components.AppButton(
            label = text,
            onClick = onClick,
            modifier = if (large) Modifier.fillMaxWidth() else Modifier,
            kind = if (primary) com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY
            else com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
            small = !large,
            enabled = enabled,
        )
        if (loading) {
            com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(
                small = true,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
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

/**
 * Mời thêm ô Cài đặt nhanh "Tải xuống" (ấn ô là tải link vừa copy).
 * requestAddTileService có từ Android 13; máy cũ hơn hướng dẫn thêm tay
 * trong phần chỉnh sửa ô Cài đặt nhanh.
 */
private fun requestDownloadTile(context: Context, onShowMessage: (String) -> Unit) {
    if (Build.VERSION.SDK_INT < 33) {
        onShowMessage(context.getString(R.string.ct_dl_tile_manual))
        return
    }
    val manager = context.getSystemService(StatusBarManager::class.java)
    if (manager == null) {
        onShowMessage(context.getString(R.string.ct_dl_tile_manual))
        return
    }
    manager.requestAddTileService(
        ComponentName(context, com.quicktoolbox.kt.DownloadTile::class.java),
        context.getString(R.string.ct_dl_tile_label),
        AndroidIcon.createWithResource(context, R.drawable.ic_tile_download),
        { command -> command.run() },
    ) { result ->
        onShowMessage(
            context.getString(
                when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        R.string.ct_dl_tile_added
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        R.string.ct_dl_tile_already
                    else -> R.string.ct_dl_tile_manual
                }
            )
        )
    }
}
