package com.quicktoolbox.kt.guard.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.blur.textureBlur
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * Backdrop ghi nội dung trang cho thanh tab/dialog kính mờ như Coogle
 * (v1.1.7, sửa ở v1.1.8): `rememberLayerBackdrop(backgroundColor = ...)`
 * ghi nội dung trang trên nền trang (COUI 2.3: backgroundColor sơn nền
 * trong bản ghi, ghi một lần), nội dung tràn xuống dưới thanh tab qua
 * `Modifier.layerBackdrop(backdrop)`; thanh tab gắn backdrop trực tiếp
 * qua backgroundModifier của FloatingNavigationBar (xem
 * guard/ui/components/CouiTabBar.kt), dialog/menu lấy mẫu qua
 * LocalPanelMaterialBlur/LocalPopupMaterialBlur (CouiOverlay.kt).
 * Cần RuntimeShader (API 33+); máy API 31-32 tự rơi về nền đặc, không
 * crash. Chỉ blur thanh tab/dialog, không chồng kính lên kính.
 */

/** Backdrop đã ghi của màn chính, để thanh tab lấy mẫu làm mờ. */
@Composable
fun rememberMainTabBackdrop(): LayerBackdrop? {
    if (!isRuntimeShaderSupported()) return null
    // Nền ghi vào backdrop lấy ĐÚNG như Coogle (rememberPageBackdrop):
    // backgroundWithCard của COUITheme. Nếu lớp ghi thiếu nội dung thì nền
    // rơi về màu thẻ mờ như Coogle thay vì đen đặc như v1.1.7.
    val background = COUITheme.colorScheme.backgroundWithCard
    // COUI 2.3.0: backgroundColor sơn nền trang trong bản ghi, nội dung
    // chỉ ghi một lần (onDraw tự chế ở bản cũ ghi hai lần).
    return rememberLayerBackdrop(backgroundColor = background)
}
