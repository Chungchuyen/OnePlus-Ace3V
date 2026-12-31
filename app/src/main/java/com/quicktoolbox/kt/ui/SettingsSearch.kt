package com.quicktoolbox.kt.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Close
import com.quicktoolbox.kt.guard.ui.components.AppSegmentedRow
import net.rainview.colortweaks.ui.screens.CompanionManagerScreen
import com.quicktoolbox.kt.guard.ui.components.AppDialog
import com.quicktoolbox.kt.guard.ui.components.AppTextField
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Surface
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import io.github.suqi8.coui.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.BackupCrypto
import com.quicktoolbox.kt.AppHealth
import com.quicktoolbox.kt.ConfigBackup
import com.quicktoolbox.kt.DiagnosticsExporter
import com.quicktoolbox.kt.RootShell
import com.quicktoolbox.kt.ScriptInstaller
import com.quicktoolbox.kt.UiPrefs
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.theme.COUITheme
import java.io.File
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.theme.SharedCouiThemeBridge

/**
 * Tab Cài đặt + tìm kiếm toàn app + Yêu thích/Gần đây, chuyển native Compose
 * từ webroot (app.js/index.html) của ColorOS Plus v2.6.9.
 *
 * Ba khối dùng độc lập, khung app chính tự ghép:
 *  - [GlobalSearchSection]: ô tìm + kết quả (tối đa 12, chấm điểm/không dấu
 *    như webroot), ghim sao, switch/select điều khiển trực tiếp.
 *  - [FavoritesRecentsCard]: thẻ Yêu thích (ghim tối đa 12) hoặc Gần đây
 *    (tối đa 6) ở Tổng quan; dùng chung [FavoritesRecentsState] với ô tìm
 *    để ghim/bỏ ghim thấy ngay ở cả hai nơi.
 *  - [SettingsScreen]: Cài đặt đầy đủ (chủ đề/kiểu/màu nút nổi bật + bộ chọn
 *    ngôn ngữ, xuất/nhập cấu
 *    hình + khôi phục sao lưu gần nhất, kiểm tra sức khỏe + dọn cache lời).
 *
 * Đích mở của kết quả tìm kiếm: module (Guard/Fluid/FCMfix/Coogle/ColorTweaks
 * đúng route) tự mở trong file này như Bridge.open*Route; các đích thuộc
 * app chính (tab/fw/ab/mr/backup/dl/premium/log/settings/power) đi qua
 * [SearchNavCallbacks] vì màn đó do khung app chính sở hữu. ab/mr nay mở
 * đúng phần của mục Sao lưu và khôi phục trong Premium, dl mở tab Tải
 * xuống chính (không còn qua ColorTweaks).
 *
 * Lưu trữ giữ nguyên khoá cũ: qt_ui_shared qua [UiPrefs] (theme/style/lang
 * + favorites/recents, đi kèm xuất/nhập cấu hình), file
 * ui_* được đồng bộ bằng [UiPrefs.syncWithRootFiles] sau mỗi lần đổi giao
 * diện. Không chạy nền: mọi lệnh root/binder chỉ chạy khi người dùng thao tác.
 */

/** Một mục trong chỉ mục tìm kiếm toàn app; [action]/[arg]/[tab] như webroot. */
data class SearchItem(
    val title: String,
    val module: String,
    val desc: String,
    val keywords: String,
    val action: String,
    val arg: String,
    val tab: String = ""
)

