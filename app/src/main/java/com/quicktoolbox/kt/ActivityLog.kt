package com.quicktoolbox.kt

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Nhật ký hoạt động toàn app (thẻ ở Tổng quan): CHỈ ghi hoạt động quan
 * trọng — kết quả thao tác làm thay đổi hệ thống/dữ liệu (bật/tắt chặn
 * mạng, backup/khôi phục/xoá bản sao lưu, flash/trích xuất phân vùng,
 * tải xuống xong/lỗi, xuất/nhập cấu hình, cập nhật, nguồn, dọn cache…)
 * và lỗi của các thao tác đó. Không ghi việc vặt: mở màn hình, làm mới,
 * sao chép/xoá chính nhật ký, đọc trạng thái, đo tốc độ/ping, công tắc
 * hiển thị (chạm/con trỏ), từng file/từng quyền khi sao lưu.
 *
 * Bốn nguồn giữ nguyên như trước: "ui" Ứng dụng (gồm mọi module ghi qua
 * [record]: Guard, Tải xuống, Cấu hình, Bảo trì…), "fw" Chặn mạng,
 * "bk" Backup root, "ab" Sao lưu app. Ba nguồn hệ thống vẫn do script
 * ghi file log riêng; khi hiển thị, [normalizeSystemLine] lọc bỏ dòng
 * chi tiết/spam và đổi sang tiếng Việt có dấu, chỉ giữ bắt đầu/kết
 * quả/lỗi/cảnh báo quan trọng.
 *
 * Chống spam + giới hạn dung lượng cho phần lưu trong app:
 *  - tối đa [MAX_ROWS] dòng, tối đa khoảng [MAX_BYTES] byte, giữ
 *    [RETAIN_DAYS] ngày, mỗi dòng tối đa [MAX_MSG_CHARS] ký tự;
 *  - dòng giống hệt dòng cuối trong [MERGE_WINDOW_MS] được gộp thành
 *    một dòng kèm số lần lặp (hiện "×N"), không nhân bản;
 *  - [record] tự bỏ qua thông điệp vặt đã biết (sao chép log, log
 *    trống, xoá log…) kể cả khi nơi gọi lỡ ghi, và [read] lọc luôn các
 *    dòng vặt của bản cũ còn lưu.
 *
 * Lưu SharedPreferences "qt_log"/"logs" như trước (tương thích dữ liệu
 * cũ: dòng cũ không có nguồn/số lần lặp được hiểu là "ui"/1).
 * Không chạy nền: chỉ ghi khi có thao tác thật.
 */
object ActivityLog {

    const val SRC_APP = "ui"
    const val SRC_NETWORK = "fw"
    const val SRC_ROOT_BACKUP = "bk"
    const val SRC_APP_BACKUP = "ab"

    /** Nhãn nguồn tiếng Việt, đúng thứ tự chip lọc ở Tổng quan. */
    val LABELS: Map<String, String> = linkedMapOf(
        SRC_APP to "Ứng dụng",
        SRC_NETWORK to "Chặn mạng",
        SRC_ROOT_BACKUP to "Backup root",
        SRC_APP_BACKUP to "Sao lưu app"
    )

    const val MAX_ROWS = 200
    const val MAX_BYTES = 64 * 1024
    const val MAX_MSG_CHARS = 180
    const val RETAIN_DAYS = 30
    const val MERGE_WINDOW_MS = 10 * 60 * 1000L

    private const val PREFS = "qt_log"
    private const val KEY = "logs"

    data class Row(
        val timeMs: Long,
        val timeText: String,
        val source: String,
        val message: String,
        val error: Boolean,
        val count: Int = 1
    ) {
        /** Nội dung hiện/sao chép: kèm "×N" khi dòng đã gộp nhiều lần lặp. */
        val displayMessage: String
            get() = if (count > 1) "$message (×$count)" else message
    }

    private val lock = Any()
    @Volatile private var appContext: Context? = null

    /** Gọi một lần ở Application để nơi không có Context (tb(), ô nhanh) ghi được. */
    fun init(ctx: Context) {
        appContext = ctx.applicationContext
    }

