@file:OptIn(ExperimentalLayoutApi::class)

package com.quicktoolbox.kt.ui

import androidx.compose.ui.state.ToggleableState

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.CheckboxDefaults
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.menu.OverlayContextMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.BackupEncryption
import com.quicktoolbox.kt.RootShell
import com.quicktoolbox.kt.ScriptInstaller
import com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress
import com.quicktoolbox.kt.ui.CouiPageScaffold
import com.quicktoolbox.kt.guard.ui.components.AquamorphicCard
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeleteOutline
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.quicktoolbox.kt.guard.ui.components.GuardSheet

/**
 * Bốn tab app chính chuyển từ WebView (assets/webroot/app.js + index.html +
 * style.css, nền ColorOS Plus v2.6.9) sang Compose native:
 * [SystemTabScreen] (Bảo trì), [NetworkTabScreen] (Mạng, gồm trang Chặn mạng
 * theo app), [AppsTabScreen] (Ứng dụng: sao lưu/khôi phục),
 * [ModuleTabScreen] (Module: backup/khôi phục module root). Hai màn này
 * nay nằm trong [BackupRestoreScreen] (mục Sao lưu và khôi phục trong
 * Premium), không còn là tab riêng ở thanh tab chính.
 *
 * Giữ nguyên chức năng, bố cục, màu (qua AquamorphicTheme dùng chung với
 * Guard/app chính) và tiếng Việt của bản WebView. Mọi lệnh root đi qua
 * [RootShell] + [ScriptInstaller.sh] đúng như Bridge.exec cũ chạy tb.sh;
 * chỉ chạy khi người dùng thao tác / mở tab, không chạy nền.
 *
 * Tích hợp: đặt trong OneplusGuardTheme, mỗi tab tự cuộn toàn màn hình.
 * [refreshKey] tăng lên để nạp lại dữ liệu tab (nút Làm mới ở khung ngoài).
 * onShowLog(src) với src = "fw" | "ab" | "bk": khung ngoài chuyển về Tổng
 * quan và lọc Nhật ký hoạt động theo nguồn (tương đương showLog của app.js).
 */

// ---------- Chạy lệnh tb.sh qua root (như Bridge.exec + tbRaw của app.js) ----------

private suspend fun tb(args: String): RootShell.Result = withContext(Dispatchers.IO) {
    ScriptInstaller.awaitReady() // chờ cài scripts xong như Bridge.exec
    // Backup/restore app/module và dọn cache có thể chạy vài phút: cho
    // timeout dài riêng, còn lại dùng mặc định 60s của RootShell.
    val longCmd = listOf("bk run", "bk restore", "ab do", "ab restore", "act trim", "cache ")
        .any { args.startsWith(it) }
    val result = RootShell.run(
        ScriptInstaller.sh("tb.sh", args),
        if (longCmd) 30 * 60_000L else 60_000L,
    )
    logImportantTbCommand(args, result)
    result
}

/**
 * Nhật ký hoạt động: chỉ ghi kết quả lệnh quan trọng CHƯA có log hệ
 * thống riêng. Lệnh đọc trạng thái/đo mạng/bấm mở màn hình không ghi;
 * chặn mạng/backup/sao lưu app đã có fw.log/backup.log/ab.log nên
 * không ghi trùng, trừ khôi phục module root và xoá bản sao lưu app
 * (script không ghi hai việc này). Công tắc hiển thị chạm/con trỏ và
 * giữ sáng (Tổng quan đã ghi) cũng bỏ qua để tránh spam.
 */
private fun logImportantTbCommand(args: String, r: RootShell.Result) {
    val parts = args.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return
    val bad = r.code != 0 || Regex("^(ERR|LOI)", RegexOption.MULTILINE).containsMatchIn(r.out)
    val first = (r.out.ifBlank { r.err }).trim().split("\n").firstOrNull().orEmpty()
        .removePrefix("OK: ").removePrefix("ERR: ").trim()
    fun done(src: String, label: String) {
        ActivityLog.record(
            src,
            label + " — " + if (bad) "lỗi" + if (first.isNotEmpty()) ": " + first.take(90) else ""
            else "thành công",
            bad
        )
    }
    when (parts[0]) {
        "act" -> when (parts.getOrNull(1)) {
            "systemui" -> done(ActivityLog.SRC_APP, "Khởi động lại SystemUI")
            "launcher" -> done(ActivityLog.SRC_APP, "Khởi động lại Launcher")
            "trim" -> ActivityLog.record(
                ActivityLog.SRC_APP,
                "Dọn cache ứng dụng" + if (!bad && first.isNotEmpty()) ": $first" else " — lỗi",
                bad
            )
            "dexopt" -> done(ActivityLog.SRC_APP, "Tối ưu ART (speed-profile)")
            "bgdexopt" -> done(ActivityLog.SRC_APP, "Chạy bg-dexopt-job")
            "softreboot" -> done(ActivityLog.SRC_APP, "Khởi động lại mềm")
            "reboot" -> done(ActivityLog.SRC_APP, "Khởi động lại máy")
            "recovery" -> done(ActivityLog.SRC_APP, "Khởi động lại vào Recovery")
            "bootloader" -> done(ActivityLog.SRC_APP, "Khởi động lại vào Bootloader")
            "edl" -> done(ActivityLog.SRC_APP, "Khởi động vào chế độ EDL")
            else -> Unit // devmenu: chỉ mở màn hình, không ghi
        }
        "cache" -> if (parts.getOrNull(1) == "clean") {
            ActivityLog.record(
                ActivityLog.SRC_APP,
                "Dọn cache ứng dụng" + if (!bad && first.isNotEmpty()) ": $first" else " — lỗi",
                bad
            )
        } // cache app từng ứng dụng: chi tiết theo lô, không ghi từng dòng
        "dns" -> when (parts.getOrNull(1)) {
            "off" -> done(ActivityLog.SRC_APP, "Tắt DNS riêng tư")
            "auto" -> done(ActivityLog.SRC_APP, "DNS riêng tư: tự động")
            "host" -> done(ActivityLog.SRC_APP, "DNS riêng tư: " + parts.getOrNull(2).orEmpty())
            else -> Unit // save/drop host gợi ý: việc vặt
        }
        "set" -> {
            val on = parts.getOrNull(2) == "1"
            val verb = if (on) "Bật " else "Tắt "
            when (parts.getOrNull(1)) {
                "dev" -> done(ActivityLog.SRC_APP, verb + "chế độ nhà phát triển")
                "adb" -> done(ActivityLog.SRC_APP, verb + "gỡ lỗi USB")
                "wadb" -> done(ActivityLog.SRC_APP, verb + "gỡ lỗi không dây")
                "bk_auto" -> done(ActivityLog.SRC_ROOT_BACKUP, verb + "backup module root tự động")
                "fw_persist" -> done(ActivityLog.SRC_NETWORK, verb + "giữ chặn mạng sau khi khởi động lại")
                else -> Unit // touches/pointer/keepon: hiển thị hoặc đã ghi ở Tổng quan
            }
        }
        "bk" -> if (parts.getOrNull(1) == "restore") {
            done(ActivityLog.SRC_ROOT_BACKUP, "Khôi phục module root (" + parts.getOrNull(2).orEmpty() + ")")
        } // bk run đã có backup.log; keep/open/snaps/log là việc vặt/đọc
        "ab" -> if (parts.getOrNull(1) == "delete") {
            done(
                ActivityLog.SRC_APP_BACKUP,
                "Xoá bản sao lưu " + parts.getOrNull(2).orEmpty() +
                    " (" + parts.getOrNull(3).orEmpty() + ")"
            )
        } // ab do/restore đã có ab.log; list/snaps/size/root là đọc
        else -> Unit // fw/info/state/net/ui/logs/ver/sbh: đã có log riêng hoặc chỉ đọc
    }
}

private fun kv(t: String): Map<String, String> =
    t.split("\n").filter { it.contains("=") }.associate {
        val i = it.indexOf("=")
        it.substring(0, i).trim() to it.substring(i + 1).trim()
    }

private fun lines(t: String): List<String> = t.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

private fun nums(t: String): List<Int> =
    t.split("\n", ",").map { it.trim() }.filter { it.matches(Regex("^\\d+$")) }.map { it.toInt() }

private fun errText(r: RootShell.Result): String = r.out.ifBlank { r.err }.trim()

private fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

private val RE_PKG = Regex("^[A-Za-z0-9._]+$")
private val RE_TS = Regex("^\\d{8}_\\d{6}$")
private val RE_MR = Regex("^\\d{4}-\\d{2}-\\d{2}_\\d{6}(\\.tar\\.gz(\\.enc)?)?$")
private val HOST_RE =
    Regex("^(?=.{4,253}$)([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?$")

private fun validHost(h: String): Boolean = HOST_RE.matches(h) && !h.matches(Regex("^[0-9.]+$"))

private fun fmtKB(k: Long): String = when {
    k >= 1048576 -> String.format(java.util.Locale.US, "%.2f GB", k / 1048576.0)
    k >= 1024 -> String.format(java.util.Locale.US, "%.1f MB", k / 1024.0)
    else -> "$k KB"
}

private fun fmtSize(kb: Long): String = if (kb > 0) fmtKB(kb) else "0 KB"

/** "2026-12-12_194300" -> "12/12/2026 19:43" (fmtStamp của app.js). */
private fun fmtStamp(s: String?): String {
    val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})_(\\d{2})(\\d{2})").find(s ?: "") ?: return s ?: ""
    val g = m.groupValues
    return "${g[3]}/${g[2]}/${g[1]} ${g[4]}:${g[5]}"
}

/** "20261210_221500" -> "10/12/2026 22:15:00" (fmtTs của app.js). */
private fun fmtTs(t: String): String {
    val m = Regex("^(\\d{4})(\\d{2})(\\d{2})_(\\d{2})(\\d{2})(\\d{2})$").find(t) ?: return t
    val g = m.groupValues
    return "${g[3]}/${g[2]}/${g[1]} ${g[4]}:${g[5]}:${g[6]}"
}

/**
 * Tên hiển thị của app theo package (như Bridge.getPackagesInfo + labelMap
 * của app.js). Nhớ tên vào SharedPreferences "qt_labels" để bản sao lưu của
 * app đã gỡ vẫn hiện đúng tên, tương đương localStorage qt_labels của WebView.
 * Gọi từ luồng nền (đọc PackageManager cho nhiều package).
 */
private fun labelMap(ctx: Context, pkgs: List<String>): Map<String, String> {
    val prefs = ctx.getSharedPreferences("qt_labels", Context.MODE_PRIVATE)
    val cache = HashMap<String, String>()
    runCatching {
        val o = JSONObject(prefs.getString("labels_json", "{}") ?: "{}")
        o.keys().forEach { cache[it] = o.optString(it) }
    }
    val pm = ctx.packageManager
    val out = HashMap<String, String>()
    var changed = false
    for (pkg in pkgs) {
        val label = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull()
        if (!label.isNullOrBlank()) {
            out[pkg] = label
            if (cache[pkg] != label) {
                cache[pkg] = label
                changed = true
            }
        } else if (!cache[pkg].isNullOrBlank()) {
            out[pkg] = cache.getValue(pkg)
        }
    }
    if (changed) {
        runCatching {
            val o = JSONObject()
            cache.forEach { (k, v) -> o.put(k, v) }
            prefs.edit().putString("labels_json", o.toString()).apply()
        }
    }
    return out
}

private suspend fun labelMapIo(ctx: Context, pkgs: List<String>): Map<String, String> =
    withContext(Dispatchers.IO) { labelMap(ctx, pkgs) }

// ---------- Tiến độ % (track / parseBkRun của app.js, chỉ phía giao diện) ----------

private class BkStage(val f: Double, val c: Double, val note: String, val start: Long)

private fun parseBkRun(text: String): BkStage? {
    val all = text.split("\n")
    var s0 = -1
    all.forEachIndexed { i, l -> if (l.contains("=== Bat dau backup")) s0 = i }
    if (s0 < 0) return null
    val run = all.drop(s0)
    val txt = run.joinToString("\n")
    fun tsOf(l: String): Long {
        val m = Regex("^\\[(\\d{4})-(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2}):(\\d{2})\\]").find(l) ?: return 0L
        val g = m.groupValues
        val cal = java.util.Calendar.getInstance()
        cal.set(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt())
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
    var f = 0.03
    var c = 0.44
    var note = "Đang gom cấu hình LSPosed, script khởi động…"
    if (Regex("OK adb_root\\.tar|LOI khi nen adb_root").containsMatchIn(txt)) {
        f = 0.45; c = 0.58; note = "Đang quét module LSPosed…"
    }
    if (txt.contains("Module LSPosed:")) {
        f = 0.6; c = 0.72; note = "Đang gói dữ liệu module LSPosed…"
    }
    if (txt.contains("OK lsposed_appdata.tar")) {
        f = 0.75; c = 0.93; note = "Đang nén thành file .tar.gz…"
    }
    if (Regex("(OK|LOI khi) nen \\d").containsMatchIn(txt)) {
        f = 0.95; c = 0.99; note = "Đã nén; đang kiểm tra và xoay vòng bản cũ…"
    }
    if (txt.contains("=== Xong")) {
        f = 1.0; c = 1.0; note = "Hoàn tất"
    }
    return BkStage(f, c, note, tsOf(run.firstOrNull() ?: ""))
}

private class BkStatus(val running: Boolean, val interrupted: Boolean, val err: Boolean, val pct: Int)

private fun bkStatusOf(text: String): BkStatus? {
    val all = text.split("\n")
    var s0 = -1
    all.forEachIndexed { i, l -> if (l.contains("=== Bat dau backup")) s0 = i }
    if (s0 < 0) return null
    val run = all.drop(s0)
    val txt = run.joinToString("\n")
    val stage = parseBkRun(text) ?: return null
    var last = 0L
    val re = Regex("^\\[(\\d{4})-(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2}):(\\d{2})\\]")
    for (l in run) {
        val m = re.find(l) ?: continue
        val g = m.groupValues
        val cal = java.util.Calendar.getInstance()
        cal.set(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt())
        cal.set(java.util.Calendar.MILLISECOND, 0)
        if (cal.timeInMillis > last) last = cal.timeInMillis
    }
    val done = txt.contains("=== Xong")
    val age = System.currentTimeMillis() - (if (last > 0) last else stage.start)
    val running = !done && age < 5 * 60_000L
    return BkStatus(
        running = running,
        interrupted = !done && !running,
        err = Regex("\\bLOI\\b").containsMatchIn(txt),
        pct = if (running) ((stage.f + (stage.c - stage.f) / 2) * 100).roundToInt() else if (done) 100 else 0
    )
}

// ---------- Sheet xác nhận / kết quả / nhật ký chạy (confirmSheet/outSheet/runLog) ----------

private class ConfirmReq(
    val title: String,
    val msg: String = "",
    val warn: String = "",
    val ok: String = "Xác nhận",
    val bad: Boolean = false,
    val extraText: String = ""
)

/**
 * Một mục chạy lệnh root. [pre] chạy trước lệnh (vd giải mã bản backup
 * bằng mật khẩu): trả thông báo lỗi thì bỏ qua lệnh, tính là lỗi, dữ
 * liệu hiện tại chưa bị chạm tới. [post] chạy sau lệnh dù thành công
 * hay lỗi (vd mã hoá bản vừa sao lưu, xoá bản trần tạm sau khôi phục):
 * trả chuỗi bắt đầu "ERR:" thì mục tính là lỗi.
 */
private class RunItem(
    val label: String,
    val cmd: String,
    val pre: (suspend () -> String?)? = null,
    val post: (suspend (RootShell.Result) -> String?)? = null
)

private class LogLine(val text: String, val kind: Int) // 0 thường, 1 ok, 2 lỗi

private class RunUi(
    val title: String,
    val pct: Int,
    val mode: String,
    val sub: String,
    val note: String,
    val log: List<LogLine>,
    val done: Boolean,
    val okN: Int,
    val errN: Int,
    val total: Int,
    val extraLabel: String?
)

/**
 * Chạy tuần tự từng mục, hiện sheet nhật ký + % như runLog của app.js.
 * % theo số mục (nhiều mục), theo log backup (probeBk, 1 mục) hoặc ước tính
 * tiệm cận tau giây. Trả về (số thành công, số lỗi); sheet vẫn mở ở trạng
 * thái hoàn tất cho người dùng đóng (set(null)).
 */
private suspend fun runItems(
    title: String,
    items: List<RunItem>,
    tau: Int = 8,
    probeBk: Boolean = false,
    extraLabel: String? = null,
    onProgress: (Int, String) -> Unit = { _, _ -> },
    set: (RunUi?) -> Unit
): Pair<Int, Int> {
    val n = items.size
    if (n == 0) {
        set(null)
        return 0 to 0
    }
    val log = ArrayList<LogLine>()
    var doneCount = 0
    var okN = 0
    var errN = 0
    var stage: BkStage? = null
    var stageT = System.currentTimeMillis()
    var itemT0 = stageT
    var lastPct = 0
    var finished = false

    fun modeText(): String = when {
        finished -> if (errN > 0) "Hoàn tất · lỗi $errN" else "Hoàn tất"
        n > 1 -> "Theo số mục"
        stage != null -> "Theo log backup"
        else -> "Ước tính"
    }

    fun publish(pct: Int) {
        val i = minOf(doneCount + 1, n)
        set(
            RunUi(
                title = if (finished) "Đã $title xong" + if (errN > 0) " · có lỗi" else "" else "Đang $title…",
                pct = pct,
                mode = modeText(),
                sub = if (finished) "Thành công $okN/$n" + if (errN > 0) " · Lỗi $errN" else ""
                else "Mục $i/$n · ${items[i - 1].label}",
                note = if (finished) "" else stage?.note ?: "",
                log = ArrayList(log),
                done = finished,
                okN = okN,
                errN = errN,
                total = n,
                extraLabel = extraLabel
            )
        )
        onProgress(pct, "Mục $i/$n")
    }

    fun calcPct(): Int {
        val now = System.currentTimeMillis()
        val within = if (stage != null) {
            val s = stage!!
            s.f + (s.c - s.f) * (1 - exp(-(now - stageT) / (tau * 1000.0)))
        } else {
            0.92 * (1 - exp(-(now - itemT0) / (tau * 1000.0)))
        }
        val p = minOf(99.0, (doneCount + minOf(within, 0.99)) * 100.0 / n)
        lastPct = maxOf(lastPct, p.roundToInt())
        return lastPct
    }

    publish(0)
    coroutineScope {
        val ticker = launch {
            var tick = 0
            while (isActive && !finished) {
                delay(400)
                tick++
                if (probeBk && tick % 5 == 0) {
                    try {
                        val p = parseBkRun(tb("bk log").out)
                        if (p != null && p.start >= itemT0 - 4000) {
                            if (stage == null || p.f != stage!!.f) stageT = System.currentTimeMillis()
                            stage = p
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Loi doc log tien do khong duoc lam dung lenh chinh.
                    }
                }
                if (!finished) publish(calcPct())
            }
        }
        try {
            for (item in items) {
                log.add(LogLine("› ${item.label}", 0))
                publish(calcPct())
                try {
                    val preErr = item.pre?.invoke()
                    if (preErr != null) {
                        errN++
                        log.add(LogLine(preErr, 2))
                    } else {
                        val r = tb(item.cmd)
                        val txt = (r.out + if (r.err.isNotBlank()) "\n" + r.err else "").trim()
                            .ifBlank { "(không có kết quả)" }
                        var good = r.code == 0 && Regex("^OK", RegexOption.MULTILINE).containsMatchIn(txt)
                        log.add(LogLine(txt, if (good) 1 else 2))
                        val postMsg = item.post?.invoke(r)
                        if (postMsg != null) {
                            val postGood = !postMsg.startsWith("ERR:")
                            log.add(LogLine(postMsg, if (postGood) 1 else 2))
                            if (!postGood) good = false
                        }
                        if (good) okN++ else errN++
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errN++
                    val detail = e.message?.take(240)?.takeIf { it.isNotBlank() }
                    log.add(LogLine("Lỗi khi ${item.label}: ${e.javaClass.simpleName}" +
                        (detail?.let { " — $it" } ?: ""), 2))
                }
                doneCount++
                itemT0 = System.currentTimeMillis()
                stage = null
                lastPct = maxOf(lastPct, minOf(99, doneCount * 100 / n))
                if (doneCount < n) publish(calcPct())
            }
        } finally {
            finished = true
            ticker.cancel()
        }
    }
    publish(100)
    return okN to errN
}

/** Ước tính % cho nút chạy đơn lẻ (track tau của buildGroups). */
private fun estPct(startMs: Long, tau: Int): Int {
    val within = 0.92 * (1 - exp(-(System.currentTimeMillis() - startMs) / (tau * 1000.0)))
    return minOf(99, (within * 100).roundToInt())
}

@Composable
private fun SheetShell(
    onDismiss: () -> Unit,
    allowDismiss: Boolean = true,
    show: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Dialog dùng chung GuardSheet (v1.5.4 bỏ bottom sheet): COUI
    // OverlayDialog gốc + blur vật liệu qua LocalPanelMaterialBlur
    // (shell chính đã có CouiOverlayHost làm root Scaffold), M3
    // BasicAlertDialog nền đặc.
    // Nơi gọi giữ sheet luôn composed và đổi [show] (Skill COUI mục
    // Dialogs and sheets) thay vì `if (show)` compose mới mỗi lần mở
    // gây giật; cuộn ruột reset về đầu mỗi lần mở vì ruột nay sống
    // qua lần đóng.
    val scrollState = rememberScrollState()
    LaunchedEffect(show) { if (show) scrollState.scrollTo(0) }
    com.quicktoolbox.kt.guard.ui.components.GuardSheet(
        onDismiss = onDismiss,
        allowDismiss = allowDismiss,
        show = show,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp).padding(bottom = 22.dp)
        ) { content() }
    }
}

@Composable
private fun SheetTitle(text: String) {
    val colors = AquamorphicTheme.colors
        io.github.suqi8.coui.kmp.basic.Text(
            text = text,
            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.headlineXS,
            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
        )


    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SheetButtons(
    cancelLabel: String?,
    okLabel: String,
    okBad: Boolean = false,
    okEnabled: Boolean = true,
    extraLabel: String? = null,
    onCancel: () -> Unit = {},
    onExtra: () -> Unit = {},
    onOk: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    Spacer(Modifier.height(16.dp))
    if (!(okBad && extraLabel != null)) {
        // COUI: DialogButtonBar chuẩn, hành động nguy hiểm ở neutral
        // (vẽ màu error), nút chính recommended, trong OverlayDialog
        // của GuardSheet.
        io.github.suqi8.coui.kmp.layout.DialogButtonBar(
            negative = cancelLabel?.let {
                io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(it) { onCancel() }
            },
            neutral = when {
                okBad -> io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                    okLabel, enabled = okEnabled
                ) { onOk() }
                extraLabel != null -> io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(extraLabel) { onExtra() }
                else -> null
            },
            positive = if (okBad) null else io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                okLabel, enabled = okEnabled, recommended = true
            ) { onOk() }
        )
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (cancelLabel != null) {
            SheetBtn(cancelLabel, com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY, Modifier.weight(1f)) { onCancel() }
        }
        if (extraLabel != null) {
            SheetBtn(extraLabel, com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY, Modifier.weight(1f)) { onExtra() }
        }
        SheetBtn(
            okLabel,
            if (okBad) com.quicktoolbox.kt.guard.ui.components.AppButtonKind.DANGER
            else com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
            Modifier.weight(1.45f),
            okEnabled
        ) { onOk() }
    }
}

