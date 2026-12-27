package com.kooritea.fcmfix.ui

import com.quicktoolbox.kt.ui.swipeTabs
import com.quicktoolbox.kt.guard.ui.components.CouiConfirmDialog
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingScrim
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.res.painterResource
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
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val configError by viewModel.configError.collectAsStateWithLifecycle()
    val export by viewModel.export.collectAsStateWithLifecycle()
    val appListUnreadable by viewModel.appListUnreadable.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val couiSnackbar = remember { CouiSnackbarHostState() }
    val isCoui = AquamorphicTheme.colors.isCoui
    val backdrop = rememberCouiBackdrop()

    // Re-check on return: pushes may have arrived, or notifications were turned on in settings.
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel, isCoui) {
        viewModel.messages.collect {
            if (isCoui) couiSnackbar.showSnackbar(it) else snackbar.showSnackbar(it)
        }
    }

    val state = AppUiState(connection, config, apps, report, refreshing, scanning, viewModel.versionName)
    // Khung COUI (Scaffold + blur vật liệu) bao cả màn lẫn dialog xuất báo
    // cáo; nhánh M3 CouiOverlayHost không bọc gì thêm.
    CouiOverlayHost(backdrop = backdrop) {
        CompositionLocalProvider(
            LocalIconSource provides viewModel.icons,
            LocalRelativeTime provides { language.relativeTime(it) },
        ) {
            FcmFixScreen(state, viewModel, snackbar, couiSnackbar = couiSnackbar, backdrop = backdrop)
        }

        configError?.let { error ->
            if (isCoui) {
                CouiConfirmDialog(
                    title = stringResource(R.string.config_error),
                    summary = error,
                    onDismiss = viewModel::dismissConfigError,
                    positiveText = stringResource(R.string.ok),
                    onPositive = viewModel::dismissConfigError,
                )
            } else {
                AlertDialog(
                    onDismissRequest = viewModel::dismissConfigError,
                    title = { Text(stringResource(R.string.config_error)) },
                    text = { Text(error) },
                    confirmButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.ok),
    onClick = viewModel::dismissConfigError,
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
                )
            }
        }
        if (appListUnreadable) {
            if (isCoui) {
                CouiConfirmDialog(
                    title = stringResource(R.string.apps_unreadable),
                    summary = stringResource(R.string.apps_permission_hint),
                    onDismiss = viewModel::dismissAppListUnreadable,
                    positiveText = stringResource(R.string.ok),
                    onPositive = viewModel::dismissAppListUnreadable,
                )
            } else {
                AlertDialog(
                    onDismissRequest = viewModel::dismissAppListUnreadable,
                    title = { Text(stringResource(R.string.apps_unreadable)) },
                    text = { Text(stringResource(R.string.apps_permission_hint)) },
                    confirmButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.ok),
    onClick = viewModel::dismissAppListUnreadable,
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
                )
            }
        }
        ExportDialogs(export, viewModel, isCoui)
    }
}

@Composable
private fun ExportDialogs(export: ExportState, viewModel: MainViewModel, isCoui: Boolean) {
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        viewModel.saveReport(it)
    }
    if (isCoui) {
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
        return
    }
    when (export) {
        ExportState.Idle -> Unit
        is ExportState.ChooseApp -> AlertDialog(
            onDismissRequest = viewModel::dismissExport,
            title = { Text(stringResource(R.string.export_choose_app)) },
            text = {
                LazyColumn {
                    item { ChoiceRow(stringResource(R.string.export_no_app)) { viewModel.export(null) } }
                    items(export.apps) { (packageName, label) -> ChoiceRow(label) { viewModel.export(packageName) } }
                }
            },
            confirmButton = {},
            dismissButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.cancel),
    onClick = viewModel::dismissExport,
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
        )
        ExportState.Running -> AlertDialog(
            onDismissRequest = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress()
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.export_running))
                }
            },
            confirmButton = {},
        )
        is ExportState.Failed -> AlertDialog(
            onDismissRequest = viewModel::dismissExport,
            title = { Text(stringResource(R.string.export_failed)) },
            text = { Text(export.message + "\n\n" + stringResource(R.string.export_root_hint)) },
            confirmButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.ok),
    onClick = viewModel::dismissExport,
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
        )
        is ExportState.Done -> AlertDialog(
            onDismissRequest = viewModel::dismissExport,
            title = { Text(stringResource(R.string.export_done)) },
            text = {
                Text(stringResource(R.string.export_size, maxOf(1, export.file.length() / 1024)))
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.save_file),
    onClick = {
                        viewModel.dismissExport()
                        save.launch(export.file.name)
                    },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
)
                    com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.share),
    onClick = {
                        viewModel.dismissExport()
                        shareReport(context, export.file)
                    },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
)
                }
            },
            dismissButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.close),
    onClick = viewModel::dismissExport,
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
        )
    }
}

