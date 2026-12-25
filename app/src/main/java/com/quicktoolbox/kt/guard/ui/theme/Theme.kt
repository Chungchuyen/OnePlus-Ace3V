package com.quicktoolbox.kt.guard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.darkColorScheme as couiDarkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme as couiLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bảng màu + hình dạng của Guard, dựng từ CÙNG bộ biến với app chính (style.css):
 * chủ đề (sáng/tối/AMOLED) × kiểu giao diện (m3/coui; giá trị cũ "apple" coi như coui) × màu accent người dùng chọn.
 * Không còn màu xanh cố định: accent rỗng thì dùng màu mặc định của kiểu giao diện,
 * accent có giá trị thì trộn màu đúng công thức color-mix trong style.css.
 */
@Immutable
data class AquamorphicColors(
    val background: Color,
    val cardSurface: Color,
    val secondarySurface: Color,
    val cardBorder: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val navSurface: Color,
    val highlightBorder: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val terminalBg: Color,
    /** true = họ kính nổi COUI, false = Material 3 — như data-ui của app chính. */
    val isCoui: Boolean,
    /** Độ bo góc thẻ / ô trong / bottom sheet + khoảng cách thẻ, theo --r của app chính. */
    val cardRadius: Dp,
    val innerRadius: Dp,
    val sheetRadius: Dp,
    val cardSpacing: Dp
)

private fun hex(v: Long) = Color(v)

/** Trộn màu như color-mix(in srgb, a p%, b) trong style.css. */
private fun mix(a: Color, percentA: Float, b: Color): Color = lerp(b, a, percentA / 100f)

private fun parseAccent(accent: String): Color? {
    val v = accent.trim().lowercase()
    if (!Regex("^[0-9a-f]{6}$").matches(v)) return null
    return Color(0xFF000000L or v.toLong(16))
}

