package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import com.quicktoolbox.kt.ui.SystemTabScreen
import io.github.suqi8.coui.kmp.theme.COUITheme
import net.rainview.colortweaks.config.UiSettingsState
import net.rainview.colortweaks.ui.CouiPage

/**
 * Mục Bảo trì trong ColorTweaks: dùng đúng khung CouiPage như các màn
 * ColorTweaks khác (tiêu đề cách nút quay lại, nền COUI, AMOLED đen tuyền
 * khi chọn), nội dung giữ logic cũ của tab Hệ thống app chính.
 */
@Composable
fun MaintenanceScreen(uiSettings: UiSettingsState, onBack: () -> Unit) {
    var refreshKey by remember { mutableIntStateOf(0) }
    // Hàm loadCache thật của SystemTabScreen đăng ký qua callback;
    // pull-to-refresh chờ đúng hàm này xong mới tắt cờ làm mới.
    var loadCacheAction by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    val scope = rememberCoroutineScope()
    CouiPage(
        title = "Bảo trì",
        onBack = onBack,
        useLargeTitle = false,
        isRefreshing = refreshState.isRefreshing,
        onRefresh = {
            val action = loadCacheAction
            if (action != null) {
                scope.launch { refreshState.run { action() } }
            } else {
                // Chưa đăng ký được (hiếm): nạp lại qua refreshKey như cũ.
                refreshKey++
                scope.launch { refreshState.run { } }
            }
        },
    ) {
        item(key = "maintenance_content") {
            OneplusGuardTheme(
                // Theo chủ đề đã chọn (ép sáng/tối), không chỉ theo hệ thống.
                darkTheme = when (uiSettings.colorModeIndex) {
                    1 -> false
                    2 -> true
                    else -> isSystemInDarkTheme()
                },
                amoledDark = uiSettings.isAmoled,
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(COUITheme.colorScheme.background)
                ) {
                    SystemTabScreen(
                        Modifier.fillMaxWidth(),
                        refreshKey = refreshKey,
                        maintenanceOnly = true,
                        onLoadCacheReady = { loadCacheAction = it },
                    )
                }
            }
        }
    }
}