    /**
     * Ghi một hoạt động quan trọng. [source] là một trong SRC_* (giá trị
     * lạ đưa về SRC_APP). Thông điệp vặt/trống bị bỏ qua, dòng lặp gần
     * nhau được gộp. Không ném lỗi ra nơi gọi.
     */
    fun record(ctx: Context, source: String, message: String, error: Boolean = false) {
        val msg = cleanMessage(message) ?: return
        if (isTrivial(msg)) return
        val src = if (LABELS.containsKey(source)) source else SRC_APP
        synchronized(lock) {
            runCatching {
                val now = System.currentTimeMillis()
                val rows = readRows(ctx).toMutableList()
                val last = rows.lastOrNull()
                if (last != null && last.source == src && last.message == msg &&
                    last.error == error && now - last.timeMs in 0..MERGE_WINDOW_MS
                ) {
                    rows[rows.lastIndex] = last.copy(
                        timeMs = now,
                        timeText = timeText(now),
                        count = last.count + 1
                    )
                } else {
                    rows.add(Row(now, timeText(now), src, msg, error))
                }
                writeRows(ctx, prune(rows, now))
            }
        }
    }

    /** Bản không cần Context (dùng context đã [init]); chưa init thì bỏ qua. */
    fun record(source: String, message: String, error: Boolean = false) {
        val ctx = appContext ?: return
        record(ctx, source, message, error)
    }

    /** Dòng đã lưu trong app, cũ → mới; đã lọc dòng vặt của bản cũ. */
    fun read(ctx: Context): List<Row> = synchronized(lock) {
        prune(readRows(ctx).filter { !isTrivial(it.message) }, System.currentTimeMillis())
    }

    /** Xoá dòng đã lưu trong app của một nguồn; [source] null = cả bốn nguồn. */
    fun clear(ctx: Context, source: String?) {
        synchronized(lock) {
            runCatching {
                if (source == null) {
                    prefs(ctx).edit().remove(KEY).apply()
                } else {
                    writeRows(ctx, readRows(ctx).filter { it.source != source })
                }
            }
        }
    }

    /**
     * Lọc + Việt hoá một dòng log hệ thống (fw/bk/ab) từ script.
     * Trả null nếu dòng chỉ là chi tiết kỹ thuật/spam (thông tin backend,
     * từng file/từng quyền, lỗi tar thô, thông báo notify…); ngược lại
     * trả dòng đã rút gọn tiếng Việt kèm cờ lỗi. Chuỗi gốc trong file
     * log không đổi (nơi khác còn phân tích tiến độ backup theo chuỗi cũ).
     */
    fun normalizeSystemLine(source: String, raw: String): Row? {
        val line = raw.trim()
        if (line.isEmpty()) return null
        val normalized = when (source) {
            SRC_NETWORK -> normalizeNetwork(line)
            SRC_ROOT_BACKUP -> normalizeRootBackup(line)
            SRC_APP_BACKUP -> normalizeAppBackup(line)
            else -> null
        } ?: return null
        val msg = cleanMessage(normalized.first) ?: return null
        return Row(0L, "", source, msg, normalized.second)
    }

    // ---------- Chuẩn hoá từng nguồn hệ thống ----------

