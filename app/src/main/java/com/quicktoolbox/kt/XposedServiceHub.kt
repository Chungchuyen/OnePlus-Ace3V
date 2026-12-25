package com.quicktoolbox.kt

import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

/**
 * XposedServiceHelper chỉ giữ MỘT listener tĩnh: đăng ký lần hai sẽ ghi đè lần đầu
 * và bên bị ghi đè không bao giờ nhận onServiceBind. Quick Toolbox gộp nhiều module
 * (FCMfix, ColorTweaks) trong cùng một tiến trình nên mọi bên phải đăng ký qua hub này:
 * hub là listener duy nhất với LSPosed rồi phát lại cho tất cả.
 */
object XposedServiceHub {
    private val listeners = mutableSetOf<XposedServiceHelper.OnServiceListener>()
    private var service: XposedService? = null
    private var registered = false

    @Synchronized
    fun register(listener: XposedServiceHelper.OnServiceListener) {
        listeners += listener
        service?.let { runCatching { listener.onServiceBind(it) } }
        if (registered) return
        registered = true
        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(bound: XposedService) {
                val targets = synchronized(this@XposedServiceHub) {
                    service = bound
                    listeners.toList()
                }
                targets.forEach { runCatching { it.onServiceBind(bound) } }
            }

            override fun onServiceDied(died: XposedService) {
                val targets = synchronized(this@XposedServiceHub) {
                    if (service === died) service = null
                    listeners.toList()
                }
                targets.forEach { runCatching { it.onServiceDied(died) } }
            }
        })
    }
}
