package net.rainview.colortweaks.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.DropdownDefaults
import io.github.suqi8.coui.kmp.basic.DropdownImpl
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.ListPopupColumn
import io.github.suqi8.coui.kmp.basic.ListPopupDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.More
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.window.WindowListPopup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.ConfigBackupManager
import net.rainview.colortweaks.config.ConfigImportResult

@Composable
fun ConfigBackupAction() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPopup by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = ConfigBackupManager.exportJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
            }
            result.onSuccess {
                Toast.makeText(
                    context,
                    context.getString(R.string.ct_config_export_success),
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.ct_config_export_failed,
                        err.message ?: err.javaClass.simpleName,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to open input stream")
                }
            }
            readResult.onSuccess { text ->
                val message = when (val importResult = ConfigBackupManager.importJson(text)) {
                    is ConfigImportResult.Success ->
                        context.getString(R.string.ct_config_import_success, importResult.appliedCount)
                    ConfigImportResult.PrefsUnavailable ->
                        context.getString(R.string.ct_prefs_unavailable)
                    ConfigImportResult.InvalidFormat ->
                        context.getString(R.string.ct_config_import_invalid)
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.ct_config_import_failed,
                        err.message ?: err.javaClass.simpleName,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val items = listOf(
        stringResource(R.string.ct_config_import_title),
        stringResource(R.string.ct_config_export_title),
    )

    Box {
        IconButton(onClick = { showPopup = true }) {
            Icon(
                imageVector = COUIIcons.More,
                contentDescription = stringResource(R.string.ct_action_config_backup),
                tint = COUITheme.colorScheme.labelPrimary,
            )
        }

        WindowListPopup(
            show = showPopup,
            popupPositionProvider = ListPopupDefaults.dropdownPositionProvider(
                verticalMargin = 8.dp,
                horizontalMargin = 12.dp,
            ),
            alignment = PopupPositionProvider.Align.BottomEnd,
            onDismissRequest = { showPopup = false },
        ) {
            ListPopupColumn {
                val colors = DropdownDefaults.dropdownColors()
                items.forEachIndexed { index, text ->
                    DropdownImpl(
                        text = text,
                        optionSize = items.size,
                        isSelected = false,
                        index = index,
                        dropdownColors = colors,
                        onSelectedIndexChange = { selected ->
                            showPopup = false
                            when (selected) {
                                0 -> importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                1 -> exportLauncher.launch(ConfigBackupManager.buildDefaultFileName())
                            }
                        },
                    )
                }
            }
        }
    }
}
