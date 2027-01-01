package com.quicktoolbox.kt.guard.data

enum class MainTab {
    UPDATES,
    POST_OTA,
    BACKUP,
    MANUAL
}

data class ExtractablePartition(
    val name: String,
    val sizeBytes: Long
)

data class ExtractionPickerState(
    val source: String,
    val versionLabel: String,
    val partitions: List<ExtractablePartition>,
    /** Kết quả kiểm tra ARB của gói OTA so với máy (null nếu tắt kiểm tra). */
    val arbSummary: String? = null,
    val arbIsWarning: Boolean = false
)

enum class GuardPartition(
    val partitionName: String,
    val defaultFileName: String,
    val descriptionVi: String,
    val descriptionEn: String,
    val isDangerous: Boolean = false
) {
    INIT_BOOT(
        "init_boot",
        "init_boot.img",
        "Chứa nhân khởi tạo hệ thống và quyền Root (Magisk / KernelSU / APatch)",
        "System init ramdisk & Root patch (Magisk / KernelSU / APatch)"
    ),
    RECOVERY(
        "recovery",
        "recovery.img",
        "Môi trường khôi phục hệ thống gốc hoặc TWRP Custom Recovery",
        "Stock recovery or TWRP Custom Recovery"
    ),
    ABL(
        "abl",
        "abl.img",
        "Trình nạp khởi động Android Bootloader — giúp giữ nguyên chế độ Fastboot",
        "Android Bootloader — preserves Fastboot access across OTAs",
        isDangerous = true
    )
}

data class PartitionDefinition(
    val baseName: String,
    val descriptionVi: String,
    val descriptionEn: String,
    val isDangerous: Boolean = false
)

object CorePartitionCatalog {
    val corePartitions = listOf(
        PartitionDefinition(
            "init_boot",
            "Chứa nhân khởi tạo hệ thống và quyền Root (Magisk / KernelSU / APatch)",
            "System init ramdisk & Root patch (Magisk / KernelSU / APatch)"
        ),
        PartitionDefinition(
            "recovery",
            "Môi trường khôi phục hệ thống gốc hoặc TWRP Custom Recovery",
            "Stock recovery or TWRP Custom Recovery"
        ),
        PartitionDefinition(
            "abl",
            "Trình nạp khởi động Android Bootloader (giữ chế độ Fastboot)",
            "Android Bootloader (preserves Fastboot mode)",
            isDangerous = true
        ),
        PartitionDefinition(
            "boot",
            "Chứa nhân Linux (Kernel) chính để khởi động hệ điều hành",
            "Main Linux kernel image required to boot Android"
        ),
        PartitionDefinition(
            "vendor_boot",
            "Chứa ramdisk phần cứng và các driver/module của nhà sản xuất",
            "Vendor ramdisk and hardware kernel modules"
        ),
        PartitionDefinition(
            "dtbo",
            "Bảng cấu hình phần cứng thiết bị (Device Tree Blob Overlay)",
            "Device Tree Blob Overlay hardware configuration"
        ),
        PartitionDefinition(
            "vbmeta",
            "Chữ ký xác thực khởi động an toàn Android Verified Boot (AVB)",
            "Android Verified Boot (AVB) root verification metadata"
        ),
        PartitionDefinition(
            "vbmeta_system",
            "Chữ ký xác thực toàn vẹn cho phân vùng Hệ thống (System)",
            "AVB integrity metadata for the System partition"
        ),
        PartitionDefinition(
            "vbmeta_vendor",
            "Chữ ký xác thực toàn vẹn cho phân vùng Nhà sản xuất (Vendor)",
            "AVB integrity metadata for the Vendor partition"
        ),
        PartitionDefinition(
            "xbl",
            "Trình nạp khởi động cấp thấp Qualcomm Primary Bootloader (XBL)",
            "Qualcomm Primary Bootloader (low-level XBL)",
            isDangerous = true
        )
    )

    val excludedOversized = setOf("super", "userdata", "metadata", "cache", "sda", "sdb", "sdc", "sdd", "sde", "sdf")

    private val byName = corePartitions.associateBy { it.baseName }

