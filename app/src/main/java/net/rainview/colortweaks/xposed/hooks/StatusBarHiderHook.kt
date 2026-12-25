package net.rainview.colortweaks.xposed.hooks

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import io.github.libxposed.api.XposedModule

/**
 * Mục "Ẩn thanh trạng thái" trong ColorTweaks: ẩn thanh trạng thái theo
 * từng app để giảm lưu ảnh OLED. Tự viết theo API Android công khai
 * (WindowInsetsController), không dùng mã nguồn của dự án gốc nào.
 * Chỉ chạy trong app người dùng đã chọn và đã tick phạm vi LSPosed.
 * Mặc định tắt.
 */
object StatusBarHiderHook {
    private const val TAG = "ColorTweaks-StatusBarHider"

    data class Config(
        val enabled: Boolean = false,
        val apps: Set<String> = emptySet(),
        val hideNav: Boolean = false,
        val edgeToEdge: Boolean = false,
        val autoHideSeconds: Int = 3,
    )

    fun readConfig(prefs: android.content.SharedPreferences): Config = Config(
        enabled = prefs.getBoolean("sb_enabled", false),
        apps = (prefs.getString("sb_apps", "") ?: "")
            .split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet(),
        hideNav = prefs.getBoolean("sb_hide_nav", false),
        edgeToEdge = prefs.getBoolean("sb_edge", false),
        autoHideSeconds = prefs.getInt("sb_delay", 3).coerceIn(1, 15),
    )

    fun init(module: XposedModule, packageName: String, config: () -> Config) {
        if (packageName == "com.oneplus.ace3v") return
        runCatching {
            val onResume = Activity::class.java.getDeclaredMethod("onResume")
            module.hook(onResume).intercept { chain ->
                val result = chain.proceed()
                (chain.thisObject as? Activity)?.let { apply(it, packageName, config) }
                result
            }
            val onPostCreate = Activity::class.java.getDeclaredMethod(
                "onPostCreate", Bundle::class.java,
            )
            module.hook(onPostCreate).intercept { chain ->
                val result = chain.proceed()
                (chain.thisObject as? Activity)?.let { apply(it, packageName, config) }
                result
            }
            // Ẩn ở onResume thường quá sớm: cửa sổ chưa có focus, app vẽ lại
            // thanh trạng thái sau đó (ColorOS/Compose hay gặp). Áp lại khi
            // cửa sổ nhận focus.
            val onFocus = Activity::class.java.getDeclaredMethod(
                "onWindowFocusChanged", Boolean::class.javaPrimitiveType,
            )
            module.hook(onFocus).intercept { chain ->
                val result = chain.proceed()
                if (chain.args.firstOrNull() == true) {
                    (chain.thisObject as? Activity)?.let { apply(it, packageName, config) }
                }
                result
            }
        }.onFailure {
            module.log(Log.ERROR, TAG, "Hook Activity failed", it)
        }
    }

    // Activities we actually hid bars on, with the config applied, so turning
    // the feature off (or unselecting the app) can restore them instead of
    // leaving the app fullscreen until it is killed. Weak keys: dead
    // activities drop out on their own.
    private val applied = java.util.WeakHashMap<Activity, Config>()

    private fun apply(activity: Activity, packageName: String, config: () -> Config) {
        val cfg = config()
        if (!cfg.enabled || packageName !in cfg.apps) {
            restore(activity)
            return
        }
        runCatching {
            val window = activity.window ?: return
            val previous = applied[activity]
            if (cfg.edgeToEdge) {
                window.setDecorFitsSystemWindows(false)
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (previous?.edgeToEdge == true) {
                window.setDecorFitsSystemWindows(true)
            }
            // Cờ toàn màn hình cổ điển: ColorOS tôn trọng chắc hơn
            // WindowInsetsController khi app tự quản thanh trạng thái.
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            if (!cfg.hideNav && previous?.hideNav == true) {
                window.insetsController?.show(WindowInsets.Type.navigationBars())
            }
            applied[activity] = cfg
            fun hideNow() {
                runCatching {
                    if (activity.isFinishing || activity.isDestroyed) return
                    // Re-check live config: a delayed hide must not re-hide bars
                    // after the user turned the feature off.
                    val current = config()
                    if (!current.enabled || packageName !in current.apps) {
                        restore(activity)
                        return
                    }
                    var types = WindowInsets.Type.statusBars()
                    if (current.hideNav) types = types or WindowInsets.Type.navigationBars()
                    val w = activity.window ?: return
                    w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                    w.insetsController?.apply {
                        systemBarsBehavior =
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(types)
                    }
                }
            }
            hideNow()
            // App có thể hiện lại thanh sau khi vẽ xong; ẩn lại vài nhịp đầu
            // và sau thời gian tự ẩn người dùng đặt (vuốt mép hiện tạm).
            val handler = Handler(Looper.getMainLooper())
            listOf(300L, 1000L, cfg.autoHideSeconds * 1000L).forEach { delay ->
                handler.postDelayed({ hideNow() }, delay)
            }
        }
    }

    /** Undo what apply() did to this activity; no-op if we never hid its bars. */
    private fun restore(activity: Activity) {
        val previous = applied.remove(activity) ?: return
        runCatching {
            val window = activity.window ?: return
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            var types = WindowInsets.Type.statusBars()
            if (previous.hideNav) types = types or WindowInsets.Type.navigationBars()
            window.insetsController?.show(types)
            if (previous.edgeToEdge) window.setDecorFitsSystemWindows(true)
        }
    }
}
