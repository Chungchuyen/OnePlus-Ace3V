package io.github.zopulus.coogle;

import com.quicktoolbox.kt.R;

import android.content.Context;
import android.content.SharedPreferences;

import static io.github.zopulus.coogle.FeatureConfig.requested;

/** Coordinates root configuration and LSPosed preferences across Activity instances. */
public final class CompanionSettings {
    public static final CompanionSettings INSTANCE = new CompanionSettings();
    private CompanionSettings() {}

    synchronized String save(Context context, SharedPreferences settings, String key, boolean enabled) throws Exception {
        if (!FeaturePolicy.requiresCompanion(key)) throw new IllegalArgumentException(key);
        boolean previousHey = requested(settings, FeaturePolicy.HEY_GOOGLE);
        boolean previousAuto = requested(settings, FeaturePolicy.ANDROID_AUTO);
        boolean previousCaption = requested(settings, FeaturePolicy.LIVE_CAPTION);
        boolean hey = FeaturePolicy.HEY_GOOGLE.equals(key) ? enabled : previousHey;
        boolean auto = FeaturePolicy.ANDROID_AUTO.equals(key) ? enabled : previousAuto;
        boolean caption = FeaturePolicy.LIVE_CAPTION.equals(key) ? enabled : previousCaption;
        var change = new CompanionInstaller.Change();
        try {
            String state = change.apply(context,
                    hey,
                    auto,
                    enabled && FeaturePolicy.ANDROID_AUTO.equals(key),
                    caption,
                    enabled && FeaturePolicy.LIVE_CAPTION.equals(key));
            if (enabled && !installed(state)) throw new UserException(R.string.cg_err_companion_required);
            syncPreferences(context, settings, hey, auto, caption, state,
                    hey && !FeaturePolicy.HEY_GOOGLE.equals(key) && settings.getBoolean("hey_blocked", false),
                    auto && !FeaturePolicy.ANDROID_AUTO.equals(key) && settings.getBoolean("auto_blocked", false),
                    caption && !FeaturePolicy.LIVE_CAPTION.equals(key) && settings.getBoolean("caption_blocked", false),
                    key);
            return state;
        } catch (Exception failure) {
            // No privileged command ran when the root handshake could not complete.
            if (RootShell.commandNotStarted(failure)) throw failure;
            try { change.rollback(); }
            catch (Exception rollback) { if (rollback != failure) failure.addSuppressed(rollback); }
            if (failure.getSuppressed().length != 0)
                throw new UserException(R.string.cg_err_companion_recovery, failure);
            throw failure;
        }
    }

