package com.quicktoolbox.kt

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.rainview.colortweaks.config.XposedBridgeState

/**
 * Xuất log chẩn đoán (nút "Xuất log chẩn đoán" ở màn Cài đặt, cạnh
 * "Xuất cấu hình"): gom 7 mục vào MỘT file .txt trong /sdcard/Download
 * rồi mở share sheet. Chạy được ngay, không cần khởi động lại, không xin
 * thêm quyền — đọc file/log hệ thống qua root đã có sẵn
 * ([RootShell]), phần trong app đọc trực tiếp.
 *
 * Mọi phần đều bọc try/catch riêng: lỗi một phần không làm hỏng cả file;
 * phần nào không có thì ghi "(chưa có log)" như tb.sh đã làm, không crash.
 * Log của LSPosed KHÔNG có mục riêng: không có đường dẫn file log LSPosed
 * nào được tham chiếu trong code/script của app (chỉ có /data/adb/lspd
 * và /data/adb/lspd/config để backup/khôi phục), nên chỉ lấy các dòng
 * LSPosed qua logcat ở mục 2 — không bịa đường dẫn.
 */
object DiagnosticsExporter {

    class Failure(message: String) : Exception(message)

    private const val MODULE_PKG = "com.oneplus.ace3v"
    private const val FW_LOG = "/data/adb/quick_toolbox/fw.log"
    private const val DEFAULT_BK_DEST = "/sdcard/Backup/RootBackup"
    private const val DEFAULT_AB_ROOT = "/sdcard/Backup/AppBackup"
    private const val DOWNLOAD_DIR = "/sdcard/Download"
    private const val NO_LOG = "(chưa có log)"