@Composable
private fun SheetBtn(
    label: String,
    kind: com.quicktoolbox.kt.guard.ui.components.AppButtonKind,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    com.quicktoolbox.kt.guard.ui.components.AppButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        kind = kind,
        enabled = enabled,
    )
}

@Composable
private fun ConfirmSheet(req: ConfirmReq?, onDismiss: () -> Unit, onOk: () -> Unit) {
    val colors = AquamorphicTheme.colors
    // Luôn composed + cờ show: [req] null là đóng, ruột giữ yêu cầu
    // cuối qua lúc trượt ra (nút Huỷ/Xác nhận xoá state ngay, helper
    // gọi onDismiss sau animation khi đóng bằng cử chỉ/ấn ngoài).
    var lastReq by remember { mutableStateOf(ConfirmReq("")) }
    SideEffect { if (req != null) lastReq = req }
    val shown = req ?: lastReq
    SheetShell(onDismiss, show = req != null) {
        SheetTitle(shown.title)
        if (shown.msg.isNotBlank()) {
            Text(shown.msg, fontSize = 13.5.sp, color = colors.textSecondary)
            Spacer(Modifier.height(12.dp))
        }
        if (shown.warn.isNotBlank()) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(colors.warning.copy(alpha = 0.16f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(shown.warn, fontSize = 12.5.sp, color = colors.warning)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (shown.extraText.isNotBlank()) {
            TermBox(listOf(LogLine(shown.extraText, 0)), heightDp = 180)
        }
        SheetButtons(cancelLabel = "Huỷ", okLabel = shown.ok, okBad = shown.bad, onCancel = onDismiss) { onOk() }
    }
}

/**
 * Yêu cầu nhập/đặt mật khẩu mã hoá backup. [needConfirm] = đặt mật khẩu
 * mới khi sao lưu (nhập 2 lần, tối thiểu 8 ký tự); ngược lại là nhập
 * mật khẩu để mở bản mã hoá khi khôi phục. Mật khẩu không lưu ở đâu:
 * chỉ truyền CharArray cho hành động rồi nơi gọi xoá trắng sau khi dùng.
 */
private class PwReq(
    val title: String,
    val msg: String,
    val needConfirm: Boolean,
    val ok: String,
    val action: (CharArray) -> Unit
)

/**
 * Dialog mật khẩu giữa màn hình theo Skill COUI: GuardSheet
 * (OverlayDialog gốc + blur vật liệu) + SheetButtons (DialogButtonBar),
 * ô nhập viên COUI ẩn ký tự. Luôn composed + cờ show như ConfirmSheet;
 * mỗi lần mở xoá trắng ô nhập, không giữ mật khẩu qua lần đóng.
 */
@Composable
private fun PasswordSheet(req: PwReq?, onDismiss: () -> Unit) {
    val colors = AquamorphicTheme.colors
    var lastReq by remember { mutableStateOf<PwReq?>(null) }
    SideEffect { if (req != null) lastReq = req }
    val shown = req ?: lastReq
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(req) {
        if (req != null) {
            pw = ""
            pw2 = ""
            error = ""
        }
    }
    SheetShell(onDismiss, show = req != null) {
        if (shown != null) {
            SheetTitle(shown.title)
            Text(shown.msg, fontSize = 13.5.sp, color = colors.textSecondary)
            Spacer(Modifier.height(12.dp))
            TextInputField(
                value = pw,
                placeholder = "Mật khẩu",
                password = true,
                modifier = Modifier.fillMaxWidth()
            ) { pw = it }
            if (shown.needConfirm) {
                Spacer(Modifier.height(10.dp))
                TextInputField(
                    value = pw2,
                    placeholder = "Nhập lại mật khẩu",
                    password = true,
                    modifier = Modifier.fillMaxWidth()
                ) { pw2 = it }
            }
            if (error.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(error, fontSize = 13.sp, color = colors.danger)
            }
            SheetButtons(cancelLabel = "Huỷ", okLabel = shown.ok, onCancel = onDismiss) {
                when {
                    pw.isEmpty() -> error = "Hãy nhập mật khẩu."
                    shown.needConfirm && pw.length < 8 ->
                        error = "Mật khẩu cần tối thiểu 8 ký tự."
                    shown.needConfirm && pw != pw2 ->
                        error = "Hai lần nhập mật khẩu không khớp."
                    else -> {
                        val chars = pw.toCharArray()
                        pw = ""
                        pw2 = ""
                        error = ""
                        onDismiss()
                        shown.action(chars)
                    }
                }
            }
        }
    }
}

@Composable
private fun OutSheet(data: Pair<String, String>?, onDismiss: () -> Unit) {
    // Luôn composed + cờ show, giữ kết quả cuối qua lúc đóng như
    // ConfirmSheet.
    var lastData by remember { mutableStateOf("" to "") }
    SideEffect { if (data != null) lastData = data }
    val (title, text) = data ?: lastData
    SheetShell(onDismiss, show = data != null) {
        SheetTitle(title)
        TermBox(
            listOf(LogLine(text.trim().split("\n").takeLast(60).joinToString("\n").ifBlank { "(xong)" }, 0)),
            heightDp = 260
        )
        SheetButtons(cancelLabel = null, okLabel = "Đóng") { onDismiss() }
    }
}

@Composable
private fun TermBox(log: List<LogLine>, heightDp: Int = 260) {
    val colors = AquamorphicTheme.colors
    val scroll = rememberScrollState()
    LaunchedEffect(log.size) { scroll.scrollTo(scroll.maxValue) }
    Column(
        Modifier.fillMaxWidth().height(heightDp.dp)
            .clip(RoundedCornerShape(16.dp)).background(colors.terminalBg)
            .verticalScroll(scroll).padding(12.dp)
    ) {
        log.forEach { line ->
            Text(
                line.text,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace,
                color = when (line.kind) {
                    1 -> Color(0xFF5EE08A)
                    2 -> Color(0xFFFF8A80)
                    else -> Color(0xFFD7DAE0)
                }
            )
        }
    }
}

@Composable
private fun RunSheet(ui: RunUi?, onDismiss: () -> Unit, onExtra: () -> Unit) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    // Luôn composed + cờ show, giữ trạng thái chạy cuối qua lúc đóng
    // như ConfirmSheet (nút Đóng xoá runUi ngay, ruột không trống
    // giữa animation trượt ra).
    var lastUi by remember {
        mutableStateOf(RunUi("", 0, "", "", "", emptyList(), true, 0, 0, 0, null))
    }
    SideEffect { if (ui != null) lastUi = ui }
    val shown = ui ?: lastUi
    // Đang chạy thì không cho đóng bằng kéo/ấn ngoài/Back (allowDismiss
    // của GuardSheet, panel nảy lại như sheet log flash); trước đây chặn
    // bằng onDismiss có điều kiện + toast, helper nay chạy hết animation
    // đóng rồi mới gọi onDismiss nên phải khai rõ ở đây.
    SheetShell(onDismiss = onDismiss, allowDismiss = shown.done, show = ui != null) {
        SheetTitle(shown.title)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${shown.pct}%",
                fontSize = 44.sp, fontWeight = FontWeight.Bold, color = colors.primary
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(99.dp))
                    .background(
                        when {
                            shown.done && shown.errN > 0 -> colors.warning.copy(alpha = 0.22f)
                            shown.done -> colors.success.copy(alpha = 0.2f)
                            else -> colors.primaryContainer
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    shown.mode, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                    color = when {
                        shown.done && shown.errN > 0 -> colors.warning
                        shown.done -> colors.success
                        else -> colors.onPrimaryContainer
                    }
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        ProgressBar(
            pct = shown.pct,
            color = when {
                shown.done && shown.errN > 0 -> colors.warning
                shown.done -> colors.success
                else -> colors.primary
            },
            heightDp = 10
        )
        Spacer(Modifier.height(6.dp))
        Text(shown.sub, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Text(
            shown.note.ifBlank { " " },
            fontSize = 12.5.sp, color = colors.textSecondary,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )
        TermBox(shown.log)
        if (shown.done) {
            SheetButtons(
                cancelLabel = "Sao chép log",
                okLabel = "Đóng",
                extraLabel = shown.extraLabel,
                onCancel = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("log", shown.log.joinToString("\n") { it.text }))
                    toast(ctx, "Đã sao chép")
                },
                onExtra = onExtra
            ) { onDismiss() }
        }
    }
}

@Composable
private fun ProgressBar(pct: Int, color: Color, heightDp: Int = 4) {
    val colors = AquamorphicTheme.colors
    Box(
        Modifier.fillMaxWidth().height(heightDp.dp)
            .clip(RoundedCornerShape(99.dp)).background(colors.secondarySurface)
    ) {
        Box(
            Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).height(heightDp.dp)
                .clip(RoundedCornerShape(99.dp)).background(color)
        )
    }
}

// ---------- Component dùng chung theo style.css ----------

@Composable
private fun TabColumn(
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    // Khoảng trống cuối bên trong nội dung cuộn (v1.1.9): bù cho việc bỏ
    // padding dưới của Pane để nội dung tràn xuống dưới thanh tab như Coogle.
    bottomPadding: Dp = 28.dp,
    // Khoảng chừa đầu trang bên trong nội dung cuộn (v1.4.0): header app
    // chính phủ trên nội dung, nội dung cuộn qua dưới kính mờ đầu trang.
    topPadding: Dp = 0.dp,
    // Kéo xuống làm mới (v1.5.0, Skill COUI): chỉ gắn khi màn có dữ
    // liệu làm mới thật và tự cuộn; màn lồng trong LazyColumn của
    // CouiPage (Bảo trì) để CouiPage lo, không cuộn lồng.
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    // Bảo trì nằm trong LazyColumn của CouiPage nên không cuộn lồng.
    if (!scrollable || onRefresh == null) {
        val base = if (scrollable) {
            modifier.fillMaxSize().verticalScroll(rememberScrollState())
        } else {
            modifier.fillMaxWidth()
        }
        Column(base.padding(horizontal = 16.dp).padding(top = topPadding + 8.dp, bottom = bottomPadding)) { content() }
        return
    }
    com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        indicatorTopPadding = topPadding,
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topPadding + 8.dp, bottom = bottomPadding)
        ) { content() }
    }
}

@Composable
private fun GroupTitle(text: String, first: Boolean = false) {
    val colors = AquamorphicTheme.colors
        // Tiêu đề nhóm COUI gốc như Coogle/ColorTweaks.
        Box(Modifier.padding(top = if (first) 8.dp else 22.dp, bottom = 8.dp)) {
            io.github.suqi8.coui.kmp.basic.SmallTitle(text = text)
        }
        return


    Text(
        text,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.primary,
        modifier = Modifier.padding(start = 8.dp, top = if (first) 8.dp else 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun CardTitle(text: String) {
    val colors = AquamorphicTheme.colors
        io.github.suqi8.coui.kmp.basic.Text(
            text = text,
            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.headlineXS,
            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
        )


    Spacer(Modifier.height(10.dp))
}

@Composable
private fun GNote(text: String) {
    val colors = AquamorphicTheme.colors
        io.github.suqi8.coui.kmp.basic.Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.bodyS,
            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelSecondary
        )


    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Pill(text: String, on: Boolean) {
    val colors = AquamorphicTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(99.dp))
            .background(if (on) colors.primaryContainer else colors.secondarySurface)
            .padding(horizontal = 8.dp, vertical = 1.dp)
    ) {
        Text(
            text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            color = if (on) colors.onPrimaryContainer else colors.textSecondary, maxLines = 1
        )
    }
}

@Composable
private fun QtSwitch(checked: Boolean, enabled: Boolean = true, bad: Boolean = false, onChange: (Boolean) -> Unit) {
    com.quicktoolbox.kt.guard.ui.components.AppSwitch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        danger = bad
    )
}

/** Hàng chức năng: tên 16sp + pill Bật/Tắt (tuỳ chọn) + dòng phụ + điều khiển bên phải. */
@Composable
private fun ItemRow(
    title: String,
    sub: String,
    pillOn: Boolean? = null,
    subColor: Color? = null,
    progressPct: Int? = null,
    trailing: @Composable () -> Unit
) {
    val colors = AquamorphicTheme.colors
    // Phụ đề hướng dẫn ẩn sau icon chữ i; trạng thái/giá trị thật giữ hiện.
    val (visibleSub, guideSub) = com.quicktoolbox.kt.guard.ui.components.splitGuideSummary(sub)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                        io.github.suqi8.coui.kmp.basic.Text(
                            text = title,
                            modifier = Modifier.weight(1f, fill = false),
                            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.headlineXS,
                            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
                        )


                    if (pillOn != null) {
                        Spacer(Modifier.width(8.dp))
                        Pill(if (pillOn) "Bật" else "Tắt", pillOn)
                    }
                    if (guideSub != null) {
                        com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                            title = title, guide = guideSub,
                        )
                    }
                }
                if (!visibleSub.isNullOrBlank()) {
                    if (subColor == null) {
                        io.github.suqi8.coui.kmp.basic.Text(
                            text = visibleSub,
                            modifier = Modifier.padding(top = 2.dp),
                            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.bodyS,
                            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelSecondary
                        )
                    } else {
                        Text(
                            visibleSub, fontSize = 12.5.sp, lineHeight = 17.sp,
                            color = subColor ?: colors.textSecondary,
                            fontWeight = if (subColor != null) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            trailing()
        }
        if (progressPct != null) {
            Spacer(Modifier.height(8.dp))
            ProgressBar(progressPct, colors.primary, heightDp = 4)
        }
    }
}

@Composable
private fun PillButton(
    label: String,
    primary: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Nút theo Skill COUI (v1.4.3): AppButton dùng TextButton gốc COUI
    // (bậc Small khi là nút phụ trong hàng), M3 giữ nút M3 tương ứng.
    com.quicktoolbox.kt.guard.ui.components.AppButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        kind = when {
            danger -> com.quicktoolbox.kt.guard.ui.components.AppButtonKind.DANGER
            primary -> com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY
            else -> com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY
        },
        small = true,
        enabled = enabled,
    )
}

@Composable
private fun SmallPillButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    com.quicktoolbox.kt.guard.ui.components.AppButton(
        label = label,
        onClick = onClick,
        kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
        small = true,
        enabled = enabled,
    )
}

/** Nút CTA lớn cuối tab: AppButton bậc Large, đang chạy hiện % ở nhãn. */
@Composable
private fun CtaButton(
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    progressPct: Int? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val running = progressPct != null
    com.quicktoolbox.kt.guard.ui.components.AppButton(
        label = if (running) "$label · ${progressPct!!.coerceIn(0, 100)}%" else label,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        kind = if (danger) com.quicktoolbox.kt.guard.ui.components.AppButtonKind.DANGER
        else com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
        enabled = enabled && !running,
    )
}