/** Chỉ mục tìm kiếm toàn app + chấm điểm không dấu, chép nguyên webroot. */
object GlobalSearchIndex {
    // Mục: nền SEARCH_INDEX của webroot + tính năng mới của OnePlus Ace3V.
    val items: List<SearchItem> = listOf(
        SearchItem("Giữ màn hình luôn sáng", "Tổng quan", "Không tự tắt màn hình, kể cả khi không cắm sạc", "keep screen on awake timeout man hinh sang", "tab", "home", ""),
        SearchItem("Nhật ký hoạt động", "Tổng quan", "Log ứng dụng, chặn mạng, backup module và sao lưu app", "log history nhat ky hoat dong", "log", "all", ""),
        SearchItem("Thông tin thiết bị và pin", "Tổng quan", "Model, ColorOS, KernelSU, pin và hoạt động từ lần rút sạc", "device battery pin thong tin may rut sac", "tab", "home", ""),
        SearchItem("Cài đặt giao diện", "OnePlus Ace3V", "Chủ đề sáng/tối/AMOLED và kiểu tối COUI", "settings theme dark amoled cai dat giao dien", "settings", "", ""),
        SearchItem("Xuất và nhập cấu hình", "OnePlus Ace3V", "Sao lưu và khôi phục cài đặt toàn bộ app bằng file mã hoá mật khẩu (file JSON cũ vẫn nhập được)", "export import backup restore config settings xuat nhap cau hinh sao luu khoi phuc", "settings", "", ""),
        SearchItem("Yêu thích và gần đây", "Tổng quan", "Tính năng đã ghim và mở gần đây trong tìm kiếm tính năng", "favorites recent pinned yeu thich gan day ghim", "tab", "home", ""),
        SearchItem("Kiểm tra sức khỏe app", "OnePlus Ace3V", "Kiểm tra root, LSPosed, phạm vi, Video Engine, nguồn lời và cache lời", "health check root lsposed scope video engine lyric cache kiem tra suc khoe don cache loi", "settings", "", ""),
        SearchItem("Menu nguồn", "OnePlus Ace3V", "Khởi động lại, Recovery, Bootloader/fastboot và EDL", "power reboot recovery bootloader fastboot edl nguon khoi dong lai", "power", "", ""),
        SearchItem("Bật/tắt DNS riêng tư nhanh", "Ô cài đặt nhanh", "Ô nhanh bật/tắt Private DNS, nhớ chế độ cũ", "dns tile private dns o cai dat nhanh", "tab", "net", ""),
        SearchItem("Bảo trì", "ColorTweaks", "Dọn cache, tối ưu ART và bg-dexopt-job", "maintenance bao tri don cache dexopt", "ct", "maintenance", ""),
        SearchItem("Ẩn thanh trạng thái", "ColorTweaks", "Ẩn thanh trạng thái theo từng app, giảm lưu ảnh OLED", "status bar hider an thanh trang thai oled", "ct", "statusbarhider", ""),
        SearchItem("Companion đi kèm", "Cài đặt", "Cài hoặc xoá tất cả companion: Video Engine và 3 module KernelSU Boot Helper, Coogle Companion, chặn quảng cáo", "companion di kem quan ly cai xoa tat ca video engine zygisk", "settings", "companions", ""),
        SearchItem("Chặn quảng cáo trong app", "ColorTweaks", "Chặn SDK quảng cáo không đổi DNS, giữ miễn phí YouTube", "adblock chan quang cao reminminguard dns", "ct", "adblock", ""),
        SearchItem("Ẩn luôn thanh điều hướng", "ColorTweaks · Ẩn thanh trạng thái", "Ẩn cả thanh điều hướng ở các app đã chọn, vuốt mép dưới để hiện tạm", "hide navigation bar gesture an thanh dieu huong vuot mep duoi", "ct", "statusbarhider", ""),
        SearchItem("Tràn viền qua camera", "ColorTweaks · Ẩn thanh trạng thái", "Nội dung app tràn vào vùng camera đục lỗ khi ẩn thanh trạng thái", "edge to edge cutout camera tran vien qua camera duc lo", "ct", "statusbarhider", ""),
        SearchItem("Tự ẩn lại thanh trạng thái", "ColorTweaks · Ẩn thanh trạng thái", "Chỉnh số giây trước khi thanh trạng thái tự ẩn lại sau khi vuốt hiện", "auto hide delay seconds tu an lai sau giay", "ct", "statusbarhider", ""),
        SearchItem("Chọn ứng dụng ẩn thanh trạng thái", "ColorTweaks · Ẩn thanh trạng thái", "Chọn từng app áp dụng ẩn thanh trạng thái và thanh điều hướng", "choose apps status bar hider chon ung dung an thanh trang thai", "ct", "statusbarhider", ""),
        SearchItem("Chế độ chặn quảng cáo", "ColorTweaks · Chặn quảng cáo", "Danh sách đen, danh sách trắng hoặc tự động chặn mọi app", "adblock mode blacklist whitelist auto che do chan quang cao danh sach den trang tu dong", "ct", "adblock", ""),
        SearchItem("Lọc URL WebView chặn quảng cáo", "ColorTweaks · Chặn quảng cáo", "Chặn thêm URL quảng cáo trong WebView của từng app đã chọn", "url filter webview loc url quang cao", "ct", "adblock", ""),
        SearchItem("Chọn ứng dụng chặn quảng cáo", "ColorTweaks · Chặn quảng cáo", "Chọn từng app bị chặn SDK quảng cáo và xem số quảng cáo đã chặn", "choose apps adblock chon ung dung chan quang cao thong ke", "ct", "adblock", ""),
        SearchItem("Áp dụng ngay chặn quảng cáo", "ColorTweaks · Chặn quảng cáo", "Buộc dừng các app đã chọn để lần mở sau dùng cấu hình chặn mới", "apply force stop adblock ap dung ngay buoc dung app", "ct", "adblock", ""),
        SearchItem("Cài / cập nhật tất cả companion", "Cài đặt · Companion đi kèm", "Cài lõi chặn quảng cáo qua root rồi chọn file Video Engine", "install update all companion cai cap nhat tat ca video engine zygisk", "settings", "companions", ""),
        SearchItem("Xoá tất cả companion", "Cài đặt · Companion đi kèm", "Gỡ Video Engine và đánh dấu xoá lõi chặn quảng cáo", "remove delete all companion xoa tat ca go video engine zygisk", "settings", "companions", ""),
        SearchItem("Xoá Video Engine", "Cài đặt · Companion đi kèm", "Gỡ companion tải video khỏi máy", "uninstall remove delete video engine xoa go companion tai video", "settings", "companions", ""),
        SearchItem("Cài / cập nhật lõi chặn quảng cáo Zygisk", "Cài đặt · Companion đi kèm", "App tự đóng gói và cài lõi chặn quảng cáo thành module root", "install update zygisk adblock backend cai cap nhat loi chan quang cao root", "settings", "companions", ""),
        SearchItem("Xoá lõi chặn quảng cáo", "Cài đặt · Companion đi kèm", "Đánh dấu xoá module root chặn quảng cáo, khởi động lại để gỡ hẳn", "remove delete zygisk adblock backend xoa loi chan quang cao", "settings", "companions", ""),
        SearchItem("Kiểm tra trạng thái companion", "Cài đặt · Companion đi kèm", "Đọc lại trạng thái Video Engine và lõi chặn quảng cáo", "check companion status kiem tra trang thai video engine zygisk", "settings", "companions", ""),
        SearchItem("Dọn cache ứng dụng", "ColorTweaks · Bảo trì", "Dọn cache của một hoặc mọi ứng dụng", "clear cache don bo nho dem ung dung", "ct", "maintenance", ""),
        SearchItem("Tối ưu ART (speed-profile)", "ColorTweaks · Bảo trì", "Biên dịch lại app để mở nhanh hơn", "art dexopt speed profile toi uu bien dich app", "ct", "maintenance", ""),
        SearchItem("Chạy bg-dexopt-job", "ColorTweaks · Bảo trì", "Chạy ngay tác vụ tối ưu app nền của hệ thống", "bg dexopt background optimize toi uu nen", "ct", "maintenance", ""),
        SearchItem("DNS riêng tư", "Mạng", "Private DNS: tự động, tắt hoặc hostname tuỳ chỉnh", "private dns rieng tu hostname dns google adguard cloudflare quad9", "tab", "net", ""),
        SearchItem("Tín hiệu mạng", "Mạng", "Wi-Fi/dữ liệu di động, RSSI, RSRP, RSRQ, SINR và băng tần", "network signal wifi mobile rssi rsrp sinr tin hieu mang", "tab", "net", ""),
        SearchItem("Đo ping và tốc độ mạng", "Mạng", "Đo ping, jitter, tải xuống và tải lên", "speedtest ping download upload toc do mang", "tab", "net", ""),
        SearchItem("Chặn mạng theo app", "Mạng", "Chọn ứng dụng bị chặn mạng theo UID, áp dụng hoặc bỏ chặn", "firewall block network app chan mang theo app uid iptables", "fw", "", ""),
        SearchItem("Bật/tắt chặn mạng nhanh", "Mạng", "Áp dụng hoặc gỡ nhanh quy tắc chặn mạng", "firewall toggle block network chan mang nhanh", "tab", "net", ""),
        SearchItem("Giữ quy tắc chặn mạng sau khởi động lại", "Mạng", "Tự áp dụng lại quy tắc chặn mạng một lần sau khi khởi động", "firewall persist boot giu quy tac chan mang khoi dong", "fw", "", ""),
        SearchItem("Sao lưu ứng dụng", "Premium · Sao lưu và khôi phục", "Sao lưu Data, APK, quyền hoặc toàn bộ ứng dụng", "backup app data apk permission sao luu ung dung", "ab", "bk", ""),
        SearchItem("Mã hoá sao lưu ứng dụng bằng mật khẩu", "Premium · Sao lưu và khôi phục", "Đặt mật khẩu khi sao lưu, nhập đúng mật khẩu mới khôi phục được", "encrypt password backup app ma hoa mat khau sao luu ung dung", "ab", "bk", ""),
        SearchItem("Khôi phục ứng dụng", "Premium · Sao lưu và khôi phục", "Khôi phục Data, APK, quyền hoặc toàn bộ từ bản sao lưu", "restore app data apk permission khoi phuc ung dung", "ab", "rs", ""),
        SearchItem("Sao lưu gồm bộ nhớ ngoài", "Premium · Sao lưu và khôi phục", "Gồm Android/data, Android/media và Android/obb khi phù hợp", "external storage android data media obb bo nho ngoai", "ab", "bk", ""),
        SearchItem("Hiện cả app hệ thống khi sao lưu", "Premium · Sao lưu và khôi phục", "Liệt kê thêm ứng dụng hệ thống trong danh sách sao lưu", "system apps backup ung dung he thong", "ab", "bk", ""),
        SearchItem("Xoá bản sao lưu ứng dụng", "Premium · Sao lưu và khôi phục", "Xoá snapshot sao lưu ứng dụng đã chọn", "delete app backup snapshot xoa ban sao luu", "ab", "rs", ""),
        SearchItem("Backup module root", "Premium · Sao lưu và khôi phục", "Sao lưu cấu hình LSPosed, script, allowlist và APK module", "backup root module lsposed kernelsu sao luu module", "mr", "bk", ""),
        SearchItem("Mã hoá backup module root bằng mật khẩu", "Premium · Sao lưu và khôi phục", "Đặt mật khẩu khi backup thủ công, nhập đúng mật khẩu mới khôi phục được", "encrypt password backup root module ma hoa mat khau sao luu module", "mr", "bk", ""),
        SearchItem("Khôi phục module root", "Premium · Sao lưu và khôi phục", "Khôi phục cấu hình và module root từ bản backup", "restore root module lsposed khoi phuc module", "mr", "rs", ""),
        SearchItem("Tự động backup module sau khởi động", "Premium · Sao lưu và khôi phục", "Backup đúng một lần sau khi máy khởi động và mở khoá", "auto backup boot tu dong sao luu khoi dong", "mr", "bk", ""),
        SearchItem("Số bản backup module giữ lại", "Premium · Sao lưu và khôi phục", "Giới hạn số bản backup module root mới nhất", "keep backup count so ban giu lai", "mr", "bk", ""),
        SearchItem("Mở thư mục backup module", "Premium · Sao lưu và khôi phục", "Mở thư mục chứa các file backup module root", "open backup folder thu muc sao luu module", "mr", "bk", ""),
        SearchItem("Premium", "OnePlus Ace3V", "Sao lưu và khôi phục, ColorTweaks, Fluid Cloud, Guard, FCMfix và Coogle", "premium star ngoi sao module", "premium", "", ""),
        SearchItem("Sao lưu và khôi phục", "Premium", "Sao lưu/khôi phục ứng dụng và module root", "backup restore app module sao luu khoi phuc ung dung module", "backup", "app", ""),
        SearchItem("Tải xuống", "OnePlus Ace3V", "Tải file, video và cập nhật ứng dụng từ GitHub", "downloads updates tai xuong cap nhat tab", "dl", "downloads", ""),
        SearchItem("OnePlus Guard", "Premium", "OTA, phân vùng, sao lưu và flash sau OTA", "guard ota partition flash backup phan vung", "guard", "", ""),
        SearchItem("Trích xuất phân vùng từ OTA", "OnePlus Guard", "Trích init_boot, recovery, abl và phân vùng khác từ URL hoặc ZIP OTA", "extract partition ota payload init_boot recovery abl trich xuat phan vung", "guard", "", ""),
        SearchItem("Flash phân vùng sau OTA", "OnePlus Guard", "Flash các phân vùng cần giữ root sau cập nhật OTA", "post ota flash partition root phan vung", "guard", "", ""),
        SearchItem("Flash phân vùng thủ công", "OnePlus Guard", "Chọn file image và flash vào phân vùng thủ công", "manual flash image partition thu cong", "guard", "", ""),
        SearchItem("Sao lưu phân vùng", "OnePlus Guard", "Sao lưu phân vùng hệ thống trước khi flash hoặc cập nhật", "backup partition sao luu phan vung", "guard", "", ""),
        SearchItem("Kiểm tra ARB", "OnePlus Guard", "Đọc chỉ số Anti-Rollback thật từ xbl_config của gói OTA và so với máy; flash abl/xbl bị chặn khi ARB của gói thấp hơn máy", "arb anti rollback xbl_config kiem tra ha cap", "guard", "", ""),
        SearchItem("Tự động kiểm tra ARB", "OnePlus Guard", "Quét gói OTA thì tự đọc xbl_config so ARB với máy; flash abl/xbl luôn chặn hạ ARB khi gói thấp hơn máy", "auto arb detection tu dong kiem tra", "guard", "", ""),
        SearchItem("FCMfix ColorOS", "Premium", "Sửa ColorOS chặn thông báo đẩy FCM", "fcm firebase push notification thong bao day", "fcm", "", ""),
        SearchItem("Sửa thông báo đẩy bị chậm", "FCMfix", "Giữ kết nối FCM để thông báo ứng dụng đến đúng lúc", "push notification delayed fcm thong bao cham", "fcm", "", ""),
        SearchItem("Kiểm tra trạng thái FCMfix", "FCMfix", "Xem hook LSPosed và trạng thái kết nối thông báo đẩy", "fcm status lsposed hook trang thai", "fcm", "", ""),
        SearchItem("Báo cáo chẩn đoán FCMfix", "FCMfix", "Thu thập báo cáo khi thông báo đẩy vẫn bị chặn", "fcm report diagnostic bao cao chan doan", "fcm", "", ""),
        SearchItem("Xuất log chẩn đoán", "OnePlus Ace3V", "Xuất file log chẩn đoán: logcat, fw.log, backup.log, ab.log, nhật ký hoạt động và cấu hình hiện tại", "log diagnostic chan doan xuat log nhat ky", "settings", "", ""),
        SearchItem("Bật FCMfix", "FCMfix", "Công tắc tổng FCMfix: tắt thì ngừng sửa thông báo đẩy và ngừng giữ kết nối FCM", "fcmfix master switch enabled bat tat cong tac tong fcm", "fcm", "", ""),
        SearchItem("Tự cho phép FCM", "FCMfix", "Tự cho phép ứng dụng có FCM nhận thông báo đẩy", "auto allow fcm tu cho phep thong bao", "fcm", "", ""),
        SearchItem("Giữ thông báo, không tự dọn", "FCMfix", "Không để ColorOS tự xoá thông báo của ứng dụng", "keep notifications disable auto clean giu thong bao", "fcm", "", ""),
        SearchItem("Gồm IceBox khi tắt ứng dụng", "FCMfix", "Áp dụng sửa FCM cả với ứng dụng bị IceBox tắt", "icebox disable app fcm", "fcm", "", ""),
        SearchItem("ColorTweaks", "Premium", "Tùy biến ColorOS, InxLocker, LuckyTool, bảo trì và chặn quảng cáo", "colortweaks tuy bien coloros premium", "ct", "home", ""),
        SearchItem("Khung hệ thống", "ColorTweaks", "Tính năng hook System Framework của ColorOS", "system framework khung he thong", "ct", "system", ""),
        SearchItem("Bỏ popup mở ứng dụng", "ColorTweaks · Khung hệ thống", "Bỏ xác nhận “XX muốn mở XX” khi khởi chạy ứng dụng", "disable app start confirm popup mo ung dung", "ct", "system", ""),
        SearchItem("Bỏ popup mở chương trình nhỏ", "ColorTweaks · Khung hệ thống", "Bỏ xác nhận khi mở mini program/chương trình nhỏ", "disable mini program confirm popup chuong trinh nho", "ct", "system", ""),
        SearchItem("Cài đặt ColorOS", "ColorTweaks", "Tính năng trong ứng dụng Cài đặt hệ thống", "settings scope cai dat coloros", "ct", "settings", ""),
        SearchItem("Mặc định hiện ứng dụng hệ thống", "ColorTweaks · Cài đặt", "Hiện app hệ thống ở trang Quản lý ứng dụng", "show system apps app manager hien ung dung he thong", "ct", "settings", ""),
        SearchItem("Hiện dung lượng ứng dụng", "ColorTweaks · Cài đặt", "Hiện dung lượng lưu trữ ở trang Quản lý ứng dụng", "show app size storage dung luong ung dung", "ct", "settings", ""),
        SearchItem("Tắt ứng dụng không cần mật khẩu", "ColorTweaks · Cài đặt", "Bỏ xác nhận mật khẩu khi tắt ứng dụng", "disable app without password tat ung dung mat khau", "ct", "settings", ""),
        SearchItem("Mục Cập nhật phần mềm", "ColorTweaks · Cài đặt", "Điều khiển hiển thị mục cập nhật trong Hệ thống và cập nhật", "software update entry cap nhat phan mem", "ct", "settings", ""),
        SearchItem("Hiển thị thẻ phiên bản ColorOS", "ColorTweaks · Cài đặt", "Điều khiển thẻ phiên bản ở Giới thiệu thiết bị", "version card about device the phien ban gioi thieu thiet bi", "ct", "settings", ""),
        SearchItem("Cài đặt module ColorTweaks", "ColorTweaks", "Chủ đề và thông tin module", "module settings theme cai dat module", "ct", "moduleSettings", ""),
        SearchItem("Sao lưu cấu hình ColorTweaks", "ColorTweaks", "Xuất hoặc nhập cấu hình module ColorTweaks", "backup restore config export import cau hinh", "ct", "modulesettings", ""),
        SearchItem("Ghi công mã nguồn mở", "ColorTweaks", "Giấy phép và ghi công các thư viện mã nguồn mở đã dùng", "open source credits licenses ghi cong ma nguon mo giay phep", "ct", "credits", ""),
        SearchItem("InxLocker", "ColorTweaks", "Chuyển hướng cài và gỡ ứng dụng sang trình cài đặt đã chọn", "inxlocker installer packageinstaller trinh cai dat", "ct", "inxlocker", ""),
        SearchItem("Bật chuyển hướng cài đặt", "InxLocker", "Chặn yêu cầu cài APK và mở bằng trình cài đặt đã chọn", "redirect install apk chuyen huong cai dat", "ct", "inxlocker", ""),
        SearchItem("Chặn gỡ ứng dụng", "InxLocker", "Chuyển hướng yêu cầu gỡ ứng dụng sang trình cài đặt đã chọn", "block uninstall remove app chan go ung dung", "ct", "inxlocker", ""),
        SearchItem("Chặn cài đặt phiên", "InxLocker", "Chuyển hướng màn xác nhận cài đặt phiên CONFIRM_INSTALL", "block session install confirm_install cai dat phien", "ct", "inxlocker", ""),
        SearchItem("Ép gọi thành phần trình cài đặt", "InxLocker", "Mở đúng activity của trình cài đặt đã chọn", "force component installer activity ep goi thanh phan", "ct", "inxlocker", ""),
        SearchItem("Chọn trình cài đặt mặc định", "InxLocker", "Chọn trình cài đặt APK và xem mục đang chọn", "choose default installer packageinstaller chon trinh cai dat", "ct", "inxlocker", ""),
        SearchItem("LuckyTool", "ColorTweaks", "Tính năng LuckyTool đang dùng: thanh trạng thái, Cài đặt, Launcher, chụp màn hình", "luckytool lucky tool tuy bien", "ct", "luckytool", ""),
        SearchItem("Đồng hồ tùy chỉnh", "LuckyTool", "Định dạng hai dòng, cỡ chữ và khoảng đệm đồng hồ thanh trạng thái", "status bar clock custom format dong ho thanh trang thai", "ct", "luckytool", ""),
        SearchItem("Tốc độ mạng chữ đậm", "LuckyTool", "Chữ đậm cho tốc độ mạng trên thanh trạng thái", "network speed bold toc do mang chu dam", "ct", "luckytool", ""),
        SearchItem("Đồng hồ trung tâm điều khiển hiện giây", "LuckyTool", "Hiện giây ở đồng hồ trung tâm điều khiển", "control center clock seconds dong ho giay", "ct", "luckytool", ""),
        SearchItem("Phần trăm thanh trượt trung tâm điều khiển", "LuckyTool", "Hiện phần trăm trên thanh trượt độ sáng và âm lượng", "control center slider percent phan tram thanh truot", "ct", "luckytool", ""),
        SearchItem("Hiện ô chuông / rung", "LuckyTool", "Hiện ô chuyển chuông và rung trong trung tâm điều khiển", "ringer mode tile chuong rung", "ct", "luckytool", ""),
        SearchItem("Bỏ nút xoay màn hình", "LuckyTool", "Ẩn nút xoay màn hình nổi", "rotate screen button xoay man hinh", "ct", "luckytool", ""),
        SearchItem("Bỏ cảnh báo âm lượng cao", "LuckyTool", "Bỏ thông báo cảnh báo âm lượng cao", "high volume warning canh bao am luong", "ct", "luckytool", ""),
        SearchItem("Cho tắt ứng dụng hệ thống", "LuckyTool", "Bật nút tắt cho ứng dụng hệ thống trong chi tiết ứng dụng", "allow disabling system apps tat ung dung he thong", "ct", "luckytool", ""),
        SearchItem("Tự mở khóa cài đặt bị hạn chế", "LuckyTool", "Tự mở khóa cài đặt bị hạn chế cho ứng dụng cài ngoài", "restricted settings unlock cai dat bi han che tro nang", "ct", "luckytool", ""),
        SearchItem("Ngôn ngữ riêng từng ứng dụng", "LuckyTool", "Chọn ngôn ngữ riêng cho từng ứng dụng", "per app language locale ngon ngu rieng", "ct", "luckytool", ""),
        SearchItem("Hiện thêm mục Cài đặt", "LuckyTool", "Google ở cuối, ứng dụng đã tắt và quản lý tiến trình", "google settings disabled apps process management quan ly tien trinh", "ct", "luckytool", ""),
        SearchItem("Chi tiết ứng dụng đầy đủ", "LuckyTool", "Tên gói, SDK, nguồn cài, thời gian cài và cập nhật", "app details package sdk install source chi tiet ung dung", "ct", "luckytool", ""),
        SearchItem("Nhấn giữ để sao chép trong chi tiết", "LuckyTool", "Sao chép thông tin trong chi tiết ứng dụng", "long press copy app details sao chep", "ct", "luckytool", ""),
        SearchItem("Nhảy nhanh bản nhân bản", "LuckyTool", "Mở nhanh trang nhân bản ứng dụng từ chi tiết", "app clone quick jump nhan ban ung dung", "ct", "luckytool", ""),
        SearchItem("Mở nhanh trang chợ ứng dụng", "LuckyTool", "Mở trang chợ của ứng dụng từ chi tiết", "open market page cho ung dung", "ct", "luckytool", ""),
        SearchItem("Thông tin APK khi cài đặt", "LuckyTool", "Tên gói, SDK, phiên bản và dung lượng trong trình cài đặt", "apk information packageinstaller thong tin apk", "ct", "luckytool", ""),
        SearchItem("Bỏ menu phụ khi nhấn giữ icon", "LuckyTool", "Bỏ lối tắt phụ khi nhấn giữ icon Launcher", "long press shortcut menu nhan giu icon", "ct", "luckytool", ""),
        SearchItem("Bỏ huy hiệu icon", "LuckyTool", "Bỏ huy hiệu nhân bản, lối tắt và công việc", "remove badge clone shortcut work huy hieu icon", "ct", "luckytool", ""),
        SearchItem("Hiện phần trăm thanh âm lượng", "LuckyTool", "Hiện phần trăm trên thanh âm lượng", "volume bar percent phan tram am luong", "ct", "luckytool", ""),
        SearchItem("Bỏ cảnh báo tai nghe âm lượng cao", "LuckyTool", "Tắt cảnh báo âm lượng tai nghe an toàn", "headphone high volume warning tai nghe", "ct", "luckytool", ""),
        SearchItem("Chụp màn hình trong app cấm chụp", "LuckyTool", "Tắt FLAG_SECURE để chụp và quay màn hình", "flag secure screenshot record chup man hinh cam chup", "ct", "luckytool", ""),
        SearchItem("Bỏ giới hạn chụp màn hình dài", "LuckyTool", "Chụp màn hình dài không giới hạn số trang", "long screenshot limit chup man hinh dai", "ct", "luckytool", ""),
        SearchItem("Bỏ giới hạn quản lý & ghim thông báo", "LuckyTool", "Mở khóa quản lý thông báo và số thông báo ghim", "notification manager pin limit ghim thong bao", "ct", "luckytool", ""),
        SearchItem("Tải xuống & Cập nhật", "Tải xuống", "Tải file nhiều đoạn và theo dõi bản mới từ GitHub", "downloads updates tai xuong cap nhat", "dl", "downloads", ""),
        SearchItem("Ô Cài đặt nhanh Tải xuống", "Tải xuống", "Ấn ô Cài đặt nhanh là tải ngay link vừa copy", "quick settings tile download clipboard copy link o cai dat nhanh tai xuong", "dl", "downloads", "settings"),
        SearchItem("Thêm link tải xuống", "Tải xuống", "Dán link file, video hoặc kho GitHub; app tự nhận diện", "add link paste url them link dan link", "dl", "downloads", ""),
        SearchItem("Tải file nhiều đoạn", "Tải xuống", "Tải link trực tiếp nhiều đoạn, tạm dừng và tải tiếp", "direct download multi segment resume idm tai file nhieu doan", "dl", "downloads", ""),
        SearchItem("Tải video Facebook, TikTok, YouTube", "Tải xuống", "Tải video bằng Video Engine và chọn chất lượng", "download video facebook tiktok youtube yt-dlp tai video", "dl", "downloads", ""),
        SearchItem("Tải luồng phim HLS/DASH", "Tải xuống", "Dán link luồng .m3u8/.mpd của trang phim, chọn chất lượng", "hls dash m3u8 mpd stream movie phim luong tai luong", "dl", "downloads", ""),
        SearchItem("Video Engine", "Tải xuống", "Companion riêng chứa yt-dlp, Python và FFmpeg để tải video", "video engine companion yt-dlp ffmpeg python", "dl", "downloads", "settings"),
        SearchItem("Cài hoặc cập nhật Video Engine", "Tải xuống", "Cài companion tải video, kiểm tra bản mới hoặc gỡ companion", "install update uninstall companion cai cap nhat go video engine", "dl", "downloads", "settings"),
        SearchItem("Cập nhật yt-dlp", "Tải xuống", "Cập nhật bộ tải video theo kênh stable hoặc nightly", "update yt-dlp stable nightly cap nhat bo tai", "dl", "downloads", "settings"),
        SearchItem("Đăng nhập Facebook", "Tải xuống", "Đăng nhập tài khoản Facebook để tải video cần đăng nhập", "login facebook account dang nhap tai khoan cookie", "dl", "downloads", "settings"),
        SearchItem("Cập nhật ứng dụng từ GitHub", "Tải xuống", "Theo dõi GitHub Releases và tải APK bản mới", "github releases update apk cap nhat ung dung", "dl", "updates", ""),
        SearchItem("Theo dõi kho GitHub", "Tải xuống", "Thêm owner/repo để kiểm tra bản phát hành mới", "track github repository owner repo theo doi kho", "dl", "updates", ""),
        SearchItem("Bật kiểm tra cập nhật từng kho GitHub", "Tải xuống", "Công tắc kiểm tra cập nhật riêng cho từng repo đang theo dõi", "github repo check enabled switch cong tac kiem tra cap nhat tung kho repo", "dl", "updates", ""),
        SearchItem("Gồm bản thử nghiệm GitHub", "Tải xuống", "Theo dõi cả bản pre-release của từng kho GitHub", "github prerelease include beta gom ban thu nghiem pre-release repo", "dl", "updates", ""),
        SearchItem("Liên kết ứng dụng với kho GitHub", "Tải xuống", "Gắn repo đang theo dõi với ứng dụng đã cài để so phiên bản", "link app github repo lien ket ung dung kho", "dl", "updates", ""),
        SearchItem("Chọn file APK từ GitHub Release", "Tải xuống", "Chọn file APK khi bản phát hành GitHub có nhiều file", "choose apk asset github release chon file apk", "dl", "updates", ""),
        SearchItem("Bỏ theo dõi kho GitHub", "Tải xuống", "Ngừng theo dõi một repo và xoá khỏi danh sách cập nhật", "remove untrack github repo bo theo doi kho xoa repo", "dl", "updates", ""),
        SearchItem("File đã tải xong", "Tải xuống", "Mở, cài đặt, chia sẻ, giải nén hoặc xoá file đã tải", "completed downloads done file da tai xong", "dl", "done", ""),
        SearchItem("Giải nén ZIP", "Tải xuống", "Giải nén ZIP đã tải vào Download/OnePlusAce3V", "unzip extract zip giai nen", "dl", "done", ""),
        SearchItem("Kiểm tra chữ ký APK", "Tải xuống", "Kiểm tra package và chữ ký APK trước khi cài", "apk signature verify package kiem tra chu ky", "dl", "downloads", "settings"),
        SearchItem("Cài đặt tải xuống", "Tải xuống", "Wi-Fi, số đoạn tải, thư mục lưu, tự cài APK và tự giải nén", "download settings wifi segments folder cai dat tai xuong", "dl", "downloads", "settings"),
        SearchItem("Chỉ tải bằng Wi-Fi", "Tải xuống", "Không tải file/video bằng dữ liệu di động", "wifi only mobile data chi tai wifi", "dl", "downloads", "settings"),
        SearchItem("Số đoạn tải song song", "Tải xuống", "Chia file thành 1, 2, 4, 8 hoặc 16 đoạn tải cùng lúc", "segments parallel connections so doan tai song song", "dl", "downloads", "settings"),
        SearchItem("Tự mở trình cài đặt sau khi tải APK", "Tải xuống", "Tải xong APK thì mở trình cài đặt đã chọn trong InxLocker", "auto install apk installer tu cai dat", "dl", "downloads", "settings"),
        SearchItem("Tự giải nén ZIP sau khi tải", "Tải xuống", "Tải xong ZIP thì tự giải nén vào Download/OnePlusAce3V", "auto unzip extract zip tu giai nen", "dl", "downloads", "settings"),
        SearchItem("Kiểm tra cập nhật khi mở mục", "Tải xuống", "Mở tab Tải xuống thì kiểm tra GitHub nếu dữ liệu đã cũ", "check updates on open kiem tra cap nhat khi mo", "dl", "downloads", "settings"),
        SearchItem("Lời bài hát Fluid Cloud", "Premium", "Hiện lời đồng bộ trên viên nang Fluid Cloud gốc", "fluid cloud lyrics color lyric loi bai hat dynamic island nhac tuy bien customize", "fluid", "", ""),
        SearchItem("Hiện lời trên Fluid Cloud", "Premium", "Bật hiện lời bài hát khi đang phát nhạc", "show lyrics fluid cloud bat loi bai hat", "fluid", "", ""),
        SearchItem("Ô cài đặt nhanh lời bài hát", "Premium", "Thêm ô Lời bài hát vào Cài đặt nhanh để bật/tắt lời Fluid Cloud", "quick settings tile lyrics o cai dat nhanh bat tat loi bai hat fluid", "fluid", "", ""),
        SearchItem("Màu lời theo bìa album", "Premium", "Tô màu dòng lời hiện tại theo bìa bài hát", "album art tint color mau bia album", "fluid", "", ""),
        SearchItem("Tìm lời bài hát thủ công", "Lời bài hát Fluid Cloud", "Tự tìm và gắn lời cho bài đang phát khi nguồn tự động không có lời", "manual lyric search tim loi thu cong gan loi", "fluid", "", ""),
        SearchItem("Hiển thị 2 dòng lời bài hát", "Lời bài hát Fluid Cloud", "Hiện thêm câu tiếp theo hoặc phiên âm dưới dòng lời hiện tại", "double line two lines hien thi 2 dong cau tiep theo phien am", "fluid", "", ""),
        SearchItem("Tô sáng từng chữ", "Lời bài hát Fluid Cloud", "Chạy tiến độ mượt theo từng từ với lời TTML, QRC hoặc YRC", "word timed karaoke highlight to sang tung chu", "fluid", "", ""),
        SearchItem("Hiệu ứng nâng chữ đang hát", "Lời bài hát Fluid Cloud", "Nâng nhẹ từ đang phát theo phong cách Apple Music", "word lift effect hieu ung nang chu dang hat", "fluid", "", ""),
        SearchItem("Chữ đậm lời bài hát", "Lời bài hát Fluid Cloud", "Tăng độ rõ nét của lời trên thanh trạng thái", "bold lyric text chu dam loi bai hat", "fluid", "", ""),
        SearchItem("Chấm chờ đoạn dạo đầu", "Lời bài hát Fluid Cloud", "Hiện 3 chấm đếm ngược khi nhạc dạo đầu chưa có lời", "intro dots countdown cham cho doan dao dau", "fluid", "", ""),
        SearchItem("Né camera đục lỗ", "Lời bài hát Fluid Cloud", "Tự căn chỉnh lời không bị camera trước che", "camera avoidance cutout ne camera duc lo", "fluid", "", ""),
        SearchItem("Nền ảnh bìa mờ Fluid Cloud", "Lời bài hát Fluid Cloud", "Đổ nền mờ từ ảnh bìa bài hát vào viên nang Fluid Cloud", "artwork blur background nen anh bia mo", "fluid", "", ""),
        SearchItem("Hiện ảnh bìa thu nhỏ", "Lời bài hát Fluid Cloud", "Hiện biểu tượng ảnh bìa bên trái viên nang Fluid Cloud", "show cover thumbnail hien anh bia thu nho", "fluid", "", ""),
        SearchItem("Hiện sóng nhạc Fluid Cloud", "Lời bài hát Fluid Cloud", "Hiện thanh sóng nhạc bên phải viên nang", "waveform show song nhac", "fluid", "", ""),
        SearchItem("Viền tiến độ viên nang", "Lời bài hát Fluid Cloud", "Vẽ thanh tiến độ bài hát chạy quanh viền Fluid Cloud, tuỳ chọn viền theo màu ảnh bìa", "border progress capsule vien tien do vien nang mau anh bia", "fluid", "", ""),
        SearchItem("Tăng sáng HDR lời bài hát", "Lời bài hát Fluid Cloud", "Tận dụng độ sáng HDR màn hình làm nổi bật lời đang hát", "hdr lyric brightness tang sang loi bai hat", "fluid", "", ""),
        SearchItem("Lời bài hát trên màn hình luôn bật", "Lời bài hát Fluid Cloud", "Hiện lời bài hát ngay trên Always-On Display", "aod always on display loi bai hat man hinh luon bat", "fluid", "", ""),
        SearchItem("Ứng dụng nghe nhạc áp dụng", "Lời bài hát Fluid Cloud", "Chọn các app nghe nhạc được hiện lời Fluid Cloud", "music player apps bound ung dung nghe nhac ap dung chon app phat nhac", "fluid", "", ""),
        SearchItem("Thứ tự ưu tiên nguồn lời", "Lời bài hát Fluid Cloud", "Sắp xếp và bật tắt các nguồn tìm lời bài hát", "lyric source priority order thu tu uu tien nguon loi", "fluid", "", ""),
        SearchItem("Tự tìm lời trực tuyến dự phòng", "Lời bài hát Fluid Cloud", "Khi SuperLyric/Lyricon không có lời sẽ tự tìm trên mạng", "online lyric fallback search tu tim loi truc tuyen du phong", "fluid", "", ""),
        SearchItem("Coogle", "Premium", "Tính năng Google cho ColorOS 17 bản Trung Quốc", "coogle google coloros china trung quoc", "coogle", "", ""),
        SearchItem("Hey Google", "Coogle", "Bật trợ lý Google và gọi bằng giọng nói", "hey google assistant voice tro ly giong noi", "coogle", "", ""),
        SearchItem("Khoanh để tìm kiếm", "Coogle", "Circle to Search: khoanh vùng trên màn hình để tìm kiếm", "circle to search khoanh de tim kiem", "coogle", "", ""),
        SearchItem("Google Lens", "Coogle", "Tìm kiếm bằng hình ảnh trong thư viện và camera", "google lens image search tim kiem hinh anh", "coogle", "", ""),
        SearchItem("Google Wallet", "Coogle", "Ví Google, thẻ thanh toán và NFC", "google wallet pay nfc vi thanh toan", "coogle", "", ""),
        SearchItem("Android Auto", "Coogle", "Kết nối Android Auto với màn hình ô tô", "android auto car o to xe hoi", "coogle", "", ""),
        SearchItem("Google Quick Search Box", "Coogle", "Khôi phục tìm kiếm Google và gợi ý ứng dụng", "google quick search box tim kiem google", "coogle", "", ""),
        SearchItem("Trợ lý kỹ thuật số mặc định", "Coogle", "Xem và chọn trợ lý mặc định, cần cho Hey Google", "default digital assistant tro ly ky thuat so mac dinh", "coogle", "", ""),
        SearchItem("Điều hướng hệ thống Coogle", "Coogle", "Khôi phục tuỳ chọn điều hướng trong Cài đặt", "system navigation dieu huong he thong cu chi", "coogle", "", ""),
        SearchItem("Thanh tìm kiếm Google", "Coogle", "Hiện thanh tìm kiếm Google ở cuối màn hình chính", "google search bar thanh tim kiem man hinh chinh", "coogle", "", ""),
        SearchItem("Màn hình khóa & Cài đặt nhanh Coogle", "Coogle", "Khôi phục lối tắt màn hình khóa và ô Cài đặt nhanh gốc", "lock screen quick settings man hinh khoa cai dat nhanh loi tat", "coogle", "", ""),
        SearchItem("Gỡ hạn chế GMS", "Coogle", "Gỡ cờ vùng Trung Quốc của dịch vụ Google", "gms region restriction go han che gms trung quoc", "coogle", "", ""),
        SearchItem("Hiện Google trong Cài đặt", "Coogle", "Luôn hiện mục Google ở cuối Cài đặt", "show google settings entry hien google trong cai dat", "coogle", "", ""),
        SearchItem("Talk & Create Google Lens", "Coogle", "Bật Talk và Create trong Google Lens", "lens talk create google lens ong kinh", "coogle", "", ""),
        SearchItem("Lens cho nút lối tắt", "Coogle", "Thay AI Scan trên nút lối tắt bằng Google Lens", "action lens shortcut button nut loi tat ai scan", "coogle", "", ""),
        SearchItem("Camera Lens (Lens trong Máy ảnh)", "Coogle", "Bật Google Lens trong Máy ảnh", "camera lens may anh", "coogle", "", ""),
        SearchItem("Module phụ trợ Coogle", "Coogle", "Cài hoặc cập nhật module phụ trợ cho Hey Google và Android Auto", "companion module phu tro coogle cai cap nhat", "coogle", "", ""),
        SearchItem("Khởi động lại phạm vi Coogle", "Coogle", "Đóng ứng dụng trong phạm vi để tải lại cài đặt module", "restart scopes khoi dong lai pham vi", "coogle", "", ""),
        SearchItem("Ẩn biểu tượng khởi chạy Coogle", "Coogle", "Ẩn icon Coogle, mở lại từ LSPosed", "hide launcher icon an bieu tuong khoi chay icon", "coogle", "", ""),
    )

