package com.quicktoolbox.kt.guard.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurBlendMode
import io.github.suqi8.coui.kmp.blur.BlurColors
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * Thanh tab kính như Coogle (v1.1.7, sửa ở v1.1.8) — KHÔNG nền đen, backdrop blur thật.
 *
 * Vấn đề ở v1.1.5: thanh tab màn chính là một pill nền đặc (nhánh COUI dùng
 * FloatingNavigationBar gốc của thư viện nhưng KHÔNG cấp backdrop, nên thư
 * viện rơi về nền đặc; nhánh M3 dùng NavigationBar với containerColor =
 * cardSurface đặc). Trong khi màn Coogle cùng một thư viện, cùng một
 * component lại trong suốt + blur được.
 *
 * Kỹ thuật của Coogle (chép đúng cơ chế, không tự chế — xem
 * io.github.zopulus.coogle.ui.CouiBlur.kt và CoogleScreen.kt):
 *  1. `rememberLayerBackdrop(backgroundColor = ...)` ghi lại nội dung
 *     trang trên nền trang (COUI 2.3: tham số backgroundColor sơn nền
 *     trong bản ghi, ghi nội dung một lần; onDraw tự chế ghi hai lần nên
 *     không dùng nữa) — cùng một backdrop cho cả hai nhánh.
 *  2. Nội dung trang bọc `Modifier.layerBackdrop(backdrop)` để ghi vào lớp
 *     đó, và nội dung TRÀN xuống dưới thanh tab (như Coogle: pager
 *     fillMaxSize, mỗi tab tự chừa bottomBarPadding) — nếu nội dung dừng
 *     trên thanh tab thì blur chỉ mờ được nền cửa sổ, như bản 1.1.6 đã mắc.
 *  3. Nhánh COUI: KHÔNG cấp LocalMaterialBackdrop nữa — cách đó ở v1.1.7
 *     không có tác dụng trên máy thật (thanh tab vẫn đen đặc) dù dây nối
 *     trên giấy đúng (cùng local, cùng kiểu, gate đều qua vì Coogle chạy
 *     được). Từ v1.1.8, backdrop được gắn TRỰC TIẾP vào CouiFloatingTabBar
 *     qua `backgroundModifier` của FloatingNavigationBar + fill trong suốt
 *     (xem guard/ui/components/CouiTabBar.kt) — chỉ một lớp blur, đúng
 *     spec backdrop của thư viện, không phụ thuộc provider.
 *  4. Nhánh M3 (NavigationBar không đọc LocalMaterialBackdrop): dùng
 *     `textureBlur` như IosGlass.kt ở v1.1.6 (build #33 đã pass) + tint
 *     navSurface 0.55 + viền 0.5dp, containerColor trong suốt.
 *
 * Tên API theo Skill COUI 2.3.0 chính thức (references/scaffold.md) và
 * code Coogle trong repo. Shell app chính nhánh COUI dùng
 * ui/CouiBlur.kt:rememberPageBackdrop + provider blur; hàm ở file này
 * giữ cho nhánh M3 (textureBlur) và nơi gọi cũ.
 * Cần RuntimeShader (API 33+) — máy đích Ace 3V chạy Android 17 / API 37
 * nên có blur; máy API 31-32 tự rơi về nền đặc như v1.1.5, không crash.
 * Chỉ blur thanh tab, không blur thẻ nội dung, không chồng kính lên kính.
 */

/** Backdrop đã ghi của màn chính, để thanh tab lấy mẫu làm mờ. */
@Composable
fun rememberMainTabBackdrop(): LayerBackdrop? {
    if (!isRuntimeShaderSupported()) return null
    // v1.1.8: nền ghi vào backdrop lấy ĐÚNG như Coogle (rememberPageBackdrop):
    // backgroundWithCard của COUITheme thay vì background đặc #000000 của
    // AquamorphicTheme. Nhánh COUI dùng COUITheme nên giá trị này đúng với
    // theme máy; nhánh M3 không có COUITheme nên giữ background cũ. Nếu lớp
    // ghi thiếu nội dung thì nền rơi về màu thẻ mờ như Coogle thay vì đen
    // đặc như v1.1.7.
    val background = if (AquamorphicTheme.colors.isCoui) {
        COUITheme.colorScheme.backgroundWithCard
    } else {
        AquamorphicTheme.colors.background
    }
    // COUI 2.3.0: backgroundColor sơn nền trang trong bản ghi, nội dung
    // chỉ ghi một lần (onDraw tự chế ở bản cũ ghi hai lần).
    return rememberLayerBackdrop(backgroundColor = background)
}

/** Màu pha lên nền đã mờ (như IosGlass.kt v1.1.6): sáng pha trắng, tối pha đen. */
private fun tabBarBlurColors(darkTheme: Boolean): BlurColors = BlurColors(
    blendColors = listOf(
        BlendColorEntry(
            if (darkTheme) Color.Black.copy(alpha = 0.30f)
            else Color.White.copy(alpha = 0.30f),
            BlurBlendMode.SrcOver
        )
    ),
    brightness = 0f,
    contrast = 1.05f,
    saturation = 1.25f
)

/**
 * Modifier kính cho thanh tab nhánh M3: textureBlur thật + tint navSurface
 * 0.55 + viền sáng 0.5dp (như IosGlass.kt v1.1.6, build #33 đã pass). Khi
 * blur tắt (backdrop null): nền đặc navSurface như v1.1.5, không crash.
 */
@Composable
fun Modifier.mainTabBarGlass(
    backdrop: LayerBackdrop?,
    shape: Shape,
    blurRadius: Float = 20f,
    borderWidth: androidx.compose.ui.unit.Dp = 0.5.dp,
    fallbackColor: Color? = null
): Modifier {
    val colors = AquamorphicTheme.colors
    // AquamorphicColors không có cờ isDark và textPrimary tối không phải
    // trắng tinh (#ECECF0/#E2E2E9) nên đoán tối bằng độ sáng chữ: chữ sáng
    // trên nền tối, chữ tối trên nền sáng.
    val darkTheme = colors.textPrimary.luminance() > 0.5f
    return if (backdrop != null) {
        Modifier
            .textureBlur(
                backdrop = backdrop,
                shape = shape,
                blurRadius = blurRadius,
                colors = tabBarBlurColors(darkTheme)
            )
            .background(colors.navSurface.copy(alpha = 0.55f), shape)
            .border(borderWidth, colors.cardBorder, shape)
    } else {
        Modifier
            .background(fallbackColor ?: colors.navSurface, shape)
            .border(borderWidth, colors.cardBorder, shape)
    }
}
