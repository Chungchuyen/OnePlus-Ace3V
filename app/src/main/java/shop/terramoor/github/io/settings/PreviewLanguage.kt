package shop.terramoor.github.io.settings

import android.content.res.Resources
import android.icu.text.BreakIterator
import shop.terramoor.github.io.lyrics.LyricFrame
import shop.terramoor.github.io.lyrics.LyricLine
import shop.terramoor.github.io.lyrics.LyricRows
import shop.terramoor.github.io.lyrics.LyricWord
import shop.terramoor.github.io.lyrics.Timeline

internal const val PREVIEW_DURATION_MS = 9100L
internal const val PREVIEW_INTRO_MS = 5000L
private val lineStarts = longArrayOf(0L, 3500L, 5400L)
private val lineEnds = longArrayOf(3000L, 4900L, 8700L)

internal enum class PreviewLanguage(
    val sampleLines: List<String>,
    val sampleTranslations: List<String>,
    val cover: Int = 0,
) {
    ENGLISH(
        sampleLines = listOf(
            "Floating lyrics on ColorOS Fluid Cloud",
            "Word-by-word highlight with smooth motion",
            "OnePlus Guard · Aquamorphic Edition"
        ),
        sampleTranslations = listOf(
            "Lời bài hát nổi trên Fluid Cloud ColorOS",
            "Tô sáng từng chữ mượt mà theo nhịp",
            "OnePlus Guard · Phiên bản Aquamorphic"
        )
    ),
    JAPANESE(
        sampleLines = listOf(
            "月夜に踊るツクヨミステップ",
            "星屑の海を越えてゆく",
            "静かな夜に響くメロディ"
        ),
        sampleTranslations = listOf(
            "Bước nhảy Tsukuyomi dưới ánh trăng",
            "Băng qua đại dương đầy sao",
            "Giai điệu vang vọng trong đêm tĩnh lặng"
        )
    ),
    KOREAN(
        sampleLines = listOf(
            "밤하늘을 수놓는 작은 별빛",
            "바람에 실려오는 노래처럼",
            "우리의 시간은 계속 흘러가"
        ),
        sampleTranslations = listOf(
            "Ánh sao nhỏ điểm tô bầu trời đêm",
            "Như khúc ca bay theo làn gió",
            "Thời gian của chúng ta mãi trôi"
        )
    ),
    NO_SYNC_LYRICS(emptyList(), emptyList());

    fun timeline(resources: Resources, intro: Boolean = false): Timeline? {
        if (this == NO_SYNC_LYRICS || sampleLines.isEmpty()) return null
        val lead = if (intro) PREVIEW_INTRO_MS else 0L
        val lines = lineStarts.mapIndexed { index, time ->
            val start = time + lead
            val end = lineEnds[index] + lead
            val text = sampleLines[index]
            val boundaries = BreakIterator.getCharacterInstance().apply { setText(text) }
            val ranges = ArrayList<IntRange>()
            var from = boundaries.first()
            var until = boundaries.next()
            while (until != BreakIterator.DONE) {
                if (text.substring(from, until).isNotBlank()) ranges += from until until
                from = until
                until = boundaries.next()
            }
            val words = ranges.mapIndexed { i, range ->
                LyricWord(
                    range.first,
                    ranges.getOrNull(i + 1)?.first ?: text.length,
                    start + (end - start) * i / ranges.size,
                    start + (end - start) * (i + 1) / ranges.size
                )
            }
            LyricLine(start, text, sampleTranslations.getOrNull(index).orEmpty(), end, words)
        }
        return Timeline.fromLines(lines)
    }

    fun trackInfo(resources: Resources): LyricFrame? = if (this == NO_SYNC_LYRICS) {
        val rows = sampleTrack(resources)
        LyricFrame.trackInfo(rows.first, rows.second)
    } else null

    fun sampleTrack(resources: Resources): LyricRows = if (this == JAPANESE) {
        LyricRows("ツクヨミステップ")
    } else {
        LyricRows("Midnight City", "OnePlus Guard")
    }
}
