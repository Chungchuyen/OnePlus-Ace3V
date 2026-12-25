package com.kooritea.fcmfix.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Self-check protocol and verdicts. The module app adds EXTRA_CHECK to the status query;
 * system_server then also answers the keys below, and the app turns them into verdicts.
 */
public final class SelfCheck {
    public static final String EXTRA_CHECK = "selfCheck";

    public static final String KEY_CONFIG_LOADED = "check.configLoaded";
    public static final String KEY_MANUAL_COUNT = "check.manualCount";
    public static final String KEY_AUTO_ALLOW = "check.autoAllow";
    /** Installed FCM apps system_server knows of, or UNKNOWN when it has not scanned. */
    public static final String KEY_FCM_PACKAGES = "check.fcmPackages";
    public static final String KEY_GMS_POLICY = "check.gmsPolicy";
    public static final String KEY_GMS_BUCKET = "check.gmsBucket";
    public static final String KEY_GMS_DOZE = "check.gmsDoze";
    /** "name=value" lines of the ColorOS settings the issue guide asks about. */
    public static final String KEY_SETTINGS = "check.settings";
    /** Packages system_server lets through, each with an APP_PREFIX + package Bundle. */
    public static final String KEY_APPS = "check.apps";
    /** GMS's FCM socket as system_server saw it: FCM_* state, remote, first-seen time. */
    public static final String KEY_FCM_STATE = "check.fcmState";
    public static final String KEY_FCM_REMOTE = "check.fcmRemote";
    /** Why the established FCM socket looks dead; absent when it looks alive. */
    public static final String KEY_FCM_STALL = "check.fcmStall";
    public static final String KEY_FCM_SINCE = "check.fcmSince";
    /** Connections replaced between samples; any delivery gap between them is unknown. */
    public static final String KEY_FCM_RECONNECTS = "check.fcmReconnects";
    /** Samples that found no connection after one had been up, and the longest such gap. */
    public static final String KEY_FCM_OUTAGES = "check.fcmOutages";
    public static final String KEY_FCM_LONGEST_OUTAGE = "check.fcmLongestOutage";
    /** Wall time a connection was last seen up; 0 before the first one. */
    public static final String KEY_FCM_LAST_SEEN = "check.fcmLastSeen";
    public static final String KEY_FCM_MONITOR_START = "check.fcmMonitorStart";
    /** Timeline lines, oldest first: screen, deep Doze, network and FCM connection changes. */
    public static final String KEY_EVENTS = "check.events";
    /** Push lines, oldest first, kept apart so a busy chat cannot push the night out of KEY_EVENTS. */
    public static final String KEY_PUSH_EVENTS = "check.pushEvents";
    /** Timeline texts start with these; the app colours and filters lines by them. */
    public static final String EVENT_PUSH = "Push → ";
    public static final String EVENT_FCM_UP = "FCM connected";
    public static final String EVENT_FCM_RECONNECT = "FCM reconnected";
    public static final String EVENT_FCM_RESTORED = "FCM connection restored";
    public static final String EVENT_FCM_DOWN = "FCM disconnected";
    public static final String EVENT_FCM_STALL = "FCM unresponsive";
    public static final String EVENT_FCM_AUTO_RECONNECT = "FCM auto-reconnect requested";
    public static final String EVENT_NETWORK = "Network";
    public static final String EVENT_SCREEN_ON = "Screen on";
    public static final String EVENT_SCREEN_OFF = "Screen off";
    public static final String EVENT_DOZE_ENTER = "Entered deep Doze";
    public static final String EVENT_DOZE_EXIT = "Left deep Doze";

    public enum EventKind { FCM_UP, FCM_RECONNECT, FCM_DOWN, NETWORK, SCREEN, DOZE, PUSH, OTHER }

    public static final int FCM_NONE = 0;
    public static final int FCM_CONNECTING = 1;
    public static final int FCM_CONNECTED = 2;
    public static final String APP_PREFIX = "check.app.";

    public static final String APP_AUTO = "auto";
    public static final String APP_NOTIFY = "notify";
    public static final String APP_BLOCKED_CHANNELS = "blockedChannels";
    public static final String APP_BUCKET = "bucket";
    public static final String APP_STOPPED = "stopped";
    public static final String APP_RUNNING = "running";
    public static final String APP_LAST_PUSH = "lastPush";
    public static final String APP_PUSH_COUNT = "pushCount";