@Composable
private fun ChoiceRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 12.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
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
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    startTab: Tab = Tab.STATUS,
    startInSettings: Boolean = false,
    couiSnackbar: CouiSnackbarHostState = remember { CouiSnackbarHostState() },
    backdrop: LayerBackdrop? = null,
) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var settings by rememberSaveable { mutableStateOf(startInSettings) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copyLabel = stringResource(R.string.self_check)
    val copiedMessage = stringResource(R.string.copied)
    val isCoui = AquamorphicTheme.colors.isCoui
    val nav = remember(actions, context, copyLabel, copiedMessage, isCoui) {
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
                    scope.launch {
                        if (isCoui) couiSnackbar.showSnackbar(copiedMessage)
                        else snackbar.showSnackbar(copiedMessage)
                    }
                }
            },
        )
    }

    if (settings) {
        BackHandler { settings = false }
        SettingsScreen(
            state, actions, nav, snackbar,
            onBack = { settings = false },
            couiSnackbar = couiSnackbar,
            backdrop = backdrop,
        )
        return
    }
    if (isCoui) {
        // COUI: nội dung tràn dưới thanh tab nổi kính + fade đáy (Scrim),
        // backdrop ghi riêng vùng tab để thanh tab/dialog blur đúng trang.
        Box(Modifier.fillMaxSize()) {
            val modifier = Modifier.fillMaxSize()
                .couiRecord(backdrop)
                .swipeTabs { dir ->
                    tab = Tab.entries[(tab.ordinal + dir).coerceIn(0, Tab.entries.lastIndex)]
                }
            when (tab) {
                Tab.STATUS -> StatusTab(state, actions, nav, modifier)
                Tab.APPS -> AppsTab(state, actions, nav, modifier)
                Tab.TIMELINE -> TimelineTab(state, actions, nav, modifier)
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
                    selected = tab == Tab.STATUS,
                    onClick = { tab = Tab.STATUS },
                    icon = COUIIcons.Info,
                    label = stringResource(R.string.tab_status),
                    colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
                )
                FloatingNavigationBarItem(
                    selected = tab == Tab.APPS,
                    onClick = { tab = Tab.APPS },
                    icon = COUIIcons.GridView,
                    label = stringResource(R.string.tab_apps),
                    badge = if (attention > 0) attention else null,
                    colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
                )
                FloatingNavigationBarItem(
                    selected = tab == Tab.TIMELINE,
                    onClick = { tab = Tab.TIMELINE },
                    icon = COUIIcons.Refresh,
                    label = stringResource(R.string.tab_timeline),
                    colors = FloatingNavigationBarDefaults.itemColors(selectedColor = aqua.primary),
                )
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)) {
                CouiSnackbarHost(state = couiSnackbar)
            }
        }
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            // Each tab's top bar takes the status bar; the navigation bar takes the bottom.
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                val attention = remember(state) { appItems(state).count { it.attention } }
                val aqua = AquamorphicTheme.colors
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = aqua.onPrimaryContainer,
                    selectedTextColor = aqua.primary,
                    indicatorColor = aqua.primaryContainer,
                    unselectedIconColor = aqua.textSecondary,
                    unselectedTextColor = aqua.textSecondary
                )
                Box(Modifier.background(aqua.navSurface)) {
                    NavigationBar(
                        containerColor = aqua.navSurface,
                        tonalElevation = 0.dp,
                        windowInsets = NavigationBarDefaults.windowInsets
                    ) {
                        NavigationBarItem(
                            selected = tab == Tab.STATUS,
                            onClick = { tab = Tab.STATUS },
                            icon = {
                                Icon(
                                    painterResource(if (tab == Tab.STATUS) R.drawable.ic_nav_status_filled else R.drawable.ic_nav_status),
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.tab_status)) },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = tab == Tab.APPS,
                            onClick = { tab = Tab.APPS },
                            icon = {
                                BadgedBox(badge = { if (attention > 0) Badge { Text("$attention") } }) {
                                    Icon(painterResource(R.drawable.ic_nav_apps), contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.tab_apps)) },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = tab == Tab.TIMELINE,
                            onClick = { tab = Tab.TIMELINE },
                            icon = { Icon(painterResource(R.drawable.ic_nav_timeline), contentDescription = null) },
                            label = { Text(stringResource(R.string.tab_timeline)) },
                            colors = itemColors,
                        )
                    }
                }
            },
        ) { padding ->
            val modifier = Modifier.padding(padding)
                .swipeTabs { dir ->
                    tab = Tab.entries[(tab.ordinal + dir).coerceIn(0, Tab.entries.lastIndex)]
                }
            when (tab) {
                Tab.STATUS -> StatusTab(state, actions, nav, modifier)
                Tab.APPS -> AppsTab(state, actions, nav, modifier)
                Tab.TIMELINE -> TimelineTab(state, actions, nav, modifier)
            }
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
 * A tab's own top bar; the outer scaffold only adds the navigation bar.
 * Kiểu COUI dùng Scaffold + TopAppBar gốc COUI (tiêu đề lớn thu gọn);
 * tab Ứng dụng có tìm kiếm liên kết thanh trên (TopAppBarSearchBar +
 * rememberTopAppBarSearchState theo Skill, không ô tìm kiếm rời).
 * Kiểu M3 giữ TopAppBar Material cũ, kể cả ô tìm kiếm thay tiêu đề.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabScaffold(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(),
    navigationIcon: @Composable () -> Unit = { HomeToMainButton() },
    actions: @Composable RowScope.() -> Unit = {},
    titleText: String = "",
    searchQuery: String? = null,
    onSearchQueryChange: (String) -> Unit = {},
    searching: Boolean = false,
    onSearchingChange: (Boolean) -> Unit = {},
    content: @Composable (androidx.compose.foundation.layout.PaddingValues, TopAppBarSearchState?, io.github.suqi8.coui.kmp.basic.ScrollBehavior?) -> Unit,
) {
    if (AquamorphicTheme.colors.isCoui) {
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
        return
    }
    Scaffold(
        modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    CompositionLocalProvider(
                        LocalTextStyle provides MaterialTheme.typography.headlineMedium
                    ) { title() }
                },
                navigationIcon = navigationIcon,
                actions = actions,
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        content = { padding -> content(padding, null, null) },
    )
}
