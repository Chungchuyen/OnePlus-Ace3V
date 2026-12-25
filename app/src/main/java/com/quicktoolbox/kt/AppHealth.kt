package com.quicktoolbox.kt

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Kiểm tra sức khỏe app một chạm (v2.6.6): chỉ chạy khi người dùng bấm nút
 * trong Cài đặt, không chạy nền. Trả JSON cho webroot hiển thị từng dòng
 * trạng thái ok/warn/bad/info kèm chi tiết tiếng Việt.
 */
object AppHealth {
    private val EXPECTED_SCOPES = listOf(
        "system",
        "com.oplus.battery",
        "com.android.systemui",
        "com.android.settings",
        "com.android.launcher",
        "com.google.android.googlequicksearchbox",
        "com.oplus.wallpapers",
        "com.oplus.camera",
        "com.oplus.gesture",
        "com.oplus.wirelesssettings",
        "com.google.android.apps.walletnfcrel",
        "com.android.packageinstaller",
        "com.oplus.screenshot",
        "com.oplus.notificationmanager",
    )

    private val SOURCE_NAMES = mapOf(
        "QQ" to "QQ Music",
        "NETEASE" to "NetEase",
        "KUGOU" to "Kugou",
        "APPLE_MUSIC" to "Apple Music",
        "LRCLIB" to "LRCLIB",
        "LYRICSPLUS" to "LyricsPlus",
        "UNISON" to "Unison",
        "LRC_RED" to "LRC Red",
        "KARALYR" to "KaraLyr",
        "AMLL" to "AMLL",
        "AMLL_BETA" to "AMLL Beta",
        "LUNABEAT" to "LunaBeat",
    )

    private fun row(rows: JSONArray, label: String, status: String, detail: String) {
        rows.put(JSONObject().put("label", label).put("status", status).put("detail", detail))
    }

    private fun fmtBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    /** Dung lượng file cache lời trong /data/system (cần root mới đọc được). */
    fun lyricCacheBytes(): Long? {
        val r = RootShell.run(
            "stat -c %s /data/system/colorlyric_universal_lyric_cache.db " +
                "/data/system/colorlyric_universal_lyric_cache.db-wal " +
                "/data/system/colorlyric_universal_lyric_cache.db-shm " +
                "/data/system/colorlyric_universal_lyric_cache.json 2>/dev/null; " +
                "du -sb /data/system/colorlyric_artwork 2>/dev/null | cut -f1",
            8000,
        )
        if (r.code != 0 && r.out.isBlank()) return null
        val sizes = r.out.lines().mapNotNull { it.trim().toLongOrNull() }
        return if (sizes.isEmpty()) 0L else sizes.sum()
    }

    /**
     * Dọn cache lời: xoá bìa trong app ngay tại đây, phần cache lời và bìa
     * ở /data/system qua broadcast sẵn có của lõi Fluid Cloud
     * (system_server xử lý).
     */
    fun clearLyricCache(ctx: Context) {
        runCatching {
            shop.terramoor.github.io.settings.BuiltinLyricsEvents
                .clearAllCovers(ctx.applicationContext)
        }
        ctx.sendBroadcast(
            Intent("shop.terramoor.github.io.builtinlyrics.ACTION_CLEAR_CACHE")
                .setPackage("android")
        )
    }

    fun check(ctx: Context): String {
        val app = ctx.applicationContext
        val rows = JSONArray()

        val pi = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        row(
            rows, "Bản app", "info",
            "OnePlus Ace3V v${pi?.versionName ?: "?"} (${pi?.longVersionCode ?: 0})",
        )

        val root = RootShell.run("id -u", 8000)
        val hasRoot = root.code == 0 && root.out.trim() == "0"
        row(
            rows, "Root", if (hasRoot) "ok" else "bad",
            if (hasRoot) "Đã có quyền root" else "Chưa có root hoặc chưa cấp quyền cho app",
        )

        val state = net.rainview.colortweaks.config.XposedBridgeState
        runCatching { state.init(app) }
        runCatching { state.awaitRemotePrefs(2500) }
        runCatching { state.refreshActiveScopes() }
        val service = state.service
        if (service == null) {
            row(rows, "LSPosed", "bad", "Chưa kết nối được LSPosed (module chưa bật hoặc chưa khởi động lại)")
            row(rows, "Phạm vi LSPosed", "warn", "Chưa kiểm tra được, cần đủ ${EXPECTED_SCOPES.size} phạm vi")
        } else {
            val fw = state.hostFrameworkInfo
            row(
                rows, "LSPosed", "ok",
                if (fw != null) "Đã kết nối ${fw.first} ${fw.second} (API ${fw.third})" else "Đã kết nối",
            )
            val active = state.activeScopes
            if (active == null) {
                row(rows, "Phạm vi LSPosed", "warn", "Chưa đọc được danh sách phạm vi, cần đủ ${EXPECTED_SCOPES.size}")
            } else {
                val missing = EXPECTED_SCOPES.filter { it !in active }
                if (missing.isEmpty()) {
                    row(rows, "Phạm vi LSPosed", "ok", "Đủ ${EXPECTED_SCOPES.size}/${EXPECTED_SCOPES.size} phạm vi")
                } else {
                    row(
                        rows, "Phạm vi LSPosed", "warn",
                        "Thiếu ${missing.size}/${EXPECTED_SCOPES.size}: ${missing.joinToString(", ")}",
                    )
                }
            }
        }

        val engine = runCatching {
            net.rainview.colortweaks.download.VideoEngineClient.refresh(app, requestStatus = false)
        }.getOrNull()
        when {
            engine == null -> row(rows, "Video Engine", "warn", "Chưa kiểm tra được companion")
            !engine.installed -> row(rows, "Video Engine", "warn", "Chưa cài companion tải video")
            !engine.enabled -> row(rows, "Video Engine", "warn", "Companion đang bị tắt (v${engine.versionName})")
            !engine.signatureMatches -> row(rows, "Video Engine", "bad", "Chữ ký companion không khớp app chính (v${engine.versionName})")
            else -> row(rows, "Video Engine", "ok", "Đã cài v${engine.versionName}, chữ ký khớp")
        }

        val sources = runCatching {
            val raw = app.getSharedPreferences("lyrics_sources", Context.MODE_PRIVATE)
                .getString("priority", null)
            if (raw == null) listOf("QQ", "NETEASE", "KUGOU", "APPLE_MUSIC")
            else {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())
        row(
            rows, "Nguồn lời Fluid Cloud",
            if (sources.isEmpty()) "warn" else "ok",
            if (sources.isEmpty()) "Chưa chọn nguồn lời nào"
            else sources.joinToString(" → ") { SOURCE_NAMES[it] ?: it },
        )

        val cacheBytes = if (hasRoot) lyricCacheBytes() else null
        row(
            rows, "Cache lời bài hát",
            if (cacheBytes == null) "warn" else "info",
            if (cacheBytes == null) "Chưa đọc được dung lượng (cần root)"
            else "${fmtBytes(cacheBytes)} (tự giới hạn khi ghi mới)",
        )

        return JSONObject()
            .put("rows", rows)
            .put("cacheBytes", cacheBytes ?: -1L)
            .put("hasAutoBackup", ConfigBackup.hasAutoBackup(app))
            .toString()
    }
}
