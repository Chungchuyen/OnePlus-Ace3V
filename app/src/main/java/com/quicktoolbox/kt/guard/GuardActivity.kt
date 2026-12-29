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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.data.ThemeMode
import com.quicktoolbox.kt.guard.ui.MainScreen
import com.quicktoolbox.kt.guard.ui.i18n.LocalAppStrings
import com.quicktoolbox.kt.guard.ui.i18n.stringsFor
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.guard.viewmodel.MainViewModel

class GuardActivity : ComponentActivity() {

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
            // Android 14+: đăng ký hiệu ứng mở/đóng ngay trong onCreate của màn đích.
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

        // Back ở màn gốc: hệ thống finish, hiệu ứng đóng đã đăng ký ở trên.
        // Trang con/sheet tự nhận back qua BackHandler trong Compose.

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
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

            // Tắt hiệu ứng kéo giãn khi cuộn quá mép (stretch overscroll) — gây giật khi chạm đầu/cuối trang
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
                    MainScreen(
                        viewModel = viewModel,
                        // v1.7.7 (đồng bộ đầu trang Premium): nút trở về
                        // mở thẳng app chính rồi đóng Guard — như nút
                        // Home cũ — để về đúng danh sách Premium dù
                        // Guard mở từ ô cài đặt nhanh hay tìm kiếm.
                        onBackToMain = {
                            val intent = Intent(
                                this, com.quicktoolbox.kt.ComposeMainActivity::class.java
                            ).addFlags(
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                            startActivity(intent)
                            finishWithQtTransition()
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // App chính có thể vừa đổi chủ đề/accent/ngôn ngữ trong lúc Guard ở nền.
        viewModel.reloadSharedUi()
    }

    /** Đóng Guard, trượt sang phải + mờ dần; app chính trượt nhẹ từ trái vào. */
    fun finishWithQtTransition() {
        finish()
        applyQtCloseTransition(this)
    }

    companion object {

        /** Hiệu ứng mở Guard (app chính trượt sang trái, Guard trượt từ phải vào). */
        fun applyQtOpenTransition(activity: Activity) {
            // Android 14+ đã đăng ký trong onCreate của GuardActivity.
            if (Build.VERSION.SDK_INT < 34) {
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(R.anim.qt_enter_from_right, R.anim.qt_exit_to_left)
            }
        }

        /** Hiệu ứng đóng Guard (ngược lại hiệu ứng mở). */
        fun applyQtCloseTransition(activity: Activity) {
            if (Build.VERSION.SDK_INT < 34) {
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(R.anim.qt_enter_from_left, R.anim.qt_exit_to_right)
            }
        }
    }
}
