package com.quicktoolbox.kt

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Cập nhật scripts mà không build lại APK (giao diện Compose đóng gói trong APK).
 * File zip chỉ được chứa thư mục `scripts/` (scripts/tb.sh, scripts/module.prop).
 * Giải nén vào filesDir/update, scripts chép đè khi cài vào /data/adb/quick_toolbox_app.
 */
object UpdateManager {
    private const val MAX_TOTAL = 60L * 1024 * 1024

    class Result(val ok: Boolean, val msg: String)

    fun dir(ctx: Context) = File(ctx.filesDir, "update")
    fun scripts(ctx: Context) = File(dir(ctx), "scripts")

    private fun rawStamp(ctx: Context): String =
        File(dir(ctx), ".stamp").takeIf { it.isFile }?.readText()?.trim() ?: ""

    private fun propValue(base: File, key: String): String? =
        File(base, "module.prop").takeIf { it.isFile }?.readLines()
            ?.firstOrNull { it.startsWith("$key=") }?.removePrefix("$key=")?.trim()

    /**
     * Bản cập nhật đã nhập có versionCode NHỎ HƠN APK hiện tại thì coi như hết hạn:
     * sau khi cài APK mới, scripts cũ (vd v1.7.7) không được đè lên bản đóng
     * gói mới nữa — đó là lý do nhãn version ở đầu app không tăng dù đã cài bản mới.
     * Bản cập nhật bằng versionCode với APK (xem trước cùng bản) vẫn dùng bình thường.
     */
    fun isStale(ctx: Context): Boolean {
        if (rawStamp(ctx).isEmpty()) return false
        val vc = propValue(scripts(ctx), "versionCode")?.toIntOrNull() ?: return false
        return vc < BuildConfig.VERSION_CODE
    }

    /** Dấu nhận biết bản cập nhật đang dùng (rỗng nếu dùng bản gốc hoặc bản cũ đã hết hạn). */
    fun stamp(ctx: Context): String = if (isStale(ctx)) "" else rawStamp(ctx)

    fun info(ctx: Context): String {
        if (rawStamp(ctx).isEmpty()) return "Đang dùng bản đóng gói sẵn trong app"
        val v = propValue(scripts(ctx), "version")
        if (isStale(ctx)) return "Bản cập nhật cũ" + (if (v != null) " ($v)" else "") +
            " đã hết hạn vì app đã mới hơn (${BuildConfig.VERSION_NAME}) — đang dùng bản đóng gói sẵn"
        return "Đang dùng bản cập nhật" + (if (v != null) " ($v)" else "")
    }

    fun reset(ctx: Context) { dir(ctx).deleteRecursively() }

    fun import(ctx: Context, uri: Uri): Result {
        val tmp = File(ctx.filesDir, "update_new")
        tmp.deleteRecursively(); tmp.mkdirs()
        val root = tmp.canonicalPath + File.separator
        var total = 0L; var files = 0; var scr = false
        try {
            val ins = ctx.contentResolver.openInputStream(uri) ?: return Result(false, "Không mở được file")
            ZipInputStream(ins).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val name = e.name.removePrefix("./").replace('\\', '/')
                    if (e.isDirectory) continue
                    val top = name.substringBefore('/')
                    if (top != "scripts") continue
                    val out = File(tmp, name)
                    if (!out.canonicalPath.startsWith(root)) return Result(false, "File zip không hợp lệ (đường dẫn lạ)")
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o ->
                        val buf = ByteArray(16384)
                        while (true) {
                            val n = zin.read(buf); if (n < 0) break
                            total += n
                            if (total > MAX_TOTAL) return Result(false, "File zip quá lớn")
                            o.write(buf, 0, n)
                        }
                    }
                    files++
                    scr = true
                }
            }
        } catch (e: Exception) {
            tmp.deleteRecursively()
            return Result(false, "Không đọc được file zip: " + (e.message ?: ""))
        }
        if (files == 0) {
            tmp.deleteRecursively()
            return Result(false, "Zip không có thư mục scripts/")
        }
        // Không cho nhập lại zip cập nhật cũ hơn APK (sẽ kéo nhãn version/scripts lùi lại).
        val vc = propValue(File(tmp, "scripts"), "versionCode")?.toIntOrNull()
        if (vc != null && vc < BuildConfig.VERSION_CODE) {
            tmp.deleteRecursively()
            return Result(false, "Zip cập nhật cũ hơn app hiện tại (${BuildConfig.VERSION_NAME}), không nhập")
        }
        File(tmp, ".stamp").writeText(System.currentTimeMillis().toString())
        dir(ctx).deleteRecursively()
        if (!tmp.renameTo(dir(ctx))) { tmp.deleteRecursively(); return Result(false, "Không lưu được bản cập nhật") }
        return Result(true, "Đã nhập $files file (scripts)")
    }
}