    /** Value of an int key that could not be read on this firmware. */
    public static final int UNKNOWN = -1;

    public enum Level { OK, INFO, WARN, FAIL, UNKNOWN }

    public static final class Verdict {
        public final Level level;
        public final String text;
        /** What to do about it; null when nothing is needed. */
        public final String hint;

        Verdict(Level level, String text, String hint) {
            this.level = level;
            this.text = text;
            this.hint = hint;
        }
    }

    private SelfCheck() {
    }

    /** Oplus networking_control policy: a bitmask of 1 no mobile, 2 no Wi-Fi, 4 reject all. */
    public static Verdict gmsPolicy(int policy) {
        return ENGLISH.gmsPolicy(policy);
    }

    public static String bucketName(int bucket) {
        return ENGLISH.bucketName(bucket);
    }

    public static Verdict gmsBucket(int bucket) {
        return ENGLISH.gmsBucket(bucket);
    }

    public static Verdict gmsDoze(int state) {
        return ENGLISH.gmsDoze(state);
    }

    public static Verdict configSync(boolean remoteLoaded, int remoteManual, boolean remoteAuto,
                                     int localManual, boolean localAuto) {
        return ENGLISH.configSync(remoteLoaded, remoteManual, remoteAuto, localManual, localAuto);
    }

    public static Verdict appNotify(int notify, int blockedChannels) {
        return ENGLISH.appNotify(notify, blockedChannels);
    }

    /**
     * An auto-allowed app was not picked by the user, so notifications switched off are most
     * likely deliberate: report them without counting the app as a problem.
     */
    public static Verdict appNotify(int notify, int blockedChannels, boolean auto) {
        return ENGLISH.appNotify(notify, blockedChannels, auto);
    }

    public static String duration(long millis) {
        return ENGLISH.duration(millis);
    }

    /**
     * since is when system_server first saw the current socket and lastSeen when it last saw
     * one up; both come from samples about a minute apart while the CPU is awake.
     */
    public static Verdict fcmConnection(int state, String remote, long since, int reconnects, int outages,
                                        long longestOutage, long lastSeen, long monitorStart, long now) {
        return ENGLISH.fcmConnection(state, remote, since, reconnects, outages, longestOutage, lastSeen, monitorStart, now);
    }

    public static Verdict fcmConnection(int state, String remote, String stall, long since, int reconnects, int outages,
                                        long longestOutage, long lastSeen, long monitorStart, long now) {
        return ENGLISH.fcmConnection(state, remote, stall, since, reconnects, outages, longestOutage, lastSeen, monitorStart, now);
    }

    static String fcmHistory(int reconnects, int outages, long longestOutage) {
        return ENGLISH.fcmHistory(reconnects, outages, longestOutage);
    }

    public static EventKind eventKind(String text) {
        if (text.startsWith(EVENT_PUSH)) return EventKind.PUSH;
        if (text.startsWith(EVENT_FCM_UP) || text.startsWith(EVENT_FCM_RESTORED)) return EventKind.FCM_UP;
        if (text.startsWith(EVENT_FCM_RECONNECT) || text.startsWith(EVENT_FCM_AUTO_RECONNECT)) return EventKind.FCM_RECONNECT;
        if (text.startsWith(EVENT_FCM_DOWN) || text.startsWith(EVENT_FCM_STALL)) return EventKind.FCM_DOWN;
        if (text.startsWith(EVENT_NETWORK)) return EventKind.NETWORK;
        if (text.startsWith(EVENT_SCREEN_ON) || text.startsWith(EVENT_SCREEN_OFF)) return EventKind.SCREEN;
        if (text.startsWith(EVENT_DOZE_ENTER) || text.startsWith(EVENT_DOZE_EXIT)) return EventKind.DOZE;
        return EventKind.OTHER;
    }

    /** Events with an "MM-dd HH:mm:ss " prefix, merged newest first; LogRing's "…" lines go to notes. */
    public static final class Timeline {
        public final List<String> lines = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();
    }

