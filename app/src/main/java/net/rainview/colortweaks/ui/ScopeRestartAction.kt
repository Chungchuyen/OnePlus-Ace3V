package net.rainview.colortweaks.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.window.WindowDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.util.RootProcessHelper

@Composable
fun ScopeRestartAction(
    packageName: String,
    scopeName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRestartDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Bắt buộc WindowDialog: nút nằm trong actions của top bar CouiPage,
    // ngoài vùng cấp LocalPanelMaterialBlur và có thể bị dispose khi bar
    // thu gọn; OverlayDialog ở đây không blur và dễ mất dialog. Window*
    // mở cửa sổ riêng, không lấy blur trang theo Skill COUI.
    WindowDialog(
        show = showRestartDialog,
        title = stringResource(R.string.ct_scope_restart_dialog_title, scopeName),
        summary = stringResource(R.string.ct_scope_restart_dialog_summary, packageName),
        onDismissRequest = { showRestartDialog = false },
    ) {
        DialogButtonBar(
            negative = DialogButtonBarAction(stringResource(R.string.ct_common_cancel)) {
                showRestartDialog = false
            },
            positive = DialogButtonBarAction(
                stringResource(R.string.ct_common_confirm),
                recommended = true,
            ) {
                showRestartDialog = false
                busy = true
                scope.launch {
                    val result = try {
                        withContext(Dispatchers.IO) {
                            RootProcessHelper.restartPackage(packageName)
                        }
                    } finally {
                        busy = false
                    }
                    result.onSuccess {
                        Toast.makeText(
                            context,
                            context.getString(R.string.ct_scope_restart_success, scopeName),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure { err ->
                        val msg = err.message ?: err.javaClass.simpleName
                        Toast.makeText(
                            context,
                            context.getString(R.string.ct_scope_restart_failed, msg),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }

    IconButton(
        enabled = !busy,
        onClick = {
            busy = true
            scope.launch {
                val runningResult = try {
                    withContext(Dispatchers.IO) {
                        RootProcessHelper.isPackageRunning(packageName)
                    }
                } finally {
                    busy = false
                }
                runningResult.onSuccess { running ->
                    if (running) {
                        showRestartDialog = true
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.ct_scope_not_running, scopeName),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }.onFailure { err ->
                    val msg = err.message ?: err.javaClass.simpleName
                    Toast.makeText(
                        context,
                        context.getString(R.string.ct_scope_restart_failed, msg),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        },
    ) {
        if (busy) {
            com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
        } else {
            Icon(
                imageVector = COUIIcons.Refresh,
                contentDescription = stringResource(R.string.ct_action_restart_scope),
                tint = COUITheme.colorScheme.labelPrimary,
            )
        }
    }
}
