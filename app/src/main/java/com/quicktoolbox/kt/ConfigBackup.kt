package com.quicktoolbox.kt

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Xuất/nhập cấu hình cài đặt toàn bộ app (v2.6.3).
 *
 * Bao phủ: prefs local của app chính/Guard/FCMfix/ColorTweaks/Coogle/Fluid Cloud,
 * ModSettings chặn quảng cáo (device-protected + bản remote LSPosed),
 * prefs remote LSPosed (ColorTweaks/InxLocker/LuckyTool, FCMfix, Coogle, Fluid Cloud),
 * file cấu hình root của app chính (chặn mạng, backup, DNS) và danh sách kho GitHub
 * đang theo dõi của mục Tải xuống.
 *
 * KHÔNG xuất dữ liệu nhạy cảm: cookie Facebook (social_session), đăng nhập QQ Music,
 * và mọi giá trị chuỗi có tên khoá chứa cookie/token/password/secret/api_key/credential.
 */
object ConfigBackup {
    const val FORMAT = "coloros-plus-config"
    const val SCHEMA = 1

    private val LOCAL_PREFS = listOf(
        "qt_ui_shared",               // giao diện dùng chung app chính + Guard + module
        "oneplus_guard_prefs",        // Guard
        "appearance",                 // FCMfix ngôn ngữ
        "colortweaks_ui",             // ColorTweaks giao diện
        "colortweaks_downloads",      // Tải xuống & Cập nhật
        "ui_state",                   // Coogle giao diện
        "wallet_native_gesture",      // Coogle cử chỉ Wallet
        "lyrics_sources",             // Fluid Cloud nguồn lời
        "universal_features",         // Fluid Cloud tính năng nguồn lời
        "LyricSourceSettingsActivity",// Fluid Cloud cấu hình nguồn lời tích hợp
        "universal_bindings",         // Fluid Cloud gắn lời thủ công
    )
    private val REMOTE_GROUPS = listOf(
        "colortweaks_prefs",          // ColorTweaks + InxLocker + LuckyTool
        "config",                     // FCMfix
        "coogle",                     // Coogle
        "capsule",                    // Fluid Cloud
        "volume_panel",               // Bảng âm lượng
        "colorlyric_hle_providers",   // Fluid Cloud nhà cung cấp lời
    )
    // File cấu hình root của app chính trong /data/adb/quick_toolbox (nội dung text/flag).
    private val ROOT_FILES = listOf(
        "blocked_uids.conf", "fw_persist", "fw_enabled",
        "auto_backup", "backup_keep", "dns_saved.list",
    )
    private val SENSITIVE = listOf(
        "cookie", "token", "password", "passwd", "secret", "api_key", "apikey",
        "credential", "authorization", "private_key", "access_key",
    )
    // Chặn quảng cáo: ModSettings nằm ở device-protected storage (companion
    // Zygisk đọc lúc app khởi động), không phải prefs local thường.
    private const val MOD_SETTINGS = "ModSettings"
    private val MOD_SETTINGS_MODES = setOf("auto", "blacklist", "whitelist")
    // Kiểu đúng của prefs Fluid Cloud (nhóm remote "capsule", xem
    // CapsuleSettings.read): nhập sai kiểu (vd enabled là chuỗi) làm
    // getBoolean/getInt ném ClassCastException và hỏng Fluid, nên khi nhập
    // phải đối chiếu cả khi máy chưa có khoá đó để suy kiểu từ giá trị cũ.
    private val CAPSULE_BOOL_KEYS = setOf(
        "enabled", "translation", "double_line", "swap_translation",
        "word_lyrics", "word_lift", "lyric_bold", "japanese_lyric_font",
        "camera_word_avoidance", "intro_dots", "fallback_single_line_expand",
        "artwork", "lyric_tint_enabled", "show_cover", "show_waveform",
        "border_progress", "border_progress_follow_tint",
        "border_progress_keep_native_on_dark", "border_progress_hdr",
        "camera_fade", "true_full_screen", "hdr_lyric_highlight",
        "hdr_second_row", "hdr_first_row", "hdr_track_info",
        "hdr_background", "hdr_countdown", "pause_track_info_scroll",
        "cos16_aod_lyrics", "cos16_aod_unlock_whitelist",
    )
    private val CAPSULE_INT_KEYS = setOf(
        "title_size", "translation_size", "title_opacity",
        "translation_opacity", "island_width", "camera_clearance",
        "artwork_blur", "artwork_dim", "tint_strength",
        "texture_brightness", "border_progress_brightness",
        "texture_contrast", "texture_saturation", "texture_blur",
        "hdr_lyric_brightness", "lyric_delay_ms",
        "first_row_tint", "second_row_tint",
    )
    private val CAPSULE_STRING_KEYS = setOf(
        "second_row_content", "custom_lyric_font_id", "native_media_packages",
        "missing_pronunciation_mode", "missing_translation_mode",
        "lyric_tint_mode", "border_progress_start", "lyric_alignment",
        "line_motion", "no_lyrics_mode", "pause_behavior",
    )

