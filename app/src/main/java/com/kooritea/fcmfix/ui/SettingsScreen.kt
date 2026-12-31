package com.kooritea.fcmfix.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import io.github.suqi8.coui.kmp.basic.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.components.CouiConfirmDialog
import com.quicktoolbox.kt.guard.ui.components.couiRecord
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

@Composable
fun SettingsScreen(
    state: AppUiState,
    actions: AppActions,
    nav: Navigation,
    onBack: () -> Unit,
    snackbar: CouiSnackbarHostState? = null,
    backdrop: LayerBackdrop? = null,
) {
    val config = state.config
    val editable = config != null && !state.configReadOnly
    var confirmAllowAll by rememberSaveable { mutableStateOf(false) }
    val fcmApps = state.apps?.filter { it.includeFcm }
    // Kính mờ đầu trang như Coogle (v1.4.0): backdrop riêng ghi danh sách,
    // thanh trên trong suốt + TopAppBarGlow khi đã cuộn.
    val couiScrollBehavior = COUIScrollBehavior()
    val glowBackdrop = rememberCouiBackdrop()
    val showGlow = glowBackdrop != null
    val glowFloor = com.quicktoolbox.kt.guard.ui.components.glowFloorPx()
    val content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        // Màn công tắc cấu hình tĩnh: không gắn pull to refresh giả
        // (v1.5.1). Ghi backdrop lên Box bao ngoài, không ghi thẳng
        // LazyColumn (chồng chữ/mất kính đầu trang).
        Box(
            Modifier.fillMaxSize()
                .couiRecord(if (showGlow) glowBackdrop else backdrop)
        ) {
        LazyColumn(
            Modifier.fillMaxSize()
                .nestedScroll(couiScrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = 24.dp),
        ) {
            if (state.configReadOnly) {
                item { NoteText(stringResource(R.string.prefs_readonly_reboot)) }
            }
            item { SectionHeader(stringResource(R.string.push)) }
            item {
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
            }
            item { SectionHeader(stringResource(R.string.tab_apps)) }
            item {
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
            }
        }
        }
    }
    CouiScaffold(
        containerColor = COUITheme.colorScheme.backgroundWithCard,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            if (snackbar != null) CouiSnackbarHost(state = snackbar)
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
                            scrollOffsetPx = {
                                maxOf(couiScrollBehavior.state.glowScrollOffsetPx, glowFloor)
                            },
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
    if (confirmAllowAll && fcmApps != null) {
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
    }
}

@Composable
private fun SwitchRow(icon: Int, title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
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
}

@Composable
private fun ActionRow(
    icon: Int,
    title: String,
    summary: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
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
}
