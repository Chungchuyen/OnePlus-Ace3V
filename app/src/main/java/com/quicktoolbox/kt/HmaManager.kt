package com.quicktoolbox.kt

import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Hide My Applist qua HMA-OSS (frknkrc44/HMA-OSS, AGPL-3.0): module Zygisk
 * chính thức đóng gói kèm trong assets (workflow tải từ Release của họ,
 * kiểm tra SHA-256), app chỉ quản lý cài/cập nhật/xoá qua root và mở app
 * quản lý của HMA-OSS. Không tự viết lại lõi ẩn danh sách app, mặc định
 * không bật ẩn cho app nào.
 */
object HmaManager {
    const val MANAGER_PACKAGE = "org.frknkrc44.hma_oss"
    const val BUNDLED_VERSION = "oss-179"
    private const val ASSET = "hma-oss.zip"

    data class Status(
        val moduleInstalled: Boolean,
        val moduleVersion: String?,
        val managerVersion: String?,
        val pendingRemoval: Boolean,
    ) {
        val summary: String
            get() = when {
                pendingRemoval -> "Đã đánh dấu xoá, khởi động lại máy để gỡ hẳn"
                moduleInstalled && managerVersion != null ->
                    "Đã cài module ${moduleVersion ?: BUNDLED_VERSION}, app quản lý $managerVersion"
                moduleInstalled -> "Đã cài module ${moduleVersion ?: BUNDLED_VERSION}, chưa thấy app quản lý"
                managerVersion != null -> "Có app quản lý $managerVersion, chưa cài module Zygisk"
                else -> "Chưa cài"
            }
    }

    /** Đọc trạng thái module (root) + app quản lý. Chạy trên luồng nền. */
    fun status(ctx: Context): Status {
        val cmd = "for d in /data/adb/modules/* /data/adb/modules_update/*; do " +
            "[ -f \$d/module.prop ] || continue; " +
            "if grep -qiE 'hma|hide.?my.?applist' \$d/module.prop; then " +
            "echo \"DIR=\$d\"; cat \$d/module.prop; [ -f \$d/remove ] && echo remove=1; fi; done"
        val out = RootShell.run(cmd, 20000).out
        val props = out.lines().filter { it.contains('=') }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        val manager = runCatching {
            ctx.packageManager.getPackageInfo(MANAGER_PACKAGE, 0).versionName
        }.getOrNull()
        return Status(
            moduleInstalled = props.containsKey("DIR"),
            moduleVersion = props["version"],
            managerVersion = manager,
            pendingRemoval = props["remove"] == "1",
        )
    }

    /** Cài/cập nhật module HMA-OSS đóng gói kèm qua root manager. Luồng nền. */
    fun install(ctx: Context): Pair<Boolean, String> {
        val zip = File(ctx.cacheDir, ASSET)
        return try {
            ctx.assets.open(ASSET).use { input ->
                zip.outputStream().use { input.copyTo(it) }
            }
            val p = zip.absolutePath
            val r = RootShell.run(
                "if command -v ksud >/dev/null 2>&1; then ksud module install '$p'; " +
                    "elif command -v magisk >/dev/null 2>&1; then magisk --install-module '$p'; " +
                    "elif command -v apd >/dev/null 2>&1; then apd module install '$p'; " +
                    "else echo NO_ROOT_MANAGER; exit 1; fi; echo HMA_INSTALL_OK",
                180000,
            )
            val ok = r.out.contains("HMA_INSTALL_OK")
            ok to if (ok) "Đã cài, khởi động lại máy để module hoạt động"
            else "Cài thất bại: ${r.out.lines().lastOrNull { it.isNotBlank() } ?: "không rõ lỗi"}"
        } catch (e: Exception) {
            false to "Cài thất bại: ${e.message}"
        } finally {
            zip.delete()
        }
    }

    /** Đánh dấu xoá module; root manager gỡ hẳn sau khởi động lại. Luồng nền. */
    fun remove(): Boolean {
        val r = RootShell.run(
            "for d in /data/adb/modules/*; do [ -f \$d/module.prop ] || continue; " +
                "if grep -qiE 'hma|hide.?my.?applist' \$d/module.prop; then touch \$d/remove; fi; done; " +
                "rm -rf /data/adb/modules_update/*hma* 2>/dev/null; echo ok",
            20000,
        )
        return r.out.trim().endsWith("ok")
    }

    fun openManager(ctx: Context): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(MANAGER_PACKAGE)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(intent); true }.getOrDefault(false)
    }
}
