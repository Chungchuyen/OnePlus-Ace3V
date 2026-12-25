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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bảng màu + hình dạng dùng chung app chính/Guard/Fluid/FCMfix.
 *
 * Kiểu COUI (v1.3.9, COUI 2.3.0): màu/chữ lấy từ token thư viện
 * (COUITheme.colorScheme/textStyles + COUITheme.fontFamily) qua
 * [couiThemeController] + [aquaFromCoui], không còn bảng hex tự chế ở tầng
 * theme này. Kiểu M3 giữ nguyên bảng màu cũ ([buildColors]) và AMOLED M3
 * giữ đen tuyền như cũ. [buildColors] nhánh COUI chỉ còn là đường dự phòng
 * cho nơi chưa chuyển sang controller dùng chung (ColorTweaks map màu).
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
        // Bo thẻ COUI 17 là 24dp (mặc định Card của thư viện), nhịp thẻ
        // 16dp; M3 giữ nguyên bo 24dp/nhịp 12dp như cũ.
        cardRadius = 24.dp,
        innerRadius = if (coui) 14.dp else 16.dp,
        sheetRadius = if (coui) 24.dp else 28.dp,
        cardSpacing = if (coui) 16.dp else 12.dp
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
 * Chế độ màu COUI từ chủ đề đã lưu: auto -> MonetSystem, light ->
 * MonetLight, dark/amoled -> MonetDark. [themeMode] null (nơi gọi cũ chỉ
 * có cờ sáng/tối đã giải quyết) thì suy từ [darkTheme]/[amoledDark].
 */
fun couiColorSchemeMode(
    themeMode: String?,
    darkTheme: Boolean,
    amoledDark: Boolean
): ColorSchemeMode = when (themeMode) {
    "light" -> ColorSchemeMode.MonetLight
    "dark", "amoled" -> ColorSchemeMode.MonetDark
    "auto" -> ColorSchemeMode.MonetSystem
    else -> if (darkTheme || amoledDark) ColorSchemeMode.MonetDark
    else ColorSchemeMode.MonetLight
}

/**
 * ThemeController COUI 2.3.0 đúng Skill coui-app, dùng chung mọi module:
 * - accent rỗng: Monet* với keyColor null = màu động theo hình nền hệ
 *   thống; accent có giá trị: cùng Monet* với keyColor = accent làm hạt
 *   giống sinh bảng màu (keyColor chỉ có tác dụng ở chế độ Monet nên
 *   không dùng System/Light/Dark trần, tránh mất màu accent người chọn).
 * - darkStyle theo [couiDarkStyle] (null = theo hệ thống).
 * - AMOLED: DarkStyle.Enhanced + nền đen tuyền thật. Pitfall của Skill là
 *   sơn Color.Black cho nền tối thường (làm mất kiểu tối hệ thống); ở đây
 *   đen chỉ áp khi người dùng chọn riêng theme=amoled, còn theme=dark/
 *   auto vẫn để backgroundWithCard của thư viện nâng theo kiểu tối.
 *   darkColors đen cũng giữ primary theo accent (hoặc xanh COUI mặc định)
 *   phòng khi thư viện lấy darkColors làm nền cho MonetDark.
 */
fun couiThemeController(
    themeMode: String?,
    darkTheme: Boolean,
    amoledDark: Boolean,
    accent: String,
    darkStyleChoice: String = "system"
): ThemeController {
    val mode = couiColorSchemeMode(themeMode, darkTheme, amoledDark)
    val keyColor = parseAccent(accent)
    val darkStyle = couiDarkStyle(darkStyleChoice, amoledDark)
    return if (amoledDark) {
        ThemeController(
            colorSchemeMode = mode,
            darkColors = couiDarkColorScheme(
                primary = keyColor ?: Color(0xFF1A8CFF),
                background = Color.Black,
                backgroundWithCard = Color.Black,
                card = Color(0x1AFFFFFF),
                cardBackground = Color(0x1AFFFFFF),
                secondaryContainer = Color(0x26FFFFFF)
            ),
            keyColor = keyColor,
            darkStyle = darkStyle
        )
    } else {
        ThemeController(
            colorSchemeMode = mode,
            keyColor = keyColor,
            darkStyle = darkStyle
        )
    }
}

/**
 * Bảng Aquamorphic suy từ token COUI đang áp (gồm màu động Monet + kiểu
 * tối), để ruột tự chế/M3 trong nhánh COUI đi cùng tông với component gốc.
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
        isCoui = true,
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
 * thống ColorOS), chỉ dùng trong nhánh COUI. Nhánh M3 giữ qtTypography cũ.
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
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

/**
 * Theme dùng chung. [themeMode] là giá trị UiPrefs theme (auto/light/
 * dark/amoled) khi nơi gọi có; nơi gọi cũ chỉ truyền [darkTheme] đã giải
 * quyết vẫn chạy như trước. [darkStyleChoice] là UiPrefs dark_style.
 * Nhánh COUI bọc COUITheme ngoài cùng rồi suy Aquamorphic/Material từ
 * token đang áp; nhánh M3 không có COUITheme và giữ nguyên bảng màu cũ.
 */
@Composable
fun OneplusGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    uiStyle: String = "coui",
    accent: String = "",
    themeMode: String? = null,
    darkStyleChoice: String = "system",
    content: @Composable () -> Unit
) {
    val isCoui = uiStyle == "coui" || uiStyle == "apple"
    if (isCoui) {
        // ThemeController bất biến: dựng lại khi chủ đề/accent/kiểu tối đổi.
        val controller = remember(themeMode, darkTheme, amoledDark, accent, darkStyleChoice) {
            couiThemeController(themeMode, darkTheme, amoledDark, accent, darkStyleChoice)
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
    } else {
        GuardMaterialTheme(
            aquaColors = buildColors(darkTheme, amoledDark, uiStyle, accent),
            darkTheme = darkTheme,
            typography = qtTypography(),
            content = content
        )
    }
}