/** Thanh chọn phân đoạn: dùng chung AppSegmentedRow chuẩn COUI/M3 toàn app. */
@Composable
private fun SegRow(
    options: List<Pair<String, String>>,
    selected: Set<String>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    com.quicktoolbox.kt.guard.ui.components.AppSegmentedRow(options, selected, modifier, onSelect)
}

@Composable
private fun SearchField(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    // Ô tìm kiếm theo Skill COUI (v1.4.3): InputField gốc + nút Huỷ khi
    // đã ấn vào thanh tìm kiếm, dùng chung toàn app.
    com.quicktoolbox.kt.guard.ui.components.AppSearchField(
        query = value,
        onQueryChange = onChange,
        placeholder = placeholder,
        modifier = modifier,
    )
}

@Composable
private fun TextInputField(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    password: Boolean = false,
    onDone: () -> Unit = {},
    onChange: (String) -> Unit
) {
    val colors = AquamorphicTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = colors.textPrimary, fontSize = 14.sp,
            fontFamily = io.github.suqi8.coui.kmp.theme.COUITheme.fontFamily
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                password -> KeyboardType.Password
                numeric -> KeyboardType.Number
                else -> KeyboardType.Text
            },
            imeAction = ImeAction.Done
        ),
        visualTransformation = if (password) {
            androidx.compose.ui.text.input.PasswordVisualTransformation()
        } else {
            androidx.compose.ui.text.input.VisualTransformation.None
        },
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp))
                    .background(
                        io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.secondaryContainer
                    )
                    .padding(horizontal = 16.dp, vertical = 11.dp)
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 14.sp, color = colors.textSecondary, maxLines = 1)
                }
                inner()
            }
        }
    )
}

@Composable
private fun EmptyText(text: String) {
    val colors = AquamorphicTheme.colors
    Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
            io.github.suqi8.coui.kmp.basic.Text(
                text = text,
                style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.bodyS,
                color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelSecondary
            )


    }
}

@Composable
private fun ToolsRow(countText: String, onAll: () -> Unit, onNone: () -> Unit) {
    val colors = AquamorphicTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(countText, fontSize = 12.sp, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        SmallPillButton("Chọn tất cả") { onAll() }
        Spacer(Modifier.width(8.dp))
        SmallPillButton("Bỏ chọn") { onNone() }
    }
}

@Composable
private fun CheckBox(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val colors = AquamorphicTheme.colors
    // Checkbox gốc COUI (state/onClick) thay Material 3: ấn thì đảo
    // trạng thái hiện tại, màu nền đã chọn theo primary như cũ.
    Checkbox(
        state = if (checked) ToggleableState.On else ToggleableState.Off,
        onClick = { onChange(!checked) },
        enabled = enabled,
        colors = CheckboxDefaults.checkboxColors(
            checkedBackgroundColor = colors.primary,
        ),
    )
}

// ---------- Bảo trì (dọn cache/dexopt) ----------
// Tab Hệ thống đã bỏ hẳn ở v1.3.5 theo yêu cầu của Nguyễn: nhà phát
// triển/ADB/SystemUI/Launcher/hiển thị chạm/vị trí con trỏ chỉ còn ở
// ô Cài đặt nhanh (Tiles.kt). Hàm này chỉ còn phục vụ mục Bảo trì
// trong ColorTweaks (maintenanceOnly = true).

@Composable
fun SystemTabScreen(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    maintenanceOnly: Boolean = false,
    bottomPadding: Dp = 28.dp,
    // Màn Bảo trì (ColorTweaks) đăng ký nhận đúng hàm loadCache để
    // pull-to-refresh chờ nạp cache thật thay vì delay cố định.
    onLoadCacheReady: ((suspend () -> Unit) -> Unit)? = null,
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheKB by remember { mutableStateOf<Long?>(null) }
    var confirm by remember { mutableStateOf<ConfirmReq?>(null) }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var outSheet by remember { mutableStateOf<Pair<String, String>?>(null) }
    var runUi by remember { mutableStateOf<RunUi?>(null) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var rowPct by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var rowDone by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var showCache by remember { mutableStateOf(false) }

    val loadCache: suspend () -> Unit = {
        val r = tb("cache size")
        val v = r.out.trim().toLongOrNull()
        cacheKB = if (v != null && r.code == 0) v else 0L
    }
    SideEffect { onLoadCacheReady?.invoke(loadCache) }
    LaunchedEffect(refreshKey) {
        loadCache()
    }
    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()

    // Nút chạy lệnh đơn lẻ: % ước tính trên hàng, toast + sheet kết quả như buildGroups.
    fun runBtn(key: String, label: String, cmd: String, tau: Int, quiet: Boolean = false) {
        if (busyKey != null) return
        busyKey = key
        rowDone = rowDone - key
        scope.launch {
            toast(ctx, "Đang chạy…")
            val t0 = System.currentTimeMillis()
            val ticker = launch {
                while (isActive) {
                    rowPct = rowPct + (key to estPct(t0, tau))
                    delay(400)
                }
            }
            val r = tb(cmd)
            ticker.cancel()
            rowPct = rowPct - key
            val out = (r.out + if (r.err.isNotBlank()) "\n" + r.err else "").trim()
            rowDone = rowDone + (key to if (r.code == 0) "Xong · 100%" else "Xong · có lỗi (xem log)")
            toast(ctx, if (r.code == 0) "Xong" else "Có lỗi")
            if (out.isNotBlank() && !(quiet && r.code == 0)) outSheet = label to out
            busyKey = null
            delay(1800)
            rowDone = rowDone - key
        }
    }

    fun confirmThen(req: ConfirmReq, action: () -> Unit) {
        confirm = req
        confirmAction = action
    }

    TabColumn(
        modifier, scrollable = !maintenanceOnly, bottomPadding = bottomPadding,
        isRefreshing = refreshState.isRefreshing,
        onRefresh = if (maintenanceOnly) null else {
            { scope.launch { refreshState.run { loadCache() } } }
        },
    ) {
        if (!maintenanceOnly) GroupTitle("Bảo trì")
        Card(modifier = Modifier.fillMaxWidth()) {
            // Skill COUI mục 3-4 (v1.7.0): nhóm hàng bằng Card +
            // CardListGroup như LuckyTool (v1.6.2), thay khung
            // AquamorphicCard cũ (không divider/bo góc).
            // v1.7.1: hàng về lại SysBtnRow (ItemRow) vì BasicComponent
            // bóp nút ở endActions thành "..." (thư viện COUI không có
            // tiền lệ nút trong endActions; LuckyTool chỉ có switch/mũi
            // tên). Nhóm CardListGroup giữ divider/bo góc; chữ nút và
            // màu trạng thái chạy/xong/lỗi về như cũ.
            CardListGroup {
                item {
                    SysBtnRow(
                        rowPct["cache"], rowDone["cache"], busyKey == null, "Dọn cache ứng dụng",
                        if (cacheKB == null) "Đang tính dung lượng cache…"
                        else "Cache của mọi app: khoảng ${fmtKB(cacheKB!!)} (bộ nhớ app + Android/data)",
                        "Dọn"
                    ) { showCache = true }
                }
                item {
                    SysBtnRow(
                        rowPct["dexopt"], rowDone["dexopt"], busyKey == null, "Tối ưu ART (speed-profile)",
                        "Biên dịch lại app theo thói quen dùng để mở nhanh hơn · mất vài phút", "Chạy"
                    ) {
                        confirmThen(
                            ConfirmReq(
                                "Tối ưu ART toàn bộ app?",
                                "Có thể mất vài phút, máy nóng và tốn pin. Giữ app mở đến khi xong.",
                                ok = "Chạy"
                            )
                        ) { runBtn("dexopt", "Tối ưu ART (speed-profile)", "act dexopt", tau = 90) }
                    }
                }
                item {
                    SysBtnRow(
                        rowPct["bgdexopt"], rowDone["bgdexopt"], busyKey == null, "Chạy bg-dexopt-job",
                        "Chạy ngay tác vụ tối ưu app nền của hệ thống (thường chỉ chạy khi sạc, máy rảnh)", "Chạy"
                    ) {
                        confirmThen(
                            ConfirmReq(
                                "Chạy bg-dexopt-job?",
                                "Tác vụ tối ưu nền của hệ thống, chạy theo yêu cầu một lần. Giữ app mở đến khi xong.",
                                ok = "Chạy"
                            )
                        ) { runBtn("bgdexopt", "Chạy bg-dexopt-job", "act bgdexopt", tau = 60) }
                    }
                }
            }
        }
    }

    CacheSheet(
        totalKB = cacheKB,
        show = showCache,
        onDismiss = { showCache = false },
        onRun = { items, tau ->
            showCache = false
            if (busyKey != null) return@CacheSheet
            busyKey = "cache"
            scope.launch {
                runItems(
                    title = "dọn cache",
                    items = items,
                    tau = tau,
                    onProgress = { p, _ -> rowPct = rowPct + ("cache" to p) },
                    set = { runUi = it }
                )
                rowPct = rowPct - "cache"
                busyKey = null
                loadCache()
            }
        }
    )
    // Sheet luôn composed + cờ show theo confirm (null = đóng, ruột
    // giữ yêu cầu cuối qua lúc trượt ra).
    ConfirmSheet(confirm, onDismiss = { confirm = null; confirmAction = null }) {
        val action = confirmAction
        confirm = null
        confirmAction = null
        action?.invoke()
    }
    OutSheet(outSheet) { outSheet = null }
    RunSheet(runUi, onDismiss = { runUi = null }, onExtra = {})
}

/** Hàng Bảo trì: ItemRow cũ (chữ nút + màu trạng thái giữ nguyên). */
@Composable
private fun SysBtnRow(
    pct: Int?,
    done: String?,
    enabled: Boolean,
    label: String,
    sub: String,
    button: String,
    onClick: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    // Lề ngang 16dp thay lề trong của AquamorphicCard cũ
    // (CardListGroup không tự thêm lề cho nội dung tuỳ biến).
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ItemRow(
            title = label,
            sub = when {
                pct != null -> "Đang chạy · $pct%"
                done != null -> done
                else -> sub
            },
            subColor = when {
                pct != null -> colors.primary
                done != null && done.contains("lỗi") -> colors.danger
                done != null -> colors.primary
                else -> null
            },
            progressPct = pct
        ) {
            PillButton(button, enabled = enabled) { onClick() }
        }
    }
}

/** Sheet Dọn cache: tất cả ứng dụng hoặc chọn từng ứng dụng (openCacheMenu). */
@Composable
private fun CacheSheet(
    totalKB: Long?,
    show: Boolean,
    onDismiss: () -> Unit,
    onRun: (List<RunItem>, Int) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("all") }
    var list by remember { mutableStateOf<List<Triple<String, Long, String>>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var q by rememberSaveable { mutableStateOf("") }

    // Luôn composed + cờ show: mở lại phải quét cache/lựa chọn mới
    // như khi sheet còn compose theo `if (show)` (mode/từ khoá vẫn
    // rememberSaveable như cũ), không giữ danh sách cache đã dọn.
    LaunchedEffect(show) {
        if (show) {
            list = null
            sel = emptySet()
            loading = false
        }
    }

    fun load() {
        if (list != null || loading) return
        loading = true
        scope.launch {
            val r = tb("cache list")
            val rows = lines(r.out).mapNotNull { l ->
                val parts = l.split("|")
                val pkg = parts.getOrNull(0) ?: return@mapNotNull null
                if (!RE_PKG.matches(pkg)) null
                else Triple(pkg, parts.getOrNull(1)?.toLongOrNull() ?: 0L, "")
            }
            val labels = labelMapIo(ctx, rows.map { it.first })
            list = rows.map { Triple(it.first, it.second, labels[it.first] ?: "") }
            loading = false
        }
    }

    // App đã chọn lên đầu (quy tắc chung toàn app), còn lại dung lượng giảm dần.
    val vis = (list ?: emptyList()).filter {
        q.isBlank() || (it.first + " " + it.third).lowercase().contains(q.lowercase())
    }.sortedWith(
        compareByDescending<Triple<String, Long, String>> { it.first in sel }
            .thenByDescending { it.second },
    )
    val selKB = (list ?: emptyList()).filter { it.first in sel }.sumOf { it.second }

    SheetShell(onDismiss, show = show) {
        SheetTitle("Dọn cache ứng dụng")
        SegRow(
            options = listOf("all" to "Tất cả ứng dụng", "pick" to "Chọn ứng dụng"),
            selected = setOf(mode),
            modifier = Modifier.fillMaxWidth()
        ) { key ->
            mode = key
            if (key == "pick") load()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (mode == "all") {
                "Dọn cache của mọi ứng dụng" +
                    (if (totalKB == null) "" else " (khoảng ${fmtKB(totalKB)})") +
                    " bằng pm trim-caches; nếu ROM dọn chưa đủ sẽ xoá thủ công thư mục cache. " +
                    "Ứng dụng có thể tải lại chậm lần đầu."
            } else {
                "Chọn app cần dọn: mỗi app bị dừng (force-stop) rồi xoá cache trong bộ nhớ app " +
                    "và Android/data. App đã chọn lên đầu, còn lại xếp theo dung lượng cache giảm dần."
            },
            fontSize = 13.5.sp, color = colors.textSecondary
        )
        if (mode == "pick") {
            Spacer(Modifier.height(10.dp))
            SearchField(q, "Tìm ứng dụng…") { q = it }
            ToolsRow(
                countText = if (list != null) "Đã chọn ${sel.size} / ${list!!.size} app có cache" else "",
                onAll = { sel = sel + vis.map { it.first } },
                onNone = { sel = emptySet() }
            )
            when {
                loading -> EmptyText("Đang quét cache…")
                vis.isEmpty() -> EmptyText(
                    if (!list.isNullOrEmpty()) "Không có kết quả" else "Không có ứng dụng nào có cache"
                )
                else -> com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                    entries = vis.map { (pkg, kb, label) ->
                        com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                            key = pkg,
                            pkg = pkg,
                            label = label.ifBlank { pkg },
                            subtitle = if (label.isNotBlank()) {
                                "$pkg · ${fmtKB(kb)}"
                            } else {
                                fmtKB(kb)
                            },
                            selected = pkg in sel,
                        )
                    },
                    onToggle = { entry, on ->
                        sel = if (on) sel + entry.key else sel - entry.key
                    },
                    maxHeight = 300.dp,
                    trailingMode =
                        com.quicktoolbox.kt.guard.ui.components.AppListTrailingMode.CHECK,
                )
            }
        }
        SheetButtons(
            cancelLabel = "Huỷ",
            okLabel = if (mode == "all") "Dọn tất cả"
            else if (sel.isNotEmpty()) "Dọn ${sel.size} app · ${fmtKB(selKB)}" else "Chọn ứng dụng",
            okEnabled = mode == "all" || sel.isNotEmpty(),
            onCancel = onDismiss
        ) {
            if (mode == "all") {
                onRun(listOf(RunItem("Tất cả ứng dụng", "act trim")), 10)
            } else {
                val items = (list ?: emptyList()).filter { it.first in sel }
                    .map { RunItem(it.third.ifBlank { it.first }, "cache app ${it.first}") }
                if (items.isNotEmpty()) onRun(items, 8)
            }
        }
    }
}

// ---------- Tab Mạng (NET_GROUPS: Private DNS + Thông số mạng + Chặn mạng) ----------

private val DNS_PRESETS = listOf(
    "Google" to "dns.google",
    "Cloudflare" to "one.one.one.one",
    "Cloudflare (chặn mã độc)" to "security.cloudflare-dns.com",
    "AdGuard (chặn QC)" to "dns.adguard-dns.com",
    "Quad9" to "dns.quad9.net"
)

private fun sigLevel(v: Int, good: Int, ok: Int): String = if (v >= good) "Tốt" else if (v >= ok) "Khá" else "Yếu"

private fun fmtSpd(kbs: Double): String =
    if (kbs >= 1024) String.format(java.util.Locale.US, "%.2f MB/s", kbs / 1024)
    else "${kbs.roundToInt()} KB/s"

private fun mbpsToKbs(m: Double): Double = m * 1e6 / 8 / 1024

/**
 * Đo tải xuống 4 luồng song song tối đa ~8 giây qua speed.cloudflare.com,
 * tương đương measureDown (fetch) của app.js nhưng bằng HttpURLConnection.
 * Trả về Mbps; ném lỗi nếu nhận dưới 1000 byte để bên gọi dùng dự phòng tb.sh.
 * (v1.7.6) onSpeed báo tốc độ tức thời từng khoảng, giá trị trả về vẫn là
 * trung bình cả lần đo (tổng byte / tổng thời gian).
 */
private suspend fun measureDown(onSpeed: (Double) -> Unit): Double {
    val bytes = AtomicLong(0)
    val t0 = System.currentTimeMillis()
    val conns = java.util.Collections.synchronizedList(ArrayList<HttpURLConnection>())
    val lastReport = AtomicLong(0)
    val lastBytes = AtomicLong(0)
    val lastTime = AtomicLong(t0)
    coroutineScope {
        val killer = launch(Dispatchers.IO) {
            delay(8000)
            synchronized(conns) { conns.forEach { runCatching { it.disconnect() } } }
        }
        val jobs = (0 until 4).map { i ->
            async(Dispatchers.IO) {
                runCatching {
                    val url = URL("https://speed.cloudflare.com/__down?bytes=50000000&r=${Math.random()}-$i")
                    val conn = url.openConnection() as HttpURLConnection
                    conns.add(conn)
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    conn.useCaches = false
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (System.currentTimeMillis() - t0 < 8000) {
                            val n = input.read(buf)
                            if (n < 0) break
                            val total = bytes.addAndGet(n.toLong())
                            val dt = (System.currentTimeMillis() - t0) / 1000.0
                            val now = System.currentTimeMillis()
                            if (dt > 0.4 && now - lastReport.get() > 200) {
                                lastReport.set(now)
                                // (v1.7.6): số live là tốc độ TỨC THỜI
                                // từng khoảng (byte tăng thêm / thời gian
                                // tăng thêm); số cuối vẫn là trung bình
                                // cả lần đo (tổng byte / tổng thời gian).
                                val prevBytes = lastBytes.getAndSet(total)
                                val prevTime = lastTime.getAndSet(now)
                                val dTime = (now - prevTime) / 1000.0
                                if (dTime > 0) onSpeed((total - prevBytes) * 8 / dTime / 1e6)
                            }
                        }
                    }
                }
            }
        }
        jobs.awaitAll()
        killer.cancel()
    }
    val dt = (System.currentTimeMillis() - t0) / 1000.0
    if (bytes.get() < 1000) throw IllegalStateException("Không tải được dữ liệu")
    return bytes.get() * 8 / dt / 1e6
}

