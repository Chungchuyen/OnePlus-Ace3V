package io.github.andrealtb.coloroslyrics.provider.universal.api

import java.io.IOException
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Word-synced and line-synced lyrics via LyricsPlus v2 (aggregates Apple Music, LyricsPlus,
 * Musixmatch word-sync, and Spotify).
 */
internal class LyricsPlusSource(private val client: OkHttpClient) : LyricsSource {
    override val name = LyricsSourceAggregator.SourceId.LYRICSPLUS.label

    override fun searchCandidates(query: String): List<SearchCandidate> {
        if (query.isBlank()) return emptyList()
        val body = get(SEARCH_URL.newBuilder().addQueryParameter("q", query).build().toString()) ?: return emptyList()
        val rows = JSONObject(body).optJSONArray("results") ?: return emptyList()
        return (0 until minOf(rows.length(), 50)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val title = row.optString("title")
            val artist = row.optString("artist")
            if (title.isBlank() || artist.isBlank()) return@mapNotNull null
            SearchCandidate(
                row.optString("sourceId").takeUnless { it.isBlank() || it == "null" } ?: "$title|$artist",
                title, artist, row.optString("album"), name,
                coverUrl = row.optString("albumArtUrl"), durationMs = row.optLong("durationMs").coerceAtLeast(0),
            )
        }
    }

    override fun fetchLyricByCandidate(candidate: SearchCandidate): LyricResult? =
        // Hàng do người dùng tự chọn từ kết quả tìm kiếm (title/artist/
        // duration thật của nguồn) đã là verify; không tìm kiếm lại để
        // tránh chặn oan khi endpoint tìm kiếm chập chờn.
        fetchVerified(
            TrackQuery(candidate.title, candidate.artist, candidate.album, candidate.durationMs.takeIf { it > 0 }),
            matchScore = 1.0,
            sourceDurationMs = candidate.durationMs.takeIf { it > 0L },
        )

    override fun fetchLyrics(query: TrackQuery): LyricResult? {
        // One combined search-and-lyric call: it spends from the lyric allowance.
        LyricLookupBudget.beginLyricPhase()
        val cleanTitle = query.title.trim()
        if (cleanTitle.isEmpty()) return null
        // Endpoint lấy lời không trả metadata bài khớp: verify qua endpoint tìm
        // kiếm sẵn có (title/artist/durationMs thật) rồi chấm SongMatchScorer
        // như các nguồn khác. CHỈ áp lời khi verify được một hàng khớp
        // >= 0,65: tìm kiếm hụt/lỗi/rỗng hoặc không hàng nào khớp thì bỏ
        // nguồn này, không còn fallback lấy lời chưa verify (dễ áp sai bài,
        // nhất là bài trùng tên khác nghệ sĩ/bản thu). Nguồn khác vẫn chạy.
        val verified = runCatching {
            searchCandidates("$cleanTitle ${query.artist}".trim())
                .map { row -> row to SongMatchScorer.calculate(
                    query.title, query.artist, query.durationMs,
                    row.title, row.artist, row.durationMs.takeIf { it > 0L },
                    targetAlbum = query.album, candidateAlbum = row.album,
                ) }
                .maxByOrNull { it.second }
        }.getOrNull()
        if (verified == null || verified.second < MATCH_THRESHOLD) return null
        return fetchVerified(
            query,
            matchScore = verified.second,
            sourceDurationMs = verified.first.durationMs.takeIf { it > 0L },
        )
    }

    private fun fetchVerified(
        query: TrackQuery,
        matchScore: Double,
        sourceDurationMs: Long?,
    ): LyricResult? {
        val cleanTitle = query.title.trim()
        if (cleanTitle.isEmpty()) return null
        val artist = query.artist.trim()
        val primaryArtist = primaryArtistName(artist)
        val durSec = query.durationMs?.div(1000L)?.takeIf { it > 0L }
        val attempts = buildList {
            if (artist.isNotBlank()) add(artist to durSec)
            if (primaryArtist.isNotBlank() && (primaryArtist != artist || durSec != null)) add(primaryArtist to null)
            if (artist.isBlank()) add("" to durSec)
        }.distinct()

        var transientFailure: Throwable? = null
        for ((candArtist, candDur) in attempts) {
            val urlBuilder = BASE_URL.newBuilder()
                .addQueryParameter("title", cleanTitle)
                .addQueryParameter("source", "apple,lyricsplus,musixmatch-word,spotify")
            if (candArtist.isNotBlank()) urlBuilder.addQueryParameter("artist", candArtist)
            query.album?.takeIf(String::isNotBlank)?.let { urlBuilder.addQueryParameter("album", it) }
            if (candDur != null) urlBuilder.addQueryParameter("duration", candDur.toString())

            val body = try {
                get(urlBuilder.build().toString())
            } catch (failure: Exception) {
                if (failure is LyricBudgetExhaustedException) throw failure
                if (failure.isTransientLyricFailure()) transientFailure = failure
                null
            } ?: continue
            val json = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val lyricsArr = json.optJSONArray("lyrics") ?: continue
            if (lyricsArr.length() == 0) continue

            val enhanced = toEnhancedLrc(lyricsArr)
            if (enhanced.isBlank()) continue
            val hasWordTiming = json.optString("type").equals("Word", ignoreCase = true) ||
                WordTimedLyricConverter.hasRealWordTiming(enhanced)
            val result = LyricResult(
                title = query.title,
                artist = query.artist,
                lyric = enhanced,
                rawLyric = enhanced,
                source = "universal/lyricsplus",
                format = if (hasWordTiming) LyricFormats.ENHANCED_LRC else LyricFormats.LRC,
                sourceDurationMs = sourceDurationMs,
            )
            CandidateMatchScores.record(result, matchScore)
            return result
        }
        transientFailure?.let { throw it }
        return null
    }

