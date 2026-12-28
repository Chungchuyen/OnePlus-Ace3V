package net.rainview.colortweaks.xposed

import android.content.SharedPreferences
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import net.rainview.colortweaks.config.PrefKeys
import net.rainview.colortweaks.xposed.hooks.LuckyToolHook
import net.rainview.colortweaks.xposed.hooks.SettingsHook
import net.rainview.colortweaks.xposed.hooks.SystemServerHook
import net.rainview.colortweaks.xposed.hooks.InxLockerHook
import net.rainview.colortweaks.xposed.hooks.StatusBarHiderHook

class ModuleMain : XposedModule() {

    companion object {
        private const val TAG = "ColorTweaks"

        @Volatile
        var sysDisableAppStartConfirm: Boolean = false
            private set

        @Volatile
        var sysDisableMiniProgramConfirm: Boolean = false
            private set

        @Volatile
        var settingsDefaultShowSystemApps: Boolean = false
            private set

        @Volatile
        var settingsShowAppSize: Boolean = false
            private set

        @Volatile
        var settingsDisableAppWithoutPassword: Boolean = false
            private set

        @Volatile
        var settingsOtaCardMode: Int = PrefKeys.OTA_CARD_MODE_DEFAULT
            private set

        @Volatile
        var settingsSystemUpdateMode: Int = PrefKeys.OTA_CARD_MODE_DEFAULT
            private set

        @Volatile
        var settingsShowModuleEntry: Boolean = false
            private set

        @Volatile
        var inxConfig: InxLockerHook.Config =
            InxLockerHook.Config(false, "", "", false, false, false)
            private set

        @Volatile
        var statusBarConfig: StatusBarHiderHook.Config = StatusBarHiderHook.Config()
            private set

        @Volatile
        var luckyConfig: LuckyToolHook.Config = LuckyToolHook.Config()
            private set

        @Volatile
        internal var hostRemotePrefs: SharedPreferences? = null
            private set

        @Volatile
        internal var hostFrameworkInfo: Triple<String, String, Int>? = null
            private set
    }

    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        hostFrameworkInfo = Triple(getFrameworkName(), getFrameworkVersion(), getApiVersion())
        log(
            Log.INFO,
            TAG,
            "Module loaded in ${param.processName}, api=${getApiVersion()}, framework=${getFrameworkName()} ${getFrameworkVersion()}",
        )
    }

    /** Bọc từng init hook: một hook lỗi không kéo sập các hook còn lại. */
    private fun safeInit(name: String, block: () -> Unit) {
        runCatching(block).onFailure {
            log(Log.ERROR, TAG, "Init hook $name failed", it)
        }
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        initRemotePrefs()
        safeInit("InxLockerHook.initSystemServer") {
            InxLockerHook.initSystemServer(this, param.classLoader) { inxConfig }
        }
        safeInit("LuckyToolHook.initSystemServer") {
            LuckyToolHook.initSystemServer(this, param.classLoader) { luckyConfig }
        }
        safeInit("SystemServerHook.init") {
            SystemServerHook.init(
                module = this,
                classLoader = param.classLoader,
                isDisableAppStartConfirmEnabled = { sysDisableAppStartConfirm },
                isDisableMiniProgramConfirmEnabled = { sysDisableMiniProgramConfirm },
            )
        }
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (!param.isFirstPackage) return
        initRemotePrefs()
        safeInit("InxLockerHook.init") {
            InxLockerHook.init(this, param.packageName) { inxConfig }
        }
        safeInit("StatusBarHiderHook.init") {
            StatusBarHiderHook.init(this, param.packageName) { statusBarConfig }
        }
        safeInit("LuckyToolHook.init") {
            LuckyToolHook.init(
                this,
                param.packageName,
                param.defaultClassLoader,
                param.applicationInfo.sourceDir.orEmpty(),
            ) { luckyConfig }
        }

        when (param.packageName) {
            PrefKeys.SETTINGS_PKG -> {
                initRemotePrefs()
                safeInit("SettingsHook.init") {
                    SettingsHook.init(
                        module = this,
                        classLoader = param.defaultClassLoader,
                        isDefaultShowSystemAppsEnabled = { settingsDefaultShowSystemApps },
                        isShowAppSizeEnabled = { settingsShowAppSize },
                        isDisableAppWithoutPasswordEnabled = { settingsDisableAppWithoutPassword },
                        getOtaCardMode = { settingsOtaCardMode },
                        getSystemUpdateMode = { settingsSystemUpdateMode },
                        isShowModuleEntryEnabled = { settingsShowModuleEntry },
                    )
                }
            }
        }
    }

    private fun readInxConfig(prefs: SharedPreferences): InxLockerHook.Config =
        InxLockerHook.Config(
            enabled = prefs.getBoolean("inx_enabled", false),
            installerPkg = prefs.getString("inx_installer_pkg", "") ?: "",
            installerActivity = prefs.getString("inx_installer_activity", "") ?: "",
            interceptUninstall = prefs.getBoolean("inx_intercept_uninstall", false),
            interceptSession = prefs.getBoolean("inx_intercept_session", false),
            forceComponent = prefs.getBoolean("inx_force_component", false),
        )

    private fun initRemotePrefs() {
        if (hostRemotePrefs != null) return
        runCatching {
            val prefs = getRemotePreferences(PrefKeys.REMOTE_PREFS_NAME)
            hostRemotePrefs = prefs
            sysDisableAppStartConfirm = prefs.getBoolean(PrefKeys.SYS_DISABLE_APP_START_CONFIRM, false)
            sysDisableMiniProgramConfirm = prefs.getBoolean(PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM, false)
            settingsDefaultShowSystemApps = prefs.getBoolean(PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS, false)
            settingsShowAppSize = prefs.getBoolean(PrefKeys.SETTINGS_SHOW_APP_SIZE, false)
            settingsDisableAppWithoutPassword = prefs.getBoolean(
                PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD,
                false,
            )
            settingsOtaCardMode = PrefKeys.readOtaCardMode(prefs)
            settingsSystemUpdateMode = prefs.getInt(
                PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE,
                PrefKeys.OTA_CARD_MODE_DEFAULT,
            ).coerceIn(0, 2)
            settingsShowModuleEntry = PrefKeys.readShowModuleEntry(prefs)
            inxConfig = readInxConfig(prefs)
            luckyConfig = LuckyToolHook.readConfig(prefs)
            statusBarConfig = StatusBarHiderHook.readConfig(prefs)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                when (key) {
                    PrefKeys.SYS_DISABLE_APP_START_CONFIRM -> {
                        sysDisableAppStartConfirm = sp.getBoolean(key, false)
                    }
                    PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM -> {
                        sysDisableMiniProgramConfirm = sp.getBoolean(key, false)
                    }
                    PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS -> {
                        settingsDefaultShowSystemApps = sp.getBoolean(key, false)
                    }
                    PrefKeys.SETTINGS_SHOW_APP_SIZE -> {
                        settingsShowAppSize = sp.getBoolean(key, false)
                    }
                    PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD -> {
                        settingsDisableAppWithoutPassword = sp.getBoolean(key, false)
                    }
                    PrefKeys.SETTINGS_OTA_CARD_MODE, PrefKeys.SETTINGS_FORCE_SHOW_OTA_CARD -> {
                        settingsOtaCardMode = PrefKeys.readOtaCardMode(sp)
                    }
                    PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE -> {
                        settingsSystemUpdateMode = sp.getInt(key, PrefKeys.OTA_CARD_MODE_DEFAULT).coerceIn(0, 2)
                    }
                    PrefKeys.SETTINGS_SHOW_MODULE_ENTRY, PrefKeys.SETTINGS_MODULE_ENTRY_MODE -> {
                        settingsShowModuleEntry = PrefKeys.readShowModuleEntry(sp)
                    }
                    else -> {
                        if (key != null && key.startsWith("inx_")) {
                            inxConfig = readInxConfig(sp)
                        }
                        if (key != null && key.startsWith("sb_")) {
                            statusBarConfig = StatusBarHiderHook.readConfig(sp)
                        }
                        if (key != null && key.startsWith("lt_")) {
                            luckyConfig = LuckyToolHook.readConfig(sp)
                        }
                        if (key != null && key.startsWith("cl_")) {
                        }
                    }
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            prefListener = listener
        }.onFailure {
            log(Log.ERROR, TAG, "Failed to initialize remote preferences", it)
        }
    }
}
