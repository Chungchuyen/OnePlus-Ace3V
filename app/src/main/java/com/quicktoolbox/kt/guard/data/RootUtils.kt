package com.quicktoolbox.kt.guard.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.topjohnwu.superuser.Shell
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.math.ceil

object RootUtils {

    private val PARTITION_REGEX = Regex("^[a-zA-Z0-9_]+$")
    private val VALID_SUFFIXES = setOf("_a", "_b", "")
    private val SPARSE_MAGIC = byteArrayOf(0x3A, 0xFF.toByte(), 0x26, 0xED.toByte())

    private val FATAL_SHELL_ERRORS = listOf(
        "Permission denied",
        "Operation not permitted",
        "No space left on device",
        "I/O error",
        "Read-only file system"
    )

    fun isValidPartitionName(name: String): Boolean =
        name.isNotBlank() && PARTITION_REGEX.matches(name)

    fun isValidSlotSuffix(suffix: String): Boolean = suffix in VALID_SUFFIXES

    fun computeInactiveSlot(activeSlot: String): String = when (activeSlot.trim()) {
        "_a" -> "_b"
        "_b" -> "_a"
        else -> ""
    }

    fun isAndroidSparseImage(firstFourBytes: ByteArray): Boolean {
        if (firstFourBytes.size < 4) return false
        return firstFourBytes[0] == SPARSE_MAGIC[0] &&
            firstFourBytes[1] == SPARSE_MAGIC[1] &&
            firstFourBytes[2] == SPARSE_MAGIC[2] &&
            firstFourBytes[3] == SPARSE_MAGIC[3]
    }

    fun isAndroidSparseImage(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        val header = ByteArray(4)
        FileInputStream(file).use { input ->
            val read = input.read(header)
            if (read < 4) return false
        }
        return isAndroidSparseImage(header)
    }

    fun hasFatalShellError(output: String): Boolean =
        FATAL_SHELL_ERRORS.any { output.contains(it, ignoreCase = true) }

    fun parseRootMethodParts(suVersionOutput: String): Pair<String, String> {
        val raw = suVersionOutput.trim()
        if (raw.isEmpty()) return "Root (su)" to ""
        val verToken = raw.substringBefore(':').trim()
        val versionFormatted = if (verToken.isNotBlank() && verToken != raw) {
            if (verToken.startsWith("v", ignoreCase = true)) verToken else "v$verToken"
        } else {
            ""
        }
        return when {
            raw.contains("MAGISK", ignoreCase = true) -> "Magisk" to versionFormatted
            raw.contains("KernelSU", ignoreCase = true) -> "KernelSU" to versionFormatted
            raw.contains("APatch", ignoreCase = true) -> "APatch" to versionFormatted
            else -> raw to ""
        }
    }

    fun parseRootMethod(suVersionOutput: String): String {
        val (name, ver) = parseRootMethodParts(suVersionOutput)
        return if (ver.isNotBlank()) "$name ($ver)" else name
    }

    fun parseVabStatus(
        snapshotDump: String,
        virtualAbEnabled: String,
        sysUpdateState: String
    ): VabStatus {
        val dump = snapshotDump.lowercase()
        val updateState = sysUpdateState.trim().lowercase()

        if (dump.contains("update state: merging") || dump.contains("state: merging")) {
            return VabStatus(
                state = VabState.MERGING,
                label = "Đang hợp nhất Virtual A/B",
                detail = "Hệ thống đang hợp nhất phân vùng sau OTA, hãy chờ hoàn tất"
            )
        }
        if (dump.contains("update state: unverified") ||
            dump.contains("update state: initiated") ||
            dump.contains("state: unverified") ||
            dump.contains("state: initiated")
        ) {
            return VabStatus(
                state = VabState.OTA_PENDING_REBOOT,
                label = "OTA chờ khởi động lại",
                detail = "Sẵn sàng nạp phân vùng bảo vệ sang khe chờ trước khi khởi động lại"
            )
        }
        if (dump.contains("update state: none") ||
            dump.contains("state: none") ||
            dump.contains("update state: merged") ||
            dump.contains("state: merged")
        ) {
            return VabStatus(
                state = VabState.IDLE,
                label = "Thiết bị hỗ trợ Virtual A/B",
                detail = "Không phát hiện tiến trình merge"
            )
        }
        if (updateState.isNotEmpty() && updateState != "0" && updateState != "idle") {
            return VabStatus(
                state = VabState.OTA_PENDING_REBOOT,
                label = "Trạng thái OTA: $sysUpdateState",
                detail = "Phát hiện cờ cập nhật hệ thống"
            )
        }
        if (virtualAbEnabled.trim().equals("true", ignoreCase = true)) {
            return VabStatus(
                state = VabState.IDLE,
                label = "Thiết bị hỗ trợ Virtual A/B",
                detail = "Không phát hiện tiến trình merge"
            )
        }
        return VabStatus(
            state = VabState.UNKNOWN,
            label = "Không rõ cơ chế OTA",
            detail = "Không đọc được trạng thái snapshotctl trên ROM hiện tại"
        )
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun formatShaMiddleEllipsis(hash: String): String {
        val clean = hash.trim()
        return if (clean.length > 20) "${clean.take(8)}...${clean.takeLast(8)}" else clean
    }

    fun resolveChipsetName(socModel: String, boardPlatform: String): String {
        val code = socModel.trim().uppercase()
        val platform = boardPlatform.trim().lowercase()
        return when {
            code.contains("SM8750") || platform == "sun" -> "Snapdragon 8 Elite"
            code.contains("SM8650") || platform == "pineapple" -> "Snapdragon 8 Gen 3"
            code.contains("SM8635") || platform == "cliffs" -> "Snapdragon 8s Gen 3"
            code.contains("SM8550") || platform == "kalama" -> "Snapdragon 8 Gen 2"
            code.contains("SM8475") || platform == "cape" -> "Snapdragon 8+ Gen 1"
            code.contains("SM8450") || platform == "taro" -> "Snapdragon 8 Gen 1"
            code.contains("SM8350") || platform == "lahaina" -> "Snapdragon 888"
            code.contains("SM7675") -> "Snapdragon 7+ Gen 3"
            code.contains("SM7550") -> "Snapdragon 7 Gen 3"
            code.contains("MT6991") -> "Dimensity 9400"
            code.contains("MT6989") -> "Dimensity 9300"
            code.contains("MT6985") -> "Dimensity 9200"
            code.contains("MT6983") -> "Dimensity 9000"
            code.isNotBlank() -> code
            platform.isNotBlank() -> platform.uppercase()
            else -> Build.HARDWARE ?: "Unknown SoC"
        }
    }

    private fun fetchRamAndStorage(context: Context): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = if (memInfo.totalMem > 0L) {
            val rawGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
            val standardTiers = listOf(4, 6, 8, 12, 16, 18, 24, 32)
            standardTiers.firstOrNull { it >= ceil(rawGb).toInt() } ?: ceil(rawGb).toInt()
        } else 0

        val statFs = StatFs(Environment.getDataDirectory().path)
        val rawStorageGb = statFs.totalBytes.toDouble() / (1000.0 * 1000.0 * 1000.0)
        val storageLabel = when {
            rawStorageGb > 600.0 -> "1 TB"
            rawStorageGb > 300.0 -> "512 GB"
            rawStorageGb > 150.0 -> "256 GB"
            rawStorageGb > 70.0 -> "128 GB"
            rawStorageGb > 35.0 -> "64 GB"
            else -> "${ceil(rawStorageGb).toInt()} GB"
        }

        return if (totalRamGb > 0) "$totalRamGb GB / $storageLabel" else storageLabel
    }

