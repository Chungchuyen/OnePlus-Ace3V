package com.quicktoolbox.kt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.ui.icons.rounded.Bolt
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.guard.ui.theme.mainTabBarGlass
import com.quicktoolbox.kt.guard.ui.theme.rememberMainTabBackdrop
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarScrim
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingTabBar
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.quicktoolbox.kt.guard.ui.components.CouiTabItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.Home
import io.github.suqi8.coui.kmp.icon.extended.Layers
import io.github.suqi8.coui.kmp.icon.extended.Search
import com.quicktoolbox.kt.ui.AppsTabScreen
import com.quicktoolbox.kt.ui.FavoritesRecentsCard
import com.quicktoolbox.kt.ui.GlobalSearchSection
import com.quicktoolbox.kt.ui.ModuleTabScreen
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

/**
 * App chính OnePlus Ace3V: Compose 100%, không WebView/Bridge/webroot.
 * Toàn bộ tab Tổng quan/Mạng/Ứng dụng/Module/Premium + Cài đặt native.
 * Không có tab Hệ thống (Nguyễn chốt bỏ hẳn 24/12/2026): các chức năng
 * nhà phát triển/ADB/SystemUI/Launcher chỉ giữ ở ô Cài đặt nhanh (Tiles).
 * Ngoại lệ WebView duy nhất trong APK là đăng nhập Facebook (trang web thật).
 */
class ComposeMainActivity : ComponentActivity() {