    private fun normalizeNetwork(line: String): Pair<String, Boolean>? {
        // Chi tiết kỹ thuật/hướng dẫn dài: không phải hoạt động quan trọng.
        if (line.startsWith("[INFO]")) return null
        if (line.startsWith("[BOOT] Thử lại")) return null
        if (line.contains("CONFIG_") || line.contains("zcat /proc/config.gz")) return null
        if (line.startsWith("Kernel có thể")) return null

        var err = false
        var msg = line
        when {
            msg.startsWith("[LỖI]") -> { err = true; msg = "Lỗi: " + msg.removePrefix("[LỖI]").trim() }
            msg.startsWith("[CẢNH BÁO]") -> msg = "Cảnh báo: " + msg.removePrefix("[CẢNH BÁO]").trim()
            msg.startsWith("[BOOT]") -> msg = "Khởi động: " + msg.removePrefix("[BOOT]").trim()
            msg.startsWith("[OK]") -> msg = msg.removePrefix("[OK]").trim()
        }
        // Rút gọn thuật ngữ kỹ thuật, gộp lỗi từng UID thành một dòng chung
        // (dòng giống nhau liên tiếp sẽ được nơi hiển thị gộp ×N).
        msg = msg.replace(Regex("không thêm được rule cho UID \\d+"), "không thêm được rule cho một ứng dụng")
        msg = msg.replace(Regex("Bỏ qua (\\d+) UID < \\d+ \\(UID hệ thống, chặn sẽ làm hỏng máy\\)"),
            "Đã bỏ qua $1 ứng dụng hệ thống (chặn sẽ làm hỏng máy)")
        msg = msg.replace(Regex("đã chặn (\\d+) UID \\(chain [^)]*\\)"), "Đã chặn mạng $1 ứng dụng")
        msg = msg.replace(Regex("cmd connectivity: đã chặn (\\d+) package \\([^)]*\\)"),
            "Đã chặn mạng $1 ứng dụng (Wi-Fi + dữ liệu di động)")
        msg = msg.replace(Regex("^(Lỗi: )?cmd: không chặn được "), "Lỗi: không chặn mạng được ")
        msg = msg.replace(Regex("^(Lỗi: )?iptables: "), "$1IPv4: ")
        msg = msg.replace(Regex("^(Lỗi: )?ip6tables: "), "$1IPv6: ")
        msg = msg.replace("không flush được chain ANB_OUT", "không xoá được rule chặn mạng cũ")
        msg = msg.replace("không gắn chain vào OUTPUT", "không gắn được rule chặn mạng")
        msg = msg.replace("Đã gỡ toàn bộ rule (cấu hình UID được giữ nguyên)",
            "Đã tắt chặn mạng (danh sách ứng dụng được giữ nguyên)")
        msg = msg.replace(Regex("Đã cập nhật cấu hình từ trạng thái hệ thống: (\\d+) UID"),
            "Đã đồng bộ danh sách chặn mạng: $1 ứng dụng")
        msg = msg.replace("IPv6 KHÔNG được chặn (thiếu ip6tables và không có cmd connectivity)",
            "Cảnh báo: chưa chặn được IPv6")
        msg = msg.replace("Không có backend nào dùng được.", "Không có cách nào chặn mạng dùng được trên máy này")
        if (!err && (msg.contains("LỖI") || msg.contains("thất bại"))) err = true
        return msg to err
    }

    private fun normalizeRootBackup(line: String): Pair<String, Boolean>? {
        return when {
            line.startsWith("=== Bat dau backup") ->
                "Bắt đầu backup module root" to false
            line.startsWith("=== Xong") -> {
                val size = Regex("\\(([^)]+)\\)").find(line)?.groupValues?.get(1).orEmpty()
                ("Backup module root xong" + if (size.isNotEmpty()) " ($size)" else "") to false
            }
            line.startsWith("LOI khi nen adb_root") ->
                "Lỗi nén dữ liệu root (cấu hình LSPosed, script khởi động)" to true
            line.startsWith("LOI khi nen") ->
                "Lỗi nén file backup module root, đã giữ lại thư mục tạm" to true
            line.startsWith("Xoa ban cu:") ->
                "Đã xoá bản backup module root cũ " + line.substringAfterLast('/').trim() to false
            line.contains("LOI") -> "Lỗi backup module root" to true
            // OK từng phần, số module, notify, lỗi tar thô: chi tiết, bỏ qua.
            else -> null
        }
    }

