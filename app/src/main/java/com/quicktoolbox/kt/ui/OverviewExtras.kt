@file:OptIn(ExperimentalMaterial3Api::class)

package com.quicktoolbox.kt.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import com.quicktoolbox.kt.guard.ui.components.AppChoiceChip
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import com.quicktoolbox.kt.guard.ui.icons.rounded.Smartphone
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.ScriptInstaller
import com.quicktoolbox.kt.guard.ui.components.AquamorphicCard
import com.quicktoolbox.kt.guard.ui.icons.rounded.Backup
import com.quicktoolbox.kt.guard.ui.icons.rounded.Bolt
import com.quicktoolbox.kt.guard.ui.icons.rounded.ContentCopy
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeleteOutline
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.MusicNote
import com.quicktoolbox.kt.guard.ui.icons.rounded.PowerSettingsNew
import com.quicktoolbox.kt.guard.ui.icons.rounded.RestartAlt
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.Storage
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import com.quicktoolbox.kt.guard.ui.icons.rounded.WarningAmber
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.quicktoolbox.kt.guard.ui.components.GuardSheet

/**
 * Phần còn lại của tab Tổng quan chuyển từ WebView (assets/webroot/index.html
 * + app.js, nền ColorOS Plus v2.6.9) sang Compose native: thẻ thiết bị +
 * telemetry (#tele: Hoạt động từ lần rút sạc cuối / Pin gồm mục Rút sạc /
 * Thiết bị & lưu trữ), nhóm #homeGroups (Giữ màn hình luôn sáng), Nhật ký
 * hoạt động (#logCard), sheet Premium (nút vương miện), sheet Nguồn
 * (power actions), badge root + cảnh báo chưa có root kèm nút Thử lại.
 *
 * Mọi lệnh root đi qua [NativeActions.exec] với lệnh tb.sh dựng bằng
 * [ScriptInstaller.sh] đúng như Bridge.exec + tbRaw của app.js; mở module
 * Premium qua NativeActions.open*. Chỉ chạy lệnh khi mở tab / bấm Làm mới /
 * thao tác, không chạy nền, không polling.
 *
 * Tích hợp (khung app chính sở hữu thanh tab + tìm kiếm + Yêu thích):
 *  - [OverviewHeader] ở đầu màn: badge root + phiên bản + nút Premium /
 *    Làm mới / Cài đặt / Nguồn. [OverviewHeader.onOpenSettings] do khung mở
 *    màn Cài đặt; [OverviewHeader.onRefresh] khung tăng refreshKey truyền
 *    xuống [OverviewSection] (và các tab khác như refresh() của app.js).
 *  - [OverviewSection] đặt trong cột cuộn của tab Tổng quan, dưới tìm kiếm /
 *    Yêu thích. [OverviewSection.onRootStatus] báo trạng thái root (null =
 *    đang đọc) để khung đưa vào badge ở header.
 *  - Mở Nhật ký từ tab khác (showLog của app.js / onShowLog của TabScreens):
 *    khung chuyển về tab Tổng quan rồi truyền [OverviewSection.logFilterRequest]
 *    ("all"/"ui"/"fw"/"bk"/"ab") kèm tăng [OverviewSection.logFilterTick]
 *    (tick để mở lại đúng nguồn cũ vẫn nạp lại log hệ thống).
 *  - [OverviewSection.onOpenTab] nhận "home" khi bấm nhãn nguồn trong nhật
 *    ký (tương đương showLog: về Tổng quan + lọc theo nguồn đó); khung đang
 *    ở Tổng quan thì bỏ qua.
 *
 * Nhật ký hoạt động chỉ ghi sự kiện quan trọng toàn app qua kho trung
 * tâm [ActivityLog] (tối đa 200 dòng/64 KB/30 ngày, gộp dòng lặp, bỏ
 * việc vặt như sao chép/xoá chính nhật ký). Ba log hệ thống (fw/bk/ab)
 * đọc bằng `tb.sh logs` rồi lọc/Việt hoá qua
 * [ActivityLog.normalizeSystemLine], chỉ giữ bắt đầu/kết quả/lỗi.
 */

// ---------- Chạy tb.sh qua NativeActions (như Bridge.exec + tbRaw) ----------

private fun ovTb(args: String): String = ScriptInstaller.sh("tb.sh", args)

private fun ovKv(t: String): Map<String, String> =
    t.split("\n").filter { it.contains("=") }.associate {
        val i = it.indexOf("=")
        it.substring(0, i).trim() to it.substring(i + 1).trim()
    }

private fun ovToast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

private fun ovP2(x: Int): String = x.toString().padStart(2, '0')

/** fmtDur của app.js: "1 ngày 2 giờ 3 phút" / "2 giờ 3 phút" / "3 phút". */
private fun ovFmtDur(sec: Double): String {
    val s = maxOf(0L, sec.toLong())
    val d = s / 86400
    val h = s % 86400 / 3600
    val m = s % 3600 / 60
    return (if (d > 0) "$d ngày " else "") + (if (d > 0 || h > 0) "$h giờ " else "") + "$m phút"
}

/** fmtMB của app.js (đơn vị vào là MB). */
private fun ovFmtMB(mb: Long): String =
    if (mb >= 1024) String.format(Locale.US, "%.1f GB", mb / 1024.0) else "$mb MB"

/** Số kiểu JS (+I.level rồi nối chuỗi): 87.0 hiện "87", 87.5 hiện "87.5". */
private fun ovNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

// ---------- Nhật ký hoạt động (kho trung tâm ActivityLog) ----------

private data class OvLogRow(
    val d: Long,
    val t: String,
    val src: String,
    val msg: String,
    val err: Boolean,
    val count: Int = 1
) {
    val displayMsg: String get() = if (count > 1) "$msg (×$count)" else msg
}

private val OV_LOG_SRC = ActivityLog.LABELS

/**
 * Ghi một hoạt động quan trọng nguồn "Ứng dụng" vào Nhật ký hoạt động.
 * Kho [ActivityLog] tự bỏ việc vặt, gộp dòng lặp và giới hạn dung lượng;
 * module khác ghi thẳng bằng ActivityLog.record với nguồn tương ứng.
 */
fun addOverviewUiLog(ctx: Context, msg: String, error: Boolean = false) {
    ActivityLog.record(ctx, ActivityLog.SRC_APP, msg, error)
}

private fun ovReadUiLogs(ctx: Context): List<OvLogRow> =
    ActivityLog.read(ctx).map { r ->
        OvLogRow(r.timeMs, r.timeText, r.source, r.message, r.error, r.count)
    }

private fun ovClearUiLogs(ctx: Context, src: String?) {
    ActivityLog.clear(ctx, src)
}

/** logTime của app.js: hôm nay chỉ giờ:phút:giây, ngày khác thêm ngày/tháng. */
private fun ovLogTime(d: Long, t: String): String {
    if (d == 0L) return t
    val date = Date(d)
    val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    val prefix = if (dayFmt.format(date) == dayFmt.format(Date())) ""
    else SimpleDateFormat("dd/MM ", Locale.US).format(date)
    return prefix + SimpleDateFormat("HH:mm:ss", Locale.US).format(date)
}

// ---------- Badge root + header (index.html .top) ----------

/**
 * Badge root ở header (#rootBadge): [rooted] null = đang kiểm tra,
 * true = "Đã root", false = "Chưa root" (tiếng Việt, Nguyễn chốt 2026-12-19).
 */
