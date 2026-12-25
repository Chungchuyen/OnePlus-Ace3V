package com.kooritea.fcmfix.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    actions: AppActions,
    nav: Navigation,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
) {
    val config = state.config
    val editable = config != null
    var confirmAllowAll by rememberSaveable { mutableStateOf(false) }
    val fcmApps = state.apps?.filter { it.includeFcm }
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
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SectionHeader(stringResource(R.string.push)) }
            item {
                GroupCard {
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
                GroupCard {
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
    if (confirmAllowAll && fcmApps != null) {
        AlertDialog(
            onDismissRequest = { confirmAllowAll = false },
            title = { Text(stringResource(R.string.allow_all_confirm)) },
            text = { Text(stringResource(R.string.allow_all_confirm_hint, fcmApps.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAllowAll = false
                    actions.allowAllFcm()
                }) { Text(stringResource(R.string.allow)) }
            },
            dismissButton = { TextButton(onClick = { confirmAllowAll = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingIcon(icon: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(icon: Int, title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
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
