package net.rainview.colortweaks.config

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.XposedServiceHub
import net.rainview.colortweaks.xposed.ModuleMain
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object PrefKeys {
    const val REMOTE_PREFS_NAME = "colortweaks_prefs"
    const val UI_PREFS_NAME = "colortweaks_ui"

    const val SYSTEM_FRAMEWORK_PKG = "android"
    const val SYS_DISABLE_APP_START_CONFIRM = "sys_disable_app_start_confirm"
    const val SYS_DISABLE_MINI_PROGRAM_CONFIRM = "sys_disable_mini_program_confirm"

    const val SETTINGS_PKG = "com.android.settings"
    const val SETTINGS_DEFAULT_SHOW_SYSTEM_APPS = "settings_default_show_system_apps"
    const val SETTINGS_SHOW_APP_SIZE = "settings_show_app_size"
    const val SETTINGS_DISABLE_APP_WITHOUT_PASSWORD = "settings_disable_app_without_password"
    const val SETTINGS_FORCE_SHOW_OTA_CARD = "settings_force_show_ota_card"
    const val SETTINGS_OTA_CARD_MODE = "settings_ota_card_mode"
    const val SETTINGS_SYSTEM_UPDATE_MODE = "settings_system_update_mode"
    const val SETTINGS_MODULE_ENTRY_MODE = "settings_module_entry_mode"
    const val SETTINGS_SHOW_MODULE_ENTRY = "settings_show_module_entry"

    const val OTA_CARD_MODE_DEFAULT = 0
    const val OTA_CARD_MODE_FORCE_SHOW = 1
    const val OTA_CARD_MODE_FORCE_HIDE = 2

    fun readShowModuleEntry(prefs: SharedPreferences): Boolean {
        if (prefs.contains(SETTINGS_SHOW_MODULE_ENTRY)) {
            return prefs.getBoolean(SETTINGS_SHOW_MODULE_ENTRY, false)
        }
        return prefs.getInt(SETTINGS_MODULE_ENTRY_MODE, 0) == 1
    }

    fun readOtaCardMode(prefs: SharedPreferences): Int {
        if (prefs.contains(SETTINGS_OTA_CARD_MODE)) {
            return prefs.getInt(SETTINGS_OTA_CARD_MODE, OTA_CARD_MODE_DEFAULT).coerceIn(0, 2)
        }
        return if (prefs.getBoolean(SETTINGS_FORCE_SHOW_OTA_CARD, false)) {
            OTA_CARD_MODE_FORCE_SHOW
        } else {
            OTA_CARD_MODE_DEFAULT
        }
    }

    const val UI_COLOR_MODE = "ui_color_mode"
}

object XposedBridgeState {
    private const val TAG = "ColorTweaks"
    private val registered = AtomicBoolean(false)
    private val serviceLatch = CountDownLatch(1)

    @Volatile
    private var appContext: Context? = null

    var isEmbeddedHost by mutableStateOf(false)
        private set

    var service by mutableStateOf<XposedService?>(null)
        private set

    var hostFrameworkInfo by mutableStateOf<Triple<String, String, Int>?>(null)
        private set

    var activeScopes by mutableStateOf<Set<String>?>(null)
        private set

    var remotePrefs by mutableStateOf<SharedPreferences?>(null)
        private set

    /**
     * Nhóm `colortweaks_prefs` vừa nhập từ file sao lưu, hook trong app
     * đích chưa đọc lại nên giá trị mới chưa có tác dụng — UI hiện đúng
     * giá trị vừa nhập nhưng xám đi (xem [PendingReboot]). Chỉ xoá khi
     * khởi động lại máy thật; mở lại app không xoá.
     */
    var pendingReboot by mutableStateOf(false)
        private set

    /** Nạp lại toàn bộ biến trạng thái hiển thị từ prefs hiện tại. */
    fun refreshFromPrefs() {
        val prefs = remotePrefs
        if (prefs != null) loadFromPrefs(prefs) else loadLocalFallback()
        refreshPendingReboot()
    }