@Composable
fun RootBadge(rooted: Boolean?, modifier: Modifier = Modifier) {
    val colors = AquamorphicTheme.colors
    val fg = when (rooted) {
        true -> colors.success
        false -> colors.danger
        null -> colors.textSecondary
    }
    Row(
        modifier.clip(RoundedCornerShape(8.dp))
            .background(colors.secondarySurface)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(
            when (rooted) {
                true -> "Đã root"
                false -> "Chưa root"
                null -> "Đang kiểm tra"
            },
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1
        )
    }
}

@Composable
private fun OvVersionBadge(label: String) {
    val colors = AquamorphicTheme.colors
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(colors.secondarySurface)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary, maxLines = 1
        )
    }
}

/**
 * Header app chính: tên app + badge root/phiên bản bên trái, nút Premium
 * (ngôi sao, v1.5.0 đưa từ thanh tab lên đây) / Làm mới / Cài đặt / Nguồn
 * bên phải. Sheet Nguồn mở ngay tại đây; Premium, Cài đặt và Làm mới qua
 * callback của khung ([onOpenPremium], [onOpenSettings], [onRefresh] —
 * khung tăng refreshKey).
 * [versionLabel] khung truyền phiên bản thật (mặc định phiên bản app).
 */
@Composable
fun OverviewHeader(
    actions: NativeActions,
    rooted: Boolean?,
    versionLabel: String = "v${com.quicktoolbox.kt.BuildConfig.VERSION_NAME}",
    refreshing: Boolean = false,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPremium: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    var showPower by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "OnePlus Ace3V", fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                color = if (colors.isCoui) {
                    io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
                } else colors.textPrimary,
                fontFamily = if (colors.isCoui) {
                    io.github.suqi8.coui.kmp.theme.COUITheme.fontFamily
                } else null,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RootBadge(rooted)
                OvVersionBadge(versionLabel)
            }
        }
        IconButton(onClick = onOpenPremium) {
            Icon(Icons.Filled.Star, "Premium", tint = colors.textPrimary, modifier = Modifier.size(if (colors.isCoui) 24.dp else 22.dp))
        }
        IconButton(onClick = onRefresh, enabled = !refreshing) {
            // Đang làm mới: CompProgressIndicator COUI (M3 tương
            // đương) thay icon, hết làm mới hiện lại icon.
            if (refreshing) {
                com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
            } else {
                Icon(Icons.Rounded.Refresh, "Làm mới", tint = colors.textPrimary, modifier = Modifier.size(if (colors.isCoui) 24.dp else 22.dp))
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Rounded.Settings, "Cài đặt", tint = colors.textPrimary, modifier = Modifier.size(if (colors.isCoui) 24.dp else 22.dp))
        }
        IconButton(onClick = { showPower = true }) {
            Icon(Icons.Rounded.PowerSettingsNew, "Nguồn", tint = colors.textPrimary, modifier = Modifier.size(if (colors.isCoui) 24.dp else 22.dp))
        }
    }
    // Luôn composed + cờ show (Skill COUI mục Dialogs and sheets): mở
    // lại không compose/đăng ký popup host từ đầu trong frame trượt lên.
    PowerSheet(actions, show = showPower) { showPower = false }
}

// ---------- Sheet dùng chung (kiểu .sheet/.prow của style.css) ----------

@Composable
private fun OvSheetShell(
    onDismiss: () -> Unit,
    show: Boolean = true,
    content: @Composable () -> Unit
) {
    // Sheet dùng chung GuardSheet: COUI OverlayBottomSheet gốc + blur
    // vật liệu qua LocalPanelMaterialBlur (shell chính đã có
    // CouiOverlayHost làm root Scaffold), M3 ModalBottomSheet nền đặc
    // alpha 1, không nền cardBackground mờ chồng chữ. Nơi gọi giữ sheet
    // luôn composed và đổi [show] (Skill COUI mục Dialogs and sheets)
    // thay vì `if (show)` compose mới mỗi lần mở gây giật; cuộn ruột
    // reset về đầu mỗi lần mở vì ruột nay sống qua lần đóng.
    val scrollState = rememberScrollState()
    LaunchedEffect(show) { if (show) scrollState.scrollTo(0) }
    com.quicktoolbox.kt.guard.ui.components.GuardSheet(onDismiss = onDismiss, show = show) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp).padding(bottom = 22.dp)
        ) { content() }
    }
}

@Composable
private fun OvSheetTitle(text: String) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.Text(
            text = text,
            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.headlineXS,
            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
        )
    } else {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun OvSheetCloseButton(onClick: () -> Unit) {
    val colors = AquamorphicTheme.colors
    Spacer(Modifier.height(16.dp))
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.layout.DialogButtonBar(
            negative = null,
            positive = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                "Đóng", recommended = true
            ) { onClick() }
        )
        return
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(99.dp))
            .background(colors.primary)
            .clickable(role = Role.Button) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text("Đóng", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimary)
    }
}

/** Hàng chọn trong sheet Premium/Nguồn (.prow: icon tròn + tiêu đề + mô tả). */
@Composable
private fun OvSheetRow(
    icon: ImageVector,
    title: String,
    desc: String,
    bad: Boolean = false,
    onClick: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (bad) colors.danger.copy(alpha = 0.12f) else colors.textPrimary.copy(alpha = 0.07f))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape)
                .background(if (bad) colors.danger.copy(alpha = 0.22f) else colors.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, null,
                tint = if (bad) colors.danger else colors.primary,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 16.5.sp, fontWeight = FontWeight.Bold,
                color = if (bad) colors.danger else colors.textPrimary
            )
        }
        if (desc.isNotBlank()) {
            com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                title = title, guide = desc,
            )
        }
    }
}

/** Sheet xác nhận (confirmSheet của app.js): Huỷ / nút chính, bad = nút đỏ. */
@Composable
private fun OvConfirmSheet(
    title: String,
    msg: String,
    okLabel: String,
    bad: Boolean,
    onDismiss: () -> Unit,
    show: Boolean = true,
    onOk: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    OvSheetShell(onDismiss, show = show) {
        OvSheetTitle(title)
        if (msg.isNotBlank()) {
            Text(msg, fontSize = 13.5.sp, color = colors.textSecondary)
        }
        Spacer(Modifier.height(16.dp))
        if (colors.isCoui) {
            io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction("Huỷ") { onDismiss() },
                neutral = if (bad) {
                    io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(okLabel) { onOk() }
                } else null,
                positive = if (bad) null else {
                    io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                        okLabel, recommended = true
                    ) { onOk() }
                }
            )
            return@OvSheetShell
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(99.dp))
                    .background(colors.secondarySurface)
                    .clickable(role = Role.Button) { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Text("Huỷ", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            }
            Box(
                Modifier.weight(1.45f).height(48.dp).clip(RoundedCornerShape(99.dp))
                    .background(if (bad) colors.danger else colors.primary)
                    .clickable(role = Role.Button) { onOk() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    okLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = if (bad) Color.White else colors.onPrimary
                )
            }
        }
    }
}

// ---------- Sheet Premium (btnGuard) ----------

/**
 * Sheet Premium: Sao lưu và khôi phục (gộp hai tab cũ Ứng dụng/Module,
 * v1.5.0) → ColorTweaks → Lời bài hát Fluid Cloud → OnePlus Guard →
 * FCMfix ColorOS → Coogle. Bấm hàng module đóng sheet rồi mở đúng module
 * qua [NativeActions]; hàng Sao lưu và khôi phục đóng sheet rồi khung mở
 * màn sao lưu qua [onOpenBackup]. Tải xuống & Cập nhật đã ra tab chính
 * riêng, không còn trong ColorTweaks/Premium.
 */
