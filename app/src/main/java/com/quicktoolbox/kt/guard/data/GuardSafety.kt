package com.quicktoolbox.kt.guard.data

import android.os.StatFs
import com.quicktoolbox.kt.guard.ota.arb.XblConfigParser
import java.io.File
import java.io.FileInputStream

/**
 * Cổng an toàn dùng chung cho flash/trích xuất của Guard (kiểm toán v1.3.3,
 * G-C1..G-C4, G-T1..G-T5). Mọi kiểm tra ở đây là kiểm tra thật trên file/máy,
 * không dựa vào tên hiển thị hay metadata cũ.
 */
object GuardSafety {

    /** Trần kích thước file .img nhập tay (phân vùng flash tay lớn nhất thực tế < 512 MB). */
    const val MAX_IMPORT_BYTES: Long = 512L * 1024 * 1024

    /** Trần kích thước một phân vùng trong manifest OTA (chống manifest độc khai khổng lồ). */
    const val MAX_PARTITION_BYTES: Long = 8L * 1024 * 1024 * 1024

    /**
     * Phân vùng KHÔNG BAO GIỜ cho flash thủ công: chứa dữ liệu riêng của máy
     * (IMEI/hiệu chuẩn/khoá) hoặc trạng thái hệ thống, ghi đè là mất vĩnh viễn
     * hoặc brick, và không có lý do hợp lệ để flash tay từng phân vùng này.
     */
    private val DENIED_MANUAL_PARTITIONS = setOf(
        "persist", "modemst1", "modemst2", "fsg", "fsc", "secdata",
        "frp", "misc", "metadata", "userdata", "super", "cache",
        "devinfo", "oplusreserve1", "oplusreserve2", "opporeserve",
        "reserve"
    )

    /** Chuỗi firmware Qualcomm: flash lệch phiên bản = hard-brick, cảnh báo cứng. */
    private val FIRMWARE_CHAIN_PARTITIONS = setOf(
        "abl", "xbl", "xbl_config", "xbl_ramdump", "devcfg", "tz", "hyp",
        "keymaster", "cmnlib", "cmnlib64", "aop", "uefisecapp", "imagefv",
        "qupfw", "shrm", "multiimgoem", "multiimgqti", "cpucp", "dsp", "modem"
    )

    /** Bỏ hậu tố khe _a/_b để so tên gốc. */
    fun basePartitionName(name: String): String {
        val lower = name.trim().lowercase()
        return when {
            lower.endsWith("_a") || lower.endsWith("_b") -> lower.dropLast(2)
            else -> lower
        }
    }

    fun isDeniedManualPartition(name: String): Boolean =
        basePartitionName(name) in DENIED_MANUAL_PARTITIONS

    fun isFirmwareChainPartition(name: String): Boolean =
        basePartitionName(name) in FIRMWARE_CHAIN_PARTITIONS

    /** Phân vùng mang chỉ số ARB (Anti-Rollback) trong OEM metadata của ELF. */
    fun isArbPartition(name: String): Boolean =
        basePartitionName(name) in setOf("abl", "xbl", "xbl_config")

