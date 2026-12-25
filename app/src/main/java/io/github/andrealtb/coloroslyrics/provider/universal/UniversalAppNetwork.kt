package io.github.andrealtb.coloroslyrics.provider.universal

import android.content.Context

/**
 * ColorOS Plus dùng OkHttp 4.12 (không có OkHttp.initialize như bản 5 của
 * Oneplus Guard mẫu): giữ nguyên API này thành no-op để không đổi chỗ gọi.
 */
internal object UniversalAppNetwork {
    @Volatile private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
    }
}