    public static Timeline mergeEvents(List<String> events, List<String> pushes) {
        Timeline timeline = new Timeline();
        List<String> a = withoutNotes(events, "Connection, network, screen and Doze events", timeline.notes);
        List<String> b = withoutNotes(pushes, "Push history", timeline.notes);
        int i = a.size() - 1;
        int j = b.size() - 1;
        while (i >= 0 || j >= 0) {
            if (j < 0 || (i >= 0 && a.get(i).compareTo(b.get(j)) > 0)) timeline.lines.add(a.get(i--));
            else timeline.lines.add(b.get(j--));
        }
        return timeline;
    }

    private static List<String> withoutNotes(List<String> lines, String what, List<String> notes) {
        List<String> result = new ArrayList<>();
        if (lines == null) return result;
        for (String line : lines) {
            if (line.startsWith("…")) notes.add(what + ": " + line.replaceAll("[…()]", ""));
            else result.add(line);
        }
        return result;
    }

    /** null when the bucket needs no comment. */
    public static Verdict appBucket(int bucket) {
        return VIETNAMESE.appBucket(bucket);
    }

    private static final Checks ENGLISH = new Checks("en");
    private static final Checks VIETNAMESE = new Checks("vi");

    /** Immutable app-side formatter; hook callers use English as the wire language. */
    public static Checks forLanguage(String language) {
        return VIETNAMESE;
    }

    public static final class Checks {
        private final String language;

        private Checks(String language) { this.language = language; }

        private String t(String english, String vietnamese) {
            if ("vi".equals(language)) return vietnamese;
            return english;
        }

        public Verdict gmsPolicy(int policy) {
            if (policy < 0) return new Verdict(Level.UNKNOWN, t("Unavailable", "Không đọc được"), t("This firmware may not provide the service. Export a full report to investigate.", "Firmware này có thể không có dịch vụ đó. Hãy xuất báo cáo đầy đủ để kiểm tra."));
            if (policy == 0) return new Verdict(Level.OK, t("Unrestricted", "Không hạn chế"), null);
            String text = (policy & 4) != 0 ? t("All network access blocked", "Chặn mọi truy cập mạng")
                    : (policy & 3) == 3 ? t("Wi‑Fi and mobile data blocked", "Chặn Wi‑Fi và dữ liệu di động")
                    : (policy & 2) != 0 ? t("Wi‑Fi blocked", "Chặn Wi‑Fi") : t("Mobile data blocked", "Chặn dữ liệu di động");
            return new Verdict(Level.FAIL, text + t(" (", " (") + policy + t(")", ")"),
                    t("Select Battery in the LSPosed scope and reboot. If access is still blocked, see the troubleshooting guide about the missing Google network control.", "Hãy chọn Pin trong phạm vi LSPosed rồi khởi động lại máy. Nếu vẫn bị chặn, xem hướng dẫn khắc phục sự cố về việc thiếu mục quản lý mạng Google."));
        }

        public String bucketName(int bucket) {
            switch (bucket) {
                case 5: return t("Exempt", "Được miễn");
                case 10: return t("Active", "Đang hoạt động");
                case 20: return t("Working set", "Tập làm việc");
                case 30: return t("Frequent", "Thường xuyên");
                case 40: return t("Rare", "Hiếm khi dùng");
                case 45: return t("Restricted", "Bị hạn chế");
                case 50: return t("Never", "Không bao giờ");
                default: return String.valueOf(bucket);
            }
        }

        public Verdict gmsBucket(int bucket) {
            if (bucket < 0) return new Verdict(Level.UNKNOWN, t("Unavailable", "Không đọc được"), null);
            String text = bucketName(bucket) + t(" (", " (") + bucket + t(")", ")");
            if (bucket <= 30) return new Verdict(Level.OK, text, null);
            return new Verdict(Level.FAIL, text, t("The system restricted GMS. Background network access and jobs may be delayed. Reboot and check again; export a report if this persists.", "Hệ thống đã hạn chế GMS. Truy cập mạng và tác vụ nền có thể bị trì hoãn. Hãy khởi động lại máy rồi kiểm tra lại; xuất báo cáo nếu tình trạng này kéo dài."));
        }

