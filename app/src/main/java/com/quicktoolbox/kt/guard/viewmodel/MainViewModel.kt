package com.quicktoolbox.kt.guard.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.UiPrefs
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.AppPreferences
import com.quicktoolbox.kt.guard.data.BackupPartitionItem
import com.quicktoolbox.kt.guard.data.DeviceInfo
import com.quicktoolbox.kt.guard.data.ExtractablePartition
import com.quicktoolbox.kt.guard.data.ExtractionPickerState
import com.quicktoolbox.kt.guard.data.FlashErrorDiagnosis
import com.quicktoolbox.kt.guard.data.FlashJobItem
import com.quicktoolbox.kt.guard.data.GuardPartition
import com.quicktoolbox.kt.guard.data.CorePartitionCatalog
import com.quicktoolbox.kt.guard.data.GuardProfileManager
import com.quicktoolbox.kt.guard.data.GuardSafety
import com.quicktoolbox.kt.guard.data.LogLevel
import com.quicktoolbox.kt.guard.data.LogLine
import com.quicktoolbox.kt.guard.data.MainTab
import com.quicktoolbox.kt.guard.data.PartitionFileMeta
import com.quicktoolbox.kt.guard.data.PowerAction
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.data.SlotTarget
import com.quicktoolbox.kt.guard.data.StagedManualFile
import com.quicktoolbox.kt.guard.data.ThemeMode
import com.quicktoolbox.kt.guard.ota.arb.ArbChecker
import com.quicktoolbox.kt.guard.ota.arb.ArbLookupService
import com.quicktoolbox.kt.guard.ota.engine.OtaExtractor
import kotlinx.coroutines.Job
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FlashLogState(
    val isVisible: Boolean = false,
    val isRunning: Boolean = false,
    val isSuccess: Boolean = false,
    val title: String = "",
    val stepLabel: String = "",
    val progress: Float = 0f,
    val logs: List<LogLine> = emptyList(),
    val showRebootButton: Boolean = false,
    val errorDiagnosis: FlashErrorDiagnosis? = null
)

