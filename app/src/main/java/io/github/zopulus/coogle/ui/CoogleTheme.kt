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
import io.github.suqi8.coui.kmp.theme.lightColorScheme

internal val LocalUiStyle = staticCompositionLocalOf { UiStyle.default }

/**
 * Quick Toolbox: đồng bộ chủ đề/accent với app chính qua UiPrefs (sharedTheme:
 * auto|light|dark|amoled, sharedAccent: hex 6 ký tự hoặc ""), nhưng GIỮ thẻ/nút
 * COUI gốc — chỉ map accent + nền (AMOLED đen tuyền, thẻ nâng nhẹ), đúng chốt
 * v1.8.4 cho ColorTweaks (xem RULES.md mục 4). Kiểu giao diện COUI/Material
 * cũng theo UiPrefs style, đổi trong Coogle sẽ ghi ngược lại UiPrefs.
 */
@Composable
fun CoogleTheme(
    style: UiStyle,
    sharedTheme: String = "auto",
    sharedAccent: String = "",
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
    val accent = remember(sharedAccent) {
        sharedAccent.takeIf { it.length == 6 }
            ?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    }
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
            val darkStyleChoice = remember(sharedTheme, accent, style) {
                com.quicktoolbox.kt.UiPrefs.darkStyle(context)
            }
            val controller = remember(sharedTheme, accent, style, darkStyleChoice) {
                ThemeController(
                    colorSchemeMode = when (sharedTheme) {
                        "light" -> ColorSchemeMode.Light
                        "dark", "amoled" -> ColorSchemeMode.Dark
                        else -> ColorSchemeMode.System
                    },
                    lightColors = if (accent != null) lightColorScheme(primary = accent)
                        else lightColorScheme(),
                    darkColors = darkColorScheme(
                        primary = accent ?: Color(0xFF1A8CFF),
                        background = if (amoled) Color.Black else Color(0xFF0F1012),
                        card = if (amoled) Color(0x24FFFFFF) else Color(0x1AFFFFFF),
                        cardBackground = if (amoled) Color(0x24FFFFFF) else Color(0x1AFFFFFF),
                        secondaryContainer = if (amoled) Color(0x2EFFFFFF) else Color(0x26FFFFFF),
                    ),
                    darkStyle = com.quicktoolbox.kt.guard.ui.theme.couiDarkStyle(
                        darkStyleChoice, amoled
                    ),
                )
            }
            COUITheme(controller, content = content)
        } else {
            val base = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            MaterialExpressiveTheme(
                colorScheme = base.copy(
                    primary = accent ?: base.primary,
                    background = if (amoled) Color.Black else base.background,
                    surface = if (amoled) Color.Black else base.surface,
                ),
                motionScheme = MotionScheme.expressive(),
                content = content
            )
        }
    }
}
