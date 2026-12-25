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
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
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
        item(key = "appearance") {
            SmallTitle(text = stringResource(R.string.ct_settings_category_appearance))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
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

        item(key = "integration") {
            SmallTitle(text = stringResource(R.string.ct_settings_category_integration))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.ct_settings_module_entry_title),
                    summary = stringResource(R.string.ct_settings_module_entry_summary),
                    checked = showModuleEntry,
                    onCheckedChange = { enabled ->
                        if (!XposedBridgeState.setSettingsShowModuleEntry(enabled)) {
                            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                        }
                    },
                )
            }
        }

        item(key = "about") {
            SmallTitle(text = stringResource(R.string.ct_settings_category_about))
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                BasicComponent(
                    title = stringResource(R.string.ct_settings_about_version),
                    summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                )
                BasicComponent(
                    title = stringResource(R.string.ct_settings_about_developer),
                    summary = stringResource(R.string.ct_settings_about_developer_value),
                )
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
                BasicComponent(
                    title = stringResource(R.string.ct_settings_about_api),
                    summary = frameworkSummary,
                )
                ArrowPreference(
                    title = stringResource(R.string.ct_settings_about_credits_title),
                    summary = stringResource(R.string.ct_settings_about_credits_summary),
                    onClick = onOpenCredits,
                )
            }
        }
    }
}
