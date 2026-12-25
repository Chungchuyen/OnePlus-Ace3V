package com.kooritea.fcmfix.ui.model

import com.kooritea.fcmfix.util.SelfCheck
import com.kooritea.fcmfix.util.SelfCheck.EventKind
import com.kooritea.fcmfix.util.SelfCheck.Level
import com.kooritea.fcmfix.util.SelfCheck.Verdict
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The self-check is shown across three tabs; the copied text has all of them. */
enum class Page { OVERVIEW, APPS, EVENTS }

enum class RowKind { SECTION, CHECK, EVENT, NOTE }

sealed interface RowAction {
    data class RequestScope(val scopes: List<String>) : RowAction
    data class AppDetails(val packageName: String) : RowAction
    data object FcmDiagnostics : RowAction
}

data class Row(
    val kind: RowKind,
    val page: Page,
    /** INFO for sections, events and notes. */
    val level: Level,
    /** Section name, check name, or an event's time of day. */
    val title: String,
    val detail: String = "",
    val hint: String? = null,
    val action: RowAction? = null,
    /** Counted by the status summary as "needs attention". */
    val problem: Boolean = false,
    /** Extra lines only for the copied text. */
    val copyExtra: String? = null,
    /** App rows: shown with the app's icon. */
    val packageName: String? = null,
    val eventKind: EventKind? = null,
    val technical: Boolean = false,
)

/** LSPosed as the module app sees it. */
data class ModuleInfo(
    /** "LSPosed 1.10.2", or "LSPosed" when the framework could not be asked. */
    val framework: String,
    /** The libxposed API the module is built against. */
    val apiVersion: Int,
    /** Scopes FCMFix needs that are not ticked; null when the scope cannot be read. */
    val missingScopes: List<String>?,
)

/** The module app's own copy of the config, to compare with what system_server loaded. */
data class LocalConfig(val manualCount: Int, val autoAllow: Boolean)

/** What the report needs besides the status answer. */
class ReportEnv(
    /** Null while LSPosed has not bound the service. */
    val module: ModuleInfo?,
    val sdkInt: Int,
    val display: String,
    val versionName: String,
    /** Null when the config cannot be read (service not bound). */
    val localConfig: LocalConfig?,
    val now: Long,
    val label: (String) -> String,
    /** DateUtils.getRelativeTimeSpanString on a device, e.g. "5 min ago". */
    val relativeTime: (Long) -> String,
    val language: ReportLanguage = ReportLanguage(Locale.ENGLISH),
)

/** The top of the status tab: the first problem, or the FCM connection when all is well. */
data class Summary(val level: Level, val title: String, val detail: String?, val footer: String?)

/** Notification and standby-bucket verdicts of an allowed app; level is the worse of the two. */
class AppVerdict private constructor(val level: Level, val notify: Verdict, val bucket: Verdict?) {
    /** What the app row shows besides pushes, or null when all is well. */
    val text: String?
        get() = if (level == Level.OK) null else notify.text + (bucket?.let { " · " + it.text } ?: "")

    val hint: String? get() = notify.hint ?: bucket?.hint

    /** Counted under "Needs attention". */
    val attention: Boolean get() = level == Level.FAIL || level == Level.WARN

    companion object {
        fun of(app: AppCheck, language: ReportLanguage = ReportLanguage(Locale.ENGLISH)): AppVerdict {
            val checks = SelfCheck.forLanguage(language.locale.language)
            val notify = checks.appNotify(app.notify, app.blockedChannels, app.auto)
            val bucket = checks.appBucket(app.bucket)
            var level = notify.level
            if (bucket != null && rank(bucket.level) < rank(level)) level = bucket.level
            return AppVerdict(level, notify, bucket)
        }

        internal fun rank(level: Level): Int = when (level) {
            Level.FAIL -> 0
            Level.WARN -> 1
            Level.UNKNOWN -> 2
            else -> 3
        }
    }
}

/**
 * Turns the self-check answer of the hooked processes into checklist rows. The status tab, the
 * app list and the copied text all use it, so they count the same problems.
 */
