package com.quicktoolbox.kt.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.AppHealth
import com.quicktoolbox.kt.ConfigBackup
import com.quicktoolbox.kt.RootShell
import com.quicktoolbox.kt.ScriptInstaller
import com.quicktoolbox.kt.UiPrefs
import com.quicktoolbox.kt.UpdateManager
import com.quicktoolbox.kt.guard.GuardActivity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lớp hành động native thay cầu nối WebView ([com.quicktoolbox.kt.Bridge] +
 * phần hành động trong MainActivity) cho khung Compose OnePlus Ace3V.
 *
 * Logic chép nguyên từ Bridge/MainActivity, chỉ bỏ WebView/JavascriptInterface:
 * cùng intent/extra khi mở module, cùng whitelist pref tìm kiếm, cùng hộp
 * thoại/toast/chuỗi thông báo, cùng mã yêu cầu chọn file (77/78/79). Khác biệt
 * duy nhất so với bản WebView:
 *  - callback JS (tên hàm trên window) thành lambda Kotlin, vẫn gọi trên
 *    luồng UI như trước (runOnUiThread);
 *  - `web.loadUrl("https://quicktoolbox.local/index.html")` sau khi nhập cấu
 *    hình / khôi phục sao lưu / quay về bản gốc / nhập bản cập nhật thành
 *    [onReload] để màn Compose tự đọc lại trạng thái;
 *  - setUiPref trả Boolean của UiPrefs.write (Bridge bỏ qua giá trị này).
 *
 * Cách dùng ở Activity chủ (ComposeMainActivity):
 *  - tạo một lần: `private val actions by lazy { NativeActions(this) { /* đọc lại UiPrefs/trạng thái */ } }`
 *  - onCreate: [startScriptInstall] (thay đoạn beginInstall/ensure hiện tại),
 *    rồi [handleIntent] với intent mở app; onNewIntent cũng gọi [handleIntent].
 *  - onActivityResult: chuyển cho [handleActivityResult] trước; hàm trả true
 *    nếu đã xử lý (đúng một trong ba mã REQ_*), false nếu không phải của lớp này.
 *
 * Không giữ tham chiếu WebView, không chạy nền: mọi Thread ở đây đều do
 * người dùng bấm (exec/healthCheck/xuất-nhập cấu hình/cài scripts lúc mở app)
 * giống hệt bản cũ.
 */
