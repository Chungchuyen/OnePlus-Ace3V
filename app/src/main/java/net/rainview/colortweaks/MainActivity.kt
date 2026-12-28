package net.rainview.colortweaks

import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.R

import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color as ComposeColor
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import net.rainview.colortweaks.config.UiSettingsState
import net.rainview.colortweaks.download.DownloadEngine
import net.rainview.colortweaks.download.DownloadStore
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.LocalCouiBackdropEnabled
import net.rainview.colortweaks.ui.Route
import net.rainview.colortweaks.ui.screens.LuckyToolScreen
import net.rainview.colortweaks.ui.screens.MaintenanceScreen
import net.rainview.colortweaks.ui.screens.StatusBarHiderScreen
import net.rainview.colortweaks.ui.screens.AdBlockScreen
import net.rainview.colortweaks.ui.screens.CompanionManagerScreen
import net.rainview.colortweaks.ui.screens.InxLockerScreen
import net.rainview.colortweaks.ui.screens.HomeScreen
import net.rainview.colortweaks.ui.screens.ModuleSettingsScreen
import net.rainview.colortweaks.ui.screens.OpenSourceCreditsScreen
import net.rainview.colortweaks.ui.screens.SettingsScopeScreen
import net.rainview.colortweaks.ui.screens.SystemFrameworkScreen
import net.rainview.colortweaks.xposed.hooks.EmbeddedActivityHost

class MainActivity : ComponentActivity() {
    private var uiSettingsState: UiSettingsState? = null
    private var requestedDownloadsNonce by mutableStateOf(0)
    private var sharedDownloadText by mutableStateOf("")
    private var sharedDownloadNonce by mutableStateOf(0)
    private var requestedRoute by mutableStateOf<Route?>(null)
    private var requestedRouteNonce by mutableStateOf(0)
    private var requestedDownloadsTab by mutableStateOf("")
    private var requestedDownloadsSettings by mutableStateOf(false)
    // Tải xuống đã ra tab chính của app chính: intent cũ (route downloads,
    // chia sẻ link, thông báo tải) chuyển về tab đó thay vì mở màn riêng
    // trong ColorTweaks nữa. Embedded trong Cài đặt hệ thống giữ nguyên.
    private var pendingDownloadsForward = false
    private var forwardDownloadsTab = ""
    private var forwardDownloadsSettings = false
    private var forwardSharedText = ""
    private var embeddedResources: Resources? = null
    private var embeddedTheme: Resources.Theme? = null

    private fun resolveEmbeddedResources(): Resources? {
        embeddedResources?.let { return it }
        val base = baseContext ?: return null
        if (base.packageName == BuildConfig.APPLICATION_ID) return null
        val res = EmbeddedActivityHost.getOrLoadModuleResources(base) ?: return null
        @Suppress("DEPRECATION")
        res.updateConfiguration(super.getResources().configuration, super.getResources().displayMetrics)
        embeddedResources = res
        return res
    }

    override fun getResources(): Resources {
        return resolveEmbeddedResources() ?: super.getResources()
    }

    override fun getAssets(): AssetManager {
        return resolveEmbeddedResources()?.assets ?: super.getAssets()
    }

    override fun getTheme(): Resources.Theme {
        val res = resolveEmbeddedResources() ?: return super.getTheme()
        return embeddedTheme ?: res.newTheme().also { theme ->
            theme.applyStyle(R.style.Theme_ColorTweaks, true)
            embeddedTheme = theme
        }
    }