    data class Result(val ok: Boolean, val msg: String)

    // Khoá chứa token trong JSON lồng nhau (Apple Music media-user-token nằm
    // trong "apple_music_auth", tên khoá không chứa "token" nên lọc theo tên
    // khoá không bắt được) — không xuất/nhập các khoá này.
    private val SENSITIVE_KEYS = setOf("apple_music_auth")

    // internal (không private) để unit test kiểm chứng lọc token.
    internal fun isSensitive(key: String, value: Any?): Boolean {
        if (value !is String) return false
        val k = key.lowercase(Locale.ROOT)
        if (k in SENSITIVE_KEYS) return true
        if (SENSITIVE.any { k.contains(it) }) return true
        // Chuỗi JSON chứa trường token/khoá bí mật (vd mediaUserToken) cũng
        // coi là nhạy cảm, tránh lộ token nằm trong JSON lồng nhau.
        val v = value.lowercase(Locale.ROOT)
        return v.contains("mediausertoken") || v.contains("media-user-token") ||
            (v.startsWith("{") && SENSITIVE.any { v.contains("\"$it\"") })
    }

    private fun prefsToJson(prefs: SharedPreferences): JSONObject {
        val out = JSONObject()
        for ((key, value) in prefs.all) {
            if (value == null || isSensitive(key, value)) continue
            val item = JSONObject()
            when (value) {
                is Boolean -> item.put("t", "b").put("v", value)
                is Int -> item.put("t", "i").put("v", value)
                is Long -> item.put("t", "l").put("v", value)
                is Float -> item.put("t", "f").put("v", value.toDouble())
                is String -> item.put("t", "s").put("v", value)
                is Set<*> -> item.put("t", "ss").put("v", JSONArray(value.map { it.toString() }))
                else -> continue
            }
            out.put(key, item)
        }
        return out
    }

    private fun typeTag(value: Any?): String? = when (value) {
        is Boolean -> "b"
        is Int -> "i"
        is Long -> "l"
        is Float -> "f"
        is String -> "s"
        is Set<*> -> "ss"
        else -> null
    }

