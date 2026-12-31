package com.kooritea.fcmfix.ui.data

import android.app.BroadcastOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import com.kooritea.fcmfix.util.ConfigSnapshot
import io.github.libxposed.service.XposedService

/** The options in LSPosed's remote preferences; system_server reads them through ConfigSnapshot. */
data class ModuleConfig(
    /** Công tắc tổng FCMfix; cấu hình cũ chưa có khoá này thì mặc định bật. */
    val enabled: Boolean = true,
    val allowList: Set<String> = emptySet(),
    /** FCM apps unticked while auto-allow is on. */
    val excludeList: Set<String> = emptySet(),
    val autoAllowFcm: Boolean = false,
    /** disableAutoCleanNotification */
    val keepNotifications: Boolean = false,
    /** includeIceBoxDisableApp */
    val iceBox: Boolean = false,
    /** adaptiveWifiHeartbeat (ByteJuno 13.4); mặc định tắt. */
    val adaptiveWifiHeartbeat: Boolean = false,
) {
    /** Same rule as ConfigSnapshot.allows in system_server. */
    fun allows(packageName: String, includeFcm: Boolean): Boolean =
        enabled && (packageName in allowList || (autoAllowFcm && includeFcm && packageName !in excludeList))

    /** Allowed by the auto-allow switch rather than ticked by hand. */
    fun allowsAutomatically(packageName: String, includeFcm: Boolean): Boolean =
        packageName !in allowList && allows(packageName, includeFcm)

    /**
     * With auto-allow on, an FCM app is ticked by leaving the exclude list and unticked by
     * joining it; other apps use the manual allow list either way.
     */
    fun withAllowed(packageName: String, includeFcm: Boolean, allowed: Boolean): ModuleConfig {
        val automatic = autoAllowFcm && includeFcm
        return if (allowed) {
            copy(
                excludeList = excludeList - packageName,
                allowList = if (automatic) allowList else allowList + packageName,
            )
        } else {
            copy(
                allowList = allowList - packageName,
                excludeList = if (automatic) excludeList + packageName else excludeList,
            )
        }
    }
}

object ConfigStore {
    private const val PREFERENCES = "config"

    /** Binder call; throws when LSPosed cannot provide the preferences. */
    fun load(service: XposedService): ModuleConfig {
        val pref = service.getRemotePreferences(PREFERENCES)
        return ModuleConfig(
            enabled = pref.getBoolean(ConfigSnapshot.ENABLED, true),
            allowList = pref.getStringSet("allowList", null).orEmpty().toSet(),
            excludeList = pref.getStringSet("excludeList", null).orEmpty().toSet(),
            autoAllowFcm = pref.getBoolean(ConfigSnapshot.AUTO_ALLOW_FCM, false),
            keepNotifications = pref.getBoolean("disableAutoCleanNotification", false),
            iceBox = pref.getBoolean("includeIceBoxDisableApp", false),
            adaptiveWifiHeartbeat = pref.getBoolean(ConfigSnapshot.ADAPTIVE_WIFI_HEARTBEAT, false),
        )
    }

    /**
     * Đọc cấu hình từ file local shared_prefs/config.xml — cùng backing
     * store với remote prefs, đọc được kể cả khi service chưa bind. Trả
     * null khi file chưa có khóa nào (máy mới cài, chưa từng cấu hình).
     */
    fun loadLocal(context: Context): ModuleConfig? {
        val pref = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (pref.all.isEmpty()) return null
        return ModuleConfig(
            enabled = pref.getBoolean(ConfigSnapshot.ENABLED, true),
            allowList = pref.getStringSet("allowList", null).orEmpty().toSet(),
            excludeList = pref.getStringSet("excludeList", null).orEmpty().toSet(),
            autoAllowFcm = pref.getBoolean(ConfigSnapshot.AUTO_ALLOW_FCM, false),
            keepNotifications = pref.getBoolean("disableAutoCleanNotification", false),
            iceBox = pref.getBoolean("includeIceBoxDisableApp", false),
            adaptiveWifiHeartbeat = pref.getBoolean(ConfigSnapshot.ADAPTIVE_WIFI_HEARTBEAT, false),
        )
    }

    /**
     * Vá cấu hình remote vừa load bằng giá trị thật trên file local:
     * snapshot remote có thể rỗng (service chưa bind / daemon trả mặc định)
     * thì bản load ra toàn mặc định, lưu lại là ghi đè mất danh sách cho
     * phép. Khóa nào có trên đĩa thì lấy giá trị đĩa; khóa nào không có
     * thì giữ nguyên giá trị remote. File local rỗng thì trả nguyên cấu
     * hình hiện tại.
     */
    fun mergeWithLocal(context: Context, current: ModuleConfig): ModuleConfig {
        val pref = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (pref.all.isEmpty()) return current
        return current.copy(
            enabled = if (pref.contains(ConfigSnapshot.ENABLED)) pref.getBoolean(ConfigSnapshot.ENABLED, true) else current.enabled,
            allowList = if (pref.contains("allowList")) pref.getStringSet("allowList", null).orEmpty().toSet() else current.allowList,
            excludeList = if (pref.contains("excludeList")) pref.getStringSet("excludeList", null).orEmpty().toSet() else current.excludeList,
            autoAllowFcm = if (pref.contains(ConfigSnapshot.AUTO_ALLOW_FCM)) pref.getBoolean(ConfigSnapshot.AUTO_ALLOW_FCM, false) else current.autoAllowFcm,
            keepNotifications = if (pref.contains("disableAutoCleanNotification")) pref.getBoolean("disableAutoCleanNotification", false) else current.keepNotifications,
            iceBox = if (pref.contains("includeIceBoxDisableApp")) pref.getBoolean("includeIceBoxDisableApp", false) else current.iceBox,
            adaptiveWifiHeartbeat = if (pref.contains(ConfigSnapshot.ADAPTIVE_WIFI_HEARTBEAT)) pref.getBoolean(ConfigSnapshot.ADAPTIVE_WIFI_HEARTBEAT, false) else current.adaptiveWifiHeartbeat,
        )
    }

    /**
     * Writes every key and tells the hooked processes to reload. Returns false when they cannot
     * be told (Android 13 and older) and the change needs a reboot; throws on a failed write.
     */
    fun save(context: Context, service: XposedService, config: ModuleConfig): Boolean {
        val saved = service.getRemotePreferences(PREFERENCES).edit()
            .putBoolean("init", true)
            .putBoolean(ConfigSnapshot.ENABLED, config.enabled)
            .putStringSet("allowList", HashSet(config.allowList))
            .putStringSet("excludeList", HashSet(config.excludeList))
            .putBoolean(ConfigSnapshot.AUTO_ALLOW_FCM, config.autoAllowFcm)
            .putBoolean("disableAutoCleanNotification", config.keepNotifications)
            .putBoolean("includeIceBoxDisableApp", config.iceBox)
            .putBoolean(ConfigSnapshot.ADAPTIVE_WIFI_HEARTBEAT, config.adaptiveWifiHeartbeat)
            // Left behind by the removed no-response notification option.
            .remove("noResponseNotification")
            .commit()
        check(saved) { context.getString(com.quicktoolbox.kt.R.string.config_error) }
        if (Build.VERSION.SDK_INT < 34) return false
        context.sendBroadcast(
            Intent(context.packageName + ".update.config"), null,
            BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle(),
        )
        return true
    }
}
