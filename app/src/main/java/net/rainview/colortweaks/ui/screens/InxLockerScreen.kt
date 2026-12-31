package net.rainview.colortweaks.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.padding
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
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.PrefKeys
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.download.DownloadSettings
import net.rainview.colortweaks.ui.CouiPage

/**
 * Mục "InxLocker" trong ColorTweaks: chuyển hướng yêu cầu cài/gỡ ứng dụng
 * sang trình cài đặt đã chọn (tính năng theo Chimioo/InxLocker, GPL-3.0).
 * Pref nhóm colortweaks_prefs, key tiền tố inx_, mặc định tắt toàn bộ.
 */
@Composable
fun InxLockerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Chỉ-đọc khi service chưa bind: đọc hiển thị từ file local (cùng
    // backing store với remote prefs). Mọi đường ghi vẫn qua
    // XposedBridgeState.remotePrefs (saveBool/selectInstaller) và đã
    // chặn khi null — không bao giờ ghi qua object prefs này.
    val prefs = XposedBridgeState.remotePrefs
        ?: context.getSharedPreferences(PrefKeys.REMOTE_PREFS_NAME, Context.MODE_PRIVATE)
    val serviceBound = XposedBridgeState.isServiceBound
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)

    fun boolState(key: String) = mutableStateOf(prefs?.getBoolean(key, false) ?: false)

    var master by remember { boolState("inx_enabled") }
    var interceptUninstall by remember { boolState("inx_intercept_uninstall") }
    var interceptSession by remember { boolState("inx_intercept_session") }
    var forceComponent by remember { boolState("inx_force_component") }
    var installerPkg by remember {
        mutableStateOf(prefs?.getString("inx_installer_pkg", "") ?: "")
    }
    var installerActivity by remember {
        mutableStateOf(prefs?.getString("inx_installer_activity", "") ?: "")
    }

    // Danh sách trình cài đặt trên máy: activity xử lý cài APK.
    val installers = remember {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(Uri.parse("content://inx/probe.apk"),
                "application/vnd.android.package-archive")
        }
        val probeView = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://inx/probe.apk"),
                "application/vnd.android.package-archive")
        }
        (pm.queryIntentActivities(probe, PackageManager.MATCH_ALL) +
            pm.queryIntentActivities(probeView, PackageManager.MATCH_ALL))
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName to it.name }
            .map { Triple(it.loadLabel(pm).toString(), it.packageName, it.name) }
            // Trình cài đặt đang chọn lên đầu (quy tắc chung toàn app);
            // đóng băng theo lựa chọn lúc mở màn để hàng không nhảy khi bấm.
            .sortedWith(
                compareByDescending<Triple<String, String, String>> {
                    it.second == installerPkg && it.third == installerActivity
                }.thenBy { it.first.lowercase() },
            )
    }

    fun saveBool(key: String, value: Boolean, assign: (Boolean) -> Unit) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) {
            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
            return
        }
        current.edit().putBoolean(key, value).apply()
        assign(value)
        DownloadSettings.saveInstaller(
            context = context,
            packageName = installerPkg,
            activityName = installerActivity,
            enabled = master,
            forceComponent = forceComponent,
        )
    }

    fun selectInstaller(pkg: String, activity: String) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) {
            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
            return
        }
        current.edit()
            .putString("inx_installer_pkg", pkg)
            .putString("inx_installer_activity", activity)
            .apply()
        installerPkg = pkg
        installerActivity = activity
        // Trình cài đặt đã chọn có thể nằm ngoài phạm vi LSPosed hiện tại:
        // gửi yêu cầu thêm phạm vi ngay, LSPosed từ chối thì người dùng tick tay.
        XposedBridgeState.requestScope(pkg) { _, message ->
            scope.launch { snackbarHostState.showSnackbar(message) }
        }
        DownloadSettings.saveInstaller(
            context = context,
            packageName = pkg,
            activityName = activity,
            enabled = master,
            forceComponent = forceComponent,
        )
    }

    CouiPage(
        title = stringResource(R.string.ct_inx_name),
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

        item(key = "master") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_inx_master_title),
                            summary = stringResource(R.string.ct_inx_master_summary),
                            checked = master,
                            enabled = serviceBound,
                            onCheckedChange = { saveBool("inx_enabled", it) { v -> master = v } },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_inx_uninstall_title),
                            summary = stringResource(R.string.ct_inx_uninstall_summary),
                            checked = interceptUninstall,
                            enabled = serviceBound,
                            onCheckedChange = {
                                saveBool("inx_intercept_uninstall", it) { v -> interceptUninstall = v }
                            },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_inx_session_title),
                            summary = stringResource(R.string.ct_inx_session_summary) +
                                ". Cảnh báo: cài qua phiên (CH Play, APK tách) có thể lỗi " +
                                "khi chuyển hướng màn xác nhận này; chỉ bật khi thật cần.",
                            checked = interceptSession,
                            enabled = serviceBound,
                            onCheckedChange = {
                                saveBool("inx_intercept_session", it) { v -> interceptSession = v }
                            },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = stringResource(R.string.ct_inx_force_title),
                            summary = stringResource(R.string.ct_inx_force_summary),
                            checked = forceComponent,
                            enabled = serviceBound,
                            onCheckedChange = {
                                saveBool("inx_force_component", it) { v -> forceComponent = v }
                            },
                        )
                    }
                }
            }
        }

        item(key = "installer_title") {
            PreferenceCategory(title = stringResource(R.string.ct_inx_installer_title), marginStartType = PreferenceCategoryMarginStartType.Small)
        }
        item(key = "installer_list") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                // Danh sách chọn app dùng chung (mẫu FCMfix): trình cài
                // đặt đang chọn lên đầu + dấu tick chọn một; danh sách
                // ngắn nên AlphabetIndexBar tự ẩn (dưới 12 mục).
                com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                    entries = installers.map { (label, pkg, activity) ->
                        val selected = pkg == installerPkg && activity == installerActivity
                        com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                            key = "$pkg/$activity",
                            pkg = pkg,
                            label = label,
                            subtitle = if (selected) {
                                stringResource(R.string.ct_inx_installer_selected, pkg)
                            } else {
                                pkg
                            },
                            selected = selected,
                            enabled = serviceBound,
                        )
                    },
                    onToggle = { entry, _ ->
                        val pkg = entry.key.substringBefore('/')
                        val activity = entry.key.substringAfter('/')
                        selectInstaller(pkg, activity)
                    },
                    trailingMode =
                        com.quicktoolbox.kt.guard.ui.components.AppListTrailingMode.MARK,
                    emptyText = stringResource(R.string.ct_inx_installer_empty),
                )
            }
        }
        item(key = "note") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        BasicComponent(
                            title = stringResource(R.string.ct_inx_note_title),
                            summary = stringResource(R.string.ct_inx_note_summary) +
                                " App bạn dùng để mở file APK (Files, Chrome, Zalo…) nếu chưa " +
                                "trong phạm vi thì vào LSPosed tick tay cho module này, rồi buộc " +
                                "dừng và mở lại app đó.",
                        )
                    }
                }
            }
        }
    }
}
