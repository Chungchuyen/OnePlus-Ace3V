package com.quicktoolbox.kt

import android.content.Context
import android.content.Intent
import android.util.Base64
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Hide My Applist đầy đủ qua HMA-OSS (frknkrc44/HMA-OSS, AGPL-3.0): module
 * Zygisk chính thức đóng gói kèm trong assets (workflow tải bản release
 * oss-179 từ Release của họ, kiểm tra SHA-256). App quản lý cài/cập nhật/xoá
 * module qua root, mở app quản lý HMA-OSS cho phần nâng cao (preset,
 * settings template...), và đồng bộ cấu hình đen/trắng từng app đích ngay
 * trong app vào config.json của HMA-OSS.
 *
 * Đồng bộ config: service HMA-OSS theo dõi config.json bằng FileObserver
 * (CLOSE_WRITE/ATTRIB) và tự đọc lại khi file đổi, không cần khởi động lại.
 * Ghi tại chỗ (truncate cùng inode) rồi touch để chắc chắn có sự kiện
 * reload, kể cả khi sự kiện đầu bị cờ writtenByManager của service nuốt.
 * Chỉ sửa scope[app đích].useWhitelist + extraAppList (excludeSystemApps
 * giữ đúng ngữ nghĩa danh sách trắng hiện tại), giữ nguyên mọi field khác:
 * template, preset, settings template và cấu hình app đích khác.
 */
object HmaManager {
    const val MANAGER_PACKAGE = "org.frknkrc44.hma_oss"
    const val BUNDLED_VERSION = "oss-179"
    private const val ASSET = "hma-oss.zip"

    /** Cấu hình một app đích: trắng = chỉ thấy app được phép + app hệ thống. */
    data class AppRule(val white: Boolean, val apps: Set<String>)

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
                else -> "Chưa cài module"
            }
    }

    data class SyncResult(val ok: Boolean, val message: String)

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

    /** Đường dẫn config.json hiện tại, null nếu module chưa chạy lần nào. */
    private fun configPath(): String? {
        val r = RootShell.run(
            "for d in /data/misc/hide_my_applist_*; do [ -d \"\$d\" ] && echo \"\$d/config.json\"; done",
            20000,
        )
        return r.out.lines().firstOrNull { it.isNotBlank() }?.trim()
    }

    private fun readConfig(path: String): JSONObject? {
        val r = RootShell.run("cat '$path' 2>/dev/null", 20000)
        val text = r.out.trim()
        if (text.isEmpty()) return null
        return runCatching { JSONObject(text) }.getOrNull()
    }

    /**
     * Đọc cấu hình hiện có trong HMA-OSS (để hiển thị cả app đích đã cấu
     * hình trong app quản lý). null = chưa có config/module chưa chạy.
     * Luồng nền.
     */
    fun readRules(): Map<String, AppRule>? {
        val path = configPath() ?: return null
        val scope = readConfig(path)?.optJSONObject("scope") ?: return null
        val rules = mutableMapOf<String, AppRule>()
        val keys = scope.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            val cfg = scope.optJSONObject(pkg) ?: continue
            val list = cfg.optJSONArray("extraAppList")
            val apps = mutableSetOf<String>()
            if (list != null) {
                for (i in 0 until list.length()) list.optString(i).takeIf { it.isNotEmpty() }?.let { apps += it }
            }
            rules[pkg] = AppRule(white = cfg.optBoolean("useWhitelist", false), apps = apps)
        }
        return rules
    }

    /** JSON scope gốc của từng app đích, để khôi phục khi bật lại. Luồng nền. */
    fun readScopeJson(): Map<String, String> {
        val path = configPath() ?: return emptyMap()
        val scope = readConfig(path)?.optJSONObject("scope") ?: return emptyMap()
        val out = mutableMapOf<String, String>()
        val keys = scope.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            scope.optJSONObject(pkg)?.let { out[pkg] = it.toString() }
        }
        return out
    }

    /**
     * Đồng bộ cấu hình trong app sang HMA-OSS. Bật: ghi scope cho từng app
     * đích (khôi phục field nâng cao từ [stash] nếu có). Tắt: gỡ scope của
     * các app đích này, cấu hình vẫn lưu trong app để bật lại. App đích đã
     * xoá cấu hình phải nằm trong [removed] để gỡ khỏi scope. Luồng nền.
     */
    fun syncRules(
        rules: Map<String, AppRule>,
        enabled: Boolean,
        removed: Set<String> = emptySet(),
        stash: Map<String, String> = emptyMap(),
    ): SyncResult {
        val path = configPath()
            ?: return SyncResult(false, "Chưa đồng bộ: cài module rồi khởi động lại máy trước")
        val existing = readConfig(path)
        val config = existing ?: JSONObject()
        val scope = config.optJSONObject("scope") ?: JSONObject().also { config.put("scope", it) }
        removed.forEach { scope.remove(it) }
        if (enabled) {
            rules.forEach { (pkg, rule) ->
                val cfg = scope.optJSONObject(pkg)
                    ?: stash[pkg]?.let { runCatching { JSONObject(it) }.getOrNull() }
                    ?: JSONObject()
                cfg.put("useWhitelist", rule.white)
                // Danh sách trắng vẫn thấy app hệ thống (đúng giao diện hiện
                // tại); danh sách đen không đụng lựa chọn này của người dùng.
                if (rule.white) cfg.put("excludeSystemApps", true)
                cfg.put("extraAppList", JSONArray(rule.apps.sorted()))
                scope.put(pkg, cfg)
            }
        } else {
            rules.keys.forEach { scope.remove(it) }
        }
        val b64 = Base64.encodeToString(config.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val r = RootShell.run(
            "printf %s '$b64' | base64 -d > '$path' && chmod 644 '$path' && touch '$path' && echo HMA_SYNC_OK",
            30000,
        )
        if (!r.out.contains("HMA_SYNC_OK")) {
            return SyncResult(false, "Đồng bộ thất bại: ${r.err.ifBlank { r.out }.trim().take(120)}")
        }
        return SyncResult(
            true,
            if (existing == null) "Đã ghi cấu hình, khởi động lại máy để áp dụng lần đầu"
            else "Đã đồng bộ sang HMA-OSS",
        )
    }
}
