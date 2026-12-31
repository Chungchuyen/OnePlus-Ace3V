package com.quicktoolbox.kt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Chạy MỘT lần sau khi khởi động rồi thoát; chỉ làm gì đó khi người dùng đã bật cờ trong app (xem ScriptInstaller.bootCmd). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Máy vừa khởi động lại: mọi hook đã đọc lại cấu hình mới nên các
        // công tắc "đang chờ khởi động lại" hết xám (xem PendingReboot).
        // Xoá ở đây, trước khi chạy boot.sh — app có thể chưa mở sau boot
        // nên không dựa vào XposedBridgeState.init() để xoá.
        runCatching { PendingReboot.clearAll(context) }
        val pending = goAsync()
        Thread {
            try { RootShell.run(ScriptInstaller.bootCmd(), 15000) } finally { pending.finish() }
        }.start()
    }
}
