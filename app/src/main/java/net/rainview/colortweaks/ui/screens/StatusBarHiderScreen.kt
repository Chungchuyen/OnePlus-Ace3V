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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.launch
import net.rainview.colortweaks.config.PrefKeys
import net.rainview.colortweaks.config.XposedBridgeState
import net.rainview.colortweaks.ui.CouiPage

/**
 * Mục "Ẩn thanh trạng thái" trong ColorTweaks: chọn app để ẩn thanh trạng
 * thái (giảm lưu ảnh OLED), tùy chọn ẩn thanh điều hướng và tràn viền.
 * Giao diện COUI đồng bộ, tiếng Việt. App đã chọn cần tick thêm phạm vi
 * LSPosed cho module rồi buộc dừng/mở lại app đó.
 */
@Composable
fun StatusBarHiderScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Chỉ-đọc khi service chưa bind: đọc hiển thị từ file local (cùng
    // backing store với remote prefs). Mọi đường ghi (saveBool, dropdown
    // sb_delay, onToggle chọn app) vẫn qua XposedBridgeState.remotePrefs
    // và đã chặn khi null — không bao giờ ghi qua object prefs này.
    val prefs = XposedBridgeState.remotePrefs
        ?: context.getSharedPreferences(PrefKeys.REMOTE_PREFS_NAME, Context.MODE_PRIVATE)
    val serviceBound = XposedBridgeState.isServiceBound
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)

    var master by remember { mutableStateOf(prefs?.getBoolean("sb_enabled", false) ?: false) }
    var hideNav by remember { mutableStateOf(prefs?.getBoolean("sb_hide_nav", false) ?: false) }
    var edge by remember { mutableStateOf(prefs?.getBoolean("sb_edge", false) ?: false) }
    var delay by remember { mutableStateOf(prefs?.getInt("sb_delay", 3) ?: 3) }
    var selected by remember {
        mutableStateOf(
            (prefs?.getString("sb_apps", "") ?: "")
                .split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet(),
        )
    }

    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val apps = rememberPickedApps(context, showSystem)
    val visibleApps = remember(apps, query, selected) {
        filterPickedApps(apps, query, selected)
    }

    fun saveBool(key: String, value: Boolean, assign: (Boolean) -> Unit) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) {
            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
            return
        }
        current.edit().putBoolean(key, value).apply()
        assign(value)
    }

    CouiPage(
        title = "Ẩn thanh trạng thái",
        modifier = modifier,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) {
        if (!serviceBound) {
            item(key = "service_notice") {
                Card(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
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

        item(key = "sb_master") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        SwitchPreference(
                            title = "Bật ẩn thanh trạng thái",
                            summary = "Ẩn ở các app đã chọn bên dưới; vuốt mép trên để hiện tạm. " +
                                "Tắt hoặc bỏ chọn app: thanh trạng thái khôi phục khi quay lại app đó " +
                                "(nếu chưa, buộc dừng rồi mở lại app).",
                            checked = master,
                            enabled = serviceBound,
                            onCheckedChange = { saveBool("sb_enabled", it) { v -> master = v } },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = "Ẩn luôn thanh điều hướng",
                            summary = "Vuốt mép dưới để hiện tạm",
                            checked = hideNav,
                            enabled = serviceBound,
                            onCheckedChange = { saveBool("sb_hide_nav", it) { v -> hideNav = v } },
                        )
                    }
                    item {
                        SwitchPreference(
                            title = "Tràn viền qua camera",
                            summary = "Nội dung app tràn vào vùng camera đục lỗ",
                            checked = edge,
                            enabled = serviceBound,
                            onCheckedChange = { saveBool("sb_edge", it) { v -> edge = v } },
                        )
                    }
                    item {
                        OverlayDropdownPreference(
                            title = "Tự ẩn lại sau",
                            items = listOf("1 giây", "3 giây", "5 giây", "10 giây"),
                            selectedIndex = listOf(1, 3, 5, 10).indexOf(delay).coerceAtLeast(0),
                            enabled = serviceBound,
                            onSelectedIndexChange = { index ->
                                val next = listOf(1, 3, 5, 10)[index]
                                val current = XposedBridgeState.remotePrefs
                                if (current == null) {
                                    scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
                                } else {
                                    current.edit().putInt("sb_delay", next).apply()
                                    delay = next
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "sb_apps_title") { PreferenceCategory(title = "CHỌN ỨNG DỤNG", marginStartType = PreferenceCategoryMarginStartType.Small) }
        item(key = "sb_search") {
            AppSearchCard(
                query = query,
                onQueryChange = { query = it },
                showSystem = showSystem,
                onShowSystemChange = { showSystem = it },
            )
        }
        item(key = "sb_apps") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                // Danh sách chọn app dùng chung (mẫu FCMfix +
                // AlphabetIndexBar): đã chọn lên đầu, còn lại theo tên.
                com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                    entries = visibleApps.map { (label, pkg, _) ->
                        val scopes = XposedBridgeState.activeScopes
                        val missingScope = pkg in selected && scopes != null && pkg !in scopes
                        com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                            key = pkg,
                            pkg = pkg,
                            label = label,
                            subtitle = if (missingScope) {
                                "$pkg · CHƯA tick phạm vi LSPosed"
                            } else {
                                pkg
                            },
                            selected = pkg in selected,
                            enabled = serviceBound,
                        )
                    },
                    onToggle = { entry, on ->
                        val pkg = entry.key
                        val label = entry.label
                        val current = XposedBridgeState.remotePrefs
                        if (current == null) {
                            scope.launch {
                                snackbarHostState.showSnackbar(unavailableMsg)
                            }
                        } else {
                            val next = if (on) selected + pkg else selected - pkg
                            current.edit()
                                .putString("sb_apps", next.joinToString(","))
                                .apply()
                            selected = next
                            if (on) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        "Đang gửi yêu cầu LSPosed thêm phạm vi cho $label…",
                                    )
                                }
                                XposedBridgeState.requestScope(pkg) { _, message ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(message)
                                    }
                                }
                            }
                        }
                    },
                    emptyText = "Không tìm thấy ứng dụng",
                )
            }
        }
    }
}