    private var uiTick by mutableIntStateOf(0)
    private val actions by lazy { NativeActions(this) { uiTick++ } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(UiPrefs.windowBackgroundColor(this))
        )
        enableEdgeToEdge()
        actions.startScriptInstall()
        actions.handleIntent(intent)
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
                MainShell(actions) { uiTick++ }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        actions.handleIntent(intent)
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

private val TABS = listOf(
    TabDef("home", "Tổng quan", Icons.Filled.Home),
    TabDef("net", "Mạng", Icons.Filled.Search),
    TabDef("ab", "Ứng dụng", Icons.Filled.Star),
    TabDef("mr", "Module", Icons.Rounded.Bolt),
    TabDef("premium", "Premium", Icons.Filled.Star)
)

@Composable
private fun MainShell(actions: NativeActions, onUiPrefsChanged: () -> Unit) {
    // Điều hướng giữ qua process death (xoay máy đã có configChanges, nhưng
    // process bị giết khi picker/sheet đang mở thì remember thường mất hết).
    var tab by rememberSaveable { mutableStateOf("home") }
    // Tab đã lưu từ bản cũ (vd "sys" của v1.3.4, tab Hệ thống đã bỏ hẳn
    // ở v1.3.5) không còn trong TABS thì về Tổng quan, không trắng màn.
    LaunchedEffect(tab) {
        if (TABS.none { it.key == tab }) tab = "home"
    }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var powerOpen by rememberSaveable { mutableStateOf(false) }
    var premiumOpen by rememberSaveable { mutableStateOf(false) }
    var companionsNonce by rememberSaveable { mutableIntStateOf(0) }
    // Làm mới chỉ nạp lại tab đang hiện, không chạy lệnh root ở mọi pane ẩn.
    var refreshKeys by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    fun refreshKeyFor(key: String): Int = refreshKeys[key] ?: 0
    fun refreshPane(key: String) { refreshKeys = refreshKeys + (key to refreshKeyFor(key) + 1) }
    fun refreshAllPanes() {
        refreshKeys = listOf("home", "net", "ab", "mr")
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
    // kiếm lẫn tab Ứng dụng thấy cùng trạng thái thật ngay từ đầu.
    var extSw by rememberSaveable { mutableStateOf(true) }
    var sysSw by rememberSaveable { mutableStateOf(false) }
    val favState = rememberFavoritesRecentsState()
    // Tab đã mở được giữ trong composition (ẩn đi) để chuyển tab không dựng
    // lại, không nạp lại dữ liệu root, giữ nguyên cuộn/trạng thái.
    var visited by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf(setOf("home")) }
    fun visit(key: String) { if (key !in visited) visited = visited + key }
    fun openTab(t: String) {
        if (t == "premium") { premiumOpen = true; return }
        tab = if (TABS.any { it.key == t }) t else "home"
        settingsOpen = false
        visit(tab)
    }

    fun showLog(filter: String) {
        tab = "home"; settingsOpen = false
        logFilter = filter; logTick++
    }
    val nav = SearchNavCallbacks(
        onOpenTab = { t -> openTab(t) },
        onOpenAppBackup = { mode ->
            appModeRequest = if (mode == "rs") "rs" else "bk"
            appModeNonce++
            openTab("ab")
        },
        onOpenModuleBackup = { mode ->
            moduleModeRequest = if (mode == "rs") "rs" else "bk"
            moduleModeNonce++
            openTab("mr")
        },
        onOpenFirewall = { firewallNonce++; openTab("net") },
        onOpenLog = { showLog(it) },
        onOpenSettings = { settingsOpen = true; visit("settings") },
        onOpenPower = { powerOpen = true },
        onOpenCompanions = { settingsOpen = true; visit("settings"); companionsNonce++ }
    )

    // Back: đóng Cài đặt trước, rồi về Tổng quan, cuối cùng mới thoát app.
    // (Pane Chặn mạng có BackHandler riêng khi đang hiện, chạy trước handler này.)
    BackHandler(enabled = settingsOpen || tab != "home") {
        if (settingsOpen) settingsOpen = false else tab = "home"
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
    Scaffold(
        bottomBar = {
            // Thanh tab dưới giống Coogle khi kiểu COUI (FloatingNavigationBar
            // gốc); M3 giữ NavigationBar. Không có nút Cài đặt ở thanh tab:
            // chỉ một nút Cài đặt phía trên (OverviewHeader).
            val idx = TABS.indexOfFirst { it.key == tab }.coerceAtLeast(0)
            if (isCoui) {
                // Slot bottomBar nằm ngoài bản ghi trang nên được cấp
                // LocalMaterialBackdrop đúng scaffold Skill; riêng thanh
                // tab vẫn gắn backdrop trực tiếp qua backgroundModifier
                // (đường đã chứng minh trên máy thật từ v1.1.8) và tự tắt
                // provider bên trong để không blur hai lớp. Không cộng
                // navigationBarsPadding ở đây: FloatingNavigationBar tự
                // cách thanh điều hướng hệ thống 8dp (bottomInsets 2.3),
                // cộng thêm sẽ đội khoảng đáy hai lần.
                CompositionLocalProvider(
                    LocalPageBackdrop provides tabBackdrop,
                    LocalMaterialBackdrop provides materialBackdrop
                ) {
                CouiFloatingTabBar(
                    items = listOf(
                        CouiTabItem("Tổng quan", COUIIcons.Home),
                        CouiTabItem("Mạng", COUIIcons.Search),
                        CouiTabItem("Ứng dụng", COUIIcons.GridView),
                        CouiTabItem("Module", Icons.Rounded.Bolt),
                        CouiTabItem("Premium", Icons.Filled.Star)
                    ),
                    selectedIndex = if (settingsOpen) -1 else idx,
                    onSelect = { i -> if (TABS[i].key == "premium") premiumOpen = true else { tab = TABS[i].key; settingsOpen = false; visit(tab) } },
                    backdrop = tabBackdrop
                )
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp)
                ) {
                    // Nhánh M3: NavigationBar không đọc LocalMaterialBackdrop
                    // nên blur bằng textureBlur như IosGlass.kt v1.1.6 (đã
                    // pass build #33), containerColor trong suốt.
                    NavigationBar(
                        modifier = Modifier.fillMaxWidth().height(64.dp)
                            .mainTabBarGlass(tabBackdrop, RoundedCornerShape(28.dp)),
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp
                    ) {
                        val aqua = AquamorphicTheme.colors
                        TABS.forEach { t ->
                            val selected = !settingsOpen && tab == t.key
                            NavigationBarItem(
                                selected = selected,
                                onClick = { if (t.key == "premium") premiumOpen = true else { tab = t.key; settingsOpen = false; visit(t.key) } },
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
        Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .nestedScroll(headerScrollBehavior.nestedScrollConnection)
                .then(if (tabBackdrop != null) Modifier.layerBackdrop(tabBackdrop) else Modifier)
                .swipeTabs(canSwipe = { dir -> !settingsOpen && idx + dir in TABS.indices && TABS[idx + dir].key != "premium" }) { dir ->
                    tab = TABS[idx + dir].key; visit(tab)
                }
        ) {
            val activeKey = if (settingsOpen) "settings" else tab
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
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = headerHeight + 16.dp, bottom = 16.dp),
                    // Nhịp thẻ 16/16 theo COUI 17 (lề trang 16dp, thẻ cách
                    // nhau 16dp).
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    GlobalSearchSection(
                        nav, favState,
                        localToggles = mapOf("extSw" to extSw, "sysSw" to sysSw),
                        onLocalToggle = { key, value ->
                            if (key == "extSw") extSw = value else if (key == "sysSw") sysSw = value
                        }
                    )
                    FavoritesRecentsCard(nav, favState)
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
            Pane("net") {
                NetworkTabScreen(
                    Modifier.fillMaxSize(), refreshKeyFor("net"),
                    onShowLog = { showLog(it) }, bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    active = activeKey == "net", firewallNonce = firewallNonce
                )
            }
            Pane("ab") {
                AppsTabScreen(
                    Modifier.fillMaxSize(), refreshKeyFor("ab"),
                    onShowLog = { showLog(it) }, bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    modeRequest = appModeRequest, modeNonce = appModeNonce,
                    extOn = extSw, sysOn = sysSw,
                    onExtChange = { extSw = it }, onSysChange = { sysSw = it }
                )
            }
            Pane("mr") {
                ModuleTabScreen(
                    Modifier.fillMaxSize(), refreshKeyFor("mr"),
                    onShowLog = { showLog(it) }, bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    modeRequest = moduleModeRequest, modeNonce = moduleModeNonce
                )
            }
            Pane("settings") {
                SettingsScreen(
                    modifier = Modifier.fillMaxSize(),
                    bottomPadding = bottomInset + 16.dp,
                    topPadding = headerHeight,
                    active = settingsOpen,
                    companionsNonce = companionsNonce,
                    favoritesState = favState,
                    onUiPrefsChanged = onUiPrefsChanged,
                    onConfigImported = { favState.reload(); refreshAllPanes(); onUiPrefsChanged() },
                    onScriptsUpdated = { refreshAllPanes() }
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
        // Header phủ trên nội dung, NGOÀI vùng ghi backdrop để glow lấy
        // mẫu nội dung cuộn qua dưới nó; nhánh M3 giữ nền đặc như cũ.
        CouiGlowHeader(
            backdrop = if (isCoui) tabBackdrop else null,
            scrollBehavior = headerScrollBehavior,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(
                    if (isCoui) Modifier
                    else Modifier.background(AquamorphicTheme.colors.background)
                )
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
        ) {
            OverviewHeader(
                actions = actions,
                rooted = rooted,
                versionLabel = "v${BuildConfig.VERSION_NAME}",
                onRefresh = { refreshPane(if (settingsOpen) "home" else tab) },
                onOpenSettings = { settingsOpen = true; visit("settings") }
            )
        }
        }
    }
    if (powerOpen) PowerSheet(actions) { powerOpen = false }
    if (premiumOpen) PremiumSheet(actions) { premiumOpen = false }
}

