package com.quicktoolbox.kt

import android.content.Context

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
 * - Chỉ xoá khi khởi động lại máy thật ([BootReceiver] xoá lúc
 *   BOOT_COMPLETED). Mở lại app hay buộc dừng app không xoá — hook trong
 *   app đích vẫn chưa đọc lại cấu hình mới.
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
        val now = System.currentTimeMillis()
        for (group in groups) e.putLong(group, now)
        e.commit()
    }

    fun clearAll(ctx: Context) {
        ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    fun isPending(ctx: Context, group: String): Boolean =
        ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains(group)

    fun pendingGroups(ctx: Context): Set<String> =
        ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .all.keys.toSet()
}
