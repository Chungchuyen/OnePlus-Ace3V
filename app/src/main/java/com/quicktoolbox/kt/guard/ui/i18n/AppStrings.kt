package com.quicktoolbox.kt.guard.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.quicktoolbox.kt.guard.data.AppLanguage

@Immutable
data class AppStrings(
    val appTitle: String,
    val rooted: String,
    val noRoot: String,
    val refresh: String,
    val settings: String,
    val powerOptions: String,

    // Tabs
    val tabDevice: String,
    val tabUpdates: String,
    val tabPostOta: String,
    val tabBackup: String,
    val tabManual: String,

    // Tab 1: Device Info
    val readingDeviceInfo: String,
    val chipsetLabel: String,
    val ramStorageLabel: String,
    val rootProviderLabel: String,
    val otaMechanismLabel: String,
    val activeSlotLabel: String,
    val targetInactiveSlotLabel: String,
    val slotStatusHeader: String,
    val vabOtaPrefix: String,

    // Tab 2: Post-OTA 3-Partition Flash
    val postOtaTitle: (String) -> String,
    val postOtaSubtitle: String,
    val loadLatestBackup: String,
    val bootloaderTag: String,
    val noFileSelected: String,
    val pick: String,
    val change: String,
    val clearFile: String,
    val flashSelectedCount: (Int, String) -> String,
    val pickOrLoadToFlash: String,

    // Tab 3: Backup
    val backupSectionTitle: String,
    val backupDetectedCount: (Int) -> String,
    val rescan: String,
    val scanSha: String,
    val scanningSha: String,
    val selectAll: String,
    val deselectAll: String,
    val sizePrefix: String,
    val shaNotScanned: String,
    val backupSingle: String,
    val backupSelectedCount: (Int) -> String,
    val selectPartitionsToBackup: String,
    val scanMorePartitions: String,
    val noPartitionsFound: String,
    val scanningPartitions: String,
    val extraPartitionsTitle: String,
    val extraPartitionsSubtitle: String,
    val addPartition: String,

    // Tab 4: Manual Flash
    val manualFlashTitle: String,
    val manualTargetPrefix: String,
    val partitionLabel: String,
    val slotInactive: String,
    val slotActive: String,
    val slotNoSuffix: String,
    val noImgSelected: String,
    val pickImgFile: String,
    val flashSelectedPartition: String,

    // Settings Sheet
    val settingsTitle: String,
    val appearanceLabel: String,
    val themeAuto: String,
    val themeLight: String,
    val themeDark: String,
    val languageLabel: String,
    val langVietnamese: String,
    val langEnglish: String,
    val appVersionLabel: String,
    val backupFolderLabel: String,

    // Power Menu
    val powerMenuTitle: String,
    val rebootTitle: String,
    val rebootSubtitle: String,
    val fastbootdTitle: String,
    val fastbootdSubtitle: String,
    val bootloaderTitle: String,
    val bootloaderSubtitle: String,
    val edlTitle: String,
    val edlSubtitle: String,
    val confirmEdlTitle: String,
    val confirmEdlBody: String,
    val back: String,
    val enterEdlNow: String,

    // Partition Picker
    val pickTargetPartitionTitle: String,
    val bootloaderCaution: String,
    val customPartitionHint: String,
    val customPartitionPlaceholder: String,

    // Confirm Flash
    val confirmFlashTitle: (Int) -> String,
    val ablWarningBody: String,
    val fileLabel: String,
    val cancel: String,
    val confirmAndFlash: String,

    // Flash Log Sheet
    val copyLog: String,
    val copiedLogToast: String,
    val copiedShaToast: (String) -> String,
    val copiedBuildToast: (String) -> String,
    val close: String,
    val reboot: String,
    val confirmReboot: String,
    val doNotTurnOffScreen: String,

    // Footer
    val footerText: String
)

