package com.kooritea.fcmfix.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import com.kooritea.fcmfix.util.SelfCheck.EventKind
import com.kooritea.fcmfix.util.SelfCheck.Level
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme

/** Check results keep their meaning under any theme, so they use the shared status colours. */
@Immutable
data class StatusColors(val ok: Color, val warn: Color, val fail: Color, val neutral: Color)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(Color(0xFF15803D), Color(0xFFB45309), Color(0xFFB91C1C), Color(0xFF64748B))
}

/**
 * Quick Toolbox: giao diện FCMfix dùng CHUNG bảng màu/hình dạng/phông chữ với app
 * chính và OnePlus Guard (chủ đề sáng/tối/AMOLED × kiểu M3/COUI × accent, đọc từ
 * UiPrefs ở MainActivity) thay cho dynamic color/indigo gốc của upstream.
 */
@Composable
fun FcmFixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    uiStyle: String = "m3",
    accent: String = "",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Kiểu tối COUI theo lựa chọn chung UiPrefs dark_style (lát A); đọc lại
    // khi chủ đề/kiểu/accent đổi (màn chính đổi rồi quay lại FCMfix).
    val darkStyleChoice = remember(darkTheme, amoledDark, uiStyle, accent) {
        com.quicktoolbox.kt.UiPrefs.darkStyle(context)
    }
    OneplusGuardTheme(
        darkTheme = darkTheme,
        amoledDark = amoledDark,
        uiStyle = uiStyle,
        accent = accent,
        darkStyleChoice = darkStyleChoice
    ) {
        val colors = AquamorphicTheme.colors
        CompositionLocalProvider(
            LocalStatusColors provides StatusColors(
                ok = colors.success,
                warn = colors.warning,
                fail = colors.danger,
                neutral = colors.textSecondary
            ),
            content = content
        )
    }
}

@Composable
fun levelColor(level: Level): Color {
    val colors = LocalStatusColors.current
    return when (level) {
        Level.OK -> colors.ok
        Level.WARN -> colors.warn
        Level.FAIL -> colors.fail
        else -> colors.neutral
    }
}

@Composable
fun eventColor(kind: EventKind?): Color {
    val colors = LocalStatusColors.current
    return when (kind) {
        EventKind.FCM_UP -> colors.ok
        EventKind.FCM_RECONNECT -> colors.warn
        EventKind.FCM_DOWN -> colors.fail
        EventKind.NETWORK -> AquamorphicTheme.colors.primary
        EventKind.PUSH -> colors.ok
        else -> colors.neutral
    }
}
