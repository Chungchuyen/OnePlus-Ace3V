package io.github.zopulus.coogle.ui

enum class UiStyle(val title: String) {
    COUI("COUI"),
    MATERIAL("Material 3");

    /** true = dùng component COUI gốc, false = Material 3. */
    val isCouiLike: Boolean get() = this == COUI

    companion object {
        val default = COUI

        fun fromPreference(value: String?): UiStyle =
            if (value == "APPLE") COUI // kiểu cũ đã gỡ: apple -> COUI
            else entries.firstOrNull { it.name == value } ?: default
    }
}
