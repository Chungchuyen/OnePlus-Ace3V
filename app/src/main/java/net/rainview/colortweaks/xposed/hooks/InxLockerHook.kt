package net.rainview.colortweaks.xposed.hooks

import android.app.Activity
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.util.Log
import io.github.libxposed.api.XposedModule

/**
 * Tính năng InxLocker trong ColorTweaks: chặn yêu cầu cài/gỡ ứng dụng và
 * chuyển hướng sang trình cài đặt người dùng chọn. Viết gọn theo mô tả tính
 * năng của Chimioo/InxLocker (GPL-3.0), chạy dưới entry hook ColorTweaks.
 * Mặc định tắt; chỉ hoạt động trong các gói đã tick phạm vi LSPosed.
 */
object InxLockerHook {
    private const val TAG = "ColorTweaks-InxLocker"
    private const val OWN_PKG = "com.oneplus.ace3v"
    private const val EXTRA_REDIRECTED = "inx_redirected"
    private const val ACTION_CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val INSTALLER_PKGS = setOf(
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
    )

    data class Config(
        val enabled: Boolean,
        val installerPkg: String,
        val installerActivity: String,
        val interceptUninstall: Boolean,
        val interceptSession: Boolean,
        val forceComponent: Boolean,
    )

    fun init(module: XposedModule, packageName: String, config: () -> Config) {
        if (packageName == OWN_PKG) return
        // Bọc từng init hook: một hook lỗi không kéo sập hook còn lại.
        runCatching { hookStartActivity(module, config) }.onFailure {
            module.log(Log.ERROR, TAG, "Init hook hookStartActivity failed", it)
        }
        if (packageName in INSTALLER_PKGS) {
            runCatching { hookInstallerOnCreate(module, config) }.onFailure {
                module.log(Log.ERROR, TAG, "Init hook hookInstallerOnCreate failed", it)
            }
        }
    }


    /**
     * Chặn ngay trong system_server tại ActivityStarter.execute (cách của
     * upstream Chimioo/InxLocker): viết lại intent của request trước khi
     * activity mở, nên màn trình cài đặt hệ thống không hiện chen vào.
     * Hook startActivity/onCreate trong app giữ làm lớp dự phòng.
     */
    fun initSystemServer(module: XposedModule, classLoader: ClassLoader, config: () -> Config) {
        runCatching {
            val starter = classLoader.loadClass("com.android.server.wm.ActivityStarter")
            val execute = starter.getDeclaredMethod("execute")
            module.hook(execute).intercept { chain ->
                // Gate before any reflection: this hook sees every activity start
                // in system_server, and the feature is off by default.
                val cfg = config()
                if (!cfg.enabled || cfg.installerPkg.isBlank()) return@intercept chain.proceed()
                runCatching {
                    val thisObj = chain.thisObject
                    if (thisObj != null) {
                        val reqField = findField(thisObj.javaClass, "mRequest")
                        val request = reqField?.get(thisObj)
                        if (request != null) {
                            val intentField = findField(request.javaClass, "intent")
                            val intent = intentField?.get(request) as? Intent
                            val redirected = intent?.let { redirect(it, cfg) }
                            if (redirected != null && intentField != null) {
                                intentField.set(request, redirected)
                            }
                        }
                    }
                }.onFailure {
                    module.log(Log.ERROR, TAG, "ActivityStarter.execute hook failed", it)
                }
                chain.proceed()
            }
        }.onFailure {
            module.log(Log.ERROR, TAG, "Hook ActivityStarter.execute failed", it)
        }
    }

    // Field lookups are cached: ActivityStarter.execute is a hot path in
    // system_server and must not rescan superclasses on every activity start.
    private val fieldCache =
        java.util.concurrent.ConcurrentHashMap<Pair<Class<*>, String>, java.lang.reflect.Field?>()

    private fun findField(cls: Class<*>, name: String): java.lang.reflect.Field? {
        val key = cls to name
        if (fieldCache.containsKey(key)) return fieldCache[key]
        var c: Class<*>? = cls
        var found: java.lang.reflect.Field? = null
        while (c != null && found == null) {
            runCatching {
                val field = c.getDeclaredField(name)
                field.isAccessible = true
                found = field
            }
            c = c.superclass
        }
        fieldCache[key] = found
        return found
    }