internal fun buildColors(darkTheme: Boolean, amoledDark: Boolean, style: String, accent: String): AquamorphicColors {
    val coui = style == "coui" || style == "apple" // kiểu cũ đã gỡ: apple -> coui
    val amoled = darkTheme && amoledDark

    // Nền/thẻ/chữ: chép nguyên biến --bg/--card/--sec/--fg/--mut/--line/--navbg của style.css.
    val background: Color
    val cardSurface: Color
    val secondarySurface: Color
    val cardBorder: Color
    val navSurface: Color
    val textPrimary: Color
    val textSecondary: Color
    val success: Color
    val warning: Color
    val danger: Color
    var primary: Color
    var onPrimary: Color
    var primaryContainer: Color
    var onPrimaryContainer: Color

    when {
        coui && amoled -> {
            background = hex(0xFF000000); cardSurface = hex(0xFF0D0D0F); secondarySurface = hex(0xFF1B1C20)
            cardBorder = Color.White.copy(alpha = 0.09f); navSurface = hex(0xFF060607)
            textPrimary = hex(0xFFECECF0); textSecondary = hex(0xFF8F949D)
            success = hex(0xFF4ADE80); warning = hex(0xFFFFB454); danger = hex(0xFFFF6B63)
            primary = hex(0xFF4D94FF); onPrimary = Color.White
            primaryContainer = hex(0xFF14294A); onPrimaryContainer = hex(0xFFA8C8FF)
        }
        coui && darkTheme -> {
            background = hex(0xFF0F1012)
            // COUI "liquid glass": thẻ/thanh nav bán trong suốt. Compose không làm mờ nền
            // như backdrop-filter của WebView nên chỉ hạ alpha nhẹ để gần cảm giác kính;
            // AMOLED thì đặc hoàn toàn (như app chính tắt kính ở AMOLED).
            cardSurface = hex(0xFF1C1D20).copy(alpha = 0.92f); secondarySurface = hex(0xFF2A2C30)
            cardBorder = Color.White.copy(alpha = 0.09f); navSurface = hex(0xFF17181B).copy(alpha = 0.88f)
            textPrimary = hex(0xFFECECF0); textSecondary = hex(0xFF8F949D)
            success = hex(0xFF4ADE80); warning = hex(0xFFFFB454); danger = hex(0xFFFF6B63)
            primary = hex(0xFF4D94FF); onPrimary = Color.White
            primaryContainer = hex(0xFF1D3558); onPrimaryContainer = hex(0xFFA8C8FF)
        }
        coui -> {
            background = hex(0xFFF4F5F7)
            cardSurface = Color.White.copy(alpha = 0.92f); secondarySurface = hex(0xFFEEF0F3)
            cardBorder = Color.Black.copy(alpha = 0.08f); navSurface = Color.White.copy(alpha = 0.88f)
            textPrimary = hex(0xFF16181D); textSecondary = hex(0xFF7B808A)
            success = hex(0xFF16A34A); warning = hex(0xFFC26A00); danger = hex(0xFFF2433A)
            primary = hex(0xFF3482FF); onPrimary = Color.White
            primaryContainer = hex(0xFFE3EDFF); onPrimaryContainer = hex(0xFF1B63E0)
        }
        amoled -> {
            background = hex(0xFF000000); cardSurface = hex(0xFF0D0D0F); secondarySurface = hex(0xFF1B1C20)
            cardBorder = Color.White.copy(alpha = 0.10f); navSurface = hex(0xFF060607)
            textPrimary = hex(0xFFE2E2E9); textSecondary = hex(0xFFC4C6D0)
            success = hex(0xFF7BD89A); warning = hex(0xFFFFB868); danger = hex(0xFFFFB4AB)
            primary = hex(0xFFAEC6FF); onPrimary = hex(0xFF002D6D)
            primaryContainer = hex(0xFF284777); onPrimaryContainer = hex(0xFFD9E2FF)
        }
        darkTheme -> {
            background = hex(0xFF111318); cardSurface = hex(0xFF1D2024); secondarySurface = hex(0xFF33353A)
            cardBorder = Color.White.copy(alpha = 0.10f); navSurface = hex(0xFF1D2024)
            textPrimary = hex(0xFFE2E2E9); textSecondary = hex(0xFFC4C6D0)
            success = hex(0xFF7BD89A); warning = hex(0xFFFFB868); danger = hex(0xFFFFB4AB)
            primary = hex(0xFFAEC6FF); onPrimary = hex(0xFF002D6D)
            primaryContainer = hex(0xFF284777); onPrimaryContainer = hex(0xFFD9E2FF)
        }
        else -> {
            background = hex(0xFFF9F9FF); cardSurface = hex(0xFFEDF0F9); secondarySurface = hex(0xFFDDE2EE)
            cardBorder = Color(0xFF191C20).copy(alpha = 0.10f); navSurface = hex(0xFFE8EBF4)
            textPrimary = hex(0xFF191C20); textSecondary = hex(0xFF4B4F59)
            success = hex(0xFF1B7F43); warning = hex(0xFF8C5000); danger = hex(0xFFBA1A1A)
            primary = hex(0xFF3D5BA9); onPrimary = Color.White
            primaryContainer = hex(0xFFD9E2FF); onPrimaryContainer = hex(0xFF001945)
        }
    }

    // Accent người dùng chọn ghi đè --acc/--onacc/--accc/--onaccc (cuối style.css).
    parseAccent(accent)?.let { ac ->
        if (darkTheme) {
            primary = mix(ac, 62f, Color.White)
            onPrimary = hex(0xFF101010)
            primaryContainer = mix(ac, 32f, hex(0xFF141414))
            onPrimaryContainer = mix(ac, 28f, Color.White)
        } else {
            val luminance = (0.299f * ac.red + 0.587f * ac.green + 0.114f * ac.blue)
            primary = ac
            onPrimary = if (luminance > 0.62f) hex(0xFF111111) else Color.White
            primaryContainer = mix(ac, 16f, Color.White)
            onPrimaryContainer = mix(ac, 72f, Color.Black)
        }
    }

    return AquamorphicColors(
        background = background,
        cardSurface = cardSurface,
        secondarySurface = secondarySurface,
        cardBorder = cardBorder,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        navSurface = navSurface,
        highlightBorder = primary.copy(alpha = if (darkTheme) 0.45f else 0.35f),
        success = success,
        warning = warning,
        danger = danger,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        terminalBg = if (darkTheme) hex(0xFF0C0D10) else hex(0xFF14161A),
        isCoui = coui,
        // --r: M3 24px, COUI 28px; ô trong: 16/14px; sheet: 28/24px; thẻ cách nhau 12/14px.
        cardRadius = if (coui) 28.dp else 24.dp,
        innerRadius = if (coui) 14.dp else 16.dp,
        sheetRadius = if (coui) 24.dp else 28.dp,
        cardSpacing = if (coui) 14.dp else 12.dp
    )
}

val LocalAquamorphicColors = staticCompositionLocalOf {
    buildColors(darkTheme = false, amoledDark = false, style = "m3", accent = "")
}

object AquamorphicTheme {
    val colors: AquamorphicColors
        @Composable get() = LocalAquamorphicColors.current
}

/**
 * Phông + cỡ chữ như app chính: body 15px/1.4 system-ui (trên ColorOS là phông hệ
 * thống OPPO Sans/OnePlus Sans, COUI cũng xếp phông đó trước Roboto), tiêu đề
 * 26px/600, tiêu đề thẻ 16px/600, mục nhóm 14px/600, chữ phụ 12.5px.
 */
