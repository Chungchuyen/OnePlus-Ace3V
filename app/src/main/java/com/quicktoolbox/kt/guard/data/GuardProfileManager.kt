package com.quicktoolbox.kt.guard.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class GuardProfileManager(private val context: Context) {

    private val profileDir: File = File(context.filesDir, "guard_profile").apply { mkdirs() }
    private val metaFile: File = File(profileDir, "profile_meta.json")
    private val manualCacheFile: File = File(context.cacheDir, "manual_flash.img")

    fun getProfileImageFile(partition: GuardPartition): File =
        File(profileDir, "${partition.partitionName}.img")

    fun loadProfile(): Map<GuardPartition, PartitionFileMeta> {
        if (!metaFile.exists()) return emptyMap()
        return try {
            val root = JSONObject(metaFile.readText())
            val map = mutableMapOf<GuardPartition, PartitionFileMeta>()
            for (partition in GuardPartition.entries) {
                val obj = root.optJSONObject(partition.partitionName) ?: continue
                // Không tin meta JSON tuyệt đối: đường dẫn phải đúng file profile
                // của phân vùng này, kích thước lấy từ file thật, SHA chỉ giữ
                // khi đúng định dạng (flash sẽ tính lại và chặn nếu lệch).
                val expectedFile = getProfileImageFile(partition)
                val path = obj.optString("filePath")
                val file = File(path)
                val canonicalOk = try {
                    file.canonicalPath == expectedFile.canonicalPath
                } catch (_: Exception) {
                    false
                }
                if (!canonicalOk || !file.exists() || file.length() <= 0L) continue
                val storedSha = obj.optString("sha256", "").trim().lowercase()
                map[partition] = PartitionFileMeta(
                    partitionName = partition.partitionName,
                    fileName = obj.optString("fileName", partition.defaultFileName)
                        .substringAfterLast('/').ifBlank { partition.defaultFileName },
                    filePath = expectedFile.absolutePath,
                    sizeBytes = file.length(),
                    sha256 = if (Regex("^[0-9a-f]{64}$").matches(storedSha)) storedSha else "",
                    source = obj.optString("source", "Imported"),
                    device = obj.optString("device", Build.DEVICE ?: "unknown"),
                    timestampMillis = obj.optLong("timestampMillis", file.lastModified())
                )
            }
            map
        } catch (e: Exception) {
            android.util.Log.w("GuardProfileManager", "Không đọc được profile meta: ${e.message}")
            emptyMap()
        }
    }

    fun saveMeta(partition: GuardPartition, meta: PartitionFileMeta) {
        val current = loadProfile().toMutableMap()
        current[partition] = meta
        writeAllMeta(current)
    }

    fun clearPartition(partition: GuardPartition) {
        getProfileImageFile(partition).delete()
        val current = loadProfile().toMutableMap()
        current.remove(partition)
        writeAllMeta(current)
    }

    fun importPartitionFromUri(partition: GuardPartition, uri: Uri): Result<PartitionFileMeta> {
        val displayName = resolveDisplayName(uri) ?: partition.defaultFileName
        val tempFile = File(profileDir, "${partition.partitionName}.tmp")
        val targetFile = getProfileImageFile(partition)

        return try {
            if (GuardSafety.hasFreeSpace(profileDir.absolutePath, GuardSafety.MAX_IMPORT_BYTES) == false) {
                // Chỉ chặn khi chắc chắn thiếu chỗ cho cả file tối đa; file nhỏ
                // hơn vẫn được copyUriToFile kiểm tra theo trần thật khi chép.
                android.util.Log.w("GuardProfileManager", "Dung lượng trống thấp khi nhập ${partition.partitionName}")
            }
            copyUriToFile(uri, tempFile, GuardSafety.MAX_IMPORT_BYTES)
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return Result.failure(IllegalArgumentException("File đã chọn rỗng hoặc không thể đọc."))
            }
            if (RootUtils.isAndroidSparseImage(tempFile)) {
                tempFile.delete()
                return Result.failure(
                    IllegalArgumentException(
                        "File '$displayName' là Android Sparse Image (0x3AFF26ED). " +
                            "Vui lòng chọn file raw .img hợp lệ cho lệnh dd."
                    )
                )
            }
            GuardSafety.imageMagicError(partition.partitionName, tempFile)?.let { magicError ->
                tempFile.delete()
                return Result.failure(IllegalArgumentException(magicError))
            }

            val sha256 = RootUtils.computeFileSha256(tempFile)
            replacePreservingPrevious(tempFile, targetFile)

            val meta = PartitionFileMeta(
                partitionName = partition.partitionName,
                fileName = displayName,
                filePath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                sha256 = sha256,
                source = "Đã nhập thủ công",
                device = Build.DEVICE ?: "unknown",
                timestampMillis = System.currentTimeMillis()
            )
            saveMeta(partition, meta)
            Result.success(meta)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }

    fun stageManualFlashUri(uri: Uri): Result<StagedManualFile> {
        val displayName = resolveDisplayName(uri) ?: "selected.img"
        return try {
            copyUriToFile(uri, manualCacheFile, GuardSafety.MAX_IMPORT_BYTES)
            if (!manualCacheFile.exists() || manualCacheFile.length() < 4096L) {
                manualCacheFile.delete()
                return Result.failure(IllegalArgumentException("File đã chọn rỗng/quá nhỏ hoặc không thể đọc."))
            }
            if (RootUtils.isAndroidSparseImage(manualCacheFile)) {
                manualCacheFile.delete()
                return Result.failure(
                    IllegalArgumentException(
                        "File '$displayName' là Android Sparse Image (0x3AFF26ED). " +
                            "Không thể flash trực tiếp bằng dd!"
                    )
                )
            }
            val sha256 = RootUtils.computeFileSha256(manualCacheFile)
            Result.success(
                StagedManualFile(
                    filePath = manualCacheFile.absolutePath,
                    fileName = displayName,
                    sizeBytes = manualCacheFile.length(),
                    sha256 = sha256
                )
            )
        } catch (e: Exception) {
            manualCacheFile.delete()
            Result.failure(e)
        }
    }

    fun importFromLatestSdcardBackup(): Result<Pair<String, Map<GuardPartition, PartitionFileMeta>>> {
        val latestDir = RootUtils.findLatestBackupDirWithOtaImages()
            ?: return Result.failure(
                IllegalStateException("Không tìm thấy bản Backup nào trong /sdcard/OnePlus Guard/Backup/")
            )

        val folderName = latestDir.substringAfterLast('/')

        // Backup dở/hỏng không được nạp để flash: bắt buộc sha256sums.txt và
        // từng file nạp phải khớp hash đã ghi lúc backup.
        val sumsText = RootUtils.readRootTextFile("$latestDir/sha256sums.txt")
            ?: return Result.failure(
                IllegalStateException(
                    "Bản Backup '$folderName' thiếu sha256sums.txt — không xác minh được tính toàn vẹn, không nạp để flash."
                )
            )
        val expectedSums = sumsText.lines().mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && Regex("^[0-9a-fA-F]{64}$").matches(parts[0])) {
                parts[1].trim().removePrefix("*").substringAfterLast('/') to parts[0].lowercase()
            } else {
                null
            }
        }.toMap()
        if (expectedSums.isEmpty()) {
            return Result.failure(
                IllegalStateException("sha256sums.txt của Backup '$folderName' không đọc được — không nạp để flash.")
            )
        }

        val imported = mutableMapOf<GuardPartition, PartitionFileMeta>()
        val rejected = mutableListOf<String>()

        for (part in GuardPartition.entries) {
            val expectedSha = expectedSums[part.defaultFileName]
            if (expectedSha == null) {
                rejected.add(part.defaultFileName)
                continue
            }
            val srcPath = "$latestDir/${part.defaultFileName}"
            val tempFile = File(profileDir, "${part.partitionName}.tmp")
            val targetFile = getProfileImageFile(part)

            if (!RootUtils.copyRootFileToAppPrivate(srcPath, tempFile)) {
                tempFile.delete()
                rejected.add(part.defaultFileName)
                continue
            }
            if (RootUtils.isAndroidSparseImage(tempFile) ||
                GuardSafety.imageMagicError(part.partitionName, tempFile) != null
            ) {
                tempFile.delete()
                rejected.add(part.defaultFileName)
                continue
            }

            val sha256 = RootUtils.computeFileSha256(tempFile)
            if (sha256 != expectedSha) {
                tempFile.delete()
                rejected.add(part.defaultFileName)
                continue
            }
            replacePreservingPrevious(tempFile, targetFile)

            val meta = PartitionFileMeta(
                partitionName = part.partitionName,
                fileName = part.defaultFileName,
                filePath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                sha256 = sha256,
                source = "Backup: $folderName",
                device = Build.DEVICE ?: "unknown",
                timestampMillis = System.currentTimeMillis()
            )
            saveMeta(part, meta)
            imported[part] = meta
        }

        return if (imported.isEmpty()) {
            Result.failure(
                IllegalStateException(
                    "Bản Backup '$folderName' không có file nào khớp sha256sums.txt " +
                        "(bị loại: ${rejected.joinToString(", ").ifBlank { "không rõ" }}). Không nạp để flash."
                )
            )
        } else {
            Result.success(folderName to imported)
        }
    }

    fun cleanupManualCache() {
        if (manualCacheFile.exists()) {
            manualCacheFile.delete()
        }
    }

    private fun copyUriToFile(uri: Uri, dest: File, maxBytes: Long) {
        dest.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    require(total <= maxBytes) {
                        "File quá lớn (${total} bytes, trần ${maxBytes} bytes) — không phải ảnh phân vùng flash tay hợp lệ."
                    }
                    output.write(buf, 0, read)
                }
                output.flush()
            }
        } ?: throw IllegalStateException("Không thể mở luồng đọc từ tệp đã chọn.")
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun writeAllMeta(map: Map<GuardPartition, PartitionFileMeta>) {
        val root = JSONObject()
        map.forEach { (partition, meta) ->
            val obj = JSONObject().apply {
                put("partitionName", meta.partitionName)
                put("fileName", meta.fileName)
                put("filePath", meta.filePath)
                put("sizeBytes", meta.sizeBytes)
                put("sha256", meta.sha256)
                put("source", meta.source)
                put("device", meta.device)
                put("timestampMillis", meta.timestampMillis)
            }
            root.put(partition.partitionName, obj)
        }
        val temp = File(profileDir, ".profile_meta.tmp-${System.nanoTime()}")
        try {
            FileOutputStream(temp).use { stream ->
                stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
                stream.flush()
                stream.fd.sync()
            }
            replacePreservingPrevious(temp, metaFile)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    /**
     * Replace a file without deleting the previous good copy first.
     * If installing the staged file fails, restore the old file.
     */
    private fun replacePreservingPrevious(staged: File, target: File) {
        if (!staged.isFile || staged.length() <= 0L) {
            throw IOException("File tạm không hợp lệ: ${staged.name}")
        }
        val backup = File(target.parentFile, ".${target.name}.previous-${System.nanoTime()}")
        val hadTarget = target.exists()
        if (hadTarget && !target.renameTo(backup)) {
            throw IOException("Không thể giữ bản cũ của ${target.name}")
        }
        if (!staged.renameTo(target)) {
            val restored = !hadTarget || backup.renameTo(target)
            if (!restored) {
                throw IOException("Không cài được file mới; bản cũ vẫn được giữ tại ${backup.name}")
            }
            throw IOException("Không thể cài file mới ${target.name}; đã khôi phục bản cũ")
        }
        if (hadTarget && backup.exists() && !backup.delete()) {
            android.util.Log.w("GuardProfileManager", "Không xoá được file dự phòng ${backup.name}")
        }
    }
}

