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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.icons.rounded.Download
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdate
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.icons.rounded.SettingsBrightness
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.Security
import com.quicktoolbox.kt.guard.ui.icons.rounded.Verified
import com.quicktoolbox.kt.guard.ui.icons.rounded.Archive
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.download.DownloadStatus
import net.rainview.colortweaks.download.DownloadStore
import net.rainview.colortweaks.download.GitHubUpdates
import net.rainview.colortweaks.ui.CouiPage
import net.rainview.colortweaks.ui.Route

@Composable
fun HomeScreen(
    onNavigate: (Route) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    showDownloads: Boolean = true,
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
    // hay app đích có cài hay không) để không route nào bị giấu sau vuốt ngang.
    LaunchedEffect(showDownloads) {
        if (showDownloads) DownloadStore.init(context)
    }
    val downloadTasks by DownloadStore.tasks.collectAsState()
    val trackedApps by DownloadStore.trackedApps.collectAsState()
    val downloadUpdateCount = remember(context, trackedApps, showDownloads) {
        if (!showDownloads) 0 else trackedApps.count {
            val state = GitHubUpdates.updateState(context, it)
            state == GitHubUpdates.UpdateState.UPDATE_AVAILABLE ||
                state == GitHubUpdates.UpdateState.NOT_INSTALLED
        }
    }
    val activeDownloadCount = downloadTasks.count {
        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED
    }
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
        subtitle = if (onBack == null) statusSubtitle else "",
        onBack = onBack,
        useLargeTitle = onBack == null,
        listState = listState,
        actions = {
            if (onBack == null) {
                HomeToMainButton(tint = COUITheme.colorScheme.labelPrimary)
            }
        },
    ) {
        if (showDownloads) item(key = "downloads_feature") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(Route.Downloads) }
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
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = COUITheme.colorScheme.onPrimary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ct_dl_name),
                            color = COUITheme.colorScheme.labelPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.ct_dl_summary),
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.5.sp,
                        )
                        val badge = when {
                            downloadUpdateCount > 0 -> stringResource(
                                R.string.ct_dl_home_updates,
                                downloadUpdateCount,
                            )
                            activeDownloadCount > 0 -> stringResource(
                                R.string.ct_dl_home_downloading,
                                activeDownloadCount,
                            )
                            else -> ""
                        }
                        if (badge.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(COUITheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = badge,
                                    color = COUITheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    Text(
                        text = "›",
                        color = COUITheme.colorScheme.labelSecondary,
                        fontSize = 24.sp,
                    )
                }
            }
        }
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
                        Text(
                            text = stringResource(R.string.ct_lt_summary),
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.5.sp,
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
                        Text(
                            text = "Dọn cache ứng dụng, tối ưu ART, bg-dexopt-job",
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.5.sp,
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
                            imageVector = Icons.Rounded.SettingsBrightness,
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
                        Text(
                            text = "Ẩn theo từng app, giảm lưu ảnh OLED",
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.5.sp,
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
                        Text(
                            text = "Chặn SDK quảng cáo, không đổi DNS",
                            color = COUITheme.colorScheme.labelSecondary,
                            fontSize = 12.5.sp,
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
        item(key = "module_settings_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.ct_settings_title),
                summary = "Chủ đề, ngôn ngữ, sao lưu cấu hình và thông tin module",
            ) { onNavigate(Route.ModuleSettings) }
        }
        if (showDownloads) item(key = "companions_feature") {
            HomeRouteCard(
                icon = Icons.Rounded.Archive,
                title = "Companion đi kèm",
                summary = "Cài hoặc xoá Video Engine và các module KernelSU đi kèm",
            ) { onNavigate(Route.Companions) }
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
                Text(
                    text = summary,
                    color = COUITheme.colorScheme.labelSecondary,
                    fontSize = 12.5.sp,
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
