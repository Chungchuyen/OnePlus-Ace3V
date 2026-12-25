package com.quicktoolbox.kt.guard.ota.resume

import android.content.Context
import org.json.JSONObject
import java.io.File

data class ExtractionState(
    val partitionName: String,
    val lastCompletedOpIndex: Int,
    val bytesWritten: Long,
    val totalBytes: Long
) {
    val progressPercent: Int get() =
        if (totalBytes > 0) ((bytesWritten * 100) / totalBytes).toInt() else 0

    val formattedProgress: String get() = "$progressPercent% (${formatBytes(bytesWritten)} / ${formatBytes(totalBytes)})"

    private fun formatBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576L     -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L          -> "%.1f KB".format(bytes / 1024.0)
        else                    -> "$bytes B"
    }
}

class ExtractionStateStore(context: Context) {

    private val dir = File(context.filesDir, "ota_state").also { it.mkdirs() }

    /** Chỉ tên phân vùng hợp lệ mới thành tên file (chống path traversal). */
    private fun stateFile(partitionName: String): File? {
        if (!Regex("^[a-zA-Z0-9_]+$").matches(partitionName)) return null
        val file = File(dir, "$partitionName.json").canonicalFile
        return if (file.parentFile?.path == dir.canonicalFile.path) file else null
    }

    fun save(state: ExtractionState) {
        try {
            val file = stateFile(state.partitionName) ?: return
            val obj = JSONObject().apply {
                put("partitionName", state.partitionName)
                put("lastCompletedOpIndex", state.lastCompletedOpIndex)
                put("bytesWritten", state.bytesWritten)
                put("totalBytes", state.totalBytes)
            }
            file.writeText(obj.toString())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun load(partitionName: String): ExtractionState? {
        val file = stateFile(partitionName) ?: return null
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            ExtractionState(
                partitionName = obj.getString("partitionName"),
                lastCompletedOpIndex = obj.getInt("lastCompletedOpIndex"),
                bytesWritten = obj.getLong("bytesWritten"),
                totalBytes = obj.getLong("totalBytes")
            )
        }.getOrNull()
    }

    fun clear(partitionName: String) {
        stateFile(partitionName)?.delete()
    }

    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun hasSavedState(partitionName: String): Boolean =
        stateFile(partitionName)?.exists() == true
}