    fun refreshPendingReboot() {
        val ctx = appContext
        pendingReboot = ctx?.let {
            com.quicktoolbox.kt.PendingReboot.isPending(it, PrefKeys.REMOTE_PREFS_NAME)
        } ?: false
    }

    /** Service LSPosed đã bind (remote prefs dùng được) hay chưa. */
    val isServiceBound: Boolean get() = remotePrefs != null

    /**
     * Fallback chỉ-đọc khi service chưa bind: nạp các biến trạng thái
     * hiển thị từ file SharedPreferences local. CHÚ Ý: file local KHÔNG
     * cùng backing store với remote prefs — remote sống trong SQLite của
     * daemon LSPosed, file local chỉ là bản sao (có thể thiếu/cũ hơn),
     * nên đây chỉ là hiển thị tạm, không phải nguồn thật. Chỉ đọc,
     * không ghi gì cả.
     */
    private fun loadLocalFallback() {
        val ctx = appContext ?: return
        runCatching {
            val local = ctx.getSharedPreferences(
                PrefKeys.REMOTE_PREFS_NAME,
                Context.MODE_PRIVATE,
            )
            loadFromPrefs(local)
        }.onFailure {
            Log.e(TAG, "Failed to load local preferences fallback", it)
        }
    }

    var sysDisableAppStartConfirm by mutableStateOf(false)
        private set

    var sysDisableMiniProgramConfirm by mutableStateOf(false)
        private set

    var settingsDefaultShowSystemApps by mutableStateOf(false)
        private set

    var settingsShowAppSize by mutableStateOf(false)
        private set

    var settingsDisableAppWithoutPassword by mutableStateOf(false)
        private set

    var settingsOtaCardMode by mutableIntStateOf(PrefKeys.OTA_CARD_MODE_DEFAULT)
        private set

    var settingsSystemUpdateMode by mutableIntStateOf(PrefKeys.OTA_CARD_MODE_DEFAULT)
        private set

    var settingsShowModuleEntry by mutableStateOf(false)
        private set

