// Material component conventions follow tiann/KernelSU (GPL-3.0); see NOTICE.txt.
package io.github.zopulus.coogle.ui

import android.app.Activity
import android.view.WindowInsetsController
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.darkColorScheme

internal val LocalUiStyle = staticCompositionLocalOf { UiStyle.default }

/**
 * Đồng bộ chủ đề với app chính qua UiPrefs (sharedTheme:
 * auto|light|dark|amoled), GIỮ thẻ/nút COUI gốc. Màu cố định của thư viện họ System/Light/Dark không Monet
 * (v1.4.1: nền/thẻ trung tính như app mẫu COUI, không ám theo hình nền);
 * AMOLED ép nền đen tuyền, thẻ nâng nhẹ. Kiểu giao diện COUI/Material
 * cũng theo UiPrefs style, đổi trong Coogle sẽ ghi ngược lại UiPrefs.
 */
@Composable
fun CoogleTheme(
    style: UiStyle,
    sharedTheme: String = "auto",
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = when (sharedTheme) {
        "light" -> false
        "dark", "amoled" -> true
        else -> systemDark
    }
    val amoled = sharedTheme == "amoled"
    LaunchedEffect(dark, amoled, style) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val bg = when {
            amoled -> 0xFF000000.toInt()
            dark -> -0xededee
            else -> -0xa0908
        }
        activity.window.setBackgroundDrawable(bg.toDrawable())
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        activity.window.insetsController?.setSystemBarsAppearance(if (dark) 0 else mask, mask)
    }
    CompositionLocalProvider(LocalUiStyle provides style) {
        if (style.isCouiLike) {
            // Kiểu tối COUI theo lựa chọn chung UiPrefs dark_style (lát A);
            // AMOLED ép Enhanced để nền đen tuyền không bị nâng sáng.
            val darkStyleChoice = remember(sharedTheme, style) {
                com.quicktoolbox.kt.UiPrefs.darkStyle(context)
            }
            val controller = remember(sharedTheme, style, darkStyleChoice) {
                val mode = when (sharedTheme) {
                    "light" -> ColorSchemeMode.Light
                    "dark", "amoled" -> ColorSchemeMode.Dark
                    else -> ColorSchemeMode.System
                }
                val darkStyle = com.quicktoolbox.kt.guard.ui.theme.couiDarkStyle(
                    darkStyleChoice, amoled
                )
                if (amoled) {
                    ThemeController(
                        colorSchemeMode = mode,
                        darkColors = darkColorScheme(
                            background = Color.Black,
                            backgroundWithCard = Color.Black,
                            card = Color(0x24FFFFFF),
                            cardBackground = Color(0x24FFFFFF),
                            secondaryContainer = Color(0x2EFFFFFF),
                        ),
                        darkStyle = darkStyle,
                    )
                } else {
                    ThemeController(
                        colorSchemeMode = mode,
                        darkStyle = darkStyle,
                    )
                }
            }
            COUITheme(controller) {
                com.quicktoolbox.kt.guard.ui.theme.SharedCouiThemeBridge(
                    amoledDark = amoled,
                    content = content
                )
            }
        } else {
            val base = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            MaterialExpressiveTheme(
                colorScheme = base.copy(
                    background = if (amoled) Color.Black else base.background,
                    surface = if (amoled) Color.Black else base.surface,
                ),
                motionScheme = MotionScheme.expressive(),
            ) {
                com.quicktoolbox.kt.guard.ui.theme.ProvideAquamorphicM3(
                    darkTheme = dark,
                    amoledDark = amoled,
                    content = content
                )
            }
        }
    }
}
