package com.quicktoolbox.kt.volume

import android.content.SharedPreferences

/**
 * Cấu hình module nhỏ "Bảng âm lượng" (Premium, v1.4.7): tùy biến bảng
 * âm lượng SystemUI. Cơ chế viết riêng theo ý tưởng tùy biến, không chép
 * code ColorGlass (giấy phép MITNC-1.1 không chuẩn). Nhóm remote prefs
 * riêng [GROUP], key tiền tố vp_, mặc định tắt toàn bộ; chỉ dùng phạm vi
 * com.android.systemui đã có sẵn, không thêm phạm vi mới.
 */
object VolumePanelPrefs {
    const val GROUP = "volume_panel"

    const val KEY_ENABLED = "vp_enabled"
    const val KEY_SIDE = "vp_side" // 0 = trái, 1 = phải (gốc)
    const val KEY_VERTICAL = "vp_vertical" // 0..100, 50 = giữa (gốc)
    const val KEY_LEN_PORTRAIT = "vp_len_portrait" // 80..120 (%)
    const val KEY_LEN_LANDSCAPE = "vp_len_landscape" // 80..120 (%)
    const val KEY_CORNER = "vp_corner" // 0..48 dp, 0 = giữ bo gốc
    const val KEY_HIDE_NAME = "vp_hide_name"
    const val KEY_QUICK_BUTTONS = "vp_quick_buttons"

    data class Config(
        val enabled: Boolean = false,
        val side: Int = 1,
        val vertical: Int = 50,
        val lenPortrait: Int = 100,
        val lenLandscape: Int = 100,
        val corner: Int = 0,
        val hideName: Boolean = false,
        val quickButtons: Boolean = false,
    )

    fun read(prefs: SharedPreferences): Config = Config(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        side = prefs.getInt(KEY_SIDE, 1).coerceIn(0, 1),
        vertical = prefs.getInt(KEY_VERTICAL, 50).coerceIn(0, 100),
        lenPortrait = prefs.getInt(KEY_LEN_PORTRAIT, 100).coerceIn(80, 120),
        lenLandscape = prefs.getInt(KEY_LEN_LANDSCAPE, 100).coerceIn(80, 120),
        corner = prefs.getInt(KEY_CORNER, 0).coerceIn(0, 48),
        hideName = prefs.getBoolean(KEY_HIDE_NAME, false),
        quickButtons = prefs.getBoolean(KEY_QUICK_BUTTONS, false),
    )
}