    fun init(context: Context? = null) {
        if (context != null) {
            appContext = context.applicationContext ?: context
            if (context.packageName != BuildConfig.APPLICATION_ID) {
                isEmbeddedHost = true
                hostFrameworkInfo = ModuleMain.hostFrameworkInfo
                val hostPrefs = ModuleMain.hostRemotePrefs
                if (hostPrefs != null) {
                    remotePrefs = hostPrefs
                    loadFromPrefs(hostPrefs)
                }
                return
            }
        }
        if (!registered.compareAndSet(false, true)) return
        try {
            XposedServiceHub.register(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(boundService: XposedService) {
                    Log.i(TAG, "Bound XposedService: ${boundService.frameworkName} ${boundService.frameworkVersion} API ${boundService.apiVersion}")
                    service = boundService
                    hostFrameworkInfo = Triple(
                        boundService.frameworkName,
                        boundService.frameworkVersion,
                        boundService.apiVersion,
                    )
                    activeScopes = runCatching { boundService.scope.toSet() }.getOrNull()
                    runCatching {
                        val prefs = boundService.getRemotePreferences(PrefKeys.REMOTE_PREFS_NAME)
                        remotePrefs = prefs
                        loadFromPrefs(prefs)
                        refreshPendingReboot()
                    }.onFailure {
                        Log.e(TAG, "Failed to get remote preferences", it)
                    }
                    serviceLatch.countDown()
                }

                override fun onServiceDied(diedService: XposedService) {
                    if (service == diedService) {
                        service = null
                        activeScopes = null
                        remotePrefs = null
                        // Service chết: hiện lại cấu hình đã lưu trên máy
                        // (chỉ-đọc) thay vì toàn mặc định.
                        loadLocalFallback()
                    }
                }
            })
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to register XposedServiceHelper listener", t)
        }
        // Service chưa bind ngay lúc đăng ký (bind bất đồng bộ): hiện
        // cấu hình đã lưu trên máy; khi bind xong onServiceBind nạp lại
        // từ remote (nguồn thật — file local chỉ là bản sao, có thể
        // thiếu/cũ hơn nên giá trị có thể khác).
        if (remotePrefs == null) loadLocalFallback()
        refreshPendingReboot()
    }

    fun refreshActiveScopes() {
        val currentService = service ?: return
        runCatching { currentService.scope.toSet() }
            .onSuccess { activeScopes = it }
    }

    /** Gửi yêu cầu LSPosed thêm phạm vi cho một gói; kết quả qua callback (duyệt/từ chối). */
    fun requestScope(pkg: String, onResult: (Boolean, String) -> Unit) {
        val currentService = service
        if (currentService == null) {
            onResult(false, "Chưa kết nối LSPosed, hãy tick phạm vi thủ công trong LSPosed")
            return
        }
        if (activeScopes?.contains(pkg) == true) {
            onResult(true, "Ứng dụng đã có trong phạm vi LSPosed")
            return
        }
        runCatching {
            currentService.requestScope(
                listOf(pkg),
                object : XposedService.OnScopeEventListener {
                    override fun onScopeRequestApproved(approved: List<String>) {
                        refreshActiveScopes()
                        onResult(true, "LSPosed đã thêm phạm vi, buộc dừng rồi mở lại ứng dụng")
                    }

                    override fun onScopeRequestFailed(reason: String) {
                        onResult(false, "LSPosed từ chối thêm phạm vi: $reason")
                    }
                },
            )
        }.onFailure { onResult(false, "Không gửi được yêu cầu phạm vi: ${it.message ?: it}") }
    }

    internal fun awaitRemotePrefs(timeoutMs: Long = 1500L): SharedPreferences? {
        remotePrefs?.let { return it }
        runCatching { serviceLatch.await(timeoutMs, TimeUnit.MILLISECONDS) }
        return remotePrefs
    }

    private fun loadFromPrefs(prefs: SharedPreferences) {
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
    }

    fun setSysDisableAppStartConfirm(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SYS_DISABLE_APP_START_CONFIRM, enabled) { sysDisableAppStartConfirm = it }

    fun setSysDisableMiniProgramConfirm(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SYS_DISABLE_MINI_PROGRAM_CONFIRM, enabled) { sysDisableMiniProgramConfirm = it }

    fun setSettingsDefaultShowSystemApps(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SETTINGS_DEFAULT_SHOW_SYSTEM_APPS, enabled) { settingsDefaultShowSystemApps = it }

    fun setSettingsShowAppSize(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SETTINGS_SHOW_APP_SIZE, enabled) { settingsShowAppSize = it }

    fun setSettingsDisableAppWithoutPassword(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SETTINGS_DISABLE_APP_WITHOUT_PASSWORD, enabled) {
            settingsDisableAppWithoutPassword = it
        }

    fun setSettingsOtaCardMode(mode: Int): Boolean =
        updateRemoteInt(PrefKeys.SETTINGS_OTA_CARD_MODE, mode.coerceIn(0, 2)) {
            settingsOtaCardMode = it
        }

    fun setSettingsSystemUpdateMode(mode: Int): Boolean =
        updateRemoteInt(PrefKeys.SETTINGS_SYSTEM_UPDATE_MODE, mode.coerceIn(0, 2)) {
            settingsSystemUpdateMode = it
        }

    fun setSettingsShowModuleEntry(enabled: Boolean): Boolean =
        updateRemoteBool(PrefKeys.SETTINGS_SHOW_MODULE_ENTRY, enabled) {
            settingsShowModuleEntry = it
        }

    private inline fun updateRemoteInt(key: String, value: Int, assign: (Int) -> Unit): Boolean {
        if (isEmbeddedHost) {
            val ctx = appContext ?: return false
            val ok = runCatching {
                val args = Bundle().apply { putInt(ModulePrefsProvider.KEY_VALUE, value) }
                ctx.contentResolver.call(
                    ModulePrefsProvider.CONTENT_URI,
                    ModulePrefsProvider.METHOD_PUT_INT,
                    key,
                    args,
                )?.getBoolean(ModulePrefsProvider.KEY_OK, false) == true
            }.getOrDefault(false)
            if (ok) assign(value)
            return ok
        }
        val prefs = remotePrefs ?: return false
        prefs.edit().putInt(key, value).apply()
        assign(value)
        return true
    }

    private inline fun updateRemoteBool(key: String, value: Boolean, assign: (Boolean) -> Unit): Boolean {
        if (isEmbeddedHost) {
            val ctx = appContext ?: return false
            val ok = runCatching {
                val args = Bundle().apply { putBoolean(ModulePrefsProvider.KEY_VALUE, value) }
                ctx.contentResolver.call(
                    ModulePrefsProvider.CONTENT_URI,
                    ModulePrefsProvider.METHOD_PUT_BOOL,
                    key,
                    args,
                )?.getBoolean(ModulePrefsProvider.KEY_OK, false) == true
            }.getOrDefault(false)
            if (ok) assign(value)
            return ok
        }
        val prefs = remotePrefs ?: return false
        prefs.edit().putBoolean(key, value).apply()
        assign(value)
        return true
    }
}

