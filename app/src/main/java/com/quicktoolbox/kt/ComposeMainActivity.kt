package com.quicktoolbox.kt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.ui.icons.rounded.Download
import com.quicktoolbox.kt.guard.ui.icons.rounded.Language
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.guard.ui.theme.SharedCouiThemeBridge
import com.quicktoolbox.kt.guard.ui.theme.couiThemeController
import com.quicktoolbox.kt.guard.ui.theme.mainTabBarGlass
import com.quicktoolbox.kt.guard.ui.theme.rememberMainTabBackdrop
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarScrim
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingTabBar
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.quicktoolbox.kt.guard.ui.components.CouiTabItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.icon.extended.Home
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.quicktoolbox.kt.ui.BackupRestoreHeader
import com.quicktoolbox.kt.ui.BackupRestoreScreen
import com.quicktoolbox.kt.ui.GlobalSearchSection
import com.quicktoolbox.kt.ui.NativeActions
import com.quicktoolbox.kt.ui.NetworkTabScreen
import com.quicktoolbox.kt.ui.OverviewHeader
import com.quicktoolbox.kt.ui.OverviewSection
import com.quicktoolbox.kt.ui.PowerSheet
import com.quicktoolbox.kt.ui.PremiumSheet
import com.quicktoolbox.kt.ui.SearchNavCallbacks
import com.quicktoolbox.kt.ui.SettingsScreen
import com.quicktoolbox.kt.ui.LocalPageBackdrop
import com.quicktoolbox.kt.ui.rememberFavoritesRecentsState
import com.quicktoolbox.kt.ui.rememberMaterialBackdropProvider
import com.quicktoolbox.kt.ui.rememberPageBackdrop
import com.quicktoolbox.kt.ui.rememberPopupMaterialBlur
import com.quicktoolbox.kt.ui.swipeTabs
import com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh
import net.rainview.colortweaks.ui.screens.DownloadsScreen

/**
 * App chính OnePlus Ace3V: Compose 100%, không WebView/Bridge/webroot.
 * Thanh tab chính: Tổng quan/Mạng/Tải xuống + nút tìm kiếm tính năng bên
 * cạnh; Premium ở nút ngôi sao trên thẻ tên app (trong Premium có mục Sao
 * lưu và khôi phục gộp hai tab cũ Ứng dụng/Module), Cài đặt native.
 * Không có tab Hệ thống (Nguyễn chốt bỏ hẳn 24/12/2026): các chức năng
 * nhà phát triển/ADB/SystemUI/Launcher chỉ giữ ở ô Cài đặt nhanh (Tiles).
 * Ngoại lệ WebView duy nhất trong APK là đăng nhập Facebook (trang web thật).
 *
 * Intent điều hướng vào app chính (ô nhanh/thông báo/chia sẻ/lối tắt cũ):
 * extra qt_tab (home/net/dl/downloads/ab/mr/backup/premium),
 * qt_downloads_tab (downloads/updates/done), qt_downloads_settings,
 * qt_shared_text, qt_backup_part (app/module), qt_backup_mode (bk/rs);
 * route cũ qt_colortweaks_route=downloads và ACTION_SEND cũng về tab
 * Tải xuống. Route cũ ab/mr/premium map về đích mới, không trắng màn.
 */
private data class MainNavRequest(
    val tab: String,
    val downloadsTab: String = "",
    val downloadsSettings: Boolean = false,
    val sharedText: String = "",
    val backupPart: String = "",
    val backupMode: String = ""
)
class ComposeMainActivity : ComponentActivity() {

    private var uiTick by mutableIntStateOf(0)
    private var navRequest by mutableStateOf<MainNavRequest?>(null)
    private var navNonce by mutableIntStateOf(0)
    private val actions by lazy { NativeActions(this) { uiTick++ } }

