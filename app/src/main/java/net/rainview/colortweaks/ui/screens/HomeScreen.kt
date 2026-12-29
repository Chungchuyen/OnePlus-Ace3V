package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdate
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.icons.rounded.SettingsBrightness
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.Security
import com.quicktoolbox.kt.guard.ui.icons.rounded.Verified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.CouiPage
import net.rainview.colortweaks.ui.Route

@Composable
fun HomeScreen(
    onNavigate: (Route) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    // v1.7.7: màn chính độc lập luôn có nút trở về (về app chính) nên
    // không còn suy ra kiểu tiêu đề từ onBack == null; nhúng trong
    // Cài đặt hệ thống thì tiêu đề nhỏ, không phụ đề trạng thái.
    isEmbedded: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                XposedBridgeState.refreshActiveScopes()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Mọi route đều có hàng cố định ở Home (không phụ thuộc scope đang bật
    // hay app đích có cài hay không) để không route nào bị giấu sau vuốt
    // ngang. Tải xuống & Cập nhật đã ra tab chính của app chính, không
    // còn thẻ lối vào ở đây.
    val frameworkInfo = XposedBridgeState.hostFrameworkInfo ?: XposedBridgeState.service?.let {
        Triple(it.frameworkName, it.frameworkVersion, it.apiVersion)
    }
    val statusSubtitle = if (frameworkInfo != null) {
        stringResource(
            R.string.ct_home_status_active_subtitle,
            frameworkInfo.first,
            frameworkInfo.second,
            frameworkInfo.third,
        )
    } else {
        stringResource(R.string.ct_home_status_inactive_subtitle)
    }

    CouiPage(
        title = stringResource(R.string.ct_home_title),
        modifier = modifier,
        subtitle = if (isEmbedded) "" else statusSubtitle,
        onBack = onBack,
        useLargeTitle = !isEmbedded,
        listState = listState,
        actions = {
            // v1.7.7: nút Home bỏ — nút trở về đã mở thẳng app chính.
            // Cài đặt mô-đun: icon bánh răng đầu trang (Nguyễn chốt
            // 2026-12-27), hiện cả khi nhúng trong Cài đặt hệ thống.
            IconButton(onClick = { onNavigate(Route.ModuleSettings) }) {
                Icon(
                    imageVector = COUIIcons.Settings,
                    contentDescription = stringResource(R.string.ct_settings_title),
                    tint = COUITheme.colorScheme.labelPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
    ) {
        // Menu chính theo Skill COUI mục 3-4: một Card lề 16/16 chứa
        // CardListGroup, mỗi lối vào là ArrowPreference gốc (divider/bo
        // góc/vị trí đầu-giữa-cuối do thư viện). Trước đây mỗi mục một
        // Card trần lề 12 tự vẽ hàng + dấu ›. Phụ đề hướng dẫn vẫn ẩn
        // sau icon i như cũ, không hiện dưới tiêu đề.
        item(key = "home_menu") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.Tune,
                            title = stringResource(R.string.ct_lt_name),
                            guide = stringResource(R.string.ct_lt_summary),
                        ) { onNavigate(Route.LuckyTool) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = "Bảo trì",
                            guide = "Dọn cache ứng dụng, tối ưu ART, bg-dexopt-job",
                        ) { onNavigate(Route.Maintenance) }
                    }
                    item {
                        HomeRouteRow(
                            icon = COUIIcons.Hide,
                            title = "Ẩn thanh trạng thái",
                            guide = "Ẩn theo từng app, giảm lưu ảnh OLED",
                        ) { onNavigate(Route.StatusBarHider) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.Shield,
                            title = "Chặn quảng cáo trong app",
                            guide = "Chặn SDK quảng cáo, không đổi DNS",
                        ) { onNavigate(Route.AdBlock) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.Security,
                            title = stringResource(R.string.ct_inx_name),
                            guide = "Chuyển hướng cài/gỡ ứng dụng sang trình cài đặt đã chọn",
                        ) { onNavigate(Route.InxLocker) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.DeveloperBoard,
                            title = stringResource(R.string.ct_scope_sys_name),
                            guide = "Tính năng hook khung hệ thống ColorOS",
                        ) { onNavigate(Route.SystemFrameworkSettings) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.SettingsBrightness,
                            title = stringResource(R.string.ct_scope_settings_name),
                            guide = "Tính năng trong ứng dụng Cài đặt hệ thống",
                        ) { onNavigate(Route.SettingsScope) }
                    }
                    item {
                        HomeRouteRow(
                            icon = Icons.Rounded.Verified,
                            title = stringResource(
                                R.string.ct_settings_about_credits_title,
                            ),
                            guide = stringResource(
                                R.string.ct_settings_about_credits_summary,
                            ),
                        ) { onNavigate(Route.OpenSourceCredits) }
                    }
                }
            }
        }
    }
}

/**
 * Một hàng lối vào ở menu chính: ArrowPreference gốc COUI (không qua
 * wrapper Guide vì phụ đề hướng dẫn đã đặt riêng sau icon i ở
 * endActions; qua wrapper sẽ thừa ô i trống 40dp).
 */
@Composable
private fun HomeRouteRow(
    icon: ImageVector,
    title: String,
    guide: String,
    onClick: () -> Unit,
) {
    io.github.suqi8.coui.kmp.preference.ArrowPreference(
        title = title,
        startAction = {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(COUITheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = COUITheme.colorScheme.onPrimary,
                    modifier = Modifier.size(23.dp),
                )
            }
        },
        endActions = {
            if (guide.isNotBlank()) {
                com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                    title = title,
                    guide = guide,
                )
            }
        },
        onClick = onClick,
    )
}