    private val collator: Collator = Collator.getInstance(Locale("vi"))

    private class Indexed(val item: SearchItem) {
        val nTitle: String = searchNorm(item.title)
        val nModule: String = searchNorm(item.module)
        val nDesc: String = searchNorm(item.desc)
        val nKeywords: String = searchNorm(item.keywords)
    }

    private val indexed: List<Indexed> by lazy { items.map { Indexed(it) } }

    fun byTitle(title: String): SearchItem? = items.firstOrNull { it.title == title }

    /** Tìm không dấu, tách từng từ, chấm điểm + cắt [limit] như webroot. */
    fun search(query: String, limit: Int = 12): List<SearchItem> {
        val phrase = searchNorm(query)
        val tokens = phrase.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return indexed
            .map { it to score(it, tokens, phrase) }
            .filter { it.second >= 0 }
            .sortedWith { a, b ->
                if (a.second != b.second) b.second - a.second
                else collator.compare(a.first.item.title, b.first.item.title)
            }
            .take(limit)
            .map { it.first.item }
    }

    private fun score(item: Indexed, tokens: List<String>, phrase: String): Int {
        val all = item.nTitle + " " + item.nModule + " " + item.nDesc + " " + item.nKeywords
        if (!tokens.all { all.contains(it) }) return -1
        var score = 0
        when {
            item.nTitle == phrase -> score += 120
            item.nTitle.startsWith(phrase) -> score += 90
            item.nTitle.contains(phrase) -> score += 70
        }
        for (t in tokens) {
            if (item.nTitle.split(' ').any { it.startsWith(t) }) score += 28
            else if (item.nTitle.contains(t)) score += 20
            if (item.nModule.contains(t)) score += 10
            if (item.nKeywords.split(' ').any { it.startsWith(t) }) score += 8
            else if (item.nKeywords.contains(t)) score += 5
            if (item.nDesc.contains(t)) score += 3
        }
        return score
    }
}

