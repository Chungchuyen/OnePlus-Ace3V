package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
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
    val serviceBound = XposedBridgeState.remotePrefs != null
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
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
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    BasicComponent(
                        title = stringResource(R.string.ct_home_status_inactive),
                        summary = unavailableMsg,
                    )
                }
            }
        }

        item(key = "app_manager") {
            SmallTitle(text = stringResource(R.string.ct_scope_settings_category_app_manager))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_scope_settings_show_system_title),
                    summary = stringResource(R.string.ct_scope_settings_show_system_summary),
                    checked = defaultShowSystemApps,
                    onCheckedChange = { checked ->
                        val saved = XposedBridgeState.setSettingsDefaultShowSystemApps(checked)
                        if (!saved) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
                SwitchPreference(
                    title = stringResource(R.string.ct_scope_settings_show_app_size_title),
                    summary = stringResource(R.string.ct_scope_settings_show_app_size_summary),
                    checked = showAppSize,
                    onCheckedChange = { checked ->
                        val saved = XposedBridgeState.setSettingsShowAppSize(checked)
                        if (!saved) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
            }
        }

        item(key = "app_details") {
            SmallTitle(text = stringResource(R.string.ct_scope_settings_category_app_details))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_scope_settings_disable_no_pwd_title),
                    summary = stringResource(R.string.ct_scope_settings_disable_no_pwd_summary),
                    checked = disableWithoutPassword,
                    onCheckedChange = { checked ->
                        val saved = XposedBridgeState.setSettingsDisableAppWithoutPassword(checked)
                        if (!saved) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
            }
        }

        item(key = "system_update") {
            SmallTitle(text = stringResource(R.string.ct_scope_settings_category_system_update))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.ct_scope_settings_system_update_title),
                    summary = stringResource(R.string.ct_scope_settings_system_update_summary),
                    items = otaVisibilityItems,
                    selectedIndex = systemUpdateMode.coerceIn(0, 2),
                    onSelectedIndexChange = { mode ->
                        val saved = XposedBridgeState.setSettingsSystemUpdateMode(mode)
                        if (!saved) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
            }
        }

        item(key = "about_device") {
            SmallTitle(text = stringResource(R.string.ct_scope_settings_category_about_device))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.ct_scope_settings_ota_card_title),
                    summary = stringResource(R.string.ct_scope_settings_ota_card_summary),
                    items = otaVisibilityItems,
                    selectedIndex = otaCardMode.coerceIn(0, 2),
                    onSelectedIndexChange = { mode ->
                        val saved = XposedBridgeState.setSettingsOtaCardMode(mode)
                        if (!saved) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
            }
        }
    }
}
