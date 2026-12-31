// Derived from MiToverG422/ONextBox, commit 1ce6ad3559c9c6ba33f8d8179b1ede55198961e2. GPL-3.0. See LICENSE and NOTICE.txt.
package io.github.zopulus.coogle.migration

import android.content.AttributionSource
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Binder
import android.os.Process
import android.os.UserHandle
import io.github.zopulus.coogle.FeatureConfig
import io.github.zopulus.coogle.FeaturePolicy
import io.github.zopulus.coogle.migration.AssistantRuntime.GOOGLE_APP_PACKAGE
import io.github.zopulus.coogle.migration.compat.ModernHookBridge
import io.github.zopulus.coogle.migration.compat.ModernReflect
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Google hotword permission-check compatibility, without persistent grants or package changes, excluding MANAGE_ASSISTANT_AUDIO. */
internal object OkGoogleHotwordCompatibilityHooker {
    private const val TAG = "OkGoogle"
    private const val PERMISSION_GRANTED = 0

    private val hotwordPermissions = setOf(
        "android.permission.MANAGE_VOICE_KEYPHRASES",
        "android.permission.MANAGE_SOUND_TRIGGER",
        "android.permission.CAPTURE_AUDIO_HOTWORD",
        "android.permission.MANAGE_HOTWORD_DETECTION",
    )

    private val permissionManagerClasses = listOf(
        "com.android.server.pm.permission.PermissionManagerService",
        "com.android.server.pm.permission.PermissionManagerServiceImpl",
        // Screen-off hotword data delivery is checked here with an
        // AttributionSource; dropping this class in Coogle 1.6.1 broke
        // "Ok Google" with the screen off while screen-on checks still passed.
        "com.android.server.pm.permission.PermissionManagerService\$PermissionCheckerService",
    )

    private val enrollmentPackages = listOf(
        "com.android.hotwordenrollment.okgoogle",
        "com.android.hotwordenrollment.xgoogle",
        "com.android.hotwordenrollment.ygoogle",
    )

    private val installedClasses = ConcurrentHashMap.newKeySet<String>()
    private val loggedFirstCheck = AtomicBoolean(false)
    private val loggedIdentityPresentation = AtomicBoolean(false)

    /** Called in system_server. The preference is intentionally latched until the next reboot. */
    fun hookSystemServer(classLoader: ClassLoader?) {
        if (!isEnabledAtProcessStart()) return

        var installedChecks = 0
        permissionManagerClasses.forEach { className ->
            val targetClass = ModernReflect.findClassIfExists(className, classLoader) ?: return@forEach
            val classKey = "${targetClass.name}@${System.identityHashCode(targetClass.classLoader)}"
            if (!installedClasses.add(classKey)) return@forEach

            for (method in targetClass.declaredMethods) {
                if (installPermissionCheckHook(method)) installedChecks++
            }
        }

        if (installedChecks > 0) {
            HookLog.i(TAG, "Installed $installedChecks hotword permission checks")
        } else {
            HookLog.w(TAG, "No supported permission-manager check was found")
        }
    }

    /** Google-process view of its own FLAG_SYSTEM bit, without changing package-manager state. */
    fun hookGoogleApp(classLoader: ClassLoader?) {
        if (!isEnabledAtProcessStart()) return

        val packageManagerClass = ModernReflect.findClassIfExists(
            "android.app.ApplicationPackageManager",
            classLoader,
        ) ?: return
        val classKey = "${packageManagerClass.name}@${System.identityHashCode(packageManagerClass.classLoader)}"
        if (!installedClasses.add(classKey)) return

        var installedChecks = 0
        packageManagerClass.declaredMethods
            .asSequence()
            .filter { method ->
                (method.name == "getApplicationInfo" || method.name == "getPackageInfo") &&
                    method.parameterTypes.firstOrNull() == String::class.java &&
                    (ApplicationInfo::class.java.isAssignableFrom(method.returnType) ||
                        PackageInfo::class.java.isAssignableFrom(method.returnType))
            }
            .forEach { method ->
                val installed = runCatching {
                    ModernHookBridge.hookInterceptor(method) { chain ->
                        val result = chain.proceed()
                        if (chain.getArg(0) != GOOGLE_APP_PACKAGE) return@hookInterceptor result
                        when (result) {
                            is ApplicationInfo -> result.flags = result.flags or ApplicationInfo.FLAG_SYSTEM
                            is PackageInfo -> result.applicationInfo?.let { info ->
                                info.flags = info.flags or ApplicationInfo.FLAG_SYSTEM
                            }
                            else -> return@hookInterceptor result
                        }
                        if (loggedIdentityPresentation.compareAndSet(false, true)) {
                            HookLog.i(TAG, "Presented system-app identity only to Google App self-check")
                        }
                        result
                    }
                }.onFailure {
                    HookLog.w(TAG, "Failed to install Google App identity compatibility", it)
                }.isSuccess
                if (installed) installedChecks++
            }

        if (installedChecks == 0) {
            HookLog.w(TAG, "Google App package-manager identity methods were not found")
        }
    }