        public Verdict gmsDoze(int state) {
            if (state < 0) return new Verdict(Level.UNKNOWN, t("Unavailable", "Không đọc được"), null);
            if (state > 0) return new Verdict(Level.OK, t("Allowlisted", "Đã vào danh sách cho phép"), null);
            return new Verdict(Level.FAIL, t("Not allowlisted", "Chưa vào danh sách cho phép"), t("The system framework Doze allowlist hook may not be working. Export a report.", "Hook danh sách cho phép Doze của khung hệ thống có thể không hoạt động. Hãy xuất báo cáo."));
        }

        public Verdict configSync(boolean remoteLoaded, int remoteManual, boolean remoteAuto,
                int localManual, boolean localAuto) {
            if (!remoteLoaded) {
                return new Verdict(Level.FAIL, t("The system framework has not loaded the configuration", "Khung hệ thống chưa tải cấu hình"), t("Toggle an app in FCMFix again, or reboot.", "Hãy bật/tắt lại một ứng dụng trong FCMFix, hoặc khởi động lại máy."));
            }
            if (remoteManual != localManual || remoteAuto != localAuto) {
                return new Verdict(Level.WARN, t("The system framework configuration is out of sync", "Cấu hình của khung hệ thống không đồng bộ"),
                        t("Android versions below 14 require a reboot after changes. Otherwise, reopen FCMFix and check again.", "Android dưới 14 cần khởi động lại máy sau khi thay đổi. Trường hợp khác, hãy mở lại FCMFix rồi kiểm tra lại."));
            }
            return new Verdict(Level.OK, t("In sync", "Đã đồng bộ"), null);
        }

        public Verdict appNotify(int notify, int blockedChannels) {
            return appNotify(notify, blockedChannels, false);
        }

        public Verdict appNotify(int notify, int blockedChannels, boolean auto) {
            if (notify == 0 && auto) {
                return new Verdict(Level.INFO, t("Notifications off", "Thông báo đã tắt"),
                        t("This app is allowed automatically. Enable its notifications if needed, or turn off its allow switch on Apps.", "Ứng dụng này được cho phép tự động. Hãy bật thông báo nếu cần, hoặc tắt công tắc cho phép của nó ở mục Ứng dụng."));
            }
            if (notify == 0) return new Verdict(Level.FAIL, t("Notifications off", "Thông báo đã tắt"), t("Enable notifications for this app in system settings.", "Hãy bật thông báo cho ứng dụng này trong cài đặt hệ thống."));
            if (notify < 0) return new Verdict(Level.UNKNOWN, t("Notification status unknown", "Không rõ trạng thái thông báo"), null);
            if (blockedChannels > 0) {
                return new Verdict(Level.WARN, blockedChannels + t(" notification channels off", " kênh thông báo đã tắt"),
                        t("Messages in these channels will not appear. Check the notification settings for this app.", "Tin nhắn trong các kênh này sẽ không hiện. Hãy kiểm tra cài đặt thông báo của ứng dụng này."));
            }
            return new Verdict(Level.OK, t("Notifications on", "Thông báo đã bật"), null);
        }

        public String duration(long millis) {
            long minutes = Math.max(0, millis) / 60_000;
            if (minutes < 1) return t("less than 1 min", "dưới 1 phút");
            if (minutes < 60) return minutes + t(" min", " phút");
            return (minutes / 60) + t(" hr ", " giờ ") + (minutes % 60) + t(" min", " phút");
        }

        public Verdict fcmConnection(int state, String remote, long since, int reconnects, int outages,
                long longestOutage, long lastSeen, long monitorStart, long now) {
            return fcmConnection(state, remote, null, since, reconnects, outages, longestOutage, lastSeen, monitorStart, now);
        }

