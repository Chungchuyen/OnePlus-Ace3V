package net.rainview.colortweaks.download

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Nền tảng video có đăng nhập trong app để tải video cần phiên. Chỉ Facebook theo chốt của Nguyễn. */
enum class SocialPlatform(
    val label: String,
    val loginUrl: String,
    val hosts: List<String>,
    val cookieDomains: List<String>,
    val sessionCookieNames: List<String>,
) {
    FACEBOOK(
        label = "Facebook",
        loginUrl = "https://www.facebook.com/login/",
        hosts = listOf(
            "https://www.facebook.com",
            "https://m.facebook.com",
            "https://facebook.com",
        ),
        cookieDomains = listOf(".facebook.com"),
        sessionCookieNames = listOf("c_user", "xs"),
    ),
    ;

    companion object {
        fun fromLabel(label: String): SocialPlatform? =
            entries.firstOrNull { it.label == label }
    }
}

/**
 * Phiên đăng nhập Facebook cho tải video: chỉ lưu cookie
 * phiên, không bao giờ lưu mật khẩu. Cookie mã hoá AES-GCM bằng khoá
 * trong AndroidKeyStore, chỉ nằm trong bộ nhớ riêng của app, mỗi nền
 * tảng một mục riêng. Không ghi cookie vào log/chẩn đoán.
 *
 * Định dạng lưu/truyền cho companion: mỗi dòng "domain\tname\tvalue"
 * để companion ghi cookies.txt đúng domain cho yt-dlp.
 */
object SocialSession {
    private const val PREFS = "social_session"
    private const val KEY_ALIAS = "colorosplus_social_cookie"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    fun isLoggedIn(context: Context, platform: SocialPlatform): Boolean =
        cookieEntries(context, platform).isNotBlank()

    fun save(context: Context, platform: SocialPlatform, entries: String) {
        if (entries.isBlank()) return
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(entries.toByteArray(Charsets.UTF_8))
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(
                    "${platform.name}_iv",
                    Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                )
                .putString(
                    "${platform.name}_data",
                    Base64.encodeToString(encrypted, Base64.NO_WRAP),
                )
                .apply()
        }
    }

    fun cookieEntries(context: Context, platform: SocialPlatform): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ivText = prefs.getString("${platform.name}_iv", null) ?: return ""
        val dataText = prefs.getString("${platform.name}_data", null) ?: return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)),
            )
            String(
                cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)),
                Charsets.UTF_8,
            )
        }.getOrDefault("")
    }

    /** Đăng xuất một nền tảng: xoá cookie đã lưu + dữ liệu WebView. */
    fun clear(context: Context, platform: SocialPlatform) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("${platform.name}_iv")
            .remove("${platform.name}_data")
            .apply()
        // WebView dùng chung kho cookie cho mọi trang; xoá cookie của
        // các host nền tảng này, giữ nguyên phiên nền tảng khác nếu
        // còn cookie đã lưu (vẫn dùng để tải được).
        runCatching {
            val manager = CookieManager.getInstance()
            for (host in platform.hosts) {
                val header = manager.getCookie(host).orEmpty()
                for (part in header.split(';')) {
                    val name = part.trim().substringBefore('=').trim()
                    if (name.isNotBlank()) {
                        for (domain in platform.cookieDomains) {
                            manager.setCookie(
                                host,
                                "$name=; Domain=$domain; Path=/; Max-Age=0",
                            )
                        }
                    }
                }
            }
            manager.flush()
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
    }

    /**
     * Gom cookie phiên hiện có trong WebView sau khi người dùng tự đăng
     * nhập. Trả chuỗi rỗng nếu chưa đăng nhập xong.
     */
    fun collectFromWebView(platform: SocialPlatform): String {
        val manager = CookieManager.getInstance()
        val merged = linkedMapOf<String, String>()
        for (host in platform.hosts) {
            val header = runCatching { manager.getCookie(host) }.getOrNull().orEmpty()
            for (part in header.split(';')) {
                val pair = part.trim()
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    merged[pair.substring(0, eq).trim()] =
                        pair.substring(eq + 1).trim()
                }
            }
        }
        val hasSession =
            merged.containsKey("c_user") && merged.containsKey("xs")
        if (!hasSession) return ""
        val builder = StringBuilder()
        for ((name, value) in merged) {
            for (domain in platform.cookieDomains) {
                builder.append(domain).append('\t')
                    .append(name).append('\t').append(value).append('\n')
            }
        }
        return builder.toString()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