val ViStrings = AppStrings(
    appTitle = "OnePlus Guard",
    rooted = "Đã Root",
    noRoot = "Chưa Root",
    refresh = "Làm mới",
    settings = "Cài đặt",
    powerOptions = "Tùy chọn nguồn",

    tabDevice = "Thiết bị",
    tabUpdates = "Trích xuất",
    tabPostOta = "Sau OTA",
    tabBackup = "Sao lưu",
    tabManual = "Thủ công",

    readingDeviceInfo = "Đang đọc thông tin thiết bị...",
    chipsetLabel = "Vi xử lý",
    ramStorageLabel = "RAM / Bộ nhớ",
    rootProviderLabel = "Trình quản lý Root",
    otaMechanismLabel = "Cơ chế OTA",
    activeSlotLabel = "Khe đang chạy",
    targetInactiveSlotLabel = "Khe chờ (Đích)",
    slotStatusHeader = "TRẠNG THÁI KHE (SLOT)",
    vabOtaPrefix = "Cơ chế VAB / OTA",

    postOtaTitle = { slot -> "Flash sau OTA ($slot)" },
    postOtaSubtitle = "Fix lỗi mất Fastboot trên ColorOS 17,\nkhông mất Root và TWRP.",
    loadLatestBackup = "Nạp từ bản sao lưu gần nhất",
    bootloaderTag = "Bootloader",
    noFileSelected = "Chưa chọn tệp",
    pick = "Chọn",
    change = "Đổi",
    clearFile = "Xóa tệp",
    flashSelectedCount = { count, slot -> "Flash $count phân vùng vào $slot" },
    pickOrLoadToFlash = "Chọn hoặc nạp tệp để Flash",

    backupSectionTitle = "SAO LƯU PHÂN VÙNG",
    backupDetectedCount = { count -> "Đã phát hiện $count phân vùng trên thiết bị" },
    rescan = "Quét lại",
    scanSha = "Tính mã SHA",
    scanningSha = "Đang tính SHA...",
    selectAll = "Chọn tất cả",
    deselectAll = "Bỏ chọn",
    sizePrefix = "Dung lượng:",
    shaNotScanned = "Chưa tính mã SHA-256",
    backupSingle = "Sao lưu",
    backupSelectedCount = { count -> "Sao lưu $count phân vùng đã chọn" },
    selectPartitionsToBackup = "Chọn phân vùng để sao lưu",
    scanMorePartitions = "Quét thêm phân vùng khác",
    noPartitionsFound = "Chưa có phân vùng nào (cần quyền Root để quét).",
    scanningPartitions = "Đang quét danh sách phân vùng trên khe đang chạy...",
    extraPartitionsTitle = "Thêm phân vùng từ thiết bị",
    extraPartitionsSubtitle = "Đã lọc bỏ các phân vùng hệ thống quá lớn (super, userdata).",
    addPartition = "Thêm",

    manualFlashTitle = "Flash thủ công",
    manualTargetPrefix = "Đích:",
    partitionLabel = "Phân vùng",
    slotInactive = "Khe chờ",
    slotActive = "Khe chạy",
    slotNoSuffix = "Không hậu tố",
    noImgSelected = "Chưa chọn tệp .img",
    pickImgFile = "Chọn tệp .img",
    flashSelectedPartition = "Flash phân vùng đã chọn",

    settingsTitle = "Cài đặt",
    appearanceLabel = "Giao diện",
    themeAuto = "Tự động",
    themeLight = "Sáng",
    themeDark = "Tối",
    languageLabel = "Ngôn ngữ",
    langVietnamese = "Tiếng Việt",
    langEnglish = "English",
    appVersionLabel = "Phiên bản",
    backupFolderLabel = "Thư mục sao lưu",

    powerMenuTitle = "Tùy chọn nguồn (Root)",
    rebootTitle = "Khởi động lại",
    rebootSubtitle = "Khởi động lại hệ thống bình thường",
    fastbootdTitle = "Fastbootd (Userspace)",
    fastbootdSubtitle = "Khởi động vào chế độ Fastbootd",
    bootloaderTitle = "Bootloader (Fastboot)",
    bootloaderSubtitle = "Khởi động vào chế độ Fastboot gốc",
    edlTitle = "EDL (9008)",
    edlSubtitle = "Chế độ khẩn cấp Qualcomm 9008",
    confirmEdlTitle = "Xác nhận vào EDL (9008)?",
    confirmEdlBody = "Chế độ EDL (9008) sẽ tắt màn hình đen hoàn toàn để kết nối cứu máy qua PC. " +
        "Để thoát khỏi EDL nếu không nạp firmware, bạn cần giữ cứng phím Nguồn + Tăng/Giảm âm lượng khoảng 10–15 giây.",
    back = "Quay lại",
    enterEdlNow = "Vào EDL ngay",

    pickTargetPartitionTitle = "Chọn phân vùng đích",
    bootloaderCaution = "Bootloader (Cẩn trọng)",
    customPartitionHint = "Hoặc nhập tên phân vùng tùy chỉnh",
    customPartitionPlaceholder = "vd: vbmeta_system",

    confirmFlashTitle = { count -> "Xác nhận Flash ($count phân vùng)" },
    ablWarningBody = "CẢNH BÁO BOOTLOADER (abl): Flash sai phiên bản, sai model hoặc dính Anti-Rollback (ARB) có thể gây Hard-Brick (9008). " +
        "Hãy chắc chắn tệp abl.img tương thích với bản ColorOS đang cập nhật!",
    fileLabel = "Tệp:",
    cancel = "Hủy",
    confirmAndFlash = "Xác nhận & Flash",

    copyLog = "Sao chép Log",
    copiedLogToast = "Đã sao chép nhật ký thực thi",
    copiedShaToast = { name -> "Đã sao chép SHA-256 của $name" },
    copiedBuildToast = { build -> "Đã sao chép mã Build: $build" },
    close = "Đóng",
    reboot = "Khởi động lại",
    confirmReboot = "Xác nhận khởi động lại",
    doNotTurnOffScreen = "Đang xử lý phân vùng — vui lòng KHÔNG tắt màn hình hoặc thoát ứng dụng...",

    footerText = "OnePlus Guard • Bảo vệ Fastboot, Root & TWRP cho ColorOS / OxygenOS"
)