class UiSettingsState(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PrefKeys.UI_PREFS_NAME, Context.MODE_PRIVATE)
    // Quick Toolbox: chủ đề dùng chung UiPrefs với app chính/Guard/FCMfix khi chạy
    // trong chính APK; khi nhúng trong app Cài đặt (embedded) thì dùng prefs riêng.
    private val sharedUi = appContext.packageName == BuildConfig.APPLICATION_ID

    var colorModeIndex by mutableIntStateOf(
        if (sharedUi) {
            when (com.quicktoolbox.kt.UiPrefs.read(appContext)["theme"]) {
                "light" -> 1
                "dark", "amoled" -> 2
                else -> 0
            }
        } else {
            prefs.getInt(PrefKeys.UI_COLOR_MODE, 0).coerceIn(0, 2)
        },
    )
        private set

    // Snapshot UiPrefs để đồng bộ AMOLED với app chính (ngôn ngữ ép
    // tiếng Việt ở attachBaseContext, không theo dõi lang nữa).
    var sharedTheme by mutableStateOf(if (sharedUi) com.quicktoolbox.kt.UiPrefs.read(appContext)["theme"] else "auto")
        private set
    val isSharedUi: Boolean get() = sharedUi
    val isAmoled: Boolean get() = sharedUi && sharedTheme == "amoled"

    /** Đọc lại UiPrefs khi quay lại từ app chính (đổi theme ở đó). */
    fun refreshFromShared() {
        if (!sharedUi) return
        val snap = com.quicktoolbox.kt.UiPrefs.read(appContext)
        sharedTheme = snap["theme"]
        colorModeIndex = when (sharedTheme) { "light" -> 1; "dark", "amoled" -> 2; else -> 0 }
    }

    fun updateColorMode(index: Int) {
        val safeIndex = index.coerceIn(0, 2)
        colorModeIndex = safeIndex
        prefs.edit().putInt(PrefKeys.UI_COLOR_MODE, safeIndex).apply()
        if (sharedUi) {
            // Giữ AMOLED của app chính: chọn Dark ở đây không ghi đè thành dark thường.
            val theme = when {
                safeIndex == 1 -> "light"
                safeIndex == 2 && sharedTheme == "amoled" -> "amoled"
                safeIndex == 2 -> "dark"
                else -> "auto"
            }
            sharedTheme = theme
            com.quicktoolbox.kt.UiPrefs.write(appContext, "theme", theme)
        }
    }

    // Màu cố định thư viện họ System/Light/Dark không Monet (v1.4.1:
    // nền/thẻ trung tính như app mẫu COUI, không keyColor).
    val colorSchemeMode: ColorSchemeMode
        get() = when (colorModeIndex) {
            1 -> ColorSchemeMode.Light
            2 -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
}