    private fun normalizeAppBackup(line: String): Pair<String, Boolean>? {
        val pkg = { s: String -> s.trim().split(" ").firstOrNull().orEmpty() }
        return when {
            line.startsWith("=== BACKUP ") ->
                "Bắt đầu sao lưu " + pkg(line.removePrefix("=== BACKUP ")) to false
            line.startsWith("=== RESTORE ") ->
                "Bắt đầu khôi phục " + pkg(line.removePrefix("=== RESTORE ")) to false
            line.startsWith("OK backup ") ->
                "Sao lưu xong " + pkg(line.removePrefix("OK backup ")) to false
            line.startsWith("OK restore ") ->
                "Khôi phục xong " + pkg(line.removePrefix("OK restore ")) to false
            line.startsWith("backup một phần ") ->
                "Sao lưu một phần " + line.removePrefix("backup một phần ").trim() to true
            line.startsWith("không cấp được ") -> {
                // Từng quyền một dòng: gộp thành một dòng chung cho ứng dụng.
                val p = line.substringAfter(" cho ").trim()
                "Không cấp lại được một số quyền cho $p" to false
            }
            line.startsWith("install-") ->
                "Lỗi cài APK khi khôi phục ứng dụng" to true
            line.startsWith("LỖI") || line.startsWith("CẢNH BÁO") -> {
                val err = line.startsWith("LỖI")
                // Bỏ đường dẫn dài, chỉ giữ tên file/gói cho dễ đọc.
                val short = line.replace(Regex("(/[A-Za-z0-9._-]+)+/"), "")
                short to err
            }
            line.startsWith("archive hỏng:") ->
                "Bản sao lưu hỏng, đã huỷ khôi phục (dữ liệu hiện tại giữ nguyên)" to true
            // Số quyền, từng file + dung lượng, ns/media0, cài APK từng bước,
            // lỗi tar/chown thô: chi tiết kỹ thuật, bỏ qua.
            else -> null
        }
    }

    // ---------- Lưu trữ ----------

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readRows(ctx: Context): List<Row> {
        val raw = prefs(ctx).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.optJSONObject(i)
                val src = o?.optString("s").orEmpty()
                Row(
                    timeMs = o?.optLong("d") ?: 0L,
                    timeText = o?.optString("t").orEmpty(),
                    source = if (LABELS.containsKey(src)) src else SRC_APP,
                    message = o?.optString("m").orEmpty(),
                    error = (o?.optInt("e") ?: 0) != 0,
                    count = (o?.optInt("n") ?: 1).coerceAtLeast(1)
                )
            }.filter { it.message.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun writeRows(ctx: Context, rows: List<Row>) {
        val arr = JSONArray()
        rows.forEach { r ->
            arr.put(
                JSONObject()
                    .put("t", r.timeText)
                    .put("d", r.timeMs)
                    .put("s", r.source)
                    .put("m", r.message)
                    .put("e", if (r.error) 1 else 0)
                    .put("n", r.count)
            )
        }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    /** Giới hạn số dòng/dung lượng/thời gian giữ; bỏ dòng cũ nhất trước. */
    private fun prune(rows: List<Row>, now: Long): List<Row> {
        val cutoff = now - RETAIN_DAYS * 24L * 60L * 60L * 1000L
        val kept = rows.filter { it.timeMs == 0L || it.timeMs >= cutoff }.toMutableList()
        while (kept.size > MAX_ROWS) kept.removeAt(0)
        var bytes = kept.sumOf { it.message.length * 2 + 64 }
        while (kept.size > 1 && bytes > MAX_BYTES) {
            bytes -= kept[0].message.length * 2 + 64
            kept.removeAt(0)
        }
        return kept
    }

    private fun timeText(now: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(now))

    /** Một dòng, gọn khoảng trắng, cắt ngắn; null nếu trống. */
    private fun cleanMessage(message: String): String? {
        val oneLine = message.replace(Regex("\\s+"), " ").trim()
        if (oneLine.isEmpty()) return null
        return if (oneLine.length > MAX_MSG_CHARS) {
            oneLine.take(MAX_MSG_CHARS - 1).trimEnd() + "…"
        } else oneLine
    }

    /** Việc vặt không bao giờ vào nhật ký, kể cả dòng cũ đã lưu. */
    private fun isTrivial(msg: String): Boolean {
        val m = msg.trim()
        return m == "Log trống" ||
            m.startsWith("Đã sao chép log") ||
            m.startsWith("Không sao chép được") ||
            m.startsWith("Xoá log") || m.startsWith("Xóa log") ||
            m.startsWith("Đã làm mới") ||
            m.startsWith("Đang chạy") || m.startsWith("Đang thực hiện")
    }
}
