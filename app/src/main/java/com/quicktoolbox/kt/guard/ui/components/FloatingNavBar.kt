package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.quicktoolbox.kt.guard.data.MainTab
import io.github.suqi8.coui.kmp.blur.LayerBackdrop

data class FloatingNavTabItem(
    val tab: MainTab,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon
)

// Đường cong chuyển động của app chính (sheet/tab): cubic-bezier(.22,.7,.2,1).
private val QtEase = CubicBezierEasing(0.22f, 0.7f, 0.2f, 1f)

/**
 * Thanh nav dưới của Guard, lấy app chính làm chuẩn (thay cho viên nổi riêng trước đây):
 *
 * - M3: thanh đầy chiều rộng nền --navbg, viền trên mảnh, mỗi tab icon 24 + nhãn 12/600,
 *   tab đang chọn có viên indicator 64×32 màu primaryContainer sau icon.
 * - COUI: viên kính nổi cách mép 14dp, bo tròn đầy đủ, icon 22 + nhãn 11,
 *   tab đang chọn có nền viên phủ cả ô + icon/nhãn màu accent.
 *
 * Nhãn luôn hiện (như app chính) thay vì chỉ hiện ở tab đang chọn.
 */
@Composable
fun AquamorphicFloatingNavBar(
    items: List<FloatingNavTabItem>,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null
) {
    // Thanh tab COUI chuẩn Coogle (FloatingNavigationBar gốc).
    CouiFloatingTabBar(
        items = items.map { CouiTabItem(it.label, it.selectedIcon) },
        selectedIndex = items.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0),
        onSelect = { onSelectTab(items[it].tab) },
        modifier = modifier,
        backdrop = backdrop
    )
}