    fun describe(baseName: String, language: AppLanguage): String {
        val def = byName[baseName]
        return if (def != null) {
            if (language == AppLanguage.VI) def.descriptionVi else def.descriptionEn
        } else {
            if (language == AppLanguage.VI) "Phân vùng hệ thống ($baseName)" else "System partition ($baseName)"
        }
    }

    fun isDangerous(baseName: String): Boolean =
        byName[baseName]?.isDangerous == true ||
            baseName.equals("abl", ignoreCase = true) ||
            baseName.equals("xbl", ignoreCase = true) ||
            baseName.equals("xbl_config", ignoreCase = true)
}

data class BackupPartitionItem(
    val baseName: String,
    val blockName: String,
    val blockPath: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val isSelected: Boolean = false,
    val isDangerous: Boolean = false
)

enum class SlotTarget {
    INACTIVE,
    ACTIVE,
    NO_SUFFIX
}

enum class VabState {
    IDLE,
    OTA_PENDING_REBOOT,
    MERGING,
    UNKNOWN
}

data class VabStatus(
    val state: VabState,
    val label: String,
    val detail: String
)

data class DeviceInfo(
    val isRooted: Boolean = false,
    val marketName: String = "",
    val model: String = "",
    val device: String = "",
    val androidVersion: String = "",
    val osDisplayId: String = "",
    val chipset: String = "",
    val ramStorage: String = "",
    val activeSlot: String = "",
    val inactiveSlot: String = "",
    val rootMethod: String = "Chưa có Root",
    val rootVersion: String = "",
    val vabStatus: VabStatus = VabStatus(
        state = VabState.UNKNOWN,
        label = "Chưa xác định",
        detail = "Cần quyền Root để kiểm tra trạng thái Virtual A/B"
    )
) {
    val displayPrimaryName: String
        get() = marketName.ifBlank { model.ifBlank { "Unknown Device" } }

    val displayModelCode: String
        get() = when {
            marketName.isNotBlank() && !marketName.equals(model, ignoreCase = true) -> model
            device.isNotBlank() && !device.equals(model, ignoreCase = true) -> device
            else -> ""
        }

    fun formatSlotName(suffix: String, language: AppLanguage): String {
        val letter = suffix.trim().removePrefix("_").uppercase()
        if (letter.isBlank()) return "—"
        return if (language == AppLanguage.VI) "Khe $letter" else "Slot $letter"
    }
}

data class PartitionFileMeta(
    val partitionName: String,
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val source: String,
    val device: String,
    val timestampMillis: Long
)

data class StagedManualFile(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String
)

data class FlashJobItem(
    val partition: String,
    val slotSuffix: String,
    val sourceFilePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String?,
    val isDangerous: Boolean = false,
    val isTemporaryFile: Boolean = false,
    /** Cảnh báo cứng hiện ở sheet xác nhận (ARB, tên file lệch ô, firmware chain...). */
    val warnings: List<String> = emptyList(),
    /** Dòng tóm tắt ARB file ↔ máy cho phân vùng abl/xbl/xbl_config. */
    val arbSummary: String? = null,
    /**
     * true khi không đọc được ARB của file hoặc của máy: sheet xác nhận
     * bắt tick xác nhận cứng riêng, và RootUtils.flashPartition
     * fail-closed nếu chưa có xác nhận đó (không khoá hẳn: file/máy
     * không parse được OEM metadata vẫn flash được sau xác nhận riêng).
     */
    val arbUnknown: Boolean = false,
    /** True khi đích flash là khe đang chạy; bắt buộc xác nhận riêng ở sheet. */
    val isActiveSlotTarget: Boolean = false
)

enum class LogLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

data class LogLine(
    val timestamp: String,
    val message: String,
    val level: LogLevel = LogLevel.INFO
)

enum class PowerAction(
    val command: String,
    val isDangerous: Boolean = false
) {
    REBOOT("reboot"),
    FASTBOOTD("reboot fastboot"),
    BOOTLOADER("reboot bootloader"),
    EDL("reboot edl", isDangerous = true)
}

object CommonPartitions {
    val presets = listOf(
        "init_boot",
        "boot",
        "recovery",
        "dtbo",
        "vbmeta",
        "abl",
        "vendor_boot"
    )
}
