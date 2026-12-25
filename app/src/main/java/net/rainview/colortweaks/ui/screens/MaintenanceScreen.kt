package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    CouiPage(
        title = "Bảo trì",
        onBack = onBack,
        useLargeTitle = false,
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
                uiStyle = uiSettings.sharedStyle,
                accent = uiSettings.sharedAccent
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(COUITheme.colorScheme.background)
                ) {
                    SystemTabScreen(Modifier.fillMaxWidth(), maintenanceOnly = true)
                }
            }
        }
    }
}
