package com.quicktoolbox.kt.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.quicktoolbox.kt.guard.ui.components.AppSegmentedRow
import net.rainview.colortweaks.ui.screens.CompanionManagerScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.AppHealth
import com.quicktoolbox.kt.ConfigBackup
import com.quicktoolbox.kt.RootShell
import com.quicktoolbox.kt.ScriptInstaller
import com.quicktoolbox.kt.UiPrefs
import com.quicktoolbox.kt.UpdateManager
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
 *    HSV 3 thanh lưu bền/ngôn ngữ, nhập zip giao diện-scripts, xuất/nhập cấu
 *    hình + khôi phục sao lưu gần nhất, kiểm tra sức khỏe + dọn cache lời).
 *
 * Đích mở của kết quả tìm kiếm: module (Guard/Fluid/FCMfix/Coogle/ColorTweaks
 * đúng route+tab) tự mở trong file này như Bridge.open*Route; các đích thuộc
 * tab app chính (tab/fw/ab/mr/log/settings/power) đi qua [SearchNavCallbacks]
 * vì tab đó do khung app chính sở hữu.
 *
 * Lưu trữ giữ nguyên khoá cũ: qt_ui_shared qua [UiPrefs] (theme/style/accent/
 * lang + accent_custom/favorites/recents, đi kèm xuất/nhập cấu hình), file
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
        SearchItem("Cài đặt giao diện", "OnePlus Ace3V", "Chủ đề sáng/tối/AMOLED, kiểu M3/COUI, màu nhấn và ngôn ngữ", "settings theme dark amoled accent language cai dat giao dien mau", "settings", "", ""),
        SearchItem("Xuất và nhập cấu hình", "OnePlus Ace3V", "Sao lưu và khôi phục cài đặt toàn bộ app bằng file JSON", "export import backup restore config settings xuat nhap cau hinh sao luu khoi phuc", "settings", "", ""),
        SearchItem("Yêu thích và gần đây", "Tổng quan", "Tính năng đã ghim và mở gần đây ở đầu tab Tổng quan", "favorites recent pinned yeu thich gan day ghim", "tab", "home", ""),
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
        SearchItem("Sao lưu ứng dụng", "Ứng dụng", "Sao lưu Data, APK, quyền hoặc toàn bộ ứng dụng", "backup app data apk permission sao luu ung dung", "ab", "bk", ""),
        SearchItem("Khôi phục ứng dụng", "Ứng dụng", "Khôi phục Data, APK, quyền hoặc toàn bộ từ bản sao lưu", "restore app data apk permission khoi phuc ung dung", "ab", "rs", ""),
        SearchItem("Sao lưu gồm bộ nhớ ngoài", "Ứng dụng", "Gồm Android/data, Android/media và Android/obb khi phù hợp", "external storage android data media obb bo nho ngoai", "ab", "bk", ""),
        SearchItem("Hiện cả app hệ thống khi sao lưu", "Ứng dụng", "Liệt kê thêm ứng dụng hệ thống trong danh sách sao lưu", "system apps backup ung dung he thong", "ab", "bk", ""),
        SearchItem("Xoá bản sao lưu ứng dụng", "Ứng dụng", "Xoá snapshot sao lưu ứng dụng đã chọn", "delete app backup snapshot xoa ban sao luu", "ab", "rs", ""),
        SearchItem("Backup module root", "Module", "Sao lưu cấu hình LSPosed, script, allowlist và APK module", "backup root module lsposed kernelsu sao luu module", "mr", "bk", ""),
        SearchItem("Khôi phục module root", "Module", "Khôi phục cấu hình và module root từ bản backup", "restore root module lsposed khoi phuc module", "mr", "rs", ""),
        SearchItem("Tự động backup module sau khởi động", "Module", "Backup đúng một lần sau khi máy khởi động và mở khoá", "auto backup boot tu dong sao luu khoi dong", "mr", "bk", ""),
        SearchItem("Số bản backup module giữ lại", "Module", "Giới hạn số bản backup module root mới nhất", "keep backup count so ban giu lai", "mr", "bk", ""),
        SearchItem("Mở thư mục backup module", "Module", "Mở thư mục chứa các file backup module root", "open backup folder thu muc sao luu module", "mr", "bk", ""),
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
        SearchItem("Bật FCMfix", "FCMfix", "Công tắc tổng FCMfix: tắt thì ngừng sửa thông báo đẩy và ngừng giữ kết nối FCM", "fcmfix master switch enabled bat tat cong tac tong fcm", "fcm", "", ""),
        SearchItem("Tự cho phép FCM", "FCMfix", "Tự cho phép ứng dụng có FCM nhận thông báo đẩy", "auto allow fcm tu cho phep thong bao", "fcm", "", ""),
        SearchItem("Giữ thông báo, không tự dọn", "FCMfix", "Không để ColorOS tự xoá thông báo của ứng dụng", "keep notifications disable auto clean giu thong bao", "fcm", "", ""),
        SearchItem("Gồm IceBox khi tắt ứng dụng", "FCMfix", "Áp dụng sửa FCM cả với ứng dụng bị IceBox tắt", "icebox disable app fcm", "fcm", "", ""),
        SearchItem("ColorTweaks", "Premium", "Tùy biến ColorOS, InxLocker, tải xuống và cập nhật app", "colortweaks tuy bien coloros premium", "ct", "home", ""),
        SearchItem("Khung hệ thống", "ColorTweaks", "Tính năng hook System Framework của ColorOS", "system framework khung he thong", "ct", "system", ""),
        SearchItem("Bỏ popup mở ứng dụng", "ColorTweaks · Khung hệ thống", "Bỏ xác nhận “XX muốn mở XX” khi khởi chạy ứng dụng", "disable app start confirm popup mo ung dung", "ct", "system", ""),
        SearchItem("Bỏ popup mở chương trình nhỏ", "ColorTweaks · Khung hệ thống", "Bỏ xác nhận khi mở mini program/chương trình nhỏ", "disable mini program confirm popup chuong trinh nho", "ct", "system", ""),
        SearchItem("Cài đặt ColorOS", "ColorTweaks", "Tính năng trong ứng dụng Cài đặt hệ thống", "settings scope cai dat coloros", "ct", "settings", ""),
        SearchItem("Mặc định hiện ứng dụng hệ thống", "ColorTweaks · Cài đặt", "Hiện app hệ thống ở trang Quản lý ứng dụng", "show system apps app manager hien ung dung he thong", "ct", "settings", ""),
        SearchItem("Hiện dung lượng ứng dụng", "ColorTweaks · Cài đặt", "Hiện dung lượng lưu trữ ở trang Quản lý ứng dụng", "show app size storage dung luong ung dung", "ct", "settings", ""),
        SearchItem("Tắt ứng dụng không cần mật khẩu", "ColorTweaks · Cài đặt", "Bỏ xác nhận mật khẩu khi tắt ứng dụng", "disable app without password tat ung dung mat khau", "ct", "settings", ""),
        SearchItem("Mục Cập nhật phần mềm", "ColorTweaks · Cài đặt", "Điều khiển hiển thị mục cập nhật trong Hệ thống và cập nhật", "software update entry cap nhat phan mem", "ct", "settings", ""),
        SearchItem("Hiển thị thẻ phiên bản ColorOS", "ColorTweaks · Cài đặt", "Điều khiển thẻ phiên bản ở Giới thiệu thiết bị", "version card about device the phien ban gioi thieu thiet bi", "ct", "settings", ""),
        SearchItem("Cài đặt module ColorTweaks", "ColorTweaks", "Chủ đề, ngôn ngữ, sao lưu cấu hình và thông tin module", "module settings theme language backup config cai dat module", "ct", "moduleSettings", ""),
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
        SearchItem("Tải xuống & Cập nhật", "ColorTweaks", "Tải file nhiều đoạn và theo dõi bản mới từ GitHub", "downloads updates tai xuong cap nhat", "ct", "downloads", "downloads"),
        SearchItem("Thêm link tải xuống", "Tải xuống & Cập nhật", "Dán link file, video hoặc kho GitHub; app tự nhận diện", "add link paste url them link dan link", "ct", "downloads", "downloads"),
        SearchItem("Tải file nhiều đoạn", "Tải xuống & Cập nhật", "Tải link trực tiếp nhiều đoạn, tạm dừng và tải tiếp", "direct download multi segment resume idm tai file nhieu doan", "ct", "downloads", "downloads"),
        SearchItem("Tải video Facebook, TikTok, YouTube", "Tải xuống & Cập nhật", "Tải video bằng Video Engine và chọn chất lượng", "download video facebook tiktok youtube yt-dlp tai video", "ct", "downloads", "downloads"),
        SearchItem("Tải luồng phim HLS/DASH", "Tải xuống & Cập nhật", "Dán link luồng .m3u8/.mpd của trang phim, chọn chất lượng", "hls dash m3u8 mpd stream movie phim luong tai luong", "ct", "downloads", "downloads"),
        SearchItem("Video Engine", "Tải xuống & Cập nhật", "Companion riêng chứa yt-dlp, Python và FFmpeg để tải video", "video engine companion yt-dlp ffmpeg python", "ct", "downloads", "settings"),
        SearchItem("Cài hoặc cập nhật Video Engine", "Tải xuống & Cập nhật", "Cài companion tải video, kiểm tra bản mới hoặc gỡ companion", "install update uninstall companion cai cap nhat go video engine", "ct", "downloads", "settings"),
        SearchItem("Cập nhật yt-dlp", "Tải xuống & Cập nhật", "Cập nhật bộ tải video theo kênh stable hoặc nightly", "update yt-dlp stable nightly cap nhat bo tai", "ct", "downloads", "settings"),
        SearchItem("Đăng nhập Facebook", "Tải xuống & Cập nhật", "Đăng nhập tài khoản Facebook để tải video cần đăng nhập", "login facebook account dang nhap tai khoan cookie", "ct", "downloads", "settings"),
        SearchItem("Cập nhật ứng dụng từ GitHub", "Tải xuống & Cập nhật", "Theo dõi GitHub Releases và tải APK bản mới", "github releases update apk cap nhat ung dung", "ct", "downloads", "updates"),
        SearchItem("Theo dõi kho GitHub", "Tải xuống & Cập nhật", "Thêm owner/repo để kiểm tra bản phát hành mới", "track github repository owner repo theo doi kho", "ct", "downloads", "updates"),
        SearchItem("Bật kiểm tra cập nhật từng kho GitHub", "Tải xuống & Cập nhật", "Công tắc kiểm tra cập nhật riêng cho từng repo đang theo dõi", "github repo check enabled switch cong tac kiem tra cap nhat tung kho repo", "ct", "downloads", "updates"),
        SearchItem("Gồm bản thử nghiệm GitHub", "Tải xuống & Cập nhật", "Theo dõi cả bản pre-release của từng kho GitHub", "github prerelease include beta gom ban thu nghiem pre-release repo", "ct", "downloads", "updates"),
        SearchItem("Liên kết ứng dụng với kho GitHub", "Tải xuống & Cập nhật", "Gắn repo đang theo dõi với ứng dụng đã cài để so phiên bản", "link app github repo lien ket ung dung kho", "ct", "downloads", "updates"),
        SearchItem("Chọn file APK từ GitHub Release", "Tải xuống & Cập nhật", "Chọn file APK khi bản phát hành GitHub có nhiều file", "choose apk asset github release chon file apk", "ct", "downloads", "updates"),
        SearchItem("Bỏ theo dõi kho GitHub", "Tải xuống & Cập nhật", "Ngừng theo dõi một repo và xoá khỏi danh sách cập nhật", "remove untrack github repo bo theo doi kho xoa repo", "ct", "downloads", "updates"),
        SearchItem("File đã tải xong", "Tải xuống & Cập nhật", "Mở, cài đặt, chia sẻ, giải nén hoặc xoá file đã tải", "completed downloads done file da tai xong", "ct", "downloads", "done"),
        SearchItem("Giải nén ZIP", "Tải xuống & Cập nhật", "Giải nén ZIP đã tải vào Download/OnePlusAce3V", "unzip extract zip giai nen", "ct", "downloads", "done"),
        SearchItem("Kiểm tra chữ ký APK", "Tải xuống & Cập nhật", "Kiểm tra package và chữ ký APK trước khi cài", "apk signature verify package kiem tra chu ky", "ct", "downloads", "settings"),
        SearchItem("Cài đặt tải xuống", "Tải xuống & Cập nhật", "Wi-Fi, số đoạn tải, thư mục lưu, tự cài APK và tự giải nén", "download settings wifi segments folder cai dat tai xuong", "ct", "downloads", "settings"),
        SearchItem("Chỉ tải bằng Wi-Fi", "Tải xuống & Cập nhật", "Không tải file/video bằng dữ liệu di động", "wifi only mobile data chi tai wifi", "ct", "downloads", "settings"),
        SearchItem("Số đoạn tải song song", "Tải xuống & Cập nhật", "Chia file thành 1, 2, 4, 8 hoặc 16 đoạn tải cùng lúc", "segments parallel connections so doan tai song song", "ct", "downloads", "settings"),
        SearchItem("Tự mở trình cài đặt sau khi tải APK", "Tải xuống & Cập nhật", "Tải xong APK thì mở trình cài đặt đã chọn trong InxLocker", "auto install apk installer tu cai dat", "ct", "downloads", "settings"),
        SearchItem("Tự giải nén ZIP sau khi tải", "Tải xuống & Cập nhật", "Tải xong ZIP thì tự giải nén vào Download/OnePlusAce3V", "auto unzip extract zip tu giai nen", "ct", "downloads", "settings"),
        SearchItem("Kiểm tra cập nhật khi mở mục", "Tải xuống & Cập nhật", "Mở Tải xuống & Cập nhật thì kiểm tra GitHub nếu dữ liệu đã cũ", "check updates on open kiem tra cap nhat khi mo", "ct", "downloads", "settings"),
        SearchItem("Lời bài hát Fluid Cloud", "Premium", "Hiện lời đồng bộ trên viên nang Fluid Cloud gốc", "fluid cloud lyrics color lyric loi bai hat dynamic island nhac tuy bien customize", "fluid", "", ""),
        SearchItem("Hiện lời trên Fluid Cloud", "Premium", "Bật hiện lời bài hát khi đang phát nhạc", "show lyrics fluid cloud bat loi bai hat", "fluid", "", ""),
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
 * MAIN = tb.sh set <key> 0/1, LOCAL = switch của tab Ứng dụng (extSw/sysSw),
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
 * Đích thuộc tab app chính do khung sở hữu. [onOpenTab] nhận home/sys/net/ab/mr,
 * [onOpenAppBackup] nhận bk/rs, [onOpenModuleBackup] nhận bk/rs,
 * [onOpenLog] nhận all/ui/fw/bk/ab. [onOpenModule] tuỳ chọn: trả true nếu
 * khung tự mở module (guard/fcm/coogle/fluid/ct), null/false thì file này tự
 * mở đúng activity/route như Bridge.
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
        "log" -> nav.onOpenLog(item.arg.ifBlank { "all" })
        "settings" -> if (item.arg == "companions") nav.onOpenCompanions() else nav.onOpenSettings()
        "power" -> nav.onOpenPower()
        "guard", "fcm", "coogle", "fluid", "ct" -> {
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
                .takeIf { it in setOf("home", "downloads", "inxlocker", "luckytool", "system", "settings", "modulesettings", "maintenance", "statusbarhider", "adblock", "companions", "credits") }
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
    val padV = if (compact) 10.dp else if (colors.isCoui) 16.dp else 14.dp
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.Card(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(Modifier.padding(horizontal = padH, vertical = padV)) { content() }
        }
        return
    }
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
    if (AquamorphicTheme.colors.isCoui && !compact) {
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
            Text(item.title, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(
                descPrefix + item.desc,
                fontSize = 13.sp,
                color = colors.textSecondary
            )
            Text(item.module, fontSize = 12.sp, color = colors.primary)
        }
        trailing()
    }
}