class NativeActions(
    private val act: Activity,
    private val onReload: () -> Unit = {},
) {
    // ---------- Root ----------

    /**
     * Chạy lệnh root bất đồng bộ (thay Bridge.exec của KernelSU WebUI).
     * Chờ cài scripts xong như trước; [callback] nhận (mã thoát, stdout,
     * stderr) trên luồng UI. Tham số `options` của bản JS không dùng nên bỏ.
     */
    fun exec(cmd: String, callback: (code: Int, out: String, err: String) -> Unit) {
        Thread {
            ScriptInstaller.awaitReady() // chờ cài scripts xong (giao diện đã hiện trước)
            val r = RootShell.run(cmd)
            act.runOnUiThread { callback(r.code, r.out, r.err) }
        }.start()
    }

    fun toast(msg: String) {
        act.runOnUiThread { Toast.makeText(act, msg, Toast.LENGTH_SHORT).show() }
    }

    /**
     * Mở giao diện NGAY, cài scripts bằng root chạy song song (lần đầu hiện
     * hộp thoại cấp quyền) — chép từ MainActivity.start() bỏ loadUrl. Lệnh
     * root từ giao diện chờ cài xong qua ScriptInstaller.awaitReady ([exec])
     * nên không chạy nhầm scripts cũ.
     */
    fun startScriptInstall() {
        ScriptInstaller.beginInstall()
        Thread {
            val o = try { ScriptInstaller.ensure(act) } catch (_: Exception) { ScriptInstaller.Outcome(false, false) }
            if (o.bootHelperCreated) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Đã tạo module khởi động nhỏ (quick_toolbox_boot) để áp dụng khôi phục LSPosed")
                act.runOnUiThread {
                    Toast.makeText(act, "Đã tạo module khởi động nhỏ (quick_toolbox_boot) để áp dụng khôi phục LSPosed; khởi động lại máy để có hiệu lực", Toast.LENGTH_LONG).show()
                }
            }
            if (o.companionsUpdated.isNotEmpty()) {
                val names = o.companionsUpdated.joinToString(", ")
                ActivityLog.record(act, ActivityLog.SRC_APP, "Đã tự cập nhật $names lên version app; khởi động lại máy để áp dụng")
                act.runOnUiThread {
                    Toast.makeText(act, "Đã tự cập nhật $names lên version app; khởi động lại máy để áp dụng", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------- Mở module (cùng intent/extra/hiệu ứng như Bridge) ----------

    /** Mở màn OnePlus Guard (Compose) bằng hiệu ứng trượt/mờ cùng app chính. */
    fun openGuard() {
        act.runOnUiThread {
            try {
                act.startActivity(Intent().setClassName(act.packageName, "com.quicktoolbox.kt.guard.GuardActivity"))
                GuardActivity.applyQtOpenTransition(act)
            } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Không mở được OnePlus Guard: ${e.message}", true)
                Toast.makeText(act, "Không mở được OnePlus Guard: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Mở màn FCMfix ColorOS (module LSPosed gộp trong app) bằng cùng hiệu ứng như Guard. */
    fun openFcmFix() {
        act.runOnUiThread {
            try {
                act.startActivity(Intent().setClassName(act.packageName, "com.kooritea.fcmfix.MainActivity"))
                GuardActivity.applyQtOpenTransition(act)
            } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Không mở được FCMfix ColorOS: ${e.message}", true)
                Toast.makeText(act, "Không mở được FCMfix ColorOS: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Mở màn ColorTweaks (module LSPosed gộp trong app) bằng cùng hiệu ứng như Guard. */
    fun openColorTweaks() = openColorTweaksRoute("home", "")

    /**
     * Mở đúng mục ColorTweaks từ thanh tìm kiếm toàn app ở app chính.
     * route: home/inxlocker/luckytool/system/settings/moduleSettings;
     * route cũ downloads chuyển về tab Tải xuống chính (tab là tab con
     * downloads/updates/done/settings). Giá trị lạ bị đưa về home/rỗng
     * đúng như Bridge.
     */
    fun openColorTweaksRoute(route: String, tab: String) {
        act.runOnUiThread {
            try {
                if (route.trim().lowercase() == "downloads") {
                    val safeTab = tab.trim().lowercase()
                    val intent = Intent()
                        .setClassName(act.packageName, "com.quicktoolbox.kt.ComposeMainActivity")
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra("qt_tab", "dl")
                        .putExtra(
                            "qt_downloads_tab",
                            if (safeTab == "settings") "downloads" else safeTab
                        )
                        .putExtra("qt_downloads_settings", safeTab == "settings")
                    act.startActivity(intent)
                    return@runOnUiThread
                }
                val safeRoute = route.trim().lowercase()
                    .takeIf { it in setOf("home", "inxlocker", "luckytool", "system", "settings", "modulesettings", "maintenance", "statusbarhider", "adblock", "companions", "credits") }
                    ?: "home"
                val safeTab = tab.trim().lowercase()
                    .takeIf { it in setOf("downloads", "updates", "done", "settings") }
                    .orEmpty()
                val intent = Intent()
                    .setClassName(act.packageName, "net.rainview.colortweaks.MainActivity")
                    .putExtra("qt_colortweaks_route", safeRoute)
                    .putExtra("qt_colortweaks_tab", safeTab)
                act.startActivity(intent)
                GuardActivity.applyQtOpenTransition(act)
            } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Không mở được ColorTweaks: ${e.message}", true)
                Toast.makeText(act, "Không mở được ColorTweaks: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Mở màn Lời bài hát Fluid Cloud riêng (cạnh Guard trong Premium). */
    fun openFluid() {
        act.runOnUiThread {
            try {
                val intent = Intent()
                    .setClassName(act.packageName, "com.quicktoolbox.kt.guard.FluidActivity")
                act.startActivity(intent)
                GuardActivity.applyQtOpenTransition(act)
            } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Không mở được Lời bài hát Fluid Cloud: ${e.message}", true)
                Toast.makeText(act, "Không mở được Lời bài hát Fluid Cloud: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Tên cũ (webroot bản trước): vẫn mở màn Fluid riêng. */
    fun openGuardCustomize() = openFluid()

    /** Mở màn Coogle (module LSPosed gộp trong app) bằng cùng hiệu ứng như Guard. */
    fun openCoogle() {
        act.runOnUiThread {
            try {
                act.startActivity(Intent().setClassName(act.packageName, "io.github.zopulus.coogle.MainActivity"))
                GuardActivity.applyQtOpenTransition(act)
            } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Không mở được Coogle: ${e.message}", true)
                Toast.makeText(act, "Không mở được Coogle: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Điều khiển nhanh trong kết quả tìm kiếm toàn app ----------
    // Whitelist cứng như Bridge: chỉ đọc/ghi đúng các key dưới đây,
    // không ghi key tuỳ ý.
    private val ctBoolKeys = setOf(
        "sys_disable_app_start_confirm", "sys_disable_mini_program_confirm",
        "settings_default_show_system_apps", "settings_show_app_size",
        "settings_disable_app_without_password",
        "inx_enabled", "inx_intercept_uninstall", "inx_intercept_session", "inx_force_component",
        "lt_clock", "lt_network_bold", "lt_cc_clock_second", "lt_cc_progress_percent", "lt_ringer_tile", "lt_rotate_button", "lt_high_volume_warning", "lt_disable_system_apps", "lt_unlock_restricted", "lt_custom_language", "lt_settings_extra_entries", "lt_app_details", "lt_copy_details", "lt_clone_jump", "lt_market_jump", "lt_apk_info", "lt_long_press_menu", "lt_badges", "lt_volume_percent", "lt_headphone_warning", "lt_long_screenshot", "lt_notification_limit",
    )
    private val ctIntKeys = mapOf(
        "settings_ota_card_mode" to (0..2),
        "settings_system_update_mode" to (0..2),
    )
    private val downloadBoolKeys = setOf("wifi_only", "auto_install_apk", "auto_unzip", "check_on_open")
    private val fcmBoolKeys = setOf("autoAllowFcm", "disableAutoCleanNotification", "includeIceBoxDisableApp")

    private fun serviceFluidPrefs(): android.content.SharedPreferences? {
        val state = net.rainview.colortweaks.config.XposedBridgeState
        runCatching { state.init(act) }
        val service = state.service ?: return null
        return runCatching {
            // Nhóm prefs remote của Color-lyric (CapsuleSettings.GROUP).
            service.getRemotePreferences("capsule")
        }.getOrNull()
    }

    /** Trạng thái thật cho switch/select trong kết quả tìm kiếm (JSON như Bridge). */
    fun searchPrefs(): String {
        val out = JSONObject()
        runCatching { net.rainview.colortweaks.config.XposedBridgeState.init(act) }
        val ctPrefs = net.rainview.colortweaks.config.XposedBridgeState.remotePrefs
        out.put("ctReady", ctPrefs != null)
        val ct = JSONObject()
        if (ctPrefs != null) {
            ctBoolKeys.forEach { ct.put(it, ctPrefs.getBoolean(it, false)) }
            ctIntKeys.keys.forEach { key ->
                val v = if (key == "settings_ota_card_mode") {
                    net.rainview.colortweaks.config.PrefKeys.readOtaCardMode(ctPrefs)
                } else ctPrefs.getInt(key, 0).coerceIn(0, 2)
                ct.put(key, v)
            }
        }
        out.put("ct", ct)
        // Bridge gọi serviceFluidPrefs() ba lần; giữ một lần lấy để fluid và
        // fluidReady luôn nhất quán, nội dung JSON không đổi.
        val fluidPrefs = serviceFluidPrefs()
        val fluid = JSONObject()
        if (fluidPrefs != null) {
            fluid.put("enabled", fluidPrefs.getBoolean("enabled", true))
            fluid.put("lyric_tint_enabled", fluidPrefs.getBoolean("lyric_tint_enabled", true))
        }
        out.put("fluidReady", fluidPrefs != null)
        out.put("fluid", fluid)
        val dlPrefs = act.getSharedPreferences("colortweaks_downloads", Context.MODE_PRIVATE)
        val dl = JSONObject()
        downloadBoolKeys.forEach { key ->
            dl.put(key, dlPrefs.getBoolean(key, key == "auto_install_apk" || key == "check_on_open"))
        }
        dl.put("segment_count", dlPrefs.getInt("segment_count", 8).coerceIn(1, 16))
        out.put("downloads", dl)
        val guardPrefs = act.getSharedPreferences("oneplus_guard_prefs", Context.MODE_PRIVATE)
        out.put("guard", JSONObject().put("auto_arb_detection", guardPrefs.getBoolean("auto_arb_detection", true)))
        val service = net.rainview.colortweaks.config.XposedBridgeState.service
        out.put("fcmReady", service != null)
        val fcm = JSONObject()
        if (service != null) runCatching {
            val cfg = com.kooritea.fcmfix.ui.data.ConfigStore.load(service)
            fcm.put("autoAllowFcm", cfg.autoAllowFcm)
            fcm.put("disableAutoCleanNotification", cfg.keepNotifications)
            fcm.put("includeIceBoxDisableApp", cfg.iceBox)
        }.onFailure { out.put("fcmReady", false) }
        out.put("fcm", fcm)
        return out.toString()
    }

    /** Ghi một pref trong whitelist; value: "1"/"0" cho boolean, số cho int. */
    fun setSearchPref(group: String, key: String, value: String): Boolean {
        return runCatching {
            when (group) {
                "ct" -> {
                    val state = net.rainview.colortweaks.config.XposedBridgeState
                    state.init(act)
                    val prefs = state.remotePrefs ?: return false
                    when {
                        key in ctBoolKeys -> {
                            val v = value == "1"
                            val ok = when (key) {
                                "sys_disable_app_start_confirm" -> state.setSysDisableAppStartConfirm(v)
                                "sys_disable_mini_program_confirm" -> state.setSysDisableMiniProgramConfirm(v)
                                "settings_default_show_system_apps" -> state.setSettingsDefaultShowSystemApps(v)
                                "settings_show_app_size" -> state.setSettingsShowAppSize(v)
                                "settings_disable_app_without_password" -> state.setSettingsDisableAppWithoutPassword(v)
                                else -> { prefs.edit().putBoolean(key, v).apply(); true }
                            }
                            ok && prefs.getBoolean(key, !v) == v
                        }
                        key in ctIntKeys -> {
                            val v = value.toIntOrNull() ?: return false
                            if (v !in ctIntKeys.getValue(key)) return false
                            val ok = if (key == "settings_ota_card_mode") state.setSettingsOtaCardMode(v)
                                else state.setSettingsSystemUpdateMode(v)
                            ok && prefs.getInt(key, -1) == v
                        }
                        else -> false
                    }
                }
                "fluid" -> {
                    if (key !in setOf("enabled", "lyric_tint_enabled")) return false
                    serviceFluidPrefs() ?: return false
                    // Bridge nuốt lỗi khi remote prefs chưa sẵn sàng: kiểm
                    // trạng thái kết nối trước, chưa READY thì trả false để
                    // UI báo không lưu được thay vì thành công giả.
                    if (shop.terramoor.github.io.settings.ColorLyricBridge.uiState.value.connection !=
                        shop.terramoor.github.io.settings.XposedConnectionState.READY
                    ) return false
                    val v = value == "1"
                    // Qua ColorLyricBridge để commit + publish snapshot tới SystemUI;
                    // ghi thẳng prefs bị CapsuleRuntime bỏ qua sau lần chỉnh ở màn Fluid Cloud.
                    shop.terramoor.github.io.settings.ColorLyricBridge.setBooleanPref(key, v)
                    true // commit bất đồng bộ, trạng thái thật đồng bộ lại khi mở màn Fluid Cloud
                }
                "downloads" -> {
                    val prefs = act.getSharedPreferences("colortweaks_downloads", Context.MODE_PRIVATE)
                    when {
                        key in downloadBoolKeys -> prefs.edit().putBoolean(key, value == "1").commit()
                        key == "segment_count" -> {
                            val v = value.toIntOrNull() ?: return false
                            v in setOf(1, 2, 4, 8, 16) && prefs.edit().putInt(key, v).commit()
                        }
                        else -> false
                    }
                }
                "guard" -> key == "auto_arb_detection" &&
                    act.getSharedPreferences("oneplus_guard_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean(key, value == "1").commit()
                "fcm" -> {
                    if (key !in fcmBoolKeys) return false
                    val state = net.rainview.colortweaks.config.XposedBridgeState
                    state.init(act)
                    val service = state.service ?: return false
                    val cfg = com.kooritea.fcmfix.ui.data.ConfigStore.load(service)
                    val v = value == "1"
                    val next = when (key) {
                        "autoAllowFcm" -> cfg.copy(autoAllowFcm = v)
                        "disableAutoCleanNotification" -> cfg.copy(keepNotifications = v)
                        else -> cfg.copy(iceBox = v)
                    }
                    com.kooritea.fcmfix.ui.data.ConfigStore.save(act, service, next)
                    true
                }
                else -> false
            }
        }.getOrDefault(false)
    }

    // ---------- Cài đặt giao diện dùng chung với Guard (UiPrefs) ----------

    /** JSON như Bridge đưa sang app.js: giá trị + rev_<khoá> + has_<khoá>. */
    fun uiPrefs(): String = UiPrefs.json(act)

    /** Bản native của [uiPrefs] cho Compose đọc trực tiếp, không qua JSON. */
    fun uiPrefsSnapshot(): UiPrefs.Snapshot = UiPrefs.read(act)

    /** Ghi một khoá giao diện; false nếu key/value không hợp lệ (UiPrefs chặn). */
    fun setUiPref(key: String, value: String): Boolean = UiPrefs.write(act, key, value)

    // ---------- Sức khỏe app / cache lời ----------

    /**
     * Kiểm tra sức khỏe app một chạm; [callback] nhận JSON kết quả trên
     * luồng UI (lỗi cũng trả JSON {"rows":[],"error":...} như Bridge).
     */
    fun healthCheck(callback: (json: String) -> Unit) {
        Thread {
            val json = runCatching { AppHealth.check(act) }
                .getOrElse { JSONObject().put("rows", JSONArray()).put("error", it.message ?: "lỗi").toString() }
            act.runOnUiThread { callback(json) }
        }.start()
    }

    /** Dọn cache lời bài hát qua lõi Fluid Cloud; chỉ khi người dùng bấm. */
    fun clearLyricCache(onDone: (() -> Unit)? = null) {
        Thread {
            AppHealth.clearLyricCache(act)
            ActivityLog.record(act, ActivityLog.SRC_APP, "Đã dọn cache lời bài hát Fluid Cloud")
            act.runOnUiThread {
                Toast.makeText(act, "Đã gửi lệnh dọn cache lời bài hát", Toast.LENGTH_SHORT).show()
                onDone?.invoke()
            }
        }.start()
    }

    // ---------- Cập nhật giao diện/scripts (UpdateManager) ----------

    /** Dòng trạng thái bản cập nhật đang dùng, như Bridge.updateInfo. */
    fun updateInfo(): String = UpdateManager.info(act)

    /** Thư mục scripts root, như Bridge.modDir. */
    fun modDir(): String = ScriptInstaller.DIR

    /** Chọn file zip cập nhật (lối tắt IMPORT và nút trong Cài đặt dùng chung). */
    fun pickUpdate() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        try { @Suppress("DEPRECATION") act.startActivityForResult(i, REQ_UPDATE) }
        catch (_: Exception) { Toast.makeText(act, "Không mở được trình chọn file", Toast.LENGTH_LONG).show() }
    }

    /** Quay về bản đóng gói sẵn: xoá bản cập nhật, cài lại scripts, [onReload]. */
    fun resetUpdate() {
        Thread {
            UpdateManager.reset(act)
            try { ScriptInstaller.ensure(act) } catch (_: Exception) {}
            ActivityLog.record(act, ActivityLog.SRC_APP, "Đã quay về bản đóng gói sẵn (bỏ bản cập nhật scripts/giao diện)")
            act.runOnUiThread {
                Toast.makeText(act, "Đã quay về bản đóng gói sẵn", Toast.LENGTH_SHORT).show()
                onReload()
            }
        }.start()
    }

    // ---------- Xuất/nhập/khôi phục cấu hình toàn app (ConfigBackup) ----------

    private var pendingExportJson: String? = null

    /** Xuất cấu hình toàn bộ app ra file JSON qua bộ chọn file hệ thống. */
    fun exportConfig() {
        Toast.makeText(act, "Đang gom cấu hình…", Toast.LENGTH_SHORT).show()
        Thread {
            val (name, json) = try { ConfigBackup.export(act) } catch (e: Exception) {
                ActivityLog.record(act, ActivityLog.SRC_APP, "Xuất cấu hình toàn bộ app — lỗi: ${e.message}", true)
                act.runOnUiThread { Toast.makeText(act, "Xuất cấu hình lỗi: ${e.message}", Toast.LENGTH_LONG).show() }
                return@Thread
            }
            pendingExportJson = json
            act.runOnUiThread {
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, name)
                try { @Suppress("DEPRECATION") act.startActivityForResult(i, REQ_EXPORT) }
                catch (_: Exception) { Toast.makeText(act, "Không mở được trình chọn nơi lưu", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    /** Nhập cấu hình: chọn file, kiểm tra, hỏi xác nhận rồi mới ghi đè. */
    fun importConfig() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        try { @Suppress("DEPRECATION") act.startActivityForResult(i, REQ_IMPORT) }
        catch (_: Exception) { Toast.makeText(act, "Không mở được trình chọn file", Toast.LENGTH_LONG).show() }
    }

    /** Khôi phục bản sao lưu cấu hình tự động gần nhất (trước lần nhập gần nhất). */
    fun restoreAutoBackup() {
        Thread {
            val desc = ConfigBackup.autoBackupDescribe(act)
            act.runOnUiThread {
                if (desc == null) {
                    Toast.makeText(act, "Chưa có bản sao lưu tự động nào", Toast.LENGTH_LONG).show()
                } else {
                    // Bắt buộc dialog hệ thống: luồng NativeActions chạy
                    // ngoài composition (kết quả picker/thread), không có
                    // Scaffold COUI cho OverlayDialog; bản Compose trong
                    // Cài đặt đã dùng AppDialog/OverlayDialog.
                    AlertDialog.Builder(act)
                        .setTitle("Khôi phục sao lưu gần nhất?")
                        .setMessage("$desc\nCấu hình hiện tại sẽ được giữ lại để khôi phục ngược.")
                        .setPositiveButton("Khôi phục") { _, _ ->
                            Thread {
                                val r = ConfigBackup.restoreAutoBackup(act)
                                ActivityLog.record(act, ActivityLog.SRC_APP, "Khôi phục sao lưu cấu hình gần nhất — " + r.msg, !r.ok)
                                act.runOnUiThread {
                                    Toast.makeText(act, r.msg, Toast.LENGTH_LONG).show()
                                    if (r.ok) onReload()
                                }
                            }.start()
                        }
                        .setNegativeButton("Huỷ", null)
                        .show()
                }
            }
        }.start()
    }

    // ---------- Lối tắt giữ icon + kết quả chọn file ----------

    /**
     * Lối tắt giữ icon: nhập bản cập nhật / quay về bản gốc. Gọi từ onCreate
     * và onNewIntent của Activity chủ. Trả true nếu intent là một trong hai
     * action lối tắt (chuỗi action giữ nguyên như MainActivity/shortcuts.xml).
     */
    fun handleIntent(i: Intent?): Boolean {
        return when (i?.action) {
            ACTION_IMPORT -> { pickUpdate(); true }
            ACTION_RESET -> { resetUpdate(); true }
            else -> false
        }
    }

    /**
     * Xử lý kết quả chọn file cho [pickUpdate]/[exportConfig]/[importConfig]
     * (chép từ MainActivity.onActivityResult, loadUrl thành [onReload]).
     * Activity chủ chuyển mọi onActivityResult vào đây trước; trả false nếu
     * requestCode không thuộc lớp này để Activity tự xử lý tiếp.
     */
    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQ_UPDATE && requestCode != REQ_EXPORT && requestCode != REQ_IMPORT) return false
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) return true
        if (requestCode == REQ_EXPORT) {
            val json = pendingExportJson ?: return true
            pendingExportJson = null
            Thread {
                val ok = runCatching {
                    act.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("không mở được file")
                }.isSuccess
                ActivityLog.record(act, ActivityLog.SRC_APP, if (ok) "Đã xuất cấu hình toàn bộ app" else "Xuất cấu hình toàn bộ app — thất bại", !ok)
                act.runOnUiThread {
                    Toast.makeText(act, if (ok) "Đã xuất cấu hình toàn bộ app" else "Xuất cấu hình thất bại", Toast.LENGTH_LONG).show()
                }
            }.start()
            return true
        }
        if (requestCode == REQ_IMPORT) {
            Thread {
                val text = runCatching {
                    act.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull()
                val desc = text?.let { ConfigBackup.describe(it) }
                act.runOnUiThread {
                    if (text == null || desc == null) {
                        ActivityLog.record(act, ActivityLog.SRC_APP, "Nhập cấu hình — file không hợp lệ, chưa ghi đè gì", true)
                        Toast.makeText(act, "File không phải cấu hình của OnePlus Ace3V, chưa ghi đè gì", Toast.LENGTH_LONG).show()
                    } else {
                        // Bắt buộc dialog hệ thống như khôi phục ở trên:
                        // ngoài composition, không Scaffold COUI.
                        AlertDialog.Builder(act)
                            .setTitle("Nhập cấu hình?")
                            .setMessage("$desc\nCấu hình hiện tại sẽ tự sao lưu trước khi ghi đè.")
                            .setPositiveButton("Nhập và ghi đè") { _, _ ->
                                Thread {
                                    if (!ConfigBackup.saveAutoBackup(act)) {
                                        ActivityLog.record(act, ActivityLog.SRC_APP, "Nhập cấu hình — không sao lưu được cấu hình hiện tại, đã huỷ nhập", true)
                                        act.runOnUiThread {
                                            Toast.makeText(act, "Không sao lưu được cấu hình hiện tại, đã huỷ nhập để an toàn", Toast.LENGTH_LONG).show()
                                        }
                                        return@Thread
                                    }
                                    val r = ConfigBackup.import(act, text)
                                    ActivityLog.record(act, ActivityLog.SRC_APP, "Nhập cấu hình toàn bộ app — " + r.msg, !r.ok)
                                    act.runOnUiThread {
                                        Toast.makeText(act, r.msg, Toast.LENGTH_LONG).show()
                                        if (r.ok) onReload()
                                    }
                                }.start()
                            }
                            .setNegativeButton("Huỷ", null)
                            .show()
                    }
                }
            }.start()
            return true
        }
        // REQ_UPDATE
        Toast.makeText(act, "Đang nhập bản cập nhật…", Toast.LENGTH_SHORT).show()
        Thread {
            val r = UpdateManager.import(act, uri)
            if (r.ok) try { ScriptInstaller.ensure(act) } catch (_: Exception) {}
            ActivityLog.record(act, ActivityLog.SRC_APP, "Nhập bản cập nhật — " + r.msg, !r.ok)
            act.runOnUiThread {
                Toast.makeText(act, r.msg, Toast.LENGTH_LONG).show()
                if (r.ok) onReload()
            }
        }.start()
        return true
    }

    // ---------- Khác (Bridge) ----------

    /** Nhãn app theo package, JSON [{"packageName","appLabel"}] như Bridge. */
    fun getPackagesInfo(json: String): String {
        val out = JSONArray()
        try {
            val arr = JSONArray(json)
            val pm = act.packageManager
            for (i in 0 until arr.length()) {
                val pkg = arr.optString(i)
                try {
                    val label = pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                    out.put(JSONObject().put("packageName", pkg).put("appLabel", label))
                } catch (_: PackageManager.NameNotFoundException) {}
            }
        } catch (_: Exception) {}
        return out.toString()
    }

    companion object {
        // Chuỗi action giữ nguyên như MainActivity để shortcuts.xml không đổi
        // nội dung, chỉ cần đổi targetClass sang Activity Compose khi gỡ WebView.
        const val ACTION_IMPORT = "com.quicktoolbox.kt.IMPORT"
        const val ACTION_RESET = "com.quicktoolbox.kt.RESET"
        // Cùng mã với MainActivity cũ; Activity chủ tránh dùng trùng ba mã này.
        const val REQ_UPDATE = 77
        const val REQ_EXPORT = 78
        const val REQ_IMPORT = 79
    }
}