/** Bỏ dấu + thường hoá như searchNorm của webroot (đ -> d trước khi NFD). */
fun searchNorm(s: String): String {
    val lowered = s.lowercase(Locale.ROOT).replace('đ', 'd')
    val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
    return decomposed
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
}

enum class SearchControlKind { MAIN, LOCAL, PREF, KEEP }

/**
 * Điều khiển trực tiếp trên hàng kết quả (SEARCH_CONTROLS của webroot):
 * MAIN = tb.sh set <key> 0/1, LOCAL = switch của phần sao lưu ứng dụng (extSw/sysSw),
 * PREF = whitelist Bridge.searchPrefs/setSearchPref (group/key),
 * KEEP = tb.sh bk keep <n>. [options] khác rỗng thì là select thay vì switch.
 */
data class SearchControlSpec(
    val kind: SearchControlKind,
    val group: String = "",
    val key: String = "",
    val options: List<Pair<Int, String>> = emptyList()
)

private val KEEP_OPTIONS = listOf(
    0 to "∞", 1 to "1", 2 to "2", 3 to "3", 5 to "5", 10 to "10", 20 to "20"
)

val GlobalSearchControls: Map<String, SearchControlSpec> = mapOf(
    "Giữ màn hình luôn sáng" to SearchControlSpec(SearchControlKind.MAIN, key = "keepon"),
    "Giữ quy tắc chặn mạng sau khởi động lại" to SearchControlSpec(SearchControlKind.MAIN, key = "fw_persist"),
    "Tự động backup module sau khởi động" to SearchControlSpec(SearchControlKind.MAIN, key = "bk_auto"),
    "Sao lưu gồm bộ nhớ ngoài" to SearchControlSpec(SearchControlKind.LOCAL, key = "extSw"),
    "Hiện cả app hệ thống khi sao lưu" to SearchControlSpec(SearchControlKind.LOCAL, key = "sysSw"),
    "Số bản backup module giữ lại" to SearchControlSpec(SearchControlKind.KEEP, options = KEEP_OPTIONS),
    "Tự động kiểm tra ARB" to SearchControlSpec(SearchControlKind.PREF, group = "guard", key = "auto_arb_detection"),
    "Bật FCMfix" to SearchControlSpec(SearchControlKind.PREF, group = "fcm", key = "enabled"),
    "Tự cho phép FCM" to SearchControlSpec(SearchControlKind.PREF, group = "fcm", key = "autoAllowFcm"),
    "Giữ thông báo, không tự dọn" to SearchControlSpec(SearchControlKind.PREF, group = "fcm", key = "disableAutoCleanNotification"),
    "Gồm IceBox khi tắt ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "fcm", key = "includeIceBoxDisableApp"),
    "Bỏ popup mở ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "sys_disable_app_start_confirm"),
    "Bỏ popup mở chương trình nhỏ" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "sys_disable_mini_program_confirm"),
    "Mặc định hiện ứng dụng hệ thống" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "settings_default_show_system_apps"),
    "Hiện dung lượng ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "settings_show_app_size"),
    "Tắt ứng dụng không cần mật khẩu" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "settings_disable_app_without_password"),
    "Mục Cập nhật phần mềm" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "settings_system_update_mode", options = listOf(0 to "Mặc định", 1 to "Luôn hiện", 2 to "Luôn ẩn")),
    "Hiển thị thẻ phiên bản ColorOS" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "settings_ota_card_mode", options = listOf(0 to "Mặc định", 1 to "Luôn hiện", 2 to "Luôn ẩn")),
    "Bật chuyển hướng cài đặt" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "inx_enabled"),
    "Chặn gỡ ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "inx_intercept_uninstall"),
    "Chặn cài đặt phiên" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "inx_intercept_session"),
    "Ép gọi thành phần trình cài đặt" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "inx_force_component"),
    "Đồng hồ tùy chỉnh" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_clock"),
    "Hiện lời trên Fluid Cloud" to SearchControlSpec(SearchControlKind.PREF, group = "fluid", key = "enabled"),
    "Màu lời theo bìa album" to SearchControlSpec(SearchControlKind.PREF, group = "fluid", key = "lyric_tint_enabled"),
    "Tốc độ mạng chữ đậm" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_network_bold"),
    "Đồng hồ trung tâm điều khiển hiện giây" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_cc_clock_second"),
    "Phần trăm thanh trượt trung tâm điều khiển" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_cc_progress_percent"),
    "Hiện ô chuông / rung" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_ringer_tile"),
    "Bỏ nút xoay màn hình" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_rotate_button"),
    "Bỏ cảnh báo âm lượng cao" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_high_volume_warning"),
    "Cho tắt ứng dụng hệ thống" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_disable_system_apps"),
    "Tự mở khóa cài đặt bị hạn chế" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_unlock_restricted"),
    "Ngôn ngữ riêng từng ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_custom_language"),
    "Hiện thêm mục Cài đặt" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_settings_extra_entries"),
    "Chi tiết ứng dụng đầy đủ" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_app_details"),
    "Nhấn giữ để sao chép trong chi tiết" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_copy_details"),
    "Nhảy nhanh bản nhân bản" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_clone_jump"),
    "Mở nhanh trang chợ ứng dụng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_market_jump"),
    "Thông tin APK khi cài đặt" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_apk_info"),
    "Bỏ menu phụ khi nhấn giữ icon" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_long_press_menu"),
    "Bỏ huy hiệu icon" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_badges"),
    "Hiện phần trăm thanh âm lượng" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_volume_percent"),
    "Bỏ cảnh báo tai nghe âm lượng cao" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_headphone_warning"),
    "Bỏ giới hạn chụp màn hình dài" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_long_screenshot"),
    "Bỏ giới hạn quản lý & ghim thông báo" to SearchControlSpec(SearchControlKind.PREF, group = "ct", key = "lt_notification_limit"),
    "Chỉ tải bằng Wi-Fi" to SearchControlSpec(SearchControlKind.PREF, group = "downloads", key = "wifi_only"),
    "Số đoạn tải song song" to SearchControlSpec(SearchControlKind.PREF, group = "downloads", key = "segment_count", options = listOf(1 to "1 đoạn", 2 to "2 đoạn", 4 to "4 đoạn", 8 to "8 đoạn", 16 to "16 đoạn")),
    "Tự mở trình cài đặt sau khi tải APK" to SearchControlSpec(SearchControlKind.PREF, group = "downloads", key = "auto_install_apk"),
    "Tự giải nén ZIP sau khi tải" to SearchControlSpec(SearchControlKind.PREF, group = "downloads", key = "auto_unzip"),
    "Kiểm tra cập nhật khi mở mục" to SearchControlSpec(SearchControlKind.PREF, group = "downloads", key = "check_on_open"),
)

// ---------- Trạng thái thật cho switch/select (bản Compose của Bridge.searchPrefs) ----------
// Bridge gắn với MainActivity/WebView nên không gọi lại được từ Compose; ở đây
// đọc/ghi cùng kho lưu trữ với cùng whitelist cứng như Bridge, không ghi key lạ.
private val CT_BOOL_KEYS = setOf(
    "sys_disable_app_start_confirm", "sys_disable_mini_program_confirm",
    "settings_default_show_system_apps", "settings_show_app_size",
    "settings_disable_app_without_password",
    "inx_enabled", "inx_intercept_uninstall", "inx_intercept_session", "inx_force_component",
    "lt_clock", "lt_network_bold", "lt_cc_clock_second", "lt_cc_progress_percent", "lt_ringer_tile", "lt_rotate_button", "lt_high_volume_warning", "lt_disable_system_apps", "lt_unlock_restricted", "lt_custom_language", "lt_settings_extra_entries", "lt_app_details", "lt_copy_details", "lt_clone_jump", "lt_market_jump", "lt_apk_info", "lt_long_press_menu", "lt_badges", "lt_volume_percent", "lt_headphone_warning", "lt_long_screenshot", "lt_notification_limit",
)
private val CT_INT_KEYS = mapOf(
    "settings_ota_card_mode" to (0..2),
    "settings_system_update_mode" to (0..2),
)
private val DOWNLOAD_BOOL_KEYS = setOf("wifi_only", "auto_install_apk", "auto_unzip", "check_on_open")
private val FCM_BOOL_KEYS = setOf("enabled", "autoAllowFcm", "disableAutoCleanNotification", "includeIceBoxDisableApp")
private val FLUID_BOOL_KEYS = setOf("enabled", "lyric_tint_enabled")

/** Giá trị pref phẳng "group:key" -> 0/1 (bool) hoặc số (select). */
private data class SearchPrefsSnapshot(
    val ctReady: Boolean = false,
    val fluidReady: Boolean = false,
    val fcmReady: Boolean = false,
    val values: Map<String, Int> = emptyMap()
) {
    fun readyFor(group: String): Boolean = when (group) {
        "ct" -> ctReady
        "fluid" -> fluidReady
        "fcm" -> fcmReady
        else -> true
    }
}

private fun fluidPrefs(ctx: Context): android.content.SharedPreferences? {
    val state = net.rainview.colortweaks.config.XposedBridgeState
    runCatching { state.init(ctx) }
    val service = state.service ?: return null
    return runCatching { service.getRemotePreferences("capsule") }.getOrNull()
}

/** Chặn luồng gọi (binder) — chỉ gọi từ IO. Tương đương Bridge.searchPrefs. */
private fun readSearchPrefs(ctx: Context): SearchPrefsSnapshot {
    val values = HashMap<String, Int>()
    runCatching { net.rainview.colortweaks.config.XposedBridgeState.init(ctx) }
    val ctPrefs = net.rainview.colortweaks.config.XposedBridgeState.remotePrefs
    if (ctPrefs != null) {
        for (key in CT_BOOL_KEYS) values["ct:$key"] = if (ctPrefs.getBoolean(key, false)) 1 else 0
        for (key in CT_INT_KEYS.keys) {
            val v = if (key == "settings_ota_card_mode") {
                net.rainview.colortweaks.config.PrefKeys.readOtaCardMode(ctPrefs)
            } else ctPrefs.getInt(key, 0).coerceIn(0, 2)
            values["ct:$key"] = v
        }
    }
    val fp = fluidPrefs(ctx)
    if (fp != null) {
        values["fluid:enabled"] = if (fp.getBoolean("enabled", true)) 1 else 0
        values["fluid:lyric_tint_enabled"] = if (fp.getBoolean("lyric_tint_enabled", true)) 1 else 0
    }
    val dlPrefs = ctx.getSharedPreferences("colortweaks_downloads", Context.MODE_PRIVATE)
    for (key in DOWNLOAD_BOOL_KEYS) {
        val def = key == "auto_install_apk" || key == "check_on_open"
        values["downloads:$key"] = if (dlPrefs.getBoolean(key, def)) 1 else 0
    }
    values["downloads:segment_count"] = dlPrefs.getInt("segment_count", 8).coerceIn(1, 16)
    val guardPrefs = ctx.getSharedPreferences("oneplus_guard_prefs", Context.MODE_PRIVATE)
    values["guard:auto_arb_detection"] =
        if (guardPrefs.getBoolean("auto_arb_detection", true)) 1 else 0
    val service = net.rainview.colortweaks.config.XposedBridgeState.service
    var fcmReady = service != null
    if (service != null) {
        runCatching {
            val cfg = com.kooritea.fcmfix.ui.data.ConfigStore.load(service)
            values["fcm:enabled"] = if (cfg.enabled) 1 else 0
            values["fcm:autoAllowFcm"] = if (cfg.autoAllowFcm) 1 else 0
            values["fcm:disableAutoCleanNotification"] = if (cfg.keepNotifications) 1 else 0
            values["fcm:includeIceBoxDisableApp"] = if (cfg.iceBox) 1 else 0
        }.onFailure { fcmReady = false }
    }
    return SearchPrefsSnapshot(
        ctReady = ctPrefs != null,
        fluidReady = fp != null,
        fcmReady = fcmReady,
        values = values
    )
}

