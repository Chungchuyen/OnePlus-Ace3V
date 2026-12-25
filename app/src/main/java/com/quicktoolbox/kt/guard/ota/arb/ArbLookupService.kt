package com.quicktoolbox.kt.guard.ota.arb

import android.util.Log
import com.quicktoolbox.kt.guard.ota.engine.OtaExtractor
import com.quicktoolbox.kt.guard.ota.query.OtaResolver

/**
 * Đọc chỉ số ARB (Anti-Rollback) thật từ gói OTA: payload.bin →
 * xbl_config/xbl/abl → ELF64 OEM metadata. Không có cơ sở dữ liệu ngoài.
 *
 * ARB của gói tự nó không nói được an toàn hay không — phải so với ARB hiện
 * tại của máy (đọc từ xbl_config khe đang chạy, xem RootUtils):
 * - gói < máy: hạ cấp bị chặn bởi fuse, flash abl/xbl có thể hard-brick.
 * - gói > máy: flash + boot sẽ nâng fuse ARB, không hạ cấp lại được nữa.
 * - gói == máy: khớp.
 */
class ArbLookupService constructor(private val arbChecker: ArbChecker) {

    companion object {
        private const val TAG = "ArbLookupService"
    }

    data class ArbInfo(
        val arbIndex: Int,
        val major: Int,
        val minor: Int
    ) {
        fun toDisplayString(): String = "ARB $arbIndex (OEM $major.$minor)"
    }

    // Cache theo khoá nguồn + định danh gói để không trích lại xbl_config.
    private val cache = java.util.concurrent.ConcurrentHashMap<String, ArbInfo>()

    /** Kiểm tra ARB trên phiên OTA đã mở (luồng quét phân vùng). */
    suspend fun lookupSession(session: OtaExtractor.Session, cacheKey: String): ArbInfo? {
        cache[cacheKey]?.let { return it }
        return try {
            val info = arbChecker.checkArb(session)?.let {
                ArbInfo(arbIndex = it.arb, major = it.major, minor = it.minor)
            }
            info?.let { cache[cacheKey] = it }
            info
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ARB lookup failed: ${e.message}")
            null
        }
    }

    suspend fun lookup(source: String): ArbInfo? {
        val trimmedSource = source.trim()
        if (trimmedSource.isBlank()) return null

        cache[trimmedSource]?.let { return it }

        return try {
            val effectiveSource = if (trimmedSource.startsWith("https://", ignoreCase = true)) {
                val resolved = OtaResolver.resolveUrl(trimmedSource)
                resolved.url
            } else {
                trimmedSource
            }

            val info = arbChecker.checkArb(effectiveSource)?.let {
                ArbInfo(arbIndex = it.arb, major = it.major, minor = it.minor)
            }
            info?.let { cache[trimmedSource] = it }
            info
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ARB lookup failed: ${e.message}")
            null
        }
    }

    suspend fun lookupByUrl(downloadUrl: String): ArbInfo? = lookup(downloadUrl)
}
