package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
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

@Composable
fun SystemFrameworkScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val disableAppStartConfirm = XposedBridgeState.sysDisableAppStartConfirm
    val disableMiniProgramConfirm = XposedBridgeState.sysDisableMiniProgramConfirm
    val serviceBound = XposedBridgeState.isServiceBound
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)
    val scopeName = remember(context) {
        ScopeRegistry.resolveLabel(context, PrefKeys.SYSTEM_FRAMEWORK_PKG, R.string.ct_scope_sys_name)
    }

    CouiPage(
        title = scopeName,
        modifier = modifier,
        onBack = onBack,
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

        item(key = "launch_control") {
            PreferenceCategory(title = stringResource(R.string.ct_scope_sys_category_launch), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_scope_sys_app_start_title),
                            summary = stringResource(R.string.ct_scope_sys_app_start_summary),
                            checked = disableAppStartConfirm,
                            enabled = serviceBound,
                            onCheckedChange = { checked ->
                                val saved = XposedBridgeState.setSysDisableAppStartConfirm(checked)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                }
                            },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_scope_sys_mini_program_title),
                            summary = stringResource(R.string.ct_scope_sys_mini_program_summary),
                            checked = disableMiniProgramConfirm,
                            enabled = serviceBound,
                            onCheckedChange = { checked ->
                                val saved = XposedBridgeState.setSysDisableMiniProgramConfirm(checked)
                                if (!saved) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