    fun fetchDeviceInfo(context: Context): DeviceInfo {
        val model = Build.MODEL ?: "Unknown"
        val device = Build.DEVICE ?: "unknown"
        val androidVer = "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}"
        val socFromBuild = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
        val ramStorage = fetchRamAndStorage(context)

        // Trigger shell creation to accurately evaluate root grant
        val shell = Shell.getShell()
        val isRooted = shell.isRoot

        if (!isRooted) {
            return DeviceInfo(
                isRooted = false,
                marketName = "",
                model = model,
                device = device,
                androidVersion = androidVer,
                osDisplayId = Build.DISPLAY ?: "Unknown",
                chipset = resolveChipsetName(socFromBuild, ""),
                ramStorage = ramStorage,
                activeSlot = "",
                inactiveSlot = "",
                rootMethod = "Chưa có quyền Root",
                vabStatus = VabStatus(
                    state = VabState.UNKNOWN,
                    label = "Chưa có Root",
                    detail = "Cấp quyền Root (Magisk / KernelSU / APatch) để đọc thông tin khe và VAB."
                )
            )
        }

        val marketName = listOf(
            "ro.vendor.oplus.market.name",
            "ro.vendor.oplus.market.enname",
            "ro.oplus.market.name",
            "ro.product.marketname"
        ).firstNotNullOfOrNull { prop ->
            runSingleLine("getprop $prop").takeIf { it.isNotBlank() }
        }.orEmpty()

        val socProp = runSingleLine("getprop ro.soc.model").ifBlank { socFromBuild }
        val boardPlatform = runSingleLine("getprop ro.board.platform")
        val displayId = runSingleLine("getprop ro.build.display.id").ifBlank { Build.DISPLAY ?: "Unknown" }
        val activeSlot = runSingleLine("getprop ro.boot.slot_suffix")
        val inactiveSlot = computeInactiveSlot(activeSlot)
        val suVersion = runSingleLine("su -v")
        val snapshotDump = runMultiLine("snapshotctl dump 2>/dev/null")
        val vabEnabled = runSingleLine("getprop ro.virtual_ab.enabled")
        val sysUpdateState = runSingleLine("getprop sys.update.state")

        val (rootName, rootVer) = parseRootMethodParts(suVersion)
        return DeviceInfo(
            isRooted = true,
            marketName = marketName,
            model = model,
            device = device,
            androidVersion = androidVer,
            osDisplayId = displayId,
            chipset = resolveChipsetName(socProp, boardPlatform),
            ramStorage = ramStorage,
            activeSlot = activeSlot,
            inactiveSlot = inactiveSlot,
            rootMethod = rootName,
            rootVersion = rootVer,
            vabStatus = parseVabStatus(snapshotDump, vabEnabled, sysUpdateState)
        )
    }

    /** Dung lượng trống của volume chứa [path] (null nếu không đọc được). */
    fun availableBytes(path: String): Long? = GuardSafety.availableBytes(path)

    /** Kích thước block device phân vùng (null nếu không có/không đọc được). */
    fun partitionSizeBytes(partition: String, slotSuffix: String): Long? {
        if (!Shell.getShell().isRoot) return null
        if (!isValidPartitionName(partition) || !isValidSlotSuffix(slotSuffix)) return null
        val target = "/dev/block/by-name/$partition$slotSuffix"
        val quoted = shellQuote(target)
        if (!Shell.cmd("[ -b $quoted ] || [ -L $quoted ]").exec().isSuccess) return null
        return runSingleLine("blockdev --getsize64 $quoted").toLongOrNull()?.takeIf { it > 0L }
    }

    /** Máy có phân vùng dạng khe _a/_b cho tên gốc này không. */
    fun hasSlottedVariant(partition: String): Boolean {
        if (!Shell.getShell().isRoot || !isValidPartitionName(partition)) return false
        return listOf("_a", "_b").any { suffix ->
            val quoted = shellQuote("/dev/block/by-name/$partition$suffix")
            Shell.cmd("[ -b $quoted ] || [ -L $quoted ]").exec().isSuccess
        }
    }

    /**
     * ARB hiện tại của máy: đọc xbl_config khe đang chạy (fallback abl) bằng
     * root rồi parse OEM metadata bằng parser gốc. Null nếu không đọc được —
     * cổng flash fail-closed (chặn, trừ khi đã xác nhận cứng riêng).
     */
    fun readCurrentDeviceArb(activeSlotSuffix: String, tempDir: File?): Int? {
        if (!Shell.getShell().isRoot) return null
        if (!isValidSlotSuffix(activeSlotSuffix)) return null
        val dir = tempDir?.takeIf { it.exists() && it.isDirectory } ?: return null
        val candidates = listOf(
            "xbl_config$activeSlotSuffix", "xbl_config",
            "abl$activeSlotSuffix", "abl"
        ).distinct()
        for (name in candidates) {
            if (!isValidPartitionName(name)) continue
            val src = "/dev/block/by-name/$name"
            val quotedSrc = shellQuote(src)
            if (!Shell.cmd("[ -b $quotedSrc ] || [ -L $quotedSrc ]").exec().isSuccess) continue
            val tempFile = File(dir, "guard_arb_probe.img")
            val quotedDst = shellQuote(tempFile.absolutePath)
            // xbl_config/abl nhỏ; đọc tối đa 16 MB đầu là đủ chứa HASH segment.
            val res = Shell.cmd(
                "dd if=$quotedSrc of=$quotedDst bs=4096 count=4096 2>/dev/null && chmod 644 $quotedDst"
            ).exec()
            try {
                if (res.isSuccess && tempFile.exists() && tempFile.length() >= 4096L) {
                    GuardSafety.parseImageArb(tempFile)?.let { return it }
                }
            } finally {
                Shell.cmd("rm -f $quotedDst").exec()
                tempFile.delete()
            }
        }
        return null
    }

    /** Đọc file text nhỏ bằng root (vd sha256sums.txt trong thư mục backup). */
    fun readRootTextFile(path: String, maxBytes: Int = 1024 * 1024): String? {
        if (!Shell.getShell().isRoot) return null
        if (!isSafeSdcardGuardPath(path)) return null
        val quoted = shellQuote(path)
        val res = Shell.cmd("head -c ${maxBytes + 1} $quoted 2>/dev/null").exec()
        if (!res.isSuccess) return null
        val text = res.out.joinToString("\n")
        return if (text.length > maxBytes) null else text
    }

    /**
     * Đường dẫn dưới /sdcard/OnePlus Guard/ và không chứa thành phần ".." —
     * mọi thao tác root cp/ghi ra sdcard của Guard đều phải qua kiểm tra này.
     */
    fun isSafeSdcardGuardPath(path: String): Boolean {
        val normalized = path.trim()
        if (!normalized.startsWith("/sdcard/OnePlus Guard/")) return false
        return normalized.split('/').none { it == ".." || it == "." }
    }

