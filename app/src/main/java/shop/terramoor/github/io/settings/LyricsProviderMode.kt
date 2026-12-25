package shop.terramoor.github.io.settings

internal enum class LyricsProviderMode(val id: String, val title: Int = 0, val selectable: Boolean = true) {
    BUILTIN("builtin"),
    SUPER_LYRIC("super_lyric"),
    LYRIC_INFO("lyric_info"),
    // Lyricon chưa có cầu nối relay trong SystemUI (HleProviderModule đã bỏ
    // khỏi entry): không cho chọn, cấu hình cũ lyricon tự về builtin để vẫn
    // có lời. Nối lại cần BridgeCentral thường trú SystemUI + test máy thật.
    LYRICON("lyricon", selectable = false);

    companion object {
        fun fromId(value: String?): LyricsProviderMode = entries.firstOrNull { it.id == value && it.selectable } ?: BUILTIN
    }
}