/** Chặn luồng gọi — chỉ gọi từ IO. Tương đương Bridge.setSearchPref. */
private fun writeSearchPref(ctx: Context, group: String, key: String, value: Int): Boolean {
    return runCatching {
        when (group) {
            "ct" -> {
                val state = net.rainview.colortweaks.config.XposedBridgeState
                state.init(ctx)
                val prefs = state.remotePrefs ?: return false
                when {
                    key in CT_BOOL_KEYS -> {
                        val v = value == 1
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
                    key in CT_INT_KEYS -> {
                        if (value !in CT_INT_KEYS.getValue(key)) return false
                        val ok = if (key == "settings_ota_card_mode") state.setSettingsOtaCardMode(value)
                            else state.setSettingsSystemUpdateMode(value)
                        ok && prefs.getInt(key, -1) == value
                    }
                    else -> false
                }
            }
            "fluid" -> {
                if (key !in FLUID_BOOL_KEYS) return false
                fluidPrefs(ctx) ?: return false
                // Qua ColorLyricBridge để commit + publish snapshot tới SystemUI,
                // như Bridge; bridge trả false + lastError khi prefs chưa sẵn sàng/commit hỏng.
                shop.terramoor.github.io.settings.ColorLyricBridge.setBooleanPref(key, value == 1)
            }
            "downloads" -> {
                val prefs = ctx.getSharedPreferences("colortweaks_downloads", Context.MODE_PRIVATE)
                when {
                    key in DOWNLOAD_BOOL_KEYS -> prefs.edit().putBoolean(key, value == 1).commit()
                    key == "segment_count" ->
                        value in setOf(1, 2, 4, 8, 16) && prefs.edit().putInt(key, value).commit()
                    else -> false
                }
            }
            "guard" -> key == "auto_arb_detection" &&
                ctx.getSharedPreferences("oneplus_guard_prefs", Context.MODE_PRIVATE)
                    .edit().putBoolean(key, value == 1).commit()
            "fcm" -> {
                if (key !in FCM_BOOL_KEYS) return false
                val state = net.rainview.colortweaks.config.XposedBridgeState
                state.init(ctx)
                val service = state.service ?: return false
                val cfg = com.kooritea.fcmfix.ui.data.ConfigStore.load(service)
                val v = value == 1
                val next = when (key) {
                    "enabled" -> cfg.copy(enabled = v)
                    "autoAllowFcm" -> cfg.copy(autoAllowFcm = v)
                    "disableAutoCleanNotification" -> cfg.copy(keepNotifications = v)
                    else -> cfg.copy(iceBox = v)
                }
                com.kooritea.fcmfix.ui.data.ConfigStore.save(ctx, service, next)
                true
            }
            else -> false
        }
    }.getOrDefault(false)
}

// ---------- Lệnh tb.sh cho switch app chính (MAIN/KEEP) ----------
// args chỉ gồm từ khoá cố định trong whitelist dưới đây, không nhận chuỗi tự do.
private val MAIN_TOGGLE_KEYS = setOf(
    "keepon", "dev", "adb", "wadb", "touches", "pointer", "fw_persist", "bk_auto"
)

/** Chạy tb.sh bằng root như Bridge.exec (chờ cài scripts xong). Chỉ gọi từ IO. */
private fun runTb(args: String): RootShell.Result {
    ScriptInstaller.awaitReady()
    return RootShell.run(ScriptInstaller.sh("tb.sh", args))
}

/** Đọc `tb.sh state` thành map key=value (S của webroot). Chỉ gọi từ IO. */
private fun readMainState(): Map<String, String> {
    val out = runTb("state").out
    val map = HashMap<String, String>()
    for (line in out.lines()) {
        val i = line.indexOf('=')
        if (i > 0) map[line.substring(0, i).trim()] = line.substring(i + 1).trim()
    }
    return map
}

// ---------- Yêu thích / Gần đây (lưu bền qt_ui_shared qua UiPrefs) ----------
const val MAX_FAVORITES = 12
const val MAX_RECENTS = 6
/** Thẻ Tổng quan hiện tối đa 6 mục như webroot, dù ghim được tới 12. */
const val MAX_FAVORITES_SHOWN = 6

/**
 * Trạng thái Yêu thích/Gần đây dùng chung cho ô tìm + thẻ Tổng quan.
 * Ghim mới nhất lên đầu, tối đa [MAX_FAVORITES]; gần đây tối đa [MAX_RECENTS].
 * Mọi thay đổi ghi ngay vào qt_ui_shared (favorites/recents) nên bền qua cập
 * nhật và đi kèm xuất/nhập cấu hình, đúng khoá webroot đã dùng.
 */
class FavoritesRecentsState internal constructor(private val ctx: Context) {
    var favorites: List<String> by mutableStateOf(loadTitles(ctx, "favorites", MAX_FAVORITES))
        private set
    var recents: List<String> by mutableStateOf(loadTitles(ctx, "recents", MAX_RECENTS))
        private set

    fun isFavorite(title: String): Boolean = title in favorites

    fun toggleFavorite(title: String) {
        favorites = if (isFavorite(title)) favorites.filter { it != title }
            else (listOf(title) + favorites).take(MAX_FAVORITES)
        saveTitles(ctx, "favorites", favorites)
    }

    fun noteRecent(title: String) {
        recents = (listOf(title) + recents.filter { it != title }).take(MAX_RECENTS)
        saveTitles(ctx, "recents", recents)
    }

    /** Đọc lại từ prefs (vd. sau khi nhập cấu hình). */
    fun reload() {
        favorites = loadTitles(ctx, "favorites", MAX_FAVORITES)
        recents = loadTitles(ctx, "recents", MAX_RECENTS)
    }
}

private fun loadTitles(ctx: Context, key: String, max: Int): List<String> {
    val raw = ctx.applicationContext
        .getSharedPreferences("qt_ui_shared", Context.MODE_PRIVATE)
        .getString(key, null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { arr.optString(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(max)
    }.getOrDefault(emptyList())
}

private fun saveTitles(ctx: Context, key: String, titles: List<String>) {
    UiPrefs.write(ctx, key, JSONArray(titles).toString())
}

@Composable
fun rememberFavoritesRecentsState(): FavoritesRecentsState {
    val ctx = LocalContext.current.applicationContext
    return remember(ctx) { FavoritesRecentsState(ctx) }
}

// ---------- Điều hướng khi bấm kết quả / hàng Yêu thích ----------
/**
 * Đích thuộc app chính do khung sở hữu. [onOpenTab] nhận home/net/dl và
 * route cũ ab/mr/premium (khung map về đích mới), [onOpenAppBackup] /
 * [onOpenModuleBackup] nhận bk/rs và mở đúng phần Sao lưu và khôi phục
 * trong Premium, [onOpenBackup] nhận app/module, [onOpenDownloads] nhận
 * tab con downloads/updates/done + cờ mở cài đặt tải xuống,
 * [onOpenPremium] mở sheet Premium, [onOpenLog] nhận all/ui/fw/bk/ab.
 * [onOpenModule] tuỳ chọn: trả true nếu khung tự mở module
 * (guard/fcm/coogle/fluid/ct), null/false thì file này tự mở đúng
 * activity/route như Bridge.
 */
data class SearchNavCallbacks(
    val onOpenTab: (String) -> Unit,
    val onOpenAppBackup: (String) -> Unit,
    val onOpenModuleBackup: (String) -> Unit,
    val onOpenFirewall: () -> Unit,
    val onOpenLog: (String) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenPower: () -> Unit,
    val onOpenCompanions: () -> Unit = {},
    val onOpenBackup: (String) -> Unit = {},
    val onOpenDownloads: (String, Boolean) -> Unit = { _, _ -> },
    val onOpenPremium: () -> Unit = {},
    val onOpenModule: ((SearchItem) -> Boolean)? = null
)

/**
 * Mở đúng đích của một mục tìm kiếm như openItem của webroot.
 * Không tự ghi Gần đây — composable gọi [FavoritesRecentsState.noteRecent] trước.
 */
fun openSearchDestination(ctx: Context, item: SearchItem, nav: SearchNavCallbacks) {
    when (item.action) {
        "tab" -> nav.onOpenTab(item.arg)
        "fw" -> nav.onOpenFirewall()
        "ab" -> nav.onOpenAppBackup(item.arg)
        "mr" -> nav.onOpenModuleBackup(item.arg)
        "backup" -> nav.onOpenBackup(item.arg)
        "premium" -> nav.onOpenPremium()
        // dl: arg là tab con, tab="settings" là mở thẳng cài đặt tải xuống.
        "dl" -> nav.onOpenDownloads(item.arg, item.tab == "settings")
        // Mục cũ ct/downloads (nếu còn từ dữ liệu cũ) về tab Tải xuống mới.
        "ct" -> if (item.arg == "downloads") {
            nav.onOpenDownloads(
                if (item.tab == "settings") "downloads" else item.tab,
                item.tab == "settings"
            )
        } else if (nav.onOpenModule?.invoke(item) != true) {
            openModuleDestination(ctx, item)
        }
        "log" -> nav.onOpenLog(item.arg.ifBlank { "all" })
        "settings" -> if (item.arg == "companions") nav.onOpenCompanions() else nav.onOpenSettings()
        "power" -> nav.onOpenPower()
        "guard", "fcm", "coogle", "fluid" -> {
            if (nav.onOpenModule?.invoke(item) != true) openModuleDestination(ctx, item)
        }
        else -> Toast.makeText(ctx, "Bản app hiện tại chưa hỗ trợ mở trực tiếp mục này", Toast.LENGTH_LONG).show()
    }
}

/** Mở module gộp trong app, cùng activity/route/tab + hiệu ứng như Bridge.open*. */
private fun openModuleDestination(ctx: Context, item: SearchItem) {
    val (cls, label) = when (item.action) {
        "guard" -> "com.quicktoolbox.kt.guard.GuardActivity" to "OnePlus Guard"
        "fcm" -> "com.kooritea.fcmfix.MainActivity" to "FCMfix ColorOS"
        "coogle" -> "io.github.zopulus.coogle.MainActivity" to "Coogle"
        "fluid" -> "com.quicktoolbox.kt.guard.FluidActivity" to "Lời bài hát Fluid Cloud"
        else -> "net.rainview.colortweaks.MainActivity" to "ColorTweaks"
    }
    try {
        val intent = Intent().setClassName(ctx.packageName, cls)
        if (item.action == "ct") {
            val safeRoute = item.arg.trim().lowercase(Locale.ROOT)
                .takeIf { it in setOf("home", "inxlocker", "luckytool", "system", "settings", "modulesettings", "maintenance", "statusbarhider", "adblock", "companions", "credits") }
                ?: "home"
            val safeTab = item.tab.trim().lowercase(Locale.ROOT)
                .takeIf { it in setOf("downloads", "updates", "done", "settings") }
                .orEmpty()
            intent.putExtra("qt_colortweaks_route", safeRoute)
            intent.putExtra("qt_colortweaks_tab", safeTab)
        }
        ctx.startActivity(intent)
        (ctx as? Activity)?.let {
            com.quicktoolbox.kt.guard.GuardActivity.applyQtOpenTransition(it)
        }
    } catch (e: Exception) {
        Toast.makeText(ctx, "Không mở được $label: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

// ---------- Thẻ / hàng dùng chung (nền/viền/bo góc theo AquamorphicTheme) ----------
@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val padH = if (compact) 12.dp else 16.dp
    val padV = if (compact) 10.dp else 16.dp
        io.github.suqi8.coui.kmp.basic.Card(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(Modifier.padding(horizontal = padH, vertical = padV)) { content() }
        }
        return


    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(colors.cardRadius),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 0.dp
    ) {
        Column(Modifier.padding(horizontal = padH, vertical = padV)) { content() }
    }
}

@Composable
private fun SectionTitle(text: String, compact: Boolean = false) {
    if (!compact) {
        io.github.suqi8.coui.kmp.basic.Text(
            text = text,
            style = io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.headlineXS,
            color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.labelPrimary
        )
        return
    }
    Text(
        text,
        fontSize = if (compact) 14.sp else 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = AquamorphicTheme.colors.textPrimary
    )
}

@Composable
private fun SearchItemRow(
    item: SearchItem,
    descPrefix: String = "",
    onOpen: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val colors = AquamorphicTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).clickable { onOpen() }.padding(vertical = 4.dp)
        ) {
            Text(item.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            if (descPrefix.isNotBlank()) {
                Text(
                    descPrefix.trim().trimEnd('·').trim(),
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }
            Text(item.module, fontSize = 12.sp, color = colors.primary)
        }
        if (item.desc.isNotBlank()) {
            com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                title = item.title, guide = item.desc,
            )
        }
        trailing()
    }
}

@Composable
private fun PinButton(pinned: Boolean, title: String, onClick: () -> Unit, small: Boolean = false) {
    val colors = AquamorphicTheme.colors
    // Nhấn giữ nút sao ghim hiện tooltip (v1.7.5); bấm thường vẫn
    // ghim/bỏ ghim như trước. Tooltip chỉ ghi hành động, không kèm tên
    // mục như contentDescription.
    // small (v1.7.6): chỉ hàng kết quả tìm kiếm dùng nút sao nhỏ 32dp
    // (mặc định 40dp, icon sao 18dp thay cho 24dp); hàng Yêu thích /
    // Gần đây và mọi chỗ khác vẫn giữ cỡ cũ.
    com.quicktoolbox.kt.guard.ui.components.AppLongPressTooltip(
        text = if (pinned) "Bỏ ghim" else "Ghim vào Yêu thích",
    ) {
        IconButton(
            onClick = onClick,
            minWidth = if (small) 32.dp else 40.dp,
            minHeight = if (small) 32.dp else 40.dp,
            cornerRadius = if (small) 16.dp else 20.dp,
        ) {
            Icon(
                Icons.Filled.Star,
                contentDescription = if (pinned) "Bỏ ghim $title" else "Ghim vào Yêu thích: $title",
                tint = if (pinned) colors.primary else colors.textSecondary.copy(alpha = 0.45f),
                modifier = Modifier.size(if (small) 18.dp else 24.dp),
            )
        }
    }
}

/**
 * Thẻ Yêu thích/Gần đây trong tìm kiếm tính năng: hiện cả hai mục khi có dữ liệu. Yêu
 * thích hiện [MAX_FAVORITES_SHOWN] hàng đầu, ghim nhiều hơn thì có nút
 * "Xem tất cả"; Gần đây tối đa [MAX_RECENTS]. Chưa có mục nào thì không hiện thẻ.
 */
@Composable
fun FavoritesRecentsCard(
    nav: SearchNavCallbacks,
    state: FavoritesRecentsState = rememberFavoritesRecentsState(),
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val favItems = state.favorites.mapNotNull { GlobalSearchIndex.byTitle(it) }
    val recentItems = state.recents
        .filter { it !in state.favorites }
        .mapNotNull { GlobalSearchIndex.byTitle(it) }
    var showAllFavorites by rememberSaveable { mutableStateOf(false) }
    if (favItems.isEmpty() && recentItems.isEmpty()) return
    val shownFavorites = favItems.take(if (showAllFavorites) MAX_FAVORITES else MAX_FAVORITES_SHOWN)
    SettingsCard(modifier, compact = true) {
        if (favItems.isNotEmpty()) {
            SectionTitle("Yêu thích", compact = true)
            Spacer(Modifier.height(2.dp))
            for (item in shownFavorites) {
                FavoriteRecentRow(item, pinned = true,
                    onOpen = { state.noteRecent(item.title); openSearchDestination(ctx, item, nav) },
                    onTogglePin = { state.toggleFavorite(item.title) })
            }
            if (favItems.size > MAX_FAVORITES_SHOWN) {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = if (showAllFavorites) "Thu gọn" else "Xem tất cả (${favItems.size})",
    onClick = { showAllFavorites = !showAllFavorites },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
)
            }
        }
        if (recentItems.isNotEmpty()) {
            if (favItems.isNotEmpty()) Spacer(Modifier.height(6.dp))
            SectionTitle("Gần đây", compact = true)
            Spacer(Modifier.height(2.dp))
            for (item in recentItems.take(MAX_RECENTS)) {
                FavoriteRecentRow(item, pinned = null,
                    onOpen = { state.noteRecent(item.title); openSearchDestination(ctx, item, nav) },
                    onTogglePin = {})
            }
        }
    }
}

@Composable
private fun FavoriteRecentRow(
    item: SearchItem,
    pinned: Boolean?,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).clickable { onOpen() }.padding(vertical = 2.dp)
        ) {
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = colors.textPrimary, maxLines = 1)
            Text(item.module, fontSize = 11.sp, color = colors.primary, maxLines = 1)
        }
        if (pinned != null) PinButton(pinned = pinned, title = item.title, onClick = onTogglePin)
    }
}

