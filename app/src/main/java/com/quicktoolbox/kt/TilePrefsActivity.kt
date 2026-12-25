package com.quicktoolbox.kt

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/** Giữ (long-press) ô: DevTile mở Tùy chọn nhà phát triển, ô khác mở app. */
class TilePrefsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val cn = intent.getParcelableExtra<ComponentName>(Intent.EXTRA_COMPONENT_NAME)
        if (cn?.className?.endsWith("DevTile") == true) {
            if (!openDevOptions()) {
                Thread {
                    RootShell.run(ScriptInstaller.sh("tb.sh", "act devmenu"), 10000)
                }.start()
            }
        } else {
            startActivity(Intent(this, ComposeMainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    // ColorOS không đăng ký action chuẩn: thử component trực tiếp/SubSettings,
    // cuối cùng mở Cài đặt chính để không hiện bảng lỗi.
    private fun openDevOptions(): Boolean {
        val tries = listOf(
            Intent().setComponent(ComponentName(
                "com.android.settings",
                "com.android.settings.Settings\$DevelopmentSettingsActivity")),
            Intent().setComponent(ComponentName(
                "com.android.settings", "com.android.settings.DevelopmentSettings")),
            Intent().setComponent(ComponentName(
                "com.android.settings", "com.android.settings.SubSettings"))
                .putExtra(":settings:show_fragment",
                    "com.android.settings.development.DevelopmentSettingsDashboardFragment"),
            Intent("com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (i in tries) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
                // thử đường tiếp theo
            }
        }
        return false
    }
}
