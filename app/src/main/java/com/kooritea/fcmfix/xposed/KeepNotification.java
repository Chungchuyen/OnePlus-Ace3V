package com.kooritea.fcmfix.xposed;

import android.service.notification.NotificationListenerService;

import java.lang.reflect.Method;
import com.kooritea.fcmfix.libxposed.XC_MethodHook;
import com.kooritea.fcmfix.libxposed.XposedBridge;
import com.kooritea.fcmfix.libxposed.XposedHelpers;

import static com.kooritea.fcmfix.xposed.OplusHooks.runHook;

public class KeepNotification extends XposedModule{

    public KeepNotification(ClassLoader classLoader) {
        super(classLoader);
        runHook("NotificationManagerService#cancelAllNotificationsInt", this::startHook);
        runHook("PendingIntentController#removePendingIntentsForPackage", this::startPendingIntentHook);
    }
    
    protected void startHook() throws NoSuchMethodError, XposedHelpers.ClassNotFoundError {
        Class<?> clazz = XposedHelpers.findClass("com.android.server.notification.NotificationManagerService",classLoader);
        int hooks = 0;
        for (Method targetMethod : clazz.getDeclaredMethods()) {
            if (!"cancelAllNotificationsInt".equals(targetMethod.getName())) continue;
            String[] types = java.util.Arrays.stream(targetMethod.getParameterTypes())
                    .map(Class::getName).toArray(String[]::new);
            int finalReason_args_index = com.kooritea.fcmfix.util.NotificationSignature.reasonIndex(
                    targetMethod.getReturnType().getName(), types);
            final int finalPkg_args_index = 2;
            if (finalReason_args_index < 0) {
                logOnce("Unsupported notification signature: " + targetMethod);
                continue;
            }
            hooks++;
            XposedBridge.hookMethod(targetMethod,new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if(!isBootComplete){
                        return;
                    }
                    if (param.args.length <= Math.max(finalPkg_args_index, finalReason_args_index)
                            || !(param.args[finalPkg_args_index] instanceof String)
                            || !(param.args[finalReason_args_index] instanceof Integer)) {
                        printLog("Unsupported cancelAllNotificationsInt arguments");
                        return;
                    }
                    if(getBooleanConfig("disableAutoCleanNotification",false) && targetIsAllow((String) param.args[finalPkg_args_index])){
                        int reason = (int)param.args[finalReason_args_index];
                        if(reason == NotificationListenerService.REASON_PACKAGE_CHANGED){
                            param.setResult(null);
                        }
                        if(reason == 10020 || reason == 10021){ // cos15/oos15
                            param.setResult(null);
                        }
                    }
                }
            });
        }
        if (hooks == 0) throw new NoSuchMethodError();
    }

    /**
     * Android 15+ (stay_stopped): app vao trang thai dung thi he thong huy
     * MOI PendingIntent cua app do. Thong bao duoc giu lai o tren nhung
     * contentIntent/action/deleteIntent da bi huy, an vao chi mat thong bao
     * (autoCancel) ma khong mo app. Giu PendingIntent cho app duoc phep khi
     * tinh nang bat, chi chan ly do force-stop (1<<2); go cai dat/user stop
     * van huy nhu thuong. Bao gom thong bao nhom va nut action vi chung
     * dung chung PendingIntent cua app.
     */
    protected void startPendingIntentHook() throws NoSuchMethodError, XposedHelpers.ClassNotFoundError {
        Class<?> clazz = XposedHelpers.findClass(
                "com.android.server.am.PendingIntentController", classLoader);
        int hooks = 0;
        for (Method targetMethod : clazz.getDeclaredMethods()) {
            if (!"removePendingIntentsForPackage".equals(targetMethod.getName())) continue;
            hooks++;
            XposedBridge.hookMethod(targetMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isBootComplete) return;
                    // removePendingIntentsForPackage(String pkg, int userId,
                    // int appId, boolean doit, int cancelReason)
                    if (param.args.length < 5
                            || !(param.args[0] instanceof String)
                            || !(param.args[4] instanceof Integer)) return;
                    int cancelReason = (int) param.args[4];
                    if (cancelReason != (1 << 2)) return; // OWNER_FORCE_STOPPED
                    if (getBooleanConfig("disableAutoCleanNotification", false)
                            && targetIsAllow((String) param.args[0])) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (hooks == 0) throw new NoSuchMethodError();
    }
}
