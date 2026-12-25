package com.quicktoolbox.kt.guard

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.ThemeMode
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingScrim
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.CustomizeTabContent
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import io.github.suqi8.coui.kmp.basic.SnackbarHost as CouiSnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState as CouiSnackbarHostState
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.i18n.LocalAppStrings
import com.quicktoolbox.kt.guard.ui.i18n.stringsFor
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.guard.viewmodel.MainViewModel
import shop.terramoor.github.io.settings.ColorLyricBridge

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
                    uiStyle = state.uiStyle,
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
                    val snackbarHostState = remember { SnackbarHostState() }
                    val couiSnackbarHostState = remember { CouiSnackbarHostState() }
                    val backdrop = rememberCouiBackdrop()
                    // Kính mờ đầu trang (v1.4.0): header phủ trên nội dung.
                    val headerScrollBehavior = COUIScrollBehavior()
                    val density = LocalDensity.current
                    var headerHeight by remember { mutableStateOf(84.dp) }
                    LaunchedEffect(state.snackbarMessage, colors.isCoui) {
                        val msg = state.snackbarMessage
                        if (!msg.isNullOrBlank()) {
                            if (colors.isCoui) couiSnackbarHostState.showSnackbar(msg)
                            else snackbarHostState.showSnackbar(msg)
                            viewModel.clearSnackbar()
                        }
                    }
                    CouiOverlayHost(backdrop = backdrop) {
                    Box(Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = colors.background,
                        snackbarHost = {
                            if (colors.isCoui) {
                                Box(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
                                    CouiSnackbarHost(state = couiSnackbarHostState)
                                }
                            } else {
                                SnackbarHost(
                                    hostState = snackbarHostState,
                                    modifier = Modifier.navigationBarsPadding()
                                )
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(headerScrollBehavior.nestedScrollConnection)
                                .couiRecord(backdrop)
                                .padding(start = 16.dp, end = 16.dp, top = headerHeight + 6.dp, bottom = 16.dp)
                                .navigationBarsPadding()
                        ) {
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
                                modifier = Modifier.fillMaxSize(),
                                backdrop = null
                            )
                            CouiFloatingScrim(Modifier.align(Alignment.BottomCenter))
                        }
                    }
                    CouiGlowHeader(
                        backdrop = if (colors.isCoui) backdrop else null,
                        scrollBehavior = headerScrollBehavior,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                    ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (colors.isCoui) Modifier
                                        else Modifier.background(colors.background)
                                    )
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (colors.isCoui) colors.cardSurface else androidx.compose.ui.graphics.Color.Transparent,
                                    border = if (colors.isCoui) {
                                        BorderStroke(1.dp, colors.cardBorder)
                                    } else null,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { finishWithQtTransition() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Quay lại",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Lời bài hát Fluid Cloud",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.2).sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.weight(1f))
                                HomeToMainButton(tint = colors.textPrimary)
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
    }

    private fun finishWithQtTransition() {
        finish()
        GuardActivity.applyQtCloseTransition(this)
    }
}
