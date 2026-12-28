package io.github.zopulus.coogle;

import com.quicktoolbox.kt.BuildConfig;

import com.quicktoolbox.kt.R;

import android.content.Context;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import static io.github.zopulus.coogle.RootShell.run;

/** Privileged operations for companion state, installation and configuration. */
public final class CompanionInstaller {
    private static final String DIR="/data/adb/modules/coogle_companion";
    static final int REQUIRED_PAYLOAD_REVISION = 5;
    private static final int CAPTION_PAYLOAD_REVISION = 13;

    /** payloadRevision khai trong module.prop; -1 neu thieu/khong phai so. */
    static int payloadRevisionOf(String moduleProp) {
        if (moduleProp == null) return -1;
        for (String line : moduleProp.split("\n")) {
            if (line.startsWith("payloadRevision=")) {
                try {
                    return Integer.parseInt(line.substring("payloadRevision=".length()).trim());
                } catch (NumberFormatException ignored) {
                    return -1;
                }
            }
        }
        return -1;
    }

    /**
     * payloadRevision cua zip companion dong trong APK nay; -1 neu khong doc
     * duoc. Zip trong repo co the la ban cu (CI moi ghi de Rev moi nhat), nen
     * moi quyet dinh "da cap nhat" phai dua tren so nay, khong dua tren
     * versionCode ghi de theo app.
     */
    public static int shippedPayloadRevision(Context context) {
        try (InputStream source = context.getAssets().open("coogle-companion.zip");
             ZipInputStream in = new ZipInputStream(source)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = in.getNextEntry()) != null) {
                if (!"module.prop".equals(entry.getName())) continue;
                java.io.ByteArrayOutputStream prop = new java.io.ByteArrayOutputStream();
                int read;
                while ((read = in.read(buffer)) > 0) prop.write(buffer, 0, read);
                return payloadRevisionOf(prop.toString(StandardCharsets.UTF_8.name()));
            }
        } catch (Exception ignored) {
        }
        return -1;
    }
    record CheckResult(String state, boolean hey, boolean auto, boolean caption) {}
    static CheckResult checkResult() throws Exception {
        String raw = run("recheck=1; " + statusCommand() + """
                printf 'CONFIG\\n'
                sed -e "s/^auto=1$/auto=$auto_ok/" -e "s/^caption=1$/caption=$caption_ok/" "$d/$config" 2>/dev/null || true
                """, 25).trim();
        int split = raw.lastIndexOf("\nCONFIG");
        if (split < 0) throw new UserException(R.string.cg_err_companion_status);
        String state = state(raw.substring(0, split));
        String config = raw.substring(split + "\nCONFIG".length()).trim();
        if (CompanionSettings.installed(state) && !config.matches("hey=[01]\\nauto=[01](\\ncaption=[01])?"))
            throw new UserException(R.string.cg_err_companion_status);
        boolean hey = false, auto = false, caption = false;
        for (String line : config.split("\n")) {
            switch (line) {
                case "hey=1" -> hey = true;
                case "auto=1" -> auto = true;
                case "caption=1" -> caption = true;
            }
        }
        return new CheckResult(state, hey, auto, caption);
    }
    // Only queried on demand. Never persist the live detector state in module.prop.
    static String detectorState() throws Exception {
        return run("d=" + DIR + "; [ -s \"$d/hotword-status.awk\" ] || exit 1; "
                + "set -o pipefail; dumpsys -t 4 voiceinteraction 2>/dev/null | "
                + "if [ -x /data/adb/ksu/bin/busybox ]; then /data/adb/ksu/bin/busybox awk -f \"$d/hotword-status.awk\"; "
                + "else awk -f \"$d/hotword-status.awk\"; fi", 7).trim();
    }

    // Persist one private undo record per module. A stale record cannot match another save.
    static final class Change {
        private final String id = java.util.UUID.randomUUID().toString();
        private boolean started;
        String apply(Context context, boolean hey, boolean auto, boolean stageAuto, boolean caption, boolean stageCaption) throws Exception {
            String proof = stageCaption ? CaptionPackages.proof(context) : "";
            started = true;
            String result = run("tx=" + id + "; " + controlCommand(hey, auto, stageAuto, caption, stageCaption, proof), 60);
            String trimmed = result.trim();
            // Preparation errors are returned before either configuration is touched.
            if (trimmed.startsWith("AUTO_") || trimmed.startsWith("CAPTION_")) started = false;
            return state(result);
        }
        void rollback() throws Exception {
            if (!started) return;
            run("for d in " + DIR + " /data/adb/modules_update/coogle_companion; do "
                    + "old=$d/features.previous; [ -f \"$old\" ] || continue; "
                    + "[ \"$(head -n 1 \"$old\")\" = " + id + " ] || continue; "
                    + "if [ \"$(sed -n '2p' \"$old\")\" = absent ]; then rm -f \"$d/features.conf\" || exit 1; "
                    + "else tail -n +2 \"$old\" > \"$d/features.conf.tmp\" && chmod 0600 \"$d/features.conf.tmp\" "
                    + "&& mv -f \"$d/features.conf.tmp\" \"$d/features.conf\" || exit 1; fi; "
                    + "rm -f \"$old\" || exit 1; done; exit 0", 20);
        }
    }
    private static String controlCommand(boolean heyGoogle, boolean androidAuto, boolean stageAuto,
                                         boolean liveCaption, boolean stageCaption, String proof) {
        String legacyConf = "hey=" + (heyGoogle ? "1" : "0") + "\\nauto=" + (androidAuto ? "1" : "0") + "\\n";
        String fullConf = legacyConf + "caption=" + (liveCaption ? "1" : "0") + "\\n";
        // Only the pending module will be mounted on the next boot. Stage there first
        // so an older live script cannot block the upgrade. Keep both configs in sync.
        String selectTarget = "t=" + DIR + "; if [ -f /data/adb/modules_update/coogle_companion/module.prop ]; then "
                + "t=/data/adb/modules_update/coogle_companion; fi; ";
        StringBuilder stage = new StringBuilder();
        if (stageAuto || stageCaption) {
            stage.append(selectTarget);
        }
        if (stageCaption) {
            stage.append("if [ -f \"$t/module.prop\" ] && { ! grep -q '^caption_proof_version=1$' \"$t/copy-caption.sh\" 2>/dev/null || ")
                    .append("[ \"$(sed -n 's/^payloadRevision=//p' \"$t/module.prop\")\" -lt ")
                    .append(CAPTION_PAYLOAD_REVISION).append(" ] 2>/dev/null; }; then ")
                    .append("echo CAPTION_UPDATE_REQUIRED; exit 0; fi; ");
        }
        if (stageAuto) {
            stage.append("if [ -f \"$t/copy-auto.sh\" ] && grep -q '^controlVersion=1$' \"$t/module.prop\"; then ")
                    .append("( . \"$t/copy-auto.sh\" && prepare_android_auto \"$t\" 1 ); case $? in ")
                    .append("0) ;; 2) echo AUTO_NOT_INSTALLED; exit 0;; 3) echo AUTO_QUERY_FAILED; exit 0;; ")
                    .append("*) if [ \"$(sed -n 's/^payloadRevision=//p' \"$t/module.prop\")\" -lt 10 ] 2>/dev/null; then echo AUTO_UPDATE_REQUIRED; ")
                    .append("else echo AUTO_STAGE_FAILED; fi; exit 0;; esac; fi; ");
        }
        if (stageCaption) {
            stage.append("if [ -f \"$t/copy-caption.sh\" ] && grep -q '^controlVersion=1$' \"$t/module.prop\"; then ")
                    .append("( . \"$t/copy-caption.sh\" && prepare_live_caption \"$t\" 1 '" + proof + "' ); case $? in ")
                    .append("0) ;; 2) echo CAPTION_ASI_MISSING; exit 0;; 3) echo CAPTION_QUERY_FAILED; exit 0;; ")
                    .append("4) echo CAPTION_PCS_MISSING; exit 0;; *) echo CAPTION_STAGE_FAILED; exit 0;; esac; fi; ");
        }
        return stage + "for d in " + DIR + " /data/adb/modules_update/coogle_companion; do "
                + "if [ -f \"$d/features.sh\" ] && grep -q '^controlVersion=1$' \"$d/module.prop\" 2>/dev/null; then "
                + "if [ -f \"$d/copy-caption.sh\" ]; then conf='" + fullConf + "'; else conf='" + legacyConf + "'; fi; "
                + "if ! printf \"$conf\" | cmp -s - \"$d/features.conf\"; then "
                + "if [ -n \"$tx\" ]; then umask 077; "
                + "{ echo \"$tx\" && if [ -f \"$d/features.conf\" ]; then cat \"$d/features.conf\"; else echo absent; fi; } "
                + "> \"$d/features.previous.tmp\" && mv -f \"$d/features.previous.tmp\" \"$d/features.previous\" "
                + "|| { echo CONFIG_WRITE_FAILED; exit 0; }; fi; "
                + "printf \"$conf\" > \"$d/features.conf.tmp\" && "
                + "chmod 0600 \"$d/features.conf.tmp\" && mv -f \"$d/features.conf.tmp\" \"$d/features.conf\" || { echo CONFIG_WRITE_FAILED; exit 0; }; "
                + "fi; fi; done; "
                + statusCommand();
    }
    // Reading state may retry an inconclusive boot check. Saving switches never waits for dumpsys.
    private static String statusCommand() {
        return """
                d=%s
                config=features.conf
                pending=0
                if [ -f /data/adb/modules_update/coogle_companion/module.prop ]; then
                    d=/data/adb/modules_update/coogle_companion
                    pending=1
                fi
                r=$(sed -n 's/^payloadRevision=//p' "$d/module.prop" 2>/dev/null)
                vc=$(sed -n 's/^versionCode=//p' "$d/module.prop" 2>/dev/null)
                case "$r" in ''|*[!0-9]*) r=0 ;; esac
                auto_ok=1
                caption_ok=1
                [ "$r" -lt 15 ] || [ -s "$d/auto-staged-info" ] || auto_ok=0
                [ -s "$d/caption-proof" ] || caption_ok=0
                runtime_status() {
                    auto_state=off
                    caption_state=off
                    if [ "$r" -ge 15 ] && grep -qx auto=1 "$d/$config"; then
                        auto_state=$(cat "$d/auto-status" 2>/dev/null)
                    fi
                    if grep -qx caption=1 "$d/$config"; then
                        caption_state=$(cat "$d/caption-status" 2>/dev/null)
                    fi
                    case "$auto_state:$caption_state" in
                        ready:ready|off:ready|ready:off|off:off) return 0 ;;
                        *) return 1 ;;
                    esac
                }
                if [ ! -f "$d/module.prop" ]; then echo MISSING
                elif [ -f %s/disable ] || [ -f %s/remove ] || [ -f "$d/disable" ] ||
                     [ -f "$d/remove" ] || [ -f "$d/component-error" ] || [ -f "$d/skip_mount" ]; then echo DISABLED
                elif ! grep -qx controlVersion=1 "$d/module.prop" || [ ! -f "$d/features.sh" ] ||
                     [ ! -f "$d/copy-auto.sh" ] || [ ! -f "$d/mount-google.sh" ] ||
                     ! [ "$r" -ge %d ] 2>/dev/null; then echo UPDATE_REQUIRED
                elif [ "$pending" = 1 ]; then echo PENDING
                else
                    b=$(cat /proc/sys/kernel/random/boot_id 2>/dev/null)
                    [ -n "$b" ] || exit 1
                    requested=$(cat "$d/features.conf" 2>/dev/null)
                    applied=$(cat "$d/applied-features.conf" 2>/dev/null)
                    if [ "$(cat "$d/applied-boot-id" 2>/dev/null)" != "$b" ]; then echo PENDING
                    elif [ "$requested" != "$applied" ] && [ "$requested" != "$(cat "$d/boot-request.conf" 2>/dev/null)" ]; then echo PENDING
                    else
                        config=applied-features.conf
                        health=READY
                        if ! runtime_status; then
                            if [ "$recheck" = 1 ] && [ "$r" -ge 15 ] && [ -f "$d/status.sh" ]; then
                                /system/bin/sh "$d/status.sh" >/dev/null 2>&1
                                runtime_status || health=UNVERIFIED
                            else
                                health=UNVERIFIED
                            fi
                        fi
                        [ "$auto_state" != failed ] || auto_ok=0
                        [ "$caption_state" != failed ] || caption_ok=0
                        if [ "$requested" != "$applied" ] ||
                           { [ "$auto_ok" = 0 ] && [ "$auto_state" != off ]; } ||
                           { [ "$caption_ok" = 0 ] && [ "$caption_state" != off ]; }; then echo MISMATCH
                        elif [ "$r" -lt %d ] || [ "$vc" != "%d" ]; then echo UPDATE_AVAILABLE
                        else echo "$health"; fi
                    fi
                fi
                """.formatted(DIR, DIR, DIR, REQUIRED_PAYLOAD_REVISION, BuildConfig.COMPANION_REVISION,
                        BuildConfig.VERSION_CODE);
    }
    private static String state(String output) throws java.io.IOException {
        output = output.trim();
        String state = output.substring(output.lastIndexOf('\n') + 1).trim();
        return switch (state) {
            case "MISSING", "DISABLED", "PENDING", "READY", "MISMATCH", "UNVERIFIED", "UPDATE_REQUIRED", "UPDATE_AVAILABLE" -> state;
            case "AUTO_NOT_INSTALLED" -> throw new UserException(R.string.cg_err_android_auto_not_installed);
            case "AUTO_QUERY_FAILED" -> throw new UserException(R.string.cg_err_android_auto_query);
            case "AUTO_STAGE_FAILED" -> throw new UserException(R.string.cg_err_android_auto_stage);
            case "AUTO_UPDATE_REQUIRED" -> throw new UserException(R.string.cg_err_android_auto_update);
            case "CAPTION_ASI_MISSING" -> throw new UserException(R.string.cg_err_live_caption_asi_not_installed);
            case "CAPTION_PCS_MISSING" -> throw new UserException(R.string.cg_err_live_caption_pcs_not_installed);
            case "CAPTION_QUERY_FAILED" -> throw new UserException(R.string.cg_err_live_caption_query);
            case "CAPTION_STAGE_FAILED" -> throw new UserException(R.string.cg_err_live_caption_stage);
            case "CAPTION_UPDATE_REQUIRED" -> throw new UserException(R.string.cg_err_live_caption_update);
            case "CONFIG_WRITE_FAILED" -> throw new UserException(R.string.cg_err_companion_write);
            default -> throw new UserException(R.string.cg_err_companion_status);
        };
    }
    /** Cài/cập nhật từ mục Companion, giữ nguyên cấu hình Hey Google/Android Auto/Live Caption hiện có. */
    public static String installPreservingFeatures(Context context) throws Exception {
        boolean hey = false;
        boolean auto = false;
        boolean caption = false;
        try {
            CheckResult current = checkResult();
            hey = current.hey();
            auto = current.auto();
            caption = current.caption();
        } catch (Throwable ignored) {
        }
        String proof = null;
        boolean stageCaption = caption;
        if (caption) {
            try {
                proof = CaptionPackages.proof(context);
            } catch (UserException e) {
                // Chưa cài Android System Intelligence/Private Compute Services:
                // vẫn cài/cập nhật companion, bỏ qua phần dàn dựng Live Caption.
                stageCaption = false;
            }
        }
        return installAndSetFeatures(context, hey, auto, auto, caption, stageCaption, proof, true);
    }

    static String installAndSetFeatures(Context context, boolean heyGoogle, boolean androidAuto, boolean stageAuto,
                                        boolean liveCaption, boolean stageCaption, String proof, boolean install) throws Exception {
        if (!install) {
            return state(run(controlCommand(heyGoogle, androidAuto, stageAuto,
                    liveCaption, stageCaption, proof), 60));
        }
        Path zip = context.getCacheDir().toPath().resolve("coogle-companion.zip");
        try {
            // Đóng gói lại với module.prop mang tên/version theo app
            // ("OnePlus Ace3V - Coogle Companion"); id, controlVersion,
            // payloadRevision và ghi nguồn gốc Coogle giữ nguyên để cài đè
            // đúng module cũ và cơ chế kiểm tra payload không đổi.
            int shippedPayload = -1;
            try (InputStream source = context.getAssets().open("coogle-companion.zip");
                 ZipInputStream in = new ZipInputStream(source);
                 OutputStream fileOut = Files.newOutputStream(zip);
                 ZipOutputStream out = new ZipOutputStream(fileOut)) {
                byte[] buffer = new byte[8192];
                ZipEntry entry;
                while ((entry = in.getNextEntry()) != null) {
                    out.putNextEntry(new ZipEntry(entry.getName()));
                    if ("module.prop".equals(entry.getName())) {
                        java.io.ByteArrayOutputStream prop = new java.io.ByteArrayOutputStream();
                        int propRead;
                        while ((propRead = in.read(buffer)) > 0) prop.write(buffer, 0, propRead);
                        String original = prop.toString(StandardCharsets.UTF_8.name());
                        shippedPayload = payloadRevisionOf(original);
                        out.write(renamedModuleProp(original).getBytes(StandardCharsets.UTF_8));
                    } else {
                        int read;
                        while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    }
                    out.closeEntry();
                }
            }
            // Payload dong trong APK cu hon muc Live Caption can: cai phan
            // con lai binh thuong va bao trang thai that (UPDATE_AVAILABLE),
            // khong nem CAPTION_UPDATE_REQUIRED sau khi module da cai xong
            // khien nguoi dung tuong cai that bai va bam cai lai vo ich.
            boolean effectiveStageCaption = stageCaption
                    && shippedPayload >= CAPTION_PAYLOAD_REVISION;
            String command = controlCommand(heyGoogle, androidAuto, stageAuto,
                    liveCaption, effectiveStageCaption, proof);
            return state(run("ksud=/data/adb/ksu/bin/ksud; [ -x \"$ksud\" ] || ksud=/data/adb/ksud; "
                    + "\"$ksud\" module install '" + zip.toString().replace("'", "'\\''") + "' >/dev/null 2>&1 && "
                    + "rm -f " + DIR + "/applied-boot-id /data/adb/modules_update/coogle_companion/applied-boot-id && { "
                    + command + "}", 120));
        } finally {
            try { Files.deleteIfExists(zip); } catch (Exception ignored) {}
        }
    }
    static String renamedModuleProp(String original) {
        // Chi dong dau version theo app khi payload that su dat revision app
        // yeu cau. Payload cu (build ngoai CI chua duoc ghi de zip moi) ma
        // mang versionCode moi se lua co che tu cap nhat la "da dung ban",
        // khong bao gio tu sua duoc va Live Caption ket trang thai can cap
        // nhat; giu nguyen version/versionCode goc de trang thai bao that.
        boolean currentPayload = payloadRevisionOf(original) >= BuildConfig.COMPANION_REVISION;
        StringBuilder result = new StringBuilder();
        boolean sawName = false;
        boolean sawVersion = false;
        boolean sawVersionCode = false;
        for (String line : original.split("\n")) {
            if (line.startsWith("name=")) {
                result.append("name=OnePlus Ace3V - Coogle Companion\n");
                sawName = true;
            } else if (line.startsWith("versionCode=")) {
                if (currentPayload) {
                    result.append("versionCode=").append(BuildConfig.VERSION_CODE).append("\n");
                } else {
                    result.append(line).append("\n");
                }
                sawVersionCode = true;
            } else if (line.startsWith("version=")) {
                if (currentPayload) {
                    result.append("version=v").append(BuildConfig.VERSION_NAME).append("\n");
                } else {
                    result.append(line).append("\n");
                }
                sawVersion = true;
            } else if (!line.isEmpty()) {
                result.append(line).append("\n");
            }
        }
        if (!sawName) result.append("name=OnePlus Ace3V - Coogle Companion\n");
        if (currentPayload && !sawVersion) result.append("version=v").append(BuildConfig.VERSION_NAME).append("\n");
        if (currentPayload && !sawVersionCode) result.append("versionCode=").append(BuildConfig.VERSION_CODE).append("\n");
        return result.toString();
    }

    private CompanionInstaller() {}
}
