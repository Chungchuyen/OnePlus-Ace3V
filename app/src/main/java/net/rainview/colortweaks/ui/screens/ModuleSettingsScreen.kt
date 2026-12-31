package net.rainview.colortweaks.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.UiSettingsState
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.CouiPage

@Composable
fun ModuleSettingsScreen(
    uiSettings: UiSettingsState,
    onOpenCredits: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)
    val serviceBound = XposedBridgeState.isServiceBound
    val openUrlFailedMsg = stringResource(R.string.ct_credits_open_url_failed)
    val repoUrl = stringResource(R.string.ct_settings_about_repo_url)
    val showModuleEntry = XposedBridgeState.settingsShowModuleEntry
    val frameworkInfo = XposedBridgeState.hostFrameworkInfo ?: XposedBridgeState.service?.let {
        Triple(it.frameworkName, it.frameworkVersion, it.apiVersion)
    }
    val frameworkSummary = if (frameworkInfo != null) {
        stringResource(
            R.string.ct_settings_about_framework_value,
            frameworkInfo.first,
            frameworkInfo.second,
            frameworkInfo.third,
        )
    } else {
        stringResource(R.string.ct_settings_about_api_value_inactive)
    }

    CouiPage(
        title = stringResource(R.string.ct_settings_title),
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

        item(key = "appearance") {
            PreferenceCategory(title = stringResource(R.string.ct_settings_category_appearance), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        OverlayDropdownPreference(
                            title = stringResource(R.string.ct_settings_theme_mode),
                            items = listOf(
                                stringResource(R.string.ct_settings_theme_system),
                                stringResource(R.string.ct_settings_theme_light),
                                stringResource(R.string.ct_settings_theme_dark),
                            ),
                            selectedIndex = uiSettings.colorModeIndex,
                            onSelectedIndexChange = uiSettings::updateColorMode,
                        )
                    }
                }
            }
        }

        item(key = "integration") {
            PreferenceCategory(title = stringResource(R.string.ct_settings_category_integration), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_settings_module_entry_title),
                            summary = stringResource(R.string.ct_settings_module_entry_summary),
                            checked = showModuleEntry,
                            enabled = serviceBound,
                            onCheckedChange = { enabled ->
                                if (!XposedBridgeState.setSettingsShowModuleEntry(enabled)) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                }
                            },
                        )
                    }
                }
            }
        }

        item(key = "about") {
            PreferenceCategory(title = stringResource(R.string.ct_settings_category_about), marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        BasicComponent(
                            title = stringResource(R.string.ct_settings_about_version),
                            summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        )
                    }
                    item {
                        BasicComponent(
                            title = stringResource(R.string.ct_settings_about_developer),
                            summary = stringResource(R.string.ct_settings_about_developer_value),
                        )
                    }
                    item {
                        ArrowPreference(
                            title = stringResource(R.string.ct_settings_about_repo_title),
                            summary = repoUrl,
                            onClick = {
                                runCatching {
                                    uriHandler.openUri(repoUrl)
                                }.onFailure {
                                    scope.launch { snackbarHostState.showSnackbar(openUrlFailedMsg) }
                                }
                            },
                        )
                    }
                    item {
                        BasicComponent(
                            title = stringResource(R.string.ct_settings_about_api),
                            summary = frameworkSummary,
                        )
                    }
                    item {
                        ArrowPreference(
                            title = stringResource(R.string.ct_settings_about_credits_title),
                            summary = stringResource(R.string.ct_settings_about_credits_summary),
                            onClick = onOpenCredits,
                        )
                    }
                }
            }
        }
    }
}
