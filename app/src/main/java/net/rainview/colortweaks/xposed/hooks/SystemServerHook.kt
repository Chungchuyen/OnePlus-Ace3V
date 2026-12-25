package net.rainview.colortweaks.xposed.hooks

import android.content.Intent
import android.util.Log
import io.github.libxposed.api.XposedModule

object SystemServerHook {
    private const val TAG = "ColorTweaks-Sys"
    private const val CLS_ACTIVITY_START_CONTROLLER =
        "com.android.server.am.OplusActivityStartController"
    private const val CLS_SECURITY_PERMISSION_MANAGER =
        "com.android.server.am.OplusSecurityPermissionManager"
    private const val CLS_MINI_PROGRAM_CONTROLLER =
        "com.android.server.am.OplusSecurityPermissionManager\$MiniProgramController"

    fun init(
        module: XposedModule,
        classLoader: ClassLoader,
        isDisableAppStartConfirmEnabled: () -> Boolean,
        isDisableMiniProgramConfirmEnabled: () -> Boolean,
    ) {
        runCatching {
            val clazz = classLoader.loadClass(CLS_ACTIVITY_START_CONTROLLER)
            val method = clazz.getDeclaredMethod("isInterceptActivityStart")
            module.hook(method).intercept { chain ->
                if (isDisableAppStartConfirmEnabled()) false else chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_ACTIVITY_START_CONTROLLER.isInterceptActivityStart()")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_ACTIVITY_START_CONTROLLER", it)
        }

        runCatching {
            val clazz = classLoader.loadClass(CLS_SECURITY_PERMISSION_MANAGER)
            val featureMethod = clazz.getDeclaredMethod("isMiniProgramFeatureEnabled")
            module.hook(featureMethod).intercept { chain ->
                if (isDisableMiniProgramConfirmEnabled()) false else chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_SECURITY_PERMISSION_MANAGER.isMiniProgramFeatureEnabled()")

            val blockPiMethod = clazz.declaredMethods.firstOrNull {
                it.name == "blockPendingIntent" && it.parameterCount == 9
            } ?: error("blockPendingIntent method not found")
            module.hook(blockPiMethod).intercept { chain ->
                if (isDisableMiniProgramConfirmEnabled()) false else chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_SECURITY_PERMISSION_MANAGER.blockPendingIntent()")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_SECURITY_PERMISSION_MANAGER", it)
        }

        runCatching {
            val clazz = classLoader.loadClass(CLS_MINI_PROGRAM_CONTROLLER)
            val checkMethod = clazz.getDeclaredMethod(
                "checkAllowStartActivity",
                Intent::class.java,
                String::class.java,
                String::class.java,
                Int::class.javaPrimitiveType,
            )
            module.hook(checkMethod).intercept { chain ->
                if (isDisableMiniProgramConfirmEnabled()) 0 else chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_MINI_PROGRAM_CONTROLLER.checkAllowStartActivity()")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_MINI_PROGRAM_CONTROLLER", it)
        }
    }
}
