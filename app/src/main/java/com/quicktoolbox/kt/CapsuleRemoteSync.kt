package com.quicktoolbox.kt

import android.content.Context
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import shop.terramoor.github.io.settings.BuiltinLyricsConfig
import shop.terramoor.github.io.settings.CapsuleSettings
import shop.terramoor.github.io.settings.CapsuleSettingsUpdate

/**
 * Ghi lại nhóm remote "capsule" (Fluid Cloud) khi LSPosed service bind muộn.
 *
 * Cùng mẫu AdBlockRemoteSync (chặn quảng cáo): đăng ký MỘT listener vào hub
 * duy nhất một lần, giữ bản nhập đang chờ, ghi toàn bộ lên remote ngay khi
 * service bind — không có hạn 30 giây như lưới retryRemoteGroups trong
 * ConfigBackup. Ghi xong thì báo lại SystemUI (publish) và đồng bộ gương
 * fluid_enabled, như đường nhập chính. Chỉ ghi khi file local vẫn đúng nội
 * dung vừa nhập (người dùng chưa đổi gì sau lúc nhập) thì mới ghi, để lần
 * nhập sau không bị lần nhập trước ghi đè ngược.
 *
 * internal (không private) để ConfigBackup.import() xếp hàng ghi lại nhóm
 * capsule khi nhập lúc service chưa bind, giống cách ModSettings dùng
 * AdBlockRemoteSync.
 */
internal object CapsuleRemoteSync {
    private val lock = Any()
    private var service: XposedService? = null
    private var pendingCapsule: JSONObject? = null
    private var registered = false

    fun sync(ctx: Context, capsuleObj: JSONObject) {
        val app = ctx.applicationContext
        val bound: XposedService?
        val wasRegistered: Boolean
        synchronized(lock) {
            // Chụp lại nội dung lúc nhập để lần nhập sau không làm lệch bản chờ.
            pendingCapsule = JSONObject(capsuleObj.toString())
            wasRegistered = registered
            if (!registered) {
                registered = true
                XposedServiceHub.register(object : XposedServiceHelper.OnServiceListener {
                    override fun onServiceBind(boundService: XposedService) {
                        val waiting: JSONObject?
                        synchronized(lock) {
                            service = boundService
                            waiting = pendingCapsule
                        }
                        if (waiting != null) writeAsync(app, boundService, waiting)
                    }

                    override fun onServiceDied(diedService: XposedService) {
                        synchronized(lock) {
                            if (service === diedService) service = null
                        }
                    }
                })
            }
            bound = service
        }
        // Hub gọi onServiceBind ngay trong register() nếu service đã bind sẵn
        // và lần gọi đó đã xếp hàng ghi, nên lần đăng ký đầu không ghi thêm.
        if (wasRegistered && bound != null) writeAsync(app, bound, capsuleObj)
    }

    private fun writeAsync(app: Context, boundService: XposedService, obj: JSONObject) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val localPrefs = app.getSharedPreferences("capsule", Context.MODE_PRIVATE)
                if (!ConfigBackup.localMatchesImported(localPrefs, obj, "capsule")) {
                    // Người dùng đã đổi Fluid sau lúc nhập: bản chờ hết hiệu
                    // lực, bỏ luôn để không ghi đè ngược.
                    synchronized(lock) { pendingCapsule = null }
                    return@launch
                }
                val remote = boundService.getRemotePreferences("capsule")
                if (!ConfigBackup.applyPrefs(remote, obj, "capsule")) return@launch
                val settings = CapsuleSettings.read(remote)
                CapsuleSettingsUpdate.publish(app, settings)
                val mirror = BuiltinLyricsConfig.read(app)
                if (mirror.fluidEnabled != settings.enabled) {
                    BuiltinLyricsConfig.setFluidEnabled(app, settings.enabled)
                }
                runCatching {
                    net.rainview.colortweaks.config.XposedBridgeState.refreshFromPrefs()
                }
                synchronized(lock) { pendingCapsule = null }
            }
        }
    }
}
