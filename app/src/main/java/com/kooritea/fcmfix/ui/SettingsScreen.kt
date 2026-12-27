package com.kooritea.fcmfix.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.components.CouiConfirmDialog
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.Icon as CouiIcon
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import io.github.suqi8.coui.kmp.basic.Scaffold as CouiScaffold
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.SnackbarHost as CouiSnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState as CouiSnackbarHostState
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.glowScrollOffsetPx
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import androidx.compose.ui.input.nestedscroll.nestedScroll
import io.github.suqi8.coui.kmp.theme.COUITheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    actions: AppActions,
    nav: Navigation,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    couiSnackbar: CouiSnackbarHostState? = null,
    backdrop: LayerBackdrop? = null,
) {
    val config = state.config
    val editable = config != null
    var confirmAllowAll by rememberSaveable { mutableStateOf(false) }
    val fcmApps = state.apps?.filter { it.includeFcm }
    val isCoui = AquamorphicTheme.colors.isCoui
    // Kính mờ đầu trang như Coogle (v1.4.0): backdrop riêng ghi danh sách,
    // thanh trên trong suốt + TopAppBarGlow khi đã cuộn.
    val couiScrollBehavior = COUIScrollBehavior()
    val glowBackdrop = rememberCouiBackdrop()
    val scrollOffsetPx = maxOf(couiScrollBehavior.glowScrollOffsetPx(), com.quicktoolbox.kt.guard.ui.components.glowFloorPx())
    val showGlow = glowBackdrop != null
    val content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        // Kéo xuống làm mới theo Skill COUI: đọc lại trạng thái/cấu hình
        // FCMfix đúng hàm hiện có.
        com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = actions::refreshStatus,
            modifier = Modifier.fillMaxSize(),
            topAppBarScrollBehavior = if (isCoui) couiScrollBehavior else null,
            indicatorTopPadding = padding.calculateTopPadding(),
        ) {
        LazyColumn(
            Modifier.fillMaxSize()
                .then(if (isCoui) Modifier.nestedScroll(couiScrollBehavior.nestedScrollConnection) else Modifier)
                .couiRecord(if (showGlow) glowBackdrop else backdrop),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = 24.dp),
        ) {
            item { SectionHeader(stringResource(R.string.push)) }
            item {
                if (isCoui) {
                    CouiRowCard {
                        item {
                            SwitchRow(
                                R.drawable.ic_notifications, "Bật FCMfix",
                                "Công tắc tổng: tắt thì dừng bảo vệ GMS, tự nối lại và cho phép " +
                                    "push qua app đã chọn. Áp dụng ngay, không cần khởi động lại máy.",
                                config?.enabled != false, editable, actions::setMasterEnabled,
                            )
                        }
                        item {
                            SwitchRow(
                                R.drawable.ic_notifications, stringResource(R.string.keep_notifications),
                                stringResource(R.string.keep_notifications_hint),
                                config?.keepNotifications == true, editable, actions::setKeepNotifications,
                            )
                        }
                        item {
                            SwitchRow(
                                R.drawable.ic_icebox, stringResource(R.string.icebox),
                                stringResource(R.string.icebox_hint),
                                config?.iceBox == true, editable, actions::setIceBox,
                            )
                        }
                        item {
                            SwitchRow(
                                R.drawable.ic_refresh, "Nhịp tim Wi-Fi thích ứng",
                                "Chỉ bật khi FCM hay rớt âm thầm trên Wi-Fi này: app tự rút ngắn " +
                                    "nhịp giữ kết nối GMS khi phát hiện rớt lặp lại. Có thể tốn thêm pin.",
                                config?.adaptiveWifiHeartbeat == true, editable,
                                actions::setAdaptiveWifiHeartbeat,
                            )
                        }
                    }
                } else GroupCard {
                    SwitchRow(
                        R.drawable.ic_notifications, "Bật FCMfix",
                        "Công tắc tổng: tắt thì dừng bảo vệ GMS, tự nối lại và cho phép " +
                            "push qua app đã chọn. Áp dụng ngay, không cần khởi động lại máy.",
                        config?.enabled != false, editable, actions::setMasterEnabled,
                    )
                    RowDivider()
                    SwitchRow(
                        R.drawable.ic_notifications, stringResource(R.string.keep_notifications),
                        stringResource(R.string.keep_notifications_hint),
                        config?.keepNotifications == true, editable, actions::setKeepNotifications,
                    )
                    RowDivider()
                    SwitchRow(
                        R.drawable.ic_icebox, stringResource(R.string.icebox),
                        stringResource(R.string.icebox_hint),
                        config?.iceBox == true, editable, actions::setIceBox,
                    )
                    RowDivider()
                    SwitchRow(
                        R.drawable.ic_refresh, "Nhịp tim Wi-Fi thích ứng",
                        "Chỉ bật khi FCM hay rớt âm thầm trên Wi-Fi này: app tự rút ngắn " +
                            "nhịp giữ kết nối GMS khi phát hiện rớt lặp lại. Có thể tốn thêm pin.",
                        config?.adaptiveWifiHeartbeat == true, editable,
                        actions::setAdaptiveWifiHeartbeat,
                    )
                }
            }
            item { SectionHeader(stringResource(R.string.tab_apps)) }
            item {
                if (isCoui) {
                    CouiRowCard {
                        item {
                            val auto = config?.autoAllowFcm == true
                            ActionRow(
                                R.drawable.ic_select_all, stringResource(R.string.allow_all),
                                when {
                                    auto -> stringResource(R.string.allow_all_auto)
                                    fcmApps == null -> stringResource(R.string.loading_apps)
                                    else -> stringResource(R.string.allow_all_count, fcmApps.size)
                                },
                                enabled = editable && !auto && fcmApps != null,
                            ) { confirmAllowAll = true }
                        }
                    }
                } else GroupCard {
                    val auto = config?.autoAllowFcm == true
                    ActionRow(
                        R.drawable.ic_select_all, stringResource(R.string.allow_all),
                        when {
                            auto -> stringResource(R.string.allow_all_auto)
                            fcmApps == null -> stringResource(R.string.loading_apps)
                            else -> stringResource(R.string.allow_all_count, fcmApps.size)
                        },
                        enabled = editable && !auto && fcmApps != null,
                    ) { confirmAllowAll = true }
                }
            }
        }
        }
    }
    if (isCoui) {
        CouiScaffold(
            containerColor = COUITheme.colorScheme.backgroundWithCard,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = {
                if (couiSnackbar != null) CouiSnackbarHost(state = couiSnackbar)
            },
            topBar = {
                SmallTopAppBar(
                    title = stringResource(R.string.settings),
                    color = if (showGlow) Color.Transparent else COUITheme.colorScheme.backgroundWithCard,
                    scrollBehavior = couiScrollBehavior,
                    glow = if (showGlow) {
                        {
                            TopAppBarGlow(
                                backdrop = glowBackdrop,
                                scrollOffsetPx = scrollOffsetPx,
                                isDark = COUITheme.colorScheme.isDark,
                                baseColor = COUITheme.colorScheme.backgroundWithCard,
                                enabled = true,
                            )
                        }
                    } else null,
                    navigationIcon = {
                        CouiIconButton(onClick = onBack) {
                            CouiIcon(
                                imageVector = COUIIcons.Back,
                                contentDescription = stringResource(R.string.back),
                                tint = COUITheme.colorScheme.labelPrimary,
                            )
                        }
                    },
                )
            },
            content = content,
        )
    } else {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.settings)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back)) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                )
            },
            content = content,
        )
    }
    if (confirmAllowAll && fcmApps != null) {
        if (isCoui) {
            CouiConfirmDialog(
                title = stringResource(R.string.allow_all_confirm),
                summary = stringResource(R.string.allow_all_confirm_hint, fcmApps.size),
                onDismiss = { confirmAllowAll = false },
                negativeText = stringResource(R.string.cancel),
                onNegative = { confirmAllowAll = false },
                positiveText = stringResource(R.string.allow),
                onPositive = {
                    confirmAllowAll = false
                    actions.allowAllFcm()
                },
            )
        } else AlertDialog(
            onDismissRequest = { confirmAllowAll = false },
            title = { Text(stringResource(R.string.allow_all_confirm)) },
            text = { Text(stringResource(R.string.allow_all_confirm_hint, fcmApps.size)) },
            confirmButton = {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.allow),
    onClick = {
                    confirmAllowAll = false
                    actions.allowAllFcm()
                },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
)
            },
            dismissButton = { com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.cancel),
    onClick = { confirmAllowAll = false },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
) },
        )
    }
}

@Composable
private fun SettingIcon(icon: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(icon: Int, title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    if (AquamorphicTheme.colors.isCoui) {
        SwitchPreference(
            checked = checked,
            onCheckedChange = onChange,
            title = title,
            summary = summary,
            startAction = {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = COUITheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            },
            enabled = enabled,
        )
        return
    }
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { SettingIcon(icon) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(summary) },
        trailingContent = { AppSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

@Composable
private fun ActionRow(
    icon: Int,
    title: String,
    summary: String,
    enabled: Boolean = true,
    trailing: Int? = null,
    onClick: () -> Unit,
) {
    if (AquamorphicTheme.colors.isCoui) {
        ArrowPreference(
            title = title,
            summary = summary,
            startAction = {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = if (enabled) COUITheme.colorScheme.primary
                    else COUITheme.colorScheme.disabledNeutral,
                    modifier = Modifier.size(24.dp),
                )
            },
            enabled = enabled,
            onClick = onClick,
        )
        return
    }
    val alpha = if (enabled) 1f else 0.38f
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            supportingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
        ),
        leadingContent = { SettingIcon(icon) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(summary) },
        trailingContent = trailing?.let { { SettingIcon(it) } },
    )
}