/** Đo tải lên 4 luồng, mỗi luồng POST 8 MB, tối đa ~8 giây (measureUp của app.js). (v1.7.6) onSpeed báo tốc độ tức thời từng khoảng, giá trị trả về vẫn là trung bình cả lần đo. */
private suspend fun measureUp(onSpeed: (Double) -> Unit): Double {
    val loaded = AtomicLong(0)
    val t0 = System.currentTimeMillis()
    val conns = java.util.Collections.synchronizedList(ArrayList<HttpURLConnection>())
    val lastReport = AtomicLong(0)
    val lastBytes = AtomicLong(0)
    val lastTime = AtomicLong(t0)
    coroutineScope {
        val killer = launch(Dispatchers.IO) {
            delay(8000)
            synchronized(conns) { conns.forEach { runCatching { it.disconnect() } } }
        }
        val jobs = (0 until 4).map { i ->
            async(Dispatchers.IO) {
                runCatching {
                    val url = URL("https://speed.cloudflare.com/__up?r=${Math.random()}-$i")
                    val conn = url.openConnection() as HttpURLConnection
                    conns.add(conn)
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    conn.doOutput = true
                    conn.requestMethod = "POST"
                    conn.setFixedLengthStreamingMode(8_000_000)
                    conn.outputStream.use { out ->
                        val chunk = ByteArray(64 * 1024)
                        var sent = 0
                        while (sent < 8_000_000 && System.currentTimeMillis() - t0 < 8000) {
                            val n = minOf(chunk.size, 8_000_000 - sent)
                            out.write(chunk, 0, n)
                            sent += n
                            val total = loaded.addAndGet(n.toLong())
                            val dt = (System.currentTimeMillis() - t0) / 1000.0
                            val now = System.currentTimeMillis()
                            if (dt > 0.4 && now - lastReport.get() > 200) {
                                lastReport.set(now)
                                // (v1.7.6): số live là tốc độ TỨC THỜI
                                // từng khoảng, số cuối vẫn là trung bình
                                // cả lần đo (như tải xuống).
                                val prevBytes = lastBytes.getAndSet(total)
                                val prevTime = lastTime.getAndSet(now)
                                val dTime = (now - prevTime) / 1000.0
                                if (dTime > 0) onSpeed((total - prevBytes) * 8 / dTime / 1e6)
                            }
                        }
                        out.flush()
                    }
                    runCatching { conn.responseCode }
                }
            }
        }
        jobs.awaitAll()
        killer.cancel()
    }
    val dt = (System.currentTimeMillis() - t0) / 1000.0
    if (loaded.get() < 1000) throw IllegalStateException("Không tải lên được dữ liệu")
    return loaded.get() * 8 / dt / 1e6
}