    /** Đọc intent điều hướng (xem doc đầu file), tiêu thụ extra đã dùng. */
    private fun parseNavIntent(intent: Intent?): MainNavRequest? {
        if (intent == null) return null
        val shared = intent.getStringExtra("qt_shared_text").orEmpty().ifBlank {
            if (intent.action == Intent.ACTION_SEND) {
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
            } else ""
        }
        val ctRoute = intent.getStringExtra("qt_colortweaks_route").orEmpty()
            .trim().lowercase()
        val ctTab = intent.getStringExtra("qt_colortweaks_tab").orEmpty()
            .trim().lowercase()
        val tab = intent.getStringExtra("qt_tab").orEmpty().trim().lowercase()
            .ifBlank {
                when {
                    ctRoute == "downloads" -> "dl"
                    shared.isNotBlank() -> "dl"
                    intent.getBooleanExtra("ct_open_downloads", false) -> "dl"
                    else -> ""
                }
            }
        if (tab.isBlank() && shared.isBlank()) return null
        val request = MainNavRequest(
            tab = tab.ifBlank { "dl" },
            downloadsTab = intent.getStringExtra("qt_downloads_tab").orEmpty()
                .trim().lowercase()
                .ifBlank { if (ctTab in setOf("downloads", "updates", "done")) ctTab else "" },
            downloadsSettings = intent.getBooleanExtra("qt_downloads_settings", false) ||
                ctTab == "settings",
            sharedText = shared,
            backupPart = intent.getStringExtra("qt_backup_part").orEmpty()
                .trim().lowercase(),
            backupMode = intent.getStringExtra("qt_backup_mode").orEmpty()
                .trim().lowercase()
        )
        intent.removeExtra("qt_tab")
        intent.removeExtra("qt_downloads_tab")
        intent.removeExtra("qt_downloads_settings")
        intent.removeExtra("qt_shared_text")
        intent.removeExtra("qt_backup_part")
        intent.removeExtra("qt_backup_mode")
        intent.removeExtra("qt_colortweaks_route")
        intent.removeExtra("qt_colortweaks_tab")
        intent.removeExtra("ct_open_downloads")
        if (intent.action == Intent.ACTION_SEND) {
            intent.action = Intent.ACTION_MAIN
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.removeExtra(Intent.EXTRA_SUBJECT)
            intent.removeExtra(Intent.EXTRA_STREAM)
            intent.clipData = null
        }
        return request
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(UiPrefs.windowBackgroundColor(this))
        )
        enableEdgeToEdge()
        actions.startScriptInstall()
        parseNavIntent(intent)?.let { navRequest = it; navNonce++ }
        setContent {
            val tick = uiTick
            val ui = remember(tick) { UiPrefs.read(this) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (ui["theme"]) {
                "light" -> false
                "dark", "amoled" -> true
                else -> systemDark
            }
            OneplusGuardTheme(
                darkTheme = dark,
                amoledDark = ui["theme"] == "amoled",
                uiStyle = ui["style"],
                themeMode = ui["theme"],
                darkStyleChoice = ui.darkStyle
            ) {
                MainShell(
                    actions = actions,
                    navRequest = navRequest,
                    navNonce = navNonce,
                    themeMode = ui["theme"],
                    darkTheme = dark,
                    amoledDark = ui["theme"] == "amoled",
                    darkStyleChoice = ui.darkStyle
                ) { uiTick++ }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseNavIntent(intent)?.let { navRequest = it; navNonce++ }
    }

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!actions.handleActivityResult(requestCode, resultCode, data)) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }
}

private data class TabDef(val key: String, val label: String, val icon: ImageVector)

// Icon Mạng: quả địa cầu Language có sẵn trong app (COUI extended không
// có icon mạng, kính lúp cũ gây hiểu nhầm là tìm kiếm). Tải xuống dùng
// icon Download có sẵn; Premium không còn ở thanh tab.
private val TABS = listOf(
    TabDef("home", "Tổng quan", Icons.Filled.Home),
    TabDef("net", "Mạng", Icons.Rounded.Language),
    TabDef("dl", "Tải xuống", Icons.Rounded.Download)
)