    private fun get(url: String): String? {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Color lyric (https://github.com/Luckyumimi/Color-lyric)")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throwHttpFailure("LyricsPlus", response.code)
            val source = response.body!!.source()
            if (source.request(MAX_BODY_BYTES + 1L)) throw IOException("LyricsPlus response too large")
            source.readUtf8()
        }
    }

    private fun toEnhancedLrc(lyrics: JSONArray): String {
        val out = StringBuilder()
        for (i in 0 until lyrics.length()) {
            val lineObj = lyrics.optJSONObject(i) ?: continue
            val lineStart = lineObj.optLong("time", -1L)
            if (lineStart < 0L) continue
            val lineDur = lineObj.optLong("duration", 0L).coerceAtLeast(0L)
            val lineEnd = lineStart + lineDur
            val syllabus = lineObj.optJSONArray("syllabus")
            if (syllabus != null && syllabus.length() > 0) {
                data class Syllable(val start: Long, val end: Long, val text: String)
                val items = ArrayList<Syllable>(syllabus.length())
                for (j in 0 until syllabus.length()) {
                    val s = syllabus.optJSONObject(j) ?: continue
                    if (s.optBoolean("isBackground", false)) continue
                    val wText = s.optString("text")
                    if (wText.isEmpty()) continue
                    val wStart = s.optLong("time", -1L)
                    if (wStart < 0L) continue
                    val wDur = s.optLong("duration", 0L).coerceAtLeast(0L)
                    items += Syllable(wStart, wStart + wDur, wText)
                }
                if (items.isNotEmpty()) {
                    val rowStart = minOf(lineStart, items.first().start)
                    val row = StringBuilder()
                    var lastEnd = rowStart
                    for (j in items.indices) {
                        val cur = items[j]
                        row.append(formatAngleTime(cur.start)).append(cur.text)
                        val nextStart = items.getOrNull(j + 1)?.start
                        if (cur.end > cur.start && nextStart != null && cur.end + 60L < nextStart) {
                            row.append(formatAngleTime(cur.end))
                        }
                        if (cur.end > lastEnd) lastEnd = cur.end
                    }
                    val finalEnd = maxOf(lineEnd, lastEnd)
                    out.append(formatLrcTime(rowStart)).append(row)
                    if (finalEnd > rowStart) out.append(formatAngleTime(finalEnd))
                    out.append('\n')
                    continue
                }
            }
            val plain = lineObj.optString("text").trim()
            if (plain.isNotEmpty()) {
                out.append(formatLrcTime(lineStart)).append(plain).append('\n')
            }
        }
        return out.toString()
    }

    private fun primaryArtistName(artist: String): String =
        artist.split(ARTIST_SEPARATOR).firstOrNull()?.trim().orEmpty()

    private fun formatLrcTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val min = safe / 60_000L
        val sec = (safe % 60_000L) / 1000L
        val cs = (safe % 1000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, cs)
    }

    private fun formatAngleTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val min = safe / 60_000L
        val sec = (safe % 60_000L) / 1000L
        val cs = (safe % 1000L) / 10L
        return String.format(Locale.US, "<%02d:%02d.%02d>", min, sec, cs)
    }

    private companion object {
        val BASE_URL = "https://lyricsplus.binimum.org/v2/lyrics/get".toHttpUrl()
        val SEARCH_URL = "https://lyricsplus.binimum.org/v1/songlist/search".toHttpUrl()
        const val MAX_BODY_BYTES = 2_000_000L
        const val MATCH_THRESHOLD = 0.65
        val ARTIST_SEPARATOR = Regex(
            """\s*(?:/|&|,|、|;|\bfeat\.?|\bft\.?|\bwith\b|\bx\b)\s*""",
            RegexOption.IGNORE_CASE,
        )
    }
}