    private fun putValue(editor: SharedPreferences.Editor, key: String, value: Any) {
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.map { it.toString() }.toSet())
        }
    }

    /**
     * Giải mã một mục nhập, kiểm tra chặt kiểu thật của "v" khớp kiểu khai
     * báo "t" (không dùng optBoolean/optInt vì chúng ép sai kiểu thành
     * false/0). Trả null nếu sai kiểu/thiếu giá trị/chuỗi nhạy cảm.
     */
    private fun decodeItem(key: String, item: JSONObject): Any? {
        if (!item.has("v") || item.isNull("v")) return null
        val v = item.opt("v")
        return when (item.optString("t")) {
            "b" -> v as? Boolean
            "i" -> (v as? Number)?.takeIf {
                it.toDouble() % 1.0 == 0.0 &&
                    it.toDouble() >= Int.MIN_VALUE && it.toDouble() <= Int.MAX_VALUE
            }?.toInt()
            "l" -> (v as? Number)?.takeIf { it.toDouble() % 1.0 == 0.0 }?.toLong()
            "f" -> (v as? Number)?.toFloat()?.takeIf { it.isFinite() }
            "s" -> (v as? String)?.takeUnless { isSensitive(key, it) }
            "ss" -> {
                val arr = v as? JSONArray ?: return null
                val set = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    set.add(arr.opt(i) as? String ?: return null)
                }
                set
            }
            else -> null
        }
    }

    /** Kiểu bắt buộc của một khoá khi nhập, hoặc null nếu không ràng buộc. */
    private fun expectedTag(group: String?, key: String, existing: Any?): String? {
        // Khoá đã có trên máy: giữ đúng kiểu cũ, sai kiểu là bỏ qua mục đó
        // (giữ giá trị cũ) thay vì ghi đè làm code đọc ném ClassCastException.
        typeTag(existing)?.let { return it }
        return when (group) {
            "capsule" -> when (key) {
                in CAPSULE_BOOL_KEYS -> "b"
                in CAPSULE_INT_KEYS -> "i"
                in CAPSULE_STRING_KEYS -> "s"
                else -> null
            }
            // FCMfix: công tắc tổng "enabled" luôn là Boolean (mặc định bật).
            "config" -> if (key == "enabled") "b" else null
            MOD_SETTINGS -> when (key) {
                "mode", "user_block_prefixes" -> "s"
                else -> "b"
            }
            else -> null
        }
    }

    // internal (không private) để unit test kiểm chứng nhóm rỗng.
    internal fun applyPrefs(
        prefs: SharedPreferences,
        obj: JSONObject,
        group: String? = null,
    ): Boolean {
        // Nhóm rỗng {} trong file nhập: không có gì để áp, tuyệt đối không
        // clear() xoá sạch prefs hiện tại của nhóm.
        if (obj.length() == 0) return true
        val existing = prefs.all
        val editor = prefs.edit().clear()
        var applied = 0
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = obj.optJSONObject(key)
            val value = item?.let { decodeItem(key, it) }
            val expected = expectedTag(group, key, existing[key])
            val valid = value != null &&
                (expected == null || typeTag(value) == expected) &&
                (group != MOD_SETTINGS || key != "mode" ||
                    MOD_SETTINGS_MODES.contains(value as? String ?: ""))
            if (value != null && valid) {
                putValue(editor, key, value)
                applied++
            } else {
                // Mục sai kiểu: giữ nguyên giá trị cũ của khoá đó.
                existing[key]?.let { putValue(editor, key, it) }
            }
        }
        // File cũ (trước công tắc tổng FCMfix) không có "enabled": giữ nguyên
        // trạng thái hiện tại thay vì để clear() đưa về mặc định bật.
        if (group == "config" && !obj.has("enabled")) {
            (existing["enabled"] as? Boolean)?.let { editor.putBoolean("enabled", it) }
        }
        // Khoá nhạy cảm có sẵn trên máy (vd token Apple Music) không nằm
        // trong file xuất: giữ nguyên, không để clear() xoá mất đăng nhập.
        for ((k, v) in existing) {
            if (!obj.has(k) && isSensitive(k, v)) putValue(editor, k, v as Any)
        }
        // File có mục mà không mục nào hợp lệ: không commit, prefs cũ nguyên vẹn.
        if (obj.length() > 0 && applied == 0) return false
        return editor.commit()
    }

    private fun remoteService(ctx: Context) = runCatching {
        val state = net.rainview.colortweaks.config.XposedBridgeState
        state.init(ctx)
        state.awaitRemotePrefs(2500)
        state.service
    }.getOrNull()

    fun export(ctx: Context): Pair<String, String> {
        val app = ctx.applicationContext
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("schema", SCHEMA)
        root.put("app", "OnePlus Ace3V")
        val pi = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        root.put("versionName", pi?.versionName ?: "")
        root.put("versionCode", pi?.longVersionCode ?: 0L)
        val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())
        root.put("exportedAt", stamp)

        val local = JSONObject()
        for (name in LOCAL_PREFS) {
            val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            if (prefs.all.isNotEmpty()) local.put(name, prefsToJson(prefs))
        }
        val modPrefs = app.createDeviceProtectedStorageContext()
            .getSharedPreferences(MOD_SETTINGS, Context.MODE_PRIVATE)
        if (modPrefs.all.isNotEmpty()) local.put(MOD_SETTINGS, prefsToJson(modPrefs))
        root.put("localPrefs", local)

        val remote = JSONObject()
        val missing = JSONArray()
        val service = remoteService(app)
        for (group in REMOTE_GROUPS) {
            val prefs = service?.let { runCatching { it.getRemotePreferences(group) }.getOrNull() }
            if (prefs != null) {
                val obj = prefsToJson(prefs)
                // FCMfix: máy chưa từng tắt thì khoá "enabled" chưa tồn tại;
                // xuất rõ giá trị hiệu lực (mặc định bật) để nhập lại đúng.
                if (group == "config" && !obj.has("enabled")) {
                    obj.put("enabled", JSONObject().put("t", "b")
                        .put("v", prefs.getBoolean("enabled", true)))
                }
                remote.put(group, obj)
            } else missing.put(group)
        }
        root.put("remotePrefs", remote)
        if (missing.length() > 0) root.put("missingRemoteGroups", missing)

        // File cấu hình root (đọc bằng su; không có root thì bỏ qua, ghi chú trong file).
        val rootFiles = JSONObject()
        val missingRoot = JSONArray()
        for (name in ROOT_FILES) {
            val r = RootShell.run("cat /data/adb/quick_toolbox/$name 2>/dev/null; echo __QT_EOF_\$?")
            val out = r.out
            val marker = out.lastIndexOf("__QT_EOF_")
            if (marker >= 0 && out.substring(marker).contains("__QT_EOF_0")) {
                rootFiles.put(name, out.substring(0, marker).removeSuffix("\n"))
            } else {
                missingRoot.put(name)
            }
        }
        root.put("rootFiles", rootFiles)
        if (missingRoot.length() > 0) root.put("missingRootFiles", missingRoot)

        // Danh sách kho GitHub đang theo dõi (không xuất hàng đợi/file đã tải).
        val dlFile = File(app.filesDir, "download_center.json")
        if (dlFile.isFile) runCatching {
            val tracked = JSONObject(dlFile.readText()).optJSONArray("trackedApps")
            if (tracked != null) root.put("trackedApps", tracked)
        }

        val nameStamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "OnePlusAce3V-cau-hinh-$nameStamp.json" to root.toString(2)
    }

    /** Kiểm tra file trước khi hỏi xác nhận; trả mô tả ngắn hoặc null nếu không hợp lệ. */
    fun describe(text: String): String? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (root.optString("format") != FORMAT) return null
        val schema = root.optInt("schema", 0)
        if (schema < 1 || schema > SCHEMA) return null
        val ver = root.optString("versionName", "?")
        val at = root.optString("exportedAt", "?")
        val local = root.optJSONObject("localPrefs")?.length() ?: 0
        val remote = root.optJSONObject("remotePrefs")?.length() ?: 0
        return "Cấu hình OnePlus Ace3V v$ver, xuất lúc $at ($local nhóm cài đặt trong app, $remote nhóm module LSPosed). Nhập sẽ ghi đè cài đặt hiện tại."
    }

    private fun autoBackupFile(ctx: Context) = File(ctx.applicationContext.filesDir, "config_auto_backup.json")

    fun hasAutoBackup(ctx: Context): Boolean = autoBackupFile(ctx).isFile

    /** Mô tả bản sao lưu tự động gần nhất, hoặc null nếu chưa có. */
    fun autoBackupDescribe(ctx: Context): String? {
        val f = autoBackupFile(ctx)
        if (!f.isFile) return null
        return describe(runCatching { f.readText() }.getOrNull() ?: return null)
    }

    /**
     * Tự sao lưu cấu hình hiện tại vào bộ nhớ trong app trước khi nhập cấu
     * hình mới. Ghi qua file tạm rồi đổi tên để không hỏng bản cũ giữa chừng.
     */
    fun saveAutoBackup(ctx: Context): Boolean = runCatching {
        val (_, json) = export(ctx)
        val target = autoBackupFile(ctx)
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(target)) {
            target.writeText(json)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    /**
     * Khôi phục bản sao lưu tự động gần nhất. Cấu hình hiện tại được giữ lại
     * thành bản sao lưu mới (đổi chỗ) để bấm khôi phục lần nữa là quay lại.
     */
    fun restoreAutoBackup(ctx: Context): Result {
        val f = autoBackupFile(ctx)
        if (!f.isFile) return Result(false, "Chưa có bản sao lưu tự động nào.")
        val text = runCatching { f.readText() }.getOrNull()
            ?: return Result(false, "Không đọc được bản sao lưu tự động, chưa ghi đè gì.")
        if (describe(text) == null) {
            return Result(false, "Bản sao lưu tự động không hợp lệ, chưa ghi đè gì.")
        }
        val current = runCatching { export(ctx).second }.getOrNull()
        val r = import(ctx, text)
        if (r.ok && current != null) {
            runCatching { f.writeText(current) }
        }
        return r
    }

    fun import(ctx: Context, text: String): Result {
        val app = ctx.applicationContext
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return Result(false, "File không phải JSON hợp lệ, chưa ghi đè gì.")
        if (root.optString("format") != FORMAT || root.optInt("schema", 0) !in 1..SCHEMA) {
            return Result(false, "File không phải cấu hình của OnePlus Ace3V, chưa ghi đè gì.")
        }
        val done = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        val local = root.optJSONObject("localPrefs")
        if (local != null) for (name in LOCAL_PREFS) {
            val obj = local.optJSONObject(name) ?: continue
            val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            if (applyPrefs(prefs, obj, name)) done.add(name) else skipped.add(name)
        }
        // Giao diện dùng chung: nâng rev để thắng bản sao file ui_* khi đồng bộ.
        runCatching {
            val ui = app.getSharedPreferences("qt_ui_shared", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val e = ui.edit()
            listOf("theme", "style", "accent", "lang").forEach { e.putLong("rev_$it", now) }
            e.commit()
        }

        val remote = root.optJSONObject("remotePrefs")
        val modObj = local?.optJSONObject(MOD_SETTINGS)
            ?: remote?.optJSONObject(MOD_SETTINGS)
        val service = if ((remote != null && remote.length() > 0) || modObj != null) {
            remoteService(app)
        } else {
            null
        }
        if (remote != null && remote.length() > 0) {
            for (group in REMOTE_GROUPS) {
                val obj = remote.optJSONObject(group) ?: continue
                val prefs = service?.let { runCatching { it.getRemotePreferences(group) }.getOrNull() }
                if (prefs != null && applyPrefs(prefs, obj, group)) {
                    done.add(group)
                    if (group == "capsule") runCatching {
                        // Báo SystemUI đọc lại cài đặt Fluid Cloud ngay.
                        val settings = shop.terramoor.github.io.settings.CapsuleSettings.read(prefs)
                        shop.terramoor.github.io.settings.CapsuleSettingsUpdate.publish(app, settings)
                    }
                } else skipped.add(group)
            }
        }

        // Chặn quảng cáo: ghi ModSettings ở device-protected (nơi companion
        // đọc), đồng bộ bản remote cho entry hệ thống và cấp lại quyền URI
        // đọc cấu hình cho các app đã chọn như khi lưu trong AdBlockScreen.
        if (modObj != null) {
            val modPrefs = app.createDeviceProtectedStorageContext()
                .getSharedPreferences(MOD_SETTINGS, Context.MODE_PRIVATE)
            if (applyPrefs(modPrefs, modObj, MOD_SETTINGS)) {
                done.add(MOD_SETTINGS)
                runCatching {
                    tw.fatminmin.xposed.minminguard.next.SettingsUriGrantManager
                        .syncAsync(app, modPrefs)
                }
                val remoteMod = service?.let {
                    runCatching { it.getRemotePreferences(MOD_SETTINGS) }.getOrNull()
                }
                if (remoteMod == null || !applyPrefs(remoteMod, modObj, MOD_SETTINGS)) {
                    skipped.add("$MOD_SETTINGS (remote)")
                }
            } else {
                skipped.add(MOD_SETTINGS)
            }
        }

        val rootFiles = root.optJSONObject("rootFiles")
        if (rootFiles != null) for (name in ROOT_FILES) {
            if (!rootFiles.has(name)) continue
            // Giá trị không phải chuỗi (file nhập hỏng/sửa tay): bỏ qua, không
            // ghi đè file root thành chuỗi rỗng.
            val content = rootFiles.opt(name) as? String
            if (content == null) { skipped.add(name); continue }
            val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val r = RootShell.run(
                "mkdir -p /data/adb/quick_toolbox && printf %s '$b64' | base64 -d > /data/adb/quick_toolbox/$name"
            )
            if (r.code == 0) done.add(name) else skipped.add(name)
        }

        val tracked = root.optJSONArray("trackedApps")
        if (tracked != null) runCatching {
            val dlFile = File(app.filesDir, "download_center.json")
            val cur = if (dlFile.isFile) runCatching { JSONObject(dlFile.readText()) }.getOrNull() ?: JSONObject() else JSONObject()
            cur.put("trackedApps", tracked)
            if (!cur.has("tasks")) cur.put("tasks", JSONArray())
            dlFile.writeText(cur.toString())
            done.add("trackedApps")
        }.onFailure { skipped.add("trackedApps") }

        val msg = buildString {
            append("Đã nhập cấu hình (${done.size} nhóm).")
            if (skipped.isNotEmpty()) append(" Chưa áp được: ${skipped.joinToString(", ")} (LSPosed chưa kết nối hoặc chưa có root).")
            append(" Khởi động lại máy để mọi hook đọc cấu hình mới.")
        }
        return Result(done.isNotEmpty(), msg)
    }
}