@Composable
private fun MainShell(
    actions: NativeActions,
    navRequest: MainNavRequest?,
    navNonce: Int,
    themeMode: String?,
    darkTheme: Boolean,
    amoledDark: Boolean,
    darkStyleChoice: String,
    onUiPrefsChanged: () -> Unit
) {
    // Điều hướng giữ qua process death (xoay máy đã có configChanges, nhưng
    // process bị giết khi picker/sheet đang mở thì remember thường mất hết).
    var tab by rememberSaveable { mutableStateOf("home") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var powerOpen by rememberSaveable { mutableStateOf(false) }
    var premiumOpen by rememberSaveable { mutableStateOf(false) }
    // Sao lưu và khôi phục (trong Premium) + tìm kiếm tính năng là pane
    // riêng như Cài đặt, không phải tab ở thanh tab chính.
    var backupOpen by rememberSaveable { mutableStateOf(false) }
    var backupPart by rememberSaveable { mutableStateOf("app") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchExpandNonce by rememberSaveable { mutableIntStateOf(0) }
    // Đích tab Tải xuống truyền tab con/cài đặt/link chia sẻ qua nonce.
    var downloadsTabRequest by rememberSaveable { mutableStateOf("") }
    var downloadsSettingsRequest by rememberSaveable { mutableStateOf(false) }
    var downloadsSharedText by rememberSaveable { mutableStateOf("") }
    var downloadsNonce by rememberSaveable { mutableIntStateOf(0) }
    var handledNavNonce by rememberSaveable { mutableIntStateOf(0) }
    var companionsNonce by rememberSaveable { mutableIntStateOf(0) }
    val favState = rememberFavoritesRecentsState()
    // Làm mới chỉ nạp lại tab đang hiện, không chạy lệnh root ở mọi pane ẩn.
    var refreshKeys by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    fun refreshKeyFor(key: String): Int = refreshKeys[key] ?: 0
    fun refreshPane(key: String) { refreshKeys = refreshKeys + (key to refreshKeyFor(key) + 1) }
    // Đang làm mới (nút header/kéo xuống): hiện CompProgressIndicator ở
    // nút Làm mới + vòng kéo-làm-mới của pane; tắt chắc chắn sau tối đa
    // 1,2 giây kể cả lệnh root bên dưới chậm/lỗi (không chạy nền/polling,
    // dữ liệu vẫn nạp tiếp theo refreshKey như cũ).
    var refreshingPane by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    fun triggerRefresh(key: String) {
        if (key == "search") favState.reload()
        refreshPane(key)
        refreshingPane = key
        refreshNonce++
    }
    LaunchedEffect(refreshNonce) {
        if (refreshingPane != null) {
            kotlinx.coroutines.delay(1_200L)
            refreshingPane = null
        }
    }
    fun refreshAllPanes() {
        refreshKeys = listOf("home", "net", "ab", "mr", "dl")
            .associateWith { refreshKeyFor(it) + 1 }
    }
    var rooted by remember { mutableStateOf<Boolean?>(null) }
    var logFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var logTick by rememberSaveable { mutableIntStateOf(0) }
    // Đích tìm kiếm truyền đúng chế độ/màn con xuống tab qua nonce (tab giữ
    // mode bằng rememberSaveable nên chỉ đổi tab là chưa đủ).
    var appModeRequest by rememberSaveable { mutableStateOf("bk") }
    var appModeNonce by rememberSaveable { mutableIntStateOf(0) }
    var moduleModeRequest by rememberSaveable { mutableStateOf("bk") }
    var moduleModeNonce by rememberSaveable { mutableIntStateOf(0) }
    var firewallNonce by rememberSaveable { mutableIntStateOf(0) }
    // Switch LOCAL của tìm kiếm (extSw/sysSw) do shell sở hữu để cả ô tìm
    // kiếm lẫn phần sao lưu ứng dụng thấy cùng trạng thái thật ngay từ đầu.
    var extSw by rememberSaveable { mutableStateOf(true) }
    var sysSw by rememberSaveable { mutableStateOf(false) }
    // Tab đã mở được giữ trong composition (ẩn đi) để chuyển tab không dựng
    // lại, không nạp lại dữ liệu root, giữ nguyên cuộn/trạng thái.
    var visited by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf(setOf("home")) }
    fun visit(key: String) { if (key !in visited) visited = visited + key }
    fun openBackup(part: String) {
        // Tab lưu từ bản cũ (ab/mr) không còn tồn tại: nền dưới pane sao
        // lưu là Tổng quan để đóng pane không trắng màn.
        if (TABS.none { it.key == tab }) tab = "home"
        backupPart = if (part == "module") "module" else "app"
        backupOpen = true
        settingsOpen = false
        searchOpen = false
        visit("backup")
    }
    fun openDownloads(subTab: String, settings: Boolean, sharedText: String = "") {
        downloadsTabRequest = subTab.takeIf {
            it in setOf("downloads", "updates", "done")
        } ?: "downloads"
        downloadsSettingsRequest = settings
        // Luôn ghi đè (kể cả rỗng) để link chia sẻ cũ không mở lại
        // hộp thoại khi vào tab Tải xuống bằng đường khác.
        downloadsSharedText = sharedText
        downloadsNonce++
        tab = "dl"
        settingsOpen = false
        backupOpen = false
        searchOpen = false
        visit("dl")
    }
    fun openSearch() {
        searchOpen = true
        settingsOpen = false
        backupOpen = false
        visit("search")
        searchExpandNonce++
    }
    // Route cũ ab/mr/premium/downloads map về đích mới, không trắng màn.
    fun openTab(t: String) {
        when (t) {
            "premium" -> {
                if (TABS.none { it.key == tab }) tab = "home"
                searchOpen = false; premiumOpen = true
            }
            "ab" -> openBackup("app")
            "mr" -> openBackup("module")
            "backup" -> openBackup(backupPart)
            "downloads", "dl" -> {
                tab = "dl"
                settingsOpen = false
                backupOpen = false
                searchOpen = false
                visit("dl")
            }
            else -> {
                tab = if (TABS.any { it.key == t }) t else "home"
                settingsOpen = false
                backupOpen = false
                searchOpen = false
                visit(tab)
            }
        }
    }
    // Tab đã lưu từ bản cũ (sys/ab/mr/premium/downloads) map về đích mới.
    LaunchedEffect(tab) {
        if (TABS.none { it.key == tab }) openTab(tab)
    }
    // Intent điều hướng từ ô nhanh/thông báo/chia sẻ/lối tắt cũ.
    LaunchedEffect(navNonce) {
        val request = navRequest
        if (navNonce <= 0 || navNonce == handledNavNonce || request == null) {
            return@LaunchedEffect
        }
        handledNavNonce = navNonce
        when (request.tab) {
            "dl", "downloads" -> openDownloads(
                request.downloadsTab, request.downloadsSettings, request.sharedText
            )
            "ab", "mr", "backup" -> {
                val part = when {
                    request.backupPart == "module" || request.tab == "mr" -> "module"
                    else -> "app"
                }
                if (request.backupMode.isNotBlank()) {
                    if (part == "module") {
                        moduleModeRequest =
                            if (request.backupMode == "rs") "rs" else "bk"
                        moduleModeNonce++
                    } else {
                        appModeRequest =
                            if (request.backupMode == "rs") "rs" else "bk"
                        appModeNonce++
                    }
                }
                openBackup(part)
            }
            else -> openTab(request.tab)
        }
    }

    fun showLog(filter: String) {
        tab = "home"
        settingsOpen = false
        backupOpen = false
        searchOpen = false
        logFilter = filter; logTick++
    }
    val nav = SearchNavCallbacks(
        onOpenTab = { t -> openTab(t) },
        onOpenAppBackup = { mode ->
            appModeRequest = if (mode == "rs") "rs" else "bk"
            appModeNonce++
            openBackup("app")
        },
        onOpenModuleBackup = { mode ->
            moduleModeRequest = if (mode == "rs") "rs" else "bk"
            moduleModeNonce++
            openBackup("module")
        },
        onOpenFirewall = { firewallNonce++; openTab("net") },
        onOpenLog = { showLog(it) },
        onOpenSettings = {
            settingsOpen = true; backupOpen = false; searchOpen = false
            visit("settings")
        },
        onOpenPower = { searchOpen = false; powerOpen = true },
        onOpenCompanions = {
            settingsOpen = true; backupOpen = false; searchOpen = false
            visit("settings"); companionsNonce++
        },
        onOpenBackup = { part -> openBackup(part) },
        onOpenDownloads = { subTab, settings -> openDownloads(subTab, settings) },
        onOpenPremium = { searchOpen = false; premiumOpen = true },
        // Mở module từ tìm kiếm: đóng pane tìm kiếm, để SettingsSearch tự
        // mở đúng activity/route như cũ.
        onOpenModule = { searchOpen = false; false }
    )

    // Back: đóng Tìm kiếm/Sao lưu/Cài đặt trước, rồi về Tổng quan, cuối
    // cùng mới thoát app. (Pane Chặn mạng và Companion có BackHandler
    // riêng khi đang hiện, chạy trước handler này; tab con Cài đặt của
    // Tải xuống back như các tab con kia, về Tổng quan.)
    BackHandler(enabled = settingsOpen || backupOpen || searchOpen || tab != "home") {
        when {
            searchOpen -> searchOpen = false
            backupOpen -> backupOpen = false
            settingsOpen -> settingsOpen = false
            else -> tab = "home"
        }
    }

    // Backdrop ghi nội dung trang (Skill COUI 2.3.0, scaffold.md): nhánh
    // COUI dùng ui/CouiBlur.kt (rememberPageBackdrop + provider cho popup/
    // panel/material), nhánh M3 giữ backdrop TabBarGlass cho textureBlur.
    // Không hỗ trợ runtime shader thì backdrop null và mọi bề mặt giữ
    // fallback đục của thư viện, không crash.
    val isCoui = AquamorphicTheme.colors.isCoui
    val tabBackdrop = if (isCoui) rememberPageBackdrop() else rememberMainTabBackdrop()
    val popupBlur = if (isCoui) rememberPopupMaterialBlur(tabBackdrop) else null
    val materialBackdrop = if (isCoui) rememberMaterialBackdropProvider(tabBackdrop) else null

    // Kính mờ đầu trang (v1.4.0, như Coogle): header phủ trên nội dung,
    // nội dung cuộn qua dưới header và bị mờ kính qua backdrop trang;
    // khoảng chừa đầu trang nằm trong nội dung cuộn của từng pane.
    val headerScrollBehavior = COUIScrollBehavior()
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(96.dp) }
    // Root Scaffold COUI (popup host Overlay*) phải NGOÀI Scaffold M3
    // chứa thanh tab: để trong content thì sheet/dialog render dưới
    // slot bottomBar, thanh tab + nút tìm kiếm đè đáy sheet (v1.5.1).
    CouiOverlayHost(backdrop = tabBackdrop) {
    Scaffold(
        bottomBar = {
            // Thanh tab dưới: Tổng quan/Mạng/Tải xuống + nút tìm kiếm bên
            // cạnh. COUI dùng FloatingAccessoryNavigationBar gốc; M3 giữ
            // NavigationBar + nút tròn tìm kiếm tương đương. Premium ở
            // nút ngôi sao trên thẻ tên app, không còn ở thanh tab.
            val idx = TABS.indexOfFirst { it.key == tab }.coerceAtLeast(0)
            if (isCoui) {
                // Slot bottomBar nằm ngoài bản ghi trang nên được cấp
                // LocalMaterialBackdrop đúng scaffold Skill; thanh
                // accessory lấy kính qua provider này cho cả viên tab lẫn
                // nút tìm kiếm. Không cộng navigationBarsPadding ở đây:
                // thanh nổi tự cách thanh điều hướng hệ thống 8dp
                // (bottomInsets 2.3), cộng thêm sẽ đội khoảng đáy hai lần.
                CompositionLocalProvider(
                    LocalPageBackdrop provides tabBackdrop,
                    LocalMaterialBackdrop provides materialBackdrop
                ) {
                CouiFloatingTabBar(
                    items = listOf(
                        CouiTabItem("Tổng quan", COUIIcons.Home),
                        CouiTabItem("Mạng", Icons.Rounded.Language),
                        CouiTabItem("Tải xuống", COUIIcons.Download)
                    ),
                    selectedIndex = if (settingsOpen || backupOpen || searchOpen) -1 else idx,
                    onSelect = { i -> openTab(TABS[i].key) },
                    backdrop = tabBackdrop,
                    onSearchClick = { openSearch() }
                )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Nhánh M3: NavigationBar không đọc LocalMaterialBackdrop
                    // nên blur bằng textureBlur như IosGlass.kt v1.1.6 (đã
                    // pass build #33), containerColor trong suốt.
                    NavigationBar(
                        modifier = Modifier.weight(1f).height(64.dp)
                            .mainTabBarGlass(tabBackdrop, RoundedCornerShape(28.dp)),
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp
                    ) {
                        val aqua = AquamorphicTheme.colors
                        TABS.forEach { t ->
                            val selected = !settingsOpen && !backupOpen &&
                                !searchOpen && tab == t.key
                            NavigationBarItem(
                                selected = selected,
                                onClick = { openTab(t.key) },
                                // Phục hồi thanh tab như trước v1.0.9, chỉ tab
                                // đang mở sáng màu accent hơn.
                                icon = {
                                    Icon(
                                        t.icon, null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        t.label, fontSize = 11.sp, maxLines = 1,
                                        fontWeight = FontWeight.Normal
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = aqua.primary,
                                    selectedTextColor = aqua.primary,
                                    indicatorColor = aqua.primary.copy(alpha = 0.16f),
                                    unselectedIconColor = aqua.textSecondary,
                                    unselectedTextColor = aqua.textSecondary
                                )
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    // Nút tìm kiếm tròn cạnh thanh tab, tương đương
                    // accessory COUI ở nhánh Material 3.
                    Box(
                        Modifier.size(56.dp)
                            .mainTabBarGlass(tabBackdrop, CircleShape)
                            .clip(CircleShape)
                            .clickable { openSearch() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Search, "Tìm kiếm tính năng",
                            tint = AquamorphicTheme.colors.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    ) { pad ->
        val idx = TABS.indexOfFirst { it.key == tab }.coerceAtLeast(0)
        // Nội dung TRÀN xuống dưới thanh tab và lên dưới header phủ (như
        // Coogle): backdrop mới ghi được nội dung sau thanh tab/header để
        // blur lấy mẫu. Khoảng chừa đầu/cuối nằm BÊN TRONG nội dung cuộn
        // của từng tab (topPadding/bottomPadding), item không bị che.
        val bottomInset = pad.calculateBottomPadding()
        // Root Scaffold COUI cho OverlayDialog/OverlayBottomSheet của
        // shell chính (Skill COUI: Overlay* không có Scaffold thì không
        // hiện; trước đây shell chỉ có Scaffold M3 nên sheet/dialog
        // COUI phải giữ vỏ ModalBottomSheet/WindowDialog). Nhánh M3
        // CouiOverlayHost không bọc gì thêm. Backdrop ghi nội dung vẫn
        // ở Box trong, header/sheet ngoài vùng ghi.
        Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .nestedScroll(headerScrollBehavior.nestedScrollConnection)
                .then(if (tabBackdrop != null) Modifier.layerBackdrop(tabBackdrop) else Modifier)
                // Vuốt chuyển tab chính; ở tab Tải xuống vuốt ngang là
                // chuyển tab con Đang tải/Cập nhật/Đã xong/Cài đặt nên
                // khung không giành cử chỉ ở đó.
                .swipeTabs(canSwipe = { dir ->
                    !settingsOpen && !backupOpen && !searchOpen &&
                        tab != "dl" && idx + dir in TABS.indices
                }) { dir ->
                    openTab(TABS[idx + dir].key)
                }
        ) {
            val activeKey = when {
                settingsOpen -> "settings"
                backupOpen -> "backup"
                searchOpen -> "search"
                else -> tab
            }
            // Nội dung trang cấp backdrop cho dialog/sheet/menu mở từ trang
            // (LocalPanelMaterialBlur/LocalPopupMaterialBlur đúng scaffold
            // Skill). Không cấp LocalMaterialBackdrop vào nội dung: phần tử
            // trong bản ghi không được lấy mẫu chính bản ghi đó.
            CompositionLocalProvider(
                LocalPageBackdrop provides tabBackdrop,
                LocalPopupMaterialBlur provides popupBlur,
                LocalPanelMaterialBlur provides popupBlur
            ) {
            @Composable
            fun Pane(key: String, content: @Composable () -> Unit) {
                if (key in visited || key == activeKey) {
                    val visible = key == activeKey
                    Box(
                        Modifier.fillMaxSize()
                            // Pane ẩn không được TalkBack/focus chạm tới.
                            .then(
                                if (visible) Modifier
                                else Modifier.clearAndSetSemantics { hideFromAccessibility() }
                            )
                            .zIndex(if (visible) 1f else 0f)
                            .alpha(if (visible) 1f else 0f)
                            .background(AquamorphicTheme.colors.background)
                            // Tab ẩn đặt ngoài màn hình: giữ nguyên trạng thái/
                            // cuộn, không nhận chạm, không chớp nội dung cũ.
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    placeable.place(if (visible) 0 else placeable.width + 100, 0)
                                }
                            }
                    ) {
                        // v1.1.9: KHÔNG chừa padding dưới ở đây nữa — nội dung
                        // tràn xuống dưới thanh tab như pager Coogle, backdrop
                        // mới ghi được nội dung sau thanh tab. Khoảng chừa cho
                        // thanh tab nằm bên trong nội dung cuộn của từng tab
                        // (bottomPadding), item cuối vẫn cuộn lên được.
                        Box(Modifier.fillMaxSize()) { content() }
                    }
                }
            }
            Pane("home") {
                // Kéo xuống làm mới theo Skill COUI, gọi đúng đường
                // refreshKey của nút Làm mới ở header; header kính mờ
                // vẫn ngoài vùng ghi, vòng chỉ báo dưới header.
                AppPullToRefresh(
                    isRefreshing = refreshingPane == "home",
                    onRefresh = { triggerRefresh("home") },
                    modifier = Modifier.fillMaxSize(),
                    topAppBarScrollBehavior = headerScrollBehavior,
                    indicatorTopPadding = headerHeight,
                ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = headerHeight + 16.dp, bottom = 16.dp),
                    // Nhịp thẻ 16/16 theo COUI 17 (lề trang 16dp, thẻ cách
                    // nhau 16dp).
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OverviewSection(
                        actions = actions,
                        refreshKey = refreshKeyFor("home"),
                        logFilterRequest = logFilter,
                        logFilterTick = logTick,
                        onRootStatus = { rooted = it },
                        onOpenTab = { t -> openTab(t) }
                    )
                    // Khoảng trống cuối bên trong nội dung cuộn (bù cho việc
                    // bỏ padding dưới của Pane): item cuối cuộn lên được
                    // khỏi thanh tab, nội dung vẫn tràn dưới thanh tab.
                    Spacer(Modifier.height(bottomInset + 16.dp))
                }
                }
            }
            Pane("net") {
                NetworkTabScreen(
                    Modifier.fillMaxSize(), refreshKeyFor("net"),
                    onShowLog = { showLog(it) }, bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    active = activeKey == "net", firewallNonce = firewallNonce
                )
            }
            Pane("dl") {
                // Tải xuống & Cập nhật là tab chính, dùng lại nguyên
                // DownloadsScreen của ColorTweaks (không viết lại lõi).
                // Màn này dựng theo COUI: nhánh COUI đã có COUITheme của
                // app chính; nhánh M3 bọc COUITheme đúng sáng/tối/AMOLED
                // + cầu theme như khi còn ở ColorTweaks, để không lệch
                // theme và hoạt động tương đương.
                val downloadsContent: @Composable () -> Unit = {
                    DownloadsScreen(
                        onBack = null,
                        modifier = Modifier.fillMaxSize(),
                        sharedText = downloadsSharedText,
                        sharedNonce = downloadsNonce,
                        initialTab = downloadsTabRequest,
                        initialSettings = downloadsSettingsRequest,
                        initialNonce = downloadsNonce,
                        embedded = true,
                        topPadding = headerHeight,
                        bottomPadding = bottomInset + 16.dp,
                        active = activeKey == "dl",
                        refreshKey = refreshKeyFor("dl")
                    )
                }
                if (isCoui) {
                    downloadsContent()
                } else {
                    val controller = remember(
                        themeMode, darkTheme, amoledDark, darkStyleChoice
                    ) {
                        couiThemeController(
                            themeMode, darkTheme, amoledDark, darkStyleChoice
                        )
                    }
                    COUITheme(controller = controller) {
                        SharedCouiThemeBridge(amoledDark = amoledDark) {
                            // Đảo COUI trong shell M3 cần root Scaffold
                            // riêng cho OverlayDialog/OverlayBottomSheet
                            // (host của shell chỉ bật ở nhánh COUI);
                            // blur lấy từ backdrop của CouiPage bên trong.
                            CouiOverlayHost(backdrop = null) {
                                downloadsContent()
                            }
                        }
                    }
                }
            }
            Pane("backup") {
                BackupRestoreScreen(
                    modifier = Modifier.fillMaxSize(),
                    topPadding = headerHeight,
                    bottomPadding = bottomInset + 16.dp,
                    part = backupPart,
                    appRefreshKey = refreshKeyFor("ab"),
                    moduleRefreshKey = refreshKeyFor("mr"),
                    onShowLog = { showLog(it) },
                    appModeRequest = appModeRequest, appModeNonce = appModeNonce,
                    moduleModeRequest = moduleModeRequest,
                    moduleModeNonce = moduleModeNonce,
                    extOn = extSw, sysOn = sysSw,
                    onExtChange = { extSw = it }, onSysChange = { sysSw = it }
                )
            }
            Pane("search") {
                // Chỉ mục tìm kiếm tĩnh: không pull to refresh giả.
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        // Đáy chừa đúng bottomInset + 16 như các pane khác:
                        // hàng cuối cuộn lên khỏi thanh tab nổi + nút tìm
                        // kiếm, không bị che (trước đây bottom 16dp + Spacer
                        // trùng lặp ở cuối cột).
                        .padding(top = headerHeight + 8.dp, bottom = bottomInset + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { searchOpen = false }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack, "Quay lại",
                                tint = AquamorphicTheme.colors.textPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        if (isCoui) {
                            io.github.suqi8.coui.kmp.basic.Text(
                                text = "Tìm kiếm tính năng",
                                style = io.github.suqi8.coui.kmp.theme.COUITheme
                                    .textStyles.headlineXS,
                                color = io.github.suqi8.coui.kmp.theme.COUITheme
                                    .colorScheme.labelPrimary
                            )
                        } else {
                            Text(
                                "Tìm kiếm tính năng", fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AquamorphicTheme.colors.textPrimary
                            )
                        }
                    }
                    GlobalSearchSection(
                        nav, favState,
                        localToggles = mapOf("extSw" to extSw, "sysSw" to sysSw),
                        onLocalToggle = { key, value ->
                            if (key == "extSw") extSw = value else if (key == "sysSw") sysSw = value
                        },
                        expandNonce = searchExpandNonce
                    )
                }

            }
            Pane("settings") {
                SettingsScreen(
                    modifier = Modifier.fillMaxSize(),
                    bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    active = settingsOpen,
                    companionsNonce = companionsNonce,
                    refreshKey = refreshKeyFor("settings"),
                    favoritesState = favState,
                    onUiPrefsChanged = onUiPrefsChanged,
                    onConfigImported = { favState.reload(); refreshAllPanes(); onUiPrefsChanged() },
                )
            }
            }
            // Fade màu trang dưới thanh tab nổi COUI 17 (core rule 9 của
            // Skill): nằm trong box backdrop ghi, trên nội dung, dưới thanh
            // tab. Nhánh M3 không có thanh nổi COUI nên không vẽ.
            if (isCoui) {
                FloatingNavigationBarScrim(Modifier.align(Alignment.BottomCenter))
            }
        }
        // Thẻ tên app phủ trên nội dung, NGOÀI vùng ghi backdrop:
        // nhánh COUI kính mờ qua TopAppBarGlow trong CouiGlowHeader
        // (sàn glow 30dp, heightOffsetLimit ghim 0), nhánh M3 kính mờ
        // tương đương bằng textureBlur trên cùng backdrop trang như
        // thanh tab M3, không còn nền đặc che nội dung cuộn qua.
        CouiGlowHeader(
            backdrop = if (isCoui) tabBackdrop else null,
            scrollBehavior = headerScrollBehavior,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(
                    if (isCoui) Modifier
                    else Modifier.mainTabBarGlass(
                        tabBackdrop,
                        androidx.compose.ui.graphics.RectangleShape,
                        borderWidth = 0.dp,
                        fallbackColor = AquamorphicTheme.colors.background
                    )
                )
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
        ) {
            Column(Modifier.fillMaxWidth()) {
            OverviewHeader(
                actions = actions,
                rooted = rooted,
                versionLabel = "v${BuildConfig.VERSION_NAME}",
                refreshing = refreshingPane != null,
                onRefresh = {
                    triggerRefresh(
                        when {
                            backupOpen -> if (backupPart == "module") "mr" else "ab"
                            settingsOpen -> "settings"
                            searchOpen -> "search"
                            else -> tab
                        }
                    )
                },
                onOpenSettings = {
                    settingsOpen = true; backupOpen = false; searchOpen = false
                    visit("settings")
                },
                onOpenPremium = { premiumOpen = true }
            )
            // Sao lưu và khôi phục (v1.5.2): hàng tiêu đề + thanh chọn
            // Ứng dụng/Module cố định ngay dưới thẻ tên app trong cùng
            // header kính mờ này (ngoài vùng ghi backdrop, sàn glow
            // 30dp, heightOffsetLimit ghim 0 trong CouiGlowHeader);
            // headerHeight đo lại gồm cả hàng này nên topPadding cấp
            // cho pane là chiều cao thật, nội dung cuộn chui dưới cả
            // thẻ tên app lẫn hàng tiêu đề. Không pull to refresh ở
            // trang này, nút Làm mới ở thẻ tên app vẫn nạp lại.
            if (backupOpen) {
                BackupRestoreHeader(
                    part = backupPart,
                    onPartChange = { backupPart = it },
                    onBack = { backupOpen = false },
                )
            }
            }
        }
        }
        // Sheet Nguồn/Premium nằm trong CouiOverlayHost để nhánh COUI
        // dùng OverlayBottomSheet + blur vật liệu, ngoài vùng ghi
        // backdrop trang. Luôn composed + cờ show (Skill COUI mục
        // Dialogs and sheets): `if (show)` compose mới mỗi lần mở làm
        // sheet giật lúc trượt lên.
        PowerSheet(actions, show = powerOpen) { powerOpen = false }
        PremiumSheet(
            actions = actions,
            onOpenBackup = { openBackup(backupPart) },
            show = premiumOpen
        ) { premiumOpen = false }
        }
    }
}