    // Identity is never trusted from a package-name string alone: every
    // branch verifies the real UID against PackageManager. The attribution
    // branch (PermissionCheckerService, used for screen-off hotword data
    // delivery) verifies the UID of every link in the chain.
    private fun installPermissionCheckHook(method: Method): Boolean {
        if (method.returnType != Integer.TYPE) return false
        val text = String::class.java
        val types = method.parameterTypes
        val mode = when {
            method.name == "checkPermission" && types.size >= 2 &&
                types[0] == AttributionSource::class.java && types[1] == text -> "attribution"
            method.name == "checkUidPermission" && types.size >= 2 &&
                types[0] == Integer.TYPE && types[1] == text -> "uid"
            method.name == "checkPermission" && types.size >= 2 &&
                types[0] == text && types[1] == text -> "package"
            else -> return false
        }
        return runCatching {
            ModernHookBridge.hookInterceptor(method) { chain ->
                val permission = chain.getArg(1) as? String
                if (permission !in hotwordPermissions) return@hookInterceptor chain.proceed()
                val verified = try {
                    when (mode) {
                        "attribution" -> verifiedAttributionChain(chain.getArg(0) as? AttributionSource)
                        "uid" -> verifiedGoogleQuery(chain.getArg(0) as Int, byUid = true)
                        else -> chain.getArg(0) == GOOGLE_APP_PACKAGE &&
                            verifiedGoogleQuery(userIdArg(chain, types.size), byUid = false)
                    }
                } catch (error: Exception) {
                    HookLog.w(TAG, "Hotword identity unavailable", error)
                    false
                }
                if (!verified) return@hookInterceptor chain.proceed()
                if (loggedFirstCheck.compareAndSet(false, true)) {
                    HookLog.i(TAG, "Active: verified Google hotword query $permission via $mode")
                }
                PERMISSION_GRANTED
            }
        }.onFailure {
            HookLog.w(TAG, "Failed to hook ${method.declaringClass.name}#${method.name}", it)
        }.isSuccess
    }

    private fun userIdArg(chain: io.github.libxposed.api.XposedInterface.Chain, argCount: Int): Int {
        for (index in argCount - 1 downTo 2) {
            (chain.getArg(index) as? Int)?.let { return it }
        }
        return 0
    }

    private fun verifiedAttributionChain(source: AttributionSource?): Boolean {
        if (source == null) return false
        val caller = Binder.getCallingUid()
        if (caller != Process.SYSTEM_UID && !isGoogleOrEnrollmentUid(caller)) return false
        var link: AttributionSource? = source
        var sawGoogle = false
        var hops = 0
        while (link != null && hops < 8) {
            val uid = link.uid
            when {
                uid == Process.SYSTEM_UID -> Unit
                isGoogleUid(uid) -> sawGoogle = true
                isEnrollmentUid(uid) -> Unit
                else -> return false
            }
            link = link.next
            hops++
        }
        return sawGoogle || source.packageName == GOOGLE_APP_PACKAGE
    }

    private fun isGoogleUid(uid: Int): Boolean {
        if (uid <= 0) return false
        val system = AssistantRuntime.findSystemContext() ?: return false
        val app = runCatching {
            system.packageManager.getApplicationInfo(GOOGLE_APP_PACKAGE, 0)
        }.getOrNull() ?: return false
        return app.enabled && app.flags and ApplicationInfo.FLAG_SYSTEM != 0 && app.uid == uid
    }

    private fun isEnrollmentUid(uid: Int): Boolean {
        if (uid <= 0) return false
        val system = AssistantRuntime.findSystemContext() ?: return false
        return enrollmentPackages.any { pkg ->
            runCatching { system.packageManager.getApplicationInfo(pkg, 0).uid }.getOrNull() == uid
        }
    }

    private fun isGoogleOrEnrollmentUid(uid: Int): Boolean =
        isGoogleUid(uid) || isEnrollmentUid(uid)

    private fun verifiedGoogleQuery(target: Int, byUid: Boolean): Boolean {
        if (target < 0) return false
        val caller = Binder.getCallingUid()
        if (byUid && caller != Process.SYSTEM_UID && caller != target) return false
        val system = AssistantRuntime.findSystemContext() ?: return false
        val user = when {
            byUid -> UserHandle.getUserHandleForUid(target)
            target == 0 -> Process.myUserHandle()
            else -> UserHandle::class.java.getMethod("of", Integer.TYPE).invoke(null, target) as UserHandle
        }
        val context = if (user == Process.myUserHandle()) system else {
            Context::class.java.getMethod("createContextAsUser", UserHandle::class.java, Integer.TYPE)
                .invoke(system, user, 0) as Context
        }
        val pm = context.packageManager
        val app = try {
            pm.getApplicationInfo(GOOGLE_APP_PACKAGE, 0)
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            return false
        }
        if (!app.enabled || app.flags and ApplicationInfo.FLAG_SYSTEM == 0) return false
        if (UserHandle.getUserHandleForUid(app.uid) != user || (byUid && app.uid != target)) return false
        if (caller != Process.SYSTEM_UID && caller != app.uid) return false
        return pm.getPackagesForUid(app.uid)?.singleOrNull() == GOOGLE_APP_PACKAGE
    }

    private fun isEnabledAtProcessStart(): Boolean = runCatching {
        FeatureConfig.enabled(FeaturePolicy.HEY_GOOGLE)
    }.getOrDefault(false)
}