data class MainUiState(
    val selectedTab: MainTab = MainTab.UPDATES,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledDark: Boolean = false,
    val language: AppLanguage = AppLanguage.VI,
    val autoArbDetection: Boolean = true,
    val hapticEnabled: Boolean = true,

    val deviceInfo: DeviceInfo = DeviceInfo(),
    val isRefreshingDevice: Boolean = true,

    // Tab trích xuất phân vùng từ file OTA có sẵn
    val isScanningPayload: Boolean = false,
    val extractionPicker: ExtractionPickerState? = null,
    val localExtractUri: Uri? = null,
    val localExtractName: String = "",

    // Tab 3: Post-OTA 3-Partition Flasher
    val guardProfile: Map<GuardPartition, PartitionFileMeta> = emptyMap(),
    val guardSelection: Map<GuardPartition, Boolean> = mapOf(
        GuardPartition.INIT_BOOT to true,
        GuardPartition.RECOVERY to true,
        GuardPartition.ABL to true
    ),

    // Tab 2: Backup Scanner
    val backupPartitions: List<BackupPartitionItem> = emptyList(),
    val isScanningPartitions: Boolean = false,
    val isScanningSha: Boolean = false,
    val extraPartitions: List<BackupPartitionItem> = emptyList(),
    val isLoadingExtraPartitions: Boolean = false,

    // Tab 3: Manual Flash
    val manualPartition: String = "init_boot",
    val manualSlotTarget: SlotTarget = SlotTarget.INACTIVE,
    val stagedManualFile: StagedManualFile? = null,

    val isImportingFile: Boolean = false,
    val snackbarMessage: String? = null,
    val pendingConfirmJobs: List<FlashJobItem>? = null,
    val flashLogState: FlashLogState = FlashLogState()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val profileManager = GuardProfileManager(application)
    private val otaExtractor = OtaExtractor(application)
    private val arbLookupService = ArbLookupService(ArbChecker(otaExtractor))
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    /**
     * Mutex chống chạy chồng thao tác Guard (flash/backup/trích xuất/nhập file):
     * hai luồng cùng lúc sẽ tranh flashLogState, thư mục tạm và file staging.
     */
    private val guardOpMutex = Mutex()

    private fun tryAcquireGuardOp(): Boolean {
        if (guardOpMutex.tryLock()) return true
        showSnackbar(
            if (_uiState.value.language == AppLanguage.VI) {
                "Đang có thao tác Guard khác chạy — chờ xong rồi thử lại."
            } else {
                "Another Guard operation is running — wait for it to finish."
            }
        )
        return false
    }

    private val _uiState = MutableStateFlow(
        run {
            MainUiState(
                themeMode = prefs.getThemeMode(),
                amoledDark = prefs.isAmoledDark(),
                language = prefs.getLanguage(),
                autoArbDetection = prefs.isAutoArbDetection(),
                hapticEnabled = prefs.isHapticEnabled()
            )
        }
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        loadSavedProfile()
        refreshDeviceInfo()
        syncSharedUiWithFiles()
    }

    /**
     * Đối chiếu cài đặt giao diện dùng chung với file ui_* (sửa từ WebUI module
     * hoặc bản cũ) bằng root, chạy nền một lần lúc mở Guard. Giá trị trong
     * SharedPreferences đã hiện ngay từ đầu; file mới hơn thì cập nhật theo.
     */
    private fun syncSharedUiWithFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            UiPrefs.syncWithRootFiles(getApplication<Application>())
            reloadSharedUi()
        }
    }

    /** Đọc lại cài đặt dùng chung (app chính có thể vừa đổi khi Guard ở nền). */
    fun reloadSharedUi() {
        val mode = prefs.getThemeMode()
        _uiState.update {
            it.copy(
                themeMode = mode,
                amoledDark = mode == ThemeMode.AMOLED,
                language = prefs.getLanguage(),
            )
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == MainTab.BACKUP) {
            val current = _uiState.value
            // The device probe may have completed before this tab was opened.
            // Start the first scan lazily, only when its results are needed.
            if (current.deviceInfo.isRooted &&
                current.backupPartitions.isEmpty() &&
                !current.isScanningPartitions
            ) {
                viewModelScope.launch(Dispatchers.IO) {
                    scanBackupPartitionsInternal(current.deviceInfo.activeSlot)
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode, amoledDark = mode == ThemeMode.AMOLED) }
    }

    fun setAmoledDark(enabled: Boolean) {
        prefs.setAmoledDark(enabled)
        reloadSharedUi()
    }

    fun setAutoArbDetection(enabled: Boolean) {
        prefs.setAutoArbDetection(enabled)
        _uiState.update { it.copy(autoArbDetection = enabled) }
    }

    fun setHapticEnabled(enabled: Boolean) {
        prefs.setHapticEnabled(enabled)
        _uiState.update { it.copy(hapticEnabled = enabled) }
    }

    private fun loadSavedProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            val profile = profileManager.loadProfile()
            _uiState.update { state ->
                val updatedSelection = GuardPartition.entries.associateWith { part ->
                    if (profile.containsKey(part)) state.guardSelection[part] ?: true else false
                }
                state.copy(
                    guardProfile = profile,
                    guardSelection = updatedSelection
                )
            }
        }
    }

    fun refreshDeviceInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isRefreshingDevice = true) }
            try {
                val info = RootUtils.fetchDeviceInfo(getApplication())
                _uiState.update { state -> state.copy(deviceInfo = info) }
                // Defer the partition scan (including full-device SHA-256 reads)
                // until the Backup tab is actually opened. This keeps Guard startup
                // responsive and avoids unnecessary UFS reads for users who only
                // use OTA extraction or post-OTA tools.
                val current = _uiState.value
                if (info.isRooted &&
                    current.selectedTab == MainTab.BACKUP &&
                    current.backupPartitions.isEmpty() &&
                    !current.isScanningPartitions
                ) {
                    scanBackupPartitionsInternal(info.activeSlot)
                }
            } finally {
                // Cờ làm mới tắt chắc chắn kể cả lỗi đọc thông tin máy.
                _uiState.update { it.copy(isRefreshingDevice = false) }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Tab 2: Active Slot Partition Scanner & Backup
    // ─────────────────────────────────────────────────────────────────────────

    fun rescanBackupPartitions() {
        val info = _uiState.value.deviceInfo
        if (!info.isRooted) {
            showSnackbar("Cần quyền Root để quét phân vùng.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            scanBackupPartitionsInternal(info.activeSlot)
        }
    }

    private var shaScanJob: Job? = null

    private fun scanBackupPartitionsInternal(activeSlot: String) {
        _uiState.update { it.copy(isScanningPartitions = true) }
        try {
            val existingShaByPath = _uiState.value.backupPartitions
                .mapNotNull { item -> item.sha256?.let { item.blockPath to it } }
                .toMap()

            val scanned = RootUtils.scanCoreActivePartitions(activeSlot).map { item ->
                item.copy(sha256 = existingShaByPath[item.blockPath])
            }
            _uiState.update { it.copy(backupPartitions = scanned) }
            autoComputeShaForVisiblePartitions(scanned)
        } finally {
            _uiState.update { it.copy(isScanningPartitions = false) }
        }
    }

    private fun autoComputeShaForVisiblePartitions(items: List<BackupPartitionItem>) {
        val pending = items.filter { it.sha256 == null }
        if (pending.isEmpty()) return
        shaScanJob?.cancel()
        shaScanJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isScanningSha = true) }
            try {
                for (item in pending) {
                    val hash = RootUtils.computePartitionSha256(item.blockPath)
                    if (hash != null) {
                        _uiState.update { state ->
                            state.copy(
                                backupPartitions = state.backupPartitions.map { existing ->
                                    if (existing.blockPath == item.blockPath) existing.copy(sha256 = hash)
                                    else existing
                                }
                            )
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(isScanningSha = false) }
            }
        }
    }

    fun scanBackupSha256() {
        val items = _uiState.value.backupPartitions
        if (!_uiState.value.deviceInfo.isRooted || items.isEmpty() || _uiState.value.isScanningSha) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isScanningSha = true) }
            for (item in items) {
                val hash = RootUtils.computePartitionSha256(item.blockPath)
                if (hash != null) {
                    _uiState.update { state ->
                        state.copy(
                            backupPartitions = state.backupPartitions.map { existing ->
                                if (existing.blockPath == item.blockPath) existing.copy(sha256 = hash)
                                else existing
                            }
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isScanningSha = false,
                    snackbarMessage = if (it.language == AppLanguage.VI) {
                        "Đã quét xong SHA-256 cho ${items.size} phân vùng"
                    } else {
                        "Finished SHA-256 scan for ${items.size} partitions"
                    }
                )
            }
        }
    }

    fun toggleBackupPartition(blockPath: String, checked: Boolean) {
        _uiState.update { state ->
            state.copy(
                backupPartitions = state.backupPartitions.map { item ->
                    if (item.blockPath == blockPath) item.copy(isSelected = checked) else item
                }
            )
        }
    }

    fun toggleSelectAllBackup(selectAll: Boolean) {
        _uiState.update { state ->
            state.copy(
                backupPartitions = state.backupPartitions.map { it.copy(isSelected = selectAll) }
            )
        }
    }

    fun loadExtraPartitions() {
        val info = _uiState.value.deviceInfo
        if (!info.isRooted) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingExtraPartitions = true) }
            try {
                val existingBases = _uiState.value.backupPartitions.map { it.baseName }.toSet()
                val extras = RootUtils.scanExtraDevicePartitions(info.activeSlot, existingBases)
                _uiState.update { it.copy(extraPartitions = extras) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (it.language == AppLanguage.VI) {
                            "Không thể quét thêm phân vùng: ${e.message ?: "lỗi không xác định"}"
                        } else {
                            "Could not scan extra partitions: ${e.message ?: "unknown error"}"
                        }
                    )
                }
            } finally {
                _uiState.update { it.copy(isLoadingExtraPartitions = false) }
            }
        }
    }

    fun addExtraPartition(item: BackupPartitionItem) {
        val alreadyExists = _uiState.value.backupPartitions.any { it.blockPath == item.blockPath }
        if (alreadyExists) return
        _uiState.update { state ->
            state.copy(
                backupPartitions = state.backupPartitions + item.copy(isSelected = true),
                extraPartitions = state.extraPartitions.filterNot { it.blockPath == item.blockPath }
            )
        }
        // Automatically compute SHA-256 only for the newly added visible partition
        viewModelScope.launch(Dispatchers.IO) {
            val hash = RootUtils.computePartitionSha256(item.blockPath)
            if (hash != null) {
                _uiState.update { state ->
                    state.copy(
                        backupPartitions = state.backupPartitions.map { existing ->
                            if (existing.blockPath == item.blockPath) existing.copy(sha256 = hash)
                            else existing
                        }
                    )
                }
            }
        }
    }

    fun backupSinglePartition(item: BackupPartitionItem) {
        executeBackupItems(listOf(item))
    }

    fun backupSelectedPartitions() {
        val selected = _uiState.value.backupPartitions.filter { it.isSelected }
        if (selected.isEmpty()) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) "Vui lòng chọn ít nhất 1 phân vùng để Backup."
                else "Please select at least 1 partition to Backup."
            )
            return
        }
        executeBackupItems(selected)
    }

    private fun executeBackupItems(items: List<BackupPartitionItem>) {
        val info = _uiState.value.deviceInfo
        if (!info.isRooted) {
            showSnackbar("Root required.")
            return
        }

        if (!tryAcquireGuardOp()) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val backupTimestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
                val sdcardBackupDir = RootUtils.buildSdcardBackupDir(
                    osDisplayId = info.osDisplayId.ifBlank { info.model },
                    timestamp = backupTimestamp
                )

                val runningTitle = if (items.size == 1) {
                    "Đang Backup ${items.first().blockName}"
                } else {
                    "Đang Backup ${items.size} phân vùng"
                }

                _uiState.update {
                    it.copy(
                        flashLogState = FlashLogState(
                            isVisible = true,
                            isRunning = true,
                            isSuccess = false,
                            title = runningTitle,
                            stepLabel = "Chuẩn bị sao lưu sang bộ nhớ...",
                            progress = 0.05f,
                            logs = emptyList(),
                            showRebootButton = false
                        )
                    )
                }

                appendLog("━━━ Bắt đầu Backup (${items.size} phân vùng) ━━━", LogLevel.INFO)
                appendLog("Đường dẫn lưu: $sdcardBackupDir", LogLevel.INFO)

                val totalNeeded = items.sumOf { it.sizeBytes }
                if (GuardSafety.hasFreeSpace("/sdcard", totalNeeded) == false) {
                    appendLog(
                        "LỖI: Không đủ dung lượng trống cho backup (${RootUtils.formatBytes(totalNeeded)}). " +
                            "Hãy giải phóng bộ nhớ rồi thử lại.",
                        LogLevel.ERROR
                    )
                    _uiState.update { state ->
                        state.copy(
                            flashLogState = state.flashLogState.copy(
                                isRunning = false,
                                isSuccess = false,
                                progress = 1f,
                                title = "Backup thất bại — thiếu dung lượng",
                                stepLabel = "Không đủ dung lượng trống trên bộ nhớ.",
                                showRebootButton = false
                            )
                        )
                    }
                    return@launch
                }

                var successCount = 0
                val checksumEntries = mutableListOf<Pair<String, String>>()

                items.forEachIndexed { idx, item ->
                    val baseProgress = idx.toFloat() / items.size.toFloat()
                    updateLogProgress(baseProgress + 0.1f, "Đang backup ${item.blockName}...")

                    val sha256 = RootUtils.backupPartitionToSdcard(
                        item = item,
                        sdcardDir = sdcardBackupDir,
                        onLog = { msg, level -> appendLog(msg, level) }
                    )

                    if (sha256 != null) {
                        successCount++
                        checksumEntries.add("${item.baseName}.img" to sha256)

                        // Update SHA-256 directly on the Backup Scanner row
                        _uiState.update { state ->
                            state.copy(
                                backupPartitions = state.backupPartitions.map { existing ->
                                    if (existing.blockPath == item.blockPath) existing.copy(sha256 = sha256)
                                    else existing
                                }
                            )
                        }
                    }
                }

                var checksumsWritten = false
                if (checksumEntries.isNotEmpty()) {
                    checksumsWritten = RootUtils.writeBackupChecksumsToSdcard(sdcardBackupDir, checksumEntries)
                    if (checksumsWritten) {
                        appendLog("✓ Đã tạo file xác thực: $sdcardBackupDir/sha256sums.txt", LogLevel.INFO)
                        appendLog("✓ Backup thành công tại:\n$sdcardBackupDir", LogLevel.SUCCESS)
                    } else {
                        appendLog(
                            "⚠ Không ghi được sha256sums.txt — bản backup này sẽ không nạp lại để flash được.",
                            LogLevel.WARNING
                        )
                    }
                }

                val allOk = successCount == items.size && successCount > 0 && checksumsWritten
                ActivityLog.record(
                    getApplication<Application>(), ActivityLog.SRC_APP,
                    "Guard: backup phân vùng " + if (allOk) "xong ($successCount/${items.size})"
                    else "chưa hoàn tất ($successCount/${items.size})",
                    !allOk
                )
                appendLog(
                    if (allOk) "━━━ Hoàn tất Backup ($successCount/${items.size} phân vùng) ━━━"
                    else "━━━ Kết thúc Backup ($successCount/${items.size} thành công) ━━━",
                    if (allOk) LogLevel.SUCCESS else LogLevel.WARNING
                )

                _uiState.update { state ->
                    val isVi = state.language == AppLanguage.VI
                    val diagnosis = if (allOk) null
                    else RootUtils.diagnoseFlashError(state.flashLogState.logs, isVi)
                    state.copy(
                        flashLogState = state.flashLogState.copy(
                            isRunning = false,
                            isSuccess = allOk,
                            progress = 1f,
                            title = if (allOk) {
                                if (items.size == 1) "Đã Backup xong ${items.first().blockName}"
                                else "Đã Backup xong $successCount phân vùng"
                            } else {
                                "Backup chưa hoàn tất ($successCount/${items.size})"
                            },
                            stepLabel = if (successCount > 0) {
                                "Đã lưu tại: $sdcardBackupDir"
                            } else {
                                "Backup thất bại — kiểm tra nguyên nhân bên dưới."
                            },
                            showRebootButton = false,
                            errorDiagnosis = diagnosis
                        )
                    )
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Tab 1: Post-OTA 3-Partition Flasher
    // ─────────────────────────────────────────────────────────────────────────

    fun toggleGuardPartition(partition: GuardPartition, checked: Boolean) {
        _uiState.update { state ->
            if (!state.guardProfile.containsKey(partition)) return@update state
            state.copy(
                guardSelection = state.guardSelection + (partition to checked)
            )
        }
    }

    fun importGuardPartition(partition: GuardPartition, uri: Uri) {
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isImportingFile = true) }
                val result = profileManager.importPartitionFromUri(partition, uri)
                result.onSuccess { meta ->
                    _uiState.update { state ->
                        state.copy(
                            isImportingFile = false,
                            guardProfile = state.guardProfile + (partition to meta),
                            guardSelection = state.guardSelection + (partition to true),
                            snackbarMessage = "Đã nhập ${meta.fileName} (${RootUtils.formatBytes(meta.sizeBytes)})"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            isImportingFile = false,
                            snackbarMessage = err.message ?: "Không thể nhập tệp .img"
                        )
                    }
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun loadFromLatestBackup() {
        if (!_uiState.value.deviceInfo.isRooted) {
            showSnackbar("Cần quyền Root để đọc thư mục Backup.")
            return
        }
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isImportingFile = true) }
                val result = profileManager.importFromLatestSdcardBackup()
                result.onSuccess { (folderName, importedMap) ->
                    _uiState.update { state ->
                        val mergedProfile = state.guardProfile + importedMap
                        val mergedSelection = state.guardSelection + importedMap.keys.associateWith { true }
                        state.copy(
                            isImportingFile = false,
                            guardProfile = mergedProfile,
                            guardSelection = mergedSelection,
                            snackbarMessage = if (state.language == AppLanguage.VI) {
                                "Đã nạp ${importedMap.size} file từ Backup: $folderName"
                            } else {
                                "Loaded ${importedMap.size} image(s) from: $folderName"
                            }
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            isImportingFile = false,
                            snackbarMessage = err.message ?: "Không tìm thấy bản Backup hợp lệ."
                        )
                    }
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun clearGuardPartition(partition: GuardPartition) {
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                profileManager.clearPartition(partition)
                _uiState.update { state ->
                    state.copy(
                        guardProfile = state.guardProfile - partition,
                        guardSelection = state.guardSelection + (partition to false),
                        snackbarMessage = "Đã xóa ${partition.defaultFileName}"
                    )
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun requestPostOtaFlash() {
        val state = _uiState.value
        if (!state.deviceInfo.isRooted) {
            showSnackbar("Cần quyền Root để thực hiện Flash.")
            return
        }
        val targetSlot = state.deviceInfo.inactiveSlot
        if (targetSlot.isBlank()) {
            showSnackbar("Không xác định được Inactive Slot trên thiết bị này.")
            return
        }

        val selected = GuardPartition.entries.mapNotNull { part ->
            val checked = state.guardSelection[part] == true
            val meta = state.guardProfile[part]
            if (checked && meta != null) part to meta else null
        }
        if (selected.isEmpty()) {
            showSnackbar("Vui lòng chọn ít nhất 1 phân vùng đã có file .img.")
            return
        }
        if (!tryAcquireGuardOp()) return
        _uiState.update { it.copy(isImportingFile = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jobs = selected.map { (part, meta) ->
                    validateAndBuildJob(
                        partition = part.partitionName,
                        slotSuffix = targetSlot,
                        sourceFilePath = meta.filePath,
                        displayName = meta.fileName,
                        sha256 = meta.sha256,
                        isTemporaryFile = false,
                        activeSlotSuffix = state.deviceInfo.activeSlot
                    )
                }
                _uiState.update { it.copy(pendingConfirmJobs = jobs) }
            } catch (e: Exception) {
                showSnackbar(e.message ?: "Không qua được kiểm tra an toàn trước flash.")
            } finally {
                _uiState.update { it.copy(isImportingFile = false) }
                guardOpMutex.unlock()
            }
        }
    }

    /**
     * Kiểm tra an toàn trước flash và dựng job kèm cảnh báo cứng cho sheet xác
     * nhận. Ném IllegalStateException với lý do rõ ràng khi phải chặn
     * (phân vùng nhạy cảm, khe đang chạy, magic sai, file lớn hơn phân vùng,
     * hạ ARB). RootUtils.flashPartition kiểm tra lại lần cuối khi ghi thật.
     */
    private fun validateAndBuildJob(
        partition: String,
        slotSuffix: String,
        sourceFilePath: String,
        displayName: String,
        sha256: String?,
        isTemporaryFile: Boolean,
        activeSlotSuffix: String
    ): FlashJobItem {
        val isVi = _uiState.value.language == AppLanguage.VI
        fun fail(vi: String, en: String): Nothing =
            throw IllegalStateException(if (isVi) vi else en)

        if (!RootUtils.isValidPartitionName(partition)) {
            fail("Tên phân vùng không hợp lệ.", "Invalid partition name.")
        }
        if (GuardSafety.isDeniedManualPartition(partition)) {
            fail(
                "Phân vùng '$partition' chứa dữ liệu riêng của máy/trạng thái hệ thống — Guard không cho flash phân vùng này.",
                "Partition '$partition' holds device-unique data — Guard refuses to flash it."
            )
        }
        // Fail-closed như RootUtils.flashPartition: có khe mà không rõ
        // khe đang chạy thì chặn ngay từ bước dựng job.
        val slotted = slotSuffix.isNotBlank() || RootUtils.hasSlottedVariant(partition)
        if (slotted && activeSlotSuffix.trim() !in listOf("_a", "_b")) {
            fail(
                "Không xác định được khe đang chạy của máy (ro.boot.slot_suffix='${activeSlotSuffix.trim()}') " +
                    "nên không phân biệt được khe chờ với khe đang chạy. Guard chặn flash để tránh ghi đè khe đang chạy.",
                "Cannot determine the active slot (ro.boot.slot_suffix='${activeSlotSuffix.trim()}'), " +
                    "so the inactive slot cannot be told apart from the running one. Flash blocked."
            )
        }
        val isActiveSlotTarget = slotSuffix.isNotBlank() && slotSuffix == activeSlotSuffix.trim()
        if (slotSuffix.isBlank() && slotted) {
            fail(
                "Phân vùng '$partition' có khe _a/_b trên máy này — hãy chọn khe chờ.",
                "Partition '$partition' is slotted on this device — choose the inactive slot."
            )
        }
        val file = File(sourceFilePath)
        if (!file.exists() || file.length() <= 0L) {
            fail("File ảnh không tồn tại hoặc rỗng.", "Image file is missing or empty.")
        }
        GuardSafety.imageMagicError(partition, file)?.let { magicError ->
            fail(magicError, magicError)
        }
        val partSize = RootUtils.partitionSizeBytes(partition, slotSuffix)
            ?: fail(
                "Không tìm thấy phân vùng đích $partition$slotSuffix trên máy.",
                "Target partition $partition$slotSuffix not found."
            )
        if (file.length() > partSize) {
            fail(
                "File (${RootUtils.formatBytes(file.length())}) lớn hơn phân vùng đích (${RootUtils.formatBytes(partSize)}).",
                "Image is larger than the target partition."
            )
        }

        val warnings = mutableListOf<String>()
        if (!GuardSafety.fileNameMatchesPartition(displayName, partition)) {
            warnings.add(
                if (isVi) {
                    "Tên file '$displayName' không khớp phân vùng '$partition' — kiểm tra lại đã chọn đúng file chưa."
                } else {
                    "File name '$displayName' does not match partition '$partition'."
                }
            )
        }
        if (GuardSafety.isFirmwareChainPartition(partition)) {
            warnings.add(
                if (isVi) {
                    "'$partition' thuộc chuỗi firmware khởi động: flash sai phiên bản/model có thể hard-brick (9008)."
                } else {
                    "'$partition' is boot firmware: a mismatched image can hard-brick the device."
                }
            )
        }
        if (isActiveSlotTarget) {
            warnings.add(
                if (isVi) {
                    "ĐÍCH LÀ KHE ĐANG CHẠY: ghi đè có thể khiến thiết bị không khởi động được. Phải tick xác nhận riêng trước khi flash."
                } else {
                    "TARGET IS THE ACTIVE SLOT: overwriting it may make the device unbootable. A separate acknowledgement is required."
                }
            )
        }
        if (slotSuffix.isBlank()) {
            warnings.add(
                if (isVi) {
                    "Flash dạng không hậu tố khe — chỉ dùng khi chắc chắn phân vùng này không có khe A/B."
                } else {
                    "Flashing without a slot suffix."
                }
            )
        }
        if (file.length() * 2 < partSize) {
            warnings.add(
                if (isVi) {
                    "File nhỏ hơn một nửa phân vùng đích; phần đuôi còn lại sẽ bị xoá trắng (zero-fill)."
                } else {
                    "Image is less than half the partition size; the tail will be zero-filled."
                }
            )
        }

        var arbSummary: String? = null
        var arbWarning = false
        var arbUnknown = false
        if (GuardSafety.isArbPartition(partition)) {
            val fileArb = GuardSafety.parseImageArb(file)
            val deviceArb = RootUtils.readCurrentDeviceArb(activeSlotSuffix, file.parentFile)
            when {
                fileArb != null && deviceArb != null && fileArb < deviceArb -> fail(
                    "Chặn hạ ARB: file có ARB $fileArb thấp hơn ARB máy ($deviceArb). Flash có thể hard-brick (9008).",
                    "ARB downgrade blocked: image ARB $fileArb is lower than device ARB $deviceArb."
                )
                fileArb != null && deviceArb != null && fileArb > deviceArb -> {
                    arbWarning = true
                    arbSummary = if (isVi) {
                        "ARB: file $fileArb > máy $deviceArb — boot khe mới sẽ nâng fuse, không hạ cấp lại được."
                    } else {
                        "ARB: image $fileArb > device $deviceArb — booting will raise the fuse."
                    }
                }
                fileArb != null && deviceArb != null ->
                    arbSummary = if (isVi) {
                        "ARB: file $fileArb = máy $deviceArb (khớp)."
                    } else {
                        "ARB: image $fileArb = device $deviceArb (match)."
                    }
                else -> {
                    arbWarning = true
                    arbUnknown = true
                    arbSummary = if (isVi) {
                        "ARB: không đọc được ${if (fileArb == null) "của file" else "của máy"} — " +
                            "KHÔNG xác minh được Anti-Rollback. Nếu file thật ra có ARB thấp hơn máy, " +
                            "flash có thể hard-brick (9008). Phải tick xác nhận riêng ở bước xác nhận " +
                            "flash mới ghi được."
                    } else {
                        "ARB: could not read ${if (fileArb == null) "image" else "device"} ARB — " +
                            "Anti-Rollback UNVERIFIED. A separate acknowledgement is required before flashing."
                    }
                }
            }
            if (arbWarning) arbSummary?.let { warnings.add(it) }
        }

        return FlashJobItem(
            partition = partition,
            slotSuffix = slotSuffix,
            sourceFilePath = sourceFilePath,
            displayName = displayName,
            sizeBytes = file.length(),
            sha256 = sha256,
            isDangerous = CorePartitionCatalog.isDangerous(partition) ||
                GuardSafety.isFirmwareChainPartition(partition) || arbWarning,
            isTemporaryFile = isTemporaryFile,
            warnings = warnings,
            arbSummary = arbSummary,
            arbUnknown = arbUnknown,
            isActiveSlotTarget = isActiveSlotTarget
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Tab 3: Manual Flash
    // ─────────────────────────────────────────────────────────────────────────

    fun selectManualPartition(partition: String) {
        val trimmed = partition.trim()
        if (GuardSafety.isDeniedManualPartition(trimmed)) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) {
                    "Phân vùng '$trimmed' chứa dữ liệu riêng của máy — Guard không cho flash phân vùng này."
                } else {
                    "Partition '$trimmed' holds device-unique data — flashing it is blocked."
                }
            )
            return
        }
        _uiState.update { it.copy(manualPartition = trimmed) }
    }

    fun selectManualSlotTarget(target: SlotTarget) {
        if (target == SlotTarget.ACTIVE && _uiState.value.deviceInfo.activeSlot !in listOf("_a", "_b")) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) "Không xác định được khe đang chạy."
                else "Cannot determine the active slot."
            )
            return
        }
        _uiState.update { it.copy(manualSlotTarget = target) }
    }

    fun importManualFile(uri: Uri) {
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isImportingFile = true) }
                val result = profileManager.stageManualFlashUri(uri)
                result.onSuccess { staged ->
                    _uiState.update {
                        it.copy(
                            isImportingFile = false,
                            stagedManualFile = staged,
                            snackbarMessage = "Đã chọn ${staged.fileName} (${RootUtils.formatBytes(staged.sizeBytes)})"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isImportingFile = false,
                            snackbarMessage = err.message ?: "Không thể đọc tệp .img"
                        )
                    }
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun clearManualFile() {
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                profileManager.cleanupManualCache()
                _uiState.update { it.copy(stagedManualFile = null) }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun requestManualFlash() {
        val state = _uiState.value
        if (!state.deviceInfo.isRooted) {
            showSnackbar("Cần quyền Root để thực hiện Flash.")
            return
        }
        val partition = state.manualPartition.trim()
        if (!RootUtils.isValidPartitionName(partition)) {
            showSnackbar("Tên phân vùng không hợp lệ (chỉ dùng chữ cái, số và dấu gạch dưới '_').")
            return
        }
        if (GuardSafety.isDeniedManualPartition(partition)) {
            showSnackbar("Phân vùng '$partition' chứa dữ liệu riêng của máy — Guard không cho flash phân vùng này.")
            return
        }
        val staged = state.stagedManualFile
        if (staged == null) {
            showSnackbar("Vui lòng chọn file .img trước khi Flash.")
            return
        }

        val slotSuffix = when (state.manualSlotTarget) {
            SlotTarget.INACTIVE -> state.deviceInfo.inactiveSlot.ifBlank {
                showSnackbar("Không xác định được Inactive Slot.")
                return
            }
            SlotTarget.ACTIVE -> state.deviceInfo.activeSlot.ifBlank {
                showSnackbar("Không xác định được Active Slot.")
                return
            }
            SlotTarget.NO_SUFFIX -> ""
        }

        if (!tryAcquireGuardOp()) return
        _uiState.update { it.copy(isImportingFile = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val job = validateAndBuildJob(
                    partition = partition,
                    slotSuffix = slotSuffix,
                    sourceFilePath = staged.filePath,
                    displayName = staged.fileName,
                    sha256 = staged.sha256,
                    isTemporaryFile = true,
                    activeSlotSuffix = state.deviceInfo.activeSlot
                )
                _uiState.update { it.copy(pendingConfirmJobs = listOf(job)) }
            } catch (e: Exception) {
                showSnackbar(e.message ?: "Không qua được kiểm tra an toàn trước flash.")
            } finally {
                _uiState.update { it.copy(isImportingFile = false) }
                guardOpMutex.unlock()
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Flash Execution & Power Actions
    // ─────────────────────────────────────────────────────────────────────────

    fun dismissConfirmSheet() {
        _uiState.update { it.copy(pendingConfirmJobs = null) }
    }

    fun executeConfirmedJobs(
        arbUnknownConfirmed: Boolean = false,
        activeSlotConfirmed: Boolean = false
    ) {
        val jobs = _uiState.value.pendingConfirmJobs ?: return
        // Fail-closed ngay ở cổng vào: có job ARB chưa đọc được mà sheet
        // chưa ghi nhận tick xác nhận cứng riêng thì không chạy job nào.
        if (jobs.any { it.isActiveSlotTarget } && !activeSlotConfirmed) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) {
                    "Đích là khe đang chạy — hãy tick xác nhận riêng trước khi flash."
                } else {
                    "The target is the active slot — tick the separate acknowledgement before flashing."
                }
            )
            return
        }
        if (jobs.any { it.arbUnknown } && !arbUnknownConfirmed) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) {
                    "ARB chưa xác minh được — hãy tick xác nhận riêng trong hộp xác nhận flash."
                } else {
                    "ARB is unverified — tick the separate acknowledgement in the flash confirmation."
                }
            )
            return
        }
        if (!tryAcquireGuardOp()) return
        val activeSlotSuffix = _uiState.value.deviceInfo.activeSlot
        _uiState.update {
            it.copy(
                pendingConfirmJobs = null,
                flashLogState = FlashLogState(
                    isVisible = true,
                    isRunning = true,
                    isSuccess = false,
                    title = if (jobs.size == 1) {
                        "Đang Flash ${jobs.first().partition}${jobs.first().slotSuffix}"
                    } else {
                        "Đang Flash ${jobs.size} phân vùng"
                    },
                    stepLabel = "Khởi tạo tiến trình Root...",
                    progress = 0.02f,
                    logs = emptyList(),
                    showRebootButton = false
                )
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                var allSucceeded = true
                val hasTemporaryFile = jobs.any { it.isTemporaryFile }
                val completed = mutableListOf<FlashJobItem>()
                var failedJob: FlashJobItem? = null

                for ((index, job) in jobs.withIndex()) {
                    val stepWeight = 1f / jobs.size.toFloat()
                    val baseProgress = index * stepWeight

                    val ok = RootUtils.flashPartition(
                        item = job,
                        activeSlotSuffix = activeSlotSuffix,
                        // Sheet xác nhận chỉ cho bấm Flash sau khi tick xác
                        // nhận cứng riêng cho job ARB chưa đọc được; cờ này
                        // là bằng chứng xác nhận đó cho cổng fail-closed.
                        arbUnknownConfirmed = arbUnknownConfirmed,
                        activeSlotConfirmed = activeSlotConfirmed,
                        onStepProgress = { subProgress, label ->
                            updateLogProgress(baseProgress + subProgress * stepWeight, label)
                        },
                        onLog = { msg, level -> appendLog(msg, level) }
                    )

                    if (!ok) {
                        allSucceeded = false
                        failedJob = job
                        appendLog(
                            "✗ Đã dừng tiến trình ngay lập tức do lỗi tại ${job.partition}${job.slotSuffix}!",
                            LogLevel.ERROR
                        )
                        break
                    }
                    completed.add(job)
                }

                if (allSucceeded) {
                    appendLog(
                        "━━━ TẤT CẢ ${jobs.size} PHÂN VÙNG ĐÃ FLASH & XÁC MINH SHA-256 THÀNH CÔNG ━━━",
                        LogLevel.SUCCESS
                    )
                    if (hasTemporaryFile) {
                        profileManager.cleanupManualCache()
                        _uiState.update { it.copy(stagedManualFile = null) }
                        appendLog("Đã dọn dẹp tệp tạm trong cacheDir.", LogLevel.INFO)
                    }
                } else {
                    // Hướng dẫn khôi phục theo trạng thái dở dang (G-T12).
                    val remaining = jobs.drop(completed.size)
                    appendLog("━━━ TRẠNG THÁI KHE ĐÍCH SAU LỖI ━━━", LogLevel.WARNING)
                    if (completed.isNotEmpty()) {
                        appendLog(
                            "Đã flash xong: " + completed.joinToString(", ") { "${it.partition}${it.slotSuffix}" },
                            LogLevel.WARNING
                        )
                    } else {
                        appendLog("Chưa phân vùng nào flash xong.", LogLevel.WARNING)
                    }
                    appendLog(
                        "Chưa xong: " + remaining.joinToString(", ") { "${it.partition}${it.slotSuffix}" },
                        LogLevel.WARNING
                    )
                    appendLog(
                        "KHÔNG khởi động lại sang khe đích khi tổ hợp phân vùng chưa đủ/đồng bộ. " +
                            "Khe đang chạy không bị đụng tới. Hãy flash lại phần còn lại bằng file đúng " +
                            "(gồm cả phân vùng lỗi ${failedJob?.partition ?: ""} vì nó có thể đã ghi dở), " +
                            "hoặc khôi phục khe đích từ bản Backup. Chỉ reboot khi mọi phân vùng đã xác minh SHA-256.",
                        LogLevel.ERROR
                    )
                    if (hasTemporaryFile) {
                        appendLog(
                            "Đã giữ lại file tạm đã chọn để bạn thử flash lại, không xoá khi lỗi.",
                            LogLevel.INFO
                        )
                    }
                }

                val finishedTitle = if (allSucceeded) {
                    if (jobs.size == 1) {
                        "Đã Flash xong ${jobs.first().partition}${jobs.first().slotSuffix}"
                    } else {
                        "Đã Flash xong ${jobs.size} phân vùng"
                    }
                } else {
                    if (jobs.size == 1) {
                        "Flash thất bại: ${jobs.first().partition}${jobs.first().slotSuffix}"
                    } else {
                        "Flash thất bại (${completed.size}/${jobs.size} xong)"
                    }
                }

                ActivityLog.record(
                    getApplication<Application>(), ActivityLog.SRC_APP,
                    "Guard: " + finishedTitle.replaceFirstChar { it.lowercase() },
                    !allSucceeded
                )
                _uiState.update { state ->
                    val isVi = state.language == AppLanguage.VI
                    val diagnosis = if (allSucceeded) null
                    else RootUtils.diagnoseFlashError(state.flashLogState.logs, isVi)
                    state.copy(
                        flashLogState = state.flashLogState.copy(
                            isRunning = false,
                            isSuccess = allSucceeded,
                            progress = if (allSucceeded) 1f else state.flashLogState.progress,
                            title = finishedTitle,
                            stepLabel = if (allSucceeded) {
                                "Hoàn tất! Đã xác minh SHA-256 thành công."
                            } else {
                                diagnosis?.title ?: "Quá trình Flash thất bại — kiểm tra log bên dưới."
                            },
                            showRebootButton = allSucceeded,
                            errorDiagnosis = diagnosis
                        )
                    )
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun dismissLogSheet() {
        if (_uiState.value.flashLogState.isRunning) return
        _uiState.update {
            it.copy(flashLogState = it.flashLogState.copy(isVisible = false))
        }
    }

    fun executePowerAction(action: PowerAction) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = RootUtils.executePowerAction(action)
            if (!ok) {
                showSnackbar("Không thể thực thi lệnh '${action.command}' (kiểm tra quyền Root).")
            }
        }
    }

    /** Khởi động lại SystemUI để áp dụng cài đặt Lời bài hát Fluid Cloud. */
    fun restartSystemUi() {
        viewModelScope.launch(Dispatchers.IO) {
            val isVi = _uiState.value.language == AppLanguage.VI
            val ok = shop.terramoor.github.io.settings.ColorLyricBridge.restartSystemUiWithRoot()
            showSnackbar(
                if (ok) {
                    if (isVi) "Đã khởi động lại SystemUI." else "SystemUI restarted."
                } else {
                    if (isVi) "Cần quyền Root để khởi động lại SystemUI."
                    else "Root access is required to restart SystemUI."
                }
            )
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun setLocalExtractZip(uri: Uri, displayName: String) {
        _uiState.update {
            it.copy(
                localExtractUri = uri,
                localExtractName = displayName
            )
        }
    }

    fun scanPayloadPartitions(source: String, versionLabel: String) {
        if (source.startsWith("http://", ignoreCase = true)) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) {
                    "Chỉ nhận link OTA https (link http không an toàn). Hãy dùng link https."
                } else {
                    "Only https OTA links are accepted."
                }
            )
            return
        }
        if (!tryAcquireGuardOp()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isScanningPayload = true) }
                val session = otaExtractor.open(source)
                val partitions = otaExtractor.listPartitions(session).map {
                    ExtractablePartition(name = it.name, sizeBytes = it.sizeBytes)
                }
                val resolvedLabel = session.metadataMap.otaId.ifBlank { versionLabel }

                // Kiểm tra ARB thật khi toggle bật: đọc xbl_config của gói và
                // so với ARB hiện tại của máy.
                var arbSummary: String? = null
                var arbIsWarning = false
                val state = _uiState.value
                val isVi = state.language == AppLanguage.VI
                val hasArbPartition = session.manifest.partitionsList.any {
                    GuardSafety.isArbPartition(it.partitionName)
                }
                if (state.autoArbDetection && hasArbPartition) {
                    val cacheKey = source + "|" + session.metadataMap.otaId + "|" +
                        session.manifest.partitionsList.sumOf { it.newPartitionInfo.size }
                    val packageArb = arbLookupService.lookupSession(session, cacheKey)
                    val deviceArb = if (state.deviceInfo.isRooted) {
                        RootUtils.readCurrentDeviceArb(
                            state.deviceInfo.activeSlot,
                            getApplication<Application>().cacheDir
                        )
                    } else {
                        null
                    }
                    when {
                        packageArb == null -> {
                            arbIsWarning = true
                            arbSummary = if (isVi) {
                                "ARB: không đọc được chỉ số Anti-Rollback từ gói OTA này. " +
                                    "Flash abl/xbl sẽ phải tick xác nhận cứng riêng vì ARB chưa xác minh; cổng chặn hạ ARB vẫn kiểm tra lại lúc flash."
                            } else {
                                "ARB: could not read the Anti-Rollback index from this OTA package."
                            }
                        }
                        deviceArb == null -> {
                            arbIsWarning = true
                            arbSummary = if (isVi) {
                                "ARB gói OTA: ${packageArb.arbIndex}. Chưa đọc được ARB của máy (cần Root) để so sánh."
                            } else {
                                "Package ARB: ${packageArb.arbIndex}. Device ARB unread (root required)."
                            }
                        }
                        packageArb.arbIndex < deviceArb -> {
                            arbIsWarning = true
                            arbSummary = if (isVi) {
                                "⚠ ARB gói OTA (${packageArb.arbIndex}) THẤP HƠN ARB máy ($deviceArb): " +
                                    "gói này là bản hạ cấp, flash abl/xbl sẽ bị chặn để tránh hard-brick."
                            } else {
                                "Package ARB (${packageArb.arbIndex}) is lower than device ARB ($deviceArb): downgrade, abl/xbl flash will be blocked."
                            }
                        }
                        packageArb.arbIndex > deviceArb -> {
                            arbIsWarning = true
                            arbSummary = if (isVi) {
                                "ARB gói OTA (${packageArb.arbIndex}) cao hơn ARB máy ($deviceArb): " +
                                    "cập nhật + boot sẽ nâng fuse ARB, không hạ cấp lại được."
                            } else {
                                "Package ARB (${packageArb.arbIndex}) is higher than device ARB ($deviceArb)."
                            }
                        }
                        else -> arbSummary = if (isVi) {
                            "ARB gói OTA (${packageArb.arbIndex}) khớp ARB máy ($deviceArb)."
                        } else {
                            "Package ARB (${packageArb.arbIndex}) matches device ARB ($deviceArb)."
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        isScanningPayload = false,
                        extractionPicker = ExtractionPickerState(
                            source = source,
                            versionLabel = resolvedLabel,
                            partitions = partitions,
                            arbSummary = arbSummary,
                            arbIsWarning = arbIsWarning
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningPayload = false,
                        snackbarMessage = e.message ?: "Không thể đọc bảng phân vùng payload.bin"
                    )
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    fun dismissExtractionPicker() {
        _uiState.update { it.copy(extractionPicker = null) }
    }

    fun extractSelectedPartitions(partitionNames: List<String>) {
        val picker = _uiState.value.extractionPicker ?: return
        if (partitionNames.isEmpty()) return

        // Tên phân vùng từ manifest phải hợp lệ và nằm trong danh sách đã quét.
        val pickerByName = picker.partitions.associateBy { it.name }
        val invalid = partitionNames.filter {
            !RootUtils.isValidPartitionName(it) || it !in pickerByName
        }
        if (invalid.isNotEmpty()) {
            showSnackbar("Tên phân vùng không hợp lệ trong gói OTA: ${invalid.joinToString(", ")}")
            return
        }
        if (!_uiState.value.deviceInfo.isRooted) {
            showSnackbar(
                if (_uiState.value.language == AppLanguage.VI) {
                    "Cần quyền Root để lưu file trích xuất ra /sdcard/OnePlus Guard. Chưa trích xuất để tránh mất file."
                } else {
                    "Root is required to save extracted images to /sdcard/OnePlus Guard."
                }
            )
            return
        }
        if (!tryAcquireGuardOp()) return

        _uiState.update {
            it.copy(
                extractionPicker = null,
                flashLogState = FlashLogState(
                    isVisible = true,
                    isRunning = true,
                    isSuccess = false,
                    title = "Đang trích xuất ${partitionNames.size} phân vùng",
                    stepLabel = "Đang mở phiên payload.bin...",
                    progress = 0.03f,
                    logs = emptyList(),
                    showRebootButton = false
                )
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
                val safeLabel = RootUtils.sanitizeFolderComponent(picker.versionLabel)
                val sdcardOutDir = "/sdcard/OnePlus Guard/Extracted/$safeLabel - $timestamp"
                val tempDir = File(getApplication<Application>().cacheDir, "extracted_tmp").apply {
                    deleteRecursively()
                    mkdirs()
                }

                appendLog("━━━ Bắt đầu trích xuất (${partitionNames.size} phân vùng) ━━━", LogLevel.INFO)
                appendLog("Nguồn: ${picker.source.take(80)}", LogLevel.INFO)
                appendLog("Thư mục lưu: $sdcardOutDir", LogLevel.INFO)
                picker.arbSummary?.let {
                    appendLog(it, if (picker.arbIsWarning) LogLevel.WARNING else LogLevel.INFO)
                }

                var successCount = 0
                var keepTempDir = false
                val checksums = mutableListOf<Pair<String, String>>()
                val totalNeeded = partitionNames.sumOf { pickerByName[it]?.sizeBytes ?: 0L }

                try {
                    if (GuardSafety.hasFreeSpace(tempDir.absolutePath, totalNeeded) == false ||
                        GuardSafety.hasFreeSpace("/sdcard", totalNeeded) == false
                    ) {
                        error(
                            "Không đủ dung lượng trống để trích xuất (${RootUtils.formatBytes(totalNeeded)}). " +
                                "Hãy giải phóng bộ nhớ rồi thử lại."
                        )
                    }
                    val session = otaExtractor.open(picker.source)
                    for ((idx, partName) in partitionNames.withIndex()) {
                        val base = idx.toFloat() / partitionNames.size.toFloat()
                        val weight = 1f / partitionNames.size.toFloat()
                        updateLogProgress(base + 0.05f * weight, "Đang trích xuất $partName.img...")
                        appendLog("Đang giải nén $partName.img...", LogLevel.INFO)

                        val tmpOut = GuardSafety.safeChildFile(tempDir, "$partName.img")
                            ?: error("Tên phân vùng không an toàn: '$partName'")
                        otaExtractor.clearExtractionState(partName)
                        try {
                            otaExtractor.extractToFile(session, partName, tmpOut) { progressState ->
                                val frac = if (progressState.totalBytes > 0L) {
                                    (progressState.bytesWritten.toFloat() / progressState.totalBytes.toFloat())
                                        .coerceIn(0f, 1f)
                                } else 0.5f
                                updateLogProgress(
                                    base + frac * weight,
                                    "Đang trích $partName.img (${(frac * 100).toInt()}%)"
                                )
                            }
                        } catch (e: Exception) {
                            // Giữ file dở để chẩn đoán, đổi tên .partial để không
                            // ai dùng nhầm để flash.
                            keepTempDir = true
                            val partial = GuardSafety.safeChildFile(tempDir, "$partName.img.partial")
                            if (partial != null && tmpOut.exists()) {
                                tmpOut.renameTo(partial)
                                appendLog(
                                    "Đã giữ file dở tại ${partial.absolutePath} (không dùng để flash).",
                                    LogLevel.WARNING
                                )
                            }
                            throw e
                        }

                        val expectedSize = pickerByName[partName]?.sizeBytes ?: 0L
                        check(tmpOut.length() == expectedSize) {
                            "File $partName.img sai kích thước: ${tmpOut.length()}/$expectedSize bytes."
                        }
                        val sha = RootUtils.computeFileSha256(tmpOut)
                        appendLog("✓ $partName.img (${RootUtils.formatBytes(tmpOut.length())}) — đã khớp hash manifest", LogLevel.SUCCESS)
                        appendLog("  SHA-256: $sha", LogLevel.INFO)

                        val exported = RootUtils.exportBackupFileToSdcard(
                            srcFile = tmpOut,
                            sdcardDir = sdcardOutDir,
                            fileName = "$partName.img",
                            onLog = { msg, level -> appendLog(msg, level) }
                        )
                        if (exported) {
                            checksums.add("$partName.img" to sha)
                            successCount++
                        } else {
                            keepTempDir = true
                            appendLog(
                                "⚠ $partName.img chưa lưu được ra /sdcard — đã giữ file tạm tại ${tmpOut.absolutePath}.",
                                LogLevel.WARNING
                            )
                        }
                    }

                    if (checksums.isNotEmpty()) {
                        val sumsWritten = RootUtils.writeBackupChecksumsToSdcard(sdcardOutDir, checksums)
                        if (sumsWritten) {
                            appendLog("✓ Đã tạo file xác thực: $sdcardOutDir/sha256sums.txt", LogLevel.INFO)
                        } else {
                            appendLog("⚠ Không ghi được sha256sums.txt trong thư mục trích xuất.", LogLevel.WARNING)
                        }
                        if (successCount == partitionNames.size && sumsWritten) {
                            appendLog("✓ Trích xuất thành công tại:\n$sdcardOutDir", LogLevel.SUCCESS)
                        }
                    }
                } catch (e: Exception) {
                    keepTempDir = true
                    appendLog("LỖI trích xuất: ${e.message}", LogLevel.ERROR)
                } finally {
                    if (!keepTempDir) {
                        tempDir.deleteRecursively()
                    } else {
                        appendLog("Đã giữ thư mục tạm ${tempDir.absolutePath} để kiểm tra/khôi phục.", LogLevel.WARNING)
                    }
                }

                val allOk = successCount == partitionNames.size && successCount > 0 && !keepTempDir
                ActivityLog.record(
                    getApplication<Application>(), ActivityLog.SRC_APP,
                    "Guard: trích xuất phân vùng " + if (allOk) "xong ($successCount/${partitionNames.size})"
                    else "chưa hoàn tất ($successCount/${partitionNames.size})",
                    !allOk
                )
                _uiState.update { state ->
                    state.copy(
                        flashLogState = state.flashLogState.copy(
                            isRunning = false,
                            isSuccess = allOk,
                            progress = 1f,
                            title = if (allOk) {
                                "Đã trích xuất xong $successCount phân vùng"
                            } else {
                                "Trích xuất chưa hoàn tất ($successCount/${partitionNames.size})"
                            },
                            stepLabel = when {
                                allOk -> "Đã lưu tại: $sdcardOutDir"
                                successCount > 0 ->
                                    "Đã lưu $successCount/${partitionNames.size} tại: $sdcardOutDir — phần lỗi giữ ở thư mục tạm, xem log."
                                else -> "Trích xuất thất bại — xem log bên dưới."
                            },
                            showRebootButton = false
                        )
                    )
                }
            } finally {
                guardOpMutex.unlock()
            }
        }
    }

    private fun appendLog(message: String, level: LogLevel) {
        val line = LogLine(
            timestamp = timeFormat.format(Date()),
            message = message,
            level = level
        )
        _uiState.update { state ->
            state.copy(
                flashLogState = state.flashLogState.copy(
                    logs = (state.flashLogState.logs + line).takeLast(400)
                )
            )
        }
    }

    private fun updateLogProgress(progress: Float, label: String) {
        _uiState.update { state ->
            state.copy(
                flashLogState = state.flashLogState.copy(
                    progress = progress.coerceIn(0f, 1f),
                    stepLabel = label
                )
            )
        }
    }
}