    override fun onResume() {
        super.onResume()
        uiSettingsState?.let { state ->
            state.refreshFromShared()
            if (state.isSharedUi) {
                val locales = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
                if (locales.toLanguageTags() != state.sharedLang) {
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                        androidx.core.os.LocaleListCompat.forLanguageTags(state.sharedLang))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDownloadIntent(intent)
        if (pendingDownloadsForward && !isEmbeddedHost()) {
            forwardDownloadsToMainTab()
        }
    }

    private fun isEmbeddedHost(): Boolean =
        applicationContext.packageName != BuildConfig.APPLICATION_ID ||
            intent?.hasExtra(EmbeddedActivityHost.EXTRA_EMBEDDED_ACTIVITY) == true

    /** Chuyển về tab Tải xuống của app chính rồi đóng ColorTweaks. */
    private fun forwardDownloadsToMainTab() {
        pendingDownloadsForward = false
        val target = Intent()
            .setClassName(packageName, "com.quicktoolbox.kt.ComposeMainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("qt_tab", "dl")
            .putExtra("qt_downloads_tab", forwardDownloadsTab)
            .putExtra("qt_downloads_settings", forwardDownloadsSettings)
        if (forwardSharedText.isNotBlank()) {
            target.putExtra("qt_shared_text", forwardSharedText)
        }
        runCatching { startActivity(target) }
        finish()
    }

    private fun handleDownloadIntent(intent: Intent?) {
        if (intent == null) return
        val routeExtra = intent.getStringExtra(EXTRA_ROUTE).orEmpty().trim().lowercase()
        if (routeExtra.isNotBlank()) {
            requestedRoute = when (routeExtra) {
                "downloads" -> Route.Downloads
                "inxlocker" -> Route.InxLocker
                "luckytool" -> Route.LuckyTool
                "system" -> Route.SystemFrameworkSettings
                "settings" -> Route.SettingsScope
                "modulesettings" -> Route.ModuleSettings
                "maintenance" -> Route.Maintenance
                "statusbarhider" -> Route.StatusBarHider
                "adblock" -> Route.AdBlock
                "companions" -> Route.Companions
                "credits" -> Route.OpenSourceCredits
                else -> Route.Home
            }
            val tabExtra = intent.getStringExtra(EXTRA_TAB).orEmpty().trim().lowercase()
            requestedDownloadsSettings = tabExtra == "settings"
            requestedDownloadsTab = tabExtra.takeIf {
                it in setOf("downloads", "updates", "done")
            }.orEmpty()
            requestedRouteNonce++
            if (requestedRoute == Route.Downloads) {
                requestedDownloadsNonce++
                pendingDownloadsForward = true
                forwardDownloadsTab = requestedDownloadsTab
                forwardDownloadsSettings = requestedDownloadsSettings
            }
            intent.removeExtra(EXTRA_ROUTE)
            intent.removeExtra(EXTRA_TAB)
        }
        val shared = if (intent.action == Intent.ACTION_SEND) {
            buildList {
                add(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
                add(intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty())
                @Suppress("DEPRECATION")
                add(intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
                    ?.toString().orEmpty())
                intent.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) {
                        val item = clip.getItemAt(i)
                        add(item.text?.toString().orEmpty())
                        add(item.uri?.toString().orEmpty())
                    }
                }
            }.firstOrNull { it.isNotBlank() }.orEmpty()
        } else {
            ""
        }
        if (shared.isNotBlank()) {
            sharedDownloadText = shared
            sharedDownloadNonce++
            requestedDownloadsNonce++
            pendingDownloadsForward = true
            forwardSharedText = shared
            if (forwardDownloadsTab.isBlank()) forwardDownloadsTab = "downloads"
            // Tiêu thụ intent để recreate activity không mở lại hộp thoại chia sẻ.
            intent.action = Intent.ACTION_MAIN
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.removeExtra(Intent.EXTRA_SUBJECT)
            intent.removeExtra(Intent.EXTRA_STREAM)
            intent.clipData = null
        } else if (intent.getBooleanExtra(DownloadEngine.EXTRA_OPEN_DOWNLOADS, false)) {
            requestedDownloadsNonce++
            pendingDownloadsForward = true
            if (forwardDownloadsTab.isBlank()) forwardDownloadsTab = "downloads"
            intent.removeExtra(DownloadEngine.EXTRA_OPEN_DOWNLOADS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        handleDownloadIntent(intent)
        val isEmbedded = applicationContext.packageName != BuildConfig.APPLICATION_ID ||
            intent?.hasExtra(EmbeddedActivityHost.EXTRA_EMBEDDED_ACTIVITY) == true
        if (isEmbedded) {
            // Preserve the host SubSettings windowAnimationStyle while ensuring no ActionBar is shown.
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            window.setBackgroundDrawable(
                ColorDrawable(if (isNightMode) Color.BLACK else Color.WHITE),
            )
        }
        super.onCreate(savedInstanceState)
        if (pendingDownloadsForward && !isEmbedded) {
            forwardDownloadsToMainTab()
            return
        }
        if (!isEmbedded) {
            // OnePlus Ace3V: hiệu ứng trượt/mờ cùng app chính khi mở/đóng màn ColorTweaks.
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                overrideActivityTransition(
                    android.app.Activity.OVERRIDE_TRANSITION_OPEN,
                    com.quicktoolbox.kt.R.anim.qt_enter_from_right,
                    com.quicktoolbox.kt.R.anim.qt_exit_to_left
                )
                overrideActivityTransition(
                    android.app.Activity.OVERRIDE_TRANSITION_CLOSE,
                    com.quicktoolbox.kt.R.anim.qt_enter_from_left,
                    com.quicktoolbox.kt.R.anim.qt_exit_to_right
                )
            }
            window.setBackgroundDrawable(
                ColorDrawable(com.quicktoolbox.kt.UiPrefs.windowBackgroundColor(this))
            )
        }
        enableEdgeToEdge()
        DownloadStore.init(this)
        XposedBridgeState.init(this)

        val uiSettings = UiSettingsState(this).also { uiSettingsState = it }
        setContent {
            // Kiểu tối COUI theo lựa chọn chung UiPrefs dark_style (lát A);
            // embedded trong Cài đặt hệ thống không có lựa chọn chung nên
            // darkStyle=null theo hệ thống. AMOLED ép Enhanced (đen tuyền).
            val darkStyleChoice = if (uiSettings.isSharedUi) {
                com.quicktoolbox.kt.UiPrefs.darkStyle(this@MainActivity)
            } else {
                "system"
            }
            val controller = remember(
                uiSettings.colorSchemeMode, uiSettings.sharedTheme,
                uiSettings.isAmoled, darkStyleChoice,
            ) {
                // Màu cố định thư viện họ System/Light/Dark không Monet
                // (v1.4.1 nền/thẻ trung tính như app mẫu COUI); AMOLED ép nền đen tuyền,
                // thẻ nâng nhẹ. Embedded trong Cài đặt hệ thống không có
                // lựa chọn kiểu tối chung nên darkStyle=null theo hệ thống.
                val darkStyle = if (uiSettings.isSharedUi) {
                    com.quicktoolbox.kt.guard.ui.theme.couiDarkStyle(
                        darkStyleChoice, uiSettings.isAmoled
                    )
                } else {
                    null
                }
                if (uiSettings.isAmoled) {
                    ThemeController(
                        colorSchemeMode = uiSettings.colorSchemeMode,
                        darkColors = darkColorScheme(
                            background = ComposeColor.Black,
                            backgroundWithCard = ComposeColor.Black,
                            card = ComposeColor(0x24FFFFFF),
                            cardBackground = ComposeColor(0x24FFFFFF),
                            secondaryContainer = ComposeColor(0x2EFFFFFF),
                        ),
                        darkStyle = darkStyle,
                    )
                } else {
                    ThemeController(
                        colorSchemeMode = uiSettings.colorSchemeMode,
                        darkStyle = darkStyle,
                    )
                }
            }
            // Không tự tạo NavigationEventDispatcherOwner: dispatcher rời không
            // nối với activity làm BackHandler trang con không nhận cử chỉ hệ thống.
            run {
                COUITheme(controller = controller) {
                  com.quicktoolbox.kt.guard.ui.theme.SharedCouiThemeBridge(
                      amoledDark = uiSettings.isAmoled
                  ) {
                    val view = LocalView.current
                    val isLightTheme = COUITheme.colorScheme.background.luminance() > 0.5f
                    if (!view.isInEditMode) {
                        SideEffect {
                            WindowCompat.getInsetsController(window, view).apply {
                                isAppearanceLightStatusBars = isLightTheme
                                isAppearanceLightNavigationBars = isLightTheme
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(COUITheme.colorScheme.background),
                    ) {
                        // Route giữ qua xoay máy/process death, không đá về Home.
                        var currentRoute by rememberSaveable {
                            mutableStateOf(
                                requestedRoute
                                    ?: if (requestedDownloadsNonce > 0) Route.Downloads else Route.Home,
                            )
                        }
                        // Nonce đã xử lý cũng lưu bền: recreate mà intent cũ
                        // được phát lại thì không nhảy route lần nữa.
                        var handledDownloadsNonce by rememberSaveable { mutableStateOf(0) }
                        var handledRouteNonce by rememberSaveable { mutableStateOf(0) }
                        LaunchedEffect(requestedDownloadsNonce) {
                            if (requestedDownloadsNonce > 0 &&
                                requestedDownloadsNonce != handledDownloadsNonce
                            ) {
                                handledDownloadsNonce = requestedDownloadsNonce
                                currentRoute = Route.Downloads
                            }
                        }
                        LaunchedEffect(requestedRouteNonce) {
                            if (requestedRouteNonce > 0 &&
                                requestedRouteNonce != handledRouteNonce
                            ) {
                                handledRouteNonce = requestedRouteNonce
                                requestedRoute?.let { currentRoute = it }
                            }
                        }
                        // Trang chính ColorTweaks chuyển bằng HorizontalPager gốc
                        // foundation như Coogle: vuốt theo ngón tay, ấn mục điều
                        // hướng thì animateScrollToPage, pager giữ trạng thái
                        // saveable từng trang. Route ngoài pager (Tải xuống
                        // chuyển hướng, Companion, Credits trang con) hiện
                        // riêng như cũ, không đổi hành vi.
                        // Thứ tự trang vuốt khớp đúng thứ tự mục hiển thị
                        // trên Home (LuckyTool -> Bảo trì -> Ẩn thanh trạng
                        // thái -> Chặn quảng cáo -> InxLocker -> Khung hệ
                        // thống -> Cài đặt hệ thống), Cài đặt mô-đun (bánh
                        // răng đầu trang) ở cuối. Trước v1.6.4 thứ tự pager
                        // lệch thứ tự menu nên vuốt sang trang không như
                        // mắt thấy. Companion chỉ ở Cài đặt app chính
                        // (Nguyễn chốt 2026-12-27), không vuốt tới từ đây.
                        val pagerRoutes = remember {
                            listOf(
                                Route.Home,
                                Route.LuckyTool,
                                Route.Maintenance,
                                Route.StatusBarHider,
                                Route.AdBlock,
                                Route.InxLocker,
                                Route.SystemFrameworkSettings,
                                Route.SettingsScope,
                                Route.ModuleSettings,
                            )
                        }
                        // Trang đã mở mới dựng nội dung nặng (như tab chính
                        // v1.6.1): trang kề chưa mở chỉ là nền trống, vuốt
                        // bắt đầu hướng tới nó (targetPage đổi) mới dựng,
                        // không chạy việc nặng của trang chưa mở và không
                        // đen trang đích suốt lúc vuốt.
                        var visitedRoutes by remember {
                            mutableStateOf(setOf(currentRoute, Route.Home))
                        }
                        fun visit(route: Route) {
                            if (route !in visitedRoutes) {
                                visitedRoutes = visitedRoutes + route
                            }
                        }
                        val pagerState = rememberPagerState(
                            initialPage = pagerRoutes.indexOf(currentRoute).coerceAtLeast(0),
                            pageCount = { pagerRoutes.size },
                        )
                        // Vuốt lần đầu: dựng trang đích ngay khi pager bắt
                        // đầu hướng tới nó, như tab chính.
                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.targetPage }.collect { page ->
                                visit(pagerRoutes[page])
                            }
                        }
                        // Điều hướng bằng nút/intent/back: chỉ animate bước
                        // cuối như ấn tab ở nơi khác. Trước v1.6.4 ấn mục xa
                        // animate qua mọi trang trung gian, mỗi trang nặng
                        // dựng nối tiếp nên giật lag; nay nhảy thẳng tới
                        // trang kề đích rồi trượt một bước vào đích.
                        LaunchedEffect(currentRoute) {
                            val idx = pagerRoutes.indexOf(currentRoute)
                            if (idx >= 0 && pagerState.targetPage != idx &&
                                !pagerState.isScrollInProgress
                            ) {
                                visit(pagerRoutes[idx])
                                val from = pagerState.settledPage
                                if (kotlin.math.abs(idx - from) > 1) {
                                    val neighbor = if (idx > from) idx - 1 else idx + 1
                                    visit(pagerRoutes[neighbor])
                                    pagerState.scrollToPage(neighbor)
                                }
                                pagerState.animateScrollToPage(idx)
                            }
                        }
                        // Vuốt tay xong: route theo trang đã yên vị.
                        LaunchedEffect(pagerState.settledPage) {
                            if (currentRoute in pagerRoutes) {
                                currentRoute = pagerRoutes[pagerState.settledPage]
                            }
                        }
                        BackHandler(enabled = currentRoute != Route.Home) {
                            currentRoute = parentRouteOf(currentRoute)
                        }
                        val routeContent: @Composable (Route) -> Unit = { route ->
                            when (route) {
                                Route.Home -> HomeScreen(
                                    onNavigate = { currentRoute = it },
                                    onBack = if (isEmbedded) ({ finish() }) else null,
                                )
                                Route.SettingsScope -> SettingsScopeScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.SystemFrameworkSettings -> SystemFrameworkScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.InxLocker -> InxLockerScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                // Tải xuống đã ra tab chính: route cũ chỉ
                                // còn để chuyển hướng, không mở màn riêng.
                                Route.Downloads -> if (isEmbedded) {
                                    HomeScreen(
                                        onNavigate = { currentRoute = it },
                                        onBack = { finish() },
                                    )
                                } else {
                                    LaunchedEffect(Unit) {
                                        forwardDownloadsTab = requestedDownloadsTab
                                        forwardDownloadsSettings =
                                            requestedDownloadsSettings
                                        forwardSharedText = sharedDownloadText
                                        forwardDownloadsToMainTab()
                                    }
                                    Box(Modifier.fillMaxSize())
                                }
                                Route.LuckyTool -> LuckyToolScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.ModuleSettings -> ModuleSettingsScreen(
                                    uiSettings = uiSettings,
                                    onOpenCredits = { currentRoute = Route.OpenSourceCredits },
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.StatusBarHider -> StatusBarHiderScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.AdBlock -> AdBlockScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.Companions -> CompanionManagerScreen(
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.Maintenance -> MaintenanceScreen(
                                    uiSettings = uiSettings,
                                    onBack = { currentRoute = Route.Home },
                                )
                                Route.OpenSourceCredits -> OpenSourceCreditsScreen(
                                    onBack = { currentRoute = Route.ModuleSettings },
                                )
                        }
                        }
                        if (currentRoute in pagerRoutes) {
                            // Trong lúc pager trượt, tắt ghi backdrop/kính
                            // mờ từng trang: bản ghi nằm trong vùng đang
                            // dịch chuyển vẽ lệch vị trí, nội dung chồng
                            // bóng/nhân đôi (video v1.6.4). Yên vị bật lại.
                            CompositionLocalProvider(
                                LocalCouiBackdropEnabled provides
                                    !pagerState.isScrollInProgress
                            ) {
                            HorizontalPager(
                                state = pagerState,
                                // Giữ trang kề đã mở trong viewport như tab
                                // chính: vuốt ngắn theo ngón tay, không phải
                                // vuốt dài chờ trang đích dựng giữa chừng.
                                beyondViewportPageCount = 1,
                                flingBehavior = PagerDefaults.flingBehavior(
                                    state = pagerState, snapPositionalThreshold = 0.07f),
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                val route = pagerRoutes[page]
                                // Nền đặc + cắt đúng khung trang: trang kề
                                // giữ sẵn không lộ qua khoảng trống của
                                // trang đang trượt.
                                Box(
                                    Modifier.fillMaxSize()
                                        .clipToBounds()
                                        .background(
                                            COUITheme.colorScheme.backgroundWithCard
                                        )
                                ) {
                                    if (route in visitedRoutes ||
                                        page == pagerState.targetPage ||
                                        page == pagerState.currentPage
                                    ) {
                                        routeContent(route)
                                    }
                                }
                            }
                            }
                        } else {
                            routeContent(currentRoute)
                        }
                    }
                  }
                }
            }
        }
    }
}

private const val EXTRA_ROUTE = "qt_colortweaks_route"
private const val EXTRA_TAB = "qt_colortweaks_tab"

private fun parentRouteOf(route: Route): Route = when (route) {
    Route.OpenSourceCredits -> Route.ModuleSettings
    else -> Route.Home
}
