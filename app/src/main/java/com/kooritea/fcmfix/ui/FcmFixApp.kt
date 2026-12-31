package com.kooritea.fcmfix.ui

import com.quicktoolbox.kt.guard.ui.components.CouiConfirmDialog
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingScrim
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.Scaffold as CouiScaffold
import io.github.suqi8.coui.kmp.basic.SnackbarHost as CouiSnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState as CouiSnackbarHostState
import io.github.suqi8.coui.kmp.basic.TopAppBar as CouiTopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.glowScrollOffsetPx
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.overlay.OverlayLoadingDialog
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.icon.extended.Refresh

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxSize
import io.github.suqi8.coui.kmp.theme.LocalContentColor
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import com.kooritea.fcmfix.ui.model.ReportLanguage
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quicktoolbox.kt.R
import com.kooritea.fcmfix.ui.data.InstalledApp
import com.kooritea.fcmfix.ui.data.ModuleConfig
import com.kooritea.fcmfix.ui.data.ModuleConnection
import com.kooritea.fcmfix.ui.model.RowAction
import com.kooritea.fcmfix.ui.model.StatusReport
import kotlinx.coroutines.launch
import java.io.File

enum class Tab { STATUS, APPS, TIMELINE }

/** Everything the screens show: from MainViewModel, or built by hand in screenshot tests. */
data class AppUiState(
    val connection: ModuleConnection.State,
    val config: ModuleConfig?,
    val apps: List<InstalledApp>?,
    val report: StatusReport?,
    val refreshing: Boolean = false,
    val scanning: Boolean = false,
    val versionName: String = "",
    /** Cấu hình đang hiển thị đọc từ file local, service chưa bind: khóa mọi công tắc. */
    val configReadOnly: Boolean = false,
) {
    /** Nothing to show until LSPosed answered (or never will) and the first query returned. */
    val loading: Boolean get() = report == null || connection == ModuleConnection.State.Connecting
}

/** What the screens can change; MainViewModel implements it. */
interface AppActions {
    fun refreshStatus()
    fun scanApps()
    fun setAllowed(target: InstalledApp, allowed: Boolean)
    fun setAutoAllow(enabled: Boolean)
    fun setMasterEnabled(enabled: Boolean)
    fun setKeepNotifications(enabled: Boolean)
    fun setIceBox(enabled: Boolean)
    fun setAdaptiveWifiHeartbeat(enabled: Boolean)
    fun allowAllFcm()
    fun requestScope(scopes: List<String>)
    fun copyText(): String?
    fun startExport()
    fun export(packageName: String?)
    fun message(text: String)

    object None : AppActions {
        override fun refreshStatus() = Unit
        override fun scanApps() = Unit
        override fun setAllowed(target: InstalledApp, allowed: Boolean) = Unit
        override fun setAutoAllow(enabled: Boolean) = Unit
        override fun setMasterEnabled(enabled: Boolean) = Unit
        override fun setKeepNotifications(enabled: Boolean) = Unit
        override fun setIceBox(enabled: Boolean) = Unit
        override fun setAdaptiveWifiHeartbeat(enabled: Boolean) = Unit
        override fun allowAllFcm() = Unit
        override fun requestScope(scopes: List<String>) = Unit
        override fun copyText(): String? = null
        override fun startExport() = Unit
        override fun export(packageName: String?) = Unit
        override fun message(text: String) = Unit
    }
}


