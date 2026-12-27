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
import io.github.suqi8.coui.kmp.theme.Colors
import io.github.suqi8.coui.kmp.theme.DarkStyle
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.darkColorScheme as couiDarkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Bảng màu + hình dạng dùng chung app chính/Guard/Fluid/FCMfix.
 *
 * Chỉ còn COUI (Nguyễn chốt bỏ Material 3, không tùy chọn kiểu): màu/chữ
 * lấy từ token thư viện (COUITheme.colorScheme/textStyles +
 * COUITheme.fontFamily) qua [couiThemeController] + [aquaFromCoui].
 * [couiFallbackColors] chỉ là bảng COUI dự phòng cho nơi chưa nằm dưới
 * COUITheme (cầu ProvideAquamorphicM3 của Coogle, mặc định CompositionLocal).
 * MaterialTheme trong GuardMaterialTheme là cầu token cho ruột tự chế còn
 * dùng component material3, màu/chữ đều suy từ token COUI.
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
    /** Độ bo góc thẻ / ô trong / bottom sheet + khoảng cách thẻ, theo --r của app chính. */
    val cardRadius: Dp,
    val innerRadius: Dp,
    val sheetRadius: Dp,
    val cardSpacing: Dp
)

private fun hex(v: Long) = Color(v)

/**
 * Bảng COUI dự phòng (hex chép biến --bg/--card/... của style.css cũ),
 * chỉ dùng khi chưa có COUITheme để suy token: mặc định
 * [LocalAquamorphicColors] và cầu [ProvideAquamorphicM3]. Đường chính
 * luôn là [aquaFromCoui] từ token thư viện.
 */
