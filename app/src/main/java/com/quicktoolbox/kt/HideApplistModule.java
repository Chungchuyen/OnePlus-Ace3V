package com.quicktoolbox.kt;

// v1.4.2: KHÔNG còn đăng ký trong java_init.list. Ẩn danh sách ứng dụng
// chuyển sang module Zygisk HMA-OSS đầy đủ (xem HmaManager.kt); file này
// giữ lại làm tham khảo, không chạy, tránh cấu hình hai nơi.

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Process;

import com.kooritea.fcmfix.libxposed.XC_MethodHook;
import com.kooritea.fcmfix.libxposed.XposedBridge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.libxposed.api.XposedModuleInterface;

/**
 * Ẩn danh sách ứng dụng (tự triển khai tối thiểu, không dùng HMA/HMA-OSS):
 * hook PackageManagerService trong system_server, lọc kết quả truy vấn gói
 * cho đúng các app đích người dùng chọn. Mặc định tắt; không lọc cho
 * system/app hệ thống uid thấp, chính OnePlus Ace3V hay LSPosed manager.
 * Cấu hình ở RemotePreferences nhóm "hide_applist" (cùng cơ chế FCMfix),
 * đọc lại tối đa 2 giây một lần nên đổi cấu hình không cần khởi động lại;
 * app đích đang chạy có thể đã nhớ danh sách cũ, buộc dừng/mở lại là chắc.
 */
public class HideApplistModule extends io.github.libxposed.api.XposedModule {

    static final String PREFS = "hide_applist";
    private static final Set<String> NEVER_FILTER = new HashSet<>();
    static {
        NEVER_FILTER.add("com.oneplus.ace3v");
        NEVER_FILTER.add("org.lsposed.manager");
        NEVER_FILTER.add("io.github.libxposed.manager");
        NEVER_FILTER.add("android");
        NEVER_FILTER.add("com.android.systemui");
        NEVER_FILTER.add("com.android.settings");
    }