@Composable
fun FcmFixApp(viewModel: MainViewModel) {
    val locale = LocalConfiguration.current.locales[0]
    val language = remember(locale) { ReportLanguage(locale) }
    LaunchedEffect(locale) { viewModel.onLanguageChanged(locale.toLanguageTag()) }
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val configReadOnly by viewModel.configReadOnly.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val configError by viewModel.configError.collectAsStateWithLifecycle()
    val export by viewModel.export.collectAsStateWithLifecycle()
    val appListUnreadable by viewModel.appListUnreadable.collectAsStateWithLifecycle()
    val couiSnackbar = remember { CouiSnackbarHostState() }
    val backdrop = rememberCouiBackdrop()

    // Re-check on return: pushes may have arrived, or notifications were turned on in settings.
    // Đọc lại cả cấu hình: nhập từ file sao lưu có thể vừa đổi remote prefs
    // trong lúc màn này ở nền (xem MainViewModel.reloadConfig).
    LifecycleResumeEffect(viewModel) {
        viewModel.reloadConfig()
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { couiSnackbar.showSnackbar(it) }
    }

    val state = AppUiState(connection, config, apps, report, refreshing, scanning, viewModel.versionName, configReadOnly)
    // Khung COUI (Scaffold + blur vật liệu) bao cả màn lẫn dialog xuất báo cáo.
    CouiOverlayHost(backdrop = backdrop) {
        CompositionLocalProvider(
            LocalIconSource provides viewModel.icons,
            LocalRelativeTime provides { language.relativeTime(it) },
        ) {
            FcmFixScreen(state, viewModel, snackbar = couiSnackbar, backdrop = backdrop)
        }

        configError?.let { error ->
            CouiConfirmDialog(
                title = stringResource(R.string.config_error),
                summary = error,
                onDismiss = viewModel::dismissConfigError,
                positiveText = stringResource(R.string.ok),
                onPositive = viewModel::dismissConfigError,
            )
        }
        if (appListUnreadable) {
            CouiConfirmDialog(
                title = stringResource(R.string.apps_unreadable),
                summary = stringResource(R.string.apps_permission_hint),
                onDismiss = viewModel::dismissAppListUnreadable,
                positiveText = stringResource(R.string.ok),
                onPositive = viewModel::dismissAppListUnreadable,
            )
        }
        ExportDialogs(export, viewModel)
    }
}

@Composable
private fun ExportDialogs(export: ExportState, viewModel: MainViewModel) {
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        viewModel.saveReport(it)
    }
    when (export) {
        ExportState.Idle -> Unit
        is ExportState.ChooseApp -> CouiConfirmDialog(
            title = stringResource(R.string.export_choose_app),
            onDismiss = viewModel::dismissExport,
            negativeText = stringResource(R.string.cancel),
            onNegative = viewModel::dismissExport,
        ) {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    .padding(horizontal = 8.dp),
            ) {
                item {
                    BasicComponent(
                        title = stringResource(R.string.export_no_app),
                        onClick = { viewModel.export(null) },
                    )
                }
                items(export.apps) { (packageName, label) ->
                    BasicComponent(title = label, onClick = { viewModel.export(packageName) })
                }
            }
        }
        ExportState.Running -> OverlayLoadingDialog(
            show = true,
            text = stringResource(R.string.export_running),
        )
        is ExportState.Failed -> CouiConfirmDialog(
            title = stringResource(R.string.export_failed),
            summary = export.message + "\n\n" + stringResource(R.string.export_root_hint),
            onDismiss = viewModel::dismissExport,
            positiveText = stringResource(R.string.ok),
            onPositive = viewModel::dismissExport,
        )
        is ExportState.Done -> CouiConfirmDialog(
            title = stringResource(R.string.export_done),
            summary = stringResource(R.string.export_size, maxOf(1, export.file.length() / 1024)),
            onDismiss = viewModel::dismissExport,
            negativeText = stringResource(R.string.close),
            onNegative = viewModel::dismissExport,
            positiveText = stringResource(R.string.share),
            onPositive = {
                viewModel.dismissExport()
                shareReport(context, export.file)
            },
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = stringResource(R.string.save_file),
                    onClick = {
                        viewModel.dismissExport()
                        save.launch(export.file.name)
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
                    small = true,
                )
            }
        }
    }
}

private fun shareReport(context: Context, report: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".reports", report)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_report)))
}