@Composable
private fun PinButton(pinned: Boolean, title: String, onClick: () -> Unit) {
    val colors = AquamorphicTheme.colors
    IconButton(onClick = onClick) {
        Icon(
            Icons.Filled.Star,
            contentDescription = if (pinned) "Bỏ ghim $title" else "Ghim vào Yêu thích: $title",
            tint = if (pinned) colors.primary else colors.textSecondary.copy(alpha = 0.45f)
        )
    }
}

/**
 * Thẻ Yêu thích/Gần đây ở Tổng quan: hiện cả hai mục khi có dữ liệu. Yêu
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
                TextButton(onClick = { showAllFavorites = !showAllFavorites }) {
                    Text(if (showAllFavorites) "Thu gọn" else "Xem tất cả (${favItems.size})")
                }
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
 * Ô tìm kiếm tính năng toàn app ở đầu Tổng quan.
 *
 * [localToggles]/[onLocalToggle]: switch của tab Ứng dụng (khoá "extSw" =
 * Sao lưu gồm bộ nhớ ngoài, "sysSw" = Hiện cả app hệ thống khi sao lưu) do
 * tab đó sở hữu trạng thái; không truyền thì hai switch này bị tắt và hàng
 * hiện "Mở mục để bật", như webroot khi phần tử đích chưa có.
 */
