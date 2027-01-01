package com.quicktoolbox.kt

import android.content.Context

/** Trạng thái/cài/xoá hai module KernelSU cài kèm. */
object KernelModuleManager {
    data class ModuleInfo(
        val id: String,
        val title: String,
        val installed: Boolean,
        val version: String?,
        val versionCode: Int?,
        val pendingReboot: Boolean,
        val pendingRemoval: Boolean,
        // Chi Coogle Companion co payloadRevision trong module.prop.
        val payloadRevision: Int? = null,
    ) {
        val needsUpdate: Boolean
            get() = installed && !pendingRemoval &&
                (versionCode == null || versionCode < BuildConfig.VERSION_CODE ||
                    // Ban cai cu co the mang versionCode theo app du payload
                    // that cu hon (build ngoai CI): van phai bao can cap nhat.
                    (id == "coogle_companion" &&
                        (payloadRevision == null ||
                            payloadRevision < BuildConfig.COMPANION_REVISION)))

        val summary: String
            get() = when {
                !installed -> "Chưa cài"
                pendingRemoval -> "Đã đánh dấu xoá, khởi động lại máy để gỡ hẳn"
                pendingReboot -> "Đã cài ${version ?: ""}, khởi động lại máy để áp dụng"
                needsUpdate -> "Đã cài ${version ?: "bản cũ"}, cần cập nhật lên v${BuildConfig.VERSION_NAME}"
                else -> "Đã cài ${version ?: "v${BuildConfig.VERSION_NAME}"}, đúng bản theo app"
            }
    }

    val MODULES = listOf(
        "coogle_companion" to "OnePlus Ace3V - Coogle Companion",
        "reminminguard_zygisk" to "OnePlus Ace3V - Chặn quảng cáo",
    )

    /** Đọc module.prop cả 3 module trong một lệnh root. Chạy trên luồng nền. */
    fun statusAll(): List<ModuleInfo> {
        val cmd = MODULES.joinToString("; ") { (id, _) ->
            "echo \"==$id\"; d=/data/adb/modules/$id; " +
                "if [ -f /data/adb/modules_update/$id/module.prop ]; then d=/data/adb/modules_update/$id; echo pending=1; fi; " +
                "[ -f \$d/remove ] && echo remove=1; cat \$d/module.prop 2>/dev/null"
        }
        val out = RootShell.run(cmd, 20000).out
        val byId = mutableMapOf<String, MutableMap<String, String>>()
        var current: MutableMap<String, String>? = null
        for (line in out.lines()) {
            if (line.startsWith("==")) {
                current = mutableMapOf()
                byId[line.removePrefix("==").trim()] = current
            } else if (current != null && line.contains('=')) {
                current[line.substringBefore('=')] = line.substringAfter('=')
            }
        }
        return MODULES.map { (id, title) ->
            val props = byId[id].orEmpty()
            ModuleInfo(
                id = id,
                title = title,
                installed = props.containsKey("id") || props.containsKey("version"),
                version = props["version"],
                versionCode = props["versionCode"]?.toIntOrNull(),
                pendingReboot = props["pending"] == "1",
                pendingRemoval = props["remove"] == "1",
                payloadRevision = props["payloadRevision"]?.toIntOrNull(),
            )
        }
    }

    /** Đánh dấu xoá module; KernelSU gỡ hẳn sau khởi động lại. */
    fun remove(ctx: Context, id: String): Boolean {
        if (id == "coogle_companion" || id == "reminminguard_zygisk") {
            // Hai module này app chỉ tự cập nhật khi đã cài (không tự tạo lại),
            // nhưng vẫn ghi nhớ lựa chọn xoá để auto-update không động vào nữa.
            setModuleDisabled(ctx, id, true)
        }
        val r = RootShell.run(
            "rm -rf /data/adb/modules_update/$id; " +
                "if [ -d /data/adb/modules/$id ]; then touch /data/adb/modules/$id/remove; fi; echo ok",
            20000,
        )
        return r.out.trim() == "ok"
    }

    // ----- Cờ người dùng đã xoá cho auto-update -----
    private const val PREFS = "kernel_modules"
    private const val KEY_COOGLE_DISABLED = "coogle_disabled"
    private const val KEY_ZYGISK_DISABLED = "zygisk_disabled"

    private fun disabledKey(id: String): String? = when (id) {
        "coogle_companion" -> KEY_COOGLE_DISABLED
        "reminminguard_zygisk" -> KEY_ZYGISK_DISABLED
        else -> null
    }

    /** Module đã bị người dùng xoá thì auto-update không tự tạo lại/cập nhật. */
    fun moduleDisabled(ctx: Context, id: String): Boolean {
        val key = disabledKey(id) ?: return false
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(key, false)
    }

    /** Người dùng cài lại tay trong mục Companion thì xoá cờ đã xoá để auto-update sau này chạy lại. */
    fun setModuleDisabled(ctx: Context, id: String, disabled: Boolean) {
        val key = disabledKey(id) ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, disabled).apply()
    }
}