/** The three tabs and the settings page; the start arguments let screenshot tests open any of them. */
@Composable
fun FcmFixScreen(
    state: AppUiState,
    actions: AppActions,
    startTab: Tab = Tab.STATUS,
    startInSettings: Boolean = false,
    snackbar: CouiSnackbarHostState = remember { CouiSnackbarHostState() },
    backdrop: LayerBackdrop? = null,
) {
    // Chuyển tab theo Skill COUI như Coogle/app chính: HorizontalPager gốc
    // foundation (ấn thanh tab animateScrollToPage, vuốt theo ngón tay);
    // beyondViewportPageCount = 2 giữ trạng thái/cuộn cả 3 tab.
    val pagerState = rememberPagerState(
        initialPage = startTab.ordinal,
        pageCount = { Tab.entries.size },
    )
    var settings by rememberSaveable { mutableStateOf(startInSettings) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copyLabel = stringResource(R.string.self_check)
    val copiedMessage = stringResource(R.string.copied)
    val nav = remember(actions, context, copyLabel, copiedMessage) {
        Navigation(
            context = context,
            actions = actions,
            openSettings = { settings = true },
            openApp = { detail = it },
            copy = {
                val text = actions.copyText()
                if (text != null) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText(copyLabel, text))
                    scope.launch { snackbar.showSnackbar(copiedMessage) }
                }
            },
        )
    }

    if (settings) {
        BackHandler { settings = false }
        SettingsScreen(
            state, actions, nav,
            onBack = { settings = false },
            snackbar = snackbar,
            backdrop = backdrop,
        )
        return
    }
    // COUI: nội dung tràn dưới thanh tab nổi kính + fade đáy (Scrim),
    // backdrop ghi riêng vùng tab để thanh tab/dialog blur đúng trang.
    Box(Modifier.fillMaxSize()) {
        // Pager ghi vào backdrop trang để thanh tab/dialog blur đúng
        // nội dung đang hiện (shell chính ghi pager, Skill scaffold.md).
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 2,
            modifier = Modifier.fillMaxSize().couiRecord(backdrop),
        ) { page ->
            val modifier = Modifier.fillMaxSize()
            when (Tab.entries[page]) {
                Tab.STATUS -> StatusTab(state, actions, nav, modifier)
                Tab.APPS -> AppsTab(state, actions, nav, modifier)
                Tab.TIMELINE -> TimelineTab(state, actions, nav, modifier)
            }
        }
        CouiFloatingScrim(Modifier.align(Alignment.BottomCenter))
        val attention = remember(state) { appItems(state).count { it.attention } }
        val aqua = AquamorphicTheme.colors
        val backgroundModifier = if (backdrop != null) {
            Modifier.couiViewBlur(
                backdrop = backdrop,
                style = FloatingNavigationBarDefaults
                    .backdropSpec(COUITheme.colorScheme.isDark)
                    .toFcmViewBlurStyle(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(
                    FloatingNavigationBarDefaults.CornerRadius
                ),
            )
        } else {
            Modifier
        }
        FloatingNavigationBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            backgroundModifier = backgroundModifier,
            color = if (backdrop != null) Color.Transparent
            else FloatingNavigationBarDefaults.color(),
        ) {
            FloatingNavigationBarItem(
                selected = pagerState.currentPage == Tab.STATUS.ordinal,
                onClick = { scope.launch { pagerState.animateScrollToPage(Tab.STATUS.ordinal) } },
                icon = COUIIcons.Info,
                label = stringResource(R.string.tab_status),
                colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
            )
            FloatingNavigationBarItem(
                selected = pagerState.currentPage == Tab.APPS.ordinal,
                onClick = { scope.launch { pagerState.animateScrollToPage(Tab.APPS.ordinal) } },
                icon = COUIIcons.GridView,
                label = stringResource(R.string.tab_apps),
                badge = if (attention > 0) attention else null,
                colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
            )
            FloatingNavigationBarItem(
                selected = pagerState.currentPage == Tab.TIMELINE.ordinal,
                onClick = { scope.launch { pagerState.animateScrollToPage(Tab.TIMELINE.ordinal) } },
                icon = COUIIcons.Refresh,
                label = stringResource(R.string.tab_timeline),
                colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
            )
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) {
            CouiSnackbarHost(state = snackbar)
        }
    }

    // Always composed with a show flag inside AppDetailSheet; a null
    // item (closed, or gone after a rescan if the app was uninstalled
    // meanwhile) slides the sheet out with the last item kept.
    val detailItem = remember(state, detail) {
        detail?.let { packageName ->
            appItems(state).firstOrNull { it.app.packageName == packageName }
        }
    }
    AppDetailSheet(detailItem, state, actions, nav, onDismiss = { detail = null })
}

/** Đổi spec backdrop của thư viện sang style blur coui-blur (như CouiTabBar). */
private fun MaterialBackdropSpec.toFcmViewBlurStyle(): ViewBlurStyle = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)