@Composable
fun GlobalSearchSection(
    nav: SearchNavCallbacks,
    state: FavoritesRecentsState = rememberFavoritesRecentsState(),
    modifier: Modifier = Modifier,
    localToggles: Map<String, Boolean> = emptyMap(),
    onLocalToggle: ((String, Boolean) -> Unit)? = null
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
    var selectTitle by remember { mutableStateOf<String?>(null) }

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

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (query.isEmpty()) null else {
                {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Xoá tìm kiếm",
                            modifier = Modifier.size(20.dp))
                    }
                }
            },
            placeholder = { Text("Tìm tính năng trong OnePlus Ace3V…") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = { results.firstOrNull()?.let { openItem(it) } }
            )
        )
        if (searching) {
            SettingsCard {
                if (results.isEmpty()) {
                    Text(
                        "Không tìm thấy tính năng phù hợp",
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
                            title = item.title
                        ) { state.toggleFavorite(item.title) }
                        if (spec != null) {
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
                                TextButton(
                                    onClick = { selectTitle = item.title },
                                    enabled = enabled
                                ) { Text("$label ▾") }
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
                                Box(Modifier.semantics(mergeDescendants = true) {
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

    // Hộp chọn cho select trực tiếp (thay <select> của webroot).
    val selectItem = selectTitle?.let { GlobalSearchIndex.byTitle(it) }
    val selectSpec = selectTitle?.let { GlobalSearchControls[it] }
    if (selectItem != null && selectSpec != null && selectSpec.options.isNotEmpty()) {
        val current = when (selectSpec.kind) {
            SearchControlKind.KEEP ->
                optimistic["keep"] ?: (mainState["bk_keep"]?.toIntOrNull() ?: 0)
            else ->
                optimistic["${selectSpec.group}:${selectSpec.key}"]
                    ?: prefs.values["${selectSpec.group}:${selectSpec.key}"]
                    ?: selectSpec.options.first().first
        }
        AlertDialog(
            onDismissRequest = { selectTitle = null },
            title = { Text(selectItem.title) },
            text = {
                Column {
                    for ((value, label) in selectSpec.options) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    selectTitle = null
                                    if (selectSpec.kind == SearchControlKind.KEEP) {
                                        setKeep(selectItem, value)
                                    } else {
                                        setPref(selectItem, selectSpec, value)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (value == current) "●" else "○",
                                color = AquamorphicTheme.colors.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label, color = AquamorphicTheme.colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectTitle = null }) { Text("Huỷ") }
            }
        )
    }
}

// ---------- Tab Cài đặt ----------
private val ACC_PRESETS = listOf(
    "" to "Mặc định", "3482ff" to "Xanh dương", "7c4dff" to "Tím", "e91e63" to "Hồng",
    "f2433a" to "Đỏ", "ff7a00" to "Cam", "f5b400" to "Vàng", "16a34a" to "Xanh lá",
    "00b8a9" to "Ngọc"
)

private fun accentColor(hex: String): Color? =
    if (Regex("^[0-9a-f]{6}$").matches(hex)) Color(0xFF000000L or hex.toLong(16)) else null

private fun readAccentCustom(ctx: Context): String {
    val raw = ctx.applicationContext
        .getSharedPreferences("qt_ui_shared", Context.MODE_PRIVATE)
        .getString("accent_custom", "") ?: ""
    return if (Regex("^[0-9a-f]{6}$").matches(raw)) raw else ""
}

/** hex 6 ký tự -> HSV (h 0..360, s/v 0..1), chép hexToHsv của webroot. */
private fun hexToHsv(hex: String): Triple<Float, Float, Float> {
    val n = hex.toInt(16)
    val r = ((n shr 16) and 255) / 255f
    val g = ((n shr 8) and 255) / 255f
    val b = (n and 255) / 255f
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    var hue = 0f
    if (d > 0f) {
        hue = when (mx) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
    }
    if (hue < 0f) hue += 360f
    return Triple(hue, if (mx == 0f) 0f else d / mx, mx)
}

/** HSV -> hex 6 ký tự, chép hsvToHex của webroot. */
private fun hsvToHex(h: Float, s: Float, v: Float): String {
    val hue = ((h % 360f) + 360f) % 360f
    val c = v * s
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = v - c
    var r = 0f; var g = 0f; var b = 0f
    when {
        hue < 60f -> { r = c; g = x }
        hue < 120f -> { r = x; g = c }
        hue < 180f -> { g = c; b = x }
        hue < 240f -> { g = x; b = c }
        hue < 300f -> { r = x; b = c }
        else -> { r = c; b = x }
    }
    fun q(t: Float): String = ((t + m) * 255f).roundToInt().coerceIn(0, 255)
        .toString(16).padStart(2, '0')
    return q(r) + q(g) + q(b)
}

private data class HealthRow(val label: String, val status: String, val detail: String)

/**
 * Tab Cài đặt native, đủ mục của sheet Cài đặt webroot.
 *
 * [onUiPrefsChanged] gọi ngay khi chủ đề/kiểu/màu/ngôn ngữ đổi để khung đọc
 * lại [UiPrefs] và dựng lại theme; [onConfigImported] sau nhập/khôi phục cấu
 * hình thành công; [onScriptsUpdated] sau nhập zip/dùng bản gốc.
 * [favoritesState] truyền vào để nhập cấu hình xong thẻ Yêu thích đọc lại ngay.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    // Khoảng trống cuối bên trong nội dung cuộn (v1.1.9): bù cho việc bỏ
    // padding dưới của Pane để nội dung tràn xuống dưới thanh tab như Coogle.
    bottomPadding: Dp = 12.dp,
    // Pane Cài đặt có đang hiện không (pane ẩn vẫn giữ composition): chỉ khi
    // đang hiện mới nhận back cho màn con Companion.
    active: Boolean = true,
    companionsNonce: Int = 0,
    favoritesState: FavoritesRecentsState? = null,
    onUiPrefsChanged: () -> Unit = {},
    onConfigImported: () -> Unit = {},
    onScriptsUpdated: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AquamorphicTheme.colors

    var theme by remember { mutableStateOf(UiPrefs.read(ctx)["theme"]) }
    var style by remember { mutableStateOf(UiPrefs.read(ctx)["style"]) }
    var accent by remember { mutableStateOf(UiPrefs.read(ctx)["accent"]) }
    var lang by remember { mutableStateOf(UiPrefs.read(ctx)["lang"]) }
    var darkStyle by remember { mutableStateOf(UiPrefs.read(ctx).darkStyle) }
    var accentCustom by remember { mutableStateOf(readAccentCustom(ctx)) }
    var showPicker by remember { mutableStateOf(false) }
    var companionsOpen by remember { mutableStateOf(false) }
    // Pending xuất/nhập cấu hình qua process death: nội dung JSON nằm ở file
    // tạm trong bộ nhớ nội bộ app (filesDir), Bundle chỉ giữ cờ/mô tả ngắn.
    // File tạm chứa cấu hình nên xoá ngay sau khi dùng/huỷ (xem các picker).
    var pendingExportReady by rememberSaveable { mutableStateOf(false) }
    var pendingImportDesc by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // Dọn file tạm sót của phiên trước khi không còn pending tương ứng.
        withContext(Dispatchers.IO) {
            if (!pendingExportReady) pendingConfigFile(ctx, PENDING_EXPORT_FILE).delete()
            if (pendingImportDesc == null) pendingConfigFile(ctx, PENDING_IMPORT_FILE).delete()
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
        )
        return
    }

    // Màu đang dùng không phải preset mà chưa có màu tuỳ chỉnh đã lưu:
    // nhận luôn làm màu tuỳ chỉnh, như webroot lúc mở Cài đặt.
    LaunchedEffect(Unit) {
        if (accentCustom.isEmpty() && accent.isNotEmpty() &&
            ACC_PRESETS.none { it.first == accent }
        ) {
            accentCustom = accent
            UiPrefs.write(ctx, "accent_custom", accent)
        }
    }

    fun reloadUiState() {
        val ui = UiPrefs.read(ctx)
        theme = ui["theme"]; style = ui["style"]; accent = ui["accent"]; lang = ui["lang"]
        darkStyle = ui.darkStyle
        accentCustom = readAccentCustom(ctx)
    }

    fun applyUiPref(key: String, value: String) {
        UiPrefs.write(ctx, key, if (key == "accent" && value.isEmpty()) "none" else value)
        when (key) {
            "theme" -> theme = value
            "style" -> style = value
            "accent" -> accent = value
            "lang" -> lang = value
            "dark_style" -> darkStyle = value
        }
        onUiPrefsChanged()
        // Ghi ngược file ui_* cho WebUI module theo (rev app mới hơn nên thắng).
        scope.launch(Dispatchers.IO) { UiPrefs.syncWithRootFiles(ctx) }
    }

    fun applyAccent(hex: String) {
        // Chọn preset giữ nguyên màu tuỳ chỉnh đã lưu; màu ngoài preset thì
        // lưu thành màu tuỳ chỉnh gần nhất (accent_custom) như webroot.
        if (hex.isNotEmpty() && ACC_PRESETS.none { it.first == hex }) {
            accentCustom = hex
            UiPrefs.write(ctx, "accent_custom", hex)
        }
        applyUiPref("accent", hex)
    }

    // ----- Giao diện/scripts từ file zip (pickUpdate/resetUpdate của MainActivity) -----
    fun updateInfoText(): String = UpdateManager.info(ctx)
        .replace("Đang dùng bản đóng gói sẵn trong app", "bản gốc")
        .replace(Regex("^Đang dùng bản cập nhật"), "bản cập nhật")
        .replace(Regex("^Bản cập nhật cũ( \\([^)]+\\))? đã hết hạn.*$"), "bản cập nhật cũ đã hết hạn")
    var updateInfo by remember { mutableStateOf(updateInfoText()) }
    var updateBusy by remember { mutableStateOf(false) }
    val zipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        updateBusy = true
        Toast.makeText(ctx, "Đang nhập bản cập nhật…", Toast.LENGTH_SHORT).show()
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                val r = UpdateManager.import(ctx, uri)
                if (r.ok) runCatching { ScriptInstaller.ensure(ctx) }
                r.msg
            }
            updateBusy = false
            updateInfo = updateInfoText()
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            onScriptsUpdated()
        }
    }

    // ----- Xuất/nhập cấu hình + khôi phục sao lưu gần nhất (ConfigBackup) -----
    var configBusy by remember { mutableStateOf(false) }
    var pendingRestoreDesc by remember { mutableStateOf<String?>(null) }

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

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        // Đọc lại JSON từ file tạm (sống qua process death lúc picker mở),
        // rồi xoá file tạm dù ghi thành công, thất bại hay người dùng huỷ.
        val wasReady = pendingExportReady
        pendingExportReady = false
        scope.launch {
            val json = withContext(Dispatchers.IO) {
                val f = pendingConfigFile(ctx, PENDING_EXPORT_FILE)
                val text = if (wasReady) runCatching { f.readText() }.getOrNull() else null
                f.delete()
                text
            }
            if (uri == null) return@launch
            if (json == null) {
                Toast.makeText(ctx, "Xuất cấu hình thất bại", Toast.LENGTH_LONG).show()
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("không mở được file")
                }.isSuccess
            }
            val missingParts = ok && runCatching {
                val o = JSONObject(json)
                o.has("missingRemoteGroups") || o.has("missingRootFiles")
            }.getOrDefault(false)
            Toast.makeText(
                ctx,
                when {
                    !ok -> "Xuất cấu hình thất bại"
                    missingParts -> "Đã xuất cấu hình, nhưng thiếu một số phần (LSPosed/root chưa sẵn sàng hoặc file chưa có) — chi tiết trong file xuất"
                    else -> "Đã xuất cấu hình toàn bộ app"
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
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                }.getOrNull()
            }
            val desc = text?.let { ConfigBackup.describe(it) }
            if (text != null && desc != null) {
                // Giữ nội dung ở file tạm nội bộ để hộp xác nhận còn nguyên
                // sau process death; xoá ngay khi nhập xong hoặc huỷ.
                val saved = withContext(Dispatchers.IO) {
                    runCatching { pendingConfigFile(ctx, PENDING_IMPORT_FILE).writeText(text) }.isSuccess
                }
                if (!saved) {
                    Toast.makeText(ctx, "Không giữ được file cấu hình tạm, chưa ghi đè gì", Toast.LENGTH_LONG).show()
                    return@launch
                }
            }
            if (text == null || desc == null) {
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

    // ----- Kiểm tra sức khỏe + dọn cache lời (AppHealth) -----
    var healthBusy by remember { mutableStateOf(false) }
    var healthChecked by remember { mutableStateOf(false) }
    var healthRows by remember { mutableStateOf<List<HealthRow>>(emptyList()) }
    var healthError by remember { mutableStateOf<String?>(null) }
    var cacheBytes by remember { mutableStateOf<Long?>(null) }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = bottomPadding),
        // Nhịp thẻ 16/16 theo COUI 17.
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (colors.isCoui) {
            Text(
                "Cài đặt",
                style = COUITheme.textStyles.displayXS,
                color = COUITheme.colorScheme.labelPrimary
            )
        } else {
            Text(
                "Cài đặt",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }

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
            // colors.isCoui (shell đã bọc COUITheme) chứ không chỉ state
            // style cục bộ, tránh đọc COUITheme trong khung chuyển kiểu.
            if (colors.isCoui) {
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
                Spacer(Modifier.height(6.dp))
                Text(
                    "Áp dụng khi giao diện tối; AMOLED luôn đen tuyền.",
                    style = COUITheme.textStyles.bodyXS,
                    color = COUITheme.colorScheme.labelSecondary
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("Kiểu giao diện", color = colors.textSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            AppSegmentedRow(
                options = listOf("m3" to "Material 3", "coui" to "COUI"),
                selected = setOf(style),
                modifier = Modifier.fillMaxWidth()
            ) { applyUiPref("style", it) }
            Spacer(Modifier.height(14.dp))
            Text("Màu nút nổi bật", color = colors.textSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            // 9 preset + 1 ô màu tuỳ chọn (đã lưu), hai hàng 5 ô.
            val swatches: List<Pair<String, String>> =
                ACC_PRESETS + (accentCustom to "Màu tuỳ chọn")
            for (rowItems in swatches.chunked(5)) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for ((hex, name) in rowItems) {
                        val isCustom = name == "Màu tuỳ chọn"
                        val selected = if (isCustom) {
                            accent.isNotEmpty() && accent == accentCustom &&
                                ACC_PRESETS.none { it.first == accent }
                        } else accent == hex
                        val fill = accentColor(hex)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Vùng bấm 48dp, vòng màu nhìn thấy giữ 40dp như cũ.
                            Box(
                                Modifier.size(48.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        this.selected = selected
                                        contentDescription =
                                            "Màu nút nổi bật: $name" +
                                                if (selected) ", đang chọn" else ""
                                    }
                                    .clickable {
                                        if (isCustom) showPicker = true else applyAccent(hex)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                            Box(
                                Modifier.size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            fill != null -> fill
                                            isCustom -> Color.Transparent
                                            else -> colors.primaryContainer
                                        }
                                    )
                                    .then(
                                        if (isCustom && fill == null) {
                                            Modifier.background(
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        Color(0xFFFF0000), Color(0xFFFFFF00),
                                                        Color(0xFF00FF00), Color(0xFF00FFFF),
                                                        Color(0xFF0000FF), Color(0xFFFF00FF)
                                                    )
                                                )
                                            )
                                        } else Modifier
                                    )
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) colors.primary else colors.cardBorder,
                                        shape = CircleShape
                                    )
                            )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(name, fontSize = 11.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Ngôn ngữ (module có hỗ trợ)", color = colors.textSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            AppSegmentedRow(
                options = listOf("vi" to "Tiếng Việt", "en" to "English"),
                selected = setOf(lang),
                modifier = Modifier.fillMaxWidth()
            ) { applyUiPref("lang", it) }
            Spacer(Modifier.height(6.dp))
            Text(
                "Chỉ áp dụng cho OnePlus Guard và Lời bài hát Fluid Cloud; phần còn lại của app hiện tiếng Việt.",
                fontSize = 12.sp,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Giao diện/scripts: $updateInfo",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        zipPicker.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream"
                            )
                        )
                    },
                    enabled = !updateBusy
                ) { Text("Nhập file zip cập nhật") }
                OutlinedButton(
                    onClick = {
                        updateBusy = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                UpdateManager.reset(ctx)
                                runCatching { ScriptInstaller.ensure(ctx) }
                            }
                            updateBusy = false
                            updateInfo = updateInfoText()
                            Toast.makeText(ctx, "Đã quay về bản đóng gói sẵn", Toast.LENGTH_SHORT).show()
                            onScriptsUpdated()
                        }
                    },
                    enabled = !updateBusy
                ) { Text("Dùng bản gốc") }
            }
        }

        SettingsCard {
            SectionTitle("Cấu hình app")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        configBusy = true
                        Toast.makeText(ctx, "Đang gom cấu hình…", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            val exported = withContext(Dispatchers.IO) {
                                runCatching { ConfigBackup.export(ctx) }
                            }
                            configBusy = false
                            exported.onSuccess { (name, json) ->
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching {
                                            pendingConfigFile(ctx, PENDING_EXPORT_FILE).writeText(json)
                                        }.isSuccess
                                    }
                                    if (saved) {
                                        pendingExportReady = true
                                        exportPicker.launch(name)
                                    } else {
                                        Toast.makeText(ctx, "Xuất cấu hình lỗi: không ghi được file tạm", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }.onFailure { e ->
                                Toast.makeText(
                                    ctx,
                                    "Xuất cấu hình lỗi: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !configBusy
                ) { Text("Xuất cấu hình") }
                OutlinedButton(
                    onClick = {
                        importPicker.launch(
                            arrayOf(
                                "application/json", "text/plain",
                                "application/octet-stream"
                            )
                        )
                    },
                    enabled = !configBusy
                ) { Text("Nhập cấu hình") }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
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
                enabled = !configBusy
            ) { Text("Khôi phục sao lưu gần nhất") }
        }

        SettingsCard {
            SectionTitle("Companion đi kèm")
            Spacer(Modifier.height(6.dp))
            Text(
                "Cài hoặc xoá Video Engine và lõi chặn quảng cáo, từng cái hoặc tất cả",
                fontSize = 13.sp,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = { companionsOpen = true }) {
                Text("Mở Companion đi kèm")
            }
        }

        SettingsCard {
            SectionTitle("Kiểm tra sức khỏe app")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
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
                    enabled = !healthBusy
                ) {
                    Text(
                        when {
                            healthBusy -> "Đang kiểm tra…"
                            healthChecked -> "Kiểm tra lại"
                            else -> "Kiểm tra ngay"
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { AppHealth.clearLyricCache(ctx) }
                            Toast.makeText(
                                ctx,
                                "Đã gửi lệnh dọn cache lời bài hát",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    val cb = cacheBytes
                    Text(
                        if (cb == null) "Dọn cache lời" else {
                            val mb = cb / 1048576.0
                            val size = if (mb >= 0.1) {
                                String.format(Locale.US, "%.1f MB", mb)
                            } else "${(cb / 1024.0).roundToInt()} KB"
                            "Dọn cache lời ($size)"
                        }
                    )
                }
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
                        Text(mark, color = markColor, fontWeight = FontWeight.Bold)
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

    // ----- Bộ chọn màu HSV: 3 thanh khởi tạo đúng màu tuỳ chỉnh đã lưu -----
    if (showPicker) {
        val start = accentCustom.ifEmpty {
            if (accentColor(accent) != null) accent else "3482ff"
        }
        // Giữ nguyên HSV suốt phiên chọn: màu xám/đen/trắng làm hue/saturation
        // suy biến nhưng kéo thanh khác không mất hue đã chọn (như webroot).
        var hue by remember { mutableFloatStateOf(hexToHsv(start).first) }
        var sat by remember { mutableFloatStateOf(hexToHsv(start).second) }
        var value by remember { mutableFloatStateOf(hexToHsv(start).third) }
        val hex = hsvToHex(hue, sat, value)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Chọn màu") },
            text = {
                Column {
                    HsvBar(
                        label = "Màu sắc",
                        valueLabel = "${hue.roundToInt()}°",
                        gradient = listOf(
                            Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                            Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF),
                            Color(0xFFFF0000)
                        ),
                        sliderValue = hue,
                        valueRange = 0f..360f,
                        onChange = { hue = it }
                    )
                    HsvBar(
                        label = "Độ bão hòa",
                        valueLabel = "${(sat * 100f).roundToInt()}%",
                        gradient = listOf(
                            accentColor(hsvToHex(hue, 0f, value)) ?: Color.White,
                            accentColor(hsvToHex(hue, 1f, value)) ?: Color.Black
                        ),
                        sliderValue = sat * 100f,
                        valueRange = 0f..100f,
                        onChange = { sat = it / 100f }
                    )
                    HsvBar(
                        label = "Giá trị",
                        valueLabel = "${(value * 100f).roundToInt()}%",
                        gradient = listOf(
                            Color.Black,
                            accentColor(hsvToHex(hue, sat, 1f)) ?: Color.White
                        ),
                        sliderValue = value * 100f,
                        valueRange = 0f..100f,
                        onChange = { value = it / 100f }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Màu đã chọn", color = colors.textPrimary)
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(accentColor(hex) ?: Color.Transparent)
                                .border(1.dp, colors.cardBorder, CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "#$hex",
                            fontFamily = FontFamily.Monospace,
                            color = colors.textSecondary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPicker = false
                    applyAccent(hex)
                }) { Text("Đặt") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Huỷ") }
            }
        )
    }

    // ----- Xác nhận nhập cấu hình (tự sao lưu hiện tại trước khi ghi đè) -----
    pendingImportDesc?.let { desc ->
        fun clearPendingImport() {
            pendingImportDesc = null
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
        if (colors.isCoui) {
            // WindowDialog COUI (shell chinh chua co root COUI Scaffold
            // cho OverlayDialog); ghi de la nguy hiem -> neutral.
            io.github.suqi8.coui.kmp.window.WindowDialog(
                show = true,
                title = "Nhập cấu hình?",
                summary = "$desc\nCấu hình hiện tại sẽ tự sao lưu trước khi ghi đè.",
                onDismissRequest = { clearPendingImport() }
            ) {
                io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                    negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction("Huỷ") {
                        clearPendingImport()
                    },
                    neutral = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction("Nhập và ghi đè") {
                        doImport()
                    },
                    positive = null
                )
            }
        } else {
            AlertDialog(
                onDismissRequest = { clearPendingImport() },
                title = { Text("Nhập cấu hình?") },
                text = { Text("$desc\nCấu hình hiện tại sẽ tự sao lưu trước khi ghi đè.") },
                confirmButton = {
                    TextButton(onClick = doImport) { Text("Nhập và ghi đè") }
                },
                dismissButton = {
                    TextButton(onClick = { clearPendingImport() }) { Text("Huỷ") }
                }
            )
        }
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
        if (colors.isCoui) {
            io.github.suqi8.coui.kmp.window.WindowDialog(
                show = true,
                title = "Khôi phục sao lưu gần nhất?",
                summary = "$desc\nCấu hình hiện tại sẽ được giữ lại để khôi phục ngược.",
                onDismissRequest = { pendingRestoreDesc = null }
            ) {
                io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                    negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction("Huỷ") {
                        pendingRestoreDesc = null
                    },
                    neutral = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction("Khôi phục") {
                        doRestore()
                    },
                    positive = null
                )
            }
        } else {
            AlertDialog(
                onDismissRequest = { pendingRestoreDesc = null },
                title = { Text("Khôi phục sao lưu gần nhất?") },
                text = {
                    Text("$desc\nCấu hình hiện tại sẽ được giữ lại để khôi phục ngược.")
                },
                confirmButton = {
                    TextButton(onClick = doRestore) { Text("Khôi phục") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestoreDesc = null }) { Text("Huỷ") }
                }
            )
        }
    }
}

/** Một thanh HSV: nhãn + dải gradient đúng màu hiện tại + Slider. */
@Composable
private fun HsvBar(
    label: String,
    valueLabel: String,
    gradient: List<Color>,
    sliderValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val colors = AquamorphicTheme.colors
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, color = colors.textPrimary)
            Text(
                valueLabel,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Brush.horizontalGradient(gradient))
                .border(1.dp, colors.cardBorder, RoundedCornerShape(7.dp))
        )
        Slider(
            value = sliderValue.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.secondarySurface
            )
        )
    }
}

// File tạm pending xuất/nhập cấu hình: chỉ trong bộ nhớ nội bộ app, xoá sau dùng/huỷ.
private const val PENDING_EXPORT_FILE = "pending_config_export.json"
private const val PENDING_IMPORT_FILE = "pending_config_import.json"

private fun pendingConfigFile(ctx: Context, name: String): File =
    File(ctx.applicationContext.filesDir, name)