    /**
     * Kiểm tra magic của file ảnh theo loại phân vùng.
     * Trả về thông báo lỗi (chặn flash) hoặc null nếu khớp/không biết loại.
     */
    fun imageMagicError(partition: String, file: File): String? {
        val base = basePartitionName(partition)
        if (!file.exists() || file.length() < 4096L) {
            return "File ảnh quá nhỏ (${file.length()} bytes) — không phải ảnh phân vùng hợp lệ."
        }
        val head = ByteArray(16)
        val read = try {
            FileInputStream(file).use { it.read(head) }
        } catch (e: Exception) {
            return "Không đọc được file ảnh: ${e.message}"
        }
        if (read < 8) return "Không đọc đủ header của file ảnh."

        fun startsWithAscii(magic: String): Boolean =
            magic.toByteArray(Charsets.US_ASCII).indices.all { head[it] == magic[it].code.toByte() }

        return when (base) {
            "boot", "init_boot", "recovery" ->
                if (startsWithAscii("ANDROID!")) null
                else "File không có magic ANDROID! của ảnh $base — có thể đã chọn nhầm file (vd abl.img nạp vào ô $base)."
            "vendor_boot" ->
                if (startsWithAscii("VNDRBOOT")) null
                else "File không có magic VNDRBOOT của ảnh vendor_boot — có thể đã chọn nhầm file."
            "dtbo" ->
                if (head[0] == 0xD7.toByte() && head[1] == 0xB7.toByte() &&
                    head[2] == 0xAB.toByte() && head[3] == 0x1E.toByte()
                ) null
                else "File không có magic DTBO (0xD7B7AB1E) — có thể đã chọn nhầm file."
            "vbmeta", "vbmeta_system", "vbmeta_vendor" ->
                if (startsWithAscii("AVB0")) null
                else "File không có magic AVB0 của ảnh $base — có thể đã chọn nhầm file."
            "abl", "xbl", "xbl_config", "xbl_ramdump", "devcfg", "tz", "hyp",
            "keymaster", "cmnlib", "cmnlib64", "aop", "uefisecapp", "imagefv", "qupfw" ->
                if (head[0] == 0x7F.toByte() && head[1] == 'E'.code.toByte() &&
                    head[2] == 'L'.code.toByte() && head[3] == 'F'.code.toByte()
                ) null
                else "File không phải ELF của firmware $base — có thể đã chọn nhầm file."
            else -> null
        }
    }

    /**
     * Tên file hiển thị có khớp phân vùng đích không (vd init_boot.img,
     * init_boot_a.img, abl.img). File vá root (magisk_patched...) sẽ không
     * khớp — chỉ cảnh báo cứng ở sheet xác nhận, không chặn.
     */
    fun fileNameMatchesPartition(displayName: String, partition: String): Boolean {
        val base = basePartitionName(partition)
        var stem = displayName.substringAfterLast('/').lowercase()
        stem = stem.removeSuffix(".img").removeSuffix(".bin")
        val stemBase = basePartitionName(stem)
        return stemBase == base || stem.startsWith(base + "_") || stem.startsWith(base + "-")
    }

    /**
     * File con an toàn trong [dir]: tên phải là một thành phần đường dẫn duy
     * nhất và canonical path phải nằm trong thư mục đích (chống ../ traversal
     * từ tên phân vùng trong manifest OTA).
     */
    fun safeChildFile(dir: File, fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') ||
            fileName == "." || fileName == ".."
        ) return null
        return try {
            val dirCanonical = dir.canonicalFile
            val child = File(dirCanonical, fileName).canonicalFile
            if (child.parentFile?.path == dirCanonical.path) child else null
        } catch (_: Exception) {
            null
        }
    }

    /** Dung lượng trống (bytes) của volume chứa [path], null nếu không đọc được. */
    fun availableBytes(path: String): Long? = try {
        StatFs(path).availableBytes
    } catch (_: Exception) {
        null
    }

    /** true nếu chắc chắn đủ chỗ, false nếu chắc chắn thiếu, null nếu không biết. */
    fun hasFreeSpace(path: String, neededBytes: Long): Boolean? {
        val available = availableBytes(path) ?: return null
        return available >= neededBytes
    }

    /**
     * Đọc chỉ số ARB từ chính file ảnh abl/xbl/xbl_config sắp flash bằng
     * parser OEM metadata gốc (XblConfigParser). Null nếu không parse được.
     */
    fun parseImageArb(file: File): Int? {
        if (!file.exists() || file.length() < 4096L) return null
        val cap = 32L * 1024 * 1024
        val toRead = minOf(file.length(), cap).toInt()
        val data = ByteArray(toRead)
        var offset = 0
        try {
            FileInputStream(file).use { input ->
                while (offset < toRead) {
                    val read = input.read(data, offset, toRead - offset)
                    if (read <= 0) break
                    offset += read
                }
            }
        } catch (_: Exception) {
            return null
        }
        if (offset < 4096) return null
        val exact = if (offset == data.size) data else data.copyOf(offset)
        return XblConfigParser().parse(exact)?.arb
    }
}
