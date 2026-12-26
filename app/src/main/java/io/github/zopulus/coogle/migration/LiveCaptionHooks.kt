package io.github.zopulus.coogle.migration

import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.os.Binder
import io.github.zopulus.coogle.CaptionPackages
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.service.quicksettings.Tile
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.accessibility.CaptioningManager
import io.github.libxposed.api.XposedInterface
import io.github.zopulus.coogle.FeatureConfig
import io.github.zopulus.coogle.FeaturePolicy
import io.github.zopulus.coogle.migration.AssistantFeatureHooks.SYSTEM_SERVER_PM_CLASSES
import io.github.zopulus.coogle.migration.AssistantRuntime.findSystemContext
import io.github.zopulus.coogle.migration.AssistantRuntime.installedHooks
import io.github.zopulus.coogle.migration.AssistantRuntime.log
import io.github.zopulus.coogle.migration.AssistantRuntime.markClassHooked
import io.github.zopulus.coogle.migration.AssistantRuntime.systemContext
import io.github.zopulus.coogle.migration.AssistantRuntime.unmarkClassHooked
import io.github.zopulus.coogle.migration.AssistantSystemUiHooks.withExpRegion
import io.github.zopulus.coogle.migration.compat.ModernHookBridge as XposedBridge
import io.github.zopulus.coogle.migration.compat.ModernReflect as XposedHelpers
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal object LiveCaptionHooks {
    const val ASI_PACKAGE = "com.google.android.as"
    private const val ASI_CAPTIONS_SERVICE =
        "com.google.android.as/com.google.android.apps.miphone.aiai.captions.SystemCaptionsManagerService"
    private const val CAPTIONS_TILE_SUFFIX = "CaptionsTileService"
    private const val ROLE_SYSTEM_AUDIO_INTELLIGENCE = "android.app.role.SYSTEM_AUDIO_INTELLIGENCE"

    // v1.5.1: một đường toggle duy nhất + chống bấm kép. Trước đây đường
    // gốc bất đồng bộ và fallback sau 350ms cùng chạy: fallback bật, đường
    // gốc về muộn đảo lại, icon đổi nhưng phụ đề không kích hoạt (Nguyễn
    // báo lúc hiện lúc mất, ấn không tác dụng).
    @Volatile private var lastCaptionToggleMs = 0L
    @Volatile private var lastEnsureComponentsMs = 0L
    @Volatile private var captionComponentNames: List<String>? = null
    @Volatile private var loggedComponentState = false

    private val roleTargets = ConcurrentHashMap.newKeySet<Class<*>>()
    private val roleAttempts = ConcurrentHashMap<Int, Int>()
    private val checkingPackages = ThreadLocal<Boolean>()

    private val captionsServiceConfigResId: Int by lazy {
        runCatching {
            Class.forName("com.android.internal.R\$string")
                .getField("config_defaultSystemCaptionsManagerService")
                .getInt(null)
        }.getOrElse {
            Resources.getSystem().getIdentifier(
                "config_defaultSystemCaptionsManagerService",
                "string",
                "android",
            )
        }
    }

    fun hookSystemServer(classLoader: ClassLoader) {
        val resId = captionsServiceConfigResId
        if (resId != 0) {
            hookSystemCaptionsStartup(classLoader, resId)
            hookSystemCaptionsNameResolver(classLoader, resId)
            hookSystemCaptionsPackageLookup(classLoader, resId)
        }
        if (!installRoleHooks(classLoader)) {
            hookRoleServiceLoader(classLoader)
        }
    }

    fun hookSystemUi(classLoader: ClassLoader) {
        hookVolumeControllerCaptionsGate(classLoader)
        hookVolumeDialogCaptionsGate(classLoader)
        hookQsTileCaptionsSuppression(classLoader)
        hookQsTileCaptionsStateSync(classLoader)
    }

    private fun hookSystemCaptionsStartup(classLoader: ClassLoader, resId: Int) {
        val cls = XposedHelpers.findClassIfExists("com.android.server.SystemServer", classLoader) ?: return
        val group = "system:captions-startup"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val methods = cls.declaredMethods.filter { method ->
                method.name == "deviceHasConfigString" &&
                    method.returnType == java.lang.Boolean.TYPE &&
                    method.parameterCount == 2 &&
                    method.parameterTypes[1] == Int::class.javaPrimitiveType
            }
            check(methods.isNotEmpty()) { "SystemServer#deviceHasConfigString not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        if (chain.getArg(1) == resId && serviceReady(0)) true
                        else chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook SystemServer#deviceHasConfigString for Live Caption", it)
        }
    }

    private fun hookSystemCaptionsNameResolver(classLoader: ClassLoader, resId: Int) {
        val cls = XposedHelpers.findClassIfExists(
            "com.android.server.infra.FrameworkResourcesServiceNameResolver",
            classLoader,
        ) ?: return
        val group = "system:captions-name-resolver"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val resField = XposedHelpers.findField(cls, "mStringResourceId").apply {
                require(type == Int::class.javaPrimitiveType)
            }
            val methods = cls.declaredMethods.filter { method ->
                method.name == "readServiceName" &&
                    method.returnType == String::class.java &&
                    method.parameterCount == 1 &&
                    method.parameterTypes[0] == Int::class.javaPrimitiveType
            }
            check(methods.isNotEmpty()) { "FrameworkResourcesServiceNameResolver#readServiceName not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val instance = chain.thisObject
                        if (instance != null && resField.getInt(instance) == resId && serviceReady(chain.getArg(0) as Int)) {
                            ASI_CAPTIONS_SERVICE
                        } else {
                            chain.proceed()
                        }
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook FrameworkResourcesServiceNameResolver for Live Caption", it)
        }
    }

    private fun hookSystemCaptionsPackageLookup(classLoader: ClassLoader, resId: Int) {
        SYSTEM_SERVER_PM_CLASSES.forEach { className ->
            val cls = XposedHelpers.findClassIfExists(className, classLoader)
                ?: XposedHelpers.findClassIfExists(className, ClassLoader.getSystemClassLoader())
                ?: return@forEach
            val group = "system:captions-package-lookup"
            if (!markClassHooked(cls, group)) return@forEach
            val byResMethods = cls.declaredMethods.filter { method ->
                method.name == "getPackageFromComponentString" &&
                    !Modifier.isAbstract(method.modifiers) &&
                    method.returnType == String::class.java &&
                    method.parameterCount == 1 &&
                    method.parameterTypes[0] == Int::class.javaPrimitiveType
            }
            val directMethods = cls.declaredMethods.filter { method ->
                method.name == "getSystemCaptionsServicePackageName" &&
                    !Modifier.isAbstract(method.modifiers) &&
                    method.returnType == String::class.java &&
                    method.parameterCount == 0
            }
            if (byResMethods.isEmpty() && directMethods.isEmpty()) {
                unmarkClassHooked(cls, group)
                return@forEach
            }
            runCatching {
                XposedBridge.atomic {
                    byResMethods.forEach { method ->
                        XposedBridge.hookInterceptor(method) { chain ->
                            if (chain.getArg(0) == resId && serviceReady(0)) ASI_PACKAGE
                            else chain.proceed()
                        }
                    }
                    directMethods.forEach { method ->
                        XposedBridge.hookInterceptor(method) { chain ->
                            val original = chain.proceed() as? String
                            if (!original.isNullOrEmpty() || !liveCaptionActive()) original
                            else if (serviceReady(0)) ASI_PACKAGE else original
                        }
                    }
                }
            }.onFailure {
                unmarkClassHooked(cls, group)
                log("Failed to hook Live Caption package lookup in $className", it)
            }
        }
    }

    private fun hookRoleServiceLoader(classLoader: ClassLoader) {
        val managerClass = XposedHelpers.findClassIfExists(
            "com.android.server.SystemServiceManager",
            classLoader,
        ) ?: return
        val key = "system:role-service-loader"
        if (!installedHooks.add(key)) return
        runCatching {
            val methods = managerClass.declaredMethods.filter { method ->
                method.name == "startService" &&
                    method.parameterCount == 1 &&
                    method.parameterTypes[0].name == "com.android.server.SystemService"
            }
            check(methods.isNotEmpty()) { "SystemServiceManager#startService(SystemService) not found" }
            val handles = CopyOnWriteArrayList<XposedInterface.HookHandle>()
            XposedBridge.atomic {
                methods.forEach { method ->
                    handles += XposedBridge.hookInterceptor(method) { chain ->
                        val service = chain.getArg(0)
                        if (service?.javaClass?.name == "com.android.role.RoleService" &&
                            service.javaClass.classLoader?.let(::installRoleHooks) == true) {
                            handles.forEach { handle -> runCatching { handle.unhook() } }
                            handles.clear()
                        }
                        chain.proceed()
                    }
                }
            }
        }.onFailure {
            installedHooks.remove(key)
            log("Failed to hook SystemServiceManager for RoleService", it)
        }
    }

    private fun installRoleHooks(classLoader: ClassLoader): Boolean {
        val roleCls = XposedHelpers.findClassIfExists("com.android.role.controller.model.Role", classLoader)
        if (roleCls != null && markClassHooked(roleCls, "system:captions-role-default-holders")) {
            runCatching {
                val getNameMethod = roleCls.getDeclaredMethod("getName").apply {
                    require(returnType == String::class.java)
                    isAccessible = true
                }
                val methods = roleCls.declaredMethods.filter { method ->
                    method.name == "getDefaultHoldersAsUser" &&
                        List::class.java.isAssignableFrom(method.returnType) &&
                        method.parameterCount == 2
                }
                check(methods.isNotEmpty()) { "Role#getDefaultHoldersAsUser not found" }
                XposedBridge.atomic {
                    methods.forEach { method ->
                        XposedBridge.hookInterceptor(method) { chain ->
                            val role = chain.thisObject
                            if (!liveCaptionActive() || role == null ||
                                getNameMethod.invoke(role) != ROLE_SYSTEM_AUDIO_INTELLIGENCE
                            ) return@hookInterceptor chain.proceed()
                            val user = chain.args.filterIsInstance<UserHandle>().firstOrNull()
                            val id = AssistantRuntime.extractUserId(user)
                                ?: chain.args.filterIsInstance<Int>().firstOrNull()
                                ?: return@hookInterceptor chain.proceed()
                            if (serviceReady(id)) listOf(ASI_PACKAGE) else chain.proceed()
                        }
                    }
                }
                roleTargets.add(roleCls)
            }.onFailure {
                unmarkClassHooked(roleCls, "system:captions-role-default-holders")
                log("Failed to hook Role#getDefaultHoldersAsUser for Live Caption", it)
            }
        }

        val stateCls = XposedHelpers.findClassIfExists("com.android.role.RoleUserState", classLoader)
        if (stateCls != null && markClassHooked(stateCls, "system:captions-role-user-state")) {
            runCatching {
                val userIdField = XposedHelpers.findField(stateCls, "mUserId").apply {
                    require(type == Int::class.javaPrimitiveType)
                }
                val getRoleHoldersMethod = stateCls.getDeclaredMethod("getRoleHolders", String::class.java).apply {
                    isAccessible = true
                }
                val getPackagesHashMethod = stateCls.getDeclaredMethod("getPackagesHash").apply {
                    require(returnType == String::class.java)
                    isAccessible = true
                }
                XposedBridge.hookInterceptor(getPackagesHashMethod) { chain ->
                    val hash = chain.proceed() as? String ?: return@hookInterceptor null
                    val state = chain.thisObject ?: return@hookInterceptor hash
                    val holders = runCatching {
                        getRoleHoldersMethod.invoke(state, ROLE_SYSTEM_AUDIO_INTELLIGENCE) as? Set<*>
                    }.getOrNull() ?: return@hookInterceptor hash
                    val userId = userIdField.getInt(state)
                    val wantRole = if (liveCaptionActive()) {
                        packageState(userId) ?: return@hookInterceptor hash
                    } else false
                    if (holders.contains(ASI_PACKAGE) == wantRole) {
                        roleAttempts.remove(userId)
                        return@hookInterceptor hash
                    }
                    // Retry only on the platform's own checks, never schedule a polling loop.
                    val attempt = roleAttempts.compute(userId) { _, previous ->
                        val count = previous?.takeIf { (it > 0) == wantRole } ?: 0
                        (count + if (wantRole) 1 else -1).coerceIn(-4, 4)
                    } ?: return@hookInterceptor hash
                    if (kotlin.math.abs(attempt) <= 3) null else hash
                }
                roleTargets.add(stateCls)
            }.onFailure {
                unmarkClassHooked(stateCls, "system:captions-role-user-state")
                log("Failed to hook RoleUserState#getPackagesHash for Live Caption", it)
            }
        }
        // Both targets must be reachable through this loader, not two unrelated ones.
        return roleCls != null && stateCls != null && roleCls in roleTargets && stateCls in roleTargets
    }

    private fun hookVolumeControllerCaptionsGate(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.oplus.systemui.volume.eximpl.OplusVolumeControllerExImpl",
            classLoader,
        ) ?: return
        val group = "systemui:volume-controller-captions-gate"
        if (!markClassHooked(cls, group)) return
        runCatching {
            // v1.4.3: bọc MỌI method liên quan captions/ODI của controller,
            // không chỉ onGetCaptionsComponentStateW. Đường bấm nút phụ đề
            // trên thanh âm lượng đi qua method toggle riêng của controller/
            // dialog; method đó không được bọc expRegion thì isExpRegion
            // trả false và lần bấm đầu không kích hoạt được (chỉ ô Cài đặt
            // nhanh của ASI bấm được vì không qua cổng vùng này).
            val methods = cls.declaredMethods.filter { method ->
                val name = method.name.lowercase()
                "caption" in name || "odi" in name
            }
            check(methods.any { it.name == "onGetCaptionsComponentStateW" }) {
                "OplusVolumeControllerExImpl#onGetCaptionsComponentStateW not found"
            }
            for (method in methods) {
                log("Live Caption volume gate: hooking OplusVolumeControllerExImpl#${method.name}")
            }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        // v1.5.1: MỘT đường toggle duy nhất. Method toggle/
                        // click của controller không chạy đường gốc nữa
                        // (đường gốc bất đồng bộ đảo trạng thái lần hai
                        // sau fallback); tự toggle trực tiếp một lần.
                        if (liveCaptionActive() && isCaptionToggleMethod(method.name)) {
                            handleCaptionToggleOnce("controller#${method.name}", null)
                            return@hookInterceptor defaultReturnValue(method.returnType)
                        }
                        // Truy vấn trạng thái component quyết định nút có
                        // hiện hay không: bật component ASI trước khi hỏi
                        // (ASI tắt lại khi công tắc của nó tắt -> nút lúc
                        // hiện lúc mất), và ép kết quả khả dụng khi tính
                        // năng đang bật để nút hiện ổn định mọi lần mở.
                        if (method.name == "onGetCaptionsComponentStateW" && liveCaptionActive()) {
                            ensureCaptionComponentsEnabledThrottled()
                            val result = withExpRegion(true) { chain.proceed() }
                            return@hookInterceptor forceCaptionComponentState(result)
                        }
                        withExpRegion(liveCaptionActive()) { chain.proceed() }
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook OplusVolumeControllerExImpl for Live Caption", it)
        }
    }

    private fun hookVolumeDialogCaptionsGate(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.oplus.systemui.volume.view.OplusVolumeDialogView",
            classLoader,
        ) ?: return
        val group = "systemui:volume-dialog-captions-gate"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val targetNames = setOf(
                "initDialog",
                "initODICaptionsH",
                "initODICaptionsAnimation",
                "showSliderVolume",
            )
            // v1.4.3: thêm mọi method captions/ODI (gồm đường bấm/toggle
            // nút phụ đề) vào cùng cổng expRegion như init/show. Trước đây
            // chỉ init/show được bọc nên nút hiện nhưng bấm lần đầu không
            // kích hoạt; ô Cài đặt nhanh bấm được rồi thì trạng thái ASI
            // đã bật nên các lần sau trông như bình thường.
            val methods = cls.declaredMethods.filter { method ->
                val name = method.name.lowercase()
                method.name in targetNames || "caption" in name || "odi" in name || name == "onclick"
            }
            check(methods.any { it.name == "initDialog" }) { "OplusVolumeDialogView#initDialog not found" }
            for (method in methods) {
                log("Live Caption volume gate: hooking OplusVolumeDialogView#${method.name}")
            }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        // Mở panel âm lượng: đảm bảo component tile phụ đề
                        // không bị ASI tắt (ASI tắt component khi công tắc
                        // của nó tắt), để lần bấm đầu bind được dịch vụ
                        // phụ đề ngay, không phải qua ô Cài đặt nhanh trước.
                        // Chỉ kiểm tra ở init, không ở showSliderVolume
                        // (gọi liên tục khi kéo thanh trượt).
                        if (method.name == "initDialog" || method.name == "initODICaptionsH" ||
                            method.name == "showSliderVolume"
                        ) {
                            // Mọi lần mở panel (kể cả showSliderVolume) đều
                            // giữ component ASI bật, có throttle để không
                            // nặng khi kéo thanh trượt: nút hiện ổn định.
                            if (liveCaptionActive()) ensureCaptionComponentsEnabledThrottled()
                        }
                        // v1.5.1: bấm nút phụ đề chỉ đi MỘT đường duy nhất
                        // (toggle trực tiếp), không chạy đường gốc nữa để
                        // tránh đảo trạng thái hai lần.
                        val captionClick = method.name == "onClick" &&
                            liveCaptionActive() && isCaptionButtonClick(chain.getArg(0))
                        if (captionClick) {
                            handleCaptionToggleOnce("dialog#onClick", chain.getArg(0) as? View)
                            return@hookInterceptor null
                        }
                        withExpRegion(liveCaptionActive()) { chain.proceed() }
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook OplusVolumeDialogView for Live Caption", it)
        }
    }

    private fun hookQsTileCaptionsSuppression(classLoader: ClassLoader) {
        hookQsHostCaptionsFilter(classLoader)
        hookQsSpecCaptionsFilter(classLoader)
        hookCustomTileCaptionsAvailability(classLoader)
        hookInstalledTilesCaptionsRepository(classLoader)
        for (name in listOf(
            "com.android.systemui.qs.customize.TileQueryHelper",
            "com.oplus.systemui.qs.customize.OplusTileQueryHelper",
            "com.oplus.systemui.qs.customize.OplusSepQueryTileHelper",
        )) hookTileEditor(classLoader, name)
    }

    /**
     * v1.2.8: keep the Live Caption tile's displayed state in sync with the
     * real system captioning state. The tile draws from SystemUI's own copy
     * (CustomTile.mTile), which starts at the default STATE_ACTIVE after a
     * reboot and is only corrected when ASI pushes an update — ASI reads
     * that same stale copy back on bind, so the wrong state survives until
     * the tile is tapped once. The volume button does not have this problem
     * because it reads the live state every time the panel opens. These
     * hooks read the live state (CaptioningManager, a public read-only API)
     * and force the tile copy + the drawn state to match it, in SystemUI
     * (no code runs in the ASI process).
     */
    private fun hookQsTileCaptionsStateSync(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.external.CustomTile",
            classLoader,
        ) ?: return
        val group = "systemui:caption-tile-state-sync"
        if (!markClassHooked(cls, group)) return
        runCatching {
            // Hook 1 (main): every draw goes through handleUpdateState —
            // override the drawn state with the live captioning state.
            val drawMethods = cls.declaredMethods.filter { method ->
                method.name == "handleUpdateState" && method.parameterCount == 2
            }
            // Hook 2: ASI pushing a (possibly stale) Tile into mTile —
            // correct it before it is copied in.
            val pushMethods = cls.declaredMethods.filter { method ->
                method.name == "updateState" && method.parameterCount == 1
            }
            // Hook 3: when the tile starts listening (QS opened), fix mTile
            // before the first refreshState() draws from it.
            val listenMethods = cls.declaredMethods.filter { method ->
                method.name == "setListening"
                    && method.parameterTypes.lastOrNull() == java.lang.Boolean.TYPE
            }
            check(drawMethods.isNotEmpty() || pushMethods.isNotEmpty()
                || listenMethods.isNotEmpty()) {
                "CustomTile state methods not found"
            }
            // Dump the real signatures once: ColorOS 17 refactored CustomTile
            // from the old AOSP shape, so the log pins down what was hooked.
            for (method in drawMethods + pushMethods + listenMethods) {
                log("Live Caption tile state sync: hooking CustomTile#${method.name}("
                    + method.parameterTypes.joinToString(", ") { it.name } + ")")
            }
            val componentField = XposedHelpers.findField(cls, "mComponent").apply {
                require(ComponentName::class.java.isAssignableFrom(type))
            }
            XposedBridge.atomic {
                drawMethods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val result = chain.proceed()
                        val tile = chain.thisObject ?: return@hookInterceptor result
                        if (!isCaptionTileInstance(tile, componentField)) return@hookInterceptor result
                        val enabled = realCaptioningEnabled(tile) ?: return@hookInterceptor result
                        val state = chain.getArg(0) ?: return@hookInterceptor result
                        applyCaptionStateToQsState(state, enabled)
                        result
                    }
                }
                pushMethods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val tile = chain.thisObject ?: return@hookInterceptor chain.proceed()
                        if (!isCaptionTileInstance(tile, componentField)) return@hookInterceptor chain.proceed()
                        val pushed = chain.getArg(0) as? Tile
                        if (pushed != null) {
                            val enabled = realCaptioningEnabled(tile)
                            if (enabled != null) {
                                logCaptionTileStateSync("updateState", pushed.state, enabled)
                                pushed.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                            }
                        }
                        chain.proceed()
                    }
                }
                listenMethods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val listening = chain.args.lastOrNull() as? Boolean ?: false
                        val tile = chain.thisObject
                        if (listening && tile != null
                            && isCaptionTileInstance(tile, componentField)) {
                            val enabled = realCaptioningEnabled(tile)
                            if (enabled != null) fixCaptionTileCopy(tile, enabled)
                        }
                        chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook CustomTile for Live Caption tile state sync", it)
        }
    }

    /**
     * True when this CustomTile instance is the Live Caption tile. Deliberately
     * NOT gated on liveCaptionActive(): the state must be right from the very
     * first QS pull-down after a reboot (Hung's criterion — volume button, QS
     * tile and the ASI switch in sync right from reboot, no manual step),
     * before the module's bit may have been re-read after unlock. Writing the
     * true system state is always safe — when the feature is off in the app
     * the tile is hidden anyway, and the value written is the real one.
     */
    private fun isCaptionTileInstance(tile: Any, componentField: Field): Boolean {
        return try {
            val component = componentField.get(tile) as? ComponentName
            isLiveCaptionTileComponent(component)
        } catch (_: Exception) {
            false
        }
    }

    /** The live system captioning state, or null when it cannot be read. */
    private fun realCaptioningEnabled(tile: Any): Boolean? {
        return try {
            val context = tileContext(tile) ?: systemContext ?: findSystemContext() ?: return null
            val manager = context.getSystemService(Context.CAPTIONING_SERVICE) as? CaptioningManager
                ?: return null
            manager.isSystemAudioCaptioningEnabled()
        } catch (_: Exception) {
            null
        }
    }

    /** The Context of a SystemUI tile (QSTileImpl.mContext), or null. */
    private fun tileContext(tile: Any): Context? {
        return try {
            var cls: Class<*>? = tile.javaClass
            while (cls != null) {
                try {
                    val field = cls.getDeclaredField("mContext")
                    field.isAccessible = true
                    return field.get(tile) as? Context
                } catch (_: NoSuchFieldException) {
                    cls = cls.superclass
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Forces a QSTile.State (and BooleanState.value when present) to the live state. */
    private fun applyCaptionStateToQsState(state: Any, enabled: Boolean) {
        try {
            val stateField = state.javaClass.getField("state")
            val current = stateField.getInt(state)
            val want = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (current != want) {
                logCaptionTileStateSync("handleUpdateState", current, enabled)
                stateField.setInt(state, want)
            }
            try {
                val valueField = state.javaClass.getField("value")
                if (valueField.type == java.lang.Boolean.TYPE) {
                    valueField.setBoolean(state, enabled)
                }
            } catch (_: NoSuchFieldException) {
                // Not a BooleanState; nothing more to set.
            }
        } catch (_: Exception) {
            // Best effort only; the tile keeps whatever the system drew.
        }
    }

    /** Forces CustomTile.mTile (the copy SystemUI draws from) to the live state. */
    private fun fixCaptionTileCopy(tile: Any, enabled: Boolean) {
        try {
            val tileField = try {
                tile.javaClass.getDeclaredField("mTile")
            } catch (_: NoSuchFieldException) {
                log("Live Caption tile state sync: CustomTile has no mTile field")
                return
            }
            tileField.isAccessible = true
            val copy = tileField.get(tile) as? Tile ?: return
            val current = copy.state
            val want = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (current != want) {
                logCaptionTileStateSync("setListening", current, enabled)
                copy.state = want
            }
        } catch (_: Exception) {
            // Best effort only.
        }
    }

    /**
     * Diagnostic log when a hook corrects the tile state. Only logged on a
     * real mismatch (not on every draw), and it also records both
     * CaptioningManager flags so the next log pins down which flag matches
     * the volume button / ASI switch on the real device.
     */
    private fun logCaptionTileStateSync(where: String, currentState: Int, enabled: Boolean) {
        val flags = try {
            val context = systemContext ?: findSystemContext()
            val manager = context?.getSystemService(Context.CAPTIONING_SERVICE) as? CaptioningManager
            if (manager == null) "unavailable"
            else "enabled=" + manager.isSystemAudioCaptioningEnabled() +
                " ui=" + manager.isSystemAudioCaptioningUiEnabled()
        } catch (_: Exception) {
            "unavailable"
        }
        log("Live Caption tile state sync ($where): tile=$currentState real=$enabled captioning[$flags]")
    }

    private fun hookTileEditor(loader: ClassLoader, name: String) {
        val cls = XposedHelpers.findClassIfExists(name, loader) ?: return
        val group = "systemui:caption-editor"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val methods = cls.declaredMethods.filter {
                it.name == "addTile" && it.returnType == Void.TYPE &&
                    it.parameterTypes.firstOrNull() == String::class.java
            }
            check(methods.isNotEmpty()) { "addTile(String, …) missing" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        if (!liveCaptionActive() && isLiveCaptionTileSpec(chain.getArg(0) as? String)) null
                        else chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to filter Live Caption in $name", it)
        }
    }

    private fun hookQsHostCaptionsFilter(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.oplus.systemui.qs.helper.QSTileHostHelper",
            classLoader,
        ) ?: return
        val group = "systemui:qs-host-captions-filter"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val methods = cls.declaredMethods.filter { method ->
                method.name == "isComponentAvailable" &&
                    method.returnType == java.lang.Boolean.TYPE &&
                    method.parameterCount == 2 &&
                    method.parameterTypes[1] == ComponentName::class.java
            }
            check(methods.isNotEmpty()) { "QSTileHostHelper#isComponentAvailable not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val component = chain.getArg(1) as? ComponentName
                        // v1.2.7: force the tile available when the feature is
                        // on — the old code only blocked it when off, and let
                        // the system decide when on (the system says "no"
                        // while the ASI switch is off, so the tile never
                        // appeared in the picker).
                        if (isLiveCaptionTileComponent(component)) liveCaptionActive()
                        else chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook QSTileHostHelper for Live Caption tile suppression", it)
        }
    }

    private fun hookQsSpecCaptionsFilter(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.oplus.systemui.qs.helper.QSTileFilterHelper",
            classLoader,
        ) ?: return
        val group = "systemui:qs-spec-captions-filter"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val methods = cls.declaredMethods.filter { method ->
                method.name == "filterRemoveSpecs" &&
                    method.returnType == java.lang.Boolean.TYPE &&
                    method.parameterCount == 2 &&
                    method.parameterTypes[1] == String::class.java
            }
            check(methods.isNotEmpty()) { "QSTileFilterHelper#filterRemoveSpecs not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val spec = chain.getArg(1) as? String
                        // v1.2.7: keep the spec when the feature is on (don't
                        // remove), remove it when off — same force-show
                        // direction as the other QS hooks.
                        if (isLiveCaptionTileSpec(spec)) !liveCaptionActive()
                        else chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook QSTileFilterHelper for Live Caption tile suppression", it)
        }
    }

    private fun hookCustomTileCaptionsAvailability(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.external.CustomTile",
            classLoader,
        ) ?: return
        val group = "systemui:custom-tile-captions-filter"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val componentField = XposedHelpers.findField(cls, "mComponent").apply {
                require(ComponentName::class.java.isAssignableFrom(type))
            }
            val methods = cls.declaredMethods.filter { method ->
                method.name == "isAvailable" &&
                    method.returnType == java.lang.Boolean.TYPE &&
                    method.parameterCount == 0
            }
            check(methods.isNotEmpty()) { "CustomTile#isAvailable not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val tile = chain.thisObject
                        val component = tile?.let { componentField.get(it) as? ComponentName }
                        // v1.2.7: force available when the feature is on (the
                        // original returns false while the ASI switch is off).
                        if (isLiveCaptionTileComponent(component)) liveCaptionActive()
                        else chain.proceed()
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook CustomTile#isAvailable for Live Caption tile suppression", it)
        }
    }

    private fun hookInstalledTilesCaptionsRepository(classLoader: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.pipeline.data.repository.InstalledTilesComponentRepositoryImpl",
            classLoader,
        ) ?: return
        val group = "systemui:installed-tiles-captions-filter"
        if (!markClassHooked(cls, group)) return
        runCatching {
            val methods = cls.declaredMethods.filter { method ->
                method.returnType == List::class.java && when (method.name) {
                    "access\$reloadComponents" -> method.parameterTypes.contentEquals(
                        arrayOf(cls, Integer.TYPE, android.content.pm.PackageManager::class.java))
                    "reloadComponents", "getInstalledTilesServiceInfos" ->
                        Integer.TYPE in method.parameterTypes
                    else -> false
                }
            }
            check(methods.isNotEmpty()) { "InstalledTilesComponentRepositoryImpl query methods not found" }
            XposedBridge.atomic {
                methods.forEach { method ->
                    XposedBridge.hookInterceptor(method) { chain ->
                        val original = chain.proceed() as? List<*> ?: return@hookInterceptor null
                        if (!liveCaptionActive()) filterOutLiveCaptionServices(original)
                        else ensureCaptionServicePresent(original)
                    }
                }
            }
        }.onFailure {
            unmarkClassHooked(cls, group)
            log("Failed to hook InstalledTilesComponentRepositoryImpl for Live Caption tile suppression", it)
        }
    }

    private fun filterOutLiveCaptionServices(services: List<*>): List<*> {
        if (services.none(::isCaptionEntry)) return services
        return services.filterNot(::isCaptionEntry)
    }

    /**
     * v1.2.7: force the Live Caption tile into the picker even when the ASI
     * switch is off. The suppression hooks above only stop the system from
     * removing the tile; when ASI is off the system never lists
     * CaptionsTileService at all, so there is nothing to keep — the tile
     * only appeared after turning ASI on by hand, which defeats its purpose
     * as a quick toggle (and after every reboot it needed the same manual
     * step). When the feature is on in the app, add the service back
     * (queried with MATCH_DISABLED_COMPONENTS so a disabled component is
     * still found) and make sure its component is enabled, so the tile
     * shows up and tapping it actually works.
     */
    private fun ensureCaptionServicePresent(services: List<*>): List<*> {
        if (services.any(::isCaptionEntry)) {
            ensureCaptionTileComponentEnabled()
            return services
        }
        val info = findCaptionTileServiceInfo() ?: return services
        ensureCaptionTileComponentEnabled(info)
        val entry: Any = when (services.firstOrNull()) {
            is android.content.pm.ResolveInfo ->
                android.content.pm.ResolveInfo().apply { serviceInfo = info }
            is ComponentName -> ComponentName(ASI_PACKAGE, info.name)
            else -> info
        }
        return services + entry
    }

    /** Finds the CaptionsTileService ServiceInfo even when ASI disabled its component. */
    private fun findCaptionTileServiceInfo(): ServiceInfo? {
        val system = systemContext ?: findSystemContext() ?: return null
        val token = Binder.clearCallingIdentity()
        return try {
            val pm = system.packageManager
            val flags = PackageManager.GET_SERVICES or PackageManager.MATCH_DISABLED_COMPONENTS
            val info = pm.getPackageInfo(ASI_PACKAGE, flags)
            info.services?.firstOrNull { it.name?.endsWith(CAPTIONS_TILE_SUFFIX) == true }
        } catch (_: Exception) {
            null
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    /**
     * Makes sure the CaptionsTileService component itself is enabled when the
     * feature is on (v1.2.7). ASI disables the component when its own switch
     * is off, so merely listing the tile is not enough — tapping it would
     * fail to bind. Only touches the component when it is explicitly
     * disabled; an already-enabled component is left alone.
     */
    private fun ensureCaptionTileComponentEnabled(info: ServiceInfo? = null) {
        val serviceInfo = info ?: findCaptionTileServiceInfo() ?: return
        val system = systemContext ?: findSystemContext() ?: return
        val token = Binder.clearCallingIdentity()
        try {
            val pm = system.packageManager
            val component = ComponentName(ASI_PACKAGE, serviceInfo.name)
            if (pm.getComponentEnabledSetting(component)
                != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) return
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            log("Enabled Live Caption tile component ${serviceInfo.name}")
        } catch (failure: Exception) {
            log("Could not enable Live Caption tile component", failure)
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    /** Method toggle phụ đề của controller (không phải getter trạng thái). */
    private fun isCaptionToggleMethod(name: String): Boolean {
        val n = name.lowercase()
        if ("caption" !in n && "odi" !in n) return false
        if (n.startsWith("get") || n.startsWith("is") || n.startsWith("onget")) return false
        // v1.5.1: chỉ toggle/click là cú bấm của người dùng; set/enable/
        // switch có thể là đồng bộ trạng thái theo chương trình, chặn
        // chúng rồi tự đảo sẽ sai trạng thái.
        return "toggle" in n || "click" in n
    }

    /** View được bấm có phải nút phụ đề không, theo tên id resource. */
    private fun isCaptionButtonClick(arg: Any?): Boolean {
        val view = arg as? View ?: return false
        val entry = runCatching {
            view.resources.getResourceEntryName(view.id).lowercase()
        }.getOrNull().orEmpty()
        if ("caption" in entry || "odi" in entry) return true
        val desc = view.contentDescription?.toString()?.lowercase().orEmpty()
        return "caption" in desc || "phụ đề" in desc
    }

    /** Trạng thái phụ đề thật hiện tại, null khi không đọc được. */
    private fun realCaptioningEnabled(): Boolean? {
        val context = systemContext ?: findSystemContext() ?: return null
        val manager = context.getSystemService(Context.CAPTIONING_SERVICE)
            as? CaptioningManager ?: return null
        return runCatching { manager.isSystemAudioCaptioningEnabled() }.getOrNull()
    }

    /**
     * v1.5.1: đường toggle DUY NHẤT cho nút phụ đề thanh âm lượng.
     * Chống bấm kép 900ms (dialog onClick và controller toggle cùng một
     * cú bấm chỉ tính một lần), bật component ASI, đặt trạng thái đích
     * trực tiếp qua CaptioningManager, rồi khẳng định lại sau 700ms nếu
     * ASI/hệ thống tự đảo về (chỉ đặt lại đúng đích, không đảo ngược).
     * Icon nút cập nhật theo trạng thái đích; ô Cài đặt nhanh tự đồng bộ
     * vì hook state-sync đọc trạng thái thật mỗi lần vẽ.
     */
    private fun handleCaptionToggleOnce(where: String, button: View?) {
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now - lastCaptionToggleMs < 900L) {
                log("Live Caption volume toggle ignored duplicate ($where)")
                return
            }
            lastCaptionToggleMs = now
        }
        ensureCaptionComponentsEnabled()
        val before = realCaptioningEnabled() ?: run {
            log("Live Caption volume toggle: cannot read real state ($where)")
            return
        }
        val target = !before
        val ok = setCaptioningEnabledDirect(target)
        button?.let { view ->
            view.isSelected = target
            view.isActivated = target
            view.alpha = if (target) 1f else 0.55f
        }
        log("Live Caption volume toggle single path ($where): $before -> $target ok=$ok")
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                if (!liveCaptionActive()) return@runCatching
                // Người dùng bấm tiếp trong lúc chờ thì lượt mới thắng.
                if (System.currentTimeMillis() - lastCaptionToggleMs < 900L) return@runCatching
                val current = realCaptioningEnabled() ?: return@runCatching
                if (current != target) {
                    ensureCaptionComponentsEnabled()
                    val reOk = setCaptioningEnabledDirect(target)
                    log("Live Caption volume toggle re-assert ($where): $current -> $target ok=$reOk")
                }
            }.onFailure { log("Live Caption volume toggle re-assert failed ($where)", it) }
        }, 700L)
    }

    /** Giá trị trả mặc định khi chặn method toggle gốc. */
    private fun defaultReturnValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        else -> null
    }

    /**
     * Ép kết quả truy vấn trạng thái component phụ đề thành khả dụng khi
     * tính năng đang bật và gói ASI sẵn sàng, để nút hiện ổn định mọi lần
     * mở panel thay vì phụ thuộc component ASI vừa bị tắt/bật lại.
     */
    private fun forceCaptionComponentState(result: Any?): Any? {
        if (!loggedComponentState) {
            loggedComponentState = true
            log(
                "Live Caption component state query: " +
                    "type=${result?.javaClass?.name} value=$result"
            )
        }
        if (packageState(0) != true) return result
        return when (result) {
            is Boolean -> true
            is Int -> if (result == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else result
            else -> result
        }
    }

    /** ensureCaptionComponentsEnabled có throttle 3 giây cho đường mở panel. */
    private fun ensureCaptionComponentsEnabledThrottled() {
        val now = System.currentTimeMillis()
        if (now - lastEnsureComponentsMs < 3_000L) return
        lastEnsureComponentsMs = now
        ensureCaptionComponentsEnabled()
    }

    /**
     * Toggle phụ đề trực tiếp qua CaptioningManager (API hệ thống, tiến
     * trình SystemUI đặc quyền gọi qua reflection). Bật cả cờ UI nếu có
     * để lần đầu giao diện phụ đề hiện ngay như khi ấn ô Cài đặt nhanh.
     */
    private fun setCaptioningEnabledDirect(target: Boolean): Boolean {
        val context = systemContext ?: findSystemContext() ?: return false
        val manager = context.getSystemService(Context.CAPTIONING_SERVICE)
            as? CaptioningManager ?: return false
        var ok = false
        runCatching {
            manager.javaClass
                .getMethod("setSystemAudioCaptioningEnabled", java.lang.Boolean.TYPE)
                .invoke(manager, target)
            ok = true
        }.onFailure { log("setSystemAudioCaptioningEnabled failed", it) }
        runCatching {
            manager.javaClass
                .getMethod("setSystemAudioCaptioningUiEnabled", java.lang.Boolean.TYPE)
                .invoke(manager, target)
        }
        return ok && realCaptioningEnabled() == target
    }

    /**
     * Bật MỌI component phụ đề của ASI đang bị tắt (tile, dịch vụ
     * SystemCaptionsManagerService và component caption khác), không chỉ
     * CaptionsTileService như trước: ASI tắt các component này khi công
     * tắc của nó tắt, nút thanh âm lượng bind vào dịch vụ phụ đề nên chỉ
     * bật tile là chưa đủ cho lần bấm đầu.
     */
    private fun ensureCaptionComponentsEnabled() {
        val system = systemContext ?: findSystemContext() ?: return
        val token = Binder.clearCallingIdentity()
        try {
            val pm = system.packageManager
            val cached = captionComponentNames
            val names: List<String> = if (cached != null) cached else {
                val flags = PackageManager.GET_SERVICES or PackageManager.GET_ACTIVITIES or
                    PackageManager.GET_RECEIVERS or PackageManager.MATCH_DISABLED_COMPONENTS
                val info = pm.getPackageInfo(ASI_PACKAGE, flags)
                val found = mutableListOf<String>()
                info.services?.forEach { if (it.name != null) found += it.name }
                info.activities?.forEach { if (it.name != null) found += it.name }
                info.receivers?.forEach { if (it.name != null) found += it.name }
                captionComponentNames = found
                found
            }
            for (name in names) {
                if (!name.lowercase().contains("caption")) continue
                val component = ComponentName(ASI_PACKAGE, name)
                if (pm.getComponentEnabledSetting(component)
                    == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                ) {
                    pm.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                    log("Enabled Live Caption component $name")
                }
            }
        } catch (failure: Exception) {
            log("Could not enable Live Caption components", failure)
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun isCaptionEntry(entry: Any?): Boolean = when (entry) {
        is ComponentName -> isLiveCaptionTileComponent(entry)
        is ServiceInfo -> isLiveCaptionTileService(entry)
        is android.content.pm.ResolveInfo -> isLiveCaptionTileService(entry.serviceInfo)
        else -> false
    }

    private fun isLiveCaptionTileComponent(component: ComponentName?): Boolean =
        component != null &&
            component.packageName == ASI_PACKAGE &&
            component.className.endsWith(CAPTIONS_TILE_SUFFIX)

    private fun isLiveCaptionTileService(serviceInfo: ServiceInfo?): Boolean =
        serviceInfo != null &&
            serviceInfo.packageName == ASI_PACKAGE &&
            serviceInfo.name?.endsWith(CAPTIONS_TILE_SUFFIX) == true

    private fun isLiveCaptionTileSpec(spec: String?): Boolean {
        if (spec.isNullOrEmpty()) return false
        val normalized = spec.trim()
        return (normalized.startsWith("custom($ASI_PACKAGE/") &&
            normalized.endsWith("$CAPTIONS_TILE_SUFFIX)")) ||
            (normalized.startsWith("$ASI_PACKAGE/") &&
                normalized.endsWith(CAPTIONS_TILE_SUFFIX))
    }

    private fun liveCaptionActive(): Boolean = FeatureConfig.enabled(FeaturePolicy.LIVE_CAPTION)

    private fun serviceReady(userId: Int) = liveCaptionActive() && packageState(userId) == true

    // Unknown during early boot must neither grant privileges nor consume a retry.
    private fun packageState(userId: Int): Boolean? {
        if (userId < 0 || checkingPackages.get() == true) return null
        val system = systemContext ?: findSystemContext() ?: return null
        checkingPackages.set(true)
        val token = Binder.clearCallingIdentity()
        return try {
            val context = if (userId == 0) system else {
                val handle = UserHandle::class.java.getMethod("of", Integer.TYPE).invoke(null, userId)
                Context::class.java.getMethod("createContextAsUser", UserHandle::class.java, Integer.TYPE)
                    .invoke(system, handle, 0) as Context
            }
            val pm = context.packageManager
            val privileged = ApplicationInfo::class.java.getMethod("isPrivilegedApp")
            for (name in listOf(ASI_PACKAGE, CaptionPackages.PCS)) {
                val app = pm.getApplicationInfo(name, 0)
                if (!app.enabled || app.flags and ApplicationInfo.FLAG_SYSTEM == 0 ||
                    privileged.invoke(app) != true || !CaptionPackages.trusted(pm, name)) return false
            }
            val component = ComponentName.unflattenFromString(ASI_CAPTIONS_SERVICE) ?: return false
            pm.getServiceInfo(component, 0).enabled
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            null
        } finally {
            Binder.restoreCallingIdentity(token)
            checkingPackages.remove()
        }
    }
}
