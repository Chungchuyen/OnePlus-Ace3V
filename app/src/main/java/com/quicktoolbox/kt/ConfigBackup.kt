package com.quicktoolbox.kt

import android.app.BroadcastOptions
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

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
        "colortweaks_ui",             // ColorTweaks giao diện
        "colortweaks_downloads",      // Tải xuống & Cập nhật
        "ui_state",                   // Coogle giao diện
        "wallet_native_gesture",      // Coogle cử chỉ Wallet
        "lyrics_sources",             // Fluid Cloud nguồn lời
        "universal_features",         // Fluid Cloud tính năng nguồn lời
        "LyricSourceSettingsActivity",// Fluid Cloud cấu hình nguồn lời tích hợp
        "universal_bindings",         // Fluid Cloud gắn lời thủ công
        "coogle",                     // Coogle bản sao local 8 key companion (cùng file với remote "coogle")
        "tiles",                      // Ô Cài đặt nhanh (dns_mode, dns_host...)
        "kernel_modules",             // Bật/tắt module root companion/Zygisk
        "universal_ui_history",       // Lịch sử lời bài hát gần đây
        "qt_labels",                  // Cache tên hiển thị app (tái tạo được, vẫn sao lưu cho đủ)
        "AdBlockStats",               // Thống kê số quảng cáo đã chặn
    )
    private val REMOTE_GROUPS = listOf(
        "colortweaks_prefs",          // ColorTweaks + InxLocker + LuckyTool
        "config",                     // FCMfix
        "coogle",                     // Coogle
        "capsule",                    // Fluid Cloud
        "colorlyric_hle_providers",   // Fluid Cloud nhà cung cấp lời
    )
    // File cấu hình root của app chính trong /data/adb/quick_toolbox (nội dung text/flag).
    // Chỉ giữ file THẬT: keepon.saved là file cờ giữ sáng màn hình
    // (tb.sh KEEP_FILE). 5 cái tên dev/adb/wadb/touches/pointer đã bỏ:
    // tb.sh do_set() ghi thẳng Android Settings (development_settings_enabled,
    // adb_enabled, adb_wifi_enabled, show_touches, pointer_location), không
    // bao giờ tạo file nên chúng luôn vào missingRootFiles; trạng thái thật
    // sống trong Settings Provider, không mất khi xoá dữ liệu app.
    private val ROOT_FILES = listOf(
        "blocked_uids.conf", "fw_persist", "fw_enabled",
        "auto_backup", "backup_keep", "dns_saved.list",
        // Cờ công tắc nhanh màn chính (giữ sáng màn hình).
        "keepon.saved",
    )
    private val SENSITIVE = listOf(
        "cookie", "token", "password", "passwd", "secret", "api_key", "apikey",
        "credential", "authorization", "private_key", "access_key",
    )
    // Chặn quảng cáo: ModSettings nằm ở device-protected storage (companion
    // Zygisk đọc lúc app khởi động), không phải prefs local thường.
    private const val MOD_SETTINGS = "ModSettings"
    private val MOD_SETTINGS_MODES = setOf("auto", "blacklist", "whitelist")
    // Trần file font lời tự chọn được nhét base64 vào file backup: font
    // TTF/OTF thường chỉ vài MB; quá trần thì bỏ qua file font (key
    // custom_lyric_font_id vẫn được sao lưu như trước).
    private const val MAX_EXPORT_FONT_BYTES = 16L * 1024L * 1024L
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
    //
    // Ghi đè từng key, KHÔNG clear() toàn bộ nhóm: khoá nào không có trong
    // file nhập được giữ nguyên (kể cả khoá nhạy cảm và "enabled" của nhóm
    // config) thay vì bị clear() đưa về mặc định. Nhờ vậy nhập một file
    // thiếu nhóm/khoá không bao giờ xoá sạch cài đặt hiện tại của nhóm đó.
    internal fun applyPrefs(
        prefs: SharedPreferences,
        obj: JSONObject,
        group: String? = null,
    ): Boolean {
        // Nhóm rỗng {} trong file nhập: không có gì để áp, tuyệt đối không
        // đụng tới prefs hiện tại của nhóm.
        if (obj.length() == 0) return true
        val existing = prefs.all
        val editor = prefs.edit()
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
            }
            // Mục sai kiểu / chuỗi nhạy cảm / sai kiểu khai báo: bỏ qua, giữ
            // nguyên giá trị cũ của khoá đó (không clear() nên không cần ghi lại).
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

    /**
     * Chuyển một nhóm remote prefs thành JSON để xuất. FCMfix: máy chưa từng
     * tắt thì khoá "enabled" chưa tồn tại; xuất rõ giá trị hiệu lực (mặc định
     * bật) để nhập lại đúng.
     */
    private fun remoteGroupToJson(group: String, prefs: SharedPreferences): JSONObject {
        val obj = prefsToJson(prefs)
        if (group == "config" && !obj.has("enabled")) {
            obj.put(
                "enabled",
                JSONObject().put("t", "b").put("v", prefs.getBoolean("enabled", true)),
            )
        }
        return obj
    }

    /**
     * Hợp nhất một nhóm remote prefs từ hai nguồn để xuất sao lưu.
     *
     * Service (daemon LSPosed, SQLite modules_config.db) là nguồn thật nên
     * thắng khi khác nhau; file local chỉ lấp những key service thiếu — vd
     * dữ liệu import lúc service chưa bind, lúc đó chỉ file local mới có.
     * Service null/rỗng thì dùng file local như trước; cả hai đều trống thì
     * trả null (nhóm vào missingRemoteGroups).
     */
    internal fun mergeRemoteGroupJson(
        group: String,
        localPrefs: SharedPreferences,
        servicePrefs: SharedPreferences?,
    ): JSONObject? {
        if (servicePrefs != null && servicePrefs.all.isNotEmpty()) {
            val merged = remoteGroupToJson(group, servicePrefs)
            val localObj = prefsToJson(localPrefs)
            val keys = localObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!merged.has(key)) merged.put(key, localObj.getJSONObject(key))
            }
            return merged
        }
        return if (localPrefs.all.isNotEmpty()) remoteGroupToJson(group, localPrefs) else null
    }

    /**
     * Thử lại áp các nhóm remote qua service khi service bind xong (lưới an
     * toàn cho import lúc service chưa bind). Chạy trên luồng nền tối đa 30
     * giây rồi tự dừng, không báo lỗi ra UI: file local đã có đủ giá trị nên
     * khởi động lại máy là hook đọc được, kể cả khi thử lại không kịp.
     */
    private fun retryRemoteGroups(ctx: Context, pending: List<Pair<String, JSONObject>>) {
        val app = ctx.applicationContext
        thread(start = true, isDaemon = true, name = "config-remote-retry") {
            val deadline = System.currentTimeMillis() + 30_000L
            while (System.currentTimeMillis() < deadline) {
                val service = runCatching {
                    net.rainview.colortweaks.config.XposedBridgeState.service
                }.getOrNull()
                if (service != null) {
                    for ((group, obj) in pending) {
                        runCatching {
                            // Chỉ áp khi file local vẫn đúng nội dung vừa nhập
                            // (người dùng chưa đổi gì sau lúc nhập).
                            val localPrefs = app.getSharedPreferences(group, Context.MODE_PRIVATE)
                            if (!localMatchesImported(localPrefs, obj, group)) return@runCatching
                            val prefs = runCatching { service.getRemotePreferences(group) }.getOrNull()
                                ?: return@runCatching
                            applyPrefs(prefs, obj, group)
                        }
                    }
                    // Nhóm capsule vừa áp muộn qua service: báo lại SystemUI
                    // (publish ở import chỉ đọc được file local lúc đó) và
                    // đồng bộ lại gương fluid_enabled theo giá trị remote.
                    if (pending.any { it.first == "capsule" }) runCatching {
                        val prefs = service.getRemotePreferences("capsule")
                        val settings = shop.terramoor.github.io.settings.CapsuleSettings.read(prefs)
                        shop.terramoor.github.io.settings.CapsuleSettingsUpdate.publish(app, settings)
                        val mirror = shop.terramoor.github.io.settings.BuiltinLyricsConfig.read(app)
                        if (mirror.fluidEnabled != settings.enabled) {
                            shop.terramoor.github.io.settings.BuiltinLyricsConfig.setFluidEnabled(app, settings.enabled)
                        }
                    }
                    // FCMfix áp muộn qua service cũng phải báo tiến trình
                    // đã hook đọc lại cấu hình ngay.
                    if (pending.any { it.first == "config" }) {
                        notifyFcmfixConfigChanged(app)
                    }
                    // Nhóm vừa áp muộn cũng phải hiện đúng trên UI module.
                    runCatching {
                        net.rainview.colortweaks.config.XposedBridgeState.refreshFromPrefs()
                    }
                    return@thread
                }
                try {
                    Thread.sleep(1000L)
                } catch (_: InterruptedException) {
                    return@thread
                }
            }
        }
    }

    /** File local còn đúng nội dung vừa nhập cho nhóm này không? */
    // internal (không private) để CapsuleRemoteSync dùng chung lưới kiểm tra
    // khi service bind muộn: chỉ áp lại khi người dùng chưa đổi gì sau lúc nhập.
    internal fun localMatchesImported(
        local: SharedPreferences,
        obj: JSONObject,
        group: String?,
    ): Boolean {
        val existing = local.all
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.optJSONObject(key)?.let { decodeItem(key, it) } ?: return false
            val current = existing[key] ?: return false
            val expected = expectedTag(group, key, current)
            if (expected != null && typeTag(value) != expected) return false
            if (value != current) return false
        }
        return true
    }

    /** Bản sao sâu một nhóm JSON: pendingRemote giữ bản sao này để ghi đè
     *  sau đó lên obj gốc (vd cờ companion Coogle) không làm hỏng hàng chờ. */
    internal fun copyGroupJson(obj: JSONObject): JSONObject = JSONObject(obj.toString())

    /**
     * Ghi cờ companion Coogle đã áp thật vào obj chờ retry remote. PHẢI giữ
     * dạng {"t":"b","v":...} như mọi mục prefs: ghi Boolean trần làm
     * decodeItem/localMatchesImported hỏng cả nhóm coogle, service bind
     * muộn sẽ không áp được nhóm nào (lỗi v1.8.6).
     */
    internal fun markCoogleCompanionApplied(obj: JSONObject) {
        fun flag(key: String, value: Boolean) {
            obj.put(key, JSONObject().put("t", "b").put("v", value))
        }
        flag("hey_blocked", false)
        flag("auto_blocked", false)
        flag("caption_blocked", false)
        flag("companion_ready", true)
        flag("companion_known", true)
    }

    /** Hành động áp một file cờ root khi nhập. */
    internal enum class RootFlagAction { ON, OFF, KEEP_UNKNOWN }

    /**
     * Phân biệt "vắng mặt = đang tắt" với "không đọc được lúc xuất":
     * chỉ khi bản xuất đã kiểm chứng được bằng root (rootFilesKnown) và
     * file nằm trong missingRootFiles mới áp chiều tắt. Bản cũ không có
     * dấu kiểm chứng, hoặc file nằm trong unreadableRootFiles, thì giữ
     * nguyên trạng thái hiện tại — nhập một bản xuất thiếu root không
     * được gỡ chặn mạng/tắt giữ sáng đang chạy.
     */
    internal fun rootFlagAction(
        name: String,
        rootFiles: JSONObject?,
        missingRootFiles: JSONArray?,
        unreadableRootFiles: JSONArray?,
        rootFilesKnown: Boolean,
    ): RootFlagAction {
        if (rootFiles?.has(name) == true) return RootFlagAction.ON
        fun listed(arr: JSONArray?): Boolean {
            if (arr == null) return false
            for (i in 0 until arr.length()) if (arr.optString(i) == name) return true
            return false
        }
        if (listed(unreadableRootFiles)) return RootFlagAction.KEEP_UNKNOWN
        if (rootFilesKnown && listed(missingRootFiles)) return RootFlagAction.OFF
        return RootFlagAction.KEEP_UNKNOWN
    }

    /** Tên broadcast FCMfix đọc lại cấu hình (đúng đường ConfigStore.save). */
    internal fun fcmfixUpdateAction(packageName: String): String =
        "$packageName.update.config"

    /** Báo tiến trình đã hook FCMfix đọc lại cấu hình vừa nhập, như khi
     *  người dùng bấm lưu trong màn FCMfix (ConfigStore.save). */
    private fun notifyFcmfixConfigChanged(ctx: Context) {
        runCatching {
            val intent = Intent(fcmfixUpdateAction(ctx.packageName))
            if (Build.VERSION.SDK_INT >= 34) {
                ctx.sendBroadcast(
                    intent, null,
                    BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle(),
                )
            } else {
                ctx.sendBroadcast(intent)
            }
        }
    }

    /**
     * Hợp nhất danh sách repo đã bỏ theo dõi: quyết định bỏ của cả máy
     * hiện tại lẫn file sao lưu đều được giữ (union, thường hoá
     * owner/repo), để khôi phục sang máy mới không hồi sinh repo đã bỏ
     * và nhập file cũ không xoá quyết định bỏ mới hơn trên máy này.
     */
    internal fun mergeUntrackedRepos(
        current: JSONArray?,
        imported: JSONArray?,
    ): JSONArray {
        val seen = linkedSetOf<String>()
        for (arr in listOf(current, imported)) {
            if (arr == null) continue
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim().lowercase(Locale.ROOT)
                if (v.contains("/")) seen.add(v)
            }
        }
        return JSONArray(seen.toList())
    }

    /**
     * Áp lại trạng thái THẬT của chặn mạng + giữ sáng sau khi khôi phục file
     * cờ. Chỉ viết lại file thì chưa đủ (xem ghi chú ở chỗ gọi): file cờ
     * chỉ là dấu hiệu, trạng thái thật sống ở rule iptables/cmd đang chạy
     * và setting hệ thống. Chỉ file cờ vắng mặt ĐÃ KIỂM CHỨNG bằng root
     * lúc xuất (rootFilesKnown + missingRootFiles) mới nghĩa là đang TẮT;
     * không đọc được lúc xuất (thiếu root) hoặc bản sao lưu cũ không có
     * dấu kiểm chứng thì giữ nguyên trạng thái hiện tại, tuyệt đối không
     * gỡ chặn mạng/tắt giữ sáng chỉ vì file nhập thiếu thông tin.
     *
     * Lệnh đúng như khi người dùng bấm công tắc trên UI: `fw.sh apply /
     * clear` như nút "Đổi" chặn mạng (TabScreens gọi `tb("fw toggle")`,
     * ở đây gọi thẳng apply/clear cho chắc chắn đúng chiều, không lật
     * theo trạng thái live lúc nhập) và `tb.sh set keepon 0/1` như ô
     * KeepOnTile. Chạy trên luồng IO của import (RootShell chặn có timeout
     * 60s mặc định) nên không kẹt UI.
     */
    private fun reapplyLiveRootState(
        root: JSONObject,
        reapplied: MutableList<String>,
        skipped: MutableList<String>,
    ) {
        val rootFiles = root.optJSONObject("rootFiles")
        val missing = root.optJSONArray("missingRootFiles")
        val unreadable = root.optJSONArray("unreadableRootFiles")
        val known = root.optBoolean("rootFilesKnown", false)
        ScriptInstaller.awaitReady()
        fun runRoot(args: String): Boolean = runCatching {
            RootShell.run(ScriptInstaller.sh("fw.sh", args)).code == 0
        }.getOrDefault(false)
        fun runTb(args: String): Boolean = runCatching {
            RootShell.run(ScriptInstaller.sh("tb.sh", args)).code == 0
        }.getOrDefault(false)
        when (rootFlagAction("fw_enabled", rootFiles, missing, unreadable, known)) {
            RootFlagAction.ON ->
                if (runRoot("apply")) reapplied.add("chặn mạng")
                else skipped.add("chặn mạng (áp lại quy tắc lỗi — xem fw.log)")
            RootFlagAction.OFF ->
                if (runRoot("clear")) reapplied.add("chặn mạng (đã gỡ)")
                else skipped.add("chặn mạng (gỡ quy tắc lỗi — xem fw.log)")
            RootFlagAction.KEEP_UNKNOWN ->
                skipped.add(
                    "chặn mạng (bản sao lưu không rõ trạng thái root lúc xuất — " +
                        "giữ nguyên trạng thái hiện tại)",
                )
        }
        when (rootFlagAction("keepon.saved", rootFiles, missing, unreadable, known)) {
            RootFlagAction.ON ->
                if (runTb("set keepon 1")) reapplied.add("giữ sáng màn hình")
                else skipped.add("giữ sáng màn hình (áp lại lỗi)")
            RootFlagAction.OFF ->
                if (runTb("set keepon 0")) reapplied.add("giữ sáng màn hình (đã tắt)")
                else skipped.add("giữ sáng màn hình (tắt lại lỗi)")
            RootFlagAction.KEEP_UNKNOWN ->
                skipped.add(
                    "giữ sáng màn hình (bản sao lưu không rõ trạng thái root lúc xuất — " +
                        "giữ nguyên trạng thái hiện tại)",
                )
        }
    }

    /**
     * Áp lại Private DNS hệ thống từ nhóm localPrefs "tiles" vừa nhập.
     * Trạng thái thật sống trong Settings Provider (`private_dns_mode` /
     * `private_dns_specifier`), file `dns_saved.list` chỉ là danh sách
     * host đã lưu — nhập trước đây chỉ viết lại prefs + file nên DNS hệ
     * thống vẫn là giá trị cũ tới khi người dùng bấm lại. Ánh xạ đúng như
     * ô DnsTile khi bật: mode "hostname" + host hợp lệ thì `dns host`,
     * "off" thì `dns off`, còn lại (opportunistic) thì `dns auto`.
     * Chỉ chạy khi backup có khoá dns_mode trong nhóm tiles.
     */
    private fun reapplyDns(
        local: JSONObject?,
        reapplied: MutableList<String>,
        skipped: MutableList<String>,
    ) {
        val tiles = local?.optJSONObject("tiles") ?: return
        val modeItem = tiles.optJSONObject("dns_mode") ?: return
        val mode = decodeItem("dns_mode", modeItem) as? String ?: return
        ScriptInstaller.awaitReady()
        val args = when (mode) {
            "off" -> "dns off"
            "hostname" -> {
                val hostItem = tiles.optJSONObject("dns_host")
                val host = hostItem?.let { decodeItem("dns_host", it) } as? String
                    ?: ""
                if (!isValidDnsHost(host)) {
                    skipped.add("Private DNS (hostname không hợp lệ: $host)")
                    return
                }
                "dns host $host"
            }
            else -> "dns auto"
        }
        val r = runCatching {
            RootShell.run(ScriptInstaller.sh("tb.sh", args))
        }.getOrNull()
        if (r != null && r.code == 0) reapplied.add("Private DNS")
        else skipped.add("Private DNS (áp lại lỗi)")
    }

    /**
     * Hostname DNS hợp lệ — đúng luật của `tb.sh valid_host` và
     * `TabScreens.validHost`: tên miền (có dấu chấm, mỗi nhãn tối đa 63 ký
     * tự), không dùng IP. Dùng để không đưa hostname hỏng từ file nhập
     * vào `settings put global`.
     */
    internal fun isValidDnsHost(host: String): Boolean {
        val re = Regex(
            "^(?=.{4,253}\$)([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+" +
                "[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\$",
        )
        return re.matches(host) && !host.matches(Regex("^[0-9.]+\$"))
    }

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
        // Remote prefs KHÔNG cùng backing store với file local: app ghi toggle
        // qua LSPosed service vào SQLite của daemon
        // (/data/adb/lspd/config/modules_config.db, bảng configs), còn file
        // local shared_prefs/<nhóm>.xml chỉ là bản sao — riêng nhóm "coogle"
        // file local chỉ có 8 key companion, thiếu 9 toggle. Vì vậy export
        // phải HỢP NHẤT cả hai nguồn: service là nguồn thật, thắng khi khác
        // nhau; file local chỉ lấp những key service thiếu (vd dữ liệu import
        // lúc service chưa bind). Service null/rỗng thì dùng file local như
        // trước. Xem mergeRemoteGroupJson.
        // remoteService() đợi tối đa 2,5s — export luôn chạy trên luồng IO
        // (SettingsSearch gọi qua withContext(Dispatchers.IO)) nên không kẹt UI.
        val service by lazy { remoteService(app) }
        for (group in REMOTE_GROUPS) {
            val localPrefs = app.getSharedPreferences(group, Context.MODE_PRIVATE)
            val servicePrefs = service?.let { runCatching { it.getRemotePreferences(group) }.getOrNull() }
                ?.takeIf { it.all.isNotEmpty() }
            val obj = mergeRemoteGroupJson(group, localPrefs, servicePrefs)
            if (obj != null) remote.put(group, obj) else missing.put(group)
        }
        root.put("remotePrefs", remote)
        if (missing.length() > 0) root.put("missingRemoteGroups", missing)

        // File cấu hình root (đọc bằng su). Phân biệt rõ ba trạng thái:
        // có file (rootFiles), vắng mặt đã kiểm chứng bằng root
        // (missingRootFiles = đang tắt), không đọc được vì thiếu root
        // (unreadableRootFiles = không rõ). Trước đây hai trạng thái sau
        // gộp một, nhập bản xuất thiếu root bị hiểu là tắt hết.
        val rootFiles = JSONObject()
        val missingRoot = JSONArray()
        val unreadableRoot = JSONArray()
        var rootKnown = false
        for (name in ROOT_FILES) {
            val r = RootShell.run(
                "f=/data/adb/quick_toolbox/$name; " +
                    "if [ -f \"\$f\" ]; then cat \"\$f\"; echo __QT_EOF_\$?; " +
                    "elif [ \"\$(id -u 2>/dev/null)\" = 0 ]; then echo __QT_ABSENT__; " +
                    "else echo __QT_UNREADABLE__; fi",
            )
            val out = r.out
            val marker = out.lastIndexOf("__QT_EOF_")
            when {
                marker >= 0 && out.substring(marker).contains("__QT_EOF_0") -> {
                    rootFiles.put(name, out.substring(0, marker).removeSuffix("\n"))
                    rootKnown = true
                }
                out.contains("__QT_ABSENT__") -> {
                    missingRoot.put(name)
                    rootKnown = true
                }
                else -> unreadableRoot.put(name)
            }
        }
        root.put("rootFiles", rootFiles)
        root.put("rootFilesKnown", rootKnown)
        if (missingRoot.length() > 0) root.put("missingRootFiles", missingRoot)
        if (unreadableRoot.length() > 0) root.put("unreadableRootFiles", unreadableRoot)

        // Danh sách kho GitHub đang theo dõi + hàng đợi/lịch sử tải.
        // download_center.json dùng khoá "tracked" (không phải "trackedApps")
        // và "tasks" — xem DownloadModels.saveLocked.
        val dlFile = File(app.filesDir, "download_center.json")
        if (dlFile.isFile) runCatching {
            val dlJson = JSONObject(dlFile.readText())
            val tracked = dlJson.optJSONArray("tracked")
            if (tracked != null) root.put("trackedApps", tracked)
            val tasks = dlJson.optJSONArray("tasks")
            if (tasks != null) root.put("downloadTasks", tasks)
            // Danh sách repo đã bỏ theo dõi đi theo file: khôi phục sang
            // máy mới mà thiếu danh sách này thì repo đã bỏ hồi sinh khi
            // seed/theo dõi lại.
            val untracked = dlJson.optJSONArray("untrackedRepos")
            if (untracked != null) root.put("untrackedRepos", untracked)
        }

        // Meta profile Guard (guard_profile/profile_meta.json trong filesDir).
        // Chỉ sao lưu file meta nhẹ; KHÔNG sao lưu các file *.img (nặng, hàng
        // trăm MB) trong cùng thư mục.
        val guardMetaFile = File(File(app.filesDir, "guard_profile"), "profile_meta.json")
        if (guardMetaFile.isFile) runCatching {
            root.put("guardProfileMeta", JSONObject(guardMetaFile.readText()))
        }

        // File font lời tự chọn (lyric-fonts/<id>.font trong device-protected
        // filesDir): trước đây chỉ sao lưu key custom_lyric_font_id, khôi
        // phục xong lời về font hệ thống vì file font không còn. File font
        // thường chỉ vài MB nên nhét base64 vào JSON được; quá trần thì bỏ
        // qua (giữ hành vi cũ: key vẫn được sao lưu, chỉ mất file font).
        runCatching {
            val fontId = remote.optJSONObject("capsule")
                ?.optJSONObject("custom_lyric_font_id")?.optString("v")
            if (!fontId.isNullOrBlank() &&
                shop.terramoor.github.io.settings.isCustomFontId(fontId)
            ) {
                val fontFile = shop.terramoor.github.io.settings.CustomLyricFontStore
                    .file(app, fontId)
                if (fontFile.isFile && fontFile.length() in 1..MAX_EXPORT_FONT_BYTES) {
                    val bytes = fontFile.readBytes()
                    root.put(
                        "customLyricFont",
                        JSONObject()
                            .put("id", fontId)
                            .put("size", bytes.size)
                            .put("b64", Base64.encodeToString(bytes, Base64.NO_WRAP)),
                    )
                }
            }
        }

        val nameStamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "OnePlusAce3V-cau-hinh-$nameStamp.json" to root.toString(2)
    }

    /**
     * Mã hoá JSON cấu hình xuất ra bằng mật khẩu người dùng tự đặt, cùng
     * cơ chế PBKDF2-HMAC-SHA256 + AES-256-GCM của sao lưu ứng dụng
     * ([BackupCrypto]): reset máy/up ROM sạch vẫn nhập lại được chỉ bằng
     * mật khẩu, quên mật khẩu là không mở được. Bản sao lưu tự động trong
     * máy không đi qua đường này (không lưu mật khẩu nên vẫn là JSON nội
     * bộ như cũ, không rời khỏi bộ nhớ riêng của app).
     */
    fun encryptExport(json: String, password: CharArray): ByteArray =
        BackupCrypto.encryptBytes(json.toByteArray(Charsets.UTF_8), password)

    /** File đã chọn có phải cấu hình mã hoá mật khẩu không. */
    fun isEncryptedExport(bytes: ByteArray): Boolean = BackupCrypto.isEncrypted(bytes)

    /**
     * Giải mã cấu hình mã hoá thành JSON. Sai mật khẩu ném
     * [BackupCrypto.WrongPasswordException] trước khi bất kỳ cấu hình
     * hiện tại nào bị chạm tới; nơi gọi giữ nguyên dữ liệu và cho nhập lại.
     */
    fun decryptExport(bytes: ByteArray, password: CharArray): String =
        BackupCrypto.decryptBytes(bytes, password).toString(Charsets.UTF_8)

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
        // File xuất lúc module chưa bật / LSPosed chưa kết nối sẽ thiếu các
        // nhóm remote — nêu TÊN từng nhóm thiếu để người nhập biết rõ file
        // này không có gì cho các nhóm đó (nhập sẽ giữ nguyên các nhóm này).
        val missing = root.optJSONArray("missingRemoteGroups")
        val missingNote = if (missing != null && missing.length() > 0) {
            val names = (0 until missing.length()).joinToString(", ") { missing.optString(it) }
            " Thiếu nhóm module LSPosed: $names (xuất lúc module chưa bật hoặc LSPosed chưa kết nối — nhập sẽ giữ nguyên các nhóm này)."
        } else ""
        // Ảnh firmware Guard (.img, hàng trăm MB) KHÔNG nằm trong file này:
        // nhập xong profile sẽ trống nếu file .img gốc không còn trên máy.
        // Thiếu root lúc xuất: file cấu hình root không đọc được, nhập sẽ
        // giữ nguyên chặn mạng/giữ sáng hiện tại — nói rõ trước khi nhập.
        val unreadable = root.optJSONArray("unreadableRootFiles")
        val rootNote = when {
            unreadable != null && unreadable.length() > 0 -> {
                val names = (0 until unreadable.length())
                    .joinToString(", ") { unreadable.optString(it) }
                " Thiếu quyền root lúc xuất nên không đọc được file cấu hình root: $names" +
                    " (nhập sẽ giữ nguyên chặn mạng/giữ sáng hiện tại)."
            }
            !root.has("rootFiles") || !root.optBoolean("rootFilesKnown", false) ->
                " Bản này không rõ trạng thái file cấu hình root lúc xuất (thiếu root" +
                    " hoặc bản sao lưu cũ — nhập sẽ giữ nguyên chặn mạng/giữ sáng hiện tại)."
            else -> ""
        }
        val guardNote = if (root.has("guardProfileMeta")) {
            " Ảnh firmware Guard (.img) không nằm trong file này — sau khi nhập, chọn lại file .img cho từng phân vùng (hoặc nạp từ bản Backup trong /sdcard/OnePlus Guard/Backup/)."
        } else ""
        return "Cấu hình OnePlus Ace3V v$ver, xuất lúc $at ($local nhóm cài đặt trong app, $remote nhóm module LSPosed).$missingNote$rootNote$guardNote Nhập sẽ ghi đè cài đặt hiện tại."
    }

    private fun autoBackupFile(ctx: Context) = File(ctx.applicationContext.filesDir, "config_auto_backup.json")

    // Trạng thái hiện tại lưu ngay trước khi khôi phục bản tự động, để
    // khôi phục nhầm vẫn quay lại được (khôi phục bản tự động không còn
    // là đường một chiều ghi đè mất trạng thái đang dùng).
    private fun preRestoreFile(ctx: Context) =
        File(ctx.applicationContext.filesDir, "config_pre_restore_backup.json")

    fun hasPreRestoreBackup(ctx: Context): Boolean = preRestoreFile(ctx).isFile

    fun preRestoreDescribe(ctx: Context): String? {
        val f = preRestoreFile(ctx)
        if (!f.isFile) return null
        return describe(runCatching { f.readText() }.getOrNull() ?: return null)
    }

    /** Lưu trạng thái hiện tại vào ô trước-khôi-phục (ghi qua file tạm). */
    private fun savePreRestoreBackup(ctx: Context): Boolean = runCatching {
        val (_, json) = export(ctx)
        val target = preRestoreFile(ctx)
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(target)) {
            target.writeText(json)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    fun hasAutoBackup(ctx: Context): Boolean = autoBackupFile(ctx).isFile

    /** Mô tả bản sao lưu tự động gần nhất, hoặc null nếu chưa có. */
    fun autoBackupDescribe(ctx: Context): String? {
        val f = autoBackupFile(ctx)
        if (!f.isFile) return null
        return describe(runCatching { f.readText() }.getOrNull() ?: return null)
    }

    /**
     * Bản export mới có "tệ hơn" bản auto-backup cũ không — bản mới thiếu
     * nhóm remote LSPosed mà bản cũ có (vd export lúc module đang
     * tắt/chưa bind), mất trạng thái file root (thiếu root lúc xuất),
     * mất danh sách tải xuống/repo đã bỏ theo dõi, Guard meta hoặc font
     * lời tự chọn mà bản cũ có. Chỉ so sánh tương
     * đối với bản cũ, không định nghĩa "hỏng" tuyệt đối: thiếu nhóm remote
     * cũng có thể là người dùng cố ý tắt module, nhưng khi bản cũ đã có
     * nhóm đó thì giữ bản cũ an toàn hơn là ghi đè bằng bản thiếu.
     * internal để unit test kiểm chứng.
     */
    internal fun newAutoBackupIsWorse(oldText: String?, newText: String): Boolean {
        if (oldText == null) return false
        val oldRoot = runCatching { JSONObject(oldText) }.getOrNull() ?: return false
        val newRoot = runCatching { JSONObject(newText) }.getOrNull() ?: return false
        // Nhóm remote LSPosed: bản mới thiếu nhóm bản cũ có.
        val oldRemote = oldRoot.optJSONObject("remotePrefs")
        val newMissing = newRoot.optJSONArray("missingRemoteGroups")
        if (oldRemote != null && newMissing != null) {
            for (i in 0 until newMissing.length()) {
                val group = newMissing.optString(i)
                val oldGroup = oldRemote.optJSONObject(group)
                if (oldGroup != null && oldGroup.length() > 0) return true
            }
        }
        // File cấu hình root: bản cũ đọc được (có file) mà bản mới không
        // rõ trạng thái root / không đọc được đúng file đó (thiếu root
        // lúc xuất) thì bản mới tệ hơn. File vắng mặt đã kiểm chứng
        // (người dùng tắt thật) không tính là tệ hơn.
        val oldRootFiles = oldRoot.optJSONObject("rootFiles")
        if (oldRootFiles != null && oldRootFiles.length() > 0) {
            if (!newRoot.optBoolean("rootFilesKnown", false)) return true
            val unreadable = newRoot.optJSONArray("unreadableRootFiles")
            if (unreadable != null) {
                for (i in 0 until unreadable.length()) {
                    if (oldRootFiles.has(unreadable.optString(i))) return true
                }
            }
        }
        // Tải xuống: bản cũ có danh sách theo dõi/hàng đợi/repo đã bỏ mà
        // bản mới mất hẳn khoá (file download_center.json không đọc được
        // lúc xuất). Danh sách rỗng tường minh là lựa chọn của người
        // dùng, không tính tệ hơn.
        for (key in listOf("trackedApps", "downloadTasks", "untrackedRepos")) {
            val oldArr = oldRoot.optJSONArray(key)
            if (oldArr != null && oldArr.length() > 0 && !newRoot.has(key)) return true
        }
        // Guard meta + font lời tự chọn: bản cũ có, bản mới mất hẳn.
        if (oldRoot.has("guardProfileMeta") && !newRoot.has("guardProfileMeta")) return true
        if (oldRoot.has("customLyricFont") && !newRoot.has("customLyricFont")) return true
        return false
    }

    /**
     * Tự sao lưu cấu hình hiện tại vào bộ nhớ trong app trước khi nhập cấu
     * hình mới. Ghi qua file tạm rồi đổi tên để không hỏng bản cũ giữa chừng.
     *
     * Guard "không ghi đè bằng bản tệ hơn": nếu bản export mới thiếu nhóm
     * remote mà bản auto-backup cũ có (vd module đang tắt lúc lưu) thì GIỮ
     * bản cũ và vẫn trả true — đường quay lại ("Khôi phục sao lưu gần
     * nhất") còn nguyên, và lần nhập vẫn chạy bình thường. Áp cho cả lưu
     * trước nhập tay lẫn lưu định kỳ (cùng gọi hàm này).
     */
    fun saveAutoBackup(ctx: Context): Boolean = runCatching {
        val (_, json) = export(ctx)
        val target = autoBackupFile(ctx)
        if (target.isFile) {
            val oldText = runCatching { target.readText() }.getOrNull()
            if (newAutoBackupIsWorse(oldText, json)) return@runCatching true
        }
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(target)) {
            target.writeText(json)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    /**
     * Lưu bản sao lưu tự động định kỳ (vd mỗi lần mở màn Cài đặt chính).
     * Chỉ ghi khi chưa có bản nào hoặc bản hiện tại đã cũ hơn [minIntervalMs]
     * để không xuất liên tục mỗi lần mở màn. Trả false khi export thất bại.
     * Trước đây auto-backup chỉ chạy ngay trước một lần nhập thủ công nên
     * máy chưa từng nhập thì không có bản nào để khôi phục.
     */
    fun maybeSaveAutoBackup(ctx: Context, minIntervalMs: Long = 30L * 60L * 1000L): Boolean {
        val f = autoBackupFile(ctx)
        if (f.isFile && System.currentTimeMillis() - f.lastModified() < minIntervalMs) return true
        return saveAutoBackup(ctx)
    }

    /**
     * Khôi phục bản sao lưu tự động gần nhất. Bản sao lưu tự động được GIỮ
     * NGUYÊN sau khi khôi phục (không đổi chỗ như trước) để khôi phục lại
     * lần nữa vẫn về đúng bản đã lưu, thay vì quay lại trạng thái vừa hỏng.
     */
    fun restoreAutoBackup(ctx: Context): Result {
        val f = autoBackupFile(ctx)
        if (!f.isFile) return Result(false, "Chưa có bản sao lưu tự động nào.")
        val text = runCatching { f.readText() }.getOrNull()
            ?: return Result(false, "Không đọc được bản sao lưu tự động, chưa ghi đè gì.")
        if (describe(text) == null) {
            return Result(false, "Bản sao lưu tự động không hợp lệ, chưa ghi đè gì.")
        }
        // Lưu trạng thái hiện tại trước khi ghi đè: khôi phục nhầm vẫn
        // quay lại được bằng "Khôi phục trạng thái trước lần khôi phục
        // gần nhất". Không lưu được thì huỷ khôi phục để an toàn.
        if (!savePreRestoreBackup(ctx)) {
            return Result(
                false,
                "Không lưu được cấu hình hiện tại trước khi khôi phục, đã huỷ để an toàn.",
            )
        }
        val result = import(ctx, text)
        return Result(
            result.ok,
            result.msg + " Cấu hình trước khi khôi phục đã được lưu riêng để quay lại nếu cần.",
        )
    }

    /**
     * Khôi phục trạng thái đã lưu ngay trước lần khôi phục bản tự động
     * gần nhất. Trước khi ghi đè lại lưu trạng thái hiện tại vào ô
     * trước-khôi-phục (đổi chỗ), nên bấm qua lại hai bản vẫn quay về
     * đúng bản trước đó.
     */
    fun restorePreRestoreBackup(ctx: Context): Result {
        val f = preRestoreFile(ctx)
        if (!f.isFile) return Result(false, "Chưa có bản trạng thái trước khôi phục nào.")
        val text = runCatching { f.readText() }.getOrNull()
            ?: return Result(false, "Không đọc được bản trạng thái trước khôi phục, chưa ghi đè gì.")
        if (describe(text) == null) {
            return Result(false, "Bản trạng thái trước khôi phục không hợp lệ, chưa ghi đè gì.")
        }
        if (!savePreRestoreBackup(ctx)) {
            return Result(
                false,
                "Không lưu được cấu hình hiện tại trước khi khôi phục, đã huỷ để an toàn.",
            )
        }
        return import(ctx, text)
    }

    /**
     * Loại khỏi danh sách tracked trong file sao lưu các repo người dùng đã
     * bỏ theo dõi (quyết định bỏ thắng mọi file sao lưu cũ). Chỉ bỏ đúng
     * repo xác định được owner/repo và nằm trong danh sách bỏ theo dõi;
     * mục thiếu owner/repo được giữ nguyên như trước. Hàm thuần để unit
     * test kiểm chứng được.
     */
    internal fun filterUntrackedTracked(
        tracked: JSONArray,
        isUntracked: (owner: String, repo: String) -> Boolean,
    ): JSONArray {
        val kept = JSONArray()
        for (i in 0 until tracked.length()) {
            val obj = tracked.optJSONObject(i) ?: continue
            val owner = obj.optString("owner")
            val repo = obj.optString("repo")
            if (owner.isNotBlank() && repo.isNotBlank() && isUntracked(owner, repo)) continue
            kept.put(obj)
        }
        return kept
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
        // Nhóm remote đã áp vào file local nhưng chưa áp qua service (service
        // chưa bind lúc nhập) — thử lại ở cuối hàm khi service bind xong.
        val pendingRemote = mutableListOf<Pair<String, JSONObject>>()
        // Nhóm remote vừa nhập thành công (local hoặc remote): đánh dấu
        // "đang chờ khởi động lại" để UI hiện đúng giá trị nhưng xám đi
        // (xem PendingReboot) — hook trong app đích chỉ đọc cấu hình lúc
        // tiến trình khởi động nên giá trị mới chưa có tác dụng ngay.
        val importedRemoteGroups = mutableListOf<String>()
        // Nhập có đổi 3 toggle companion Coogle không — để nhắc đồng bộ
        // features.conf (file này không tự viết lại sau import, xem cuối hàm).
        var coogleCompanionImported = false
        var coogleImportedObj: JSONObject? = null
        if (remote != null && remote.length() > 0) {
            for (group in REMOTE_GROUPS) {
                val obj = remote.optJSONObject(group) ?: continue
                if (group == "coogle" &&
                    (obj.has("hey_google") || obj.has("android_auto") || obj.has("live_caption"))
                ) {
                    coogleCompanionImported = true
                    coogleImportedObj = obj
                }
                // Ghi thẳng file local trước: file local KHÔNG cùng backing
                // store với remote prefs (remote sống trong SQLite của daemon
                // LSPosed), nhưng là bản sao dự phòng để service áp lại sau
                // (retryRemoteGroups) và để UI đọc khi service chưa bind.
                val localPrefs = app.getSharedPreferences(group, Context.MODE_PRIVATE)
                val localOk = applyPrefs(localPrefs, obj, group)
                // Kênh service (nếu đang bind): cập nhật luôn snapshot trong
                // bộ nhớ của daemon để hook nhận ngay không cần khởi động lại.
                val remotePrefs = service?.let { runCatching { it.getRemotePreferences(group) }.getOrNull() }
                val remoteOk = remotePrefs?.let { applyPrefs(it, obj, group) } ?: false
                if (localOk || remoteOk) {
                    done.add(group)
                    importedRemoteGroups.add(group)
                    if (group == "capsule") {
                        runCatching {
                            // Báo SystemUI đọc lại cài đặt Fluid Cloud ngay, kể
                            // cả khi service chưa bind (đọc từ file local vừa
                            // nhập): trước đây chỉ publish khi remoteOk nên
                            // nhập lúc module chưa bind thì SystemUI giữ
                            // capsule cũ tới khi khởi động lại máy.
                            val effectivePrefs = remotePrefs ?: localPrefs
                            val settings = shop.terramoor.github.io.settings.CapsuleSettings.read(effectivePrefs)
                            shop.terramoor.github.io.settings.CapsuleSettingsUpdate.publish(app, settings)
                            // Gương fluid_enabled phải theo công tắc tổng vừa
                            // nhập: syncAll() cuối import đẩy chính gương này
                            // sang system_server, gương cũ sai thì Fluid vẫn
                            // tắt dù capsule.enabled đã về đúng.
                            val mirror = shop.terramoor.github.io.settings.BuiltinLyricsConfig.read(app)
                            if (mirror.fluidEnabled != settings.enabled) {
                                shop.terramoor.github.io.settings.BuiltinLyricsConfig.setFluidEnabled(app, settings.enabled)
                            }
                        }
                        if (localOk && !remoteOk) {
                            // Service chưa bind: xếp hàng ghi lại bền vững khi
                            // service bind (CapsuleRemoteSync, mẫu
                            // AdBlockRemoteSync) — lưới 30 giây không đủ khi
                            // module bật muộn sau lúc nhập.
                            runCatching { CapsuleRemoteSync.sync(app, obj) }
                        }
                    }
                    if (localOk && !remoteOk) pendingRemote.add(group to copyGroupJson(obj))
                } else {
                    skipped.add(group)
                }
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
                importedRemoteGroups.add(MOD_SETTINGS)
                runCatching {
                    tw.fatminmin.xposed.minminguard.next.SettingsUriGrantManager
                        .syncAsync(app, modPrefs)
                }
                val remoteMod = service?.let {
                    runCatching { it.getRemotePreferences(MOD_SETTINGS) }.getOrNull()
                }
                if (remoteMod == null || !applyPrefs(remoteMod, modObj, MOD_SETTINGS)) {
                    // Remote chưa áp được (service chưa bind lúc nhập): xếp
                    // hàng ghi lại khi service bind — cùng cơ chế AdBlockScreen
                    // dùng khi bấm Lưu (AdBlockRemoteSync giữ prefs chờ bind
                    // rồi ghi toàn bộ local lên remote). Đường Zygisk đọc
                    // local nên không bị ảnh hưởng trong lúc chờ.
                    runCatching {
                        net.rainview.colortweaks.ui.screens.AdBlockRemoteSync.sync(modPrefs)
                    }
                    skipped.add("$MOD_SETTINGS (remote — sẽ áp lại khi LSPosed kết nối)")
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

        // Áp lại trạng thái THẬT của các cờ root vừa khôi phục file: chỉ
        // viết lại file thì chưa đủ, vì trạng thái thật sống ở rule
        // iptables/cmd đang chạy (chặn mạng), setting hệ thống (giữ sáng)
        // và Private DNS hệ thống — nhập trước đây bỏ qua bước này nên sau
        // nhập công tắc vẫn hiện trạng thái cũ tới khi khởi động lại máy.
        // Backup không có thông tin root thì không đụng trạng thái hiện
        // tại và báo rõ trong kết quả. Đường lệnh đúng như khi
        // người dùng bấm công tắc trên UI (Tiles / TabScreens).
        // Kết quả áp lại trạng thái thật ghi riêng, không cho vào `done`
        // để không làm sai số đếm "(N nhóm)" trong thông báo nhập.
        val reapplied = mutableListOf<String>()
        // File cờ vắng mặt đã kiểm chứng = đang tắt: xoá file cờ trên máy
        // để UI/boot không còn thấy trạng thái bật cũ (trước đây chỉ áp
        // chiều tắt live, file cờ vẫn nằm lại). Không rõ trạng thái thì
        // không đụng file nào.
        if (root.optBoolean("rootFilesKnown", false)) {
            val missing = root.optJSONArray("missingRootFiles")
            if (missing != null) for (name in ROOT_FILES) {
                var listed = false
                for (i in 0 until missing.length()) {
                    if (missing.optString(i) == name) listed = true
                }
                if (listed && rootFiles?.has(name) != true) {
                    runCatching {
                        RootShell.run("rm -f /data/adb/quick_toolbox/$name")
                    }
                }
            }
        }
        if (rootFiles != null || root.has("missingRootFiles") ||
            root.has("unreadableRootFiles")
        ) {
            reapplyLiveRootState(root, reapplied, skipped)
            reapplyDns(local, reapplied, skipped)
        } else {
            skipped.add(
                "chặn mạng/giữ sáng (bản sao lưu không có thông tin file root — " +
                    "giữ nguyên trạng thái hiện tại)",
            )
        }

        // Danh sách kho GitHub đang theo dõi + hàng đợi/lịch sử tải.
        // download_center.json dùng khoá "tracked" (không phải "trackedApps").
        val tracked = root.optJSONArray("trackedApps")
        val tasks = root.optJSONArray("downloadTasks")
        val importedUntracked = root.optJSONArray("untrackedRepos")
        if (tracked != null || tasks != null || importedUntracked != null) runCatching {
            val dlFile = File(app.filesDir, "download_center.json")
            val cur = if (dlFile.isFile) runCatching { JSONObject(dlFile.readText()) }.getOrNull() ?: JSONObject() else JSONObject()
            // Repo đã bỏ theo dõi: hợp nhất quyết định của máy hiện tại
            // với danh sách trong file sao lưu (union) rồi mới lọc tracked
            // — khôi phục sang máy mới không hồi sinh repo đã bỏ, nhập
            // file cũ không xoá quyết định bỏ mới hơn trên máy này.
            val mergedUntracked = mergeUntrackedRepos(
                cur.optJSONArray("untrackedRepos"),
                importedUntracked,
            )
            cur.put("untrackedRepos", mergedUntracked)
            if (importedUntracked != null) done.add("untrackedRepos")
            if (tracked != null) {
                val untrackedSet = (0 until mergedUntracked.length())
                    .map { mergedUntracked.optString(it) }.toSet()
                val kept = filterUntrackedTracked(tracked) { owner, repo ->
                    "${owner.lowercase(Locale.ROOT)}/${repo.lowercase(Locale.ROOT)}" in
                        untrackedSet ||
                        net.rainview.colortweaks.download.DownloadStore
                            .isUntracked(owner, repo)
                }
                cur.put("tracked", kept)
                done.add("trackedApps")
            }
            if (tasks != null) {
                cur.put("tasks", tasks)
                done.add("downloadTasks")
            }
            if (!cur.has("tasks")) cur.put("tasks", JSONArray())
            // Luôn ghi cờ seed: file do import ghi mà thiếu cờ sẽ khiến lần
            // mở app sau seed lại cả 14 repo mặc định, hồi sinh repo vừa bỏ.
            // "untrackedRepos" vừa hợp nhất ở trên được giữ nguyên.
            cur.put("builtin_seeded_v1", true)
            dlFile.writeText(cur.toString())
            // Nạp lại DownloadStore từ file vừa ghi (xem reload()): import
            // trước đây chỉ ghi đĩa, store giữ danh sách cũ trong bộ nhớ —
            // tab Cập nhật hiện sai, và lần lưu sau (updateTracked/
            // saveLocked từ checkAll khi mở tab, hoặc ngay sau nhập qua
            // refreshAllPanes() → doRefresh()) ghi đè file vừa nhập bằng
            // danh sách cũ, mất luôn repo vừa nhập. import() chạy trên
            // luồng IO và return trước khi afterConfigApplied() gọi
            // onConfigImported(), nên reload đồng bộ tại đây chặn được
            // mọi lần lưu sau nhập. Repo đã bỏ theo dõi vẫn được lọc ở
            // trên (filterUntrackedTracked) và untrackedRepos trong file
            // được reload giữ nguyên.
            runCatching {
                net.rainview.colortweaks.download.DownloadStore.reload(app)
            }
        }.onFailure {
            if (tracked != null) skipped.add("trackedApps")
            if (tasks != null) skipped.add("downloadTasks")
            if (importedUntracked != null) skipped.add("untrackedRepos")
        }

        // Meta profile Guard (chỉ file meta, không khôi phục file *.img).
        // File .img nặng hàng trăm MB nên không nằm trong file backup: sau
        // khi nhập meta, kiểm tra từng phân vùng còn file .img trên máy
        // không — thiếu thì báo rõ để Hung chọn lại file, thay vì để profile
        // hiện trống lặng lẽ (GuardProfileManager.loadProfile bỏ qua mục meta
        // khi file thiếu).
        val guardMeta = root.optJSONObject("guardProfileMeta")
        if (guardMeta != null) runCatching {
            val dir = File(app.filesDir, "guard_profile").apply { mkdirs() }
            File(dir, "profile_meta.json").writeText(guardMeta.toString())
            done.add("guardProfileMeta")
            val missingImg = mutableListOf<String>()
            val keys = guardMeta.keys()
            while (keys.hasNext()) {
                val partition = keys.next()
                val img = File(dir, "$partition.img")
                if (!img.isFile || img.length() <= 0L) missingImg.add(partition)
            }
            if (missingImg.isNotEmpty()) {
                skipped.add(
                    "guardProfile .img (thiếu: ${missingImg.joinToString(", ")} — " +
                        "chọn lại file .img cho từng phân vùng)",
                )
            }
        }.onFailure { skipped.add("guardProfileMeta") }

        // File font lời tự chọn (sidecar base64 "customLyricFont", xem
        // export): khôi phục file về lyric-fonts/<id>.font để lời không về
        // font hệ thống sau khi nhập.
        val customFont = root.optJSONObject("customLyricFont")
        if (customFont != null) {
            val fontId = customFont.optString("id")
            val fontB64 = customFont.optString("b64")
            val fontBytes = runCatching {
                if (fontB64.isBlank()) null
                else Base64.decode(fontB64, Base64.DEFAULT)
            }.getOrNull()
            val restored = fontBytes != null &&
                (!customFont.has("size") || customFont.optInt("size", -1) == fontBytes.size) &&
                runCatching {
                    shop.terramoor.github.io.settings.CustomLyricFontStore
                        .restore(app, fontId, fontBytes)
                }.getOrDefault(false)
            if (restored) done.add("customLyricFont") else skipped.add("customLyricFont")
        }

        // Đẩy live trạng thái Fluid Cloud sang system_server: ghi lại
        // files/universal_bound_packages.json từ bound_packages vừa nhập
        // (hook đọc file này lúc khởi động nên file cũ thắng cả sau reboot)
        // và phát ACTION_UPDATE_PLAYER_BINDINGS /
        // ACTION_UPDATE_SOURCE_CONFIG để hook đổi ngay không cần reboot.
        // Chỉ chạy khi file nhập có nhóm Fluid (capsule / nguồn lời /
        // bound_packages) để không đẩy lại trạng thái cũ vô cớ. Chạy trên
        // luồng IO của import như reapplyLiveRootState.
        val fluidGroups = setOf(
            "capsule", "lyrics_sources",
            "LyricSourceSettingsActivity", "universal_bindings",
        )
        if (done.any { it in fluidGroups }) {
            runCatching {
                shop.terramoor.github.io.settings.BuiltinLyricsConfig.syncAll(app)
                reapplied.add("lời Fluid Cloud")
            }
        }

        // Áp thật 3 công tắc companion Coogle vừa nhập xuống companion
        // (features.conf) ngay, đúng đường lệnh tắt/bật tay: nhập trước đây
        // chỉ ghi prefs nên công tắc Hey Google hiện bật mà trạng thái thật
        // chưa áp, refresh() đánh dấu hey_blocked và tắt màn hình không gọi
        // được Ok Google tới khi người dùng tắt/bật tay + khởi động lại.
        var coogleCompanionApplied = false
        if (coogleCompanionImported) {
            val localCoogle = app.getSharedPreferences("coogle", Context.MODE_PRIVATE)
            val remoteCoogle = service?.let {
                runCatching { it.getRemotePreferences("coogle") }.getOrNull()
            }
            runCatching {
                io.github.zopulus.coogle.CompanionSettings.INSTANCE.applyImported(
                    app,
                    remoteCoogle ?: localCoogle,
                    localCoogle.getBoolean("hey_google", false),
                    localCoogle.getBoolean("android_auto", false),
                    localCoogle.getBoolean("live_caption", false),
                )
            }.onSuccess {
                coogleCompanionApplied = true
                reapplied.add("công tắc companion Coogle (Hey Google/Android Auto/Live Caption)")
                // Obj chờ retry remote phải mang giá trị đã áp thật, không
                // ghi lại hey_blocked/companion_ready cũ của file sao lưu.
                // Giữ dạng {"t","v"}: ghi Boolean trần làm hỏng cả nhóm
                // coogle khi service bind muộn (lỗi v1.8.6).
                coogleImportedObj?.let { markCoogleCompanionApplied(it) }
                pendingRemote.firstOrNull { it.first == "coogle" }
                    ?.let { markCoogleCompanionApplied(it.second) }
            }.onFailure {
                skipped.add("công tắc companion Coogle (chưa áp được xuống companion)")
            }
        }

        // FCMfix: báo tiến trình đã hook đọc lại cấu hình ngay như khi
        // bấm lưu trong màn FCMfix; thiếu broadcast này thì công tắc vừa
        // nhập chỉ có tác dụng sau khởi động lại. Áp muộn qua service
        // (retryRemoteGroups) cũng gửi lại broadcast khi bind xong.
        if ("config" in done) {
            notifyFcmfixConfigChanged(app)
            reapplied.add("FCMfix")
        }

        // Lưới an toàn: nhóm remote đã áp vào file local nhưng chưa áp qua
        // service (service chưa bind lúc nhập) — thử lại khi service bind.
        if (pendingRemote.isNotEmpty()) retryRemoteGroups(app, pendingRemote)

        // Đánh dấu các nhóm remote vừa nhập là "đang chờ khởi động lại"
        // (hook trong app đích chỉ đọc cấu hình lúc khởi động) và nạp lại
        // trạng thái hiển thị của module từ prefs vừa nhập để công tắc hiện
        // đúng ngay, không phải chờ khởi động lại mới hiện đúng.
        if (importedRemoteGroups.isNotEmpty()) {
            runCatching { PendingReboot.mark(app, importedRemoteGroups) }
            runCatching {
                net.rainview.colortweaks.config.XposedBridgeState.refreshFromPrefs()
            }
            // Nạp lại hiển thị Fluid ngay sau nhập (đọc RemotePreferences
            // mới từ daemon, không dùng snapshot đã cache) để màn Fluid
            // hiện đúng trạng thái vừa nhập mà không cần mở lại hay reboot.
            // refresh() tự xử lý khi service chưa bind (đọc file local).
            runCatching {
                shop.terramoor.github.io.settings.ColorLyricBridge.refresh()
            }
        }

        val msg = buildString {
            append("Đã nhập cấu hình (${done.size} nhóm).")
            if (reapplied.isNotEmpty()) append(" Đã áp lại trạng thái thật: ${reapplied.joinToString(", ")}.")
            if (skipped.isNotEmpty()) append(" Chưa áp được: ${skipped.joinToString(", ")} (LSPosed chưa kết nối hoặc chưa có root).")
            if (importedRemoteGroups.isNotEmpty()) {
                append(" Công tắc vừa nhập đã hiện đúng; công tắc nào xám đi thì khởi động lại máy để có tác dụng.")
            }
            if (coogleCompanionImported && !coogleCompanionApplied) {
                append(" Coogle: chưa áp được công tắc companion xuống companion, kiểm tra root/companion rồi nhập lại.")
            }
            append(" Khởi động lại máy để mọi hook đọc cấu hình mới.")
        }
        return Result(done.isNotEmpty(), msg)
    }
}
