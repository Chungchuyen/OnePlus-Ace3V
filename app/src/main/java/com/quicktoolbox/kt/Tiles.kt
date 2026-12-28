package com.quicktoolbox.kt

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import com.quicktoolbox.kt.guard.ui.components.CouiConfirmDialog
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import java.util.concurrent.ConcurrentHashMap

/**
 * Ô Cài đặt nhanh dùng root. Chỉ chạy `su` khi người dùng bấm hoặc mở Trung tâm điều khiển (hệ thống tự gọi),
 * không có tiến trình nền. Khi bấm: ĐỔI NGAY trên giao diện, rồi chạy lệnh và đọc lại để chốt.
 */
abstract class RootTile : TileService() {
    abstract val key: String
    abstract val title: String
    abstract val iconRes: Int
    abstract val readCmd: String
    abstract fun writeCmd(on: Boolean): String
    open val readMs = 6000L
    open val writeMs = 10000L

    private val ui = Handler(Looper.getMainLooper())

    /** Đọc trạng thái từ đầu ra lệnh; null = không đọc được. */
    open fun parseState(out: String): Boolean? =
        Regex("(?m)^$key=([01])").find(out)?.groupValues?.get(1)?.let { it == "1" }

    open fun subtitle(on: Boolean?): String = when (on) {
        true -> "Đang bật"
        false -> "Đã tắt"
        null -> "Đang đọc…"
    }

    /** false = không đổi (ví dụ chưa chọn app để chặn). */
    open fun canToggle(): Boolean = true

    open fun cannotToggleMessage(): String =
        "Hãy chọn app cần chặn trong OnePlus Ace3V trước"

    override fun onStartListening() {
        paint(cur[key], null)
        Thread {
            val r = RootShell.run(readCmd, readMs)
            val v = parseState(r.out)
            ui.post { if (v != null) { cur[key] = v; paint(v, null) } else paint(cur[key], errText(r)) }
        }.start()
    }

    override fun onClick() {
        if (!canToggle()) { toast(cannotToggleMessage()); return }
        if (!busy.add(key)) return
        val target = !(cur[key] ?: (qsTile?.state == Tile.STATE_ACTIVE))
        paint(target, "Đang xử lý…")
        Thread {
            val w = RootShell.run(writeCmd(target), writeMs)
            parseState(w.out)
            val r = RootShell.run(readCmd, readMs)
            val v = parseState(r.out)
            logTileResult(target, v, w.code)
            val action = key in setOf("systemui", "launcher", "softreset")
            val failed = w.code != 0 || v == null || (!action && v != target)
            ui.post {
                busy.remove(key)
                if (failed) toast("Không thực hiện được, kiểm tra quyền root")
                if (v != null) { cur[key] = v; paint(v, null) } else paint(cur[key], errText(if (r.out.isBlank()) w else r))
            }
        }.start()
    }

    /**
     * Nhật ký hoạt động cho ô nhanh quan trọng. Chặn mạng đã có fw.log,
     * hiển thị chạm/con trỏ là việc vặt nên không ghi; ô hành động
     * (reset) chỉ ghi tên việc + kết quả.
     */
    private fun logTileResult(target: Boolean, actual: Boolean?, writeCode: Int) {
        val label = when (key) {
            "keepon" -> "Giữ màn hình luôn sáng (ô nhanh)"
            "dns" -> "DNS riêng tư (ô nhanh)"
            "adb" -> "Gỡ lỗi USB (ô nhanh)"
            "wadb" -> "Gỡ lỗi không dây (ô nhanh)"
            "dev" -> "Chế độ nhà phát triển (ô nhanh)"
            "systemui" -> "Reset SystemUI (ô nhanh)"
            "launcher" -> "Reset Launcher (ô nhanh)"
            "softreset" -> "Khởi động lại mềm (ô nhanh)"
            else -> return
        }
        val action = key in setOf("systemui", "launcher", "softreset")
        // Ô hành động đọc lại bằng "echo $key=0" nên actual luôn có; phải xét
        // mã thoát lệnh ghi, không thì ghi lỗi vẫn log "thành công" giả.
        val ok = writeCode == 0 && actual != null && (action || actual == target)
        ActivityLog.record(
            applicationContext, ActivityLog.SRC_APP,
            label + " — " + when {
                !ok -> "lỗi"
                action -> "thành công"
                target -> "đã bật"
                else -> "đã tắt"
            },
            !ok
        )
    }