    /**
     * Flash một phân vùng với cổng an toàn đầy đủ (kiểm toán v1.3.3 G-C1/G-C2/G-T2/G-T12):
     * cấm phân vùng nhạy cảm, yêu cầu xác nhận riêng khi ghi khe đang chạy, kiểm magic, tính lại SHA-256
     * trước khi ghi và chặn nếu lệch SHA đã lưu, cổng ARB cho abl/xbl/xbl_config
     * (chặn hạ ARB), zero-fill đuôi phân vùng, verify đọc lại toàn phân vùng,
     * khôi phục trạng thái RO sau khi xong.
     */
    fun flashPartition(
        item: FlashJobItem,
        activeSlotSuffix: String = "",
        // Chỉ true khi người dùng đã tick xác nhận cứng riêng cho ARB
        // chưa đọc được ở sheet xác nhận flash. Mặc định false =
        // fail-closed: ARB không đọc được thì chặn trước khi ghi.
        arbUnknownConfirmed: Boolean = false,
        activeSlotConfirmed: Boolean = false,
        onStepProgress: (Float, String) -> Unit,
        onLog: (String, LogLevel) -> Unit
    ): Boolean {
        val targetLabel = "${item.partition}${item.slotSuffix}"
        onStepProgress(0.05f, "Kiểm tra an toàn: $targetLabel")
        onLog("━━━ Bắt đầu flash: $targetLabel ━━━", LogLevel.INFO)

        if (!Shell.getShell().isRoot) {
            onLog("LỖI: Không có quyền Root!", LogLevel.ERROR)
            return false
        }
        if (!isValidPartitionName(item.partition)) {
            onLog("LỖI: Tên phân vùng không hợp lệ: '${item.partition}'", LogLevel.ERROR)
            return false
        }
        if (!isValidSlotSuffix(item.slotSuffix)) {
            onLog("LỖI: Hậu tố slot không hợp lệ: '${item.slotSuffix}'", LogLevel.ERROR)
            return false
        }
        if (GuardSafety.isDeniedManualPartition(item.partition)) {
            onLog(
                "LỖI AN TOÀN: Phân vùng '${item.partition}' chứa dữ liệu riêng của máy/trạng thái hệ thống — " +
                    "Guard không cho flash phân vùng này.",
                LogLevel.ERROR
            )
            return false
        }
        // Fail-closed: phân vùng có khe mà không xác định được khe đang
        // chạy (ro.boot.slot_suffix trống/không hợp lệ) thì chặn flash —
        // không giả định khe đích là khe chờ.
        val slotted = item.slotSuffix.isNotBlank() || hasSlottedVariant(item.partition)
        if (slotted && activeSlotSuffix.trim() !in listOf("_a", "_b")) {
            onLog(
                "LỖI AN TOÀN: Không xác định được khe đang chạy của máy " +
                    "(ro.boot.slot_suffix='${activeSlotSuffix.trim()}') nên không phân biệt được " +
                    "khe chờ với khe đang chạy. Guard chặn flash $targetLabel để tránh ghi đè khe đang chạy.",
                LogLevel.ERROR
            )
            return false
        }
        if (item.slotSuffix.isNotBlank() && item.slotSuffix == activeSlotSuffix.trim()) {
            if (!activeSlotConfirmed) {
                onLog(
                    "LỖI AN TOÀN: $targetLabel là khe đang chạy. Cần xác nhận riêng trong hộp thoại trước khi ghi.",
                    LogLevel.ERROR
                )
                return false
            }
            onLog(
                "⚠ ĐÃ XÁC NHẬN: đang ghi trực tiếp vào khe đang chạy $targetLabel. Lỗi ảnh có thể khiến máy không khởi động được.",
                LogLevel.WARNING
            )
        }
        if (item.slotSuffix.isBlank() && slotted) {
            onLog(
                "LỖI AN TOÀN: Phân vùng '${item.partition}' có khe _a/_b trên máy này — " +
                    "phải chọn khe chờ, không flash dạng không hậu tố.",
                LogLevel.ERROR
            )
            return false
        }

        val srcFile = File(item.sourceFilePath)
        if (!srcFile.exists() || srcFile.length() <= 0L) {
            onLog("LỖI: File nguồn không tồn tại hoặc rỗng (${item.sourceFilePath})", LogLevel.ERROR)
            return false
        }
        if (isAndroidSparseImage(srcFile)) {
            onLog(
                "LỖI AN TOÀN: Phát hiện Android Sparse Image (0x3AFF26ED). " +
                    "Lệnh dd chỉ hỗ trợ raw .img để tránh hỏng phân vùng!",
                LogLevel.ERROR
            )
            return false
        }
        GuardSafety.imageMagicError(item.partition, srcFile)?.let { magicError ->
            onLog("LỖI AN TOÀN: $magicError", LogLevel.ERROR)
            return false
        }
        if (!GuardSafety.fileNameMatchesPartition(item.displayName, item.partition)) {
            onLog(
                "⚠ Tên file '${item.displayName}' không khớp phân vùng '${item.partition}' — kiểm tra lại đã chọn đúng file chưa.",
                LogLevel.WARNING
            )
        }

        // Tính lại SHA-256 ngay trước flash; không tin SHA/meta cũ tuyệt đối.
        val actualSha = try {
            computeFileSha256(srcFile)
        } catch (e: Exception) {
            onLog("LỖI: Không tính được SHA-256 của file nguồn: ${e.message}", LogLevel.ERROR)
            return false
        }
        val expectedSha = item.sha256?.trim()?.lowercase()
        if (!expectedSha.isNullOrBlank() && expectedSha.length == 64 && expectedSha != actualSha) {
            onLog(
                "LỖI AN TOÀN: File đã thay đổi/hỏng sau khi nhập (SHA-256 tính lại không khớp SHA đã lưu). " +
                    "Đã chặn trước khi ghi — hãy nhập/trích xuất lại file.",
                LogLevel.ERROR
            )
            return false
        }
        onLog("✓ SHA-256 tính lại trước flash: $actualSha", LogLevel.INFO)

        // Cổng ARB: chặn hạ ARB, cảnh báo cứng khi không đọc được hoặc nâng ARB.
        if (GuardSafety.isArbPartition(item.partition)) {
            val fileArb = GuardSafety.parseImageArb(srcFile)
            val deviceArb = readCurrentDeviceArb(activeSlotSuffix, srcFile.parentFile)
            when {
                fileArb != null && deviceArb != null && fileArb < deviceArb -> {
                    onLog(
                        "LỖI AN TOÀN ARB: File có ARB $fileArb thấp hơn ARB hiện tại của máy ($deviceArb). " +
                            "Flash hạ ARB có thể hard-brick (9008) — đã chặn.",
                        LogLevel.ERROR
                    )
                    return false
                }
                fileArb != null && deviceArb != null && fileArb > deviceArb ->
                    onLog(
                        "⚠ ARB file ($fileArb) cao hơn ARB máy ($deviceArb): sau khi boot khe mới, " +
                            "máy sẽ nâng fuse ARB và không hạ cấp lại được nữa.",
                        LogLevel.WARNING
                    )
                fileArb != null && deviceArb != null ->
                    onLog("✓ ARB khớp máy: file ARB $fileArb = máy ARB $deviceArb.", LogLevel.INFO)
                else -> {
                    // Fail-closed: không đọc được ARB thì KHÔNG giả định
                    // an toàn. Chỉ ghi khi người dùng đã xác nhận cứng
                    // riêng (arbUnknownConfirmed từ sheet xác nhận);
                    // chưa xác nhận thì chặn tại đây, trước mọi lệnh dd.
                    if (!arbUnknownConfirmed) {
                        onLog(
                            "LỖI AN TOÀN ARB: Không đọc được ARB " +
                                "${if (fileArb == null) "của file" else "của máy"} nên không xác minh " +
                                "được Anti-Rollback cho $targetLabel, và chưa có xác nhận riêng. " +
                                "Đã chặn trước khi ghi — hãy tick xác nhận ARB chưa xác minh ở " +
                                "hộp xác nhận flash nếu vẫn muốn flash.",
                            LogLevel.ERROR
                        )
                        return false
                    }
                    onLog(
                        "⚠ Không đọc được ARB ${if (fileArb == null) "của file" else "của máy"} — " +
                            "không xác minh được Anti-Rollback cho $targetLabel. " +
                            "Tiếp tục theo xác nhận riêng của người dùng.",
                        LogLevel.WARNING
                    )
                }
            }
        }

        val fileSize = srcFile.length()
        val targetDevice = "/dev/block/by-name/${item.partition}${item.slotSuffix}"
        val quotedSrc = shellQuote(srcFile.absolutePath)
        val quotedTarget = shellQuote(targetDevice)

        val existResult = Shell.cmd("[ -b $quotedTarget ] || [ -L $quotedTarget ]").exec()
        if (!existResult.isSuccess) {
            onLog("LỖI: Không tìm thấy phân vùng đích $targetDevice", LogLevel.ERROR)
            return false
        }
        onLog("✓ Đã xác nhận block device: $targetDevice", LogLevel.INFO)

        val partSizeStr = runSingleLine("blockdev --getsize64 $quotedTarget")
        val partSize = partSizeStr.toLongOrNull()
        if (partSize == null || partSize <= 0L) {
            onLog("LỖI: Không đọc được kích thước phân vùng $targetDevice (output: '$partSizeStr')", LogLevel.ERROR)
            return false
        }
        if (fileSize > partSize) {
            onLog(
                "LỖI AN TOÀN: Kích thước file ($fileSize bytes) lớn hơn phân vùng đích ($partSize bytes)!",
                LogLevel.ERROR
            )
            return false
        }
        onLog(
            "✓ Kích thước hợp lệ: ${formatBytes(fileSize)} / ${formatBytes(partSize)}",
            LogLevel.INFO
        )

        // Mở khóa ghi nếu phân vùng đang RO (ColorOS Virtual A/B), nhớ trạng
        // thái cũ để khôi phục RO sau khi flash xong/thất bại.
        val realTarget = runSingleLine("readlink -f $quotedTarget 2>/dev/null").ifBlank { targetDevice }
        val roBefore = runSingleLine("blockdev --getro $quotedTarget 2>/dev/null")
        // Không được suy đoán trạng thái bảo vệ. Nếu không đọc được RO,
        // dừng trước mọi lệnh có thể thay đổi hoặc ghi vào phân vùng.
        if (roBefore != "0" && roBefore != "1") {
            onLog(
                "LỖI AN TOÀN: Không xác định được trạng thái chỉ đọc của $targetLabel " +
                    "(blockdev --getro trả về '${roBefore.ifBlank { "trống" }}'). Đã huỷ trước khi ghi.",
                LogLevel.ERROR
            )
            return false
        }
        val wasReadOnly = roBefore == "1"
        val devNode = realTarget.substringAfterLast('/')
        val forceRoPath = "/sys/class/block/$devNode/force_ro"
        val forceRoBefore = if (wasReadOnly && Regex("^[a-zA-Z0-9_]+$").matches(devNode)) {
            runSingleLine("cat ${shellQuote(forceRoPath)} 2>/dev/null")
        } else {
            ""
        }
        if (wasReadOnly) {
            onLog("Phân vùng $targetLabel đang ở trạng thái chỉ đọc (RO=1) — đang mở khóa ghi...", LogLevel.WARNING)
            Shell.cmd("blockdev --setrw $quotedTarget 2>/dev/null || true").exec()
            if (realTarget != targetDevice) {
                Shell.cmd("blockdev --setrw ${shellQuote(realTarget)} 2>/dev/null || true").exec()
            }
            if (Regex("^[a-zA-Z0-9_]+$").matches(devNode)) {
                Shell.cmd(
                    "if [ -w /sys/class/block/$devNode/force_ro ]; then echo 0 > /sys/class/block/$devNode/force_ro 2>/dev/null || true; fi"
                ).exec()
            }
            val roAfter = runSingleLine("blockdev --getro $quotedTarget 2>/dev/null")
            if (roAfter != "0") {
                // Khôi phục ngay nếu kernel không cho mở khóa ghi.
                Shell.cmd("blockdev --setro $quotedTarget 2>/dev/null || true").exec()
                if (realTarget != targetDevice) {
                    Shell.cmd("blockdev --setro ${shellQuote(realTarget)} 2>/dev/null || true").exec()
                }
                onLog(
                    "LỖI AN TOÀN: Không mở được quyền ghi cho $targetLabel " +
                        "(RO sau mở khóa='${roAfter.ifBlank { "trống" }}'). Đã huỷ flash.",
                    LogLevel.ERROR
                )
                return false
            }
            onLog("✓ Đã mở khóa quyền ghi block device (RO=0)", LogLevel.INFO)
        }

        try {
            onStepProgress(0.35f, "Đang ghi dd vào $targetLabel...")
            onLog("$ dd if=${srcFile.name} of=$targetDevice bs=4096 conv=notrunc,fsync", LogLevel.INFO)

            val ddResult = Shell.cmd("dd if=$quotedSrc of=$quotedTarget bs=4096 conv=notrunc,fsync 2>&1").exec()
            val ddOutput = (ddResult.out + ddResult.err).joinToString("\n").trim()
            if (ddOutput.isNotBlank()) {
                ddOutput.lines().forEach { line ->
                    onLog("  $line", if (ddResult.isSuccess) LogLevel.INFO else LogLevel.ERROR)
                }
            }
            if (!ddResult.isSuccess || hasFatalShellError(ddOutput)) {
                onLog("LỖI: Quá trình ghi dd thất bại (exit=${ddResult.code}). Phân vùng đích có thể đã ghi dở — KHÔNG khởi động lại, hãy flash lại phân vùng này bằng file đúng.", LogLevel.ERROR)
                return false
            }

            // Zero-fill đuôi: file nhỏ hơn phân vùng không để lại dữ liệu cũ.
            if (fileSize < partSize) {
                onStepProgress(0.55f, "Đang xoá đuôi dữ liệu cũ của $targetLabel...")
                val zeroOk = zeroFillTail(quotedTarget, fileSize, partSize)
                if (!zeroOk) {
                    onLog("LỖI: Không xoá được đuôi dữ liệu cũ của $targetLabel. KHÔNG khởi động lại trước khi flash lại.", LogLevel.ERROR)
                    return false
                }
                onLog("✓ Đã zero-fill đuôi phân vùng (${formatBytes(partSize - fileSize)})", LogLevel.INFO)
            }

            onStepProgress(0.65f, "Đồng bộ & xả bộ đệm (sync + flushbufs)...")
            val syncResult = Shell.cmd("sync; blockdev --flushbufs $quotedTarget 2>/dev/null || true").exec()
            if (!syncResult.isSuccess) {
                onLog("LỖI: Lệnh sync thất bại!", LogLevel.ERROR)
                return false
            }
            onLog("✓ Đã đồng bộ dữ liệu xuống bộ nhớ UFS và xả page cache", LogLevel.INFO)

            // Verify đọc lại TOÀN phân vùng: file + đuôi zero.
            onStepProgress(0.85f, "Đang xác minh SHA-256 cho $targetLabel...")
            val expectedFullHash = computeExpectedPartitionSha256(srcFile, partSize)
            val dstHash = runSingleLine("head -c $partSize $quotedTarget | sha256sum | awk '{print \$1}'")

            onLog("  SRC SHA-256 (file + đuôi zero): $expectedFullHash", LogLevel.INFO)
            onLog("  DST SHA-256 (toàn phân vùng): $dstHash", LogLevel.INFO)

            if (expectedFullHash.isBlank() || dstHash.isBlank() ||
                !expectedFullHash.equals(dstHash, ignoreCase = true)
            ) {
                onLog("LỖI XÁC MINH: SHA-256 không khớp! KHÔNG khởi động lại trước khi kiểm tra/flash lại.", LogLevel.ERROR)
                return false
            }

            onStepProgress(1.0f, "Hoàn tất $targetLabel")
            onLog("✓ THÀNH CÔNG: $targetLabel khớp SHA-256 100% (toàn phân vùng)!", LogLevel.SUCCESS)
            return true
        } finally {
            // Khôi phục RO như trước khi flash (mức an toàn: chỉ khi trước đó RO).
            if (wasReadOnly) {
                // Restore the sysfs force_ro value exactly as observed before
                // unlocking; do not assume it was 1 merely because blockdev said RO.
                if (forceRoBefore == "0" || forceRoBefore == "1") {
                    Shell.cmd(
                        "if [ -w ${shellQuote(forceRoPath)} ]; then echo $forceRoBefore > ${shellQuote(forceRoPath)} 2>/dev/null; fi"
                    ).exec()
                }
                Shell.cmd("blockdev --setro $quotedTarget 2>/dev/null || true").exec()
                if (realTarget != targetDevice) {
                    Shell.cmd("blockdev --setro ${shellQuote(realTarget)} 2>/dev/null || true").exec()
                }
                val restoredRo = runSingleLine("blockdev --getro $quotedTarget 2>/dev/null")
                if (restoredRo == "1") {
                    onLog("✓ Đã xác minh khôi phục trạng thái chỉ đọc (RO) cho $targetLabel.", LogLevel.INFO)
                } else {
                    onLog(
                        "LỖI NGHIÊM TRỌNG: Không xác minh được việc khôi phục RO cho $targetLabel " +
                            "(RO='$restoredRo'). Không khởi động lại; cần kiểm tra trạng thái phân vùng.",
                        LogLevel.ERROR
                    )
                }
            }
        }
    }