/**
 * Ô tìm kiếm tính năng toàn app (mở từ nút tìm kiếm cạnh thanh tab).
 *
 * [localToggles]/[onLocalToggle]: switch của phần sao lưu ứng dụng (khoá "extSw" =
 * Sao lưu gồm bộ nhớ ngoài, "sysSw" = Hiện cả app hệ thống khi sao lưu) do
 * phần đó sở hữu trạng thái; không truyền thì hai switch này bị tắt và hàng
 * hiện "Mở mục để bật", như webroot khi phần tử đích chưa có.
 */
@Composable
fun GlobalSearchSection(
    nav: SearchNavCallbacks,
    state: FavoritesRecentsState = rememberFavoritesRecentsState(),
    modifier: Modifier = Modifier,
    localToggles: Map<String, Boolean> = emptyMap(),
    onLocalToggle: ((String, Boolean) -> Unit)? = null,
    // Tăng nonce khi mở từ nút tìm kiếm cạnh thanh tab: ô tìm tự mở rộng.
    expandNonce: Int = 0
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { GlobalSearchIndex.search(query) }
    var prefs by remember { mutableStateOf(SearchPrefsSnapshot()) }
    var mainState by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // Chưa đọc xong tb.sh state lần đầu thì MAIN/KEEP chưa ready: không hiện tắt/0 giả.
    var mainLoaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Giá trị lạc quan trong lúc chờ ghi (root/binder) để switch nhúc nhích ngay;
    // ghi lỗi thì gỡ ra (quay về giá trị thật) + toast như webroot.
    var optimistic by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    // LSPosed kết nối muộn (mở module rồi quay lại) thì đọc lại trạng thái thật.
    val serviceReady = net.rainview.colortweaks.config.XposedBridgeState.service != null
    val remoteReady = net.rainview.colortweaks.config.XposedBridgeState.remotePrefs != null
    val searching = query.isNotBlank()
    LaunchedEffect(searching, serviceReady, remoteReady) {
        if (!searching) return@LaunchedEffect
        // Pref trước (binder nhanh), trạng thái root sau để switch pref không chờ su.
        prefs = withContext(Dispatchers.IO) { readSearchPrefs(ctx) }
        mainState = withContext(Dispatchers.IO) { readMainState() }
        mainLoaded = true
    }

    fun openItem(item: SearchItem) {
        state.noteRecent(item.title)
        query = ""
        openSearchDestination(ctx, item, nav)
    }

    fun fail(title: String, optimisticKey: String) {
        optimistic = optimistic - optimisticKey
        Toast.makeText(ctx, "Không lưu được, mở mục để chỉnh", Toast.LENGTH_LONG).show()
        busy = busy - title
    }

    fun setPref(item: SearchItem, spec: SearchControlSpec, value: Int) {
        if (item.title in busy) return
        val optKey = "${spec.group}:${spec.key}"
        busy = busy + item.title
        optimistic = optimistic + (optKey to value)
        scope.launch {
            // Ghi xong đọc lại snapshot thật rồi mới xoá optimistic, tránh giá
            // trị lạc quan cũ che thay đổi từ module khác (pane giữ sống).
            val fresh = withContext(Dispatchers.IO) {
                if (writeSearchPref(ctx, spec.group, spec.key, value)) readSearchPrefs(ctx) else null
            }
            if (fresh != null) {
                prefs = fresh
                optimistic = optimistic - optKey
                busy = busy - item.title
            } else fail(item.title, optKey)
        }
    }

    fun setMain(item: SearchItem, spec: SearchControlSpec, value: Int) {
        if (item.title in busy || spec.key !in MAIN_TOGGLE_KEYS) return
        val optKey = "main:${spec.key}"
        busy = busy + item.title
        optimistic = optimistic + (optKey to value)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val r = runTb("set ${spec.key} $value")
                if (r.code == 0) mainState = readMainState()
                r.code == 0
            }
            if (ok) {
                optimistic = optimistic - optKey
                busy = busy - item.title
            } else fail(item.title, optKey)
        }
    }

    fun setKeep(item: SearchItem, value: Int) {
        if (item.title in busy) return
        busy = busy + item.title
        optimistic = optimistic + ("keep" to value)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val r = runTb("bk keep $value")
                val good = r.out.startsWith("OK")
                if (good) mainState = readMainState()
                good
            }
            if (ok) {
                optimistic = optimistic - "keep"
                busy = busy - item.title
            } else fail(item.title, "keep")
        }
    }

    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Ô tìm kiếm theo Skill COUI (v1.4.3): InputField gốc + nút Huỷ
        // khi đã ấn vào thanh tìm kiếm. Yêu thích/Gần đây chỉ hiện khi
        // đang tìm (chưa gõ chữ), không hiện sẵn thẻ ở Tổng quan nữa.
        com.quicktoolbox.kt.guard.ui.components.AppSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "Tìm tính năng trong OnePlus Ace3V…",
            modifier = Modifier.fillMaxWidth(),
            onSearchingChange = { searchExpanded = it },
            onSearch = { results.firstOrNull()?.let { openItem(it) } },
            autoExpandNonce = expandNonce,
        )
        if (searchExpanded && !searching) {
            FavoritesRecentsCard(nav, state)
        }
        if (searching) {
            SettingsCard {
                if (results.isEmpty()) {
                    Text(
                        "Không tìm thấy tính năng phù hợp",
                        fontSize = 16.sp,
                        color = AquamorphicTheme.colors.textSecondary
                    )
                }
                for (item in results) {
                    val spec = GlobalSearchControls[item.title]
                    val ready = when (spec?.kind) {
                        null -> true
                        SearchControlKind.PREF -> prefs.readyFor(spec.group)
                        SearchControlKind.LOCAL ->
                            onLocalToggle != null && spec.key in localToggles
                        SearchControlKind.MAIN, SearchControlKind.KEEP -> mainLoaded
                        else -> true
                    }
                    SearchItemRow(
                        item = item,
                        descPrefix = if (spec != null && !ready) "Mở mục để bật · " else "",
                        onOpen = { openItem(item) }
                    ) {
                        PinButton(
                            pinned = state.isFavorite(item.title),
                            title = item.title,
                            onClick = { state.toggleFavorite(item.title) },
                            small = true,
                        )
                        if (spec != null) {
                            // (v1.7.6): sao với công tắc/dropdown cách nhau
                            // 8dp — trước đây dính sát 0dp vì Row của hàng
                            // kết quả không có khoảng cách.
                            Spacer(Modifier.width(8.dp))
                            val enabled = ready && item.title !in busy
                            if (spec.options.isNotEmpty()) {
                                val current = when (spec.kind) {
                                    SearchControlKind.KEEP ->
                                        optimistic["keep"]
                                            ?: (mainState["bk_keep"]?.toIntOrNull() ?: 0)
                                    else ->
                                        optimistic["${spec.group}:${spec.key}"]
                                            ?: prefs.values["${spec.group}:${spec.key}"]
                                            ?: spec.options.first().first
                                }
                                val label = spec.options.firstOrNull { it.first == current }
                                    ?.second ?: spec.options.first().second
                                // Menu con thả xuống tại chỗ, dấu tích ở
                                // mục đang chọn (v1.4.5, Nguyễn chốt).
                                com.quicktoolbox.kt.guard.ui.components.AppDropdownButton(
                                    label = label,
                                    options = spec.options.map { it.second },
                                    selectedIndex = spec.options
                                        .indexOfFirst { it.first == current }
                                        .coerceAtLeast(0),
                                    enabled = enabled,
                                    onSelect = { index ->
                                        val value = spec.options[index].first
                                        if (spec.kind == SearchControlKind.KEEP) {
                                            setKeep(item, value)
                                        } else {
                                            setPref(item, spec, value)
                                        }
                                    },
                                )
                            } else {
                                val checked = when (spec.kind) {
                                    SearchControlKind.MAIN ->
                                        (optimistic["main:${spec.key}"]
                                            ?: if (mainState[spec.key] == "1") 1 else 0) == 1
                                    SearchControlKind.LOCAL -> localToggles[spec.key] == true
                                    else ->
                                        (optimistic["${spec.group}:${spec.key}"]
                                            ?: prefs.values["${spec.group}:${spec.key}"] ?: 0) == 1
                                }
                                // (v1.7.6): công tắc thu nhỏ 0.85 — Switch
                                // COUI không có tham số small nên bọc scale;
                                // chỉ thu nhỏ ở hàng kết quả tìm kiếm.
                                Box(Modifier.scale(0.85f).semantics(mergeDescendants = true) {
                                    contentDescription = item.title
                                }) {
                                AppSwitch(
                                    checked = checked,
                                    enabled = enabled,
                                    onCheckedChange = { next ->
                                        when (spec.kind) {
                                            SearchControlKind.MAIN ->
                                                setMain(item, spec, if (next) 1 else 0)
                                            SearchControlKind.LOCAL ->
                                                onLocalToggle?.invoke(spec.key, next)
                                            else ->
                                                setPref(item, spec, if (next) 1 else 0)
                                        }
                                    }
                                )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

}

// ---------- Tab Cài đặt ----------
private data class HealthRow(val label: String, val status: String, val detail: String)

/**
 * Tab Cài đặt native, đủ mục của sheet Cài đặt webroot.
 *
 * [onUiPrefsChanged] gọi ngay khi chủ đề/kiểu/ngôn ngữ đổi để khung đọc
 * lại [UiPrefs] và dựng lại theme; [onConfigImported] sau nhập/khôi phục cấu
 * hình thành công.
 * [favoritesState] truyền vào để nhập cấu hình xong thẻ Yêu thích đọc lại ngay.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    // Khoảng trống cuối bên trong nội dung cuộn (v1.1.9): bù cho việc bỏ
    // padding dưới của Pane để nội dung tràn xuống dưới thanh tab như Coogle.
    bottomPadding: Dp = 12.dp,
    // Khoảng chừa đầu trang trong nội dung cuộn (header phủ + kính mờ).
    topPadding: Dp = 0.dp,
    // Pane Cài đặt có đang hiện không (pane ẩn vẫn giữ composition): chỉ khi
    // đang hiện mới nhận back cho màn con Companion.
    active: Boolean = true,
    companionsNonce: Int = 0,
    refreshKey: Int = 0,
    favoritesState: FavoritesRecentsState? = null,
    onUiPrefsChanged: () -> Unit = {},
    onConfigImported: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AquamorphicTheme.colors

    var theme by remember { mutableStateOf(UiPrefs.read(ctx)["theme"]) }
    var darkStyle by remember { mutableStateOf(UiPrefs.read(ctx).darkStyle) }
    var companionsOpen by remember { mutableStateOf(false) }
    // Pending xuất/nhập cấu hình qua process death: nội dung JSON nằm ở file
    // tạm trong bộ nhớ nội bộ app (filesDir), Bundle chỉ giữ cờ/mô tả ngắn.
    // File tạm chứa cấu hình nên xoá ngay sau khi dùng/huỷ (xem các picker).
    var pendingExportReady by rememberSaveable { mutableStateOf(false) }
    var pendingExportMissing by rememberSaveable { mutableStateOf(false) }
    var pendingImportDesc by rememberSaveable { mutableStateOf<String?>(null) }
    // File nhập đang chờ mật khẩu (nội dung mã hoá nằm ở file tạm nội bộ):
    // sống qua process death để mở lại Cài đặt là hỏi mật khẩu tiếp, chưa
    // ghi đè cấu hình nào.
    var pendingImportEncrypted by rememberSaveable { mutableStateOf(false) }

    var pendingExportEncrypted by rememberSaveable { mutableStateOf(true) }
    // Thu muc cau hinh dung chung cho xuat va nhap (v1.8.8): chon mot lan,
    // nho qua cac lan mo app (quyen SAF ben vung), doi duoc. Chua chon thi
    // giu trinh chon file cu cho tung lan.
    val configFolderPrefs = remember { ctx.getSharedPreferences("config_folder", Context.MODE_PRIVATE) }
    var configFolderUri by remember { mutableStateOf(configFolderPrefs.getString("uri", null)) }
    var importFolderFiles by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    val configFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            configFolderPrefs.edit().putString("uri", uri.toString()).apply()
            configFolderUri = uri.toString()
            Toast.makeText(ctx, "Đã nhớ thư mục cấu hình cho cả xuất và nhập", Toast.LENGTH_LONG).show()
        }
    }
    fun configFolderName(): String {
        val uri = configFolderUri ?: return "Chưa chọn (chọn file từng lần)"
        val decoded = Uri.decode(uri)
        return decoded.substringAfterLast(':').substringAfterLast('/').ifBlank { decoded }
    }
    fun writeToConfigFolder(name: String, bytes: ByteArray): Boolean {
        val tree = configFolderUri?.let { Uri.parse(it) } ?: return false
        return runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree))
            val created = DocumentsContract.createDocument(
                ctx.contentResolver, docUri, "application/octet-stream", name)
                ?: error("không tạo được file")
            ctx.contentResolver.openOutputStream(created)?.use { it.write(bytes) }
                ?: error("không mở được file")
            true
        }.getOrDefault(false)
    }
    fun listConfigFolderFiles(): List<Pair<String, String>> {
        val tree = configFolderUri?.let { Uri.parse(it) } ?: return emptyList()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Pair<String, String>>()
        runCatching {
            ctx.contentResolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                ),
                null, null, null,
            )?.use { c ->
                val rows = mutableListOf<Triple<String, String, Long>>()
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (!name.endsWith(".json") && !name.endsWith(".json.enc")) continue
                    rows.add(Triple(name, DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), c.getLong(2)))
                }
                out.addAll(rows.sortedByDescending { it.third }.map { it.first to it.second })
            }
        }
        return out
    }
    LaunchedEffect(Unit) {
        // Dọn file tạm sót của phiên trước khi không còn pending tương ứng.
        withContext(Dispatchers.IO) {
            if (!pendingExportReady) pendingConfigFile(ctx, PENDING_EXPORT_FILE).delete()
            if (pendingImportDesc == null && !pendingImportEncrypted) {
                pendingConfigFile(ctx, PENDING_IMPORT_FILE).delete()
            }
            // Lưu bản sao lưu tự động định kỳ (tối đa 30 phút/lần) để máy
            // chưa từng nhập thủ công vẫn có bản để khôi phục.
            ConfigBackup.maybeSaveAutoBackup(ctx)
        }
    }
    LaunchedEffect(companionsNonce) {
        if (companionsNonce > 0) companionsOpen = true
    }
    // Vuốt cạnh/nút back hệ thống ở màn Companion về Cài đặt, không ra thẳng
    // màn chính: handler này đăng ký sau handler đóng Cài đặt của khung nên
    // được nhận trước khi Companion đang mở; đóng Companion xong back tiếp
    // mới đóng Cài đặt như cũ.
    BackHandler(enabled = companionsOpen && active) { companionsOpen = false }
    if (companionsOpen) {
        CompanionManagerScreen(
            onBack = { companionsOpen = false },
            modifier = modifier,
            embedded = true,
            topPadding = topPadding,
            bottomPadding = bottomPadding,
        )
        return
    }

    fun reloadUiState() {
        val ui = UiPrefs.read(ctx)
        theme = ui["theme"]
        darkStyle = ui.darkStyle
    }

    fun applyUiPref(key: String, value: String) {
        UiPrefs.write(ctx, key, value)
        when (key) {
            "theme" -> theme = value
            "dark_style" -> darkStyle = value
        }
        onUiPrefsChanged()
        // Ghi ngược file ui_* cho WebUI module theo (rev app mới hơn nên thắng).
        scope.launch(Dispatchers.IO) { UiPrefs.syncWithRootFiles(ctx) }
    }


    // ----- Xuất/nhập cấu hình + khôi phục sao lưu gần nhất (ConfigBackup) -----
    var configBusy by remember { mutableStateOf(false) }
    // Xuất log chẩn đoán (DiagnosticsExporter): nút riêng, không dùng chung
    // configBusy để bấm xuất log lúc đang xuất/nhập cấu hình vẫn bị chặn
    // bằng enabled, nhưng trạng thái chạy hiện riêng từng nút.
    var diagBusy by remember { mutableStateOf(false) }
    var pendingRestoreDesc by remember { mutableStateOf<String?>(null) }
    var pendingPreRestoreDesc by remember { mutableStateOf<String?>(null) }
    // Dialog mật khẩu cấu hình: xuất = đặt mật khẩu mới (nhập 2 lần),
    // nhập = mở file mã hoá. Mật khẩu không lưu ở đâu, xoá trắng sau dùng.
    var showExportPw by remember { mutableStateOf(false) }
    var showImportPw by remember { mutableStateOf(false) }
    var configPw by remember { mutableStateOf("") }
    var configPw2 by remember { mutableStateOf("") }
    var configPwError by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        // Phiên trước chết lúc đang chờ mật khẩu nhập: hỏi tiếp ngay.
        if (pendingImportEncrypted) showImportPw = true
    }

    fun afterConfigApplied(ok: Boolean, msg: String) {
        configBusy = false
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        if (ok) {
            reloadUiState()
            favoritesState?.reload()
            onUiPrefsChanged()
            onConfigImported()
            scope.launch(Dispatchers.IO) { UiPrefs.syncWithRootFiles(ctx) }
        }
    }

    // Duong nhap dung chung: file chon tay hay file trong thu muc da nho.
    fun handleImportBytes(bytes: ByteArray?) {
        scope.launch {
        if (bytes == null) {
            Toast.makeText(
                ctx,
                "Không đọc được file cấu hình, chưa ghi đè gì",
                Toast.LENGTH_LONG
            ).show()
            return@launch
        }
        if (ConfigBackup.isEncryptedExport(bytes)) {
            // Giữ bản mã hoá ở file tạm nội bộ rồi hỏi mật khẩu; sai
            // mật khẩu thì chưa ghi đè gì và được nhập lại.
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    pendingConfigFile(ctx, PENDING_IMPORT_FILE).writeBytes(bytes)
                }.isSuccess
            }
            if (!saved) {
                Toast.makeText(ctx, "Không giữ được file cấu hình tạm, chưa ghi đè gì", Toast.LENGTH_LONG).show()
                return@launch
            }
            pendingImportEncrypted = true
            configPw = ""
            configPwError = ""
            showImportPw = true
            return@launch
        }
        // File JSON cũ chưa mã hoá: nhập như trước.
        val text = bytes.toString(Charsets.UTF_8)
        val desc = ConfigBackup.describe(text)
        if (desc != null) {
            val saved = withContext(Dispatchers.IO) {
                runCatching { pendingConfigFile(ctx, PENDING_IMPORT_FILE).writeText(text) }.isSuccess
            }
            if (!saved) {
                Toast.makeText(ctx, "Không giữ được file cấu hình tạm, chưa ghi đè gì", Toast.LENGTH_LONG).show()
                return@launch
            }
        }
        if (desc == null) {
            Toast.makeText(
                ctx,
                "File không phải cấu hình của OnePlus Ace3V, chưa ghi đè gì",
                Toast.LENGTH_LONG
            ).show()
        } else {
            pendingImportDesc = desc
        }
    }
        }
    }
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        // Đọc lại bản mã hoá từ file tạm (sống qua process death lúc picker
        // mở), rồi xoá file tạm dù ghi thành công, thất bại hay huỷ.
        val wasReady = pendingExportReady
        val missingParts = pendingExportMissing
        val wasEncrypted = pendingExportEncrypted
        pendingExportReady = false
        pendingExportMissing = false
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                val f = pendingConfigFile(ctx, PENDING_EXPORT_FILE)
                val data = if (wasReady) runCatching { f.readBytes() }.getOrNull() else null
                f.delete()
                data
            }
            if (uri == null) return@launch
            if (bytes == null) {
                Toast.makeText(ctx, "Xuất cấu hình thất bại", Toast.LENGTH_LONG).show()
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use {
                        it.write(bytes)
                    } ?: error("không mở được file")
                }.isSuccess
            }
            Toast.makeText(
                ctx,
                when {
                    !ok -> "Xuất cấu hình thất bại"
                    missingParts -> "Đã xuất cấu hình, nhưng thiếu một số phần (LSPosed/root chưa sẵn sàng hoặc file chưa có)"
                    else -> if (wasEncrypted) "Đã xuất cấu hình toàn bộ app (đã mã hoá bằng mật khẩu)" else "Đã xuất cấu hình toàn bộ app (không mật khẩu)"
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val data = input.readBytes()
                        if (data.size > 64 * 1024 * 1024) null else data
                    }
                }.getOrNull()
            }
            handleImportBytes(bytes)
        }
    }
    // Duong xuat dung chung co/khong mat khau: co thu muc da nho thi ghi
    // thang vao do, chua co thi qua file tam + trinh chon noi luu nhu cu.
    fun startConfigExport(password: CharArray?) {
        configBusy = true
        Toast.makeText(
            ctx,
            if (password != null) "Đang gom và mã hoá cấu hình…" else "Đang gom cấu hình…",
            Toast.LENGTH_SHORT,
        ).show()
        scope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    val (name, json) = ConfigBackup.export(ctx)
                    val missing = runCatching {
                        val o = JSONObject(json)
                        o.has("missingRemoteGroups") || o.has("missingRootFiles")
                    }.getOrDefault(false)
                    if (password != null) {
                        Triple("$name.enc", ConfigBackup.encryptExport(json, password), missing)
                    } else {
                        Triple(name, json.toByteArray(Charsets.UTF_8), missing)
                    }
                }
            }
            password?.fill('\u0000')
            configBusy = false
            exported.onSuccess { (name, bytes, missing) ->
                val encrypted = password != null
                if (configFolderUri != null) {
                    val ok = withContext(Dispatchers.IO) { writeToConfigFolder(name, bytes) }
                    Toast.makeText(
                        ctx,
                        when {
                            !ok -> "Xuất cấu hình thất bại: không ghi được vào thư mục đã nhớ"
                            missing -> "Đã xuất cấu hình vào thư mục đã nhớ, nhưng thiếu một số phần (LSPosed/root chưa sẵn sàng hoặc file chưa có)"
                            encrypted -> "Đã xuất cấu hình mã hoá vào thư mục đã nhớ"
                            else -> "Đã xuất cấu hình không mật khẩu vào thư mục đã nhớ"
                        },
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            pendingConfigFile(ctx, PENDING_EXPORT_FILE).writeBytes(bytes)
                        }.isSuccess
                    }
                    if (saved) {
                        pendingExportReady = true
                        pendingExportMissing = missing
                        pendingExportEncrypted = encrypted
                        exportPicker.launch(name)
                    } else {
                        Toast.makeText(ctx, "Xuất cấu hình lỗi: không ghi được file tạm", Toast.LENGTH_LONG).show()
                    }
                }
            }.onFailure { e ->
                Toast.makeText(ctx, "Xuất cấu hình lỗi: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ----- Kiểm tra sức khỏe + dọn cache lời (AppHealth) -----
    var healthBusy by remember { mutableStateOf(false) }
    var healthChecked by remember { mutableStateOf(false) }
    var healthRows by remember { mutableStateOf<List<HealthRow>>(emptyList()) }
    var healthError by remember { mutableStateOf<String?>(null) }
    var cacheBytes by remember { mutableStateOf<Long?>(null) }

    // Làm mới Cài đặt (nút header/kéo xuống): đọc lại giao diện, thông
    // tin scripts và yêu thích/gần đây; cờ tắt chắc chắn qua
    // AppRefreshingState kể cả lỗi/timeout.
    fun doRefresh() {
        reloadUiState()
        favoritesState?.reload()
    }
    LaunchedEffect(refreshKey) {
        if (refreshKey > 0) doRefresh()
    }

    // Cài đặt là màn cấu hình tĩnh: không pull to refresh giả (v1.5.1),
    // nút Làm mới ở header vẫn nạp lại qua refreshKey.
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(top = topPadding + 16.dp, bottom = bottomPadding),
        // Nhịp thẻ 16/16 theo COUI 17.
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
            Text(
                "Cài đặt",
                style = COUITheme.textStyles.displayXS,
                color = COUITheme.colorScheme.labelPrimary
            )



        SettingsCard {
            SectionTitle("Giao diện")
            Spacer(Modifier.height(10.dp))
            AppSegmentedRow(
                options = listOf(
                    "auto" to "Tự động", "light" to "Sáng",
                    "dark" to "Tối", "amoled" to "AMOLED"
                ),
                selected = setOf(theme),
                modifier = Modifier.fillMaxWidth()
            ) { applyUiPref("theme", it) }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Kiểu tối",
                    style = COUITheme.textStyles.bodyS,
                    color = COUITheme.colorScheme.labelSecondary
                )
                Spacer(Modifier.height(6.dp))
                // "Theo hệ thống" chỉ chào khi hệ thống có kiểu tối để theo
                // (COUITheme.systemDarkStyle khác null, đúng Skill); còn lại
                // ghim Tăng cường/Trung bình/Nhẹ. Lưu khoá phụ dark_style,
                // mặc định system. AMOLED luôn đen tuyền bất kể lựa chọn này.
                val darkStyleOptions = buildList {
                    if (COUITheme.systemDarkStyle != null) {
                        add("system" to "Theo hệ thống")
                    }
                    add("enhanced" to "Tăng cường")
                    add("medium" to "Trung bình")
                    add("gentle" to "Nhẹ")
                }
                AppSegmentedRow(
                    options = darkStyleOptions,
                    selected = setOf(darkStyle),
                    modifier = Modifier.fillMaxWidth()
                ) { applyUiPref("dark_style", it) }
                com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                    title = "Kiểu tối",
                    guide = "Áp dụng khi giao diện tối; AMOLED luôn đen tuyền.",
                )
        }

        SettingsCard {
            SectionTitle("Cấu hình app")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = "Xuất cấu hình",
                    onClick = {
                        // Xuất luôn mã hoá bằng mật khẩu tự đặt như sao lưu
                        // ứng dụng; đặt xong mới gom + mã hoá + chọn nơi lưu.
                        configPw = ""
                        configPw2 = ""
                        configPwError = ""
                        showExportPw = true
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                    enabled = !configBusy,
                )
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = "Nhập cấu hình",
                    onClick = {
                        if (configFolderUri != null) {
                            scope.launch {
                                val files = withContext(Dispatchers.IO) { listConfigFolderFiles() }
                                if (files.isEmpty()) {
                                    Toast.makeText(
                                        ctx,
                                        "Thư mục đã nhớ chưa có file cấu hình, chọn file thủ công",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    importPicker.launch(
                                        arrayOf(
                                            "application/json", "text/plain",
                                            "application/octet-stream"
                                        )
                                    )
                                } else {
                                    importFolderFiles = files
                                }
                            }
                        } else {
                            importPicker.launch(
                                arrayOf(
                                    "application/json", "text/plain",
                                    "application/octet-stream"
                                )
                            )
                        }
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                    enabled = !configBusy,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Thư mục cấu hình: ${configFolderName()}",
                fontSize = 13.sp,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = if (configFolderUri == null) "Chọn thư mục cấu hình" else "Đổi thư mục cấu hình",
                    onClick = { configFolderPicker.launch(null) },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                    enabled = !configBusy,
                )
                if (configFolderUri != null) {
                    com.quicktoolbox.kt.guard.ui.components.AppButton(
                        label = "Bỏ thư mục",
                        onClick = {
                            configFolderPrefs.edit().remove("uri").apply()
                            configFolderUri = null
                        },
                        kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                        enabled = !configBusy,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = "Khôi phục sao lưu gần nhất",
                onClick = {
                    scope.launch {
                        val desc = withContext(Dispatchers.IO) {
                            ConfigBackup.autoBackupDescribe(ctx)
                        }
                        if (desc == null) {
                            Toast.makeText(
                                ctx,
                                "Chưa có bản sao lưu tự động nào",
                                Toast.LENGTH_LONG
                            ).show()
                        } else pendingRestoreDesc = desc
                    }
                },
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                enabled = !configBusy,
            )
            Spacer(Modifier.height(8.dp))
            // Trạng thái lưu ngay trước lần khôi phục bản tự động gần
            // nhất (v1.8.7): khôi phục nhầm vẫn quay lại được.
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = "Khôi phục trạng thái trước lần khôi phục gần nhất",
                onClick = {
                    scope.launch {
                        val desc = withContext(Dispatchers.IO) {
                            ConfigBackup.preRestoreDescribe(ctx)
                        }
                        if (desc == null) {
                            Toast.makeText(
                                ctx,
                                "Chưa có bản trạng thái trước khôi phục nào",
                                Toast.LENGTH_LONG
                            ).show()
                        } else pendingPreRestoreDesc = desc
                    }
                },
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                enabled = !configBusy,
            )
            Spacer(Modifier.height(8.dp))
            // Xuất log chẩn đoán (v1.8.4): gom logcat + fw/backup/ab.log +
            // nhật ký hoạt động + bản xuất cấu hình hiện tại vào một file
            // .txt trong /sdcard/Download, rồi mở share sheet để gửi.
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = if (diagBusy) "Đang xuất log…" else "Xuất log chẩn đoán",
                onClick = {
                    diagBusy = true
                    Toast.makeText(ctx, "Đang gom log chẩn đoán…", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { DiagnosticsExporter.export(ctx) }
                        }
                        diagBusy = false
                        result.onSuccess { file ->
                            ActivityLog.record(
                                ctx, ActivityLog.SRC_APP,
                                "Đã xuất log chẩn đoán (${file.name})"
                            )
                            Toast.makeText(
                                ctx,
                                "Đã xuất log chẩn đoán: ${file.name}",
                                Toast.LENGTH_LONG
                            ).show()
                            DiagnosticsExporter.share(ctx, file)
                        }.onFailure { e ->
                            Toast.makeText(
                                ctx,
                                "Xuất log chẩn đoán lỗi: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                enabled = !diagBusy && !configBusy,
            )
        }

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Companion đi kèm")
                com.quicktoolbox.kt.guard.ui.components.InfoIconButton(
                    title = "Companion đi kèm",
                    guide = "Cài hoặc xoá Video Engine và lõi chặn quảng cáo, từng cái hoặc tất cả",
                )
            }
            Spacer(Modifier.height(10.dp))
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = "Mở Companion đi kèm",
                onClick = { companionsOpen = true },
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
            )
        }

        SettingsCard {
            SectionTitle("Kiểm tra sức khỏe app")
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (healthBusy) {
                    com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
                }
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = when {
                            healthBusy -> "Đang kiểm tra…"
                            healthChecked -> "Kiểm tra lại"
                            else -> "Kiểm tra ngay"
                        },
                    onClick = {
                        healthBusy = true
                        healthError = null
                        scope.launch {
                            val json = withContext(Dispatchers.IO) {
                                runCatching { AppHealth.check(ctx) }.getOrElse { e ->
                                    JSONObject()
                                        .put("rows", JSONArray())
                                        .put("error", e.message ?: "lỗi")
                                        .toString()
                                }
                            }
                            healthBusy = false
                            healthChecked = true
                            runCatching {
                                val d = JSONObject(json)
                                val rows = d.optJSONArray("rows") ?: JSONArray()
                                healthRows = List(rows.length()) { i ->
                                    val r = rows.optJSONObject(i) ?: JSONObject()
                                    HealthRow(
                                        r.optString("label"),
                                        r.optString("status"),
                                        r.optString("detail")
                                    )
                                }
                                val cb = d.optLong("cacheBytes", -1L)
                                cacheBytes = if (cb >= 0L) cb else null
                                if (healthRows.isEmpty()) {
                                    healthError = d.optString("error")
                                        .ifBlank { "Không đọc được kết quả kiểm tra." }
                                }
                            }.onFailure {
                                healthRows = emptyList()
                                healthError = "Không đọc được kết quả kiểm tra."
                            }
                        }
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                    enabled = !healthBusy,
                )
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = cacheBytes?.let { cb ->
                            val mb = cb / 1048576.0
                            val size = if (mb >= 0.1) {
                                String.format(Locale.US, "%.1f MB", mb)
                            } else "${(cb / 1024.0).roundToInt()} KB"
                            "Dọn cache lời ($size)"
                        } ?: "Dọn cache lời",
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { AppHealth.clearLyricCache(ctx) }
                            Toast.makeText(
                                ctx,
                                "Đã gửi lệnh dọn cache lời bài hát",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                )
            }
            if (healthBusy) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Đang kiểm tra root, LSPosed, phạm vi, Video Engine, nguồn lời và cache…",
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }
            if (healthRows.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                for (row in healthRows) {
                    val (mark, markColor) = when (row.status) {
                        "ok" -> "✓" to colors.success
                        "warn" -> "!" to colors.warning
                        "bad" -> "✕" to colors.danger
                        else -> "•" to colors.textSecondary
                    }
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(mark, fontSize = 16.sp, color = markColor, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${row.label}: ${row.detail}",
                            fontSize = 13.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }
            healthError?.let { err ->
                Spacer(Modifier.height(10.dp))
                Text(err, fontSize = 13.sp, color = colors.danger)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // ----- Chon file cau hinh trong thu muc da nho -----
    importFolderFiles?.let { files ->
        AppDialog(
            title = "Nhập cấu hình từ thư mục đã nhớ",
            summary = "Chọn file cấu hình muốn nhập, mới nhất ở trên.",
            onDismiss = { importFolderFiles = null },
            negativeText = "Huỷ",
            onNegative = { importFolderFiles = null },
            neutralText = "Chọn file khác",
            onNeutral = {
                importFolderFiles = null
                importPicker.launch(
                    arrayOf("application/json", "text/plain", "application/octet-stream")
                )
            },
            customContent = {
                Column {
                    for ((name, uriText) in files.take(20)) {
                        Text(
                            name,
                            fontSize = 14.sp,
                            color = AquamorphicTheme.colors.textPrimary,
                            modifier = Modifier.fillMaxWidth()
                                .clickable {
                                    importFolderFiles = null
                                    scope.launch {
                                        val bytes = withContext(Dispatchers.IO) {
                                            runCatching {
                                                ctx.contentResolver.openInputStream(Uri.parse(uriText))?.use { input ->
                                                    val data = input.readBytes()
                                                    if (data.size > 64 * 1024 * 1024) null else data
                                                }
                                            }.getOrNull()
                                        }
                                        handleImportBytes(bytes)
                                    }
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }

    // ----- Đặt mật khẩu xuất cấu hình (mã hoá như sao lưu ứng dụng) -----
    if (showExportPw) {
        AppDialog(
            title = "Đặt mật khẩu xuất cấu hình",
            summary = "Đặt mật khẩu thì file được mã hoá, reset máy vẫn nhập lại " +
                "được bằng mật khẩu, quên mật khẩu là không mở được. " +
                "Không muốn mật khẩu thì chọn Xuất không mật khẩu.",
            onDismiss = { showExportPw = false; configPw = ""; configPw2 = "" },
            negativeText = "Huỷ",
            onNegative = { showExportPw = false; configPw = ""; configPw2 = "" },
            positiveText = "Xuất có mật khẩu",
            onPositive = {
                when {
                    configPw.length < 8 ->
                        configPwError = "Mật khẩu cần tối thiểu 8 ký tự."
                    configPw != configPw2 ->
                        configPwError = "Hai lần nhập mật khẩu không khớp."
                    else -> {
                        val password = configPw.toCharArray()
                        showExportPw = false
                        configPw = ""
                        configPw2 = ""
                        configPwError = ""
                        startConfigExport(password)
                    }
                }
            },
            neutralText = "Xuất không mật khẩu",
            onNeutral = {
                showExportPw = false
                configPw = ""
                configPw2 = ""
                configPwError = ""
                startConfigExport(null)
            },
            customContent = {
                Column {
                    AppTextField(
                        value = configPw,
                        onValueChange = { configPw = it },
                        label = "Mật khẩu",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        password = true,
                    )
                    Spacer(Modifier.height(10.dp))
                    AppTextField(
                        value = configPw2,
                        onValueChange = { configPw2 = it },
                        label = "Nhập lại mật khẩu",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        password = true,
                    )
                    if (configPwError.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            configPwError,
                            fontSize = 13.sp,
                            color = AquamorphicTheme.colors.danger
                        )
                    }
                }
            },
        )
    }

    // ----- Nhập mật khẩu mở cấu hình mã hoá -----
    if (showImportPw) {
        fun cancelImportPw() {
            showImportPw = false
            configPw = ""
            configPwError = ""
            pendingImportEncrypted = false
            scope.launch(Dispatchers.IO) { pendingConfigFile(ctx, PENDING_IMPORT_FILE).delete() }
        }
        AppDialog(
            title = "Nhập mật khẩu cấu hình",
            summary = "File cấu hình này đã mã hoá bằng mật khẩu. " +
                "Sai mật khẩu sẽ dừng an toàn, chưa ghi đè cấu hình nào.",
            onDismiss = { cancelImportPw() },
            negativeText = "Huỷ",
            onNegative = { cancelImportPw() },
            positiveText = "Mở cấu hình",
            positiveEnabled = !configBusy,
            onPositive = {
                if (configPw.isEmpty()) {
                    configPwError = "Hãy nhập mật khẩu."
                } else {
                    val password = configPw.toCharArray()
                    configBusy = true
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                val f = pendingConfigFile(ctx, PENDING_IMPORT_FILE)
                                val text = ConfigBackup.decryptExport(
                                    f.readBytes(), password
                                )
                                val desc = ConfigBackup.describe(text)
                                    ?: error("File giải mã không phải cấu hình của OnePlus Ace3V")
                                // Đúng mật khẩu + đúng cấu hình mới thay file
                                // tạm mã hoá bằng JSON để bước xác nhận nhập.
                                f.writeText(text)
                                desc
                            }
                        }
                        password.fill('\u0000')
                        configBusy = false
                        outcome.onSuccess { desc ->
                            showImportPw = false
                            configPw = ""
                            configPwError = ""
                            pendingImportEncrypted = false
                            pendingImportDesc = desc
                        }.onFailure { e ->
                            // Sai mật khẩu/file hỏng: giữ nguyên cấu hình
                            // hiện tại, giữ file mã hoá để nhập lại.
                            configPwError = if (e is BackupCrypto.WrongPasswordException) {
                                "Sai mật khẩu, chưa ghi đè gì. Hãy nhập lại."
                            } else {
                                "Không mở được file cấu hình: ${e.message}. Chưa ghi đè gì."
                            }
                        }
                    }
                }
            },
            customContent = {
                Column {
                    AppTextField(
                        value = configPw,
                        onValueChange = { configPw = it },
                        label = "Mật khẩu",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        password = true,
                    )
                    if (configPwError.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            configPwError,
                            fontSize = 13.sp,
                            color = AquamorphicTheme.colors.danger
                        )
                    }
                }
            },
        )
    }

    // ----- Xác nhận nhập cấu hình (tự sao lưu hiện tại trước khi ghi đè) -----
    pendingImportDesc?.let { desc ->
        fun clearPendingImport() {
            pendingImportDesc = null
            pendingImportEncrypted = false
            scope.launch(Dispatchers.IO) { pendingConfigFile(ctx, PENDING_IMPORT_FILE).delete() }
        }
        val doImport: () -> Unit = {
            pendingImportDesc = null
            configBusy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    val f = pendingConfigFile(ctx, PENDING_IMPORT_FILE)
                    val text = runCatching { f.readText() }.getOrNull()
                    f.delete()
                    when {
                        text == null -> ConfigBackup.Result(
                            false, "Không đọc được file cấu hình tạm, đã huỷ nhập"
                        )
                        !ConfigBackup.saveAutoBackup(ctx) -> ConfigBackup.Result(
                            false,
                            "Không sao lưu được cấu hình hiện tại, đã huỷ nhập để an toàn"
                        )
                        else -> ConfigBackup.import(ctx, text)
                    }
                }
                afterConfigApplied(result.ok, result.msg)
            }
        }
        // OverlayDialog COUI qua AppDialog (shell chính đã có
        // CouiOverlayHost); ghi đè là nguy hiểm nên nút ở neutral màu
        // error, dialog tương đương.
        AppDialog(
            title = "Nhập cấu hình?",
            summary = "$desc\nCấu hình hiện tại sẽ tự sao lưu trước khi ghi đè.",
            onDismiss = { clearPendingImport() },
            negativeText = "Huỷ",
            onNegative = { clearPendingImport() },
            neutralText = "Nhập và ghi đè",
            onNeutral = doImport,
        )
    }

    // ----- Xác nhận khôi phục sao lưu gần nhất -----
    pendingRestoreDesc?.let { desc ->
        val doRestore: () -> Unit = {
            pendingRestoreDesc = null
            configBusy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    ConfigBackup.restoreAutoBackup(ctx)
                }
                afterConfigApplied(result.ok, result.msg)
            }
        }
        AppDialog(
            title = "Khôi phục sao lưu gần nhất?",
            summary = "$desc\nBản sao lưu tự động được giữ nguyên sau khi khôi phục; cấu hình hiện tại được lưu riêng để quay lại nếu khôi phục nhầm.",
            onDismiss = { pendingRestoreDesc = null },
            negativeText = "Huỷ",
            onNegative = { pendingRestoreDesc = null },
            neutralText = "Khôi phục",
            onNeutral = doRestore,
        )
    }
    // ----- Xác nhận khôi phục trạng thái trước lần khôi phục gần nhất -----
    pendingPreRestoreDesc?.let { desc ->
        val doRestore: () -> Unit = {
            pendingPreRestoreDesc = null
            configBusy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    ConfigBackup.restorePreRestoreBackup(ctx)
                }
                afterConfigApplied(result.ok, result.msg)
            }
        }
        AppDialog(
            title = "Khôi phục trạng thái trước khôi phục?",
            summary = "$desc\nCấu hình hiện tại sẽ được lưu lại trước khi ghi đè, " +
                "nên vẫn quay lại được.",
            onDismiss = { pendingPreRestoreDesc = null },
            negativeText = "Huỷ",
            onNegative = { pendingPreRestoreDesc = null },
            neutralText = "Khôi phục",
            onNeutral = doRestore,
        )
    }
}

// File tạm pending xuất/nhập cấu hình: chỉ trong bộ nhớ nội bộ app, xoá sau dùng/huỷ.
private const val PENDING_EXPORT_FILE = "pending_config_export.json"
private const val PENDING_IMPORT_FILE = "pending_config_import.json"

private fun pendingConfigFile(ctx: Context, name: String): File =
    File(ctx.applicationContext.filesDir, name)
