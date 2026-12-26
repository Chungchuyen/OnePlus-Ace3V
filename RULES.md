# Quy tắc OnePlus Ace3V — đọc trước khi sửa

## Trả file
- App chính Compose 100% (không WebView/Bridge/webroot; ngoại lệ duy nhất WebView đăng nhập Facebook). Chỉ sửa scripts: zip cập nhật (`scripts/`, luôn kèm `scripts/module.prop`) + project zip đầy đủ.
- Đụng Kotlin/Manifest/res/Gradle: project zip đầy đủ, đẩy GitHub build APK cài đè. Nguyễn đã chốt Muse tự đẩy, tự build, tự sửa lỗi tới xanh, không hỏi lại (thẻ phê duyệt hệ thống thì chờ Nguyễn bấm).
- Zip không chứa `build/`, `.gradle/`, `__pycache__`, `.git`; giữ `gradlew` +x, wrapper jar, `app/keystore/qt.p12`, `.github/`, ngày giờ sửa thật của file.

## Version
- X.Y.Z một chữ số mỗi phần (tràn tăng trái, phải về 0), versionCode +1. Mỗi lần sửa/gửi lại đều tăng version, trừ khi build lỗi và bản đó chưa ra Release thì sửa lại giữ nguyên version; chỉ tăng khi đã có Release của bản đó (Nguyễn chốt 2026-12-19).
- Đồng bộ có mục tiêu: `assets/scripts/module.prop`, `app/build.gradle.kts`, `videoengine/build.gradle.kts`. Không thay chuỗi hàng loạt (tránh đụng version dependency).
- Mỗi bản có `changelog/vX.Y.Z.md` ghi chi tiết thay đổi tiếng Việt; workflow đọc làm nội dung Release. Cập nhật cùng lúc tăng version.

## Build OnePlus Ace3V
- Nguyễn chốt 2026-12-19: v1.0.4 tạm ổn nên từ v1.0.5 build cả companion Video Engine đi kèm (`:app:assembleRelease :videoengine:assembleRelease`), Release hai APK.

## Kiểm tra trước khi đẩy
- `python3 tools/check-kotlin.py`, `sh -n` scripts, XML hợp lệ. Không bịa tên hàm/API; wrapper phải mang đủ tham số chỗ gọi dùng.
- `grep -rn registerListener app/src/main/java` chỉ còn trong `XposedServiceHub.kt` (libxposed chỉ giữ một listener; mọi module đăng ký qua hub).
- Môi trường Muse không build APK thật; GitHub Actions là nơi build, theo tới xanh/đỏ thì sửa tăng version đẩy lại.

## Không chạy nền
- Không daemon/cron/Service thường trú. Ngoại lệ: BootReceiver một lần khi người dùng bật giữ chặn mạng/tự backup; DownloadService và companion Video Engine chỉ foreground khi người dùng bấm tải/cập nhật rồi tự dừng. Không kiểm tra cập nhật nền.