/** Things that leave the app or open another page. */
class Navigation(
    private val context: Context,
    private val actions: AppActions,
    val openSettings: () -> Unit,
    val openApp: (String) -> Unit,
    val copy: () -> Unit,
) {
    fun run(action: RowAction) {
        when (action) {
            is RowAction.RequestScope -> actions.requestScope(action.scopes)
            is RowAction.AppDetails -> openApp(action.packageName)
            RowAction.FcmDiagnostics -> start(
                Intent(Intent.ACTION_VIEW).setComponent(
                    ComponentName("com.google.android.gms", "com.google.android.gms.gcm.GcmDiagnostics"),
                ),
                context.getString(R.string.diagnostics_unavailable),
            )
        }
    }

    fun openAppSettings(packageName: String) = start(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        context.getString(R.string.app_settings_unavailable),
    )

    fun openUrl(url: String) = start(Intent(Intent.ACTION_VIEW, url.toUri()), context.getString(R.string.link_unavailable))

    private fun start(intent: Intent, failure: String) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            actions.message(failure)
        } catch (e: SecurityException) {
            actions.message(failure)
        }
    }
}


/**
 * A tab's own top bar. Scaffold + TopAppBar gốc COUI (tiêu đề lớn thu gọn);
 * tab Ứng dụng có tìm kiếm liên kết thanh trên (TopAppBarSearchBar +
 * rememberTopAppBarSearchState theo Skill, không ô tìm kiếm rời).
 */
/**
 * Nút trở về đầu trang module FCMfix (v1.7.7, đồng bộ đầu trang
 * Premium): mũi tên COUI thay nút Home; mở thẳng app chính rồi đóng
 * FCMfix — về đúng danh sách Premium dù mở từ ô cài đặt nhanh hay
 * tìm kiếm. Màu icon lấy theo LocalContentColor do TabScaffold bọc.
 */
@Composable
private fun BackToMainButton() {
    val context = LocalContext.current
    IconButton(onClick = {
        val intent = Intent(context, com.quicktoolbox.kt.ComposeMainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        context.startActivity(intent)
        (context as? android.app.Activity)?.finish()
    }) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun TabScaffold(
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = { BackToMainButton() },
    actions: @Composable RowScope.() -> Unit = {},
    titleText: String = "",
    searchQuery: String? = null,
    onSearchQueryChange: (String) -> Unit = {},
    searching: Boolean = false,
    onSearchingChange: (Boolean) -> Unit = {},
    content: @Composable (androidx.compose.foundation.layout.PaddingValues, TopAppBarSearchState?, io.github.suqi8.coui.kmp.basic.ScrollBehavior?) -> Unit,
) {
    val couiScrollBehavior = COUIScrollBehavior()
    val searchState = if (searchQuery != null) {
        rememberTopAppBarSearchState(active = searching)
    } else {
        null
    }
    val colors = COUITheme.colorScheme
    // Kính mờ đầu trang như Coogle (v1.4.0): backdrop riêng của tab
    // ghi nội dung dưới thanh trên, thanh trong suốt + TopAppBarGlow
    // khi đã cuộn; chưa cuộn giữ nền đặc backgroundWithCard.
    val tabBackdrop = rememberCouiBackdrop()
    val scrollOffsetPx = maxOf(couiScrollBehavior.glowScrollOffsetPx(), com.quicktoolbox.kt.guard.ui.components.glowFloorPx())
    val showGlow = tabBackdrop != null
    CouiScaffold(
        modifier = modifier,
        containerColor = colors.backgroundWithCard,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CouiTopAppBar(
                title = titleText,
                color = if (showGlow) Color.Transparent else colors.backgroundWithCard,
                scrollBehavior = couiScrollBehavior,
                glow = if (showGlow) {
                    {
                        TopAppBarGlow(
                            backdrop = tabBackdrop,
                            scrollOffsetPx = scrollOffsetPx,
                            isDark = colors.isDark,
                            baseColor = colors.backgroundWithCard,
                            enabled = true,
                        )
                    }
                } else null,
                fadeLargeTitleOnCollapse = searchQuery != null,
                searchState = searchState,
                navigationIcon = {
                    CompositionLocalProvider(LocalContentColor provides colors.labelPrimary) {
                        navigationIcon()
                    }
                },
                actions = {
                    CompositionLocalProvider(LocalContentColor provides colors.labelPrimary) {
                        actions()
                    }
                },
                bottomContent = {
                    if (searchQuery != null) {
                        TopAppBarSearchBar(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            expanded = searching,
                            onExpandedChange = { expanded ->
                                onSearchingChange(expanded)
                                if (!expanded) onSearchQueryChange("")
                            },
                            cancelText = stringResource(R.string.cancel),
                            label = stringResource(R.string.search_hint),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .couiRecord(tabBackdrop)
                .nestedScroll(couiScrollBehavior.nestedScrollConnection)
        ) {
            content(padding, searchState, couiScrollBehavior)
        }
    }
}