private fun qtTypography(): Typography {
    val family = FontFamily.Default
    return Typography(
        headlineMedium = TextStyle(fontFamily = family, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleLarge = TextStyle(fontFamily = family, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontFamily = family, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontFamily = family, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontFamily = family, fontSize = 12.5.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = family, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontFamily = family, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontFamily = family, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun OneplusGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    uiStyle: String = "m3",
    accent: String = "",
    content: @Composable () -> Unit
) {
    val aquaColors = buildColors(darkTheme, amoledDark, uiStyle, accent)

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = aquaColors.primary,
            onPrimary = aquaColors.onPrimary,
            primaryContainer = aquaColors.primaryContainer,
            onPrimaryContainer = aquaColors.onPrimaryContainer,
            background = aquaColors.background,
            onBackground = aquaColors.textPrimary,
            surface = aquaColors.cardSurface,
            onSurface = aquaColors.textPrimary,
            surfaceVariant = aquaColors.secondarySurface,
            onSurfaceVariant = aquaColors.textSecondary,
            error = aquaColors.danger,
            outline = aquaColors.cardBorder,
            // Các vai trò còn lại (FCMfix dùng nhiều): suy từ cùng bảng màu app chính.
            secondary = aquaColors.textSecondary,
            onSecondary = aquaColors.background,
            secondaryContainer = aquaColors.secondarySurface,
            onSecondaryContainer = aquaColors.textPrimary,
            tertiary = aquaColors.success,
            onTertiary = aquaColors.background,
            tertiaryContainer = aquaColors.secondarySurface,
            onTertiaryContainer = aquaColors.success,
            errorContainer = aquaColors.secondarySurface,
            onErrorContainer = aquaColors.danger,
            outlineVariant = aquaColors.cardBorder,
            surfaceTint = aquaColors.primary,
            inverseSurface = aquaColors.textPrimary,
            inverseOnSurface = aquaColors.background,
            inversePrimary = aquaColors.primaryContainer,
            surfaceBright = aquaColors.cardSurface,
            surfaceDim = aquaColors.background,
            surfaceContainerLowest = aquaColors.background,
            surfaceContainerLow = aquaColors.background,
            surfaceContainer = aquaColors.background,
            surfaceContainerHigh = aquaColors.secondarySurface,
            surfaceContainerHighest = aquaColors.secondarySurface
        )
    } else {
        lightColorScheme(
            primary = aquaColors.primary,
            onPrimary = aquaColors.onPrimary,
            primaryContainer = aquaColors.primaryContainer,
            onPrimaryContainer = aquaColors.onPrimaryContainer,
            background = aquaColors.background,
            onBackground = aquaColors.textPrimary,
            surface = aquaColors.cardSurface,
            onSurface = aquaColors.textPrimary,
            surfaceVariant = aquaColors.secondarySurface,
            onSurfaceVariant = aquaColors.textSecondary,
            error = aquaColors.danger,
            outline = aquaColors.cardBorder,
            // Các vai trò còn lại (FCMfix dùng nhiều): suy từ cùng bảng màu app chính.
            secondary = aquaColors.textSecondary,
            onSecondary = aquaColors.background,
            secondaryContainer = aquaColors.secondarySurface,
            onSecondaryContainer = aquaColors.textPrimary,
            tertiary = aquaColors.success,
            onTertiary = aquaColors.background,
            tertiaryContainer = aquaColors.secondarySurface,
            onTertiaryContainer = aquaColors.success,
            errorContainer = aquaColors.secondarySurface,
            onErrorContainer = aquaColors.danger,
            outlineVariant = aquaColors.cardBorder,
            surfaceTint = aquaColors.primary,
            inverseSurface = aquaColors.textPrimary,
            inverseOnSurface = aquaColors.background,
            inversePrimary = aquaColors.primaryContainer,
            surfaceBright = aquaColors.cardSurface,
            surfaceDim = aquaColors.background,
            surfaceContainerLowest = aquaColors.background,
            surfaceContainerLow = aquaColors.background,
            surfaceContainer = aquaColors.background,
            surfaceContainerHigh = aquaColors.secondarySurface,
            surfaceContainerHighest = aquaColors.secondarySurface
        )
    }

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(aquaColors.innerRadius),
        medium = RoundedCornerShape(aquaColors.innerRadius),
        large = RoundedCornerShape(aquaColors.cardRadius),
        extraLarge = RoundedCornerShape(aquaColors.sheetRadius)
    )

    CompositionLocalProvider(LocalAquamorphicColors provides aquaColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = qtTypography(),
            shapes = shapes
        ) {
            if (aquaColors.isCoui) {
                // Kiểu COUI dùng component COUI gốc như module Coogle (thẻ, thanh
                // tab nổi, switch...), không chỉ đổi màu Material. Bảng màu map
                // đúng công thức CoogleTheme: accent dùng chung, AMOLED đen tuyền.
                val amoled = darkTheme && amoledDark
                val controller = remember(darkTheme, amoled, aquaColors.primary) {
                    ThemeController(
                        colorSchemeMode = if (darkTheme) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                        lightColors = couiLightColorScheme(primary = aquaColors.primary),
                        darkColors = couiDarkColorScheme(
                            primary = aquaColors.primary,
                            background = if (amoled) Color.Black else Color(0xFF0F1012),
                            card = if (amoled) Color(0x24FFFFFF) else Color(0x1AFFFFFF),
                            cardBackground = if (amoled) Color(0x24FFFFFF) else Color(0x1AFFFFFF),
                            secondaryContainer = if (amoled) Color(0x2EFFFFFF) else Color(0x26FFFFFF)
                        )
                    )
                }
                COUITheme(controller, content = content)
            } else {
                content()
            }
        }
    }
}
