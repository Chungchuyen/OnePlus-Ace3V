package com.kooritea.fcmfix.ui.data

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList

/** FCMfix chỉ dùng tiếng Việt, không theo ngôn ngữ hệ thống/app chính. */
object AppLanguage {
    fun wrap(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags("vi"))
        return context.createConfigurationContext(config)
    }
}
