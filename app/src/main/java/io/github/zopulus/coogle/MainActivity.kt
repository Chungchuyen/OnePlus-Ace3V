package io.github.zopulus.coogle

import com.quicktoolbox.kt.PendingReboot
import com.quicktoolbox.kt.R

import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import io.github.zopulus.coogle.ui.CoogleScreen
import io.github.zopulus.coogle.ui.CoogleState
import io.github.zopulus.coogle.ui.CompanionState
import io.github.zopulus.coogle.ui.DialogKind
import io.github.libxposed.service.XposedService
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    // Ép tiếng Việt cho resource (values-vi) không cần AppCompat:
    // bọc base context với locale vi ngay từ đầu, thay
    // AppCompatDelegate.setApplicationLocales cũ (lang dùng chung đã
    // chuẩn hoá luôn "vi" ở UiPrefs).
    override fun attachBaseContext(newBase: android.content.Context) {
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag("vi"))
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    companion object {
        // Preserve request order when an Activity is destroyed/recreated with work pending.
        private val worker = Executors.newSingleThreadExecutor()
        private val settingsWorker = Executors.newSingleThreadExecutor()
        private val updateWorker = Executors.newSingleThreadExecutor()
        private val mainHandler = Handler(Looper.getMainLooper())
        // Main-thread state survives Activity recreation together with the queued work.
        private var activeInstance = WeakReference<MainActivity>(null)
        private val pendingUiEvents = ArrayDeque<MainActivity.() -> Unit>()
        private var pendingChanges by mutableStateOf(emptyMap<String, Boolean>())
        private var busyState by mutableStateOf(false)
        private var restartingState by mutableStateOf(false)
        private var companionCheckingState by mutableStateOf(false)
        private var checkingUpdateState by mutableStateOf(false)
        private var refreshingState by mutableStateOf(false)
        // Kéo xuống làm mới: thế hệ + số phần async còn chờ của lượt hiện
        // tại, để cờ refreshing tắt ngay khi việc thật xong (không giữ
        // cố định) và timeout của lượt cũ không tắt cờ của lượt mới.
        private var refreshGeneration = 0
        private var refreshPending = 0
        private const val REFRESH_TIMEOUT_MS = 5_000L
        private const val COMPANION_CHECK_CACHE_MS = 15_000L
        private var updateInFlight = false
        private val queuedEnables = linkedSetOf<String>()
        private val pendingReloads = linkedSetOf<String>()

        private fun dispatchToActivity(action: MainActivity.() -> Unit) {
            val current = activeInstance.get()?.takeUnless { it.isDestroyed }
            if (current != null) {
                current.action()
            } else {
                while (pendingUiEvents.size >= 8) pendingUiEvents.removeFirst()
                pendingUiEvents.addLast(action)
            }
        }
    }
    private var restartAffectedOnly = false
    private var preferences: SharedPreferences? = null
    private var lastCompanionCheck: Long? = null
    private val main = mainHandler
    private val preferenceRefresh = Runnable { if (!isDestroyed) syncPreferences() }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in CoogleState.featureKeys) {
            main.removeCallbacks(preferenceRefresh)
            main.post(preferenceRefresh)
        }
    }
    private var frameworkResolved = false
    private var scopeRead = 0
    private var activeToast: Toast? = null
    private val connectionTimeout = Runnable {
        if (!frameworkResolved && !isDestroyed) {
            frameworkResolved = true
            state = state.copy(connected = false)
            loadLocalReadOnlyFeatures()
        }
    }
    private val uiCache by lazy { getSharedPreferences("ui_state", MODE_PRIVATE) }
    // File local "coogle" (shared_prefs/coogle.xml) — CHỈ là bản sao 8 key
    // companion, KHÔNG cùng backing store với remote prefs (remote sống
    // trong SQLite của daemon LSPosed). Chỉ đọc để hiển thị khi
    // service chưa bind; không bao giờ ghi qua nó trong đường này.
    private val localCooglePrefs by lazy { getSharedPreferences(FeatureConfig.GROUP, MODE_PRIVATE) }
    private var state by mutableStateOf(CoogleState())
    // Chủ đề dùng chung với app chính (UiPrefs).
    private var sharedTheme by mutableStateOf("auto")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeInstance = WeakReference(this)
        enableEdgeToEdge()
        // Quick Toolbox: hiệu ứng trượt/mờ cùng app chính khi mở/đóng màn Coogle.
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(
                android.app.Activity.OVERRIDE_TRANSITION_OPEN,
                com.quicktoolbox.kt.R.anim.qt_enter_from_right,
                com.quicktoolbox.kt.R.anim.qt_exit_to_left
            )
            overrideActivityTransition(
                android.app.Activity.OVERRIDE_TRANSITION_CLOSE,
                com.quicktoolbox.kt.R.anim.qt_enter_from_left,
                com.quicktoolbox.kt.R.anim.qt_exit_to_right
            )
        }
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                com.quicktoolbox.kt.UiPrefs.windowBackgroundColor(this))
        )
        refreshSharedUi()
        val cached = if (uiCache.getBoolean("features_saved", false))
            CoogleState.featureKeys.associateWith { FeatureConfig.requested(uiCache, it) } else emptyMap()
        val companion = runCatching { CompanionState.valueOf(uiCache.getString("companion", "UNKNOWN")!!) }
            .getOrDefault(CompanionState.UNKNOWN)
        // Bản gộp cập nhật theo OnePlus Ace3V: không tự kiểm tra bản Coogle
        // riêng nữa (kể cả khi cấu hình cũ còn bật), chỉ kiểm tra thủ công
        // trong Giới thiệu.
        state = state.copy(features = cached, companion = companion)
        SettingsConnection.connect(this)
        if (!frameworkResolved) main.postDelayed(connectionTimeout, 2_500)
        if (pendingUiEvents.isNotEmpty()) {
            main.post {
                if (!isDestroyed && activeInstance.get() === this) {
                    while (pendingUiEvents.isNotEmpty()) {
                        pendingUiEvents.removeFirst().invoke(this)
                    }
                }
            }
        }
        setContent {
            CoogleScreen(effectiveState(), ::changeSetting, ::grantMissingScopes,
                ::openAssistant, ::openLiveCaptionSettings, ::changeIconVisibility,
                {
                    state = state.copy(dialog = DialogKind.COMPANION, detectorSummary = null)
                    if (state.connected == true) checkCompanion()
                },
                ::showDialog,
                ::checkForUpdate, ::dismissUpdateDialog, ::openUrl,
                ::confirmDialog, ::dismissDialog,
                { restartAffectedOnly = true; state = state.copy(dialog = DialogKind.RESTART) },
                sharedTheme, onRefresh = ::refreshAll)
        }
    }

    /** Đọc lại chủ đề dùng chung với app chính (UiPrefs); ngôn ngữ ép
     *  tiếng Việt ở attachBaseContext. */
    private fun refreshSharedUi() {
        val snap = com.quicktoolbox.kt.UiPrefs.read(this)
        sharedTheme = snap["theme"]
    }

    override fun onResume() {
        super.onResume()
        refreshSharedUi()
        state = state.copy(assistant = AssistantSelection.summary(this), iconHidden = iconHidden())
        if (state.readFailed) {
            onFrameworkChanged(SettingsConnection.currentService())
        } else {
            // Mở lại màn sau khi nhập cấu hình: đọc lại remote prefs mới từ
            // daemon (xem reloadRemotePreferences) rồi mới đọc phạm vi.
            if (preferences != null) reloadRemotePreferences()
            if (preferences != null) refreshScopes()
            refreshKnownCompanion()
        }
    }

    private fun refreshScopes(onDone: () -> Unit = {}) {
        val source = SettingsConnection.currentService()
        if (source == null) {
            onDone()
            return
        }
        val request = ++scopeRead
        settingsWorker.execute {
            val granted = SettingsConnection.grantedScopes(source)
            main.post {
                if (!isDestroyed && request == scopeRead && source === SettingsConnection.currentService() &&
                    state.connected == true) state = state.copy(grantedScopes = granted)
                onDone()
            }
        }
    }

    /**
     * Kéo xuống làm mới: đọc lại chủ đề dùng chung, trợ lý, biểu tượng,
     * cấu hình + phạm vi LSPosed và trạng thái companion đúng các hàm
     * hiện có.
     *
     * Việc tốn thời gian thật chỉ có hai phần async chạy song song:
     * đọc phạm vi LSPosed qua Binder (settingsWorker) và kiểm tra
     * companion bằng tiến trình `su` (worker, timeout gốc 20 giây).
     * Phần đồng bộ trên main (UiPrefs, Settings.Secure, PackageManager,
     * đọc remote prefs) chỉ vài mili-giây. Trước đây cờ refreshing bị
     * giữ cố định 2 giây bất kể việc xong sớm, cộng đuôi chốt 350ms của
     * AppPullToRefresh thành tối thiểu ~2,35 giây mỗi lần kéo. Nay cờ
     * tắt ngay khi cả hai phần async xong/lỗi/không khởi động được,
     * kiểm tra companion dùng lại kết quả trong 15 giây (cùng mốc cache
     * của refreshKnownCompanion, trước đây kéo xuống bỏ qua cache nên
     * lần nào cũng chạy `su`), và timeout cứng 5 giây tắt cờ chắc chắn
     * kể cả khi `su`/Binder treo — việc nền vẫn cập nhật trạng thái khi
     * xong sau đó.
     */
    private fun refreshAll() {
        if (refreshingState) return
        refreshingState = true
        val generation = ++refreshGeneration
        // Chốt setup: callback đồng bộ (không có việc async) không được
        // tắt cờ trước khi khởi động đủ các phần.
        refreshPending = 1
        fun partDone() {
            if (generation != refreshGeneration) return
            refreshPending--
            if (refreshPending <= 0) refreshingState = false
        }
        main.postDelayed({
            if (generation == refreshGeneration && refreshingState) {
                refreshPending = 0
                refreshingState = false
            }
        }, REFRESH_TIMEOUT_MS)
        runCatching {
            refreshSharedUi()
            state = state.copy(
                assistant = AssistantSelection.summary(this),
                iconHidden = iconHidden(),
            )
            refreshPending++
            if (preferences != null) {
                reloadRemotePreferences(refreshScopes = true, onScopesDone = ::partDone)
            } else {
                refreshScopes(::partDone)
            }
            val settings = preferences
            val companionDue = settings != null && !busyState &&
                !companionCheckingState && !state.scopePending &&
                (lastCompanionCheck?.let {
                    SystemClock.elapsedRealtime() - it >= COMPANION_CHECK_CACHE_MS
                } ?: true) &&
                (state.connected == true || state.companion != CompanionState.UNKNOWN ||
                    runCatching { CompanionSettings.shouldCheck(settings!!) }
                        .getOrDefault(false))
            if (companionDue) {
                refreshPending++
                checkCompanion(::partDone)
            }
        }
        partDone()
    }

    private fun effectiveState(): CoogleState = state.copy(
        pendingChanges = pendingChanges,
        restartTargets = if (state.dialog == DialogKind.RESTART) restartTargets() else emptyList(),
        busy = busyState,
        restarting = restartingState,
        companionChecking = companionCheckingState,
        checkingUpdate = checkingUpdateState,
        refreshing = refreshingState,
    )

    override fun onDestroy() {
        if (activeInstance.get() === this) activeInstance.clear()
        main.removeCallbacks(connectionTimeout)
        main.removeCallbacks(preferenceRefresh)
        preferences?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        SettingsConnection.detach(this)
        super.onDestroy()
    }

    fun onFrameworkChanged(service: XposedService?) {
        if (isDestroyed) return
        preferences?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        scopeRead++
        if (service == null) queuedEnables.clear()
        lastCompanionCheck = null
        preferences = runCatching {
            service?.getRemotePreferences(FeatureConfig.GROUP)?.also {
                it.registerOnSharedPreferenceChangeListener(preferenceListener)
            }
        }.getOrNull()
        if (service != null || frameworkResolved) {
            frameworkResolved = true
            main.removeCallbacks(connectionTimeout)
            state = state.copy(grantedScopes = null, readFailed = service != null && preferences == null)
            if (preferences == null) state = state.copy(connected = false, pendingReboot = false)
            else syncPreferences(refreshScopes = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
        // Service chưa bind (hoặc lấy remote prefs lỗi): hiện cấu hình cũ
        // từ file local, khóa các tùy chọn cho tới khi bind lại. Đường này
        // chỉ đọc file local, không ghi gì.
        if (preferences == null) loadLocalReadOnlyFeatures()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            refreshKnownCompanion()
    }

    /**
     * Hiển thị chỉ-đọc khi service LSPosed chưa bind: đọc cấu hình đã lưu
     * trong file local "coogle" (chỉ là bản sao 8 key companion, KHÔNG cùng
     * backing store với remote prefs — remote sống trong SQLite của daemon
     * LSPosed) qua
     * [FeatureConfig.requested] để giữ đúng mặc định/fallback từng khóa
     * (vd. GALLERY_LENS rơi về LENS). Chỉ đọc — không ghi mặc định hay
     * bất cứ giá trị nào vào file local, remote prefs hay cache ui_state.
     * Khi service bind lại, [syncPreferences] đọc remote và tắt cờ này.
     * Không gọi khi remote prefs đã có (trừ đường đọc remote lỗi, xem
     * [syncPreferences]): lúc đó remote là nguồn thật.
     */
    private fun loadLocalReadOnlyFeatures(force: Boolean = false) {
        if (!force && preferences != null) return
        val local = localCooglePrefs
        val values = if (CoogleState.featureKeys.any { local.contains(it) }) {
            runCatching {
                CoogleState.featureKeys.associateWith { FeatureConfig.requested(local, it) }
            }.getOrNull()
        } else null
        state = state.copy(
            // File local chưa có khóa nào thì giữ nguyên giá trị đang hiện
            // (cache ui_state từ lần sync trước) thay vì ghi đè mặc định.
            features = values ?: state.features,
            readOnlyPrefs = true,
            pendingReboot = false,
        )
    }

    /**
     * Đọc lại remote prefs mới từ daemon LSPosed (mở lại màn / kéo làm mới):
     * RemotePreferences là snapshot nạp 1 lần lúc newInstance (chỉ đổi khi
     * ghi qua chính instance đó — xem libxposed RemotePreferences.mMap),
     * nhập từ file sao lưu ghi qua instance khác trong ConfigBackup nên
     * instance cũ trong [preferences] vẫn giữ giá trị trước khi nhập.
     * Lấy instance mới + đăng ký lại listener rồi mới [syncPreferences].
     */
    private fun reloadRemotePreferences(
        refreshScopes: Boolean = false,
        onScopesDone: () -> Unit = {},
    ) {
        val service = SettingsConnection.currentService() ?: return
        preferences?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        preferences = runCatching {
            service.getRemotePreferences(FeatureConfig.GROUP)?.also {
                it.registerOnSharedPreferenceChangeListener(preferenceListener)
            }
        }.getOrNull()
        syncPreferences(refreshScopes, onScopesDone)
    }

    private fun syncPreferences(
        refreshScopes: Boolean = false,
        onScopesDone: () -> Unit = {},
    ) {
        main.removeCallbacks(preferenceRefresh)
        val settings = preferences
        if (settings == null) {
            if (refreshScopes) onScopesDone()
            return
        }
        runCatching {
            CoogleState.featureKeys.associateWith { FeatureConfig.requested(settings, it) }
        }
            .onSuccess { values ->
                val changed = values != state.features
                state = state.copy(
                    connected = true,
                    features = values,
                    readFailed = false,
                    // Service đã bind, remote prefs là nguồn thật trở lại.
                    readOnlyPrefs = false,
                    // Nhóm `coogle` vừa nhập: công tắc xám tới khi reboot.
                    pendingReboot = PendingReboot.isPending(this, FeatureConfig.GROUP),
                )
                if (refreshScopes) this.refreshScopes(onScopesDone)
                if (changed) uiCache.edit {
                    putBoolean("features_saved", true)
                    values.forEach { (key, value) -> putBoolean(key, value) }
                }
            }.onFailure {
                state = state.copy(connected = false, readFailed = true, grantedScopes = null)
                // Đọc remote lỗi dù service đã bind: vẫn hiện cấu hình cũ
                // từ file local, khóa tùy chọn như lúc chưa bind.
                loadLocalReadOnlyFeatures(force = true)
                if (refreshScopes) onScopesDone()
            }
    }

    private fun refreshKnownCompanion() {
        if (lastCompanionCheck?.let { SystemClock.elapsedRealtime() - it < COMPANION_CHECK_CACHE_MS } == true) return
        val settings = preferences ?: return
        if (state.companion != CompanionState.UNKNOWN ||
            runCatching { CompanionSettings.shouldCheck(settings) }.getOrDefault(false)) checkCompanion()
    }

    private fun changeSetting(key: String, enabled: Boolean) {
        val current = effectiveState()
        if (!current.canChangeFeature(key, enabled) || preferences == null || key in pendingChanges) return
        if (current.features[key] == enabled) return
        val required = if (enabled) FeatureScopes.required(key) else emptyList()
        when {
            required.isEmpty() -> saveSetting(key, enabled)
            current.scopePending -> queuedEnables.add(key)
            else -> SettingsConnection.requestScopes(key, required, settingsWorker)
        }
    }

    private fun grantMissingScopes(packages: List<String>) {
        if (!effectiveState().canInteract || packages.isEmpty()) return
        SettingsConnection.requestScopes(null, packages, settingsWorker)
    }

    fun onScopePending(pending: Boolean) {
        if (!isDestroyed) state = state.copy(scopePending = pending)
    }

    fun onScopeResult(key: String?, errorRes: Int?, granted: Set<String>?) {
        if (isDestroyed) return
        if (granted != null) {
            scopeRead++
            state = state.copy(grantedScopes = granted)
        } else refreshScopes()
        when {
            errorRes != null -> error(getString(errorRes))
            key == null -> Toast.makeText(this, R.string.cg_toast_scopes_granted, Toast.LENGTH_SHORT).show()
            effectiveState().canChangeFeature(key, true) -> saveSetting(key, true)
        }
        while (!state.scopePending && queuedEnables.isNotEmpty()) {
            val next = queuedEnables.first()
            queuedEnables.remove(next)
            if (next != key) changeSetting(next, true)
        }
    }

    private fun saveSetting(key: String, enabled: Boolean) {
        val settings = preferences ?: return
        if (key in pendingChanges) return
        val appContext = applicationContext
        pendingChanges += key to enabled
        val executor = if (FeaturePolicy.requiresCompanion(key) || key == FeaturePolicy.WALLET) worker else settingsWorker
        executor.execute {
            var supportState: CompanionState? = null
            val result = runCatching {
                if (FeaturePolicy.requiresCompanion(key)) {
                    supportState = CompanionState.valueOf(CompanionSettings.INSTANCE.save(appContext, settings, key, enabled))
                } else if (key == FeaturePolicy.WALLET) {
                    WalletSettings.save(enabled, settings.getBoolean(key, false), WalletPayment(appContext), WalletNativeGesture(appContext)) { value ->
                        settings.edit().putBoolean(key, value).commit()
                    }
                } else {
                    FeatureConfig.save(settings, key, enabled)
                }
            }
            mainHandler.post {
                pendingChanges -= key
                dispatchToActivity {
                    syncPreferences()
                    // Đường ghi remote của các tính năng không-companion/wallet
                    // viết lại file coogle.xml về 0600; mở lại quyền đọc để
                    // module ở tiến trình khác vẫn đọc được file do app ghi.
                    CompanionSettings.makeWorldReadable(applicationContext)
                    result.onSuccess {
                        if (supportState != null) confirmCompanion(supportState)
                        if (state.pendingReboot) {
                            showShortToast(getString(R.string.pending_reboot_apply))
                        } else if (supportState == CompanionState.PENDING) {
                            showShortToast(getString(R.string.cg_toast_companion_reboot_needed))
                        } else if (FeaturePolicy.requiresReboot(key)) {
                            showShortToast(getString(R.string.cg_toast_system_reboot_needed))
                        } else {
                            val targets = FeatureScopes.reloadTargets(key)
                            if (targets.isNotEmpty()) {
                                pendingReloads.addAll(targets)
                                showShortToast(getString(R.string.cg_toast_reload_affected))
                            }
                        }
                    }.onFailure { error(it, R.string.cg_err_save_failed) }
                }
            }
        }
    }

    private fun checkCompanion(onDone: () -> Unit = {}) {
        val settings = preferences
        if (settings == null || busyState || companionCheckingState || state.scopePending) {
            onDone()
            return
        }
        companionCheckingState = true
        worker.execute {
            val result = runCatching {
                CompanionState.valueOf(CompanionSettings.INSTANCE.refresh(applicationContext, settings))
            }
            mainHandler.post {
                companionCheckingState = false
                onDone()
                dispatchToActivity {
                    result.onSuccess { installed ->
                        syncPreferences()
                        confirmCompanion(installed)
                        if (state.dialog == DialogKind.COMPANION && installed != CompanionState.DISABLED &&
                            installed != CompanionState.MISSING && state.features[FeaturePolicy.HEY_GOOGLE] == true)
                            readDetector()
                    }.onFailure {
                        lastCompanionCheck = null
                        state = state.copy(companionError = failureMessage(it, R.string.cg_err_companion_status_check))
                    }
                }
            }
        }
    }

    private var detectorRequest = 0
    private fun readDetector() {
        val request = ++detectorRequest
        worker.execute {
            val summary = when (runCatching { CompanionInstaller.detectorState() }.getOrNull()) {
                "dsp" -> R.string.cg_detector_dsp
                "software" -> R.string.cg_detector_software
                "inactive" -> R.string.cg_detector_inactive
                else -> R.string.cg_detector_unknown
            }
            mainHandler.post {
                if (!isDestroyed && detectorRequest == request && state.dialog == DialogKind.COMPANION)
                    state = state.copy(detectorSummary = summary)
            }
        }
    }

    private fun installCompanion() {
        val settings = preferences ?: return
        if (busyState || restartingState || state.scopePending || companionCheckingState) return
        val appContext = applicationContext
        lastCompanionCheck = null
        busyState = true
        dismissDialog()
        worker.execute {
            val result = runCatching {
                CompanionState.valueOf(CompanionSettings.INSTANCE.install(appContext, settings))
            }
            mainHandler.post {
                busyState = false
                dispatchToActivity {
                    syncPreferences()
                    result.onSuccess { installed ->
                        confirmCompanion(installed)
                        showDialog(DialogKind.INSTALLED)
                    }.onFailure {
                        val syncFailed = it is UserException && it.messageRes == R.string.cg_err_companion_sync
                        if (syncFailed) {
                            state = state.copy(companion = CompanionState.PENDING)
                            uiCache.edit { putString("companion", CompanionState.PENDING.name) }
                        }
                        if (RootShell.commandNotStarted(it) || syncFailed)
                            state = state.copy(companionError = failureMessage(it, R.string.cg_err_companion_status))
                        error(it, R.string.cg_err_companion_install_failed)
                    }
                }
            }
        }
    }

    private fun confirmCompanion(value: CompanionState) {
        lastCompanionCheck = SystemClock.elapsedRealtime()
        state = state.copy(companion = value, companionError = "")
        uiCache.edit { putString("companion", value.name) }
    }

    private fun restartTargets() = if (restartAffectedOnly) pendingReloads.toList() else emptyList()

    private fun restartScopes() {
        if (restartingState || busyState || state.scopePending || pendingChanges.isNotEmpty()) return
        val userId = android.os.Process.myUid() / 100000
        val targets = restartTargets()
        restartingState = true
        worker.execute {
            val result = runCatching {
                val granted = SettingsConnection.currentScope()
                val selected = if (targets.isEmpty()) granted else targets.filter { it in granted }
                val command = ScopeRestart.command(selected, userId)
                RootShell.run(command, 20)
            }
            mainHandler.post {
                restartingState = false
                if (result.isSuccess) pendingReloads.clear()
                dispatchToActivity {
                    result.onSuccess {
                        Toast.makeText(this, R.string.cg_toast_scopes_restarted, Toast.LENGTH_LONG).show()
                    }.onFailure { error(it, R.string.cg_err_restart_scopes_failed) }
                }
            }
        }
    }

    private fun openAssistant() {
        runCatching { AssistantSelection.open(this) }.onFailure { error(getString(R.string.cg_err_open_assistant_failed)) }
    }

    private fun openLiveCaptionSettings() {
        val candidates = listOf(
            Intent("com.android.settings.action.live_caption").setPackage("com.google.android.as"),
            Intent().setClassName(
                "com.google.android.as",
                "com.google.android.apps.miphone.aiai.captions.settingsui.settingsactivity.CaptionsSettingsActivity",
            ),
            Intent().setClassName(
                "com.google.android.as",
                "com.google.android.apps.miphone.aiai.captions.CaptionsSettingsActivity",
            ),
        )
        for (intent in candidates) {
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        val asiInstalled = runCatching {
            packageManager.getPackageInfo("com.google.android.as", 0)
        }.isSuccess
        error(getString(
            if (asiInstalled) R.string.cg_err_open_live_caption_settings
            else R.string.cg_err_live_caption_asi_not_installed
        ))
    }

    // Quick Toolbox: alias .Launcher mặc định tắt trong manifest (mở Coogle từ
    // icon khiên), nên trạng thái DEFAULT cũng tính là đang ẩn.
    private fun iconHidden(): Boolean {
        val setting = packageManager.getComponentEnabledSetting(
            ComponentName(this, "$packageName.Launcher"))
        return setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    private fun changeIconVisibility(hidden: Boolean) {
        if (hidden) showDialog(DialogKind.HIDE_ICON) else setIconHidden(false)
    }

    private fun setIconHidden(hidden: Boolean) {
        runCatching {
            packageManager.setComponentEnabledSetting(ComponentName(this, "$packageName.Launcher"),
                if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP)
            state = state.copy(iconHidden = hidden)
        }.onFailure { error(getString(R.string.cg_err_launcher_icon_failed)) }
    }

    private fun confirmDialog() {
        if (state.dialog == DialogKind.COMPANION) {
            installCompanion()
            return
        }
        val dialog = state.dialog
        dismissDialog()
        when (dialog) {
            DialogKind.RESTART -> restartScopes()
            DialogKind.HIDE_ICON -> setIconHidden(true)
            else -> Unit
        }
    }

    private fun showDialog(kind: DialogKind) {
        restartAffectedOnly = false
        state = state.copy(dialog = kind)
    }
    private fun dismissDialog() {
        detectorRequest++
        state = state.copy(dialog = DialogKind.NONE)
    }
    private fun error(message: String) { state = state.copy(dialog = DialogKind.ERROR, dialogText = message) }
    private fun error(failure: Throwable, @StringRes fallbackRes: Int) {
        state = state.copy(dialog = if (failure is RootShell.Failure &&
            failure.reason == RootShell.Reason.AUTHORIZATION) DialogKind.ROOT_REQUIRED else DialogKind.ERROR,
            dialogText = failureMessage(failure, fallbackRes))
    }
    private fun failureMessage(failure: Throwable, @StringRes fallbackRes: Int): String = when (failure) {
        is RootShell.Failure -> getString(failure.messageRes(fallbackRes))
        is UserException -> getString(failure.messageRes)
        else -> getString(fallbackRes)
    }
    private fun dismissUpdateDialog() {
        state = state.copy(availableUpdate = null)
    }

    /** Kiểm tra cập nhật thủ công từ trang Giới thiệu (không tự chạy). */
    private fun checkForUpdate() {
        if (updateInFlight) return
        updateInFlight = true
        checkingUpdateState = true
        updateWorker.execute {
            val result = AppUpdateChecker.checkLatestRelease()
            mainHandler.post {
                updateInFlight = false
                checkingUpdateState = false
                dispatchToActivity {
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable ->
                            state = state.copy(availableUpdate = result.info)
                        UpdateCheckResult.UpToDate ->
                            showShortToast(getString(R.string.cg_toast_update_latest))
                        UpdateCheckResult.NoReleaseYet ->
                            showShortToast(getString(R.string.cg_toast_update_no_release))
                        is UpdateCheckResult.Failed ->
                            showShortToast(getString(R.string.cg_toast_update_failed, result.message))
                    }
                }
            }
        }
    }

    private fun showShortToast(message: String) {
        activeToast?.cancel()
        activeToast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { error(getString(R.string.cg_err_open_url_failed, url.removePrefix("https://"))) }
    }

    private inline fun SharedPreferences.edit(block: SharedPreferences.Editor.() -> Unit) {
        edit().apply(block).apply()
    }
}