        public Verdict fcmConnection(int state, String remote, String stall, long since, int reconnects, int outages,
                long longestOutage, long lastSeen, long monitorStart, long now) {
            String history = fcmHistory(reconnects, outages, longestOutage);
            if (state == FCM_CONNECTED && stall != null) {
                return new Verdict(Level.WARN, t("TCP connection ", "Kết nối TCP ") + remote + t(" still exists, but ", " vẫn còn, nhưng ") + stall + "\n" + history,
                        t("GMS may not be connected to FCM. Check FCM Diagnostics. If this persists, switch networks while the screen is on to let GMS reconnect.", "GMS có thể chưa kết nối được FCM. Hãy kiểm tra FCM Diagnostics. Nếu tình trạng này kéo dài, hãy chuyển mạng khi đang bật màn hình để GMS kết nối lại."));
            }
            if (state == FCM_CONNECTED) {
                String age = since - monitorStart < 120_000
                        ? t("Connected before monitoring started; observed for ", "Đã kết nối trước khi bắt đầu theo dõi; đã quan sát trong ") + duration(now - since)
                        : t("Connected for ", "Đã kết nối trong ") + duration(now - since);
                return new Verdict(Level.OK, t("Connected to ", "Đã kết nối tới ") + remote + "\n" + age + "\n" + history, null);
            }
            String down = lastSeen > 0 ? t("; disconnected for about ", "; đã mất kết nối khoảng ") + duration(now - lastSeen) : "";
            if (state == FCM_CONNECTING) {
                return new Verdict(Level.WARN, t("Connecting to ", "Đang kết nối tới ") + remote + t("; not connected yet", "; chưa kết nối được") + down + "\n" + history,
                        t("If this persists, port 5228 may be blocked or the proxy may be unavailable.", "Nếu tình trạng này kéo dài, cổng 5228 có thể bị chặn hoặc proxy không dùng được."));
            }
            if (state == FCM_NONE) {
                return new Verdict(Level.WARN, t("GMS has no detected FCM connection (ports 5228–5230, or mtalk.google.com on port 443)", "GMS không có kết nối FCM nào được phát hiện (cổng 5228–5230, hoặc mtalk.google.com qua cổng 443)")
                        + down + "\n" + history,
                        t("GMS may be reconnecting after wake-up or a network change. Check again shortly. A persistent failure usually indicates a network issue. Connections through a proxy on port 443 may not be detected; check actual push delivery.", "GMS có thể đang kết nối lại sau khi máy thức dậy hoặc đổi mạng. Hãy kiểm tra lại sau ít phút. Lỗi kéo dài thường do mạng. Kết nối qua proxy ở cổng 443 có thể không phát hiện được; hãy kiểm tra việc nhận thông báo đẩy thực tế."));
            }
            return new Verdict(Level.UNKNOWN, t("Cannot detect", "Không phát hiện được"), null);
        }

        public String fcmHistory(int reconnects, int outages, long longestOutage) {
            if (reconnects == 0 && outages == 0) return t("No disconnections or reconnects observed since boot", "Không ghi nhận mất kết nối hay kết nối lại nào từ khi khởi động");
            StringBuilder text = new StringBuilder(t("Since boot: ", "Từ khi khởi động: "));
            if (reconnects > 0) text.append(t("Reconnects: ", "Kết nối lại: ")).append(reconnects).append(t(" times", " lần"));
            if (outages > 0) {
                if (reconnects > 0) text.append(t(", ", ", "));
                text.append(t("Disconnections: ", "Mất kết nối: ")).append(outages).append(t(" times (longest about ", " lần (dài nhất khoảng ")).append(duration(longestOutage)).append(t(")", ")"));
            }
            if (outages == 0) text.append(t("; every sample had a connection. Disconnections or push delays between samples cannot be ruled out.", "; mọi lần lấy mẫu đều có kết nối. Không loại trừ được mất kết nối hoặc thông báo đẩy bị chậm giữa các lần lấy mẫu."));
            return text.toString();
        }

        public Verdict appBucket(int bucket) {
            if (bucket == 45 || bucket == 50) {
                return new Verdict(Level.WARN, t("Standby bucket: ", "Nhóm chờ: ") + bucketName(bucket),
                        t("The system heavily delays background jobs for this app, which may prevent message retrieval. Allow background activity in its battery settings.", "Hệ thống trì hoãn mạnh các tác vụ nền của ứng dụng này, có thể khiến không lấy được nội dung tin nhắn. Hãy cho phép hoạt động nền trong cài đặt pin của ứng dụng."));
            }
            return null;
        }
    }
}
