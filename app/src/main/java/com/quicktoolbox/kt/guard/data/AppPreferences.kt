package com.quicktoolbox.kt.guard.data

import android.content.Context
import com.quicktoolbox.kt.UiPrefs

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

enum class AppLanguage {
    VI,
    EN
}

/**
 * Tuỳ chọn của Guard. Chủ đề / ngôn ngữ / kiểu giao diện / màu accent KHÔNG còn lưu
 * riêng nữa mà dùng chung với app chính qua [UiPrefs] (sửa một bên, bên kia tự theo).
 * Chỉ các tuỳ chọn riêng của Guard (ARB tự động, rung, bản cập nhật đã bỏ qua) mới
 * nằm trong "oneplus_guard_prefs".
 */
class AppPreferences(private val context: Context) {

    private val prefs = context.getSharedPreferences("oneplus_guard_prefs", Context.MODE_PRIVATE)

    init {
        seedSharedFromLegacy()
    }

    /**
     * Bản cũ Guard lưu chủ đề + ngôn ngữ riêng. Lần đầu sau khi cập nhật, nếu
     * [UiPrefs] chưa có thì chép sang với rev = 0 (mốc cũ nhất): app chính có
     * localStorage cũ sẽ thắng ở lần đồng bộ đầu, còn nếu người dùng sửa ngay
     * trong Guard thì mốc mới sẽ thắng ở mọi nơi.
     */
    private fun seedSharedFromLegacy() {
        val shared = UiPrefs.read(context)
        if (!shared.has("theme") && prefs.contains(KEY_THEME_MODE)) {
            val mode = runCatching {
                ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: "")
            }.getOrDefault(ThemeMode.SYSTEM)
            val theme = when {
                mode == ThemeMode.AMOLED ||
                    (mode == ThemeMode.DARK && prefs.getBoolean(KEY_AMOLED_DARK, false)) -> "amoled"
                mode == ThemeMode.LIGHT -> "light"
                mode == ThemeMode.DARK -> "dark"
                else -> "auto"
            }
            UiPrefs.write(context, "theme", theme, rev = 0L)
        }
        if (!shared.has("lang") && prefs.contains(KEY_LANGUAGE)) {
            val lang = prefs.getString(KEY_LANGUAGE, AppLanguage.VI.name)
                ?.lowercase()?.takeIf { it == "vi" || it == "en" } ?: "vi"
            UiPrefs.write(context, "lang", lang, rev = 0L)
        }
    }

    fun getThemeMode(): ThemeMode = when (UiPrefs.read(context)["theme"]) {
        "light" -> ThemeMode.LIGHT
        "dark" -> ThemeMode.DARK
        "amoled" -> ThemeMode.AMOLED
        else -> ThemeMode.SYSTEM
    }

    fun setThemeMode(mode: ThemeMode) {
        val theme = when (mode) {
            ThemeMode.SYSTEM -> "auto"
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK -> "dark"
            ThemeMode.AMOLED -> "amoled"
        }
        UiPrefs.write(context, "theme", theme)
    }

    fun getLanguage(): AppLanguage =
        if (UiPrefs.read(context)["lang"] == "en") AppLanguage.EN else AppLanguage.VI

    fun setLanguage(language: AppLanguage) {
        UiPrefs.write(context, "lang", language.name.lowercase())
    }

    fun isAmoledDark(): Boolean = getThemeMode() == ThemeMode.AMOLED

    fun setAmoledDark(enabled: Boolean) {
        // Giữ tương thích với chỗ gọi cũ: bật = chủ đề AMOLED, tắt = về Tối.
        if (enabled) setThemeMode(ThemeMode.AMOLED)
        else if (isAmoledDark()) setThemeMode(ThemeMode.DARK)
    }

    /** Kiểu giao diện dùng chung: "m3" | "coui" (giá trị cũ "apple" tự chuyển thành coui ở UiPrefs). */
    fun getUiStyle(): String = UiPrefs.read(context)["style"]

    fun setUiStyle(style: String) {
        UiPrefs.write(context, "style", style)
    }

    /** Màu accent dùng chung: 6 ký tự hex, "" = mặc định. */
    fun getAccent(): String = UiPrefs.read(context)["accent"]

    fun setAccent(accent: String) {
        UiPrefs.write(context, "accent", accent)
    }

    fun isAutoArbDetection(): Boolean = prefs.getBoolean(KEY_AUTO_ARB, true)

    fun setAutoArbDetection(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ARB, enabled).apply()
    }

    fun isHapticEnabled(): Boolean = prefs.getBoolean(KEY_HAPTIC, true)

    fun setHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC, enabled).apply()
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_AUTO_ARB = "auto_arb_detection"
        private const val KEY_HAPTIC = "haptic_enabled"
    }
}
