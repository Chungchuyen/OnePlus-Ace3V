package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Hide
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdate
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.icons.rounded.SettingsBrightness
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.Security
import com.quicktoolbox.kt.guard.ui.icons.rounded.Verified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.CouiPage
import net.rainview.colortweaks.ui.Route
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onNavigate: (Route) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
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

    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    val refreshScope = androidx.compose.runtime.rememberCoroutineScope()
    CouiPage(
        title = stringResource(R.string.ct_home_title),
        modifier = modifier,
        subtitle = if (onBack == null) statusSubtitle else "",
        onBack = onBack,
        useLargeTitle = onBack == null,
        listState = listState,
        isRefreshing = refreshState.isRefreshing,
        onRefresh = {
            refreshScope.launch {
                refreshState.run { XposedBridgeState.refreshActiveScopes() }
            }
        },
        actions = {
            if (onBack == null) {
                HomeToMainButton(tint = COUITheme.colorScheme.labelPrimary)
            }
            // Cài đặt mô-đun: icon bánh răng đầu trang cùng hàng nút home
            // (Nguyễn chốt 2026-12-27), hiện cả khi nhúng trong Cài đặt hệ thống.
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
        item(key = "luckytool_feature") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(Route.LuckyTool) }
                        .padding(horizontal = 15.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(COUITheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = COUITheme.colorScheme.onPrimary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ct_lt_name),
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                        title = stringResource(R.string.ct_lt_name), guide = stringResource(R.string.ct_lt_summary),
                    )
                    Text(
                        text = "›",
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 24.sp,
                    )
                }
            }
        }
        item(key = "maintenance_feature") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(Route.Maintenance) }
                        .padding(horizontal = 15.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(COUITheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = COUITheme.colorScheme.onPrimary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Bảo trì",
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                        title = "Bảo trì", guide = "Dọn cache ứng dụng, tối ưu ART, bg-dexopt-job",
                    )
                    Text(
                        text = "›",
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 24.sp,
                    )
                }
            }
        }
        item(key = "statusbar_feature") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(Route.StatusBarHider) }
                        .padding(horizontal = 15.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(COUITheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = COUIIcons.Hide,
                            contentDescription = null,
                            tint = COUITheme.colorScheme.onPrimary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Ẩn thanh trạng thái",
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                        title = "Ẩn thanh trạng thái", guide = "Ẩn theo từng app, giảm lưu ảnh OLED",
                    )
                    Text(
                        text = "›",
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 24.sp,
                    )
                }
            }
        }
        item(key = "adblock_feature") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(Route.AdBlock) }
                        .padding(horizontal = 15.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(COUITheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = COUITheme.colorScheme.onPrimary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Chặn quảng cáo trong app",
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                        title = "Chặn quảng cáo trong app", guide = "Chặn SDK quảng cáo, không đổi DNS",
                    )
                    Text(
                        text = "›",
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 24.sp,
                    )
                }
            }
        }
        item(key = "inxlocker_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.ct_inx_name),
                summary = "Chuyển hướng cài/gỡ ứng dụng sang trình cài đặt đã chọn",
            ) { onNavigate(Route.InxLocker) }
        }
        item(key = "system_framework_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.DeveloperBoard,
                title = stringResource(R.string.ct_scope_sys_name),
                summary = "Tính năng hook khung hệ thống ColorOS",
            ) { onNavigate(Route.SystemFrameworkSettings) }
        }
        item(key = "settings_scope_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.SettingsBrightness,
                title = stringResource(R.string.ct_scope_settings_name),
                summary = "Tính năng trong ứng dụng Cài đặt hệ thống",
            ) { onNavigate(Route.SettingsScope) }
        }
        item(key = "credits_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.Verified,
                title = stringResource(R.string.ct_settings_about_credits_title),
                summary = stringResource(R.string.ct_settings_about_credits_summary),
            ) { onNavigate(Route.OpenSourceCredits) }
        }
    }
}

/** Thẻ lối vào route ở Home, đúng mẫu thẻ COUI các mục sẵn có. */
@Composable
private fun HomeRouteCard(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onClick() }
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = COUITheme.colorScheme.labelPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (summary.isNotBlank()) {
                com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                    title = title, guide = summary,
                )
            }
            Text(
                text = "›",
                color = COUITheme.colorScheme.labelSecondary,
                fontSize = 24.sp,
            )
        }
    }
}
