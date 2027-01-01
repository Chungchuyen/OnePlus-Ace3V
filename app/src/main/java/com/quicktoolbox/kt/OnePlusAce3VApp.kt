package com.quicktoolbox.kt

import android.app.Application
import com.topjohnwu.superuser.Shell

/** Cấu hình libsu cho phần OnePlus Guard (phần lõi OnePlus Ace3V vẫn dùng RootShell `su -c`). */
class OnePlusAce3VApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Nhật ký hoạt động toàn app: chỉ giữ context để ghi sự kiện quan trọng.
        ActivityLog.init(this)
        // Tiến trình nhận SuperLyric riêng: không cấu hình shell/không cài bridge lời bài hát.
        if (Application.getProcessName() == "$packageName:superlyric") return
        Shell.enableVerboseLogging = BuildConfig.DEBUG
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(30)
        )
        // Lời bài hát Fluid Cloud (màn riêng cạnh Guard): đăng ký listener LSPosed qua hub.
        shop.terramoor.github.io.settings.ColorLyricBridge.install(this)
    }
}
