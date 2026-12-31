package com.quicktoolbox.kt

import android.content.Context
import android.os.SystemClock

/**
 * Cờ "đang chờ khởi động lại" cho các nhóm cấu hình remote vừa nhập.
 *
 * Bối cảnh: hook LSPosed trong app đích (SystemUI, Cài đặt...) chỉ đọc cấu
 * hình lúc tiến trình đó khởi động, nên giá trị vừa nhập qua
 * [ConfigBackup.import] đã đúng trong database LSPosed nhưng chưa có tác
 * dụng cho tới khi khởi động lại máy. Cờ này để UI hiện đúng giá trị vừa
 * nhập nhưng xám đi + báo cần khởi động lại, thay vì hiện tắt như trước.
 *
 * - Đặt sau mỗi lần nhập thành công một nhóm remote (xem [ConfigBackup]).
 * - Chỉ hết khi khởi động lại máy thật. [BootReceiver] xoá lúc
 *   BOOT_COMPLETED, đồng thời mỗi cờ lưu mốc boot lúc đặt và tự hết hạn
 *   khi mốc boot hiện tại đã khác (máy đã reboot) — tiến trình app khởi
 *   động sớm sau reboot đọc cờ vào bộ nhớ trước khi receiver chạy cũng
 *   không còn xám oan, không phải thoát hẳn app mở lại. Mở lại app hay
 *   buộc dừng app trong cùng một lần boot không xoá — hook trong app
 *   đích vẫn chưa đọc lại cấu hình mới.
 * - Lưu trong SharedPreferences riêng của app (không nằm trong file sao
 *   lưu, không đồng bộ lên đâu).
 */
object PendingReboot {
    private const val PREFS_NAME = "pending_reboot"

    fun mark(ctx: Context, groups: Collection<String>) {
        if (groups.isEmpty()) return
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val e = prefs.edit()
        val bootEpoch = bootEpochMillis()
        for (group in groups) e.putLong(group, bootEpoch)
        e.commit()
    }

    fun clearAll(ctx: Context) {
        ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    fun isPending(ctx: Context, group: String): Boolean {
        val prefs = ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(group)) return false
        val markedBootEpoch = prefs.getLong(group, 0L)
        if (isExpired(markedBootEpoch, bootEpochMillis())) {
            prefs.edit().remove(group).commit()
            return false
        }
        return true
    }

    fun pendingGroups(ctx: Context): Set<String> {
        val prefs = ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val bootEpoch = bootEpochMillis()
        val expired = prefs.all.entries
            .filter { (_, v) -> v !is Long || isExpired(v, bootEpoch) }
            .map { it.key }
        if (expired.isNotEmpty()) {
            val e = prefs.edit()
            expired.forEach { e.remove(it) }
            e.commit()
        }
        return prefs.all.keys.toSet()
    }

    /** Mốc thời gian máy boot (epoch millis), suy từ đồng hồ tường trừ uptime. */
    internal fun bootEpochMillis(
        wallMillis: Long = System.currentTimeMillis(),
        elapsedMillis: Long = SystemClock.elapsedRealtime(),
    ): Long = wallMillis - elapsedMillis

    /**
     * Cờ đặt ở lần boot trước đã hết hạn. Giá trị cũ (trước v1.8.9) là thời
     * điểm nhập theo đồng hồ tường: vẫn nhỏ hơn mốc boot của lần boot sau
     * nên cùng một phép so dùng được cho cả hai định dạng. Dung sai 5 phút
     * cho đồng hồ hệ thống chỉnh giờ (NTP) làm mốc boot suy ra lệch nhẹ
     * trong cùng một lần boot.
     */
    internal fun isExpired(markedBootEpoch: Long, currentBootEpoch: Long): Boolean =
        markedBootEpoch < currentBootEpoch - BOOT_EPOCH_TOLERANCE_MS

    private const val BOOT_EPOCH_TOLERANCE_MS = 5 * 60 * 1000L
}
