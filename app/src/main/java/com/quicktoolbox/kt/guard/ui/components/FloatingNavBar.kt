package com.quicktoolbox.kt.guard.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.data.MainTab
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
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
    val colors = AquamorphicTheme.colors
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    if (colors.isCoui) {
        // Thanh tab COUI chuẩn Coogle (FloatingNavigationBar gốc).
        CouiFloatingTabBar(
            items = items.map { CouiTabItem(it.label, it.selectedIcon) },
            selectedIndex = items.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0),
            onSelect = { onSelectTab(items[it].tab) },
            modifier = modifier,
            backdrop = backdrop
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(colors.navSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.cardBorder)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = navBarsBottom + 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    NavBarItem(item, selectedTab == item.tab, coui = false) { onSelectTab(item.tab) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.NavBarItem(
    item: FloatingNavTabItem,
    selected: Boolean,
    coui: Boolean,
    onClick: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val view = LocalView.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 800f),
        label = "nav_item_press_scale"
    )

    // Indicator/nền chọn chuyển màu 200ms như transition .2s của .navpill button::before.
    val indicatorColor by animateColorAsState(
        targetValue = when {
            !selected -> Color.Transparent
            coui -> colors.textPrimary.copy(alpha = 0.13f)
            else -> colors.primaryContainer
        },
        animationSpec = tween(durationMillis = 200, easing = QtEase),
        label = "nav_item_indicator"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected && coui -> colors.primary
            selected -> colors.textPrimary
            else -> colors.textSecondary
        },
        animationSpec = tween(durationMillis = 200, easing = QtEase),
        label = "nav_item_content"
    )
    val iconColor = if (selected && !coui) colors.onPrimaryContainer else contentColor

    Box(
        modifier = Modifier
            .weight(1f)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(if (coui) CircleShape else RoundedCornerShape(16.dp))
            .then(if (coui) Modifier.background(indicatorColor) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = contentColor),
                role = Role.Tab,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            )
            .padding(vertical = if (coui) 7.dp else 0.dp)
            .semantics {
                this.role = Role.Tab
                this.selected = selected
                this.contentDescription = item.label
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (coui) 3.dp else 4.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (!coui) {
                    // Viên indicator M3: 64×32 bo 16, nằm sau icon.
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(indicatorColor)
                    )
                }
                Icon(
                    imageVector = if (selected) item.selectedIcon else item.icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(if (coui) 22.dp else 24.dp)
                )
            }
            Text(
                text = item.label,
                fontSize = if (coui) 11.sp else 12.sp,
                lineHeight = if (coui) 13.sp else 16.sp,
                fontWeight = if (coui && !selected) FontWeight.Medium else FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
