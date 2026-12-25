package shop.terramoor.github.io.systemui

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Handler
import android.os.Looper
import shop.terramoor.github.io.settings.CustomLyricFontStore
import shop.terramoor.github.io.settings.isCustomFontId
import java.util.concurrent.Executors

internal class JapaneseLyricFont(
    private val context: Context,
    private val modulePackage: String = context.packageName,
    private val onFailure: (Throwable) -> Unit = {},
    private val onCustomFontReady: () -> Unit = {},
) {
    // Không đóng gói font mẫu: lời dùng phông hệ thống (fallback ở CapsuleLyricStrip),
    // chỉ còn font tuỳ chọn do người dùng tự chọn bên dưới.
    fun typeface(bold: Boolean): Typeface? = null

    private data class CustomFaces(val regular: Typeface, val medium: Typeface, val bold: Typeface)
    private val main = Handler(Looper.getMainLooper())
    private var requestedCustomId: String? = null
    private var customFaces: CustomFaces? = null

    fun requestCustom(id: String?) {
        val selected = id?.takeIf(::isCustomFontId)
        if (requestedCustomId == selected) return
        requestedCustomId = selected
        customFaces = null
        if (selected == null) return
        loader.execute {
            val result = runCatching {
                val uri = CustomLyricFontStore.uri(modulePackage, selected)
                val application = context.applicationContext ?: context
                val descriptor = requireNotNull(application.contentResolver.openFileDescriptor(uri, "r"))
                descriptor.use {
                    val family = FontFamily.Builder(Font.Builder(it).build()).build()
                    fun face(weight: Int): Typeface = Typeface.CustomFallbackBuilder(family)
                        .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)).build()
                    CustomFaces(face(400), face(600), face(700))
                }
            }
            main.post {
                if (requestedCustomId == selected) {
                    customFaces = result.onFailure(onFailure).getOrNull()
                    onCustomFontReady()
                }
            }
        }
    }

    fun customTypeface(bold: Boolean, translation: Boolean): Typeface? = customFaces?.let {
        if (translation) it.regular else if (bold) it.bold else it.medium
    }

    private companion object {
        val loader = Executors.newSingleThreadExecutor { task ->
            Thread(task, "ColorLyricFont").apply { isDaemon = true }
        }
    }
}