    /**
     * Áp thật 3 công tắc companion vừa khôi phục từ sao lưu xuống companion
     * (features.conf) ngay trong lúc nhập, đúng đường lệnh như khi người
     * dùng tự tắt/bật công tắc. Trước đây nhập chỉ ghi prefs nên công tắc
     * hiện bật mà features.conf vẫn cũ, refresh() còn đánh dấu hey_blocked
     * và hook Hey Google bị chốt tắt sau khởi động lại — người dùng phải
     * tắt/bật tay mới gọi được Ok Google khi tắt màn hình.
     */
    public synchronized String applyImported(Context context, SharedPreferences settings,
                                             boolean hey, boolean auto, boolean caption) throws Exception {
        var change = new CompanionInstaller.Change();
        try {
            String state = change.apply(context, hey, auto, false, caption, false);
            if ((hey || auto || caption) && !installed(state))
                throw new UserException(R.string.cg_err_companion_required);
            syncPreferences(context, settings, hey, auto, caption, state,
                    false, false, false, FeaturePolicy.HEY_GOOGLE);
            // syncPreferences chỉ ghi khóa proxy chứa; ghi thẳng cả 8 khóa
            // xuống bản sao local để hey_blocked/companion_ready cũ trong
            // file sao lưu không chốt tắt hook ở lần khởi động sau.
            SharedPreferences.Editor local = context
                    .getSharedPreferences(FeatureConfig.GROUP, Context.MODE_PRIVATE).edit();
            local.putBoolean(FeaturePolicy.HEY_GOOGLE, hey);
            local.putBoolean(FeaturePolicy.ANDROID_AUTO, auto);
            local.putBoolean(FeaturePolicy.LIVE_CAPTION, caption);
            local.putBoolean("hey_blocked", false);
            local.putBoolean("auto_blocked", false);
            local.putBoolean("caption_blocked", false);
            local.putBoolean("companion_ready", installed(state));
            local.putBoolean("companion_known", !"MISSING".equals(state));
            local.commit();
            makeWorldReadable(context);
            return state;
        } catch (Exception failure) {
            if (RootShell.commandNotStarted(failure)) throw failure;
            try { change.rollback(); }
            catch (Exception rollback) { if (rollback != failure) failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    synchronized String refresh(SharedPreferences settings) throws Exception {
        return refresh(null, settings);
    }

    synchronized String refresh(Context context, SharedPreferences settings) throws Exception {
        CompanionInstaller.CheckResult result = CompanionInstaller.checkResult();
        String state = result.state();
        boolean hey = requested(settings, FeaturePolicy.HEY_GOOGLE);
        boolean auto = requested(settings, FeaturePolicy.ANDROID_AUTO);
        boolean caption = requested(settings, FeaturePolicy.LIVE_CAPTION);
        boolean mismatch = installed(state)
                && (hey != result.hey() || auto != result.auto() || caption != result.caption());
        // Refresh never rewrites a requested switch. A missing component only
        // suppresses its own runtime path until the two sides are reconciled.
        boolean unresolved = "PENDING".equals(state) || "UNVERIFIED".equals(state);
        syncPreferences(context, settings, hey, auto, caption, state,
                hey && !result.hey(),
                auto && (!result.auto() || unresolved && settings.getBoolean("auto_blocked", false)),
                caption && (!result.caption() || unresolved && settings.getBoolean("caption_blocked", false)),
                null);
        return mismatch ? "MISMATCH" : state;
    }

    synchronized String install(Context context, SharedPreferences settings) throws Exception {
        boolean hey = requested(settings, FeaturePolicy.HEY_GOOGLE);
        boolean auto = requested(settings, FeaturePolicy.ANDROID_AUTO);
        boolean caption = requested(settings, FeaturePolicy.LIVE_CAPTION);
        String proof = "";
        boolean missingCaption = false;
        if (caption) {
            try {
                proof = CaptionPackages.proof(context);
            } catch (UserException failure) {
                if (failure.messageRes != R.string.cg_err_live_caption_asi_not_installed
                        && failure.messageRes != R.string.cg_err_live_caption_pcs_not_installed) throw failure;
                missingCaption = true;
            }
        }
        String state;
        boolean stageAuto = auto, stageCaption = caption && !missingCaption;
        boolean install = true;
        while (true) {
            try {
                state = CompanionInstaller.installAndSetFeatures(context, hey, auto, stageAuto,
                        caption, stageCaption, proof, install);
                break;
            } catch (UserException failure) {
                if (stageAuto && failure.messageRes == R.string.cg_err_android_auto_not_installed) {
                    stageAuto = false;
                } else if (stageCaption && (failure.messageRes == R.string.cg_err_live_caption_asi_not_installed
                        || failure.messageRes == R.string.cg_err_live_caption_pcs_not_installed)) {
                    stageCaption = false;
                } else throw failure;
                // The installer has already succeeded. Retry only the remaining staging work.
                install = false;
            }
        }
        if (!installed(state) && !"DISABLED".equals(state))
            throw new UserException(R.string.cg_err_companion_required);
        try {
            syncPreferences(context, settings, hey, auto, caption, state, false, auto && !stageAuto, caption && !stageCaption, null);
        } catch (UserException | RuntimeException failure) {
            // The module is already installed. Reconcile on the next foreground check.
            throw new UserException(R.string.cg_err_companion_sync, failure);
        }
        return state;
    }

    private static void syncPreferences(Context context, SharedPreferences settings, boolean hey, boolean auto, boolean caption,
                                        String state, boolean heyBlocked, boolean autoBlocked, boolean captionBlocked,
                                        String authoritativeKey)
            throws UserException {
        boolean ready = installed(state), known = !"MISSING".equals(state);
        // Chỉ ghi bản sao local khi remote đọc được ít nhất một khóa tính năng
        // thật: đọc remote rỗng (service chưa bind) thì hey/auto/caption đều
        // là mặc định false, ghi xuống sẽ đè mất giá trị thật trên đĩa.
        // Khi đó bỏ qua lần ghi này, giữ nguyên file local.
        if (settings.contains(FeaturePolicy.HEY_GOOGLE)
                || settings.contains(FeaturePolicy.ANDROID_AUTO)
                || settings.contains(FeaturePolicy.LIVE_CAPTION)) {
            // Ghi bản sao local của 8 khóa này ngay cả khi giá trị remote đã khớp:
            // snapshot remote có thể đúng trong khi file trên đĩa thiếu hoặc cũ,
            // mà module vẫn cần đọc được file này sau khi mở khóa máy.
            // Chỉ ghi key proxy thực sự chứa (mẫu guard commit v1.8.1): key
            // vắng mặt giữ nguyên giá trị file local, không bị ghi đè thành
            // false — vd proxy có hey_google nhưng thiếu live_caption thì
            // live_caption=true trên đĩa (do import lúc chưa bind) được giữ.
            writeLocalPreferences(context, settings, hey, auto, caption, ready, known, heyBlocked, autoBlocked, captionBlocked, authoritativeKey);
        }
        // Chỉ commit những khóa proxy thực sự chứa: proxy đọc lệch/rỗng
        // (thiếu khóa) thì không được ghi đè giá trị thật trong remote prefs
        // thành false. Remote prefs sống trong SQLite của daemon LSPosed,
        // không phải file local — đọc rỗng lúc bind lại không có nghĩa là
        // chưa từng lưu. Khóa nào thiếu thì bỏ qua, giữ nguyên giá trị cũ
        // trong remote; đồng bộ hợp lệ (khóa có mặt) vẫn chạy như trước.
        // Ngoại lệ: khóa người dùng vừa bấm trong save() (authoritativeKey)
        // luôn được ghi — giá trị đó do người dùng vừa đặt, chắc chắn đúng
        // dù proxy đang rỗng.
        java.util.List<String> presentKeys = new java.util.ArrayList<>();
        SharedPreferences.Editor editor = settings.edit();
        boolean changed = false;
        if (settings.contains(FeaturePolicy.HEY_GOOGLE) || FeaturePolicy.HEY_GOOGLE.equals(authoritativeKey)) {
            editor.putBoolean(FeaturePolicy.HEY_GOOGLE, hey);
            presentKeys.add(FeaturePolicy.HEY_GOOGLE);
            changed |= hey != requested(settings, FeaturePolicy.HEY_GOOGLE);
        }
        if (settings.contains(FeaturePolicy.ANDROID_AUTO) || FeaturePolicy.ANDROID_AUTO.equals(authoritativeKey)) {
            editor.putBoolean(FeaturePolicy.ANDROID_AUTO, auto);
            presentKeys.add(FeaturePolicy.ANDROID_AUTO);
            changed |= auto != requested(settings, FeaturePolicy.ANDROID_AUTO);
        }
        if (settings.contains(FeaturePolicy.LIVE_CAPTION) || FeaturePolicy.LIVE_CAPTION.equals(authoritativeKey)) {
            editor.putBoolean(FeaturePolicy.LIVE_CAPTION, caption);
            presentKeys.add(FeaturePolicy.LIVE_CAPTION);
            changed |= caption != requested(settings, FeaturePolicy.LIVE_CAPTION);
        }
        if (settings.contains("hey_blocked")) {
            editor.putBoolean("hey_blocked", heyBlocked);
            presentKeys.add("hey_blocked");
            changed |= heyBlocked != settings.getBoolean("hey_blocked", false);
        }
        if (settings.contains("auto_blocked")) {
            editor.putBoolean("auto_blocked", autoBlocked);
            presentKeys.add("auto_blocked");
            changed |= autoBlocked != settings.getBoolean("auto_blocked", false);
        }
        if (settings.contains("caption_blocked")) {
            editor.putBoolean("caption_blocked", captionBlocked);
            presentKeys.add("caption_blocked");
            changed |= captionBlocked != settings.getBoolean("caption_blocked", false);
        }
        if (settings.contains("companion_ready")) {
            editor.putBoolean("companion_ready", ready);
            presentKeys.add("companion_ready");
            changed |= ready != settings.getBoolean("companion_ready", false);
        }
        if (settings.contains("companion_known")) {
            editor.putBoolean("companion_known", known);
            presentKeys.add("companion_known");
            changed |= known != settings.getBoolean("companion_known", false);
        }
        if (presentKeys.isEmpty() || !changed) return;
        FeatureConfig.commit(settings, editor,
                presentKeys.toArray(new String[0]));
    }

    /**
     * Ghi bản sao local của 8 khóa Coogle vào SharedPreferences nhóm "coogle"
     * của app (file shared_prefs/coogle.xml). Kênh remote (ghi qua libxposed
     * service) vẫn là kênh chính; bản sao này bỏ qua chuỗi ghi remote mong manh
     * đó để chắc chắn file trên đĩa luôn tồn tại với giá trị thật.
     *
     * Chỉ ghi key proxy remote ({@code settings}) thực sự chứa: key vắng mặt
     * giữ nguyên giá trị file local — proxy đọc lệch (thiếu key) không được
     * ghi đè giá trị thật trên đĩa thành false. Ngoại lệ: key người dùng vừa
     * bấm trong save() (authoritativeKey) luôn được ghi, giống guard commit
     * ở syncPreferences.
     */
    private static void writeLocalPreferences(Context context, SharedPreferences settings, boolean hey, boolean auto, boolean caption,
                                              boolean ready, boolean known,
                                              boolean heyBlocked, boolean autoBlocked, boolean captionBlocked,
                                              String authoritativeKey) {
        if (context == null || settings == null) return;
        try {
            SharedPreferences.Editor editor = context.getSharedPreferences(FeatureConfig.GROUP, Context.MODE_PRIVATE).edit();
            if (settings.contains(FeaturePolicy.HEY_GOOGLE) || FeaturePolicy.HEY_GOOGLE.equals(authoritativeKey))
                editor.putBoolean(FeaturePolicy.HEY_GOOGLE, hey);
            if (settings.contains(FeaturePolicy.ANDROID_AUTO) || FeaturePolicy.ANDROID_AUTO.equals(authoritativeKey))
                editor.putBoolean(FeaturePolicy.ANDROID_AUTO, auto);
            if (settings.contains(FeaturePolicy.LIVE_CAPTION) || FeaturePolicy.LIVE_CAPTION.equals(authoritativeKey))
                editor.putBoolean(FeaturePolicy.LIVE_CAPTION, caption);
            if (settings.contains("hey_blocked"))
                editor.putBoolean("hey_blocked", heyBlocked);
            if (settings.contains("auto_blocked"))
                editor.putBoolean("auto_blocked", autoBlocked);
            if (settings.contains("caption_blocked"))
                editor.putBoolean("caption_blocked", captionBlocked);
            if (settings.contains("companion_ready"))
                editor.putBoolean("companion_ready", ready);
            if (settings.contains("companion_known"))
                editor.putBoolean("companion_known", known);
            editor.commit();
            makeWorldReadable(context);
        } catch (Exception ignored) {
            // Ghi local chỉ là bản sao dự phòng; lỗi ở đây không được làm hỏng
            // đường lưu chính qua kênh remote.
        }
    }

    /**
     * Mở quyền đọc file shared_prefs/coogle.xml cho mọi tiến trình. Module chạy
     * trong system_server/SystemUI (UID khác app) và cần đọc file này trực tiếp
     * từ đĩa; SharedPreferences mặc định tạo file 0600 (chỉ app đọc được) nên
     * không mở quyền thì module sẽ không đọc được. File chỉ chứa 8 cờ boolean,
     * không có dữ liệu nhạy cảm. Không cần root: file thuộc về app nên app tự
     * đổi được quyền của nó. Phải làm sau mỗi lần ghi vì commit viết lại file
     * (temp + rename) sẽ đưa quyền về lại 0600.
     */
    static void makeWorldReadable(Context context) {
        if (context == null) return;
        try {
            java.io.File prefsFile = new java.io.File(context.getApplicationInfo().dataDir,
                    "shared_prefs/" + FeatureConfig.GROUP + ".xml");
            prefsFile.setReadable(true, false);
        } catch (Exception ignored) {
        }
    }

    static boolean shouldCheck(SharedPreferences settings) {
        return requested(settings, FeaturePolicy.HEY_GOOGLE)
                || requested(settings, FeaturePolicy.ANDROID_AUTO)
                || requested(settings, FeaturePolicy.LIVE_CAPTION)
                || settings.getBoolean("companion_ready", false)
                || settings.getBoolean("companion_known", false);
    }
    public static boolean installed(String state) {
        return switch (state) {
            case "MISMATCH", "READY", "PENDING", "UNVERIFIED", "UPDATE_AVAILABLE" -> true;
            default -> false;
        };
    }
}