    private static volatile boolean enabled;
    private static volatile Set<String> targets = Collections.emptySet();
    // Cấu hình riêng từng app đích: gói -> [chế độ trắng?, danh sách app].
    private static volatile java.util.Map<String, Object[]> configs = Collections.emptyMap();
    // Cấu hình chung cũ (v1.4.0) dùng dự phòng cho app đích chưa có cấu hình riêng.
    private static volatile Set<String> hidden = Collections.emptySet();
    private static volatile boolean whitelist;
    private static volatile long lastReadMs;
    private static final ThreadLocal<Boolean> IN_CALLER_LOOKUP = new ThreadLocal<>();

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        XposedBridge.init(this);
        try {
            Class<?> pms = Class.forName(
                    "com.android.server.pm.PackageManagerService", false, param.getClassLoader());
            int hooked = 0;
            for (Method m : pms.getDeclaredMethods()) {
                String name = m.getName();
                boolean listMethod = name.equals("getInstalledPackages")
                        || name.equals("getInstalledApplications")
                        || name.equals("queryIntentActivities")
                        || name.equals("queryIntentServices")
                        || name.equals("queryIntentReceivers")
                        || name.equals("queryIntentContentProviders");
                boolean singleMethod = name.equals("getPackageInfo")
                        || name.equals("getApplicationInfo");
                if (!listMethod && !singleMethod) continue;
                if (singleMethod && (m.getParameterCount() == 0
                        || m.getParameterTypes()[0] != String.class)) continue;
                try {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            filter(p, listMethod);
                        }
                    });
                    hooked++;
                } catch (Throwable e) {
                    XposedBridge.log("[hide-applist] hook " + name + " failed: " + e);
                }
            }
            XposedBridge.log("[hide-applist] hooked " + hooked + " PackageManagerService methods");
        } catch (Throwable e) {
            XposedBridge.log("[hide-applist] install failed: " + e);
        }
    }

    private static void refreshConfig() {
        long now = System.currentTimeMillis();
        if (now - lastReadMs < 2000) return;
        lastReadMs = now;
        try {
            SharedPreferences prefs = XposedBridge.getRemotePreferences(PREFS);
            if (prefs == null) return;
            enabled = prefs.getBoolean("enabled", false);
            Set<String> t = prefs.getStringSet("targets", null);
            Set<String> h = prefs.getStringSet("hidden", null);
            targets = t == null ? Collections.emptySet() : new HashSet<>(t);
            hidden = h == null ? Collections.emptySet() : new HashSet<>(h);
            whitelist = "white".equals(prefs.getString("mode", "black"));
            java.util.Map<String, Object[]> map = new java.util.HashMap<>();
            for (String pkg : targets) {
                String mode = prefs.getString("cfg:" + pkg + ":mode", null);
                if (mode == null) continue;
                Set<String> apps = prefs.getStringSet("cfg:" + pkg + ":apps", null);
                map.put(pkg, new Object[]{"white".equals(mode),
                        apps == null ? Collections.emptySet() : new HashSet<>(apps)});
            }
            configs = map;
        } catch (Throwable e) {
            XposedBridge.log("[hide-applist] config read failed: " + e);
        }
    }

    /** Gói của tiến trình gọi, hoặc null nếu không cần/không được lọc. */
    private static String callerTarget() {
        int uid = Binder.getCallingUid();
        if (uid <= Process.SYSTEM_UID || uid == Process.myUid()) return null;
        if (Boolean.TRUE.equals(IN_CALLER_LOOKUP.get())) return null;
        try {
            IN_CALLER_LOOKUP.set(Boolean.TRUE);
            Class<?> appGlobals = Class.forName("android.app.AppGlobals");
            Object ipm = appGlobals.getMethod("getPackageManager").invoke(null);
            String[] packages = (String[]) ipm.getClass()
                    .getMethod("getPackagesForUid", int.class).invoke(ipm, uid);
            if (packages == null) return null;
            for (String pkg : packages) {
                if (NEVER_FILTER.contains(pkg)) return null;
                if (targets.contains(pkg)) return pkg;
            }
            return null;
        } catch (Throwable e) {
            return null;
        } finally {
            IN_CALLER_LOOKUP.remove();
        }
    }

    private static void filter(XC_MethodHook.MethodHookParam p, boolean listMethod) {
        try {
            if (p.getResult() == null) return;
            refreshConfig();
            if (!enabled || targets.isEmpty()) return;
            String caller = callerTarget();
            if (caller == null) return;
            Object[] cfg = configs.get(caller);
            boolean white = cfg != null ? (Boolean) cfg[0] : whitelist;
            @SuppressWarnings("unchecked")
            Set<String> list = cfg != null ? (Set<String>) cfg[1] : hidden;
            if (!white && list.isEmpty()) return;

            if (!listMethod) {
                String queried = (String) p.args[0];
                if (shouldHide(queried, caller, isSystemPackage(p.getResult()), white, list)) {
                    // Trả null: phía app nhận NameNotFoundException như gói không tồn tại.
                    p.setResult(null);
                }
                return;
            }

            Object result = p.getResult();
            List<?> resultList = extractList(result);
            if (resultList == null || resultList.isEmpty()) return;
            List<Object> kept = new ArrayList<>(resultList.size());
            boolean changed = false;
            for (Object item : resultList) {
                String pkg = packageOf(item);
                if (pkg != null && shouldHide(pkg, caller, isSystemPackage(item), white, list)) {
                    changed = true;
                } else {
                    kept.add(item);
                }
            }
            if (!changed) return;
            Object wrapped = wrapList(result, kept);
            if (wrapped != null) p.setResult(wrapped);
        } catch (Throwable e) {
            XposedBridge.log("[hide-applist] filter failed: " + e);
        }
    }

    /** Đen: ẩn app đã chọn. Trắng: chỉ cho thấy app được phép, chính app đích và app hệ thống thiết yếu. */
    private static boolean shouldHide(String pkg, String caller, boolean system,
                                      boolean white, Set<String> list) {
        if (pkg == null || pkg.equals(caller) || NEVER_FILTER.contains(pkg)) return false;
        if (white) return !list.contains(pkg) && !system;
        return list.contains(pkg);
    }

    private static boolean isSystemPackage(Object item) {
        ApplicationInfo ai = null;
        if (item instanceof ApplicationInfo) ai = (ApplicationInfo) item;
        else if (item instanceof PackageInfo) ai = ((PackageInfo) item).applicationInfo;
        else if (item instanceof ResolveInfo) {
            ResolveInfo r = (ResolveInfo) item;
            if (r.activityInfo != null) ai = r.activityInfo.applicationInfo;
            else if (r.serviceInfo != null) ai = r.serviceInfo.applicationInfo;
            else if (r.providerInfo != null) ai = r.providerInfo.applicationInfo;
        }
        return ai != null && (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }

    private static String packageOf(Object item) {
        if (item instanceof PackageInfo) return ((PackageInfo) item).packageName;
        if (item instanceof ApplicationInfo) return ((ApplicationInfo) item).packageName;
        if (item instanceof ResolveInfo) {
            ResolveInfo r = (ResolveInfo) item;
            if (r.activityInfo != null) return r.activityInfo.packageName;
            if (r.serviceInfo != null) return r.serviceInfo.packageName;
            if (r.providerInfo != null) return r.providerInfo.packageName;
        }
        return null;
    }

    /** ParceledListSlice.getList() hoặc List thường tuỳ bản Android/ColorOS. */
    private static List<?> extractList(Object result) throws Exception {
        if (result instanceof List) return (List<?>) result;
        Method getList = result.getClass().getMethod("getList");
        Object list = getList.invoke(result);
        return list instanceof List ? (List<?>) list : null;
    }

    private static Object wrapList(Object original, List<Object> kept) throws Exception {
        if (original instanceof List) return kept;
        return original.getClass().getConstructor(List.class).newInstance(kept);
    }
}