    /** Zero-fill [fromBytes, partSize) của block device đích. */
    private fun zeroFillTail(quotedTarget: String, fromBytes: Long, partSize: Long): Boolean {
        var cursor = fromBytes
        // Phần lẻ tới biên block 4096 bằng bs=1 (tối đa 4095 bytes).
        val firstBlockBoundary = ((fromBytes + 4095L) / 4096L) * 4096L
        if (cursor < minOf(firstBlockBoundary, partSize)) {
            val count = minOf(firstBlockBoundary, partSize) - cursor
            val res = Shell.cmd(
                "dd if=/dev/zero of=$quotedTarget bs=1 seek=$cursor count=$count conv=notrunc,fsync 2>&1"
            ).exec()
            val out = (res.out + res.err).joinToString("\n")
            if (!res.isSuccess || hasFatalShellError(out)) return false
            cursor += count
        }
        if (cursor < partSize) {
            val seekBlocks = cursor / 4096L
            val remaining = partSize - cursor
            val fullBlocks = remaining / 4096L
            if (fullBlocks > 0L) {
                val res = Shell.cmd(
                    "dd if=/dev/zero of=$quotedTarget bs=4096 seek=$seekBlocks count=$fullBlocks conv=notrunc,fsync 2>&1"
                ).exec()
                val out = (res.out + res.err).joinToString("\n")
                if (!res.isSuccess || hasFatalShellError(out)) return false
                cursor += fullBlocks * 4096L
            }
            if (cursor < partSize) {
                val count = partSize - cursor
                val res = Shell.cmd(
                    "dd if=/dev/zero of=$quotedTarget bs=1 seek=$cursor count=$count conv=notrunc,fsync 2>&1"
                ).exec()
                val out = (res.out + res.err).joinToString("\n")
                if (!res.isSuccess || hasFatalShellError(out)) return false
            }
        }
        return true
    }

