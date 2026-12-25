package com.kooritea.fcmfix.ui.model

import java.util.Locale

/**
 * Presentation only (Vietnamese). Hook processes emit English wire
 * strings; [wire] translates the known fragments for Vietnamese display.
 */
class ReportLanguage(locale: Locale = Locale.forLanguageTag("vi")) {
    val locale: Locale = Locale.forLanguageTag("vi")
    val vietnamese: Boolean = true

    fun text(english: String, vietnamese: String): String =
        if (this.vietnamese) vietnamese else english

    fun relativeTime(time: Long, now: Long = System.currentTimeMillis()): String {
        val minutes = (maxOf(0, now - time) / 60_000)
        return when {
            minutes < 1 -> text("just now", "vừa xong")
            minutes < 60 -> text("$minutes min ago", "$minutes phút trước")
            minutes < 1440 -> text("${minutes / 60} hr ago", "${minutes / 60} giờ trước")
            else -> text("${minutes / 1440} d ago", "${minutes / 1440} ngày trước")
        }
    }

    /** Known protocol fragments only; unknown firmware messages are preserved verbatim. */
    fun wire(value: String?): String? {
        if (value == null || !vietnamese) return value
        return wireFragmentsVi.fold(value) { result, (from, to) -> result.replace(from, to) }
    }

    companion object {
        // English wire fragment (emitted by the hook) -> Vietnamese display text.
        // Longer fragments come first so shorter ones cannot match inside them.
        private val wireFragmentsVi = listOf(
            "No weak-signal network restriction in this firmware (no Hans network control or weak-signal scene)" to "Firmware không có hạn chế mạng khi tín hiệu yếu (không có quản lý mạng Hans, Hans cũng không có kịch bản tín hiệu yếu)",
            "Recognized the ColorOS 16 Bluetooth controller; this weak-signal restriction is absent" to "Đã nhận diện triển khai quản lý Bluetooth của ColorOS 16; firmware này không có chức năng hạn chế tín hiệu yếu",
            "The firmware blocks suspicious activities only, not broadcasts or services" to "Danh sách thành phần đáng ngờ của firmware chỉ chặn khởi chạy Activity, không chặn broadcast và dịch vụ",
            "FCM connection restored" to "FCM khôi phục kết nối",
            "FCM connected" to "FCM đã kết nối",
            "FCM auto-reconnect requested" to "FCM tự yêu cầu kết nối lại",
            "attempt " to "lần ",
            "FCM reconnected" to "FCM kết nối lại",
            "FCM disconnected" to "FCM mất kết nối",
            "FCM unresponsive" to "FCM không phản hồi",
            "Push → " to "Thông báo đẩy → ",
            "Network disconnected" to "Mạng đã ngắt",
            "trigger: screen on" to "kích hoạt: bật màn hình",
            "trigger: left deep Doze" to "kích hoạt: thoát Doze sâu",
            "trigger: unlock" to "kích hoạt: mở khoá",
            "trigger: network change" to "kích hoạt: đổi mạng",
            "trigger: network validated" to "kích hoạt: mạng có Internet thật",
            "trigger: scheduled retry" to "kích hoạt: lịch thử lại",
            "network not validated" to "mạng chưa xác nhận Internet thật",
            "network validated" to "mạng đã xác nhận Internet thật",
            "(not validated)" to "(chưa xác nhận Internet thật)",
            "(validated)" to "(đã xác nhận Internet thật)",
            "Entered deep Doze" to "Vào Doze sâu",
            "Left deep Doze" to "Thoát Doze sâu",
            "Screen on" to "Bật màn hình",
            "Screen off" to "Tắt màn hình",
            "not the default network" to "không phải mạng mặc định hiện tại",
            "Mobile data" to "Dữ liệu di động",
            "Network" to "Mạng",
            "Other" to "Khác",
            "previous connection last seen at " to "kết nối cũ lần cuối thấy lúc ",
            "previous connection lasted " to "kết nối cũ kéo dài ",
            " last seen connected, after " to " lần cuối còn trực tuyến, trước đó đã kết nối ",
            "sent data received no response" to "dữ liệu gửi đi không nhận được phản hồi",
            "consecutive retransmissions: " to "đã truyền lại liên tiếp ",
            " without incoming data" to " không nhận được dữ liệu nào",
            "excluding sleep time" to "không tính thời gian ngủ",
            "disconnected for about " to "mất kết nối khoảng ",
            "unresponsive for about " to "không phản hồi khoảng ",
            "less than 1 min" to "dưới 1 phút",
            "about " to "khoảng ",
            " hr " to " giờ ",
            " min" to " phút",
            "Earlier entries: " to "Các mục cũ hơn: ",
            " discarded" to " mục đã bị loại bỏ",
        )
    }
}