val EnStrings = AppStrings(
    appTitle = "OnePlus Guard",
    rooted = "Rooted",
    noRoot = "No Root",
    refresh = "Refresh",
    settings = "Settings",
    powerOptions = "Power Menu",

    tabDevice = "Device",
    tabUpdates = "Extract",
    tabPostOta = "Post-OTA",
    tabBackup = "Backup",
    tabManual = "Manual",

    readingDeviceInfo = "Reading device information...",
    chipsetLabel = "Chipset",
    ramStorageLabel = "RAM / Storage",
    rootProviderLabel = "Root Manager",
    otaMechanismLabel = "OTA Engine",
    activeSlotLabel = "Active Slot",
    targetInactiveSlotLabel = "Target (Inactive)",
    slotStatusHeader = "SLOT STATUS",
    vabOtaPrefix = "VAB / OTA Status",

    postOtaTitle = { slot -> "Post-OTA Flash ($slot)" },
    postOtaSubtitle = "Fix Fastboot loss on ColorOS 17,\npreserve Root and TWRP.",
    loadLatestBackup = "Load from Latest Backup",
    bootloaderTag = "Bootloader",
    noFileSelected = "No file selected",
    pick = "Pick",
    change = "Change",
    clearFile = "Remove file",
    flashSelectedCount = { count, slot -> "Flash $count partition(s) to $slot" },
    pickOrLoadToFlash = "Pick or load images to Flash",

    backupSectionTitle = "PARTITION BACKUP",
    backupDetectedCount = { count -> "Detected $count partitions on this device" },
    rescan = "Rescan",
    scanSha = "Compute SHA",
    scanningSha = "Computing SHA...",
    selectAll = "Select All",
    deselectAll = "Deselect",
    sizePrefix = "Size:",
    shaNotScanned = "SHA-256 not computed",
    backupSingle = "Backup",
    backupSelectedCount = { count -> "Backup $count selected partition(s)" },
    selectPartitionsToBackup = "Select partitions to Backup",
    scanMorePartitions = "Scan more partitions",
    noPartitionsFound = "No partitions found (Root access required).",
    scanningPartitions = "Scanning Active Slot partitions...",
    extraPartitionsTitle = "Add Partition from Device",
    extraPartitionsSubtitle = "Oversized system partitions (super, userdata) are excluded.",
    addPartition = "Add",

    manualFlashTitle = "Manual Flash",
    manualTargetPrefix = "Target:",
    partitionLabel = "Partition",
    slotInactive = "Inactive",
    slotActive = "Active",
    slotNoSuffix = "No Suffix",
    noImgSelected = "No .img file selected",
    pickImgFile = "Pick .img file",
    flashSelectedPartition = "Flash selected partition",

    settingsTitle = "Settings",
    appearanceLabel = "Appearance",
    themeAuto = "Auto",
    themeLight = "Light",
    themeDark = "Dark",
    languageLabel = "Language",
    langVietnamese = "Tiếng Việt",
    langEnglish = "English",
    appVersionLabel = "Version",
    backupFolderLabel = "Backup Folder",

    powerMenuTitle = "Power Menu (Root)",
    rebootTitle = "Reboot",
    rebootSubtitle = "Standard system reboot",
    fastbootdTitle = "Fastbootd (Userspace)",
    fastbootdSubtitle = "Reboot into userspace Fastbootd",
    bootloaderTitle = "Bootloader (Fastboot)",
    bootloaderSubtitle = "Reboot into hardware Bootloader",
    edlTitle = "EDL (9008)",
    edlSubtitle = "Qualcomm Emergency Download 9008",
    confirmEdlTitle = "Enter EDL (9008) Mode?",
    confirmEdlBody = "EDL (9008) turns off the display completely for PC emergency recovery. " +
        "To exit EDL without flashing, hold Power + Volume Up/Down for 10–15 seconds.",
    back = "Back",
    enterEdlNow = "Enter EDL Now",

    pickTargetPartitionTitle = "Select Target Partition",
    bootloaderCaution = "Bootloader (Caution)",
    customPartitionHint = "Or enter a custom partition name",
    customPartitionPlaceholder = "e.g. vbmeta_system",

    confirmFlashTitle = { count -> "Confirm Flash ($count partition(s))" },
    ablWarningBody = "BOOTLOADER WARNING (abl): Flashing a mismatched, corrupted, or Anti-Rollback (ARB) abl.img can hard-brick your device into EDL 9008. " +
        "Make sure the image matches your device and ColorOS version!",
    fileLabel = "File:",
    cancel = "Cancel",
    confirmAndFlash = "Confirm & Flash",

    copyLog = "Copy Log",
    copiedLogToast = "Copied Terminal Log",
    copiedShaToast = { name -> "Copied SHA-256 of $name" },
    copiedBuildToast = { build -> "Copied Build ID: $build" },
    close = "Close",
    reboot = "Reboot",
    confirmReboot = "Confirm Reboot",
    doNotTurnOffScreen = "Operation in progress — do NOT turn off screen or exit app...",

    footerText = "OnePlus Guard • Universal ColorOS / OxygenOS Post-OTA Slot Flasher"
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.VI -> ViStrings
    AppLanguage.EN -> EnStrings
}

val LocalAppStrings = staticCompositionLocalOf { ViStrings }

object AppI18n {
    val strings: AppStrings
        @Composable get() = LocalAppStrings.current
}
