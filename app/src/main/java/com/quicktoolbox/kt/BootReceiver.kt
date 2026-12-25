package com.quicktoolbox.kt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Chạy MỘT lần sau khi khởi động rồi thoát; chỉ làm gì đó khi người dùng đã bật cờ trong app (xem ScriptInstaller.bootCmd). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        Thread {
            try { RootShell.run(ScriptInstaller.bootCmd(), 15000) } finally { pending.finish() }
        }.start()
    }
}