    /** Xuất file log, trả về file trong /sdcard/Download; lỗi thì ném [Failure]. */
    suspend fun export(context: Context): File = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val name = "OnePlusAce3V-log-$stamp.txt"
        val text = buildReport(app)
        // Ghi qua root: app (targetSdk 34) không có quyền ghi trực tiếp
        // vào thư mục Download chung; root đã dùng sẵn cho mọi log hệ thống.
        val tmp = File(File(app.cacheDir, "diag-logs"), name)
        runCatching {
            tmp.parentFile?.mkdirs()
            tmp.writeText(text, Charsets.UTF_8)
        }.onFailure { throw Failure("không ghi được file tạm: ${it.message}") }
        val dst = File(DOWNLOAD_DIR, name)
        val cp = RootShell.run(
            "mkdir -p '$DOWNLOAD_DIR' && cp -f '${tmp.absolutePath}' '${dst.absolutePath}'" +
                " && chmod 644 '${dst.absolutePath}'",
        )
        if (cp.code != 0) {
            throw Failure("không ghi được file vào thư mục Download (cần quyền root)")
        }
        val check = RootShell.run("test -f '${dst.absolutePath}'")
        if (check.code != 0) throw Failure("không thấy file vừa xuất trong thư mục Download")
        runCatching { tmp.delete() }
        dst
    }

    /** Mở share sheet cho file log, theo mẫu FcmFixApp.shareReport. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".reports", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Chia sẻ log chẩn đoán"))
    }

    private fun buildReport(app: Context): String {
        val sb = StringBuilder()
        sb.append("OnePlus Ace3V log chẩn đoán ")
            .append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            .append('\n')
        section(sb, "1. Thiết bị và app", ::collectHeader, app)
        section(sb, "2. logcat gần nhất (app + LSPosed, 2000 dòng cuối)", ::collectLogcat, app)
        section(sb, "3. fw.log — chặn mạng (150 dòng cuối)", ::collectFwLog, app)
        section(sb, "4. backup.log — sao lưu module root (150 dòng cuối)", ::collectBkLog, app)
        section(sb, "5. ab.log — sao lưu ứng dụng (150 dòng cuối)", ::collectAbLog, app)
        section(sb, "6. Nhật ký hoạt động trong app", ::collectActivityLog, app)
        section(sb, "7. Bản xuất cấu hình hiện tại", ::collectConfigExport, app)
        return sb.toString()
    }

    private fun section(sb: StringBuilder, title: String, collect: (Context) -> String, app: Context) {
        sb.append("\n== ").append(title).append('\n')
        sb.append(runCatching { collect(app) }.getOrElse { "(lỗi khi gom mục này: ${it.message})" })
        sb.append('\n')
    }

    // ---------- 1. Thiết bị và app (theo mẫu collect-report.sh của FCMfix) ----------

    private fun collectHeader(app: Context): String {
        val out = StringBuilder()
        // getprop qua root như collect-report.sh; root lỗi thì dùng Build.
        val props = runCatching {
            RootShell.run(
                "getprop ro.build.version.oplusrom.display; " +
                    "getprop ro.build.display.id; getprop ro.build.version.sdk",
            ).out.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
        val oplusRom = props.getOrNull(0).orEmpty()
        val display = props.getOrNull(1).orEmpty()
        val sdk = props.getOrNull(2).orEmpty().ifBlank { Build.VERSION.SDK_INT.toString() }
        out.append("model=").append(Build.MODEL).append('\n')
        if (display.isNotBlank()) out.append("display=").append(display).append('\n')
        if (oplusRom.isNotBlank()) out.append("oplusrom=").append(oplusRom).append('\n')
        out.append("sdk=").append(sdk).append('\n')
        // Phiên bản app: dumpsys như collect-report.sh; lỗi thì PackageManager.
        val dumpsys = runCatching {
            RootShell.run(
                "dumpsys package $MODULE_PKG | grep -E 'versionName|versionCode' | head -n 2",
            ).out.trim()
        }.getOrDefault("")
        if (dumpsys.isNotBlank()) {
            out.append(dumpsys).append('\n')
        } else {
            runCatching {
                val pi = app.packageManager.getPackageInfo(app.packageName, 0)
                out.append("versionName=").append(pi?.versionName ?: "?").append('\n')
                out.append("versionCode=").append(pi?.longVersionCode ?: 0L).append('\n')
            }
        }
        // Trạng thái module trong LSPosed, đúng cách AppHealth.check đã làm.
        val lsposed = runCatching {
            val state = XposedBridgeState
            state.init(app)
            state.awaitRemotePrefs(2500)
            val fw = state.hostFrameworkInfo
            if (state.service == null) {
                "LSPosed: chưa kết nối (module chưa bật hoặc chưa khởi động lại)"
            } else if (fw != null) {
                "LSPosed: đã kết nối ${fw.first} ${fw.second} (API ${fw.third})"
            } else {
                "LSPosed: đã kết nối"
            }
        }.getOrDefault("LSPosed: chưa kiểm tra được")
        out.append(lsposed).append('\n')
        return out.toString()
    }

    // ---------- 2. logcat qua root, lọc app + LSPosed, 2000 dòng cuối ----------

    private fun collectLogcat(@Suppress("UNUSED_PARAMETER") app: Context): String {
        // Lọc theo PID của app (pidof) + dòng nhắc tới LSPosed/Xposed/tên gói;
        // logcat --pid cũ không hỗ trợ thì nhánh grep vẫn lấy được dòng LSPosed.
        val cmd = "pids=\$(pidof $MODULE_PKG); args=\"\"; for p in \$pids; do " +
            "args=\"\$args --pid=\$p\"; done; { if [ -n \"\$pids\" ]; then " +
            "logcat -d -v threadtime \$args 2>/dev/null; fi; " +
            "logcat -d -v threadtime 2>/dev/null | " +
            "grep -iE 'lsposed|xposed|$MODULE_PKG'; } | tail -n 2000"
        val out = RootShell.run(cmd, 60_000L).out.trim()
        return out.ifBlank { NO_LOG }
    }

    // ---------- 3-5. Log file hệ thống (tail 150 dòng cuối) ----------

    private fun tailRootFile(path: String, lines: Int = 150): String {
        val out = runCatching {
            RootShell.run("tail -n $lines '$path' 2>/dev/null").out.trim()
        }.getOrDefault("")
        return out.ifBlank { NO_LOG }
    }

    private fun collectFwLog(@Suppress("UNUSED_PARAMETER") app: Context): String =
        // fw.sh:12 — LOG="$CONF_DIR/fw.log", CONF_DIR=/data/adb/quick_toolbox.
        tailRootFile(FW_LOG)

    private fun collectBkLog(@Suppress("UNUSED_PARAMETER") app: Context): String {
        // backup.sh:31 — LOG="$DEST/backup.log"; DEST lấy đúng chỗ app đọc
        // (tb.sh state → bk_dest, mặc định /sdcard/Backup/RootBackup).
        ScriptInstaller.awaitReady()
        val dest = runCatching {
            RootShell.run(ScriptInstaller.sh("tb.sh", "state")).out.lines()
                .firstOrNull { it.startsWith("bk_dest=") }
                ?.removePrefix("bk_dest=")?.trim()
                .takeIf { it != null && it.startsWith("/") }
        }.getOrNull() ?: DEFAULT_BK_DEST
        return tailRootFile("$dest/backup.log")
    }

    private fun collectAbLog(@Suppress("UNUSED_PARAMETER") app: Context): String {
        // tb.sh:678 — ABLOG="$AB_ROOT/ab.log"; thư mục gốc lấy đúng chỗ app
        // đọc (tb.sh ab root, mặc định /sdcard/Backup/AppBackup).
        ScriptInstaller.awaitReady()
        val root = runCatching {
            RootShell.run(ScriptInstaller.sh("tb.sh", "ab root")).out.trim()
                .takeIf { it.isNotBlank() && it.startsWith("/") }
        }.getOrNull() ?: DEFAULT_AB_ROOT
        return tailRootFile("$root/ab.log")
    }

    // ---------- 6. Nhật ký hoạt động trong app ----------

    private fun collectActivityLog(app: Context): String {
        // SharedPreferences "qt_log"/"logs" — xem ActivityLog.
        val rows = runCatching { ActivityLog.read(app) }.getOrDefault(emptyList())
        if (rows.isEmpty()) return NO_LOG
        return rows.joinToString("\n") { r ->
            val label = ActivityLog.LABELS[r.source] ?: r.source
            val err = if (r.error) " [LỖI]" else ""
            "${r.timeText} [$label]$err ${r.displayMessage}"
        }
    }

    // ---------- 7. Bản xuất cấu hình hiện tại ----------

    private fun collectConfigExport(app: Context): String {
        // Tái dùng ConfigBackup.export: gồm version, missingRemoteGroups,
        // missingRootFiles, trackedApps — đúng trạng thái lúc lỗi.
        val (name, json) = runCatching { ConfigBackup.export(app) }
            .getOrElse { return "(không xuất được cấu hình: ${it.message})" }
        return "file $name\n$json"
    }
}