@Composable
fun NetworkTabScreen(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    onShowLog: (String) -> Unit = {},
    bottomPadding: Dp = 28.dp,
    topPadding: Dp = 0.dp,
    // Pane có đang hiện không (BackHandler Chặn mạng chỉ nhận back khi hiện)
    // và nonce mở thẳng màn Chặn mạng từ tìm kiếm.
    active: Boolean = true,
    firewallNonce: Int = 0
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var fwInfo by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var blocked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var applied by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var signal by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var signalNote by remember { mutableStateOf("Đang đọc…") }
    var dnsInput by rememberSaveable { mutableStateOf("") }
    var showFw by rememberSaveable { mutableStateOf(false) }
    var dnsBusy by remember { mutableStateOf(false) }
    var stateLoaded by remember { mutableStateOf(false) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var rowPct by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var rowDone by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // Tốc độ mạng
    var pingText by remember { mutableStateOf("—") }
    var jitterText by remember { mutableStateOf("—") }
    var downText by remember { mutableStateOf("—") }
    var upText by remember { mutableStateOf("—") }
    var speedStatus by remember { mutableStateOf("Chưa đo") }
    var speedLabel by remember { mutableStateOf("Đo ping & tốc độ") }
    var speedBusy by remember { mutableStateOf(false) }

    val loadState: suspend () -> Unit = {
        state = kv(tb("state").out)
        stateLoaded = true
    }
    val loadFw: suspend () -> Unit = {
        coroutineScope {
            val conf = async { tb("fw conf") }
            val status = async { tb("fw status") }
            blocked = nums(conf.await().out).toSet()
            fwInfo = kv(status.await().out)
            applied = nums(fwInfo["applied"] ?: "").toSet()
        }
    }
    val loadSignal: suspend () -> Unit = {
        val d = kv(tb("net signal").out)
        signal = d
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        signalNote = "Cập nhật $time" +
            (d["net_if"]?.takeIf { it.isNotBlank() }?.let { " · giao diện $it" } ?: "") +
            (if (d["net_type"] == "wifi" && !d["mob_rsrp"].isNullOrBlank())
                " · di động: ${d["mob_rsrp"]} dBm" else "")
    }
    LaunchedEffect(refreshKey) {
        loadState()
        loadFw()
        loadSignal()
    }
    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    val signalRefreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()

    fun dnsCmd(args: String, okMsg: String) {
        if (dnsBusy) return
        dnsBusy = true
        scope.launch {
            val r = tb("dns $args")
            toast(ctx, if (r.code == 0) okMsg else "Lỗi: ${errText(r)}")
            loadState()
            dnsBusy = false
        }
    }

    LaunchedEffect(firewallNonce) {
        if (firewallNonce > 0) showFw = true
    }

    fun runSpeed() {
        if (speedBusy) return
        speedBusy = true
        scope.launch {
            pingText = "—"; jitterText = "—"; downText = "—"; upText = "—"
            val why = ArrayList<String>()
            val wv = ArrayList<String>()
            try {
                speedLabel = "Đang đo ping…"
                speedStatus = "Đang ping…"
                val d = kv(tb("net ping").out)
                val pingAvg = d["ping_avg"]?.toDoubleOrNull()
                if (pingAvg != null) {
                    val loss = d["ping_loss"]?.toDoubleOrNull() ?: 0.0
                    pingText = String.format(java.util.Locale.US, "%.1f ms", pingAvg) +
                        if (loss > 0) " · mất ${d["ping_loss"]}%" else ""
                    jitterText = d["ping_jitter"]?.toDoubleOrNull()
                        ?.let { String.format(java.util.Locale.US, "%.1f ms", it) } ?: "N/A"
                } else {
                    pingText = "Lỗi"
                    jitterText = "N/A"
                    why.add("ping: ${d["ping_err"]?.ifBlank { "không có kết quả" } ?: "không có kết quả"}")
                }
                speedLabel = "Đang đo tải xuống…"
                speedStatus = "Đang đo tải xuống (tối đa ~8 giây)…"
                try {
                    downText = fmtSpd(mbpsToKbs(measureDown { v -> downText = fmtSpd(mbpsToKbs(v)) }))
                } catch (e: Exception) {
                    wv.add("Tải xuống trực tiếp: ${e.message ?: e}")
                    speedStatus = "Đang đo bằng 4 luồng (~8 giây)…"
                    downText = "…"
                    val x = kv(tb("net down").out)
                    val kbs = x["down_kbs"]?.toDoubleOrNull()
                    if (kbs != null) downText = fmtSpd(kbs)
                    else {
                        downText = "Lỗi"
                        why.add("tải xuống: ${x["down_err"] ?: ""} · ${wv[0]}")
                    }
                }
                speedLabel = "Đang đo tải lên…"
                speedStatus = "Đang đo tải lên (tối đa ~8 giây)…"
                try {
                    upText = fmtSpd(mbpsToKbs(measureUp { v -> upText = fmtSpd(mbpsToKbs(v)) }))
                } catch (e: Exception) {
                    wv.add("Tải lên trực tiếp: ${e.message ?: e}")
                    speedStatus = "Đang đo bằng 4 luồng (~8 giây)…"
                    upText = "…"
                    val x = kv(tb("net up").out)
                    val kbs = x["up_kbs"]?.toDoubleOrNull()
                    if (kbs != null) upText = fmtSpd(kbs)
                    else {
                        upText = "Lỗi"
                        why.add("tải lên: ${x["up_err"] ?: ""} · ${wv.last()}")
                    }
                }
                val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                    .format(java.util.Date())
                speedStatus = "Đo lúc $time" + if (why.isNotEmpty()) " · " + why.joinToString(" | ") else ""
                loadSignal()
            } finally {
                speedBusy = false
                speedLabel = "Đo lại"
            }
        }
    }

    if (showFw) {
        FirewallScreen(
            active = active,
            modifier = modifier,
            bottomPadding = bottomPadding,
            topPadding = topPadding,
            state = state,
            fwInfo = fwInfo,
            blocked = blocked,
            applied = applied,
            onBlockedChange = { blocked = it },
            onReloadFw = { scope.launch { loadFw() } },
            onReloadState = { scope.launch { loadState() } },
            onShowLog = onShowLog,
            onClose = {
                showFw = false
                scope.launch {
                    loadFw()
                    loadState()
                }
            }
        )
        return
    }

    val dnsMode = when (state["dns_mode"]) {
        "off" -> "off"
        "hostname" -> "host"
        else -> "auto"
    }
    val dnsHost = (state["dns_host"] ?: "").lowercase()
    val savedHosts = (state["dns_saved"] ?: "").split(",").filter { validHost(it) }

    TabColumn(
        modifier, bottomPadding = bottomPadding, topPadding = topPadding,
        isRefreshing = refreshState.isRefreshing,
        onRefresh = {
            scope.launch {
                refreshState.run {
                    loadState()
                    loadFw()
                    loadSignal()
                }
            }
        },
    ) {
        GroupTitle("Mạng & DNS", first = true)
        AquamorphicCard {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Private DNS", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Pill(
                        when (dnsMode) {
                            "off" -> "Tắt"
                            "host" -> "Tùy chỉnh"
                            else -> "Auto"
                        },
                        dnsMode == "host"
                    )
                }
                Text(
                    when (dnsMode) {
                        "host" -> dnsHost
                        "off" -> "Không dùng DNS mã hoá"
                        else -> "Tự dùng DNS riêng nếu nhà mạng hỗ trợ"
                    },
                    fontSize = 12.5.sp, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                )
                SegRow(
                    options = listOf("off" to "Tắt", "auto" to "Auto", "host" to "Tùy chỉnh"),
                    selected = setOf(dnsMode),
                    modifier = Modifier.fillMaxWidth()
                ) { key ->
                    if (dnsBusy || !stateLoaded) return@SegRow
                    when (key) {
                        "off" -> dnsCmd("off", "Private DNS: Tắt")
                        "auto" -> dnsCmd("auto", "Private DNS: Tự động")
                        else -> {
                            val h = state["dns_host"] ?: ""
                            if (validHost(h)) dnsCmd("host $h", "Private DNS: $h")
                            else toast(ctx, "Nhập hostname DNS bên dưới hoặc chọn nhanh")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DNS_PRESETS.forEach { (label, host) ->
                        DnsChip(label, dnsMode == "host" && dnsHost == host, canDelete = false, enabled = !dnsBusy && stateLoaded,
                            onClick = { dnsCmd("host $host", "Private DNS: $host") }, onDelete = {})
                    }
                    savedHosts.filter { h -> DNS_PRESETS.none { it.second == h } }.forEach { host ->
                        DnsChip(host, dnsMode == "host" && dnsHost == host, canDelete = true, enabled = !dnsBusy && stateLoaded,
                            onClick = { dnsCmd("host $host", "Private DNS: $host") },
                            onDelete = { dnsCmd("drop $host", "Đã xoá $host") })
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextInputField(
                    value = dnsInput,
                    placeholder = "Hostname, vd: dns.google",
                    modifier = Modifier.fillMaxWidth(),
                    onDone = {
                        val h = dnsInput.trim().lowercase()
                        if (validHost(h)) dnsCmd("host $h", "Private DNS: $h")
                        else toast(
                            ctx,
                            "Hostname không hợp lệ (vd: dns.google). Private DNS cần tên miền, không dùng IP."
                        )
                    }
                ) { dnsInput = it }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Áp dụng", enabled = !dnsBusy && stateLoaded, modifier = Modifier.weight(1f)) {
                        val h = dnsInput.trim().lowercase()
                        if (validHost(h)) dnsCmd("host $h", "Private DNS: $h")
                        else toast(
                            ctx,
                            "Hostname không hợp lệ (vd: dns.google). Private DNS cần tên miền, không dùng IP."
                        )
                    }
                    PillButton("Lưu", primary = false, enabled = !dnsBusy && stateLoaded, modifier = Modifier.weight(1f)) {
                        val h = dnsInput.trim().lowercase()
                        if (validHost(h)) dnsCmd("save $h", "Đã lưu $h")
                        else toast(
                            ctx,
                            "Hostname không hợp lệ (vd: dns.google). Private DNS cần tên miền, không dùng IP."
                        )
                    }
                }
            }
        }

        GroupTitle("Thông số mạng")
        AquamorphicCard {
            Column {
                CardTitle("Tín hiệu mạng")
                val d = signal
                val type = d["net_type"]
                val wifi = type == "wifi"
                val hasNet = type == "wifi" || type == "mobile"
                NetTile(
                    "Đang dùng",
                    when {
                        !hasNet -> if (d.isEmpty()) "—" else "Không có mạng"
                        wifi -> "Wi-Fi" + (d["wifi_ssid"]?.takeIf {
                            it.isNotBlank() && !it.contains("unknown", ignoreCase = true)
                        }?.let { " · $it" } ?: "")
                        else -> "Dữ liệu di động" +
                            (d["mob_op"]?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") +
                            (d["mob_tech"]?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                    },
                    Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                val tiles: List<Pair<String, String>> = when {
                    wifi && !d["wifi_rssi"].isNullOrBlank() -> {
                        val v = d["wifi_rssi"]!!.toIntOrNull() ?: 0
                        val freq = d["wifi_freq"]?.toIntOrNull()
                        listOf(
                            "Cường độ (RSSI)" to "$v dBm · ${sigLevel(v, -60, -72)}",
                            "Băng tần" to if (freq != null) {
                                (if (freq >= 5925) "6 GHz" else if (freq >= 4900) "5 GHz" else "2.4 GHz") +
                                    " · $freq MHz"
                            } else "N/A",
                            "Tốc độ liên kết" to (d["wifi_link"]?.takeIf { it.isNotBlank() }
                                ?.let { "$it Mbps" } ?: "N/A"),
                            "Chuẩn Wi-Fi" to (d["wifi_std"]?.ifBlank { "N/A" } ?: "N/A")
                        )
                    }
                    type == "mobile" || !d["mob_rsrp"].isNullOrBlank() -> {
                        val v = d["mob_rsrp"]?.toIntOrNull()
                        listOf(
                            "RSRP" to if (v == null) "N/A" else "$v dBm · ${sigLevel(v, -95, -110)}",
                            "RSRQ" to (d["mob_rsrq"]?.takeIf { it.isNotBlank() }?.let { "$it dB" } ?: "N/A"),
                            "SINR" to (d["mob_sinr"]?.takeIf { it.isNotBlank() }?.let { "$it dB" } ?: "N/A"),
                            "Công nghệ" to (d["mob_tech"]?.ifBlank { "N/A" } ?: "N/A")
                        )
                    }
                    else -> listOf(
                        "Cường độ" to "N/A", "Chất lượng" to "N/A",
                        "Tốc độ liên kết / SINR" to "N/A", "Chi tiết" to "N/A"
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetTile(tiles[0].first, tiles[0].second, Modifier.weight(1f))
                    NetTile(tiles[1].first, tiles[1].second, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetTile(tiles[2].first, tiles[2].second, Modifier.weight(1f))
                    NetTile(tiles[3].first, tiles[3].second, Modifier.weight(1f))
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.weight(1f))
                    if (signalRefreshState.isRefreshing) {
                        com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
                        Spacer(Modifier.width(8.dp))
                    }
                    SmallPillButton(
                        if (signalRefreshState.isRefreshing) "Đang làm mới…" else "Làm mới tín hiệu",
                        enabled = !signalRefreshState.isRefreshing,
                    ) { scope.launch { signalRefreshState.run { loadSignal() } } }
                }
                Text(
                    signalNote, fontSize = 11.5.sp, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Spacer(Modifier.height(16.dp))
                CardTitle("Tốc độ mạng")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetTile("Ping", pingText, Modifier.weight(1f), big = true)
                    NetTile("Jitter", jitterText, Modifier.weight(1f), big = true)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetTile("Tải xuống", downText, Modifier.weight(1f), big = true)
                    NetTile("Tải lên", upText, Modifier.weight(1f), big = true)
                }
                Spacer(Modifier.height(12.dp))
                CtaButton(speedLabel, enabled = !speedBusy, modifier = Modifier.fillMaxWidth()) { runSpeed() }
                Text(
                    speedStatus, fontSize = 11.5.sp, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        GNote(
            "Tín hiệu và ping đọc từ hệ thống (chỉ khi bạn bấm). Tốc độ tải xuống/tải lên đo 4 luồng " +
                "song song khoảng 8 giây mỗi chiều qua speed.cloudflare.com (đơn vị KB/s, MB/s), " +
                "mỗi lần đo có thể tốn vài chục đến vài trăm MB dữ liệu."
        )

        GroupTitle("Chặn mạng theo app")
        AquamorphicCard {
            Column {
                val fwPct = rowPct["fwtoggle"]
                val fwDone = rowDone["fwtoggle"]
                // v1.8.3: công tắc thật như hàng "Giữ quy tắc" bên dưới (trước
                // đây là nút "Đổi" + dòng chữ nhỏ, phải đọc mới biết đang
                // chặn hay không). Trạng thái lấy từ rule thật đang chạy
                // (fwInfo["active"], do fw.sh tính từ chain iptables +
                // STATE), không lấy từ file cờ fw_enabled. Chặn mạng áp
                // dụng được ngay nên công tắc này không xám khi chờ reboot.
                val fwActive = fwInfo["active"] == "yes"
                ItemRow(
                    title = "Bật/tắt chặn mạng nhanh",
                    sub = when {
                        fwPct != null -> "Đang chạy · $fwPct%"
                        fwDone != null -> fwDone
                        else -> (if (fwActive)
                            "Đang chặn ${applied.size} UID · tắt để gỡ quy tắc"
                        else "Đang không chặn · bật để áp dụng danh sách") +
                            " · đã lưu ${blocked.size} UID"
                    },
                    subColor = if (fwPct != null || fwDone != null) colors.primary else null,
                    progressPct = fwPct,
                    pillOn = if (stateLoaded) fwActive else null
                ) {
                    QtSwitch(checked = fwActive, enabled = busyKey == null && stateLoaded) { on ->
                        if (on == fwActive) return@QtSwitch
                        busyKey = "fwtoggle"
                        rowDone = rowDone - "fwtoggle"
                        scope.launch {
                            toast(ctx, "Đang chạy…")
                            val t0 = System.currentTimeMillis()
                            val ticker = launch {
                                while (isActive) {
                                    rowPct = rowPct + ("fwtoggle" to estPct(t0, 3))
                                    delay(400)
                                }
                            }
                            val r = tb("fw toggle")
                            ticker.cancel()
                            rowPct = rowPct - "fwtoggle"
                            rowDone = rowDone + ("fwtoggle" to
                                if (r.code == 0) "Xong · 100%" else "Xong · có lỗi (xem log)")
                            toast(ctx, if (r.code == 0) "Xong" else "Có lỗi")
                            busyKey = null
                            loadState()
                            loadFw()
                            delay(1800)
                            rowDone = rowDone - "fwtoggle"
                        }
                    }
                }
                val persistOn = state["fw_persist"] == "1"
                ItemRow(
                    title = "Giữ quy tắc sau khi khởi động lại",
                    sub = if (persistOn)
                        "Đang bật · nếu lúc tắt máy đang chặn, quy tắc được áp dụng lại 1 lần sau khi " +
                            "khởi động (tự thử lại tối đa 3 lần)"
                    else "Đang tắt · quy tắc chặn mất khi khởi động lại máy (danh sách app vẫn được lưu)",
                    pillOn = if (stateLoaded) persistOn else null
                ) {
                    QtSwitch(checked = persistOn, enabled = stateLoaded) { on ->
                        state = state + ("fw_persist" to if (on) "1" else "0")
                        scope.launch {
                            val r = tb("set fw_persist ${if (on) 1 else 0}")
                            if (r.code != 0) toast(ctx, "Lỗi: ${errText(r)}")
                            loadState()
                        }
                    }
                }
                ItemRow(
                    title = "Chọn app bị chặn",
                    sub = "Chọn app theo UID, áp dụng hoặc bỏ chặn"
                ) {
                    PillButton("Mở") { showFw = true }
                }
            }
        }
        GNote(
            "Quy tắc chặn (iptables / cmd connectivity) không tự giữ qua lần khởi động lại, trừ khi " +
                "bật “Giữ quy tắc sau khi khởi động lại”. Nếu tắt, hãy mở lại và bật công tắc “Bật/tắt chặn mạng nhanh”."
        )
    }
}

@Composable
private fun DnsChip(
    label: String,
    on: Boolean,
    canDelete: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AquamorphicTheme.colors
        // Chip gốc COUI theo Skill; minHeight gọn 36dp (trước ép 48dp
        // làm cụm DNS nhanh chiếm hai hàng cao), giữ nút xoá onClose.
        io.github.suqi8.coui.kmp.basic.Chip(
            selected = on,
            onClick = onClick,
            label = label,
            enabled = enabled,
            minHeight = 36.dp,
            onClose = if (canDelete) onDelete else null
        )
        return


    Row(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(99.dp))
            .background(
                (if (on) colors.primary else colors.secondarySurface)
                    .copy(alpha = if (enabled) 1f else 0.4f)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.heightIn(min = 36.dp)
                .clickable(enabled = enabled, role = Role.Button) { onClick() }
                .semantics {
                    contentDescription = label + if (on) ", đang chọn" else ""
                }
                .padding(start = 10.dp, end = if (canDelete) 2.dp else 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) colors.onPrimary else colors.textSecondary
            )
        }
        if (canDelete) {
            Box(
                Modifier.size(36.dp)
                    .clickable(enabled = enabled, role = Role.Button) { onDelete() }
                    .semantics { contentDescription = "Xoá $label" },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "×", fontSize = 16.sp,
                    color = if (on) colors.onPrimary else colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun NetTile(label: String, value: String, modifier: Modifier = Modifier, big: Boolean = false) {
    val colors = AquamorphicTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(colors.innerRadius))
            .background(colors.background)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, fontSize = 11.5.sp, color = colors.textSecondary)
        Text(
            value, fontSize = if (big) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary, modifier = Modifier.padding(top = 2.dp)
        )
    }
}

// ---------- Trang Chặn mạng theo app (#fwpage) ----------

private class FwApp(val pkg: String, val uid: Int, val sys: Boolean, val label: String)

@Composable
private fun FirewallScreen(
    active: Boolean = true,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 16.dp,
    topPadding: Dp = 0.dp,
    state: Map<String, String>,
    fwInfo: Map<String, String>,
    blocked: Set<Int>,
    applied: Set<Int>,
    onBlockedChange: (Set<Int>) -> Unit,
    onReloadFw: () -> Unit,
    onReloadState: () -> Unit,
    onShowLog: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<FwApp>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var showSys by rememberSaveable { mutableStateOf(false) }
    var onlyBlocked by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<ConfirmReq?>(null) }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var runPct by remember { mutableStateOf<Int?>(null) }
    var runText by remember { mutableStateOf("") }
    var runDone by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var uidBusy by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var persistBusy by remember { mutableStateOf(false) }

    BackHandler(enabled = active) { onClose() }

    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    suspend fun loadFwApps() {
        val r = tb("fw list")
        val seen = HashSet<String>()
        val rows = r.out.split("\n").map { it.trim().split("|") }
            .filter { it.size == 3 && it[1].matches(Regex("^\\d+$")) }
            .map { FwApp(it[0], it[1].toInt(), it[2] == "1", it[0]) }
            .filter { seen.add(it.pkg + it.uid) }
        val labels = labelMapIo(ctx, rows.map { it.pkg })
        apps = rows.map { FwApp(it.pkg, it.uid, it.sys, labels[it.pkg] ?: it.pkg) }
        loaded = true
    }
    LaunchedEffect(Unit) { loadFwApps() }

    fun fwRun(cmd: String, okMsg: String) {
        if (busy) return
        busy = true
        runDone = false
        scope.launch {
            val t0 = System.currentTimeMillis()
            val ticker = launch {
                while (isActive) {
                    val p = estPct(t0, 4)
                    runPct = p
                    runText = "Đang chạy · $p%"
                    delay(400)
                }
            }
            val r = tb("fw $cmd")
            ticker.cancel()
            runPct = 100
            runDone = true
            runText = if (r.code == 0) "Xong · 100%" else "Xong · có lỗi (bấm Log)"
            toast(ctx, if (r.code == 0) okMsg else "Có lỗi, bấm Log để xem trong Nhật ký")
            onReloadFw()
            busy = false
            delay(1800)
            runPct = null
        }
    }

    val uidCount = apps.groupingBy { it.uid }.eachCount()
    val rows = apps.filter { a ->
        (showSys || !a.sys) && (!onlyBlocked || a.uid in blocked) &&
            (q.isBlank() || (a.label + " " + a.pkg + " " + a.uid).lowercase().contains(q.lowercase()))
    }.sortedWith(
        compareByDescending<FwApp> { it.uid in blocked }
            .thenBy { it.label.lowercase() }
    )

    // Một LazyColumn duy nhất cho cả trang (v1.5.3): trước đây Column
    // verticalScroll lồng AppPickerList maxHeight 520dp (LazyColumn
    // riêng) + thanh nút Surface cố định ở đáy ngoài vùng cuộn, nên
    // nút không cuộn theo trang và hai vùng cuộn lồng nhau làm nội
    // dung chồng đè/giật khi cuộn. Nay đầu trang, hàng app, thanh
    // tiến trình và các nút đều là item của cùng một danh sách cuộn;
    // chỉ thẻ tên app của khung (topPadding) cố định kính mờ phía
    // trên, nội dung cuộn qua dưới như mọi trang. Đáy chừa đúng
    // bottomPadding khung cấp (thanh tab nổi + nút tìm kiếm + 16)
    // trong contentPadding để nút cuối cuộn lên ấn được.
    val entries = rows.map { a ->
        com.quicktoolbox.kt.guard.ui.components.AppListEntry(
            key = a.pkg + a.uid,
            pkg = a.pkg,
            label = a.label,
            subtitle = buildString {
                if (a.label != a.pkg) append(a.pkg).append(" · ")
                append("UID ${a.uid}")
                if (a.uid < 10000) {
                    append(" · UID hệ thống (không cho chặn)")
                }
                if ((uidCount[a.uid] ?: 1) > 1) {
                    append(
                        " · dùng chung UID với " +
                            "${(uidCount[a.uid] ?: 1) - 1} app khác"
                    )
                }
            },
            selected = a.uid in blocked,
            enabled = a.uid >= 10000 && a.uid !in uidBusy && !busy,
        )
    }
    val listState = rememberLazyListState()
    Box(modifier.fillMaxSize()) {
        com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
            isRefreshing = refreshState.isRefreshing,
            onRefresh = {
                onReloadFw()
                onReloadState()
                scope.launch { refreshState.run { loadFwApps() } }
            },
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = topPadding,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topPadding + 8.dp,
                    bottom = bottomPadding,
                ),
            ) {
                item(key = "fw_header") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClose) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quay lại", tint = colors.textPrimary)
                            }
                            Text(
                                "Chặn mạng theo app", fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        AquamorphicCard {
                            Column {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FwBadge("iptables v4", fwInfo["ipt4"])
                                    FwBadge("v6", fwInfo["ipt6"])
                                    FwBadge("cmd", fwInfo["cmd"])
                                    FwBadge("netd", fwInfo["netd"])
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Trạng thái: " +
                                        (if (fwInfo["active"] == "yes") "ĐANG CHẶN ${applied.size} UID" else "Không chặn") +
                                        " · Đã lưu: ${blocked.size} UID",
                                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary
                                )
                                val banners = ArrayList<Pair<Int, String>>() // 0 err, 1 warn, 2 info
                                if (fwInfo["ipt4"] != "ok" && fwInfo["cmd"] != "ok") {
                                    banners.add(
                                        0 to "Kernel/ROM không hỗ trợ iptables (${fwInfo["ipt4"] ?: "?"}) và cmd " +
                                            "connectivity. Chặn mạng sẽ KHÔNG hoạt động. Cần kernel có " +
                                            "XT_MATCH_OWNER, IP_NF_FILTER, IP_NF_TARGET_REJECT."
                                    )
                                } else if (fwInfo["ipt4"] == "ok" && fwInfo["ipt6"] != "ok") {
                                    banners.add(
                                        1 to "ip6tables không dùng được (${fwInfo["ipt6"] ?: "?"}): IPv6 " +
                                            if (fwInfo["cmd"] == "ok") "sẽ được chặn bằng cmd connectivity."
                                            else "KHÔNG được chặn."
                                    )
                                } else if (fwInfo["ipt4"] != "ok") {
                                    banners.add(
                                        1 to "iptables v4 không dùng được (${fwInfo["ipt4"] ?: "?"}), dùng fallback " +
                                            "cmd connectivity (theo package)."
                                    )
                                }
                                val safe = blocked.filter { it >= 10000 }
                                if (safe.size != applied.size || safe.any { it !in applied }) {
                                    banners.add(
                                        2 to "Danh sách đã lưu khác với quy tắc đang chạy. " +
                                            "Bấm \"Áp dụng ngay\" để đồng bộ."
                                    )
                                }
                                banners.forEach { (kind, text) ->
                                    val c = when (kind) {
                                        0 -> colors.danger
                                        1 -> colors.warning
                                        else -> colors.onPrimaryContainer
                                    }
                                    Box(
                                        Modifier.fillMaxWidth().padding(top = 10.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (kind == 2) colors.primaryContainer else c.copy(alpha = 0.16f)
                                            )
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(text, fontSize = 12.5.sp, color = c)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SearchField(q, "Tìm tên / package / UID") { q = it }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CheckBox(checked = showSys) { showSys = it }
                            Text("App hệ thống", fontSize = 13.sp, color = colors.textSecondary)
                            Spacer(Modifier.width(14.dp))
                            CheckBox(checked = onlyBlocked) { onlyBlocked = it }
                            Text("Chỉ app bị chặn", fontSize = 13.sp, color = colors.textSecondary)
                            Spacer(Modifier.weight(1f))
                            Text("${rows.size}/${apps.size}", fontSize = 13.sp, color = colors.textSecondary)
                        }
                        AquamorphicCard {
                            val persistOn = state["fw_persist"] == "1"
                            ItemRow(
                                title = "Giữ quy tắc sau khi khởi động lại",
                                sub = "Nếu đang chặn khi tắt máy, tự áp dụng lại sau khi khởi động xong " +
                                    "(chạy 1 lần, không chạy nền)"
                            ) {
                                QtSwitch(checked = persistOn, enabled = !persistBusy) { on ->
                                    if (persistBusy) return@QtSwitch
                                    persistBusy = true
                                    scope.launch {
                                        val r = tb("set fw_persist ${if (on) 1 else 0}")
                                        if (!r.out.startsWith("OK")) toast(ctx, "Không lưu được tuỳ chọn")
                                        onReloadState()
                                        persistBusy = false
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                // Chip tabs hành động ở ĐẦU mục danh sách app (Nguyễn chốt
                // 28/12/2026), cuộn theo trang, không nằm cuối trang nữa.
                item(key = "fw_actions") {
                    Column(
                        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)
                    ) {
                        if (runPct != null) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    ProgressBar(
                                        runPct!!,
                                        if (runDone) colors.success else colors.primary,
                                        heightDp = 10
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    runText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = colors.primary
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PillButton("Áp dụng", enabled = !busy) { fwRun("apply", "Đã áp dụng") }
                            PillButton("Bỏ chặn hết", primary = false, enabled = !busy) {
                                confirm = ConfirmReq(
                                    "Bỏ chặn tất cả?",
                                    "Gỡ toàn bộ rule và xoá danh sách app bị chặn.",
                                    ok = "Bỏ chặn"
                                )
                                confirmAction = { fwRun("unblock_all", "Đã bỏ chặn tất cả") }
                            }
                            PillButton("Khôi phục từ hệ thống", primary = false, enabled = !busy) {
                                confirm = ConfirmReq(
                                    "Khôi phục từ hệ thống?",
                                    "Ghi đè danh sách đã lưu bằng các UID đang thực sự bị chặn."
                                )
                                confirmAction = { fwRun("sync", "Đã đồng bộ từ hệ thống") }
                            }
                            PillButton("Log", primary = false, enabled = !busy) { onShowLog("fw") }
                        }
                    }
                }
                when {
                    !loaded -> item(key = "fw_loading") {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            AquamorphicCard { EmptyText("Đang tải danh sách app…") }
                        }
                    }
                    rows.isEmpty() -> item(key = "fw_empty") {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            AquamorphicCard { EmptyText("Không có app phù hợp") }
                        }
                    }
                    else -> itemsIndexed(
                        entries,
                        key = { _, entry -> entry.key },
                    ) { index, entry ->
                        // Hàng app trực tiếp trong LazyColumn trang, nền
                        // thẻ gộp theo vị trí đầu/giữa/cuối như mẫu
                        // FCMfix (groupItem), không lồng danh sách cuộn
                        // riêng trong thẻ như trước.
                        val radius = colors.cardRadius
                        val top = if (index == 0) radius else 0.dp
                        val bottom = if (index == entries.lastIndex) radius else 0.dp
                        Column(
                            Modifier.padding(horizontal = 16.dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = top, topEnd = top,
                                        bottomStart = bottom, bottomEnd = bottom,
                                    )
                                )
                                .background(colors.cardSurface)
                        ) {
                            com.quicktoolbox.kt.guard.ui.components.AppListRow(
                                entry = entry,
                                index = index,
                                count = entries.size,
                                trailingMode =
                                    com.quicktoolbox.kt.guard.ui.components
                                        .AppListTrailingMode.SWITCH,
                                dangerSwitch = true,
                                onToggle = { on ->
                                    val a = rows.first { it.pkg + it.uid == entry.key }
                                    uidBusy = uidBusy + a.uid
                                    onBlockedChange(
                                        if (on) blocked + a.uid else blocked - a.uid
                                    )
                                    scope.launch {
                                        val r = tb("fw ${if (on) "add" else "del"} ${a.uid}")
                                        if (r.code != 0) {
                                            onBlockedChange(
                                                if (on) blocked - a.uid else blocked + a.uid
                                            )
                                            toast(ctx, "Lỗi: ${errText(r)}")
                                        }
                                        uidBusy = uidBusy - a.uid
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        // Nguyễn chốt 28/12/2026: trang Chặn mạng theo app không
        // dùng alphabet index bar và không chừa lề phải 40dp (vệt
        // đen cạnh phải), danh sách tràn đủ chiều rộng.
    }

    // Sheet luôn composed + cờ show theo confirm (null = đóng, ruột
    // giữ yêu cầu cuối qua lúc trượt ra).
    ConfirmSheet(confirm, onDismiss = { confirm = null; confirmAction = null }) {
        val action = confirmAction
        confirm = null
        confirmAction = null
        action?.invoke()
    }
}

@Composable
private fun FwBadge(label: String, value: String?) {
    val colors = AquamorphicTheme.colors
    val ok = value == "ok"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.5.sp, color = colors.textSecondary)
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier.clip(RoundedCornerShape(6.dp))
                .background((if (ok) colors.success else colors.danger).copy(alpha = 0.18f))
                .padding(horizontal = 6.dp, vertical = 1.dp)
        ) {
            Text(
                value ?: "?", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = if (ok) colors.success else colors.danger
            )
        }
        Spacer(Modifier.width(8.dp))
    }
}

// ---------- Tab Ứng dụng (sao lưu / khôi phục ứng dụng) ----------

private val PARTS = listOf("data", "apk", "perm")
private val PART_NAME = mapOf("data" to "Data", "apk" to "APK", "perm" to "Quyền", "full" to "Toàn bộ")
private val PART_DESC = mapOf(
    "data" to "Data: dữ liệu app (bỏ cache).",
    "apk" to "APK: file cài đặt (gồm cả split APK).",
    "perm" to "Quyền: quyền runtime, appops, bỏ tối ưu pin, trợ năng, đọc thông báo."
)

private fun partKey(set: Set<String>): String =
    if (set.size == 3) "full" else PARTS.filter { it in set }.joinToString("+")

private fun partName(key: String): String =
    if (key == "full") PART_NAME.getValue("full")
    else key.split("+").joinToString(" + ") { PART_NAME[it] ?: it }

private fun descOf(set: Set<String>): String =
    PARTS.filter { it in set }.joinToString(" ") { PART_DESC[it] ?: "" }

private class AppSize(val apk: Long, val data: Long, val ext: Long, val obb: Long)

private class Snap(
    val pkg: String,
    val ts: String,
    val mode: String,
    val size: String,
    val ver: String,
    val apk: Long,
    val data: Long,
    val perm: Long,
    val enc: Boolean = false
) {
    val id: String = "$pkg/$ts"
    fun part(k: String): Long = when (k) {
        "apk" -> apk
        "data" -> data
        else -> perm
    }
}

@Composable
fun AppsTabScreen(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    onShowLog: (String) -> Unit = {},
    bottomPadding: Dp = 28.dp,
    topPadding: Dp = 0.dp,
    // Chế độ mở từ tìm kiếm (bk/rs + nonce) và switch bộ nhớ ngoài/app hệ
    // thống do shell sở hữu để tìm kiếm thấy đúng trạng thái thật.
    modeRequest: String = "bk",
    modeNonce: Int = 0,
    extOn: Boolean = true,
    sysOn: Boolean = false,
    onExtChange: (Boolean) -> Unit = {},
    onSysChange: (Boolean) -> Unit = {},
    // Đầu nội dung cuộn (v1.5.3): hàng tiêu đề Sao lưu và khôi phục +
    // thanh Ứng dụng/Module cuộn theo trang, chỉ thẻ tên app cố định.
    topContent: @Composable () -> Unit = {}
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("bk") }
    var bkParts by rememberSaveable(stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(PARTS.toSet()) }
    var rsParts by rememberSaveable(stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(PARTS.toSet()) }
    var bapps by remember { mutableStateOf<List<String>>(emptyList()) }
    var blabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var snaps by remember { mutableStateOf<List<Snap>>(emptyList()) }
    var slabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selApps by rememberSaveable(stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf<Set<String>>(emptySet()) }
    // Ảnh chụp lựa chọn lúc tải danh sách: app đã chọn lên đầu, tick thêm không nhảy hàng.
    var bkOrderSel by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selSnaps by rememberSaveable(stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf<Set<String>>(emptySet()) }
    var appSize by remember { mutableStateOf<Map<String, AppSize>>(emptyMap()) }
    var sizeMiss by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sizing by remember { mutableStateOf(false) }
    var bkPath by remember { mutableStateOf("/sdcard/Backup/AppBackup") }
    var loadingApps by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var q2 by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<ConfirmReq?>(null) }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var runUi by remember { mutableStateOf<RunUi?>(null) }
    var ctaPct by remember { mutableStateOf<Int?>(null) }
    var ctaText by remember { mutableStateOf<String?>(null) }
    var ctaKey by remember { mutableStateOf("") }
    // Mã hoá bản sao lưu bằng mật khẩu tự đặt (mặc định tắt như cũ).
    var encOn by rememberSaveable { mutableStateOf(false) }
    var pwReq by remember { mutableStateOf<PwReq?>(null) }

    fun canRs(s: Snap): Boolean = rsParts.any { s.part(it) > 0 }
    fun rsKB(s: Snap): Long = rsParts.sumOf { s.part(it) }

    // Dung lượng phần sẽ sao lưu của một app (null = chưa tính xong / không đọc được).
    fun bkKB(pkg: String): Pair<Long, Long>? {
        val z = appSize[pkg] ?: return null
        val apk = if ("apk" in bkParts) z.apk else 0L
        var data = 0L
        if ("data" in bkParts) {
            data = z.data + if (extOn) z.ext + if ("apk" in bkParts) z.obb else 0L else 0L
        }
        return apk to data
    }

    val loadSnaps: suspend () -> Unit = {
        val r = tb("ab snaps")
        val rows = lines(r.out).mapNotNull { l ->
            val p = l.split("|")
            if (p.size < 8) return@mapNotNull null
            val snap = Snap(
                pkg = p[0], ts = p[1], mode = p[2], size = p[3], ver = p[4],
                apk = p[5].toLongOrNull() ?: 0L,
                data = p[6].toLongOrNull() ?: 0L,
                perm = p[7].toLongOrNull() ?: 0L,
                enc = p.getOrNull(8) == "1"
            )
            if (RE_PKG.matches(snap.pkg) && RE_TS.matches(snap.ts)) snap else null
        }
        snaps = rows
        slabels = labelMapIo(ctx, rows.map { it.pkg }.distinct())
        selSnaps = selSnaps.filter { id -> rows.any { it.id == id } }.toSet()
    }
    val loadApps: suspend () -> Unit = {
        loadingApps = true
        val r = tb("ab list" + if (sysOn) " all" else "")
        val pkgs = lines(r.out).filter { RE_PKG.matches(it) }
        bapps = pkgs
        blabels = labelMapIo(ctx, pkgs)
        selApps = selApps.filter { it in pkgs }.toSet()
        bkOrderSel = selApps
        appSize = emptyMap()
        sizeMiss = emptySet()
        bkPath = tb("ab root").out.trim().ifBlank { "/sdcard/Backup/AppBackup" }
        loadingApps = false
    }
    LaunchedEffect(refreshKey) {
        loadApps()
        loadSnaps()
    }
    LaunchedEffect(modeNonce) {
        if (modeNonce > 0) {
            mode = if (modeRequest == "rs") "rs" else "bk"
            if (mode == "rs") loadSnaps()
        }
    }
    // Bật/tắt "Hiện app hệ thống" từ tìm kiếm cũng nạp lại danh sách như trong tab.
    var sysOnSeen by remember { mutableStateOf(sysOn) }
    LaunchedEffect(sysOn) {
        if (sysOn != sysOnSeen) {
            sysOnSeen = sysOn
            loadApps()
        }
    }

    // Chỉ tính dung lượng cho app đang chọn, mỗi lượt 6 app; xong là thôi.
    suspend fun loadSizes() {
        if (sizing) return
        sizing = true
        try {
            while (true) {
                val batch = selApps.filter {
                    RE_PKG.matches(it) && it !in appSize && it !in sizeMiss
                }.take(6)
                if (batch.isEmpty()) break
                val r = tb("ab size " + batch.joinToString(" "))
                val got = HashMap<String, AppSize>()
                lines(r.out).forEach { l ->
                    val p = l.split("|")
                    if (p.size >= 5) {
                        got[p[0]] = AppSize(
                            apk = p[1].toLongOrNull() ?: 0L,
                            data = p[2].toLongOrNull() ?: 0L,
                            ext = p[3].toLongOrNull() ?: 0L,
                            obb = p[4].toLongOrNull() ?: 0L
                        )
                    }
                }
                appSize = appSize + got
                sizeMiss = sizeMiss + batch.filter { it !in got }
            }
        } finally {
            sizing = false
        }
    }
    val hasSize = "apk" in bkParts || "data" in bkParts
    LaunchedEffect(selApps, hasSize) {
        if (hasSize) loadSizes()
    }

    fun togglePart(isBk: Boolean, key: String) {
        val set = if (isBk) bkParts else rsParts
        val next: Set<String> = when {
            key == "full" -> PARTS.toSet()
            key !in set -> set + key
            set.size > 1 -> set - key
            else -> {
                toast(ctx, "Cần chọn ít nhất một mục")
                return
            }
        }
        if (isBk) {
            bkParts = next
        } else {
            rsParts = next
            selSnaps = selSnaps.filter { id ->
                val sn = snaps.firstOrNull { it.id == id }
                sn != null && next.any { k -> sn.part(k) > 0 }
            }.toSet()
        }
    }

    fun runCta(key: String, title: String, items: List<RunItem>, after: suspend () -> Unit) {
        // Xoá/Khôi phục/Sao lưu không chạy chồng nhau.
        if (ctaKey.isNotEmpty()) return
        ctaKey = key
        scope.launch {
            val (okN, errN) = runItems(
                title = title,
                items = items,
                onProgress = { p, note ->
                    ctaPct = p
                    ctaText = "Đang chạy · $p%" + if (items.size > 1) " · $note" else ""
                },
                set = { runUi = it }
            )
            ctaPct = 100
            ctaText = if (errN == 0) "Xong · 100%" else "Xong · có lỗi (xem log)"
            after()
            delay(1800)
            ctaPct = null
            ctaText = null
            ctaKey = ""
            if (okN < 0) return@launch // không xảy ra; giữ okN để rõ kết quả
        }
    }

    fun confirmThen(req: ConfirmReq, action: () -> Unit) {
        confirm = req
        confirmAction = action
    }

    // Số liệu sao lưu
    var apkTotal = 0L
    var dataTotal = 0L
    var waitCount = 0
    var missCount = 0
    selApps.forEach { pkg ->
        val k = bkKB(pkg)
        when {
            k != null -> {
                apkTotal += k.first
                dataTotal += k.second
            }
            pkg in sizeMiss -> missCount++
            else -> waitCount++
        }
    }
    val bkSizeText = if (selApps.isEmpty()) "" else if (waitCount > 0) "Đang tính dung lượng…"
    else {
        val det = listOf(
            if ("apk" in bkParts) "APK ${fmtSize(apkTotal)}" else "",
            if ("data" in bkParts) "Data ${fmtSize(dataTotal)}" else "",
            if ("perm" in bkParts) "Quyền (vài KB)" else ""
        ).filter { it.isNotBlank() }.joinToString(" · ")
        "Dung lượng (chưa nén): $det" +
            (if ("apk" in bkParts && "data" in bkParts) " · Tổng ${fmtSize(apkTotal + dataTotal)}" else "") +
            (if (missCount > 0) " · $missCount app không đọc được" else "")
    }
    val visApps = bapps.filter {
        q.isBlank() || (it + " " + (blabels[it] ?: "")).lowercase().contains(q.lowercase())
    }.sortedWith(
        compareByDescending<String> { it in bkOrderSel }
            .thenBy { (blabels[it] ?: it).lowercase() },
    )

    // Số liệu khôi phục
    val visSnaps = snaps.filter {
        q2.isBlank() || (it.pkg + " " + (slabels[it.pkg] ?: "")).lowercase().contains(q2.lowercase())
    }
    val selSnapRows = snaps.filter { it.id in selSnaps }
    val rsTotal = selSnapRows.sumOf { rsKB(it) }
    val rsSizeText = if (selSnapRows.isEmpty()) "" else {
        val per = PARTS.filter { it in rsParts }.joinToString(" · ") { k ->
            "${PART_NAME[k]} ${fmtSize(selSnapRows.sumOf { it.part(k) })}"
        }
        "Dung lượng trong bản lưu: $per" +
            if (rsParts.size > 1) " · Tổng ${fmtSize(rsTotal)}" else ""
    }
    val nUse = snaps.count { canRs(it) }

    // Khôi phục một hoặc nhiều bản sao lưu app (v1.7.5): nút Khôi phục
    // chung và menu "Khôi phục bản này" trên từng hàng đều qua đây,
    // cùng một luồng xác nhận + mật khẩu. Dung lượng tính theo đúng
    // danh sách truyền vào (nút chung = các bản đã chọn, menu = 1 bản).
    fun restoreSnapshots(list: List<Snap>) {
        if (list.isEmpty()) return
        val part = partKey(rsParts)
        val sizeText = run {
            val per = PARTS.filter { it in rsParts }.joinToString(" · ") { k ->
                "${PART_NAME[k]} ${fmtSize(list.sumOf { it.part(k) })}"
            }
            "Dung lượng trong bản lưu: $per" +
                if (rsParts.size > 1) " · Tổng ${fmtSize(list.sumOf { rsKB(it) })}" else ""
        }
        val warn = listOf(
            if ("data" in rsParts)
                "Dữ liệu hiện tại của app sẽ bị ghi đè và không được lưu lại." else "",
            if ("apk" in rsParts) "APK có thể ghi đè bản đang cài." else "",
            "Mục mà bản sao lưu không có sẽ được bỏ qua."
        ).filter { it.isNotBlank() }.joinToString(" ")
        confirmThen(
            ConfirmReq(
                title = "Khôi phục ${list.size} bản?",
                msg = "Phần khôi phục: ${partName(part)}. $sizeText",
                warn = warn,
                ok = "Khôi phục",
                bad = "data" in rsParts || "apk" in rsParts
            )
        ) {
            fun startRestore(password: CharArray?) {
                runCta(
                    key = "rs",
                    title = "khôi phục",
                    items = list.map { snap ->
                        RunItem(
                            "${slabels[snap.pkg] ?: snap.pkg} · ${fmtTs(snap.ts)}" +
                                if (snap.enc) " · mã hoá" else "",
                            "ab restore ${snap.pkg} ${snap.ts} $part",
                            // Bản mã hoá: giải mã + xác thực mật
                            // khẩu TRƯỚC lệnh khôi phục; sai mật
                            // khẩu thì bỏ qua mục, dữ liệu hiện
                            // tại không bị chạm tới.
                            pre = if (!snap.enc || password == null) null else {{
                                withContext(Dispatchers.IO) {
                                    BackupEncryption.decryptAppSnapshot(
                                        ctx, snap.pkg, snap.ts, password
                                    )
                                }
                            }},
                            // Xoá snapshot trần tạm sau khôi phục
                            // (kể cả lỗi); bản .enc giữ nguyên.
                            post = if (!snap.enc) null else { _ ->
                                withContext(Dispatchers.IO) {
                                    BackupEncryption.removeDecryptedAppSnapshot(
                                        snap.pkg, snap.ts
                                    )
                                }?.let { "ERR: Chưa xoá được bản trần tạm: $it" }
                            }
                        )
                    }
                ) {
                    password?.fill('\u0000')
                    loadSnaps()
                }
            }
            if (list.any { it.enc }) {
                pwReq = PwReq(
                    title = "Nhập mật khẩu khôi phục",
                    msg = "Bản sao lưu đã chọn có bản mã hoá bằng mật khẩu. " +
                        "Sai mật khẩu sẽ báo rõ và không khôi phục, dữ liệu " +
                        "hiện tại giữ nguyên.",
                    needConfirm = false,
                    ok = "Khôi phục"
                ) { password -> startRestore(password) }
            } else {
                startRestore(null)
            }
        }
    }

    // Không pull to refresh ở Sao lưu và khôi phục (v1.5.2, Nguyễn chốt):
    // làm mới qua nút Làm mới ở thẻ tên app (refreshKey). topPadding (chỉ
    // chiều cao thẻ tên app cố định, v1.5.3) nằm trong nội dung cuộn
    // (TabColumn) để nội dung chui dưới kính mờ thẻ tên app; tiêu đề +
    // thanh Ứng dụng/Module (topContent) và thanh Sao lưu/Khôi phục cùng
    // một cột cuộn nên không chồng đè nhau.
    TabColumn(
        modifier, bottomPadding = bottomPadding, topPadding = topPadding,
    ) {
        topContent()
        SegRow(
            options = listOf("bk" to "Sao lưu", "rs" to "Khôi phục"),
            selected = setOf(mode),
            modifier = Modifier.fillMaxWidth()
        ) { key ->
            mode = key
            if (key == "rs") scope.launch { loadSnaps() }
        }
        Spacer(Modifier.height(12.dp))

        if (mode == "bk") {
            AquamorphicCard {
                Column {
                    CardTitle("Sao lưu ứng dụng")
                    SegRow(
                        options = listOf(
                            "data" to "Data", "apk" to "APK",
                            "perm" to "Quyền", "full" to "Toàn bộ"
                        ),
                        selected = if (bkParts.size == 3) bkParts + "full" else bkParts,
                        modifier = Modifier.fillMaxWidth()
                    ) { togglePart(isBk = true, key = it) }
                    Text(
                        descOf(bkParts) +
                            if ("data" in bkParts) " App bị dừng (force-stop) khi sao lưu." else "",
                        fontSize = 12.5.sp, color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
                    )
                    if (bkSizeText.isNotBlank()) {
                        Text(
                            bkSizeText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
                        )
                    }
                    if ("data" in bkParts) {
                        ItemRow(
                            title = "Gồm bộ nhớ ngoài",
                            sub = "Android/data (bỏ cache) và Android/media; " +
                                "chọn cả APK + Data thì thêm Android/obb"
                        ) {
                            QtSwitch(checked = extOn) { onExtChange(it) }
                        }
                    }
                    ItemRow(
                        title = "Hiện cả app hệ thống",
                        sub = "Mặc định chỉ liệt kê app người dùng tự cài (không gồm app hệ thống)"
                    ) {
                        QtSwitch(checked = sysOn) { on -> onSysChange(on) }
                    }
                    ItemRow(
                        title = "Mã hoá bằng mật khẩu",
                        sub = if (encOn) {
                            "Đang bật · đặt mật khẩu khi sao lưu, nhập đúng mật khẩu mới khôi phục " +
                                "được; reset máy/up ROM sạch vẫn mở được bằng mật khẩu. Quên mật " +
                                "khẩu là không khôi phục được bản mã hoá."
                        } else {
                            "Đang tắt · bản sao lưu không mã hoá, ai đọc được thư mục sao lưu " +
                                "cũng xem được dữ liệu app"
                        }
                    ) {
                        QtSwitch(checked = encOn) { encOn = it }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AquamorphicCard {
                Column {
                    SearchField(q, "Tìm ứng dụng…") { q = it }
                    ToolsRow(
                        countText = if (loadingApps) "Đang tải danh sách…"
                        else "Đã chọn ${selApps.size} / ${bapps.size} ứng dụng",
                        onAll = { selApps = selApps + visApps },
                        onNone = { selApps = emptySet() }
                    )
                    when {
                        loadingApps && bapps.isEmpty() -> EmptyText("Đang tải danh sách…")
                        visApps.isEmpty() -> EmptyText(
                            if (bapps.isNotEmpty()) "Không có kết quả" else "Không tìm thấy ứng dụng"
                        )
                        else -> com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                            entries = visApps.map { pkg ->
                                val label = blabels[pkg]
                                val sizeText = if (pkg in selApps && hasSize) {
                                    val k = bkKB(pkg)
                                    when {
                                        k != null -> fmtSize(k.first + k.second)
                                        pkg in sizeMiss -> "Không đọc được dung lượng"
                                        else -> "Đang tính…"
                                    }
                                } else {
                                    null
                                }
                                com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                                    key = pkg,
                                    pkg = pkg,
                                    label = label ?: pkg,
                                    subtitle = listOfNotNull(
                                        pkg.takeIf { !label.isNullOrBlank() },
                                        sizeText,
                                    ).joinToString(" · ").ifBlank { null },
                                    selected = pkg in selApps,
                                )
                            },
                            onToggle = { entry, on ->
                                selApps = if (on) {
                                    selApps + entry.key
                                } else {
                                    selApps - entry.key
                                }
                            },
                            maxHeight = 420.dp,
                            trailingMode =
                                com.quicktoolbox.kt.guard.ui.components
                                    .AppListTrailingMode.CHECK,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 8.dp)) {
                Text(
                    "Mỗi lần sao lưu tạo một bản mới theo thời gian, không ghi đè bản cũ. " +
                        "Lưu tại $bkPath · ",
                    fontSize = 11.5.sp, color = colors.textSecondary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    "Xem log lỗi", fontSize = 11.5.sp, color = colors.primary,
                    modifier = Modifier.heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { onShowLog("ab") }
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            CtaButton(
                label = if (ctaKey == "bk" && ctaText != null) ctaText!!
                else if (selApps.isNotEmpty()) {
                    "Sao lưu ${selApps.size} ứng dụng" +
                        if (hasSize && waitCount == 0) " · ${fmtSize(apkTotal + dataTotal)}" else ""
                } else "Chọn ứng dụng để sao lưu",
                enabled = selApps.isNotEmpty() && ctaKey.isEmpty(),
                progressPct = if (ctaKey == "bk") ctaPct else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                val list = selApps.filter { RE_PKG.matches(it) }
                if (list.isEmpty()) return@CtaButton
                val partMode = partKey(bkParts)
                val hasData = "data" in bkParts
                val ext = if (extOn && hasData) 1 else 0
                confirmThen(
                    ConfirmReq(
                        title = "Sao lưu ${list.size} ứng dụng?",
                        msg = "Nội dung: ${partName(partMode)}" +
                            (if (hasData) if (ext == 1) " · gồm bộ nhớ ngoài" else " · không gồm bộ nhớ ngoài" else "") +
                            ". $bkSizeText",
                        warn = if (hasData) {
                            "Các app được chọn sẽ bị dừng (force-stop) trong lúc sao lưu dữ liệu. " +
                                "Dữ liệu gắn với Keystore (một số app ngân hàng, tài khoản) có thể " +
                                "không dùng lại được sau khi khôi phục."
                        } else "",
                        ok = "Sao lưu"
                    )
                ) {
                    fun startBackup(password: CharArray?) {
                        runCta(
                            key = "bk",
                            title = "sao lưu",
                            items = list.map { pkg ->
                                RunItem(
                                    blabels[pkg] ?: pkg,
                                    "ab do $pkg $partMode $ext",
                                    post = if (password == null) null else { r ->
                                        // Mã hoá ngay sau khi sao lưu xong;
                                        // lỗi mã hoá thì xoá bản trần và
                                        // báo rõ (đã chọn mật khẩu).
                                        val ts = Regex("-> (\\d{8}_\\d{6})")
                                            .find(r.out)?.groupValues?.getOrNull(1)
                                        when {
                                            r.code != 0 || !r.out.startsWith("OK") ->
                                                "ERR: Sao lưu lỗi nên chưa mã hoá được; bản một phần (nếu có) không hiện trong danh sách khôi phục."
                                            ts == null ->
                                                "ERR: Không xác định được bản vừa sao lưu để mã hoá; kiểm tra danh sách sao lưu và xoá tay bản chưa mã hoá nếu có."
                                            else -> withContext(Dispatchers.IO) {
                                                BackupEncryption.encryptAppSnapshot(ctx, pkg, ts, password)
                                            }?.let { "ERR: $it" }
                                                ?: "OK: Đã mã hoá bằng mật khẩu ($pkg · ${fmtTs(ts)})"
                                        }
                                    }
                                )
                            }
                        ) {
                            password?.fill('\u0000')
                            appSize = emptyMap()
                            sizeMiss = emptySet()
                            loadSnaps()
                        }
                    }
                    if (encOn) {
                        pwReq = PwReq(
                            title = "Đặt mật khẩu sao lưu",
                            msg = "Bản sao lưu sẽ được mã hoá bằng mật khẩu này. Khôi phục phải " +
                                "nhập đúng mật khẩu; reset máy/up ROM sạch vẫn mở được. " +
                                "Quên mật khẩu là không khôi phục được.",
                            needConfirm = true,
                            ok = "Sao lưu"
                        ) { password -> startBackup(password) }
                    } else {
                        startBackup(null)
                    }
                }
            }
        } else {
            AquamorphicCard {
                Column {
                    CardTitle("Khôi phục ứng dụng")
                    SegRow(
                        options = listOf(
                            "data" to "Data", "apk" to "APK",
                            "perm" to "Quyền", "full" to "Toàn bộ"
                        ),
                        selected = if (rsParts.size == 3) rsParts + "full" else rsParts,
                        modifier = Modifier.fillMaxWidth()
                    ) { togglePart(isBk = false, key = it) }
                    Text(
                        descOf(rsParts) +
                            (if ("apk" in rsParts) "" else " Cần app đã được cài sẵn.") +
                            (if ("data" in rsParts) " Dữ liệu hiện tại của app bị ghi đè." else ""),
                        fontSize = 12.5.sp, color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
                    )
                    if (rsSizeText.isNotBlank()) {
                        Text(
                            rsSizeText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AquamorphicCard {
                Column {
                    SearchField(q2, "Tìm bản sao lưu…") { q2 = it }
                    ToolsRow(
                        countText = "Đã chọn ${selSnaps.size} / $nUse bản" +
                            if (nUse < snaps.size) " (${snaps.size - nUse} bản không dùng được)" else "",
                        onAll = {
                            selSnaps = selSnaps + visSnaps.filter { canRs(it) }.map { it.id }
                        },
                        onNone = { selSnaps = emptySet() }
                    )
                    if (visSnaps.isEmpty()) {
                        EmptyText(
                            if (snaps.isNotEmpty()) "Không có kết quả" else "Chưa có bản sao lưu nào"
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                            items(visSnaps, key = { it.id }) { s ->
                                val ok = canRs(s)
                                val label = slabels[s.pkg]
                                // Nhấn giữ hàng bản sao lưu (v1.7.5): menu
                                // "Khôi phục bản này", cùng luồng xác nhận
                                // như nút Khôi phục chung. Không đưa Xoá
                                // vào menu vì đã có nút riêng + xác nhận.
                                OverlayContextMenu(
                                    enabled = ok,
                                    entries = listOf(
                                        DropdownEntry(
                                            items = listOf(
                                                DropdownItem(
                                                    text = "Khôi phục bản này",
                                                    onClick = {
                                                        restoreSnapshots(listOf(s))
                                                    },
                                                ),
                                            ),
                                        ),
                                    ),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                    CheckBox(checked = ok && s.id in selSnaps, enabled = ok) { on ->
                                        selSnaps = if (on) selSnaps + s.id else selSnaps - s.id
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            label ?: s.pkg, fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary.copy(alpha = if (ok) 1f else 0.45f)
                                        )
                                        if (!label.isNullOrBlank() && label != s.pkg) {
                                            Text(s.pkg, fontSize = 12.sp, color = colors.textSecondary)
                                        }
                                        Row(
                                            Modifier.padding(top = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SnapTag(s.mode)
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                fmtTs(s.ts) +
                                                    (if (s.ver.isNotBlank()) " · v${s.ver}" else "") +
                                                    (if (s.enc) " · mã hoá mật khẩu" else "") +
                                                    (if (ok) "" else " · không có mục đã chọn"),
                                                fontSize = 12.sp, color = colors.textSecondary
                                            )
                                        }
                                        Text(
                                            PARTS.filter { s.part(it) > 0 }
                                                .joinToString(" · ") { k ->
                                                    "${PART_NAME[k]} ${fmtSize(s.part(k))}"
                                                },
                                            fontSize = 12.sp, color = colors.textSecondary
                                        )
                                    }
                                    IconButton(enabled = ctaKey.isEmpty(), onClick = {
                                        confirmThen(
                                            ConfirmReq(
                                                title = "Xoá bản sao lưu?",
                                                msg = "${label ?: s.pkg} · ${fmtTs(s.ts)}",
                                                ok = "Xoá",
                                                bad = true
                                            )
                                        ) {
                                            if (ctaKey.isNotEmpty()) return@confirmThen
                                            ctaKey = "del1"
                                            scope.launch {
                                                val r = tb("ab delete ${s.pkg} ${s.ts}")
                                                toast(
                                                    ctx,
                                                    if (r.out.startsWith("OK")) "Đã xoá"
                                                    else "Không xoá được"
                                                )
                                                selSnaps = selSnaps - s.id
                                                loadSnaps()
                                                ctaKey = ""
                                            }
                                        }
                                    }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline, "Xoá",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CtaButton(
                    label = if (ctaKey == "rsdel" && ctaText != null) ctaText!!
                    else if (selSnaps.isNotEmpty()) "Xoá ${selSnaps.size} bản" else "Xoá",
                    enabled = selSnaps.isNotEmpty() && ctaKey.isEmpty(),
                    danger = true,
                    progressPct = if (ctaKey == "rsdel") ctaPct else null,
                    modifier = Modifier.weight(0.55f)
                ) {
                    val list = selSnapRows
                    if (list.isEmpty()) return@CtaButton
                    val nm = { s: Snap -> "${slabels[s.pkg] ?: s.pkg} · ${fmtTs(s.ts)}" }
                    confirmThen(
                        ConfirmReq(
                            title = "Xoá ${list.size} bản sao lưu?",
                            warn = "Các bản này sẽ bị xoá vĩnh viễn khỏi bộ nhớ, không thể hoàn tác.",
                            ok = "Xoá ${list.size} bản",
                            bad = true,
                            extraText = list.take(8).joinToString("\n") { nm(it) } +
                                if (list.size > 8) "\n… và ${list.size - 8} bản khác" else ""
                        )
                    ) {
                        runCta(
                            key = "rsdel",
                            title = "xoá",
                            items = list.map { RunItem(nm(it), "ab delete ${it.pkg} ${it.ts}") }
                        ) {
                            selSnaps = emptySet()
                            loadSnaps()
                        }
                    }
                }
                CtaButton(
                    label = if (ctaKey == "rs" && ctaText != null) ctaText!!
                    else if (selSnaps.isNotEmpty())
                        "Khôi phục ${selSnaps.size} bản · ${fmtSize(rsTotal)}"
                    else "Khôi phục",
                    enabled = selSnaps.isNotEmpty() && ctaKey.isEmpty(),
                    progressPct = if (ctaKey == "rs") ctaPct else null,
                    modifier = Modifier.weight(1f)
                ) {
                    restoreSnapshots(selSnapRows.filter { canRs(it) })
                }
            }
        }
    }

    // Sheet luôn composed + cờ show theo confirm (null = đóng, ruột
    // giữ yêu cầu cuối qua lúc trượt ra).
    ConfirmSheet(confirm, onDismiss = { confirm = null; confirmAction = null }) {
        val action = confirmAction
        confirm = null
        confirmAction = null
        action?.invoke()
    }
    RunSheet(runUi, onDismiss = { runUi = null }, onExtra = {})
    PasswordSheet(pwReq, onDismiss = { pwReq = null })
}

@Composable
private fun SnapTag(mode: String) {
    val colors = AquamorphicTheme.colors
    val kind = if (mode.contains("+")) "full" else mode
    val c = when (kind) {
        "apk" -> colors.warning
        "perm" -> colors.primary
        "full" -> colors.success
        else -> colors.onPrimaryContainer
    }
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (kind == "data") colors.primaryContainer else c.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            partName(mode).uppercase(), fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold, color = c, maxLines = 1
        )
    }
}

// ---------- Tab Module (backup / khôi phục module root) ----------

private val MR_COMP = listOf(
    Triple("s", "Script khởi động + allowlist root", "service.d, post-fs-data.d, boot-completed.d, .allowlist"),
    Triple("k", "Cài lại APK module LSPosed", "Chỉ cài app chưa có trên máy"),
    Triple("l", "Cấu hình LSPosed", "Xếp hàng đợi, áp dụng ở lần khởi động tới (trước khi LSPosed chạy)"),
    Triple("d", "Dữ liệu module LSPosed", "Chỉ khôi phục cho module đã cài APK; app bị dừng trước khi ghi")
)

@Composable
fun ModuleTabScreen(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    onShowLog: (String) -> Unit = {},
    bottomPadding: Dp = 28.dp,
    topPadding: Dp = 0.dp,
    modeRequest: String = "bk",
    modeNonce: Int = 0,
    // Đầu nội dung cuộn (v1.5.3): như AppsTabScreen.
    topContent: @Composable () -> Unit = {}
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("bk") }
    var state by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var bkStatus by remember { mutableStateOf<BkStatus?>(null) }
    var mrSnaps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var mrSel by rememberSaveable { mutableStateOf("") }
    var mrComp by rememberSaveable(stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(MR_COMP.map { it.first }.toSet()) }
    var keepVal by remember { mutableStateOf(2) }
    var stateLoaded by remember { mutableStateOf(false) }
    var keepBusy by remember { mutableStateOf(false) }
    var showKeepInput by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<ConfirmReq?>(null) }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var outSheet by remember { mutableStateOf<Pair<String, String>?>(null) }
    var runUi by remember { mutableStateOf<RunUi?>(null) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var rowPct by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var ctaPct by remember { mutableStateOf<Int?>(null) }
    var ctaText by remember { mutableStateOf<String?>(null) }
    // Mã hoá backup thủ công bằng mật khẩu tự đặt (mặc định tắt như cũ).
    // Backup tự động sau khởi động không có mật khẩu nên vẫn chưa mã hoá.
    var encOn by rememberSaveable { mutableStateOf(false) }
    var pwReq by remember { mutableStateOf<PwReq?>(null) }

    val loadState: suspend () -> Unit = {
        state = kv(tb("state").out)
        state["bk_keep"]?.toIntOrNull()?.let { keepVal = it }
        stateLoaded = true
    }
    val loadMrSnaps: suspend () -> Unit = {
        val r = tb("bk snaps")
        val rows = lines(r.out).mapNotNull { l ->
            val p = l.split("|")
            val name = p.getOrNull(0) ?: return@mapNotNull null
            if (RE_MR.matches(name)) name to (p.getOrNull(1) ?: "") else null
        }
        mrSnaps = rows
        if (rows.none { it.first == mrSel }) mrSel = rows.firstOrNull()?.first ?: ""
    }
    val loadBkStatus: suspend () -> Unit = {
        bkStatus = bkStatusOf(tb("bk log").out)
    }
    LaunchedEffect(refreshKey) {
        loadState()
        loadMrSnaps()
        loadBkStatus()
    }
    LaunchedEffect(modeNonce) {
        if (modeNonce > 0) {
            mode = if (modeRequest == "rs") "rs" else "bk"
            if (mode == "bk") loadState() else loadMrSnaps()
        }
    }
    // Backup đang chạy (vd tự động sau khởi động): hỏi lại mỗi 3 giây khi đang
    // ở phần Module, tối đa ~5 phút như loadBkStatus của app.js.
    LaunchedEffect(bkStatus?.running) {
        if (bkStatus?.running == true) {
            var n = 0
            while (n < 100 && bkStatus?.running == true) {
                delay(3000)
                loadBkStatus()
                n++
                if (bkStatus?.running != true) {
                    loadState()
                    loadMrSnaps()
                }
            }
        }
    }

    fun bkSub(): String {
        val base = if (!state["bk_last"].isNullOrBlank()) {
            "Bản mới nhất: ${fmtStamp(state["bk_last"])} · ${state["bk_count"] ?: 0} bản" +
                (state["bk_size"]?.takeIf { it.isNotBlank() }?.let { " · bản này $it" } ?: "")
        } else {
            "Chưa có bản backup" +
                (state["bk_dest"]?.takeIf { it.isNotBlank() }?.let { " · sẽ lưu tại $it" } ?: "")
        }
        val st = bkStatus
        val suffix = when {
            st == null -> ""
            st.running -> " · đang có backup chạy ${st.pct}%"
            st.interrupted -> " · lần gần nhất bị gián đoạn"
            st.err -> " · lần gần nhất có lỗi (xem log)"
            else -> " · lần gần nhất thành công"
        }
        return base + suffix
    }

    fun saveKeep(v: Int) {
        if (keepBusy) return
        keepBusy = true
        val old = keepVal
        keepVal = v
        state = state + ("bk_keep" to v.toString())
        scope.launch {
            val r = tb("bk keep $v")
            if (!r.out.startsWith("OK")) {
                keepVal = old
                state = state + ("bk_keep" to old.toString())
                toast(ctx, "Không lưu được: ${errText(r)}")
            }
            keepBusy = false
        }
    }

    fun openBkDir() {
        if (busyKey != null) return
        scope.launch {
            val r = tb("bk open")
            toast(ctx, if (r.code == 0) "Đã mở thư mục backup" else errText(r).ifBlank { "Không mở được thư mục" })
        }
    }

    // Không pull to refresh ở Sao lưu và khôi phục (v1.5.2, Nguyễn chốt):
    // làm mới qua nút Làm mới ở thẻ tên app (refreshKey). topContent +
    // thanh Sao lưu/Khôi phục cùng cột cuộn (v1.5.3), không chồng đè.
    TabColumn(
        modifier, bottomPadding = bottomPadding, topPadding = topPadding,
    ) {
        topContent()
        SegRow(
            options = listOf("bk" to "Sao lưu", "rs" to "Khôi phục"),
            selected = setOf(mode),
            modifier = Modifier.fillMaxWidth()
        ) { key ->
            mode = key
            scope.launch { if (key == "bk") loadState() else loadMrSnaps() }
        }
        Spacer(Modifier.height(12.dp))

        if (mode == "bk") {
            GroupTitle("Backup module root", first = true)
            AquamorphicCard {
                Column {
                    val autoOn = state["bk_auto"] == "1"
                    ItemRow(
                        title = "Tự động backup sau khi khởi động",
                        sub = if (autoOn)
                            "Đang bật · mỗi lần khởi động: chờ máy mở khoá bộ nhớ + 45 giây rồi " +
                                "backup đúng 1 lần và thoát"
                        else "Đang tắt (mặc định) · không có gì chạy sau khi khởi động",
                        pillOn = if (stateLoaded) autoOn else null
                    ) {
                        QtSwitch(checked = autoOn, enabled = stateLoaded) { on ->
                            state = state + ("bk_auto" to if (on) "1" else "0")
                            scope.launch {
                                val r = tb("set bk_auto ${if (on) 1 else 0}")
                                if (r.code != 0) toast(ctx, "Lỗi: ${errText(r)}")
                                loadState()
                            }
                        }
                    }
                    ItemRow(
                        title = "Số bản backup giữ lại",
                        sub = if (keepVal > 0)
                            "Chỉ giữ $keepVal bản mới nhất, tự xoá bản cũ hơn sau mỗi lần backup"
                        else "Không giới hạn · không tự xoá bản nào"
                    ) {
                        // Stepper theo Skill COUI (AppStepper: COUI
                        // Stepper gốc, M3 tương đương), giới hạn
                        // 0..99 và lưu saveKeep như cũ; ấn vào số vẫn
                        // mở nhập tay, 0 = không giới hạn (nhánh M3
                        // hiện ∞, nhánh COUI hiện 0 kèm phụ đề trên).
                        com.quicktoolbox.kt.guard.ui.components.AppStepper(
                            value = keepVal,
                            onValueChange = { saveKeep(it) },
                            minValue = 0,
                            maxValue = 99,
                            enabled = stateLoaded && !keepBusy,
                            valueText = if (keepVal > 0) keepVal.toString() else "∞",
                            valueContentDescription = "Nhập số bản backup giữ lại",
                            onValueClick = { showKeepInput = true },
                        )
                    }
                    ItemRow(
                        title = "Mã hoá bằng mật khẩu",
                        sub = if (encOn) {
                            "Đang bật · backup thủ công đặt mật khẩu, khôi phục nhập đúng mật " +
                                "khẩu mới mở được; reset máy/up ROM sạch vẫn mở được. Backup tự " +
                                "động sau khởi động không có mật khẩu nên vẫn chưa mã hoá."
                        } else {
                            "Đang tắt · backup chứa cấu hình LSPosed + dữ liệu module ở dạng " +
                                "chưa mã hoá, đừng chia sẻ file backup"
                        }
                    ) {
                        QtSwitch(checked = encOn) { encOn = it }
                    }
                    val bkPct = rowPct["bkrun"]
                    val logRunning = bkStatus?.running == true && bkPct == null
                    ItemRow(
                        title = "Backup ngay",
                        sub = when {
                            bkPct != null -> "Đang chạy · $bkPct%"
                            logRunning -> "Đang chạy · ${bkStatus!!.pct}% · đọc từ log"
                            else -> bkSub()
                        },
                        subColor = if (bkPct != null || logRunning) colors.primary else null,
                        progressPct = bkPct ?: if (logRunning) bkStatus!!.pct else null
                    ) {
                        PillButton("Chạy", enabled = busyKey == null && bkStatus?.running != true) {
                            confirm = ConfirmReq(
                                title = "Backup ngay?",
                                msg = "Gom cấu hình LSPosed, script khởi động, allowlist root, APK " +
                                    "module LSPosed và dữ liệu của chúng rồi nén thành 1 file .tar.gz. " +
                                    "Chạy trực tiếp vài chục giây, giữ app mở đến khi xong; " +
                                    "có thông báo khi hoàn tất.",
                                ok = "Chạy"
                            )
                            fun startBk(password: CharArray?) {
                                if (busyKey != null || bkStatus?.running == true) {
                                    password?.fill('\u0000')
                                    toast(ctx, "Đang có backup chạy, vui lòng đợi xong")
                                    return
                                }
                                busyKey = "bkrun"
                                scope.launch {
                                    try {
                                        runItems(
                                            title = "backup",
                                            items = listOf(
                                                RunItem(
                                                    "Backup ngay", "bk run",
                                                    post = if (password == null) null else { r ->
                                                        // Mã hoá bản vừa tạo; lỗi thì
                                                        // xoá bản trần, báo rõ.
                                                        val plainName = Regex(
                                                            "(\\d{4}-\\d{2}-\\d{2}_\\d{6}\\.tar\\.gz)"
                                                        ).find(r.out)?.groupValues?.getOrNull(1)
                                                        when {
                                                            r.code != 0 || !r.out.startsWith("OK") ->
                                                                "ERR: Backup lỗi nên chưa mã hoá được; bản dở dang (nếu có) đã đánh dấu .partial, không hiện trong danh sách — xoá tay nếu không cần."
                                                            plainName == null ->
                                                                "ERR: Không xác định được bản vừa backup để mã hoá; kiểm tra thư mục backup và xoá tay bản chưa mã hoá nếu có."
                                                            else -> withContext(Dispatchers.IO) {
                                                                BackupEncryption.encryptRootBackup(
                                                                    ctx, plainName, password
                                                                )
                                                            }?.let { "ERR: $it" }
                                                                ?: "OK: Đã mã hoá bằng mật khẩu ($plainName.enc)"
                                                        }
                                                    }
                                                )
                                            ),
                                            tau = 14,
                                            probeBk = true,
                                            extraLabel = "Mở thư mục",
                                            onProgress = { p, _ -> rowPct = rowPct + ("bkrun" to p) },
                                            set = { runUi = it }
                                        )
                                    } finally {
                                        password?.fill('\u0000')
                                    }
                                    rowPct = rowPct - "bkrun"
                                    busyKey = null
                                    loadState()
                                    loadMrSnaps()
                                    loadBkStatus()
                                }
                            }
                            confirmAction = {
                                if (encOn) {
                                    pwReq = PwReq(
                                        title = "Đặt mật khẩu backup",
                                        msg = "Bản backup module root sẽ được mã hoá bằng mật " +
                                            "khẩu này. Khôi phục phải nhập đúng mật khẩu; " +
                                            "reset máy/up ROM sạch vẫn mở được. Quên mật " +
                                            "khẩu là không khôi phục được.",
                                        needConfirm = true,
                                        ok = "Backup"
                                    ) { password -> startBk(password) }
                                } else {
                                    startBk(null)
                                }
                            }
                        }
                    }
                    ItemRow(
                        title = "Mở thư mục chứa backup",
                        sub = state["bk_dest"]?.ifBlank { "/sdcard/Backup/RootBackup" }
                            ?: "/sdcard/Backup/RootBackup"
                    ) {
                        PillButton("Mở", enabled = busyKey == null) {
                            busyKey = "bkopen"
                            scope.launch {
                                toast(ctx, "Đang chạy…")
                                val r = tb("bk open")
                                toast(ctx, if (r.code == 0) "Xong" else "Có lỗi")
                                val out = (r.out + if (r.err.isNotBlank()) "\n" + r.err else "").trim()
                                if (out.isNotBlank() && r.code != 0) {
                                    outSheet = "Mở thư mục chứa backup" to out
                                }
                                busyKey = null
                                loadState()
                            }
                        }
                    }
                    ItemRow(
                        title = "Xem log backup",
                        sub = "Mở trong Nhật ký hoạt động (Tổng quan)"
                    ) {
                        PillButton("Xem") { onShowLog("bk") }
                    }
                }
            }
            GNote(
                "Mỗi lần backup tạo 1 file <ngày_giờ>.tar.gz (bật mã hoá thì thành .tar.gz.enc); " +
                    "số bản giữ lại áp dụng cho cả backup thủ công, tự động và bản mã hoá. Khi bật " +
                    "tự động, service.sh chạy backup đúng một lần sau khi khởi động rồi thoát " +
                    "(không chạy nền) và bản tự động chưa mã hoá vì không có mật khẩu. Khôi phục " +
                    "ở tab Khôi phục; bản mã hoá chỉ khôi phục trong app bằng mật khẩu, bản chưa " +
                    "mã hoá còn khôi phục được bằng dòng lệnh backup/restore.sh."
            )
        } else {
            GroupTitle("Khôi phục module root", first = true)
            // Khôi phục một bản backup module root (v1.7.5): nút Khôi phục
            // chung và menu "Khôi phục bản này" trên từng hàng đều qua
            // đây, cùng một luồng xác nhận + mật khẩu.
            fun restoreModuleRoot(sel: String) {
                val comps = MR_COMP.map { it.first }.filter { it in mrComp }.joinToString("")
                if (sel.isBlank() || comps.isBlank()) return
                confirm = ConfirmReq(
                    title = "Khôi phục module root?",
                    msg = "Bản ${fmtStamp(sel)} · ${comps.length} thành phần.",
                    warn = "Script/cấu hình hiện tại sẽ bị ghi đè. Sau khi xong hãy khởi động lại " +
                        "máy; nếu lỗi, bản cũ của script và cấu hình LSPosed nằm trong thư mục pre-restore.",
                    ok = "Khôi phục",
                    bad = true
                )
                fun startRestore(password: CharArray?) {
                    if (busyKey != null) {
                        password?.fill('\u0000')
                        return
                    }
                    busyKey = "mrrestore"
                    val plainSel = sel.removeSuffix(".enc")
                    scope.launch {
                        val (_, errN) = try {
                            runItems(
                                title = "khôi phục",
                                items = listOf(
                                    RunItem(
                                        "Module root · ${fmtStamp(sel)}" +
                                            if (sel.endsWith(".enc")) " · mã hoá" else "",
                                        "bk restore $plainSel $comps",
                                        // Bản mã hoá: giải mã + xác thực mật
                                        // khẩu trước lệnh khôi phục; sai mật
                                        // khẩu thì không chạm dữ liệu hiện tại.
                                        pre = if (password == null) null else {{
                                            withContext(Dispatchers.IO) {
                                                BackupEncryption.decryptRootBackup(ctx, sel, password)
                                            }
                                        }},
                                        // Xoá bản trần tạm sau khôi phục (kể
                                        // cả lỗi); bản .enc giữ nguyên.
                                        post = if (password == null) null else { _ ->
                                            withContext(Dispatchers.IO) {
                                                BackupEncryption.removeDecryptedRootBackup(plainSel)
                                            }?.let { "ERR: Chưa xoá được bản trần tạm: $it" }
                                        }
                                    )
                                ),
                                tau = 12,
                                onProgress = { p, _ ->
                                    ctaPct = p
                                    ctaText = "Đang chạy · $p%"
                                },
                                set = { runUi = it }
                            )
                        } finally {
                            password?.fill('\u0000')
                        }
                        ctaPct = 100
                        ctaText = if (errN == 0) "Xong · 100%" else "Xong · có lỗi (xem log)"
                        delay(1800)
                        ctaPct = null
                        ctaText = null
                        busyKey = null
                        loadMrSnaps()
                    }
                }
                confirmAction = {
                    if (sel.endsWith(".tar.gz.enc")) {
                        pwReq = PwReq(
                            title = "Nhập mật khẩu khôi phục",
                            msg = "Bản backup này mã hoá bằng mật khẩu. Sai mật khẩu sẽ " +
                                "báo rõ và không khôi phục, dữ liệu hiện tại giữ nguyên.",
                            needConfirm = false,
                            ok = "Khôi phục"
                        ) { password -> startRestore(password) }
                    } else {
                        startRestore(null)
                    }
                }
            }
            AquamorphicCard {
                if (mrSnaps.isEmpty()) {
                    EmptyText("Chưa có bản backup module root nào")
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(mrSnaps, key = { it.first }) { (name, size) ->
                            // Nhấn giữ hàng backup module root (v1.7.5):
                            // menu "Khôi phục bản này", cùng luồng xác
                            // nhận như nút Khôi phục chung. Chỉ mở khi
                            // đã chọn ít nhất một thành phần và không
                            // đang chạy việc khác.
                            OverlayContextMenu(
                                enabled = mrComp.isNotEmpty() && busyKey == null,
                                entries = listOf(
                                    DropdownEntry(
                                        items = listOf(
                                            DropdownItem(
                                                text = "Khôi phục bản này",
                                                onClick = { restoreModuleRoot(name) },
                                            ),
                                        ),
                                    ),
                                ),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable(role = Role.Checkbox) {
                                            mrSel = if (mrSel == name) "" else name
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                CheckBox(checked = mrSel == name) { on ->
                                    mrSel = if (on) name else ""
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        fmtStamp(name), fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium, color = colors.textPrimary
                                    )
                                    Text(
                                        size + when {
                                            name.endsWith(".tar.gz.enc") -> " · mã hoá mật khẩu"
                                            name.endsWith(".tar.gz") -> " · file .tar.gz"
                                            else -> " · thư mục (bản cũ)"
                                        },
                                        fontSize = 12.sp, color = colors.textSecondary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    if (name.endsWith(".tar.gz.enc")) {
                                        Text(
                                            "AES-GCM: xác minh khi nhập mật khẩu để giải mã",
                                            fontSize = 12.sp, color = colors.textSecondary
                                        )
                                    } else {
                                        PillButton("Kiểm tra SHA-256", enabled = busyKey == null) {
                                            busyKey = "mrverify"
                                            scope.launch {
                                                val result = tb("bk verify $name")
                                                val detail = (result.out + "\n" + result.err).trim()
                                                toast(
                                                    ctx,
                                                    if (result.code == 0) "Đã xác minh: SHA-256 khớp"
                                                    else "Không xác minh được: " +
                                                        detail.lineSequence().lastOrNull { it.isNotBlank() }
                                                            .orEmpty().take(140)
                                                )
                                                busyKey = null
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AquamorphicCard {
                Column {
                    CardTitle("Thành phần cần khôi phục")
                    MR_COMP.forEach { (key, title, desc) ->
                        ItemRow(title = title, sub = desc) {
                            QtSwitch(checked = key in mrComp) { on ->
                                mrComp = if (on) mrComp + key else mrComp - key
                            }
                        }
                    }
                }
            }
            GNote(
                "Trước khi ghi đè, script/cấu hình LSPosed hiện tại (thành phần s, l) được lưu vào " +
                    "pre-restore/ cạnh các bản backup; APK và dữ liệu module LSPosed (k, d) không được " +
                    "lưu trước. Module KernelSU không nằm trong sao lưu này. Khởi động lại máy sau khi khôi phục."
            )
            CtaButton(
                label = ctaText ?: when {
                    mrSel.isBlank() -> "Chọn bản backup để khôi phục"
                    mrComp.isEmpty() -> "Chọn ít nhất một thành phần"
                    else -> "Khôi phục bản ${fmtStamp(mrSel)}"
                },
                enabled = mrSel.isNotBlank() && mrComp.isNotEmpty() && busyKey == null,
                progressPct = ctaPct,
                modifier = Modifier.fillMaxWidth()
            ) {
                restoreModuleRoot(mrSel)
            }
        }
    }

    KeepInputSheet(
        current = keepVal,
        show = showKeepInput,
        onDismiss = { showKeepInput = false },
        onSave = { v ->
            showKeepInput = false
            saveKeep(v)
        }
    )
    // Sheet luôn composed + cờ show theo confirm (null = đóng, ruột
    // giữ yêu cầu cuối qua lúc trượt ra).
    ConfirmSheet(confirm, onDismiss = { confirm = null; confirmAction = null }) {
        val action = confirmAction
        confirm = null
        confirmAction = null
        action?.invoke()
    }
    OutSheet(outSheet) { outSheet = null }
    RunSheet(runUi, onDismiss = { runUi = null }, onExtra = { openBkDir() })
    PasswordSheet(pwReq, onDismiss = { pwReq = null })
}


/**
 * Thanh chọn Ứng dụng/Module của Sao lưu và khôi phục, vẽ ở ĐẦU NỘI
 * DUNG CUỘN của từng phần (v1.5.3, Nguyễn chốt kèm ảnh v1.5.2).
 * Trước đây hàng này nằm trong header kính mờ cố định của khung còn
 * thanh Sao lưu/Khôi phục ở đầu nội dung cuộn, topPadding cấp cho pane
 * phụ thuộc chiều cao header đo qua onSizeChanged — hai thanh ở hai
 * lớp khác nhau nên chồng đè nhau trên máy. Nay cả hai thanh chọn
 * cùng một cột cuộn (TabColumn đã lề ngang 16dp), thứ tự layout tự
 * bảo đảm không chồng; chỉ đầu trang cố định + kính mờ khi cuộn
 * như mọi trang.
 * v1.7.8: tiêu đề + nút trở về/làm mới nằm trong đầu trang chuẩn
 * (CouiPageScaffold) của màn này; ở đây chỉ còn thanh phân đoạn.
 */
@Composable
fun BackupRestoreHeader(
    part: String,
    onPartChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // v1.7.8: tiêu đề + nút trở về/làm mới nằm trong đầu trang chuẩn
    // của màn; ở đây chỉ còn thanh phân đoạn cuộn theo nội dung.
    Column(modifier.fillMaxWidth()) {
        SegRow(
            options = listOf("app" to "Ứng dụng", "module" to "Module"),
            selected = setOf(part),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        ) { key -> onPartChange(key) }
    }
}

/**
 * Mục "Sao lưu và khôi phục" trong Premium (v1.5.0): gộp hai tab cũ
 * Ứng dụng ([AppsTabScreen]) và Module ([ModuleTabScreen]) thành một màn,
 * chuyển qua lại bằng thanh phân đoạn Ứng dụng/Module; trong từng phần
 * Sao lưu/Khôi phục giữ nguyên chức năng như khi còn là tab riêng.
 * Phần đã mở được giữ trong composition (ẩn ngoài màn hình) nên chuyển
 * qua lại không nạp lại dữ liệu root, không mất lựa chọn/cuộn.
 * [part] do khung sở hữu ("app"/"module") để tìm kiếm/intent cũ mở đúng
 * phần. Đầu trang chuẩn COUI (tiêu đề lớn thu gọn, CouiPageScaffold)
 * của riêng màn này (v1.7.8): nút trở về về danh sách Premium, nút
 * Làm mới của module bên phải; thanh Ứng dụng/Module
 * ([BackupRestoreHeader]) vẫn ở đầu nội dung cuộn của từng phần qua
 * topContent, khoảng chừa đầu trang lấy từ scope.contentPadding của
 * scaffold để nội dung chui dưới kính mờ.
 */
@Composable
fun BackupRestoreScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 28.dp,
    onBack: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    part: String = "app",
    appRefreshKey: Int = 0,
    moduleRefreshKey: Int = 0,
    onShowLog: (String) -> Unit = {},
    appModeRequest: String = "bk",
    appModeNonce: Int = 0,
    moduleModeRequest: String = "bk",
    moduleModeNonce: Int = 0,
    extOn: Boolean = true,
    sysOn: Boolean = false,
    onExtChange: (Boolean) -> Unit = {},
    onSysChange: (Boolean) -> Unit = {},
    onPartChange: (String) -> Unit = {}
) {
    val colors = AquamorphicTheme.colors
    var visited by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf(setOf(part)) }
    LaunchedEffect(part) {
        if (part !in visited) visited = visited + part
    }
    // v1.7.8: đầu trang chuẩn COUI (tiêu đề lớn thu gọn như
    // ColorTweaks/Coogle/FCMfix) thay thẻ tên module cố định; khung
    // không vẽ header khi màn này mở (xem ComposeMainActivity).
    CouiPageScaffold(
        title = "Sao lưu và khôi phục",
        modifier = modifier,
        onBack = onBack,
        actions = {
            if (refreshing) AppRefreshProgress(small = true)
            else IconButton(onClick = { onRefresh?.invoke() }) {
                Icon(
                    Icons.Rounded.Refresh, "Làm mới",
                    tint = colors.textPrimary, modifier = Modifier.size(24.dp)
                )
            }
        },
    ) { scope ->
    Box(
        Modifier.fillMaxSize()
            .nestedScroll(scope.scrollBehavior.nestedScrollConnection)
    ) {
        @Composable
        fun Part(key: String, content: @Composable () -> Unit) {
            if (key in visited || key == part) {
                val visible = key == part
                Box(
                    Modifier.fillMaxSize()
                        .then(
                            if (visible) Modifier
                            else Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        )
                        .zIndex(if (visible) 1f else 0f)
                        .alpha(if (visible) 1f else 0f)
                        .background(colors.background)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                placeable.place(if (visible) 0 else placeable.width + 100, 0)
                            }
                        }
                ) { content() }
            }
        }
        Part("app") {
            AppsTabScreen(
                Modifier.fillMaxSize(), appRefreshKey,
                onShowLog = onShowLog, bottomPadding = bottomPadding,
                topPadding = scope.contentPadding.calculateTopPadding(),
                modeRequest = appModeRequest, modeNonce = appModeNonce,
                extOn = extOn, sysOn = sysOn,
                onExtChange = onExtChange, onSysChange = onSysChange,
                topContent = { BackupRestoreHeader(part, onPartChange) }
            )
        }
        Part("module") {
            ModuleTabScreen(
                Modifier.fillMaxSize(), moduleRefreshKey,
                onShowLog = onShowLog, bottomPadding = bottomPadding,
                topPadding = scope.contentPadding.calculateTopPadding(),
                modeRequest = moduleModeRequest, modeNonce = moduleModeNonce,
                topContent = { BackupRestoreHeader(part, onPartChange) }
            )
        }
    }
    }
}

@Composable
private fun KeepInputSheet(
    current: Int,
    show: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    // Luôn composed + cờ show: mỗi lần mở nạp lại giá trị hiện tại,
    // không giữ số đã gõ dở của lần mở trước.
    LaunchedEffect(show) { if (show) text = current.toString() }
    SheetShell(onDismiss, show = show) {

        SheetTitle("Số bản backup giữ lại")
        Text(
            "Nhập số bản backup mới nhất cần giữ. Nhập 0 để không giới hạn.",
            fontSize = 13.5.sp, color = colors.textSecondary
        )
        Spacer(Modifier.height(12.dp))
        TextInputField(
            value = text,
            placeholder = "0",
            numeric = true,
            modifier = Modifier.fillMaxWidth()
        ) { text = it.filter { c -> c.isDigit() }.take(3) }
        SheetButtons(cancelLabel = "Huỷ", okLabel = "Lưu", onCancel = onDismiss) {
            val n = text.toIntOrNull()
            if (n == null || n < 0 || n > 999) toast(ctx, "Nhập số từ 0 đến 999")
            else onSave(n)
        }
    }
}