    /** Chặn startActivity chứa yêu cầu cài/gỡ trong app đã tick phạm vi. */
    private fun hookStartActivity(module: XposedModule, config: () -> Config) {
        val targets = listOf(
            Activity::class.java.getDeclaredMethod("startActivity", Intent::class.java),
            Activity::class.java.getDeclaredMethod(
                "startActivity", Intent::class.java, Bundle::class.java,
            ),
            Activity::class.java.getDeclaredMethod(
                "startActivityForResult", Intent::class.java, Int::class.javaPrimitiveType,
            ),
            ContextWrapper::class.java.getDeclaredMethod("startActivity", Intent::class.java),
            ContextWrapper::class.java.getDeclaredMethod(
                "startActivity", Intent::class.java, Bundle::class.java,
            ),
        )
        targets.forEach { method ->
            runCatching {
                module.hook(method).intercept { chain ->
                    val cfg = config()
                    if (!cfg.enabled || cfg.installerPkg.isBlank()) {
                        return@intercept chain.proceed()
                    }
                    val intent = chain.args.firstOrNull() as? Intent
                    val redirected = intent?.let { redirect(it, cfg) }
                    if (redirected != null) {
                        val args = chain.args.toTypedArray()
                        args[0] = redirected
                        chain.proceed(args)
                    } else {
                        chain.proceed()
                    }
                }
            }.onFailure { module.log(Log.ERROR, TAG, "Hook $method failed", it) }
        }
    }

    /**
     * Yêu cầu cài đặt đã tới trình cài đặt hệ thống (gồm xác nhận session
     * CONFIRM_INSTALL): chuyển sang trình cài đặt đã chọn rồi đóng màn gốc.
     */
    private fun hookInstallerOnCreate(module: XposedModule, config: () -> Config) {
        runCatching {
            val method = Activity::class.java.getDeclaredMethod("onCreate", Bundle::class.java)
            module.hook(method).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.thisObject as? Activity
                val intent = activity?.intent
                val cfg = config()
                if (activity != null && intent != null && cfg.enabled) {
                    val redirected = redirect(intent, cfg)
                    if (redirected != null) {
                        runCatching {
                            redirected.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            activity.startActivity(redirected)
                            activity.finish()
                        }.onFailure {
                            module.log(Log.ERROR, TAG, "Redirect from installer failed", it)
                        }
                    }
                }
                result
            }
        }.onFailure { module.log(Log.ERROR, TAG, "Hook Activity.onCreate failed", it) }
    }

    private fun redirect(intent: Intent, cfg: Config): Intent? {
        if (!cfg.enabled || cfg.installerPkg.isBlank()) return null
        if (intent.getBooleanExtra(EXTRA_REDIRECTED, false)) return null
        if (intent.component?.packageName == cfg.installerPkg) return null
        if (intent.`package` == cfg.installerPkg) return null
        if (!isTarget(intent, cfg)) return null
        return Intent(intent).apply {
            putExtra(EXTRA_REDIRECTED, true)
            if (cfg.forceComponent && cfg.installerActivity.isNotBlank()) {
                component = ComponentName(cfg.installerPkg, cfg.installerActivity)
            } else {
                component = null
                setPackage(cfg.installerPkg)
            }
        }
    }

    private fun isTarget(intent: Intent, cfg: Config): Boolean {
        // Cài đặt hệ thống mở thẳng activity của trình cài đặt bằng component
        // (action rỗng), nên phải chặn cả intent nhắm vào packageinstaller,
        // nếu không màn gỡ của máy hiện trước rồi mới chuyển hướng.
        val comp = intent.component
        if (comp != null && comp.packageName in INSTALLER_PKGS) {
            return if (comp.className.contains("Uninstall", ignoreCase = true)) {
                cfg.interceptUninstall
            } else {
                true
            }
        }
        return when (intent.action) {
            Intent.ACTION_INSTALL_PACKAGE -> true
            Intent.ACTION_VIEW -> intent.type == APK_MIME ||
                intent.data?.path?.endsWith(".apk", ignoreCase = true) == true
            Intent.ACTION_DELETE, Intent.ACTION_UNINSTALL_PACKAGE -> cfg.interceptUninstall
            ACTION_CONFIRM_INSTALL -> cfg.interceptSession
            else -> false
        }
    }
}
