package net.rainview.colortweaks.config

import com.quicktoolbox.kt.BuildConfig
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface ConfigImportResult {
    data class Success(val appliedCount: Int) : ConfigImportResult
    data object PrefsUnavailable : ConfigImportResult
    data object InvalidFormat : ConfigImportResult
}

object ConfigBackupManager {
    private const val FORMAT_VERSION = 1
    private const val LEGACY_APPLICATION_ID = "net.rainview.bettercoloros"
    private const val STANDALONE_APPLICATION_ID = "net.rainview.colortweaks"

    fun buildDefaultFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "ColorTweaks_config_$stamp.json"
    }

    fun exportJson(): String {
        val prefs = JSONObject().apply {
            put(PrefKeys.SYS_DISABLE_APP_START_CONFIRM, XposedBridgeState.sysDisableAppStartConfirm)
            put(PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM, XposedBridgeState.sysDisableMiniProgramConfirm)
            put(PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS, XposedBridgeState.settingsDefaultShowSystemApps)
            put(PrefKeys.SETTINGS_SHOW_APP_SIZE, XposedBridgeState.settingsShowAppSize)
            put(
                PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD,
                XposedBridgeState.settingsDisableAppWithoutPassword,
            )
            put(PrefKeys.SETTINGS_OTA_CARD_MODE, XposedBridgeState.settingsOtaCardMode)
            put(PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE, XposedBridgeState.settingsSystemUpdateMode)
            put(PrefKeys.SETTINGS_SHOW_MODULE_ENTRY, XposedBridgeState.settingsShowModuleEntry)
        }
        return JSONObject().apply {
            put("app", BuildConfig.APPLICATION_ID)
            put("formatVersion", FORMAT_VERSION)
            put("versionName", BuildConfig.VERSION_NAME)
            put("exportedAt", System.currentTimeMillis())
            put("preferences", prefs)
        }.toString(2)
    }

    fun importJson(jsonText: String): ConfigImportResult {
        val root = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return ConfigImportResult.InvalidFormat
        val appId = root.optString("app", "")
        if (appId.isNotEmpty() && appId != BuildConfig.APPLICATION_ID && appId != LEGACY_APPLICATION_ID && appId != STANDALONE_APPLICATION_ID) {
            return ConfigImportResult.InvalidFormat
        }
        val prefs = root.optJSONObject("preferences") ?: root

        var recognized = 0
        var applied = 0

        fun applyBool(key: String, setter: (Boolean) -> Boolean) {
            if (!prefs.has(key)) return
            val value = prefs.opt(key) as? Boolean ?: return
            recognized++
            if (setter(value)) applied++
        }

        fun applyInt(key: String, setter: (Int) -> Boolean) {
            if (!prefs.has(key)) return
            val raw = prefs.opt(key) as? Number ?: return
            recognized++
            if (setter(raw.toInt())) applied++
        }

        applyBool(PrefKeys.SYS_DISABLE_APP_START_CONFIRM, XposedBridgeState::setSysDisableAppStartConfirm)
        applyBool(PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM, XposedBridgeState::setSysDisableMiniProgramConfirm)
        applyBool(
            PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS,
            XposedBridgeState::setSettingsDefaultShowSystemApps,
        )
        applyBool(PrefKeys.SETTINGS_SHOW_APP_SIZE, XposedBridgeState::setSettingsShowAppSize)
        applyBool(
            PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD,
            XposedBridgeState::setSettingsDisableAppWithoutPassword,
        )
        applyInt(PrefKeys.SETTINGS_OTA_CARD_MODE, XposedBridgeState::setSettingsOtaCardMode)
        applyInt(PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE, XposedBridgeState::setSettingsSystemUpdateMode)
        applyBool(PrefKeys.SETTINGS_SHOW_MODULE_ENTRY, XposedBridgeState::setSettingsShowModuleEntry)

        if (recognized == 0) return ConfigImportResult.InvalidFormat
        if (applied == 0) return ConfigImportResult.PrefsUnavailable
        return ConfigImportResult.Success(applied)
    }
}