class StatusReport private constructor(
    private val env: ReportEnv,
    val status: StatusSnapshot,
    val rows: List<Row>,
) {
    val language: ReportLanguage get() = env.language
    private fun t(en: String, vi: String) = language.text(en, vi)

    val problems: List<Row> get() = rows.filter { it.problem }

    fun rows(page: Page): List<Row> = rows.filter { it.page == page }

    fun summary(): Summary {
        val problems = problems
        if (problems.isNotEmpty()) {
            val level = if (problems.any { it.level == Level.FAIL }) Level.FAIL else Level.WARN
            val title = if (problems.size == 1) t("1 issue needs attention", "Có 1 mục cần xử lý") else t("${problems.size} issues need attention", "Có ${problems.size} mục cần xử lý")
            val first = problems[0]
            return Summary(level, title, first.title + t(": ", ": ") + first.detail.substringBefore('\n'), null)
        }
        if (!status.answered) return Summary(Level.UNKNOWN, t("The system framework did not respond", "Khung hệ thống không phản hồi"), null, null)
        val fcm = status.fcmVerdict(env.now, env.language).text.split("\n")
        val detail = if (fcm.size >= 3) "FCM " + fcm[0] + " · " + fcm[1] + "\n" + fcm[2] else null
        return Summary(Level.OK, t("All checks passed", "Mọi thứ bình thường"), detail, okFooter())
    }

    /** e.g. "LSPosed 1.10.2 · API 101 · System Framework 14 items · Battery 4 items". */
    private fun okFooter(): String? {
        val module = env.module ?: return null
        val parts = mutableListOf(module.framework + " · API " + module.apiVersion)
        for ((process, rawLabel) in StatusSnapshot.PROCESSES) {
            val label = processLabel(process, rawLabel, language)
            status.hooks(process).active?.let { parts += t("$label: ${it.size} hooks", "$label: ${it.size} hook") }
        }
        return parts.joinToString(" · ")
    }

    fun toText(time: Date = Date()): String {
        val text = StringBuilder(t("FCMFix self-check ", "Tự kiểm tra FCMFix "))
            .append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(time))
        for (row in rows) {
            when (row.kind) {
                RowKind.SECTION -> text.append("\n\n【").append(row.title).append("】")
                RowKind.EVENT -> text.append('\n').append(row.title).append(' ').append(row.detail)
                RowKind.NOTE -> text.append("\n• ").append(row.detail)
                RowKind.CHECK -> {
                    text.append('\n').append(markOf(row.level)).append(' ').append(row.title).append(t(": ", ": "))
                        .append(row.detail.replace("\n", t("; ", "; ")))
                    row.hint?.let { text.append("\n  → ").append(it) }
                    row.copyExtra?.let { text.append("\n  ").append(it) }
                }
            }
        }
        return text.toString()
    }

    companion object {
        fun build(env: ReportEnv, status: StatusSnapshot): StatusReport =
            StatusReport(env, status, Builder(env, status).build())

        fun processLabel(process: String, fallback: String, language: ReportLanguage): String = when {
            language.vietnamese -> if (process == "android") "Khung hệ thống" else "Pin"
            process == "android" -> "System Framework"
            else -> fallback
        }

        fun markOf(level: Level): String = when (level) {
            Level.OK -> "✓"
            Level.WARN -> "!"
            Level.FAIL -> "✗"
            Level.UNKNOWN -> "?"
            else -> "•"
        }

        /** "10-09" → "Oct 9" / "ngày 9 tháng 10". */
        fun dayLabel(monthDay: String, language: ReportLanguage = ReportLanguage(Locale.ENGLISH)): String = try {
            val month = monthDay.substring(0, 2).toInt()
            val day = monthDay.substring(3, 5).toInt()
            if (language.vietnamese) "ngày $day tháng $month"
            else java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.SHORT, language.locale) + " " + day
        } catch (e: RuntimeException) {
            monthDay
        }
    }

    private class Builder(private val env: ReportEnv, private val status: StatusSnapshot) {
        private val language = env.language
        private fun t(en: String, vi: String) = language.text(en, vi)
        private val checks = SelfCheck.forLanguage(language.locale.language)
        private val rows = ArrayList<Row>()
        private var page = Page.OVERVIEW

        fun build(): List<Row> {
            section(t("Module", "Module"))
            val module = env.module
            if (module == null) {
                add(Level.FAIL, "LSPosed", t("Module inactive", "Module chưa kích hoạt"), t("Enable FCMFix in LSPosed, select System Framework and Battery, then reboot.", "Bật FCMFix trong LSPosed, chọn Khung hệ thống và Pin, rồi khởi động lại máy."))
            } else {
                add(Level.OK, "LSPosed", t("Active · ", "Đang hoạt động · ") + module.framework, null)
                addScopeRow(module)
            }
            if (env.sdkInt < 34) {
                add(Level.UNKNOWN, t("System checks", "Kiểm tra hệ thống"), t("Requires Android 14 or later", "Cần Android 14 trở lên"), null)
            } else {
                for ((process, label) in StatusSnapshot.PROCESSES) addHookRow(process, processLabel(process, label, language))
            }
            if (status.answered) addConfigRows()

            section(t("Google services", "Dịch vụ Google"))
            if (status.answered) {
                add(t("FCM connection (system check)", "Kết nối FCM (kiểm tra hệ thống)"), status.fcmVerdict(env.now, env.language))
                add(t("GMS network policy", "Chính sách mạng GMS"), checks.gmsPolicy(status.gmsPolicy))
                add(t("GMS standby bucket", "Nhóm chờ GMS"), checks.gmsBucket(status.gmsBucket))
                add(t("GMS battery optimization allowlist", "Danh sách cho phép tối ưu pin GMS"), checks.gmsDoze(status.gmsDoze))
            }
            add(
                Level.INFO, "FCM Diagnostics", t("Open the GMS diagnostics page and check whether it says connected. If it stays disconnected while the screen is on, the network may have DNS or port 5228 restrictions. The module cannot fix these.", "Mở trang chẩn đoán của GMS và kiểm tra xem có ghi connected không. Nếu bật màn hình mà vẫn disconnected, mạng có thể bị hạn chế DNS hoặc cổng 5228. Module không khắc phục được các vấn đề này."),
                null, RowAction.FcmDiagnostics, problem = false,
            )

            if (!status.answered) return rows
            section(t("System information (include in reports)", "Thông tin hệ thống (kèm trong báo cáo)"), technical = true)
            val info = StringBuilder()
                .append("FCMFix ").append(env.versionName)
                .append("\nsdk=").append(env.sdkInt)
                .append("\ndisplay=").append(env.display)
            status.settings?.forEach { info.append('\n').append(it) }
            status.ignoreGmsUserSet?.let { info.append("\nIgnoreGmsUserSet=").append(it) }
            add(Level.INFO, t("Version and system settings", "Phiên bản và cài đặt hệ thống"), info.toString(), null)
            rows[rows.lastIndex] = rows.last().copy(technical = true)

            page = Page.APPS
            addAppRows()
            page = Page.EVENTS
            addEventRows()
            return rows
        }

        private fun section(title: String, technical: Boolean = false) {
            rows += Row(RowKind.SECTION, page, Level.INFO, title, technical = technical)
        }

        private fun note(text: String) {
            rows += Row(RowKind.NOTE, page, Level.INFO, "", text)
        }

        private fun add(
            level: Level, title: String, detail: String, hint: String?, action: RowAction? = null,
            problem: Boolean = level == Level.FAIL || level == Level.WARN, copyExtra: String? = null,
        ) {
            rows += Row(RowKind.CHECK, page, level, title, detail, hint, action, problem, copyExtra)
        }

        private fun add(title: String, verdict: Verdict) = add(verdict.level, title, verdict.text, verdict.hint)

        private fun addScopeRow(module: ModuleInfo) {
            val missing = module.missingScopes
            when {
                missing == null -> add(Level.UNKNOWN, t("Scope", "Phạm vi"), t("Unavailable", "Không đọc được"), null)
                missing.isEmpty() -> add(Level.OK, t("Scope", "Phạm vi"), t("System Framework, Battery", "Khung hệ thống, Pin"), null)
                else -> {
                    val labels = missing.map { if (it == "system") t("System Framework", "Khung hệ thống") else t("Battery", "Pin") }
                    add(
                        Level.FAIL, t("Scope", "Phạm vi"), t("Missing: ", "Thiếu: ") + labels.joinToString(t(", ", ", ")),
                        t("Tap to request these scopes in LSPosed, confirm, then reboot.", "Chạm để yêu cầu các phạm vi này trong LSPosed, xác nhận, rồi khởi động lại máy."), RowAction.RequestScope(missing), problem = true,
                    )
                }
            }
        }

        private fun addHookRow(process: String, label: String) {
            val (active, failed, skipped) = status.hooks(process)
            val skippedSummary = if (skipped.isNullOrEmpty()) "" else t(", ${skipped.size} not applicable", ", ${skipped.size} mục không áp dụng")
            var copyExtra: String? = null
            if (!active.isNullOrEmpty()) copyExtra = t("Active: ", "Đang hoạt động: ") + active.joinToString(t(", ", ", "))
            if (!skipped.isNullOrEmpty()) {
                copyExtra = (if (copyExtra == null) "" else copyExtra + "\n") + t("Not applicable: ", "Không áp dụng: ") + skipped.joinToString(t("; ", "; ")) { language.wire(it).orEmpty() }
            }
            val title = "$label Hook"
            when {
                active == null || failed == null -> add(
                    Level.FAIL, title, t("Not loaded", "Chưa tải"), t("Select $label in LSPosed and reboot after selecting it.", "Chọn $label trong LSPosed và khởi động lại máy sau khi chọn."), copyExtra = copyExtra,
                )
                failed.isNotEmpty() -> add(
                    Level.WARN, title,
                    t("${active.size} active$skippedSummary, ${failed.size} incompatible\n", "${active.size} mục đang hoạt động$skippedSummary, ${failed.size} mục không tương thích\n") + failed.joinToString("\n") { language.wire(it).orEmpty() },
                    t("These hooks do not match this firmware. Export a full report.", "Các hook này không khớp firmware hiện tại. Hãy xuất báo cáo đầy đủ."), copyExtra = copyExtra,
                )
                else -> add(Level.OK, title, t("${active.size} active$skippedSummary", "${active.size} mục đang hoạt động$skippedSummary"), null, copyExtra = copyExtra)
            }
        }

        private fun addConfigRows() {
            env.localConfig?.let { local ->
                add(
                    t("Configuration sync", "Đồng bộ cấu hình"), checks.configSync(
                        status.configLoaded, status.manualCount, status.autoAllow, local.manualCount, local.autoAllow,
                    ),
                )
            }
            if (status.autoAllow) {
                if (status.fcmPackages < 0) {
                    add(Level.WARN, t("Automatic allow", "Cho phép tự động"), t("Enabled; the system framework is still scanning apps", "Đã bật; khung hệ thống vẫn đang quét ứng dụng"), t("Check again shortly. Reboot if this persists.", "Hãy kiểm tra lại sau ít phút. Khởi động lại máy nếu tình trạng này kéo dài."))
                } else {
                    add(Level.INFO, t("Automatic allow", "Cho phép tự động"), t("Enabled; the system framework found ${status.fcmPackages} FCM apps", "Đã bật; khung hệ thống tìm thấy ${status.fcmPackages} ứng dụng FCM"), null)
                }
            }
        }

        /** Problems first, each group by the most recent push. */
        private fun addAppRows() {
            val apps = status.apps ?: return
            section(t("Allowed apps (${apps.size})", "Ứng dụng đã cho phép (${apps.size})"))
            if (apps.isEmpty()) {
                add(Level.WARN, t("No apps allowed yet", "Chưa cho phép ứng dụng nào"), t("Allow apps on the Apps tab, or enable automatic allow for FCM apps.", "Hãy cho phép ứng dụng ở tab Ứng dụng, hoặc bật cho phép tự động cho ứng dụng FCM."), null)
                return
            }
            val attention = ArrayList<Pair<Row, Long>>()
            val normal = ArrayList<Pair<Row, Long>>()
            for (name in apps) {
                val app = status.appChecks[name] ?: continue
                val verdict = AppVerdict.of(app, language)
                var label = env.label(name)
                if (app.auto) label += t(" (auto)", " (tự động)")
                val pushes = if (app.lastPush == 0L) t("No pushes received since boot", "Chưa nhận thông báo đẩy nào từ khi khởi động")
                else t("Push received ${env.relativeTime(app.lastPush)} · ${app.pushCount} since boot", "Đã nhận thông báo đẩy ${env.relativeTime(app.lastPush)} · ${app.pushCount} lần từ khi khởi động")
                val process = when {
                    app.running -> t("Running", "Đang chạy")
                    app.stopped -> t("Stopped; the module wakes it for a push", "Đã dừng; module đánh thức khi có thông báo đẩy")
                    else -> t("Not running", "Không chạy")
                }
                val detail = (verdict.text?.let { it + "\n" } ?: "") + pushes + " · " + process
                // Only a fully disabled app counts in the summary; a muted channel is often deliberate.
                val row = Row(
                    RowKind.CHECK, page, verdict.level, label, detail, verdict.hint, RowAction.AppDetails(name),
                    problem = verdict.level == Level.FAIL, packageName = name,
                )
                (if (verdict.attention) attention else normal) += row to app.lastPush
            }
            val order = compareBy<Pair<Row, Long>> { AppVerdict.rank(it.first.level) }.thenByDescending { it.second }
            if (attention.isNotEmpty()) {
                section(t("Needs attention (${attention.size})", "Cần chú ý (${attention.size})"))
                rows += attention.sortedWith(order).map { it.first }
            }
            if (normal.isNotEmpty()) {
                section(t("Normal (${normal.size})", "Bình thường (${normal.size})"))
                rows += normal.sortedWith(order).map { it.first }
            }
            note(t("“Push received” means GMS delivered the message to the app. If no notification appears, check the app and its notification settings.", "“Đã nhận thông báo đẩy” nghĩa là GMS đã chuyển tin nhắn tới ứng dụng. Nếu không thấy thông báo, hãy kiểm tra ứng dụng và cài đặt thông báo của nó."))
        }

        /** One row per event, newest first, under a section for each day. */
        private fun addEventRows() {
            val events = status.events ?: return
            section(t("Recent events (since boot, newest first)", "Sự kiện gần đây (từ khi khởi động, mới nhất ở trên)"))
            val timeline = SelfCheck.mergeEvents(events, status.pushEvents)
            if (timeline.lines.isEmpty()) {
                note(t("Screen state, deep Doze, network changes, FCM connections and pushes appear here.", "Trạng thái màn hình, Doze sâu, thay đổi mạng, kết nối FCM và thông báo đẩy sẽ hiện ở đây."))
                return
            }
            note(t("Screen state, deep Doze and network changes help correlate events, but do not prove the cause. “Reconnected” means two samples saw different connections; there may have been a disconnection or push delay in between. Sampling pauses while the device sleeps.", "Trạng thái màn hình, Doze sâu và thay đổi mạng giúp đối chiếu sự kiện nhưng không chứng minh nguyên nhân. “Kết nối lại” nghĩa là hai lần lấy mẫu thấy hai kết nối khác nhau; ở giữa có thể đã mất kết nối hoặc thông báo đẩy bị chậm. Việc lấy mẫu tạm dừng khi máy ngủ."))
            var day: String? = null
            for (line in timeline.lines) {
                // "MM-dd HH:mm:ss text"
                val stamped = line.length > 15 && line[5] == ' ' && line[14] == ' '
                val lineDay = if (stamped) line.substring(0, 5) else ""
                if (lineDay != day) {
                    day = lineDay
                    section(if (stamped) dayLabel(lineDay, language) else t("Other", "Khác"))
                }
                val text = if (stamped) line.substring(15) else line
                rows += Row(
                    RowKind.EVENT, page, Level.INFO, if (stamped) line.substring(6, 14) else "", language.wire(text).orEmpty(),
                    eventKind = SelfCheck.eventKind(text),
                )
            }
            timeline.notes.forEach {
                val translated = if (language.vietnamese) {
                    it.replace("Connection, network, screen and Doze events", "Sự kiện kết nối, mạng, bật/tắt màn hình và Doze")
                        .replace("Push history", "Lịch sử thông báo đẩy")
                } else {
                    it
                }
                note(language.wire(translated).orEmpty())
            }
        }
    }
}