    private fun errText(r: RootShell.Result) =
        if (r.code == RootShell.NO_SU || (r.code != 0 && r.out.isBlank())) "Cần cấp root" else "Không khả dụng"

    private fun toast(m: String) = ui.post { Toast.makeText(applicationContext, m, Toast.LENGTH_SHORT).show() }

    private fun paint(on: Boolean?, note: String?) {
        val t = qsTile ?: return
        t.label = title
        t.icon = Icon.createWithResource(this, iconRes)
        t.state = if (on == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = note ?: subtitle(on)
        t.updateTile()
    }

    companion object {
        val cur = ConcurrentHashMap<String, Boolean>()
        private val busy: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}

/** Ô đọc/ghi một khoá `settings` bằng một lệnh duy nhất (nhanh). */
abstract class SettingsTile : RootTile() {
    abstract val ns: String       // system | global
    abstract val setting: String
    override val readCmd: String
        get() = "v=\$(settings get $ns $setting); echo $key=\$([ \"\$v\" = 1 ] && echo 1 || echo 0)"
    override fun writeCmd(on: Boolean) = "settings put $ns $setting ${if (on) 1 else 0}"
}

class KeepOnTile : RootTile() {
    override val key = "keepon"
    override val title = "Giữ sáng"
    override val iconRes = R.drawable.ic_tile_keepon
    // Đổi qua tb.sh vì cần lưu/khôi phục timeout cũ
    override val readCmd = "v=\$(settings get system screen_off_timeout); echo keepon=\$([ \"\$v\" -ge 2000000000 ] 2>/dev/null && echo 1 || echo 0)"
    override fun writeCmd(on: Boolean) = ScriptInstaller.sh("tb.sh", "set keepon ${if (on) 1 else 0}")
}

class TouchesTile : SettingsTile() {
    override val key = "touches"; override val title = "Hiển thị chạm"; override val iconRes = R.drawable.ic_tile_touches
    override val ns = "system"; override val setting = "show_touches"
}

class PointerTile : SettingsTile() {
    override val key = "pointer"; override val title = "Vị trí con trỏ"; override val iconRes = R.drawable.ic_tile_pointer
    override val ns = "system"; override val setting = "pointer_location"
}

class AdbTile : SettingsTile() {
    override val key = "adb"; override val title = "Gỡ lỗi USB"; override val iconRes = R.drawable.ic_tile_adb
    override val ns = "global"; override val setting = "adb_enabled"
}

class WadbTile : SettingsTile() {
    override val key = "wadb"; override val title = "Gỡ lỗi không dây"; override val iconRes = R.drawable.ic_tile_wadb
    override val ns = "global"; override val setting = "adb_wifi_enabled"
}

class DevTile : SettingsTile() {
    override val key = "dev"; override val title = "Chế độ nhà phát triển"; override val iconRes = R.drawable.ic_tile_dev
    override val ns = "global"; override val setting = "development_settings_enabled"
}

/** Bật/tắt chặn mạng theo app bằng fw.sh (danh sách app chọn trong giao diện chính). */
class NetBlockTile : RootTile() {
    override val key = "netblock"
    override val title = "Chặn mạng app"
    override val iconRes = R.drawable.ic_tile_netblock
    override val readMs = 12000L
    override val writeMs = 25000L
    override val readCmd get() = ScriptInstaller.sh("fw.sh", "status")
    override fun writeCmd(on: Boolean) = ScriptInstaller.sh("fw.sh", "toggle")

    override fun parseState(out: String): Boolean? {
        val c = Regex("(?m)^configured=(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        configured = c
        return Regex("(?m)^active=yes").containsMatchIn(out)
    }

    override fun subtitle(on: Boolean?) = when {
        configured < 0 -> "Đang đọc…"
        configured == 0 -> "Chưa chọn app"
        on == true -> "Đang chặn"
        else -> "Đã tắt"
    }

    override fun canToggle() = configured > 0

    override fun cannotToggleMessage(): String =
        if (configured < 0) "Đang đọc trạng thái chặn mạng, thử lại sau"
        else "Hãy chọn app cần chặn trong OnePlus Ace3V trước"

    companion object { @Volatile var configured = -1 }
}

/** Bật/tắt Private DNS: tắt thì nhớ chế độ/host cũ, bật thì khôi phục. */
class DnsTile : RootTile() {
    override val key = "dns"
    override val title = "DNS riêng tư"
    override val iconRes = R.drawable.ic_tile_dns
    override val readCmd =
        "m=\$(settings get global private_dns_mode); echo dns=\$([ \"\$m\" = off ] && echo 0 || echo 1); echo mode=\$m"
    override fun writeCmd(on: Boolean): String {
        val prefs = getSharedPreferences("tiles", MODE_PRIVATE)
        return if (on) {
            val mode = prefs.getString("dns_mode", "opportunistic") ?: "opportunistic"
            val host = prefs.getString("dns_host", "") ?: ""
            if (mode == "hostname" && host.isNotBlank())
                "settings put global private_dns_specifier $host; settings put global private_dns_mode hostname"
            else "settings put global private_dns_mode opportunistic"
        } else {
            // Lưu chế độ hiện tại trước khi tắt (đọc trong cùng lệnh root).
            "m=\$(settings get global private_dns_mode); h=\$(settings get global private_dns_specifier); " +
                "echo saved_mode=\$m; echo saved_host=\$h; settings put global private_dns_mode off"
        }
    }

    override fun parseState(out: String): Boolean? {
        Regex("(?m)^saved_mode=(\\S+)").find(out)?.groupValues?.get(1)?.let { mode ->
            if (mode != "off" && mode != "null") {
                val host = Regex("(?m)^saved_host=(\\S*)").find(out)?.groupValues?.get(1) ?: ""
                getSharedPreferences("tiles", MODE_PRIVATE).edit()
                    .putString("dns_mode", mode)
                    .putString("dns_host", if (host == "null") "" else host)
                    .apply()
            }
        }
        return super.parseState(out)
    }
}

/** Ô hành động một chạm (reset): bấm là chạy, không có trạng thái bật/tắt. */
abstract class ActionTile : RootTile() {
    abstract val act: String
    override val readCmd get() = "echo $key=0"
    override fun writeCmd(on: Boolean) = ScriptInstaller.sh("tb.sh", "act $act")
    override fun subtitle(on: Boolean?) = "Bấm để chạy"
}

class SystemUiTile : ActionTile() {
    override val key = "systemui"; override val title = "Reset SystemUI"
    override val iconRes = R.drawable.ic_tile_systemui; override val act = "systemui"
}

class LauncherTile : ActionTile() {
    override val key = "launcher"; override val title = "Reset Launcher"
    override val iconRes = R.drawable.ic_tile_launcher; override val act = "launcher"
}

class SoftResetTile : ActionTile() {
    override val key = "softreset"; override val title = "Khởi động lại mềm"
    override val iconRes = R.drawable.ic_tile_softreset; override val act = "softreboot"
    override val writeMs = 20000L
    override fun subtitle(on: Boolean?) = "Bấm để xác nhận"

    /** Khởi động lại mềm đóng mọi app: bắt buộc xác nhận, không chạy một chạm. */
    override fun onClick() {
        val intent = Intent(this, SoftResetConfirmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** Màn xác nhận Khởi động lại mềm từ ô cài đặt nhanh (exported=false). */
class SoftResetConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nền cửa sổ theo theme để không chớp trắng trước khi dialog hiện.
        window.setBackgroundDrawable(ColorDrawable(UiPrefs.windowBackgroundColor(this)))
        enableEdgeToEdge()
        val ui = UiPrefs.read(this)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val dark = when (ui["theme"]) {
                "light" -> false
                "dark", "amoled" -> true
                else -> systemDark
            }
            OneplusGuardTheme(
                darkTheme = dark,
                amoledDark = ui["theme"] == "amoled",
                themeMode = ui["theme"],
                darkStyleChoice = ui.darkStyle
            ) {
                // Dialog COUI (OverlayDialog + DialogButtonBar, giữa màn
                // hình): phải nằm dưới CouiOverlayHost/Scaffold COUI.
                // Activity xác nhận không có backdrop trang nên blur vật
                // liệu rơi về nền đặc gốc; dialog vẫn đúng Skill COUI.
                CouiOverlayHost(backdrop = null) {
                    CouiConfirmDialog(
                        title = "Khởi động lại mềm?",
                        summary = "Chỉ khởi động lại phần mềm hệ thống (restart zygote), không tắt máy. " +
                            "Mọi ứng dụng đang chạy sẽ bị đóng.",
                        onDismiss = { finish() },
                        negativeText = "Huỷ",
                        onNegative = { finish() },
                        // Hành động nguy hiểm đặt ở neutral để COUI vẽ màu
                        // error, như xác nhận soft reboot ở Menu nguồn.
                        neutralText = "Thực hiện",
                        onNeutral = { runSoftReset() },
                    )
                }
            }
        }
    }

    private fun runSoftReset() {
        Toast.makeText(this, "Đang khởi động lại mềm…", Toast.LENGTH_SHORT).show()
        Thread {
            val w = RootShell.run(ScriptInstaller.sh("tb.sh", "act softreboot"), 20000L)
            // Log đúng mã thoát lệnh ghi như ô hành động khác, không log giả.
            ActivityLog.record(
                applicationContext, ActivityLog.SRC_APP,
                "Khởi động lại mềm (ô nhanh) — " +
                    if (w.code == 0) "thành công" else "lỗi",
                w.code != 0
            )
            runOnUiThread {
                if (w.code != 0) {
                    Toast.makeText(
                        this, "Không thực hiện được, kiểm tra quyền root",
                        Toast.LENGTH_LONG
                    ).show()
                }
                finish()
            }
        }.start()
    }
}

/**
 * Ô Cài đặt nhanh bật/tắt lời bài hát Fluid Cloud (v1.4.2, Nguyễn yêu cầu).
 * Không dùng root: đọc mirror BuiltinLyricsConfig.fluidEnabled (đồng bộ với
 * công tắc trong app mỗi lần bridge refresh), bấm thì ghi qua
 * ColorLyricBridge.setEnabledFromTile — cùng remote prefs ENABLED + mirror
 * như công tắc trong thẻ đầu trang Fluid, nên hai chiều luôn khớp.
 */
class FluidLyricsTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        paint(currentEnabled())
    }

    override fun onClick() {
        super.onClick()
        val target = !(qsTile?.state == Tile.STATE_ACTIVE)
        paint(target)
        val app = applicationContext as? android.app.Application ?: return
        shop.terramoor.github.io.settings.ColorLyricBridge.setEnabledFromTile(app, target)
        ActivityLog.record(
            applicationContext, ActivityLog.SRC_APP,
            "Lời bài hát Fluid Cloud (ô nhanh) — " + if (target) "đã bật" else "đã tắt",
            false
        )
    }

    private fun currentEnabled(): Boolean =
        runCatching {
            shop.terramoor.github.io.settings.BuiltinLyricsConfig.read(this).fluidEnabled
        }.getOrDefault(true)

    private fun paint(on: Boolean) {
        val t = qsTile ?: return
        t.label = "Lời bài hát"
        t.icon = Icon.createWithResource(this, R.drawable.ic_tile_lyrics)
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (on) "Đang bật" else "Đã tắt"
        t.updateTile()
    }
}

/**
 * Ô Cài đặt nhanh "Tải xuống" (v1.4.8, Nguyễn yêu cầu): ấn ô là tải theo
 * link vừa copy. Android 10+ không cho app nền đọc clipboard nên app
 * chính phải lên tiền cảnh rồi tự đọc clipboard (cờ qt_tile_clipboard,
 * ComposeMainActivity xử lý khi cửa sổ có focus). Trước v1.6.3 ô mở một
 * activity trong suốt trung gian rồi activity đó mới mở app chính: thêm
 * một cửa sổ chuyển cảnh làm nảy lớp phủ ở thanh trạng thái khi mở
 * nguội, và intent thứ hai vào app đang nóng có thể không tới được
 * onNewIntent nên chỉ hiện tab đang mở, không vào Tải xuống/không tải
 * (Nguyễn báo v1.6.2). Nay một intent duy nhất vào thẳng app chính.
 * Không chạy nền chờ link, không đọc clipboard khi không ấn ô.
 */
class DownloadTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        paint()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, ComposeMainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            .putExtra("qt_tab", "dl")
            .putExtra("qt_downloads_tab", "downloads")
            .putExtra("qt_tile_clipboard", true)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, 1, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun paint() {
        val t = qsTile ?: return
        t.label = "Tải xuống"
        t.icon = Icon.createWithResource(this, R.drawable.ic_tile_download)
        t.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = "Tải link vừa copy"
        t.updateTile()
    }
}