## Hiện trạng cần giữ
- Tên OnePlus Ace3V, applicationId `com.oneplus.ace3v` (namespace/package class `com.quicktoolbox.kt` giữ nguyên để không mất cấu hình), chỉ Material 3/COUI (Apple đã bỏ), AMOLED đen tuyền, tiếng Việt ưu tiên, không tiếng Trung.
- Một APK gộp app chính + Guard + Lời bài hát Fluid Cloud (mục riêng cạnh Guard trong Premium, bỏ dịch, chỉ tiếng Việt) + FCMfix + ColorTweaks (InxLocker, LuckyTool, Tải xuống & Cập nhật, Bảo trì, Ẩn thanh trạng thái, Chặn quảng cáo trong app) + Coogle. Phạm vi LSPosed tổng 14 (bỏ com.coloros.gallery3d chết ở v1.3.4, toggle Gallery Lens đổi nhãn Camera Lens); Fluid Cloud chỉ system + SystemUI.
- Companion Video Engine applicationId `com.oneplus.ace3v.videoengine` (namespace `com.quicktoolbox.kt.videoengine` giữ nguyên) APK riêng build đi kèm Release, cài từ file APK người dùng chọn (repo private, chứa keystore, không public). Companion đi kèm (Video Engine + lõi chặn quảng cáo) quản lý trong Cài đặt. Đăng nhập chỉ Facebook; YouTube/TikTok tải thẳng. HLS/DASH qua companion.
- Tìm kiếm tính năng ở đầu tab Tổng quan, phạm vi toàn app; tính năng mới phải thêm chỉ mục tìm kiếm.
- Đã bỏ hẳn, không thêm lại: tab Hệ thống ở thanh tab chính (Nguyễn chốt 24/12/2026 sau khi cài v1.3.4; nhà phát triển/ADB/SystemUI/Launcher/hiển thị chạm/vị trí con trỏ chỉ giữ ở ô Cài đặt nhanh, mục Bảo trì vẫn ở ColorTweaks), Free, chủ đề Apple, OTA Guard, dịch lời bài hát, Thông tin pin LuckyTool, ba mục ColorTweaks cũ (SystemUI/Launcher/SecurityPermission, Sogou/CodeBook).
- Đổi icon/giao diện gửi demo duyệt trước, không tự vẽ icon.
- Giao diện COUI dùng thư viện suqi8/coui 2.3.0 (coui-ui/preference/blur/icons) theo Skill chính thức coui-app (`.claude/skills/coui-app` của repo gốc): Scaffold + thanh tiêu đề thu gọn, thẻ preference 16/16 bo 24dp, overlay mờ vật liệu qua backdrop trang, thanh tab nổi có nền kính + FloatingNavigationBarScrim, token màu/chữ COUITheme, không hex tự chế cho UI COUI. Kiểu tối ColorOS (dark_style: system/enhanced/medium/gentle) lưu ở khoá phụ UiPrefs, AMOLED vẫn đen tuyền, mặc định kiểu giao diện COUI cho máy chưa chọn, Material 3 giữ làm tùy chọn.
- Kính mờ đầu trang toàn app (v1.4.0, Nguyễn chốt sau khi cài v1.3.9): mọi màn cuộn được phải có backdrop ghi trang + TopAppBarGlow như Coogle, nội dung tràn lên dưới header (khoảng chừa đầu trang nằm trong nội dung cuộn), header ngoài vùng ghi để không tự lấy mẫu. Header tự chế dùng CouiGlowHeader dùng chung; CouiGlowHeader phải ghim heightOffsetLimit = 0 (v1.4.1: không ghim thì nestedScroll ăn toàn bộ delta cuộn, trang kẹt không cuộn được vì không có TopAppBar thật đặt limit).
- Không còn chọn màu nổi bật (v1.4.0, Nguyễn chốt): màu toàn app chỉ theo Skill COUI, họ System/Light/Dark không Monet (v1.4.1: Monet sinh họ trung tính theo hình nền làm thẻ ám xanh/tím, Skill không chỉ định Monet mặc định), không keyColor/màu tự chọn, nền thẻ xám trung tính như app mẫu COUI. Khoá accent/accent_custom cũ giữ trong UiPrefs/xuất nhập để tương thích nhưng luôn chuẩn hoá về rỗng. ColorTweaks giữ thẻ/nút COUI gốc, chỉ đồng bộ nền/chủ đề/ngôn ngữ.
- Nền sheet/dialog không dùng `cardBackground` COUI (lớp trắng mờ alpha thấp, chữ sau xuyên qua chồng chữ — lỗi sheet Premium v1.4.1): sheet app chính dùng `cardSurface` ép alpha 1, Guard/Fluid/FCMfix dùng OverlayBottomSheet gốc có blur vật liệu (nhánh M3 nền đặc alpha 1).
- Ô Cài đặt nhanh "Lời bài hát" (v1.4.2) bật/tắt Fluid Cloud qua `ColorLyricBridge.setEnabledFromTile` — cùng remote prefs ENABLED + mirror như công tắc trong app, xếp hàng ghi remote khi LSPosed chưa bind; thẻ đầu trang Fluid không còn chữ nhỏ ghi chú chẩn đoán (Nguyễn chốt bỏ v1.4.2), chỉ giữ tiêu đề/công tắc/nhãn LSPosed/nút SystemUI/cảnh báo thiếu phạm vi.
- Xuất/nhập cấu hình toàn app trong Cài đặt, không xuất cookie/khoá/mật khẩu/token.
- Log/ghi chú lịch sử trong mã nguồn giữ gọn: chỉ quy tắc hiện hành + changelog bản gần nhất; giấy phép/ghi nguồn bên thứ ba giữ nguyên.
- Kính mờ đầu trang phải có sàn offset (v1.4.3): TopAppBarGlow mờ theo độ cuộn (alpha = min(1, offset/30dp)) nên trang ít nội dung chỉ nảy overscroll, offset về 0, không lên kính như trang dài. Mọi đầu trang cấp `scrollOffsetPx` tối thiểu `glowFloorPx()` (30dp) và ghi backdrop luôn, không chờ cuộn; header tự chế vẫn ghim `heightOffsetLimit = 0`.
- Phụ đề hướng dẫn ẩn sau icon chữ i (v1.4.3, Nguyễn chốt): hàng preference COUI đi qua wrapper trùng tên ở từng package (GuidePreferences) -> `Guide*Preference` trong AppControls, tách bằng `splitGuideSummary`: trạng thái/giá trị thật (Đang bật, Đã cài, số liệu, phiên bản, đường dẫn, cảnh báo thiếu điều kiện) giữ hiện, hướng dẫn/giải thích ẩn sau `COUIIcons.Info`, ấn mới hiện sheet nền đặc. Hàng tự chế (ItemRow, thẻ Home, sheet Premium/Nguồn, kết quả tìm kiếm) áp cùng quy tắc. Nút bấm dùng `AppButton` (COUI TextButton/Button bậc Large/Small/Transparent/With description, M3 giữ nút M3), ô tìm kiếm dùng `AppSearchField` (InputField + CancelButton, gợi ý/gần đây chỉ hiện khi ấn vào thanh tìm kiếm).
- Workflow build tự chạy khi đẩy lên main (v1.4.3) ngoài workflow_dispatch; Release vẫn theo version trong module.prop + changelog/vX.Y.Z.md.
- Wrapper trùng tên component COUI phải đủ MỌI overload gốc (build #50 v1.4.3 đỏ: BasicComponent có overload title/summary và overload nội dung tuỳ biến trailing lambda, wrapper thiếu overload thứ hai làm 3 chỗ gọi lỗi; kiểm tra tĩnh chỉ rà named argument nên không bắt được). Thay nút hàng loạt: biến khai trong content lambda của nút cũ (vd `val cb = cacheBytes`) phải mang theo khi chuyển thành label, không bỏ sót.
- Sheet/dialog dùng chung (icon i, AppButton) đọc AquamorphicTheme: module tự bọc COUITheme riêng (ColorTweaks, Coogle) PHẢI bọc thêm SharedCouiThemeBridge (nhánh M3: ProvideAquamorphicM3), thiếu là LocalAquamorphicColors rơi về mặc định sáng M3, sheet trắng nút tím lệch theme tối (v1.4.3 ColorTweaks, sửa v1.4.4). Phân loại phụ đề: chỉ hướng dẫn/phụ lục ẩn sau icon i, trạng thái/số liệu giữ hiện không icon thừa (Nguyễn chốt 2026-12-26).
- Đừng ẩn trạng thái (v1.4.5, Nguyễn chốt cứng): trạng thái/giá trị đang chọn/số liệu luôn hiện trên hàng, không bao giờ sau icon i; `splitGuideSummary` fail-visible, chỉ hướng dẫn dài nhiều câu không dấu hiệu trạng thái mới ẩn, câu lẫn thì hiện câu trạng thái đầu + hướng dẫn vào i. Hàng chọn một-trong-vài-mục dùng OverlayDropdownPreference/AppDropdownButton menu con thả xuống tại chỗ có dấu tích, không ấn xoay vòng, không hộp thoại chọn cho ít mục.
