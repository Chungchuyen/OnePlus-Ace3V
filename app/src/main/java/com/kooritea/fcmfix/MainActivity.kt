package com.kooritea.fcmfix

import android.app.Activity
import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kooritea.fcmfix.ui.FcmFixApp
import com.kooritea.fcmfix.ui.data.AppLanguage
import com.kooritea.fcmfix.ui.theme.FcmFixTheme
import com.kooritea.fcmfix.util.IceboxUtils
import com.quicktoolbox.kt.UiPrefs

class MainActivity : ComponentActivity() {
    // Cài đặt giao diện dùng chung với app chính + Guard (UiPrefs): chủ đề/kiểu/accent.
    private var uiSnapshot by mutableStateOf<UiPrefs.Snapshot?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        reloadSharedUi()
        // Đối chiếu file ui_* một lần như Guard (sửa từ WebUI module/bản cũ), chạy nền.
        Thread {
            UiPrefs.syncWithRootFiles(applicationContext)
            runOnUiThread { reloadSharedUi() }
        }.start()
        // Quick Toolbox: hiệu ứng trượt/mờ cùng app chính khi mở/đóng màn FCMfix.
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_OPEN,
                com.quicktoolbox.kt.R.anim.qt_enter_from_right,
                com.quicktoolbox.kt.R.anim.qt_exit_to_left
            )
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                com.quicktoolbox.kt.R.anim.qt_enter_from_left,
                com.quicktoolbox.kt.R.anim.qt_exit_to_right
            )
        }
        // Back ở màn gốc: hệ thống finish, hiệu ứng đóng đã đăng ký ở trên.
        // Hoãn xin quyền IceBox sau khung hình đầu để mở màn nhanh hơn.
        window.decorView.post { requestIceBoxPermission() }
        setContent {
            val snapshot = uiSnapshot
            val theme = snapshot?.get("theme") ?: "auto"
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (theme) {
                "light" -> false
                "dark", "amoled" -> true
                else -> systemDark
            }
            SideEffect {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            FcmFixTheme(
                darkTheme = darkTheme,
                amoledDark = theme == "amoled",
                uiStyle = snapshot?.get("style") ?: "m3",
                accent = snapshot?.get("accent") ?: ""
            ) {
                FcmFixApp(viewModel())
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // App chính/Guard có thể vừa đổi chủ đề/accent/kiểu trong lúc FCMfix ở nền.
        reloadSharedUi()
    }

    private fun reloadSharedUi() {
        uiSnapshot = UiPrefs.read(this)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(UiPrefs.windowBackgroundColor(this))
        )
    }


    /** Ice Box's SDK permission (wake apps frozen by Ice Box); ignored when Ice Box is not installed. */
    private fun requestIceBoxPermission() {
        try {
            if (checkSelfPermission(IceboxUtils.SDK_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(IceboxUtils.SDK_PERMISSION), IceboxUtils.REQUEST_CODE)
            }
        } catch (ignored: Throwable) {
        }
    }
}
