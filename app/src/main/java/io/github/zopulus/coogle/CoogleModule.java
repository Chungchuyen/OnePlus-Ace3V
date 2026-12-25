package io.github.zopulus.coogle;

import com.quicktoolbox.kt.BuildConfig;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import io.github.zopulus.coogle.migration.AssistantRuntime;
import io.github.zopulus.coogle.migration.MigrationEntry;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class CoogleModule extends XposedModule {
    private final HookInstaller hooks = new HookInstaller();
    private volatile String processName;
    private volatile boolean unlockReceiverRegistered;
    private volatile boolean unlockReceiverAbandoned;
    private volatile boolean unlockRetryScheduled;

    @Override public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        processName = param.getProcessName();
        if (!SystemCompatibility.isColorOs17() || isIgnoredSubprocess(processName)) return;
        MigrationEntry.attach(this);
        try { FeatureConfig.attach(getRemotePreferences(FeatureConfig.GROUP)); }
        catch (Throwable failure) { hooks.error("Configuration unavailable; verified defaults retained",failure); }
        registerUnlockRefresh();
        hooks.info("Coogle " + BuildConfig.COOGLE_VERSION + " loaded in " + processName + "; framework=" + getFrameworkName()
                + " API=" + getApiVersion());
    }

    /**
     * Đọc lại cấu hình sau khi người dùng mở khóa máy. Lúc boot, bộ nhớ CE chưa
     * mở nên lần đọc đầu (getRemotePreferences) trả về trống rỗng và
     * FeatureConfig giữ các bit mặc định; ACTION_USER_UNLOCKED chỉ phát một lần
     * mỗi lần boot, ngay khi CE đã mở, nên đây là lúc đọc lại giá trị thật.
     * Receiver giữ thường trực, không unregister.
     *
     * v1.2.3: lúc nạp module ở system_server, system context / ActivityManager
     * có thể chưa sẵn sàng nên đăng ký receiver thất bại (NullPointerException
     * ở registerReceiver, đã thấy trong nhật ký LSPosed lúc 18:42:55 ngày
     * 2026-12-23). Trước đây code bỏ qua trong im lặng; giờ đăng ký lại khi
     * system context đã có (qua AssistantRuntime) và thử lại theo lịch cho tới
     * khi thành công, thất bại đều ghi log để nhìn thấy được.
     *
     * v1.2.4: chỉ đăng ký ở chỗ cần nó — system_server, SystemUI, Launcher
     * (các tiến trình khởi động lúc boot, trước khi mở khóa). Tiến trình app
     * thường (Gallery, Camera, Google app...) khởi động sau khi đã mở khóa nên
     * lần attach đầu đã đọc đúng cấu hình, không cần receiver; đăng ký ở đó
     * bằng system context còn bị ActivityManager từ chối (SecurityException:
     * package "android" không thuộc về tiến trình đó) và thử lại cũng không
     * bao giờ được. Đăng ký bằng context của chính tiến trình đó.
     */
    private void registerUnlockRefresh() {
        if (!needsUnlockRefresh(processName)) return;
        if (tryRegisterUnlockRefresh()) return;
        AssistantRuntime.INSTANCE.addSystemContextListener(() -> tryRegisterUnlockRefresh());
        scheduleUnlockRefreshRetry();
    }

    /**
     * Chỉ những tiến trình khởi động lúc boot (trước khi mở khóa) mới cần đọc
     * lại cấu hình sau mở khóa: system_server, SystemUI và Launcher. Các tiến
     * trình app khác khởi động sau khi đã mở khóa nên lần attach đầu đã đúng.
     */
    private static boolean needsUnlockRefresh(String processName) {
        return AssistantRuntime.SYSTEM_PACKAGE.equals(processName)
                || AssistantRuntime.SYSTEM_UI_PACKAGE.equals(processName)
                || AssistantRuntime.LAUNCHER_PACKAGE.equals(processName);
    }

    /**
     * Context để đăng ký receiver mở khóa, đúng package của tiến trình này:
     * system_server dùng system context (package "android", UID 1000 — đúng);
     * SystemUI / Launcher dùng Application context của chính tiến trình đó
     * (package của mình). Trả về null khi context chưa sẵn sàng (Application
     * chưa tạo) để gọi lại thử lại sau. Không bao giờ dùng system context ở
     * tiến trình app — ActivityManager sẽ từ chối vì sai attribution.
     */
    private Context unlockRefreshContext() {
        if (AssistantRuntime.SYSTEM_PACKAGE.equals(processName)) {
            return AssistantRuntime.INSTANCE.findSystemContext();
        }
        Context app = AssistantRuntime.INSTANCE.findApplicationContext();
        if (app != null && processName.equals(app.getPackageName())) return app;
        Context cached = AssistantRuntime.INSTANCE.getSystemContext();
        if (cached != null && processName.equals(cached.getPackageName())) return cached;
        return null;
    }

    private synchronized boolean tryRegisterUnlockRefresh() {
        if (unlockReceiverRegistered || unlockReceiverAbandoned) return true;
        try {
            Context context = unlockRefreshContext();
            if (context == null) {
                hooks.info("Unlock listener not registered yet: no application context");
                return false;
            }
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent intent) {
                    if (!Intent.ACTION_USER_UNLOCKED.equals(intent.getAction())) return;
                    try {
                        FeatureConfig.attach(getRemotePreferences(FeatureConfig.GROUP));
                        hooks.info("Coogle configuration reloaded after user unlock in " + processName);
                    } catch (Throwable failure) {
                        hooks.error("Could not reload configuration after user unlock", failure);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_USER_UNLOCKED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            unlockReceiverRegistered = true;
            hooks.info("Listening for user unlock in " + processName);
            reloadConfigIfUnlocked(context);
            return true;
        } catch (SecurityException failure) {
            // Sai attribution (context không khớp tiến trình này): thử lại với
            // cùng context cũng không bao giờ được nên dừng retry ngay.
            hooks.error("Could not listen for user unlock: wrong context for " + processName + "; will not retry", failure);
            unlockReceiverAbandoned = true;
            return true;
        } catch (Throwable failure) {
            hooks.error("Could not listen for user unlock; will retry", failure);
            return false;
        }
    }

    /**
     * Đăng ký muộn, đã lỡ broadcast mở khóa: nếu bộ nhớ CE đã mở thì đọc lại
     * cấu hình ngay, không chờ lần mở khóa sau (chỉ có một lần mỗi lần boot).
     */
    private void reloadConfigIfUnlocked(Context context) {
        try {
            android.os.UserManager userManager =
                    context.getSystemService(android.os.UserManager.class);
            if (userManager != null && userManager.isUserUnlocked()) {
                FeatureConfig.attach(getRemotePreferences(FeatureConfig.GROUP));
                hooks.info("Coogle configuration reloaded after user unlock in " + processName
                        + " (already unlocked)");
            }
        } catch (Throwable failure) {
            hooks.error("Could not check unlock state", failure);
        }
    }

    /** Thử lại đăng ký receiver theo lịch (2s, 3s, 5s, 10s, 15s, 20s), tới khi thành công. Chỉ thử lại khi context chưa sẵn sàng; lỗi sai attribution thì dừng ngay (xem tryRegisterUnlockRefresh). */
    private void scheduleUnlockRefreshRetry() {
        if (unlockRetryScheduled) return;
        unlockRetryScheduled = true;
        Thread retryThread = new Thread(() -> {
            long[] delaysMillis = {2000L, 3000L, 5000L, 10000L, 15000L, 20000L};
            for (long delay : delaysMillis) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ignored) {
                    return;
                }
                if (tryRegisterUnlockRefresh()) return;
            }
            hooks.info("Could not listen for user unlock after retries; configuration will only load at boot");
        }, "coogle-unlock-refresh");
        retryThread.setDaemon(true);
        retryThread.start();
    }

    @Override public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        if (!SystemCompatibility.isColorOs17()) return;
        MigrationEntry.hookSystem(param.getClassLoader());
        SearchBarFeatureHook.install(hooks, param.getClassLoader());
        SignalModelHooks.install(hooks, param.getClassLoader());
        hooks.info("SYSTEM native assistant and hotword initialization complete");
    }

    @Override public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        String packageName = param.getPackageName();
        if (!SystemCompatibility.isColorOs17() || isIgnoredSubprocess(processName)) return;
        ApplicationInfo appInfo = param.getApplicationInfo();
        ClassLoader loader = param.getClassLoader();
        switch (packageName) {
            case "com.google.android.apps.walletnfcrel" -> {
                if (FeatureConfig.enabled(FeaturePolicy.WALLET))
                    MigrationEntry.hookWalletPreview(loader, appInfo.sourceDir, appInfo.dataDir);
            }
            case "com.android.launcher" -> {
                try (var targets = new AppDexTargets(loader, appInfo.sourceDir, cacheDataDir(appInfo))) {
                    SearchBarHooks.install(hooks, loader, targets);
                    MigrationEntry.hookPackage(packageName, loader);
                    NavigationHooks.install(hooks, loader, targets);
                }
            }
            case "com.oplus.gesture" -> ActionButtonLensHooks.install(hooks, loader, appInfo.sourceDir, cacheDataDir(appInfo));
            case "com.oplus.camera" -> CameraLensHooks.install(hooks, loader, appInfo.sourceDir, cacheDataDir(appInfo));
            case FeatureScopes.WIRELESS_SETTINGS -> WirelessSettingsHooks.install(hooks, loader, appInfo.sourceDir, cacheDataDir(appInfo));
            case "com.android.settings" -> {
                SettingsHooks.installGoogleSettingsEntry(hooks, loader);
                MigrationEntry.hookPackage(packageName, loader);
                if (FeatureConfig.enabled(FeaturePolicy.NAVIGATION)) SettingsHooks.installSettingsNavigationSupport(hooks, loader);
            }
            case "com.android.systemui", "com.oplus.wallpapers" -> MigrationEntry.hookPackage(packageName, loader);
            case "com.google.android.googlequicksearchbox" -> {
                MigrationEntry.hookPackage(packageName, loader);
                boolean lensProcess = isLensProcess(processName);
                GoogleAppFeatureHooks.install(hooks, loader, lensProcess);
                if (lensProcess) LensHooks.installForApp(hooks, loader, appInfo.sourceDir, cacheDataDir(appInfo));
            }
        }
    }

    private static String cacheDataDir(ApplicationInfo info) {
        return info.deviceProtectedDataDir != null && !info.deviceProtectedDataDir.isEmpty()
                ? info.deviceProtectedDataDir : info.dataDir;
    }

    private static boolean isIgnoredSubprocess(String processName) {
        if (processName == null) return false;
        int colon = processName.indexOf(':');
        if (colon < 0) return false;
        String pkg = processName.substring(0, colon);
        return switch (pkg) {
            case "com.google.android.googlequicksearchbox" -> !processName.equals(pkg + ":interactor")
                    && !processName.equals(pkg + ":googleapp")
                    && !processName.equals(pkg + ":search");
            case FeatureScopes.WIRELESS_SETTINGS,
                 "com.oplus.camera",
                 GoogleAppFeatureHooks.GALLERY,
                 "com.oplus.gesture",
                 "com.oplus.wallpapers",
                 "com.android.launcher",
                 "com.google.android.apps.walletnfcrel" -> true;
            default -> false;
        };
    }

    private static boolean isLensProcess(String processName) {
        return processName == null
                || "com.google.android.googlequicksearchbox".equals(processName)
                || "com.google.android.googlequicksearchbox:googleapp".equals(processName)
                || "com.google.android.googlequicksearchbox:search".equals(processName);
    }

}
