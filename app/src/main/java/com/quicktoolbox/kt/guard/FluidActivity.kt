package com.quicktoolbox.kt.guard

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.suqi8.coui.kmp.basic.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.ThemeMode
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.CustomizeTabContent
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingTabBar
import com.quicktoolbox.kt.guard.ui.components.CouiTabItem
import com.quicktoolbox.kt.guard.ui.icons.rounded.MusicNote
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.icons.rounded.GraphicEq
import com.quicktoolbox.kt.guard.ui.icons.rounded.Storage
import com.quicktoolbox.kt.ui.CouiPageTopBar
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import io.github.suqi8.coui.kmp.basic.SnackbarHost as CouiSnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState as CouiSnackbarHostState
import com.quicktoolbox.kt.guard.ui.i18n.LocalAppStrings
import com.quicktoolbox.kt.guard.ui.i18n.stringsFor
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.guard.viewmodel.MainViewModel
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import shop.terramoor.github.io.settings.ColorLyricBridge
import shop.terramoor.github.io.settings.XposedConnectionState

/**
 * Màn Lời bài hát Fluid Cloud riêng, cạnh OnePlus Guard trong bảng Premium.
 * Chỉ tách giao diện khỏi tab Tùy biến của Guard: lõi hook, prefs và phạm vi
 * LSPosed giữ nguyên, nội dung dùng lại CustomizeTabContent.
 */
class FluidActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                com.quicktoolbox.kt.UiPrefs.windowBackgroundColor(this)
            )
        )
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_OPEN,
                R.anim.qt_enter_from_right,
                R.anim.qt_exit_to_left
            )
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.qt_enter_from_left,
                R.anim.qt_exit_to_right
            )
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val lyricsState by ColorLyricBridge.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (state.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
            }

            SideEffect {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            CompositionLocalProvider(
                LocalAppStrings provides stringsFor(state.language),
                LocalOverscrollConfiguration provides null
            ) {
                OneplusGuardTheme(
                    darkTheme = useDarkTheme,
                    amoledDark = state.themeMode == ThemeMode.AMOLED,
                    themeMode = when (state.themeMode) {
                        ThemeMode.SYSTEM -> "auto"
                        ThemeMode.LIGHT -> "light"
                        ThemeMode.DARK -> "dark"
                        ThemeMode.AMOLED -> "amoled"
                    },
                    // Kiểu tối COUI theo lựa chọn chung UiPrefs dark_style.
                    darkStyleChoice = com.quicktoolbox.kt.UiPrefs.darkStyle(applicationContext)
                ) {
                    val colors = AquamorphicTheme.colors
                    val couiSnackbarHostState = remember { CouiSnackbarHostState() }
                    val backdrop = rememberCouiBackdrop()
                    // Kính mờ đầu trang (v1.4.0): header phủ trên nội dung.
                    val headerScrollBehavior = COUIScrollBehavior()
                    // v1.7.8: trạng thái tab 4 mục (Lời bài / Hiển thị /
                    // Hiệu ứng / Nguồn) — thanh tab đã xuống bottomBar
                    // của Scaffold nên state ở đây; CustomizeTabContent
                    // chỉ nhận sectionPagerState để vẽ pager nội dung.
                    var activeSection by rememberSaveable { mutableIntStateOf(0) } // 0=Lời bài, 1=Hiển thị, 2=Hiệu ứng, 3=Nguồn
                    // Chuyển mục con theo Skill COUI như Coogle/app chính:
                    // HorizontalPager gốc foundation (ấn tab
                    // animateScrollToPage, vuốt theo ngón tay, snap 0.07
                    // như Coogle). beyondViewportPageCount = 3 giữ cả 4
                    // mục composed nên cuộn/trạng thái từng mục không mất.
                    val sectionPagerState = rememberPagerState(
                        initialPage = activeSection,
                        pageCount = { 4 }
                    )
                    val sectionPagerScope = rememberCoroutineScope()
                    LaunchedEffect(activeSection) {
                        if (sectionPagerState.settledPage != activeSection &&
                            !sectionPagerState.isScrollInProgress
                        ) {
                            sectionPagerState.animateScrollToPage(activeSection)
                        }
                    }
                    LaunchedEffect(sectionPagerState) {
                        snapshotFlow { sectionPagerState.settledPage }.collect { page ->
                            if (activeSection != page) activeSection = page
                        }
                    }
                    // Icon tab sáng ổn định như Guard (v1.6.9): bỏ công thức
                    // currentPage ± 1 theo dấu lệch gây nhảy loạn khi qua nửa trang.
                    // Vuốt tay icon theo currentPage (đổi một lần qua nửa trang);
                    // ấn tab activeSection là đích ngay nên icon sáng đích ngay.
                    val displaySection =
                        if (sectionPagerState.isScrollInProgress &&
                            activeSection == sectionPagerState.settledPage
                        ) {
                            sectionPagerState.currentPage
                        } else {
                            activeSection
                        }
                    LaunchedEffect(state.snackbarMessage) {
                        val msg = state.snackbarMessage
                        if (!msg.isNullOrBlank()) {
                            couiSnackbarHostState.showSnackbar(msg)
                            viewModel.clearSnackbar()
                        }
                    }
                    CouiOverlayHost(backdrop = backdrop) {
                    Box(Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = colors.background,
                        // v1.7.8: đầu trang chuẩn COUI (tiêu đề lớn thu gọn
                        // như ColorTweaks/Coogle/FCMfix) thay header cố định
                        // CouiGlowHeader; thanh tab 4 mục xuống cuối trang.
                        topBar = {
                            CouiPageTopBar(
                                title = "Lời bài hát Fluid Cloud",
                                scrollBehavior = headerScrollBehavior,
                                backdrop = backdrop,
                                onBack = { backToMain() },
                            )
                        },
                        bottomBar = {
                            CouiFloatingTabBar(
                                items = listOf(
                                    CouiTabItem("Lời bài", Icons.Rounded.MusicNote),
                                    CouiTabItem("Hiển thị", Icons.Rounded.Tune),
                                    CouiTabItem("Hiệu ứng", Icons.Rounded.GraphicEq),
                                    CouiTabItem("Nguồn", Icons.Rounded.Storage),
                                ),
                                selectedIndex = displaySection,
                                onSelect = { index ->
                                    activeSection = index
                                    sectionPagerScope.launch {
                                        sectionPagerState.animateScrollToPage(index)
                                    }
                                },
                                backdrop = backdrop,
                            )
                        },
                        snackbarHost = {
                            Box(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
                                CouiSnackbarHost(state = couiSnackbarHostState)
                            }
                        },
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(headerScrollBehavior.nestedScrollConnection)
                                .couiRecord(backdrop)
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = innerPadding.calculateTopPadding() + 12.dp,
                                    bottom = innerPadding.calculateBottomPadding() + 8.dp
                                )
                                .navigationBarsPadding()
                        ) {
                            // LSPosed chưa READY: các tùy chọn trong
                            // CustomizeTabContent đã xám theo connection
                            // (!= READY), chỉ hiện thêm ghi chú khởi động
                            // lại ở đầu màn. Lúc đang CHECKING thì chưa
                            // hiện để khỏi chớp ghi chú trong ~1 giây đầu.
                            if (lyricsState.connection != XposedConnectionState.READY &&
                                lyricsState.connection != XposedConnectionState.CHECKING) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.cardSurface)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    CouiText(
                                        text = stringResource(R.string.prefs_readonly_reboot),
                                        fontSize = 13.sp,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            // Nhóm `capsule` vừa nhập từ file sao lưu:
                            // công tắc đã hiện đúng giá trị mới nhưng xám đi
                            // vì hook trong SystemUI chưa đọc lại — cần khởi
                            // động lại máy mới có tác dụng (cờ PendingReboot
                            // tự xoá khi BOOT_COMPLETED).
                            if (lyricsState.pendingReboot) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.cardSurface)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                                        CouiText(
                                            text = stringResource(R.string.pending_reboot_title),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                        )
                                        CouiText(
                                            text = stringResource(R.string.pending_reboot_notice),
                                            fontSize = 13.sp,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                            }
                            CustomizeTabContent(
                                language = state.language,
                                isRooted = state.deviceInfo.isRooted,
                                lyricsState = lyricsState,
                                onRefreshLspStatus = { ColorLyricBridge.refresh() },
                                onRestartSystemUi = { viewModel.restartSystemUi() },
                                onResetLyricsDefaults = {
                                    // Ghi prefs lỗi/chưa sẵn sàng phải báo thật,
                                    // không báo thành công giả. Commit bất đồng
                                    // bộ trong bridge không trả kết quả nên chỉ
                                    // kiểm được trạng thái kết nối trước khi ghi.
                                    if (lyricsState.connection !=
                                        shop.terramoor.github.io.settings.XposedConnectionState.READY
                                    ) {
                                        viewModel.showSnackbar(
                                            if (state.language == AppLanguage.VI)
                                                "Chưa lưu được: LSPosed chưa sẵn sàng, kiểm tra phạm vi Fluid Cloud rồi thử lại."
                                            else
                                                "Not saved: LSPosed is not ready, check the Fluid Cloud scope and try again."
                                        )
                                    } else {
                                        ColorLyricBridge.resetDefaults()
                                        viewModel.showSnackbar(
                                            if (state.language == AppLanguage.VI) "Đã khôi phục cài đặt lời bài hát mặc định."
                                            else "Reset Fluid Cloud Lyrics settings to default."
                                        )
                                    }
                                },
                                onShowMessage = { msg -> viewModel.showSnackbar(msg) },
                                modifier = Modifier.weight(1f),
                                backdrop = null,
                                sectionPagerState = sectionPagerState
                            )
                        }
                    }
                    }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadSharedUi()
        // Mở lại màn sau khi nhập cấu hình: đọc lại remote prefs mới từ
        // daemon (ColorLyricBridge.refresh lấy instance RemotePreferences
        // mới — instance cũ là snapshot, vẫn giữ giá trị trước khi nhập).
        ColorLyricBridge.refresh()
    }

    /** v1.7.7: nút trở về đầu trang module — mở thẳng app chính rồi đóng Fluid. */
    private fun backToMain() {
        val intent = Intent(this, com.quicktoolbox.kt.ComposeMainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        startActivity(intent)
        finishWithQtTransition()
    }

    private fun finishWithQtTransition() {
        finish()
        GuardActivity.applyQtCloseTransition(this)
    }
}