@Composable
fun PremiumSheet(
    actions: NativeActions,
    onOpenBackup: () -> Unit = {},
    show: Boolean = true,
    onDismiss: () -> Unit
) {
    OvSheetShell(onDismiss, show = show) {
        OvSheetTitle("Premium")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OvSheetRow(
                Icons.Rounded.Backup, "Sao lưu và khôi phục",
                "Sao lưu/khôi phục ứng dụng và module root"
            ) { onDismiss(); onOpenBackup() }
            OvSheetRow(
                Icons.Rounded.Tune, "ColorTweaks",
                "Tùy biến ColorOS, InxLocker, LuckyTool, bảo trì và chặn quảng cáo"
            ) { onDismiss(); actions.openColorTweaks() }
            OvSheetRow(
                Icons.Rounded.MusicNote, "Lời bài hát Fluid Cloud",
                "Hiện lời bài hát đồng bộ trên viên nang Fluid Cloud"
            ) { onDismiss(); actions.openFluid() }
            OvSheetRow(
                Icons.Rounded.Shield, "OnePlus Guard",
                "OTA, phân vùng, sao lưu và flash sau OTA"
            ) { onDismiss(); actions.openGuard() }
            OvSheetRow(
                Icons.Rounded.Bolt, "FCMfix ColorOS",
                "Sửa ColorOS chặn thông báo đẩy FCM (module LSPosed)"
            ) { onDismiss(); actions.openFcmFix() }
            OvSheetRow(
                Icons.Filled.Search, "Coogle",
                "Tính năng Google cho ColorOS: Hey Google, Khoanh để tìm kiếm, Wallet, Android Auto… (chỉ ColorOS 17)"
            ) { onDismiss(); actions.openCoogle() }
        }
        OvSheetCloseButton(onDismiss)
    }
}

// ---------- Sheet Nguồn (btnPwr) ----------

private data class OvPowerAction(
    val key: String,
    val name: String,
    val desc: String,
    val warn: String,
    val icon: ImageVector,
    val bad: Boolean = false
)

/**
 * Sheet Menu nguồn đúng app.js: Khởi động lại / Khởi động lại mềm /
 * Bootloader / Recovery / EDL. Chọn xong hiện xác nhận (nút Thực hiện đỏ),
 * đồng ý thì toast "Đang thực hiện…" và chạy `tb.sh act <key>` qua
 * [NativeActions.exec], ghi nhật ký Ứng dụng như tb() của WebView.
 */
@Composable
fun PowerSheet(actions: NativeActions, show: Boolean = true, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val items = listOf(
        OvPowerAction(
            "reboot", "Khởi động lại", "Khởi động lại hệ thống bình thường",
            "Máy sẽ khởi động lại ngay lập tức.", Icons.Rounded.RestartAlt
        ),
        OvPowerAction(
            "softreboot", "Khởi động lại mềm", "Chỉ khởi động lại phần mềm, không tắt máy",
            "Khởi động lại phần mềm hệ thống (restart zygote), không tắt máy. Mọi ứng dụng đang chạy sẽ bị đóng.",
            Icons.Rounded.Bolt
        ),
        OvPowerAction(
            "bootloader", "Khởi động lại vào Bootloader", "Vào chế độ Fastboot gốc",
            "Máy sẽ vào chế độ fastboot/bootloader.", Icons.Rounded.DeveloperBoard
        ),
        OvPowerAction(
            "recovery", "Khởi động lại vào Recovery", "Vào chế độ Recovery",
            "Máy sẽ khởi động lại vào Recovery.", Icons.Rounded.Storage
        ),
        OvPowerAction(
            "edl", "Khởi động vào chế độ EDL", "Chế độ khẩn cấp Qualcomm 9008",
            "Máy sẽ vào chế độ EDL (9008): màn hình đen, chỉ dùng với PC/công cụ flash. Muốn thoát hãy giữ nút nguồn khoảng 20 giây. Chỉ dùng khi hiểu rõ việc mình làm.",
            Icons.Rounded.WarningAmber, bad = true
        )
    )
    var confirm by remember { mutableStateOf<OvPowerAction?>(null) }
    // Ruột nay sống qua lần đóng (luôn composed + show): giữ hành động
    // cuối cho sheet xác nhận trượt ra hết, và reset xác nhận ngay khi
    // bắt đầu đóng để mở lại luôn về menu, không kẹt màn xác nhận cũ.
    var lastConfirm by remember { mutableStateOf<OvPowerAction?>(null) }
    SideEffect { if (confirm != null) lastConfirm = confirm }
    LaunchedEffect(show) { if (!show) confirm = null }
    val pending = confirm ?: lastConfirm
    OvSheetShell(onDismiss, show = show && confirm == null) {
        OvSheetTitle("Menu nguồn")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item ->
                OvSheetRow(item.icon, item.name, item.desc, bad = item.bad) { confirm = item }
            }
        }
        OvSheetCloseButton(onDismiss)
    }

    if (pending != null) {
        // app.js đóng sheet Nguồn rồi mới mở xác nhận; Huỷ là đóng hẳn.
        // Cả hai sheet luôn composed, đổi cờ show qua lại.
        OvConfirmSheet(
            title = pending.name + "?",
            msg = pending.warn,
            okLabel = "Thực hiện",
            bad = true,
            onDismiss = onDismiss,
            show = show && confirm != null
        ) {
            onDismiss()
            ovToast(ctx, "Đang thực hiện…")
            actions.exec(ovTb("act " + pending.key)) { code, out, err ->
                val bad = code != 0 || Regex("^(ERR|LOI)", RegexOption.MULTILINE).containsMatchIn(out)
                val first = (out.ifBlank { err }).trim().split("\n").firstOrNull().orEmpty()
                addOverviewUiLog(
                    ctx,
                    "Nguồn: " + pending.name.replaceFirstChar { it.lowercase() } + " — " +
                        if (bad) "lỗi: " + first.ifBlank { "mã lỗi $code" }.take(90) else "thành công",
                    bad
                )
            }
        }
    }
}

// ---------- Cảnh báo chưa có root (#rootWarn) ----------

/**
 * Thẻ cảnh báo chưa có quyền root như index.html/app.js. [errorText] là
 * stderr của lệnh info (rỗng thì bỏ phần trong ngoặc). Bấm Thử lại gọi
 * [onRetry]; [retrying] khoá nút trong lúc đang đọc lại.
 */
@Composable
fun RootWarningCard(
    errorText: String,
    retrying: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(colors.cardRadius),
        color = colors.danger.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
        shadowElevation = 0.dp
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.WarningAmber, null, tint = colors.danger,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Chưa có quyền root", fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, color = colors.danger
                )
            }
            Spacer(Modifier.height(6.dp))
            val errPart = errorText.trim().take(120)
            Text(
                "Không chạy được lệnh với quyền root" +
                    (if (errPart.isNotEmpty()) " ($errPart)" else "") +
                    ". Các chức năng bên dưới sẽ không hoạt động cho đến khi cấp quyền.",
                fontSize = 13.sp, color = colors.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "1. Mở KernelSU Manager → tab Superuser → bật quyền cho OnePlus Ace3V.",
                fontSize = 13.sp, color = colors.textPrimary
            )
            Text(
                "2. Quay lại đây và bấm Thử lại.",
                fontSize = 13.sp, color = colors.textPrimary
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.height(48.dp).clip(RoundedCornerShape(99.dp))
                    .background(if (retrying) colors.primary.copy(alpha = 0.4f) else colors.primary)
                    .clickable(enabled = !retrying, role = Role.Button) { onRetry() }
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (retrying) {
                        com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (retrying) "Đang thử lại…" else "Thử lại",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimary
                    )
                }
            }
        }
    }
}