    /** SHA-256 kỳ vọng của toàn phân vùng: nội dung file + đuôi zero tới [partSize]. */
    private fun computeExpectedPartitionSha256(srcFile: File, partSize: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(srcFile).use { input ->
            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        var tail = partSize - srcFile.length()
        val zeros = ByteArray(64 * 1024)
        while (tail > 0L) {
            val chunk = minOf(tail, zeros.size.toLong()).toInt()
            digest.update(zeros, 0, chunk)
            tail -= chunk
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun backupPartitionFromActiveSlot(
        partition: GuardPartition,
        activeSlot: String,
        destFile: File,
        onLog: (String, LogLevel) -> Unit
    ): PartitionFileMeta? {
        if (!Shell.getShell().isRoot) {
            onLog("LỖI: Không có quyền Root để backup!", LogLevel.ERROR)
            return null
        }
        if (!isValidSlotSuffix(activeSlot) || activeSlot.isBlank()) {
            onLog("LỖI: Không xác định được Active Slot hiện tại!", LogLevel.ERROR)
            return null
        }

        val srcDevice = "/dev/block/by-name/${partition.partitionName}$activeSlot"
        val quotedSrc = shellQuote(srcDevice)
        val quotedDst = shellQuote(destFile.absolutePath)

        onLog("Đang backup ${partition.partitionName}$activeSlot...", LogLevel.INFO)

        val existResult = Shell.cmd("[ -b $quotedSrc ] || [ -L $quotedSrc ]").exec()
        if (!existResult.isSuccess) {
            onLog("Bỏ qua: Không tìm thấy phân vùng $srcDevice trên thiết bị này.", LogLevel.WARNING)
            return null
        }

        destFile.parentFile?.mkdirs()
        val ddResult = Shell.cmd(
            "dd if=$quotedSrc of=$quotedDst bs=4096 2>&1 && sync && chmod 644 $quotedDst"
        ).exec()
        val ddOutput = (ddResult.out + ddResult.err).joinToString("\n").trim()
        if (!ddResult.isSuccess || hasFatalShellError(ddOutput)) {
            onLog("LỖI backup ${partition.partitionName}: $ddOutput", LogLevel.ERROR)
            destFile.delete()
            return null
        }

        val sizeBytes = destFile.length()
        if (sizeBytes <= 0L) {
            onLog("LỖI: File backup ${partition.defaultFileName} có dung lượng 0 bytes.", LogLevel.ERROR)
            destFile.delete()
            return null
        }

        val sha256 = runSingleLine("sha256sum $quotedDst | awk '{print \$1}'")
            .ifBlank { computeFileSha256(destFile) }

        onLog(
            "✓ Đã backup ${partition.defaultFileName} (${formatBytes(sizeBytes)}, SHA256: ${sha256.take(12)}...)",
            LogLevel.SUCCESS
        )

        return PartitionFileMeta(
            partitionName = partition.partitionName,
            fileName = partition.defaultFileName,
            filePath = destFile.absolutePath,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            source = "Backup ($activeSlot)",
            device = Build.DEVICE ?: "unknown",
            timestampMillis = System.currentTimeMillis()
        )
    }

    fun sanitizeFolderComponent(raw: String): String =
        raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .ifBlank { "UnknownROM" }

    fun buildSdcardBackupDir(osDisplayId: String, timestamp: String): String {
        val safeVersion = sanitizeFolderComponent(osDisplayId)
        val safeTime = sanitizeFolderComponent(timestamp)
        return "/sdcard/OnePlus Guard/Backup/$safeVersion - $safeTime"
    }

    fun scanCoreActivePartitions(activeSlot: String): List<BackupPartitionItem> {
        if (!Shell.getShell().isRoot) return emptyList()
        val suffix = activeSlot.trim()
        val preselected = setOf("init_boot", "recovery", "abl")
        val results = mutableListOf<BackupPartitionItem>()

        for (def in CorePartitionCatalog.corePartitions) {
            val candidates = if (suffix.isNotBlank()) {
                listOf("${def.baseName}$suffix", def.baseName)
            } else {
                listOf(def.baseName)
            }
            val found = candidates.firstOrNull { blockName ->
                val path = "/dev/block/by-name/$blockName"
                Shell.cmd("[ -b ${shellQuote(path)} ] || [ -L ${shellQuote(path)} ]").exec().isSuccess
            } ?: continue

            val blockPath = "/dev/block/by-name/$found"
            val size = runSingleLine("blockdev --getsize64 ${shellQuote(blockPath)}").toLongOrNull() ?: 0L
            if (size <= 0L) continue

            results.add(
                BackupPartitionItem(
                    baseName = def.baseName,
                    blockName = found,
                    blockPath = blockPath,
                    sizeBytes = size,
                    sha256 = null,
                    isSelected = def.baseName in preselected,
                    isDangerous = def.isDangerous
                )
            )
        }
        return results
    }

    fun scanExtraDevicePartitions(
        activeSlot: String,
        existingBaseNames: Set<String>
    ): List<BackupPartitionItem> {
        if (!Shell.getShell().isRoot) return emptyList()
        val suffix = activeSlot.trim()
        val inactiveSuffix = computeInactiveSlot(suffix)
        val rawNames = Shell.cmd("ls -1 /dev/block/by-name 2>/dev/null").exec().out
            .map { it.trim() }
            .filter { it.isNotBlank() && isValidPartitionName(it) }

        val results = mutableListOf<BackupPartitionItem>()
        val seenBases = existingBaseNames.toMutableSet()

        for (entry in rawNames.sorted()) {
            // Skip inactive slot duplicates
            if (inactiveSuffix.isNotBlank() && entry.endsWith(inactiveSuffix)) continue

            val baseName = if (suffix.isNotBlank() && entry.endsWith(suffix)) {
                entry.removeSuffix(suffix)
            } else {
                entry
            }

            if (baseName in seenBases || baseName.lowercase() in CorePartitionCatalog.excludedOversized) {
                continue
            }
            val blockPath = "/dev/block/by-name/$entry"
            val size = runSingleLine("blockdev --getsize64 ${shellQuote(blockPath)}").toLongOrNull() ?: 0L
            // Skip empty or > 512 MB partitions by default to avoid filling storage
            if (size <= 0L || size > 512L * 1024L * 1024L) continue

            seenBases.add(baseName)
            results.add(
                BackupPartitionItem(
                    baseName = baseName,
                    blockName = entry,
                    blockPath = blockPath,
                    sizeBytes = size,
                    sha256 = null,
                    isSelected = false,
                    isDangerous = CorePartitionCatalog.isDangerous(baseName)
                )
            )
        }
        return results
    }

    fun computePartitionSha256(blockPath: String): String? {
        if (!Shell.getShell().isRoot) return null
        val hash = runSingleLine("sha256sum ${shellQuote(blockPath)} | awk '{print \$1}'")
        return hash.takeIf { it.length == 64 }
    }

    fun backupPartitionToSdcard(
        item: BackupPartitionItem,
        sdcardDir: String,
        onLog: (String, LogLevel) -> Unit
    ): String? {
        if (!Shell.getShell().isRoot) {
            onLog("LỖI: Không có quyền Root để backup!", LogLevel.ERROR)
            return null
        }
        if (!isValidPartitionName(item.baseName) || !isValidPartitionName(item.blockName) ||
            item.blockPath != "/dev/block/by-name/${item.blockName}"
        ) {
            onLog("LỖI AN TOÀN: Thông tin phân vùng backup không hợp lệ (${item.blockPath}).", LogLevel.ERROR)
            return null
        }
        if (!isSafeSdcardGuardPath(sdcardDir)) {
            onLog("LỖI AN TOÀN: Thư mục backup không hợp lệ: $sdcardDir", LogLevel.ERROR)
            return null
        }
        if (GuardSafety.hasFreeSpace("/sdcard", item.sizeBytes) == false) {
            onLog(
                "LỖI: Không đủ dung lượng trống để backup ${item.blockName} (${formatBytes(item.sizeBytes)}).",
                LogLevel.ERROR
            )
            return null
        }
        val fileName = "${item.baseName}.img"
        val dstPath = "$sdcardDir/$fileName"
        // Ghi file tạm rồi rename: backup dở không bao giờ trông như backup xong.
        val tmpPath = "$dstPath.tmp"
        val quotedDir = shellQuote(sdcardDir)
        val quotedSrc = shellQuote(item.blockPath)
        val quotedDst = shellQuote(dstPath)
        val quotedTmp = shellQuote(tmpPath)

        onLog("Đang backup ${item.blockName} (${formatBytes(item.sizeBytes)})...", LogLevel.INFO)
        val ddRes = Shell.cmd(
            "mkdir -p $quotedDir && dd if=$quotedSrc of=$quotedTmp bs=4096 conv=fsync 2>&1 && sync"
        ).exec()
        val output = (ddRes.out + ddRes.err).joinToString("\n").trim()
        if (!ddRes.isSuccess || hasFatalShellError(output)) {
            Shell.cmd("rm -f $quotedTmp").exec()
            onLog("LỖI backup ${item.blockName}: $output (đã xoá file dở)", LogLevel.ERROR)
            return null
        }

        val writtenSize = runSingleLine("wc -c < $quotedTmp").trim().toLongOrNull()
        if (writtenSize == null || writtenSize != item.sizeBytes) {
            Shell.cmd("rm -f $quotedTmp").exec()
            onLog(
                "LỖI backup ${item.blockName}: kích thước ghi ra $writtenSize khác kích thước phân vùng ${item.sizeBytes} (đã xoá file dở).",
                LogLevel.ERROR
            )
            return null
        }

        val sha256 = runSingleLine("sha256sum $quotedTmp | awk '{print \$1}'")
        if (sha256.length != 64) {
            Shell.cmd("rm -f $quotedTmp").exec()
            onLog("LỖI: Không tính được SHA-256 cho $dstPath (đã xoá file dở)", LogLevel.ERROR)
            return null
        }
        val mvRes = Shell.cmd("mv -f $quotedTmp $quotedDst && sync").exec()
        if (!mvRes.isSuccess) {
            Shell.cmd("rm -f $quotedTmp").exec()
            onLog("LỖI backup ${item.blockName}: không hoàn tất được file đích (đã xoá file dở).", LogLevel.ERROR)
            return null
        }

        onLog("✓ $fileName (${formatBytes(item.sizeBytes)})", LogLevel.SUCCESS)
        onLog("  SHA-256: $sha256", LogLevel.INFO)
        onLog("  ↳ $dstPath", LogLevel.INFO)
        return sha256
    }

    fun findLatestBackupDirWithOtaImages(): String? {
        if (!Shell.getShell().isRoot) return null
        val rootDir = "/sdcard/OnePlus Guard/Backup"
        val dirs = Shell.cmd("ls -1dt ${shellQuote(rootDir)}/*/ 2>/dev/null").exec().out
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotBlank() && isSafeSdcardGuardPath(it) }

        // Chỉ nhận thư mục có sha256sums.txt và ít nhất một ảnh không rỗng;
        // việc đối chiếu hash từng file làm ở GuardProfileManager khi nạp.
        val targetNames = listOf("init_boot.img", "recovery.img", "abl.img")
        for (dir in dirs) {
            val hasSums = Shell.cmd("[ -s ${shellQuote("$dir/sha256sums.txt")} ]").exec().isSuccess
            if (!hasSums) continue
            val hasAny = targetNames.any { name ->
                Shell.cmd("[ -s ${shellQuote("$dir/$name")} ]").exec().isSuccess
            }
            if (hasAny) return dir
        }
        return null
    }

    fun copyRootFileToAppPrivate(srcPath: String, destFile: File): Boolean {
        if (!Shell.getShell().isRoot) return false
        if (!isSafeSdcardGuardPath(srcPath)) return false
        destFile.parentFile?.mkdirs()
        // Đích phải nằm đúng trong thư mục cha dự kiến (canonical).
        val safeDest = destFile.parentFile?.let { GuardSafety.safeChildFile(it, destFile.name) }
            ?: return false
        val quotedSrc = shellQuote(srcPath)
        val quotedDst = shellQuote(safeDest.absolutePath)
        val res = Shell.cmd("cp $quotedSrc $quotedDst && sync && chmod 644 $quotedDst").exec()
        return res.isSuccess && safeDest.exists() && safeDest.length() > 0L
    }

    fun exportBackupFileToSdcard(
        srcFile: File,
        sdcardDir: String,
        fileName: String,
        onLog: (String, LogLevel) -> Unit
    ): Boolean {
        if (!Shell.getShell().isRoot) {
            onLog("  ⚠ Không có Root — không chép được ra /sdcard.", LogLevel.WARNING)
            return false
        }
        // Tên file chỉ dạng <partition>.img, thư mục đích chỉ trong vùng Guard.
        if (!Regex("^[a-zA-Z0-9_]+\\.img$").matches(fileName) || !isSafeSdcardGuardPath(sdcardDir)) {
            onLog("  ⚠ Đường dẫn lưu không hợp lệ: $sdcardDir/$fileName", LogLevel.WARNING)
            return false
        }
        if (!srcFile.exists() || srcFile.length() <= 0L) {
            onLog("  ⚠ File nguồn để lưu không tồn tại hoặc rỗng.", LogLevel.WARNING)
            return false
        }
        if (GuardSafety.hasFreeSpace("/sdcard", srcFile.length()) == false) {
            onLog("  ⚠ Không đủ dung lượng trống trên /sdcard để lưu $fileName.", LogLevel.WARNING)
            return false
        }
        val dstPath = "$sdcardDir/$fileName"
        val tmpPath = "$dstPath.tmp"
        val quotedDir = shellQuote(sdcardDir)
        val quotedSrc = shellQuote(srcFile.absolutePath)
        val quotedDst = shellQuote(dstPath)
        val quotedTmp = shellQuote(tmpPath)

        val res = Shell.cmd(
            "mkdir -p $quotedDir && cp $quotedSrc $quotedTmp && sync && mv -f $quotedTmp $quotedDst && sync"
        ).exec()
        if (!res.isSuccess) {
            Shell.cmd("rm -f $quotedTmp").exec()
            val err = (res.out + res.err).joinToString(" ").trim()
            onLog("  ⚠ Không thể chép ra /sdcard ($err)", LogLevel.WARNING)
            return false
        }
        val writtenSize = runSingleLine("wc -c < $quotedDst").trim().toLongOrNull()
        if (writtenSize == null || writtenSize != srcFile.length()) {
            Shell.cmd("rm -f $quotedDst").exec()
            onLog(
                "  ⚠ File đã lưu sai kích thước ($writtenSize/${srcFile.length()} bytes) — đã xoá bản hỏng.",
                LogLevel.WARNING
            )
            return false
        }
        onLog("  ↳ Đã lưu ra bộ nhớ: $dstPath", LogLevel.INFO)
        return true
    }

    fun writeBackupChecksumsToSdcard(
        sdcardDir: String,
        checksums: List<Pair<String, String>>
    ): Boolean {
        if (!Shell.getShell().isRoot || checksums.isEmpty()) return false
        if (!isSafeSdcardGuardPath(sdcardDir)) return false
        val valid = checksums.all { (fileName, hash) ->
            Regex("^[a-zA-Z0-9_]+\\.img$").matches(fileName) &&
                Regex("^[0-9a-fA-F]{64}$").matches(hash)
        }
        if (!valid) return false
        val content = checksums.joinToString("\n") { (fileName, hash) -> "$hash  $fileName" }
        val dstPath = "$sdcardDir/sha256sums.txt"
        val quotedDir = shellQuote(sdcardDir)
        val quotedDst = shellQuote(dstPath)
        val quotedContent = shellQuote(content)
        return Shell.cmd("mkdir -p $quotedDir && printf '%s\\n' $quotedContent > $quotedDst && sync")
            .exec().isSuccess
    }

    fun executePowerAction(action: PowerAction): Boolean {
        if (!Shell.getShell().isRoot) return false
        val result = Shell.cmd(action.command).exec()
        return result.isSuccess
    }

    private fun runSingleLine(command: String): String {
        val res = Shell.cmd(command).exec()
        return res.out.firstOrNull()?.trim().orEmpty()
    }

    private fun runMultiLine(command: String): String {
        val res = Shell.cmd(command).exec()
        return res.out.joinToString("\n").trim()
    }

    private fun shellQuote(value: String): String =
        "'${value.replace("'", "'\\''")}'"

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    /**
     * Analyzes flash/backup log lines when an operation fails and returns a
     * concise, user-friendly explanation of the root cause and suggested fix.
     */
    fun diagnoseFlashError(logs: List<LogLine>, isVi: Boolean): FlashErrorDiagnosis {
        val combined = logs.joinToString("\n") { it.message }
        val lower = combined.lowercase()

        return when {
            lower.contains("operation not permitted") -> FlashErrorDiagnosis(
                title = if (isVi) "Phân vùng đang bị khóa ghi (EPERM)" else "Partition Write-Protected (EPERM)",
                cause = if (isVi) {
                    "Kernel hoặc tiến trình cập nhật OTA (update_engine) đang khóa phân vùng đích ở chế độ chỉ đọc hoặc chặn ghi trực tiếp."
                } else {
                    "The kernel or OTA update_engine is locking the target partition read-only or blocking direct block writes."
                },
                suggestion = if (isVi) {
                    "1. Chờ tiến trình cài đặt OTA hoàn tất 100% (hiện nút Khởi động lại) rồi thử lại.\n" +
                        "2. Mở KernelSU/Magisk → kiểm tra đã cấp Root đầy đủ và tắt \"Umount modules\" cho OnePlus Guard.\n" +
                        "3. Nếu kernel vẫn chặn ghi khe chờ, hãy flash qua Fastboot hoặc TWRP."
                } else {
                    "1. Ensure the system OTA installation is 100% finished before flashing.\n" +
                        "2. In KernelSU/Magisk, verify full Root grant and disable \"Umount modules\" for OnePlus Guard.\n" +
                        "3. If the kernel still blocks inactive-slot writes, flash via Fastboot or TWRP."
                }
            )

            lower.contains("read-only file system") -> FlashErrorDiagnosis(
                title = if (isVi) "Hệ thống tệp chỉ đọc (Read-Only)" else "Read-Only File System",
                cause = if (isVi) {
                    "Phân vùng đích hoặc bộ nhớ lưu trữ đang ở trạng thái chỉ đọc."
                } else {
                    "The target partition or storage volume is mounted read-only."
                },
                suggestion = if (isVi) {
                    "Chờ tiến trình Virtual A/B merge hoàn tất hoặc khởi động lại máy rồi thực hiện lại."
                } else {
                    "Wait for Virtual A/B merge to finish or reboot the device and try again."
                }
            )

            lower.contains("permission denied") -> FlashErrorDiagnosis(
                title = if (isVi) "Từ chối quyền truy cập (Permission Denied)" else "Permission Denied",
                cause = if (isVi) {
                    "Ứng dụng chưa có đủ quyền Root hoặc SELinux chặn truy cập tệp nguồn / phân vùng đích."
                } else {
                    "Insufficient Root privileges or SELinux blocked access to the source file or target block device."
                },
                suggestion = if (isVi) {
                    "Kiểm tra lại quyền Root của OnePlus Guard trong KernelSU / Magisk / APatch và chọn lại tệp .img."
                } else {
                    "Re-verify Root permission for OnePlus Guard in KernelSU / Magisk / APatch and re-pick the .img file."
                }
            )

            lower.contains("arb") && (lower.contains("thấp hơn") || lower.contains("chặn")) -> FlashErrorDiagnosis(
                title = if (isVi) "Chặn hạ cấp ARB (Anti-Rollback)" else "Anti-Rollback Downgrade Blocked",
                cause = if (isVi) {
                    "File abl/xbl có chỉ số ARB thấp hơn máy hiện tại. Flash hạ ARB có thể khiến bootloader từ chối boot và hard-brick (9008)."
                } else {
                    "The abl/xbl image ARB index is lower than the device's current ARB. Flashing it can hard-brick the device."
                },
                suggestion = if (isVi) {
                    "Dùng abl/xbl từ gói OTA cùng hoặc mới hơn bản đang chạy trên máy. Không tìm cách bỏ qua cổng ARB này."
                } else {
                    "Use abl/xbl from an OTA package matching or newer than the currently running build."
                }
            )
            lower.contains("magic") || lower.contains("chọn nhầm file") -> FlashErrorDiagnosis(
                title = if (isVi) "File ảnh không đúng loại phân vùng" else "Image Type Mismatch",
                cause = if (isVi) {
                    "Header của file không khớp loại phân vùng đích (vd abl.img nạp vào ô init_boot)."
                } else {
                    "The image header does not match the target partition type."
                },
                suggestion = if (isVi) {
                    "Chọn lại đúng file .img cho đúng phân vùng, ưu tiên file trích xuất từ payload.bin của đúng model."
                } else {
                    "Pick the correct .img for the target partition."
                }
            )
            lower.contains("sparse image") || lower.contains("0x3aff26ed") -> FlashErrorDiagnosis(
                title = if (isVi) "Sai định dạng ảnh (Android Sparse Image)" else "Unsupported Android Sparse Image",
                cause = if (isVi) {
                    "Tệp .img đang ở định dạng Sparse (chỉ dùng cho Fastboot), không thể ghi trực tiếp bằng dd."
                } else {
                    "The selected .img is an Android Sparse Image (Fastboot-only) and cannot be written with raw dd."
                },
                suggestion = if (isVi) {
                    "Dùng tệp raw .img được trích xuất từ payload.bin hoặc bản sao lưu tạo bởi tab Sao lưu."
                } else {
                    "Use a raw .img extracted from payload.bin or backed up from the Backup tab."
                }
            )

            lower.contains("no space left") || lower.contains("lớn hơn phân vùng đích") -> FlashErrorDiagnosis(
                title = if (isVi) "Kích thước ảnh vượt quá phân vùng" else "Image Larger Than Target Partition",
                cause = if (isVi) {
                    "Tệp .img lớn hơn dung lượng thực tế của phân vùng đích."
                } else {
                    "The .img file exceeds the target partition's block size."
                },
                suggestion = if (isVi) {
                    "Kiểm tra lại xem bạn đã chọn đúng tệp .img cho đúng phân vùng và đúng model máy chưa."
                } else {
                    "Double-check that you selected the right .img for the matching partition and device model."
                }
            )

            lower.contains("sha-256 không khớp") || lower.contains("lỗi xác minh") -> FlashErrorDiagnosis(
                title = if (isVi) "Xác minh SHA-256 không khớp" else "SHA-256 Verification Mismatch",
                cause = if (isVi) {
                    "Dữ liệu đọc lại từ phân vùng sau khi ghi không khớp với tệp gốc."
                } else {
                    "Data read back from the partition did not match the source image checksum."
                },
                suggestion = if (isVi) {
                    "KHÔNG khởi động lại ngay! Hãy thử Flash lại lần nữa hoặc kiểm tra lại tệp .img gốc xem có bị hỏng không."
                } else {
                    "Do NOT reboot yet! Retry flashing or verify that the source .img file is not corrupted."
                }
            )

            lower.contains("i/o error") || lower.contains("input/output error") -> FlashErrorDiagnosis(
                title = if (isVi) "Lỗi đọc/ghi bộ nhớ (I/O Error)" else "Storage I/O Error",
                cause = if (isVi) {
                    "Xảy ra lỗi I/O khi đọc tệp nguồn hoặc ghi xuống bộ nhớ UFS."
                } else {
                    "An I/O error occurred while reading the source file or writing to UFS storage."
                },
                suggestion = if (isVi) {
                    "Kiểm tra lại tệp .img (sao lưu/tải lại mới) và đảm bảo bộ nhớ còn đủ dung lượng trống."
                } else {
                    "Re-verify or re-download the .img file and ensure sufficient free storage space."
                }
            )

            lower.contains("không tìm thấy phân vùng đích") -> FlashErrorDiagnosis(
                title = if (isVi) "Không tìm thấy phân vùng đích" else "Target Partition Not Found",
                cause = if (isVi) {
                    "Thiết bị không có phân vùng hoặc hậu tố khe (_a/_b) như đã chọn."
                } else {
                    "The target block device or slot suffix (_a/_b) does not exist on this device."
                },
                suggestion = if (isVi) {
                    "Kiểm tra lại tên phân vùng và chọn đúng chế độ khe (Khe chờ / Không hậu tố)."
                } else {
                    "Verify the partition name and slot target (Inactive Slot vs. No Suffix)."
                }
            )

            else -> {
                val lastError = logs.lastOrNull { it.level == LogLevel.ERROR }?.message
                    ?: (if (isVi) "Lệnh hệ thống trả về mã lỗi không xác định." else "System command exited with an error.")
                FlashErrorDiagnosis(
                    title = if (isVi) "Không thể hoàn tất quá trình Flash" else "Flash Operation Failed",
                    cause = lastError,
                    suggestion = if (isVi) {
                        "Nhấn biểu tượng Sao chép góc phải khung log để kiểm tra chi tiết hoặc gửi báo lỗi."
                    } else {
                        "Tap the Copy button on the log box to inspect full details or report the issue."
                    }
                )
            }
        }
    }
}

data class FlashErrorDiagnosis(
    val title: String,
    val cause: String,
    val suggestion: String
)