internal fun couiFallbackColors(darkTheme: Boolean, amoledDark: Boolean): AquamorphicColors {
    val amoled = darkTheme && amoledDark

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
        amoled -> {
            background = hex(0xFF000000); cardSurface = hex(0xFF0D0D0F); secondarySurface = hex(0xFF1B1C20)
            cardBorder = Color.White.copy(alpha = 0.09f); navSurface = hex(0xFF060607)
            textPrimary = hex(0xFFECECF0); textSecondary = hex(0xFF8F949D)
            success = hex(0xFF4ADE80); warning = hex(0xFFFFB454); danger = hex(0xFFFF6B63)
            primary = hex(0xFF4D94FF); onPrimary = Color.White
            primaryContainer = hex(0xFF14294A); onPrimaryContainer = hex(0xFFA8C8FF)
        }
        darkTheme -> {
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
        else -> {
            background = hex(0xFFF4F5F7)
            cardSurface = Color.White.copy(alpha = 0.92f); secondarySurface = hex(0xFFEEF0F3)
            cardBorder = Color.Black.copy(alpha = 0.08f); navSurface = Color.White.copy(alpha = 0.88f)
            textPrimary = hex(0xFF16181D); textSecondary = hex(0xFF7B808A)
            success = hex(0xFF16A34A); warning = hex(0xFFC26A00); danger = hex(0xFFF2433A)
            primary = hex(0xFF3482FF); onPrimary = Color.White
            primaryContainer = hex(0xFFE3EDFF); onPrimaryContainer = hex(0xFF1B63E0)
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
        // Bo thẻ COUI 17 là 24dp (mặc định Card của thư viện), nhịp thẻ 16dp.
        cardRadius = 24.dp,
        innerRadius = 14.dp,
        sheetRadius = 24.dp,
        cardSpacing = 16.dp
    )
}

val LocalAquamorphicColors = staticCompositionLocalOf {
    couiFallbackColors(darkTheme = false, amoledDark = false)
}

object AquamorphicTheme {
    val colors: AquamorphicColors
        @Composable get() = LocalAquamorphicColors.current
}

/**
 * Kiểu tối COUI từ lựa chọn đã lưu (UiPrefs dark_style):
 * "enhanced" Tăng cường / "medium" Trung bình / "gentle" Nhẹ ghim cứng,
 * còn lại (mặc định "system") trả null = theo kiểu tối hệ thống ColorOS
 * nơi đọc được, không đọc được thì thư viện tự dùng Enhanced.
 * theme=amoled luôn ép Enhanced để nền tối ở L* 0 (đen tuyền).
 * Helper dùng chung cho Coogle/FCMfix/ColorTweaks ở các lát sau.
 */
fun couiDarkStyle(darkStyleChoice: String, amoledDark: Boolean): DarkStyle? = when {
    amoledDark -> DarkStyle.Enhanced
    darkStyleChoice == "enhanced" -> DarkStyle.Enhanced
    darkStyleChoice == "medium" -> DarkStyle.Medium
    darkStyleChoice == "gentle" -> DarkStyle.Gentle
    else -> null
}

/**
 * Chế độ màu COUI từ chủ đề đã lưu: auto -> System, light -> Light,
 * dark/amoled -> Dark (họ không Monet: nền/thẻ xám trung tính, màu
 * nhấn xanh dương cố định của thư viện như app mẫu COUI; Monet sinh cả
 * họ trung tính theo hình nền nên thẻ ám xanh/tím — Nguyễn chốt bỏ ở
 * v1.4.1, Skill không chỉ định Monet là mặc định). [themeMode] null (nơi gọi cũ chỉ
 * có cờ sáng/tối đã giải quyết) thì suy từ [darkTheme]/[amoledDark].
 */
fun couiColorSchemeMode(
    themeMode: String?,
    darkTheme: Boolean,
    amoledDark: Boolean
): ColorSchemeMode = when (themeMode) {
    "light" -> ColorSchemeMode.Light
    "dark", "amoled" -> ColorSchemeMode.Dark
    "auto" -> ColorSchemeMode.System
    else -> if (darkTheme || amoledDark) ColorSchemeMode.Dark
    else ColorSchemeMode.Light
}

/**
 * ThemeController COUI 2.3.0 đúng Skill coui-app, dùng chung mọi module:
 * - Họ System/Light/Dark không Monet, không keyColor: màu cố định của
 *   thư viện, nền/thẻ trung tính như app mẫu COUI (v1.4.1).
 * - darkStyle theo [couiDarkStyle] (null = theo hệ thống).
 * - AMOLED: DarkStyle.Enhanced + nền đen tuyền thật. Pitfall của Skill là
 *   sơn Color.Black cho nền tối thường (làm mất kiểu tối hệ thống); ở đây
 *   đen chỉ áp khi người dùng chọn riêng theme=amoled, còn theme=dark/
 *   auto vẫn để backgroundWithCard của thư viện nâng theo kiểu tối.
 *   darkColors chỉ ép nền/thẻ đen, primary là xanh dương cố định của thư viện.
 */
fun couiThemeController(
    themeMode: String?,
    darkTheme: Boolean,
    amoledDark: Boolean,
    darkStyleChoice: String = "system"
): ThemeController {
    val mode = couiColorSchemeMode(themeMode, darkTheme, amoledDark)
    val darkStyle = couiDarkStyle(darkStyleChoice, amoledDark)
    return if (amoledDark) {
        ThemeController(
            colorSchemeMode = mode,
            darkColors = couiDarkColorScheme(
                background = Color.Black,
                backgroundWithCard = Color.Black,
                card = Color(0x1AFFFFFF),
                cardBackground = Color(0x1AFFFFFF),
                secondaryContainer = Color(0x26FFFFFF)
            ),
            darkStyle = darkStyle
        )
    } else {
        ThemeController(
            colorSchemeMode = mode,
            darkStyle = darkStyle
        )
    }
}

/**
 * Bảng Aquamorphic suy từ token COUI đang áp (màu cố định thư viện + kiểu
 * tối), để ruột tự chế/material3 đi cùng tông với component gốc.
 * Thẻ/nền phụ là token mờ nên composite lên nền trang thành màu đặc cho
 * các Surface tự chế; warning/terminal không có token COUI tương ứng nên
 * giữ màu ngữ nghĩa cũ. AMOLED ép nền/nav đen tuyền thật.
 */
private fun aquaFromCoui(scheme: Colors, amoledDark: Boolean): AquamorphicColors {
    val background = if (amoledDark) Color.Black else scheme.backgroundWithCard
    return AquamorphicColors(
        background = background,
        cardSurface = scheme.cardBackground.compositeOver(background),
        secondarySurface = scheme.container8.compositeOver(background),
        cardBorder = scheme.divider,
        primary = scheme.primary,
        onPrimary = scheme.onPrimary,
        primaryContainer = scheme.secondary,
        onPrimaryContainer = scheme.primaryText,
        navSurface = if (amoledDark) Color.Black else scheme.bottomBar,
        highlightBorder = scheme.primary.copy(alpha = if (scheme.isDark) 0.45f else 0.35f),
        success = scheme.success,
        warning = if (scheme.isDark) hex(0xFFFFB454) else hex(0xFFC26A00),
        danger = scheme.error,
        textPrimary = scheme.labelPrimary,
        textSecondary = scheme.labelSecondary,
        terminalBg = if (scheme.isDark) hex(0xFF0C0D10) else hex(0xFF14161A),
        cardRadius = 24.dp,
        innerRadius = 14.dp,
        sheetRadius = 24.dp,
        cardSpacing = 16.dp
    )
}

/** Bỏ màu baked trong text style COUI để MaterialTheme/LocalContentColor quyết định. */
private fun TextStyle.withoutColor(): TextStyle = copy(color = Color.Unspecified)

/**
 * Typography Material suy từ COUITheme.textStyles (đã mang fontFamily hệ
 * thống ColorOS), cấp cho ruột material3 qua cầu GuardMaterialTheme.
 */
@Composable
private fun couiTypography(): Typography {
    val t = COUITheme.textStyles
    return Typography(
        headlineMedium = t.displayXS.withoutColor(),
        titleLarge = t.headlineM.withoutColor(),
        titleMedium = t.headlineXS.withoutColor(),
        titleSmall = t.buttonM.withoutColor(),
        bodyLarge = t.bodyXL.withoutColor(),
        bodyMedium = t.bodyL.withoutColor(),
        bodySmall = t.bodyS.withoutColor(),
        labelLarge = t.buttonM.withoutColor(),
        labelMedium = t.buttonS.withoutColor(),
        labelSmall = t.description.withoutColor()
    )
}

/** MaterialTheme + LocalAquamorphicColors từ một bảng màu đã giải quyết. */
@Composable
private fun GuardMaterialTheme(
    aquaColors: AquamorphicColors,
    darkTheme: Boolean,
    typography: Typography,
    content: @Composable () -> Unit
) {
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
            surfaceTint = Color.Transparent,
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
            surfaceTint = Color.Transparent,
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
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

/**
 * Cầu theme cho module tự bọc COUITheme riêng (ColorTweaks, Coogle):
 * suy AquamorphicColors + MaterialTheme từ token COUI đang áp, để ruột
 * dùng chung (sheet hướng dẫn icon i, AppButton, AppSearchField) nhận
 * đúng sáng/tối/Kiểu tối/AMOLED như app chính. Thiếu cầu này,
 * LocalAquamorphicColors rơi về mặc định sáng nên sheet trắng, nút
 * Đóng tím lệch theme tối (lỗi ColorTweaks v1.4.3). Gọi BÊN TRONG
 * COUITheme của module.
 */
@Composable
fun SharedCouiThemeBridge(
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val scheme = COUITheme.colorScheme
    val aquaColors = remember(scheme, amoledDark) { aquaFromCoui(scheme, amoledDark) }
    GuardMaterialTheme(
        aquaColors = aquaColors,
        darkTheme = scheme.isDark,
        typography = couiTypography(),
        content = content
    )
}

/**
 * Cầu theme cho module tự bọc theme riêng chưa nằm dưới COUITheme
 * (Coogle): chỉ cấp AquamorphicColors COUI đúng sáng/tối/AMOLED cho ruột
 * dùng chung, không đè MaterialTheme của module. Tên giữ nguyên vì nơi
 * gọi ngoài guard/ (CoogleTheme) còn dùng; agent chính dọn Coogle xong
 * thì đổi tên/gỡ.
 */
@Composable
fun ProvideAquamorphicM3(
    darkTheme: Boolean,
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val aquaColors = remember(darkTheme, amoledDark) {
        couiFallbackColors(darkTheme, amoledDark)
    }
    CompositionLocalProvider(LocalAquamorphicColors provides aquaColors) {
        content()
    }
}

/**
 * Theme dùng chung, luôn COUI: bọc COUITheme ngoài cùng rồi suy
 * Aquamorphic/Material từ token đang áp. [themeMode] là giá trị UiPrefs
 * theme (auto/light/dark/amoled) khi nơi gọi có; nơi gọi cũ chỉ truyền
 * [darkTheme] đã giải quyết vẫn chạy như trước. [darkStyleChoice] là
 * UiPrefs dark_style.
 */
@Composable
fun OneplusGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    themeMode: String? = null,
    darkStyleChoice: String = "system",
    content: @Composable () -> Unit
) {
    // ThemeController bất biến: dựng lại khi chủ đề/kiểu tối đổi.
    val controller = remember(themeMode, darkTheme, amoledDark, darkStyleChoice) {
        couiThemeController(themeMode, darkTheme, amoledDark, darkStyleChoice)
    }
    COUITheme(controller = controller) {
        val scheme = COUITheme.colorScheme
        val aquaColors = remember(scheme, amoledDark) { aquaFromCoui(scheme, amoledDark) }
        GuardMaterialTheme(
            aquaColors = aquaColors,
            darkTheme = scheme.isDark,
            typography = couiTypography(),
            content = content
        )
    }
}