// ---------- Thẻ thiết bị + telemetry (#tele, renderInfo/actGroup/unplugTiles) ----------

private enum class OvTone { NONE, OK, WARN, BAD }

private data class OvTile(
    val label: String,
    val value: String = "",
    val unit: String = "",
    val tone: OvTone = OvTone.NONE,
    val wide: Boolean = false,
    val meterPct: Int? = null,
    val tag: String = "",
    val note: Boolean = false,
    val section: Boolean = false
)

private fun ovToneColor(tone: OvTone, colors: com.quicktoolbox.kt.guard.ui.theme.AquamorphicColors): Color =
    when (tone) {
        OvTone.OK -> colors.success
        OvTone.WARN -> colors.warning
        OvTone.BAD -> colors.danger
        OvTone.NONE -> colors.textPrimary
    }

@Composable
private fun OvTileBox(tile: OvTile, modifier: Modifier = Modifier) {
    val colors = AquamorphicTheme.colors
    if (tile.section) {
        Text(
            tile.label.uppercase(Locale.ROOT),
            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary,
            modifier = modifier.padding(start = 4.dp, top = 6.dp)
        )
        return
    }
    Box(
        modifier.heightIn(min = 50.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(colors.background)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            if (tile.note) {
                Text(tile.label, fontSize = 12.sp, color = colors.textSecondary)
            } else if (tile.meterPct != null || tile.tag.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tile.label, fontSize = 10.5.sp, color = colors.textSecondary,
                        modifier = Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tile.tag.isNotEmpty()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(99.dp))
                                .background(colors.primaryContainer)
                                .padding(horizontal = 9.dp, vertical = 1.dp)
                        ) {
                            Text(
                                tile.tag, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                                color = when (tile.tone) {
                                    OvTone.WARN -> colors.warning
                                    OvTone.BAD -> colors.danger
                                    else -> colors.onPrimaryContainer
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        tile.value, fontSize = 23.sp, fontWeight = FontWeight.Bold,
                        color = ovToneColor(tile.tone, colors)
                    )
                    if (tile.unit.isNotEmpty()) {
                        Spacer(Modifier.width(3.dp))
                        Text(
                            tile.unit, fontSize = 13.sp, color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
                if (tile.meterPct != null) {
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier.fillMaxWidth().height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(colors.secondarySurface)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(tile.meterPct.coerceIn(0, 100) / 100f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    when (tile.tone) {
                                        OvTone.OK -> colors.success
                                        OvTone.WARN -> colors.warning
                                        OvTone.BAD -> colors.danger
                                        OvTone.NONE -> colors.primary
                                    }
                                )
                        )
                    }
                }
            } else {
                Text(tile.label, fontSize = 10.5.sp, color = colors.textSecondary)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        tile.value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = ovToneColor(tile.tone, colors)
                    )
                    if (tile.unit.isNotEmpty()) {
                        Spacer(Modifier.width(3.dp))
                        Text(
                            tile.unit, fontSize = 11.sp, color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Lưới 2 cột của .tg .grid: ô wide/section/note chiếm cả hàng. */
@Composable
private fun OvTileGrid(tiles: List<OvTile>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var i = 0
        while (i < tiles.size) {
            val t = tiles[i]
            if (t.wide || t.note || t.section) {
                OvTileBox(t, Modifier.fillMaxWidth())
                i++
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OvTileBox(t, Modifier.weight(1f))
                    val next = tiles.getOrNull(i + 1)
                    if (next != null && !next.wide && !next.note && !next.section) {
                        OvTileBox(next, Modifier.weight(1f))
                        i += 2
                    } else {
                        Spacer(Modifier.weight(1f))
                        i++
                    }
                }
            }
        }
    }
}

@Composable
private fun OvTeleGroup(title: String, icon: ImageVector, tiles: List<OvTile>, guide: String? = null) {
    val colors = AquamorphicTheme.colors
    AquamorphicCard {
        Column {
            Row(
                Modifier.padding(start = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
                if (!guide.isNullOrBlank()) {
                    com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                        title = title, guide = guide,
                    )
                }
            }
            OvTileGrid(tiles)
        }
    }
}

private fun ovHas(info: Map<String, String>, key: String): Boolean =
    !info[key].isNullOrEmpty()

/** Thời gian hoạt động từ lần khởi động lại (up_s từ tb.sh info, tính cả ngủ sâu). */
private fun ovUptimeGuide(info: Map<String, String>): String? {
    val up = info["up_s"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
    val cal = Calendar.getInstance().apply {
        timeInMillis = System.currentTimeMillis() - (up * 1000).toLong()
    }
    val bootText = ovP2(cal.get(Calendar.HOUR_OF_DAY)) + ":" + ovP2(cal.get(Calendar.MINUTE)) +
        " · " + ovP2(cal.get(Calendar.DAY_OF_MONTH)) + "/" + ovP2(cal.get(Calendar.MONTH) + 1)
    return "Thời gian hoạt động từ lần khởi động lại: " + ovFmtDur(up) +
        " (khởi động lúc " + bootText + ")."
}

/** Thời gian rút sạc thật từ dữ liệu unplug + uptime, cho icon i cạnh tiêu đề. */
private fun ovUnplugGuide(info: Map<String, String>, unplug: Map<String, String>?): String {
    val uptime = ovUptimeGuide(info)
    fun withUptime(base: String): String = if (uptime == null) base else base + "\n\n" + uptime
    if (unplug == null) return withUptime("Đang đọc lịch sử pin…")
    val plugged = unplug["plugged"] == "1" || info["status"] == "Charging" || info["status"] == "Full"
    if (plugged) return withUptime("Máy đang cắm sạc. Rút sạc rồi bấm Làm mới để xem thời gian rút sạc.")
    val elapsed = unplug["elapsed"]?.toDoubleOrNull()
    val ts = unplug["unplug_ts"]?.toLongOrNull()?.times(1000)
        ?: elapsed?.let { System.currentTimeMillis() - (it * 1000).toLong() }
        ?: return withUptime("Chưa đọc được thời gian rút sạc từ lịch sử pin.")
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    val whenText = ovP2(cal.get(Calendar.HOUR_OF_DAY)) + ":" + ovP2(cal.get(Calendar.MINUTE)) +
        " · " + ovP2(cal.get(Calendar.DAY_OF_MONTH)) + "/" + ovP2(cal.get(Calendar.MONTH) + 1)
    val level = unplug["unplug_level"]?.toDoubleOrNull()
    val fallback = unplug["fallback"] == "1"
    return withUptime(buildString {
        append(if (fallback) "Chưa có lần rút sạc nào trong lịch sử pin, số liệu tính từ đầu bản ghi lúc " else "Rút sạc lúc ")
        append(whenText)
        if (level != null) append(", pin lúc rút " + ovNum(level) + "%")
        if (elapsed != null && elapsed > 0) append(", đã trôi qua " + ovFmtDur(elapsed))
        append(".")
    })
}

/** actGroup của app.js: Hoạt động từ lần rút sạc cuối. */
private fun ovActivityTiles(
    info: Map<String, String>,
    unplug: Map<String, String>?
): List<OvTile> {
    fun note(txt: String) = listOf(OvTile(txt, wide = true, note = true))
    if (unplug == null) return note("Đang đọc lịch sử pin…")
    val plugged = unplug["plugged"] == "1" || info["status"] == "Charging" || info["status"] == "Full"
    if (plugged) return note("Máy đang cắm sạc: chưa có số liệu. Rút sạc rồi bấm Làm mới để xem.")
    if (!unplug["err"].isNullOrEmpty() || !ovHas(unplug, "run_s") || !ovHas(unplug, "awake_s")) {
        return note(unplug["err"]?.takeIf { it.isNotEmpty() }
            ?: "Không đọc được lịch sử pin (định dạng log khác dự kiến).")
    }
    val run = maxOf(0.0, unplug["run_s"]?.toDoubleOrNull() ?: 0.0)
    val awake = minOf(run, maxOf(0.0, unplug["awake_s"]?.toDoubleOrNull() ?: 0.0))
    val deep = run - awake
    val deepPct = (deep * 100 / maxOf(1.0, run)).roundToInt()
    val screen = minOf(awake, maxOf(0.0, unplug["screen_s"]?.toDoubleOrNull() ?: 0.0))
    val screenPct = (screen * 100 / maxOf(1.0, run)).roundToInt()
    val tiles = mutableListOf(
        OvTile(
            "Màn hình sáng", ovFmtDur(screen), wide = true,
            meterPct = screenPct, tag = "$screenPct%"
        ),
        OvTile("Chạy dưới nền", ovFmtDur(maxOf(0.0, awake - screen))),
        OvTile("Ngủ sâu", ovFmtDur(deep), unit = "· $deepPct%")
    )
    if (unplug["fallback"] == "1") {
        val ts = unplug["unplug_ts"]?.toLongOrNull()?.times(1000)
            ?: (System.currentTimeMillis() - ((unplug["elapsed"]?.toDoubleOrNull() ?: 0.0) * 1000).toLong())
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        tiles.add(
            OvTile(
                "Chưa có lần rút sạc nào trong lịch sử pin, nên tính từ đầu bản ghi (" +
                    ovP2(cal.get(Calendar.HOUR_OF_DAY)) + ":" + ovP2(cal.get(Calendar.MINUTE)) +
                    " · " + ovP2(cal.get(Calendar.DAY_OF_MONTH)) + "/" +
                    ovP2(cal.get(Calendar.MONTH) + 1) +
                    "). Sau khi sạc rồi rút, số liệu sẽ tính từ lúc rút.",
                wide = true, note = true
            )
        )
    }
    return tiles
}

/** unplugTiles của app.js: mục Rút sạc trong thẻ Pin. */
private fun ovUnplugTiles(
    info: Map<String, String>,
    unplug: Map<String, String>?,
    level: Double?
): List<OvTile> {
    fun note(txt: String) = listOf(OvTile(txt, wide = true, note = true))
    if (unplug == null) return note("Đang đọc lịch sử pin…")
    val plugged = unplug["plugged"] == "1" || info["status"] == "Charging" || info["status"] == "Full"
    if (plugged) return note("Máy đang cắm sạc: chưa có số liệu rút. Rút sạc rồi bấm Làm mới để xem.")
    if (!unplug["err"].isNullOrEmpty() || !ovHas(unplug, "unplug_level") || !ovHas(unplug, "elapsed")) {
        return note(unplug["err"]?.takeIf { it.isNotEmpty() }
            ?: "Không đọc được lịch sử pin (định dạng log khác dự kiến).")
    }
    val unplugLevel = unplug["unplug_level"]?.toDoubleOrNull() ?: 0.0
    val elapsed = maxOf(0.0, unplug["elapsed"]?.toDoubleOrNull() ?: 0.0)
    val approx = unplug["approx"] == "1"
    val ts = unplug["unplug_ts"]?.toLongOrNull()?.times(1000)
        ?: (System.currentTimeMillis() - (elapsed * 1000).toLong())
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    val pre = if (approx) "~" else ""
    val whenText = pre + ovP2(cal.get(Calendar.HOUR_OF_DAY)) + ":" + ovP2(cal.get(Calendar.MINUTE)) +
        " · " + ovP2(cal.get(Calendar.DAY_OF_MONTH)) + "/" + ovP2(cal.get(Calendar.MONTH) + 1)
    val used = level?.let { unplugLevel - it }
    val usedTone = when {
        used == null || used < 0 -> OvTone.NONE
        used >= 60 -> OvTone.BAD
        used >= 35 -> OvTone.WARN
        else -> OvTone.NONE
    }
    val fallback = unplug["fallback"] == "1"
    val out = mutableListOf(
        OvTile(if (fallback) "Pin đầu bản ghi" else "Pin lúc rút", ovNum(unplugLevel), unit = "%"),
        OvTile(if (fallback) "Bản ghi từ" else "Thời điểm rút", whenText),
        OvTile(
            "Đã dùng",
            if (used == null || used < 0) "N/A" else ovNum(used),
            unit = if (used == null || used < 0) "" else "%",
            tone = usedTone
        ),
        OvTile("Đã trôi qua", pre + ovFmtDur(elapsed))
    )
    if (fallback) {
        out.add(
            OvTile(
                "Chưa có lần rút sạc nào trong lịch sử pin của hệ thống, nên tính từ mốc đầu bản ghi. Sau khi sạc rồi rút, số liệu sẽ tính từ lúc rút.",
                wide = true, note = true
            )
        )
    }
    // Tốc độ hao pin hai loại (Nguyễn chốt 2026-12-20): theo thời gian màn
    // sáng, và theo thời gian sử dụng gồm cả chạy nền (thời gian thức).
    val screenH = maxOf(0.0, unplug["screen_s"]?.toDoubleOrNull() ?: 0.0) / 3600
    val awakeH = maxOf(0.0, unplug["awake_s"]?.toDoubleOrNull() ?: 0.0) / 3600
    if (used != null && used > 0 && screenH >= 0.17) {
        out.add(
            OvTile(
                "Tốc độ hao · màn sáng",
                "~" + String.format(Locale.US, "%.1f", used / screenH),
                unit = "%/giờ"
            )
        )
    }
    if (used != null && used > 0 && awakeH >= 0.17) {
        out.add(
            OvTile(
                "Tốc độ hao · gồm nền",
                "~" + String.format(Locale.US, "%.1f", used / awakeH),
                unit = "%/giờ"
            )
        )
    }
    return out
}

private val OV_MODEL_NAMES = mapOf(
    "PJF110" to "OnePlus Ace 3V",
    "PJF110_11_A" to "OnePlus Ace 3V"
)

/** devName của app.js: market name bỏ hãng rồi thêm OnePlus đúng một lần. */
private fun ovDeviceName(info: Map<String, String>): String {
    val market = info["mname"]?.trim().orEmpty()
    val model = info["model"]?.trim().orEmpty()
    if (market.isNotEmpty()) {
        val core = market.replace(
            Regex("^(oneplus|一加|oppo|realme)\\s*", RegexOption.IGNORE_CASE), ""
        ).trim()
        return if (core.isNotEmpty()) "OnePlus $core" else market
    }
    return OV_MODEL_NAMES[model.uppercase(Locale.ROOT)]
        ?: if (model.isNotEmpty()) {
            "OnePlus " + model.replace(Regex("^OnePlus\\s*", RegexOption.IGNORE_CASE), "")
        } else "OnePlus Ace 3V"
}

@Composable
private fun OvDeviceHero(info: Map<String, String>, infoLoaded: Boolean) {
    val colors = AquamorphicTheme.colors
    // v1.4.3 (Nguyễn chốt): bỏ lớp nền phủ màu nổi bật xanh, nền xám
    // trung tính như các thẻ khác. v1.4.4: icon điện thoại di động
    // (smartphone, chép material-icons Apache-2.0 vào guard/ui/icons vì
    // COUI icons 2.3.0 chỉ có Phone ống nghe), dòng mã bản dựng căn
    // thẳng lề hai dòng trên, không viên nền thụt lề.
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(colors.cardRadius),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 0.dp
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                    .background(colors.secondarySurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Smartphone, null, tint = colors.textPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (infoLoaded) ovDeviceName(info) else "OnePlus Ace 3V",
                    fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (infoLoaded) {
                        "Android " + (info["android"]?.takeIf { it.isNotEmpty() } ?: "N/A") + " · ColorOS 17"
                    } else "ColorOS 17 · KernelSU",
                    fontSize = 13.sp, color = colors.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (infoLoaded) info["build"]?.takeIf { it.isNotEmpty() } ?: "—" else "—",
                    fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    color = colors.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OvTelemetry(info: Map<String, String>, unplug: Map<String, String>?) {
    val level = if (ovHas(info, "level")) info["level"]?.toDoubleOrNull() else null
    val currentMa = if (ovHas(info, "cur_ma")) info["cur_ma"]?.toDoubleOrNull() else null
    val statusMap = mapOf(
        "Charging" to "Đang sạc",
        "Discharging" to "Đang xả",
        "Full" to "Đã đầy",
        "Not charging" to "Không sạc"
    )
    val levelTone = when {
        level == null -> OvTone.NONE
        level <= 15 -> OvTone.BAD
        level <= 30 -> OvTone.WARN
        else -> OvTone.NONE
    }
    val voltMv = info["volt_mv"]?.toDoubleOrNull()
    val pinTiles = mutableListOf<OvTile>()
    pinTiles.add(OvTile("Rút sạc", wide = true, section = true))
    pinTiles.addAll(ovUnplugTiles(info, unplug, level))
    pinTiles.add(OvTile("Hiện tại", wide = true, section = true))
    pinTiles.add(
        OvTile(
            "Mức pin",
            if (level == null) "N/A" else ovNum(level),
            unit = if (level == null) "" else "%",
            tone = levelTone, wide = true,
            meterPct = level?.roundToInt(),
            tag = info["status"]?.takeIf { it.isNotEmpty() }
                ?.let { statusMap[it] ?: it }.orEmpty()
        )
    )
    pinTiles.add(
        OvTile(
            "Sức khỏe pin",
            info["health"]?.takeIf { it.isNotEmpty() } ?: "N/A",
            unit = if (info["health"].isNullOrEmpty()) "" else "%"
        )
    )
    pinTiles.add(
        OvTile(
            "Chu kỳ sạc",
            if (ovHas(info, "cycle")) info["cycle"].orEmpty() else "N/A",
            unit = if (ovHas(info, "cycle")) "lần" else ""
        )
    )
    pinTiles.add(
        OvTile(
            "Nhiệt độ",
            if (ovHas(info, "temp_c")) info["temp_c"].orEmpty() else "N/A",
            unit = if (ovHas(info, "temp_c")) "°C" else ""
        )
    )
    pinTiles.add(
        OvTile(
            "Điện áp",
            if (voltMv != null && voltMv != 0.0) {
                String.format(Locale.US, "%.3f", voltMv / 1000)
            } else "N/A",
            unit = if (voltMv != null && voltMv != 0.0) "V" else ""
        )
    )
    pinTiles.add(
        OvTile(
            when {
                currentMa == null -> "Dòng điện"
                currentMa > 0 -> "Dòng sạc"
                currentMa < 0 -> "Dòng xả"
                else -> "Dòng điện"
            },
            if (currentMa == null) "N/A" else ovNum(kotlin.math.abs(currentMa)),
            unit = if (currentMa == null) "" else "mA"
        )
    )
    pinTiles.add(
        OvTile(
            "Công suất",
            info["power_w"]?.takeIf { it.isNotEmpty() }?.let { "~$it" } ?: "N/A",
            unit = if (info["power_w"].isNullOrEmpty()) "" else "W"
        )
    )

    val storTotal = info["stor_total"]?.toLongOrNull() ?: 0L
    val storFree = info["stor_free"]?.toLongOrNull() ?: 0L
    val storUsedPct = if (storTotal > 0) {
        ((storTotal - storFree) * 100.0 / storTotal).roundToInt()
    } else null
    val deviceTiles = listOf(
        OvTile(
            "Bộ nhớ trong",
            if (storTotal > 0) ovFmtMB(storFree) else "N/A",
            unit = if (storTotal > 0) "trống / " + ovFmtMB(storTotal) else "",
            tone = when {
                storUsedPct == null -> OvTone.NONE
                storUsedPct >= 90 -> OvTone.BAD
                storUsedPct >= 75 -> OvTone.WARN
                else -> OvTone.NONE
            },
            wide = true,
            meterPct = storUsedPct,
            tag = if (storTotal > 0) "Đã dùng $storUsedPct%" else ""
        ),
        OvTile(
            "Bootloader",
            when (info["bl"]) {
                "unlocked" -> "Đã mở khóa"
                "locked" -> "Đã khóa"
                else -> "Không xác định"
            },
            tone = when (info["bl"]) {
                "unlocked" -> OvTone.WARN
                "locked" -> OvTone.OK
                else -> OvTone.NONE
            }
        ),
        OvTile(
            "Verified boot",
            info["bl_vb"]?.takeIf { it.isNotEmpty() } ?: "N/A",
            tone = when (info["bl_vb"]) {
                "green" -> OvTone.OK
                "red" -> OvTone.BAD
                null, "" -> OvTone.NONE
                else -> OvTone.WARN
            }
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OvTeleGroup("Hoạt động từ lần rút sạc cuối", Icons.Rounded.Refresh, ovActivityTiles(info, unplug), guide = ovUnplugGuide(info, unplug))
        OvTeleGroup("Pin", Icons.Rounded.Bolt, pinTiles)
        OvTeleGroup("Thiết bị & lưu trữ", Icons.Rounded.Storage, deviceTiles)
    }
}

// ---------- Nhật ký hoạt động (#logCard) ----------

/**
 * Thẻ Nhật ký hoạt động: lọc Tất cả / Ứng dụng / Chặn mạng / Backup root /
 * Sao lưu app, sao chép theo bộ lọc, xoá theo bộ lọc (có xác nhận; xoá
 * log hệ thống bằng `tb.sh logs clear [fw|bk|ab]`). Chỉ hiện hoạt động
 * quan trọng: dòng trong app qua [ActivityLog], ba log hệ thống đọc bằng
 * `tb.sh logs` rồi lọc/Việt hoá/gộp dòng lặp; hiện tối đa
 * [ActivityLog.MAX_ROWS] dòng cuối. Sao chép/xoá chính nhật ký không tự
 * ghi thêm dòng. [uiLogTick] tăng để đọc lại sau khi nơi khác ghi thêm.
 * Bấm nhãn nguồn của một dòng: lọc theo nguồn đó + [onOpenTab]("home").
 */
@Composable
fun ActivityLogCard(
    actions: NativeActions,
    refreshKey: Int = 0,
    filterRequest: String? = null,
    filterTick: Int = 0,
    uiLogTick: Int = 0,
    onOpenTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("all") }
    var uiLogs by remember { mutableStateOf<List<OvLogRow>>(emptyList()) }
    var sysLogs by remember { mutableStateOf<List<OvLogRow>>(emptyList()) }
    var showClear by remember { mutableStateOf(false) }

    fun loadSysLogs() {
        actions.exec(ovTb("logs")) { code, out, _ ->
            if (code != 0) {
                ovToast(ctx, "Không đọc được log hệ thống")
                return@exec
            }
            val re = Regex("^(\\d{4})-(\\d\\d)-(\\d\\d) (\\d\\d):(\\d\\d):(\\d\\d)\\|(fw|bk|ab)\\|(.*)$")
            val rows = mutableListOf<OvLogRow>()
            out.split("\n").forEach { line ->
                val m = re.find(line) ?: return@forEach
                val g = m.groupValues
                // Chỉ giữ sự kiện quan trọng, đổi sang tiếng Việt gọn.
                val norm = ActivityLog.normalizeSystemLine(g[7], g[8]) ?: return@forEach
                val cal = Calendar.getInstance()
                cal.set(
                    g[1].toInt(), g[2].toInt() - 1, g[3].toInt(),
                    g[4].toInt(), g[5].toInt(), g[6].toInt()
                )
                cal.set(Calendar.MILLISECOND, 0)
                val row = OvLogRow(
                    d = cal.timeInMillis,
                    t = g[4] + ":" + g[5] + ":" + g[6],
                    src = g[7],
                    msg = norm.message,
                    err = norm.error
                )
                // Gộp dòng giống hệt liên tiếp trong 10 phút thành ×N.
                val last = rows.lastOrNull()
                if (last != null && last.src == row.src && last.msg == row.msg &&
                    last.err == row.err && row.d - last.d in 0..ActivityLog.MERGE_WINDOW_MS
                ) {
                    rows[rows.lastIndex] = last.copy(d = row.d, t = row.t, count = last.count + 1)
                } else {
                    rows.add(row)
                }
            }
            sysLogs = rows.takeLast(ActivityLog.MAX_ROWS)
        }
    }

    LaunchedEffect(refreshKey, filterTick) {
        if (filterRequest != null && (filterRequest == "all" || OV_LOG_SRC.containsKey(filterRequest))) {
            filter = filterRequest
        }
        uiLogs = ovReadUiLogs(ctx)
        loadSysLogs()
    }
    LaunchedEffect(uiLogTick) {
        if (uiLogTick != 0) uiLogs = ovReadUiLogs(ctx)
    }

    val allRows = (uiLogs + sysLogs).sortedBy { it.d }
    val filtered = allRows.filter { filter == "all" || it.src == filter }
    val shown = filtered.takeLast(ActivityLog.MAX_ROWS)

    fun copyLog() {
        // Sao chép đúng phần đang hiện (đã lọc, có trần số dòng);
        // không tự ghi dòng "đã sao chép" vào nhật ký.
        val text = shown.joinToString("\n") { row ->
            ovLogTime(row.d, row.t) + " [" + (OV_LOG_SRC[row.src] ?: row.src) + "] " + row.displayMsg
        }
        if (text.isEmpty()) {
            ovToast(ctx, "Nhật ký trống")
            return
        }
        val ok = runCatching {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("log", text))
        }.isSuccess
        ovToast(ctx, if (ok) "Đã sao chép nhật ký" else "Không sao chép được")
    }

    fun clearLog() {
        val src = filter
        val all = src == "all"
        // Xoá dòng lưu trong app đúng nguồn đang lọc (kể cả dòng fw/bk/ab
        // do app ghi), rồi làm rỗng file log hệ thống tương ứng. Không tự
        // ghi dòng "đã xoá" — xoá xong nhật ký phải trống thật.
        ovClearUiLogs(ctx, if (all) null else src)
        uiLogs = ovReadUiLogs(ctx)
        sysLogs = if (all) emptyList() else sysLogs.filter { it.src != src }
        if (all || src != "ui") {
            actions.exec(ovTb("logs clear" + if (all) "" else " $src")) { code, out, _ ->
                val bad = code != 0 || Regex("^(ERR|LOI)", RegexOption.MULTILINE).containsMatchIn(out)
                ovToast(ctx, if (bad) "Không xoá được log hệ thống" else "Đã xoá nhật ký")
                if (!bad) loadSysLogs()
            }
        } else {
            ovToast(ctx, "Đã xoá nhật ký")
        }
    }

    AquamorphicCard(modifier) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Nhật ký hoạt động", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { copyLog() }) {
                    Icon(
                        Icons.Rounded.ContentCopy, "Sao chép log",
                        tint = colors.textPrimary, modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { showClear = true }) {
                    Icon(
                        Icons.Rounded.DeleteOutline, "Xoá log",
                        tint = colors.textPrimary, modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val options = listOf("all" to "Tất cả") + OV_LOG_SRC.entries.map { it.key to it.value }
                options.forEach { (key, label) ->
                    AppChoiceChip(label = label, selected = filter == key) { filter = key }
                }
            }
            Spacer(Modifier.height(8.dp))
            val logScroll = rememberScrollState()
            LaunchedEffect(shown.size, filter) { logScroll.scrollTo(logScroll.maxValue) }
            Column(
                Modifier.fillMaxWidth().height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.terminalBg)
                    .verticalScroll(logScroll)
                    .padding(12.dp)
            ) {
                if (shown.isEmpty()) {
                    Text(
                        if (filter == "all") "Chưa có hoạt động nào"
                        else "Chưa có dòng log nào của mục này",
                        fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        color = Color(0xFF8A8F99)
                    )
                }
                shown.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            ovLogTime(row.d, row.t),
                            fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                            color = Color(0xFF8A8F99), maxLines = 1
                        )
                        Box(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.1f))
                                .clickable(role = Role.Button) {
                                    filter = row.src
                                    onOpenTab("home")
                                }
                                .semantics {
                                    contentDescription =
                                        "Lọc nhật ký theo " + (OV_LOG_SRC[row.src] ?: row.src)
                                }
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                OV_LOG_SRC[row.src] ?: row.src,
                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = when (row.src) {
                                    "fw" -> Color(0xFF8FC7FF)
                                    "bk" -> Color(0xFFF2C46D)
                                    "ab" -> Color(0xFFC9A7FF)
                                    "ui" -> Color(0xFF7FD9A0)
                                    else -> Color(0xFFCFD3DA)
                                },
                                maxLines = 1
                            )
                        }
                        Text(
                            row.displayMsg,
                            fontSize = 12.sp, lineHeight = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (row.err) Color(0xFFFF9A8F) else Color(0xFF7FD9A0),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    // Luôn composed + cờ show như các sheet khác (không compose mới
    // mỗi lần mở); tiêu đề/nội dung theo bộ lọc hiện tại.
    run {
        val all = filter == "all"
        val name = OV_LOG_SRC[filter].orEmpty()
        OvConfirmSheet(
            title = if (all) "Xoá nhật ký?" else "Xoá nhật ký \"$name\"?",
            msg = when {
                all -> "Xoá nhật ký hoạt động của app và làm rỗng log hệ thống của module (chặn mạng, backup module root, sao lưu ứng dụng)."
                filter == "ui" -> "Chỉ xoá nhật ký hoạt động của app (mục \"$name\"). Các mục khác giữ nguyên."
                else -> "Chỉ làm rỗng log \"$name\" của module. Các mục khác giữ nguyên."
            },
            okLabel = "Xoá",
            bad = true,
            onDismiss = { showClear = false },
            show = showClear
        ) {
            showClear = false
            clearLog()
        }
    }

}

// ---------- Phần Tổng quan còn lại (hero + tele + homeGroups + log) ----------

/**
 * Toàn bộ phần Tổng quan còn lại dưới tìm kiếm/Yêu thích: cảnh báo root
 * (khi chưa có quyền, nút Thử lại đọc lại và toast "Vẫn chưa có quyền
 * root" nếu vẫn chưa có), thẻ thiết bị, telemetry, dòng cập nhật
 * (#teleNote), nhóm Màn hình (Giữ màn hình luôn sáng, #homeGroups) và
 * Nhật ký hoạt động.
 *
 * Đọc `tb.sh info` rồi `tb.sh unplug` (như loadInfo/loadUnplug), `tb.sh
 * state` cho công tắc keepon, khi mở và mỗi lần [refreshKey] đổi.
 * [onRootStatus] nhận null khi đang đọc, true/false sau khi có info.
 * [logFilterRequest]/[logFilterTick] và [onOpenTab] xem ghi chú đầu file.
 */
@Composable
fun OverviewSection(
    actions: NativeActions,
    refreshKey: Int = 0,
    logFilterRequest: String? = null,
    logFilterTick: Int = 0,
    onRootStatus: (Boolean?) -> Unit = {},
    onOpenTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var infoLoaded by remember { mutableStateOf(false) }
    var rootError by remember { mutableStateOf("") }
    var unplug by remember { mutableStateOf<Map<String, String>?>(null) }
    var state by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var stateLoaded by remember { mutableStateOf(false) }
    var teleNote by remember { mutableStateOf("Đang đọc…") }
    var retrying by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    var uiLogTick by remember { mutableStateOf(0) }
    var keeponBusy by remember { mutableStateOf(false) }

    val rooted: Boolean? = if (!infoLoaded) null else info["root"] == "0"
    LaunchedEffect(rooted) { onRootStatus(rooted) }

    var lastUnplugAt by remember { mutableStateOf(0L) }

    fun loadAll(fromRetry: Boolean) {
        // Một tiến trình root cho info + keepon (lệnh overview), bỏ
        // tb.sh state thừa (settings/launcher/DNS/du backup) và bỏ
        // chờ info xong mới đọc unplug: unplug chạy song song, cache
        // 45 giây vì lịch sử pin đổi chậm (v1.5.1, Tổng quan làm mới
        // quá lâu).
        actions.exec(ovTb("overview")) { _, out, err ->
            val parsed = ovKv(out)
            info = parsed
            infoLoaded = true
            state = parsed
            stateLoaded = true
            rootError = err
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            teleNote = "Cập nhật " + time + when {
                !parsed["health_src"].isNullOrEmpty() ->
                    " · nguồn sức khỏe: " + parsed["health_src"]
                !parsed["health_bad"].isNullOrEmpty() ->
                    " · máy chỉ báo 100% dù đã sạc nhiều chu kỳ, không đáng tin nên không hiển thị"
                else -> " · không tìm thấy node sức khỏe pin"
            }
            if (fromRetry) {
                retrying = false
                if (parsed["root"] != "0") ovToast(ctx, "Vẫn chưa có quyền root")
            }
        }
        val now = System.currentTimeMillis()
        if (unplug == null || now - lastUnplugAt > 45_000L) {
            lastUnplugAt = now
            actions.exec(ovTb("unplug")) { _, uOut, uErr ->
                val k = ovKv(uOut)
                unplug = if (k.containsKey("plugged") || !k["err"].isNullOrEmpty()) k
                else mapOf(
                    "err" to "Không chạy được lệnh đọc lịch sử pin" +
                        if (uErr.isNotBlank()) " (" + uErr.trim().take(80) + ")" else ""
                )
            }
        }
    }

    LaunchedEffect(refreshKey, reloadTick) {
        loadAll(fromRetry = reloadTick > 0 && retrying)
    }
    // Thử lại root: callback exec không về (lệnh treo) thì tự tắt
    // trạng thái đang thử sau 15 giây, không kẹt nút.
    LaunchedEffect(retrying) {
        if (retrying) {
            kotlinx.coroutines.delay(15_000L)
            retrying = false
        }
    }

    fun toggleKeepon(on: Boolean) {
        state = state + ("keepon" to if (on) "1" else "0")
        keeponBusy = true
        actions.exec(ovTb("set keepon " + if (on) "1" else "0")) { code, out, err ->
            val bad = code != 0 || Regex("^(ERR|LOI)", RegexOption.MULTILINE).containsMatchIn(out)
            val first = (out.ifBlank { err }).trim().split("\n").firstOrNull().orEmpty()
            addOverviewUiLog(
                ctx,
                (if (on) "Bật " else "Tắt ") + "Giữ màn hình luôn sáng — " +
                    if (bad) "lỗi: " + first.ifBlank { "errno $code" }.take(90) else "thành công",
                bad
            )
            uiLogTick++
            if (code != 0) ovToast(ctx, "Lỗi: " + (out.ifBlank { err }).trim())
            keeponBusy = false
            loadAll(fromRetry = false)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (infoLoaded && rooted == false) {
            RootWarningCard(
                errorText = rootError,
                retrying = retrying,
                onRetry = {
                    retrying = true
                    reloadTick++
                }
            )
        }
        OvDeviceHero(info, infoLoaded)
        if (infoLoaded) {
            OvTelemetry(info, unplug)
        }
        Text(
            teleNote, fontSize = 11.5.sp, color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        )
        Text(
            "Màn hình", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = colors.primary,
            modifier = Modifier.padding(start = 8.dp, top = 6.dp)
        )
        AquamorphicCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Giữ màn hình luôn sáng", fontSize = 16.sp,
                            fontWeight = FontWeight.Medium, color = colors.textPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        val on = state["keepon"] == "1"
                        Box(
                            Modifier.clip(RoundedCornerShape(99.dp))
                                .background(if (on) colors.primaryContainer else colors.secondarySurface)
                                .padding(horizontal = 8.dp, vertical = 1.dp)
                        ) {
                            Text(
                                if (state.isEmpty()) "—" else if (on) "Bật" else "Tắt",
                                fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                color = if (on) colors.onPrimaryContainer else colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        if (!stateLoaded) "Đang đọc trạng thái…"
                        else if (state["keepon"] == "1") "Đang bật"
                        else "Đang tắt",
                        fontSize = 12.5.sp, lineHeight = 17.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                    title = "Giữ màn hình luôn sáng",
                    guide = "Đang bật: thời gian chờ tắt màn hình là vô hạn, luôn sáng khi cắm sạc. " +
                        "Đang tắt: bật để màn hình không tự tắt (kể cả khi không cắm sạc). " +
                        "Giá trị cũ được lưu để khôi phục khi tắt.",
                )
                Spacer(Modifier.width(14.dp))
                AppSwitch(
                    checked = state["keepon"] == "1",
                    onCheckedChange = { toggleKeepon(it) },
                    enabled = stateLoaded && !keeponBusy
                )
            }
        }
        ActivityLogCard(
            actions = actions,
            refreshKey = refreshKey * 31 + reloadTick,
            filterRequest = logFilterRequest,
            filterTick = logFilterTick,
            uiLogTick = uiLogTick,
            onOpenTab = onOpenTab
        )
    }
}
