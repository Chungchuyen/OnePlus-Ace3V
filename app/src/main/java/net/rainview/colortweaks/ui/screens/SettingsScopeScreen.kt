package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.PrefKeys
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.CouiPage
import net.rainview.colortweaks.ui.ScopeRegistry
import net.rainview.colortweaks.ui.ScopeRestartAction

@Composable
fun SettingsScopeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val defaultShowSystemApps = XposedBridgeState.settingsDefaultShowSystemApps
    val showAppSize = XposedBridgeState.settingsShowAppSize
    val disableWithoutPassword = XposedBridgeState.settingsDisableAppWithoutPassword
    val otaCardMode = XposedBridgeState.settingsOtaCardMode
    val systemUpdateMode = XposedBridgeState.settingsSystemUpdateMode
    val serviceBound = XposedBridgeState.isServiceBound
    // v1.8.3: như SystemFrameworkScreen — nhóm vừa nhập thì xám đi nhưng
    // vẫn bấm được, bấm vào báo cần khởi động lại để áp dụng.
    val pendingReboot = XposedBridgeState.pendingReboot
    val rebootMsg = stringResource(R.string.pending_reboot_apply)
    val pendingNotice = stringResource(R.string.pending_reboot_notice)
    val pendingAlpha = if (pendingReboot) 0.45f else 1f
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)
    val scopeName = remember(context) {
        ScopeRegistry.resolveLabel(context, PrefKeys.SETTINGS_PKG, R.string.ct_scope_settings_name)
    }
    val otaVisibilityItems = listOf(
        stringResource(R.string.ct_scope_settings_ota_card_default),
        stringResource(R.string.ct_scope_settings_ota_card_force_show),
        stringResource(R.string.ct_scope_settings_ota_card_force_hide),
    )

    CouiPage(
        title = scopeName,
        modifier = modifier,
        onBack = onBack,
        actions = {
            ScopeRestartAction(
                packageName = PrefKeys.SETTINGS_PKG,
                scopeName = scopeName,
            )
        },
        snackbarHostState = snackbarHostState,
    ) {
        if (!serviceBound) {
            item(key = "service_notice") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                ) {
                    CardListGroup {
                        item {
                            BasicComponent(
                                title = stringResource(R.string.ct_home_status_inactive),
                                summary = "$unavailableMsg\n$readonlyMsg",
                            )
                        }
                    }
                }
            }
        }

        if (pendingReboot) {
            item(key = "pending_reboot_notice") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                ) {
                    CardListGroup {
                        item {
                            BasicComponent(
                                title = stringResource(R.string.pending_reboot_title),
                                summary = pendingNotice,
                            )
                        }
                    }
                }
            }
        }

        item(key = "app_manager") {
            PreferenceCategory(title = stringResource(R.string.ct_scope_settings_category_app_manager), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_scope_settings_show_system_title),
                            summary = stringResource(R.string.ct_scope_settings_show_system_summary),
                            checked = defaultShowSystemApps,
                            enabled = serviceBound,
                            modifier = Modifier.alpha(pendingAlpha),
                            onCheckedChange = { checked ->
                                val saved = XposedBridgeState.setSettingsDefaultShowSystemApps(checked)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else if (pendingReboot) {
                                    scope.launch { snackbarHostState.showSnackbar(rebootMsg) }
                                }
                            },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_scope_settings_show_app_size_title),
                            summary = stringResource(R.string.ct_scope_settings_show_app_size_summary),
                            checked = showAppSize,
                            enabled = serviceBound,
                            modifier = Modifier.alpha(pendingAlpha),
                            onCheckedChange = { checked ->
                                val saved = XposedBridgeState.setSettingsShowAppSize(checked)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else if (pendingReboot) {
                                    scope.launch { snackbarHostState.showSnackbar(rebootMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }

        item(key = "app_details") {
            PreferenceCategory(title = stringResource(R.string.ct_scope_settings_category_app_details), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_scope_settings_disable_no_pwd_title),
                            summary = stringResource(R.string.ct_scope_settings_disable_no_pwd_summary),
                            checked = disableWithoutPassword,
                            enabled = serviceBound,
                            modifier = Modifier.alpha(pendingAlpha),
                            onCheckedChange = { checked ->
                                val saved = XposedBridgeState.setSettingsDisableAppWithoutPassword(checked)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else if (pendingReboot) {
                                    scope.launch { snackbarHostState.showSnackbar(rebootMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }

        item(key = "system_update") {
            PreferenceCategory(title = stringResource(R.string.ct_scope_settings_category_system_update), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        OverlayDropdownPreference(
                            title = stringResource(R.string.ct_scope_settings_system_update_title),
                            summary = stringResource(R.string.ct_scope_settings_system_update_summary),
                            items = otaVisibilityItems,
                            selectedIndex = systemUpdateMode.coerceIn(0, 2),
                            enabled = serviceBound,
                            modifier = Modifier.alpha(pendingAlpha),
                            onSelectedIndexChange = { mode ->
                                val saved = XposedBridgeState.setSettingsSystemUpdateMode(mode)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else if (pendingReboot) {
                                    scope.launch { snackbarHostState.showSnackbar(rebootMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }

        item(key = "about_device") {
            PreferenceCategory(title = stringResource(R.string.ct_scope_settings_category_about_device), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        OverlayDropdownPreference(
                            title = stringResource(R.string.ct_scope_settings_ota_card_title),
                            summary = stringResource(R.string.ct_scope_settings_ota_card_summary),
                            items = otaVisibilityItems,
                            selectedIndex = otaCardMode.coerceIn(0, 2),
                            enabled = serviceBound,
                            modifier = Modifier.alpha(pendingAlpha),
                            onSelectedIndexChange = { mode ->
                                val saved = XposedBridgeState.setSettingsOtaCardMode(mode)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else if (pendingReboot) {
                                    scope.launch { snackbarHostState.showSnackbar(rebootMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
