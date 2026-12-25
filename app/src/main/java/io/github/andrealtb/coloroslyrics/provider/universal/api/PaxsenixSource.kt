package io.github.andrealtb.coloroslyrics.provider.universal.api

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class PaxsenixSource(private val client: OkHttpClient) : LyricsSource {
    override val name: String = "paxsenix/apple_music"
    private data class AppleTrack(val id: String, val durationMs: Long?, val score: Double)

    private val appleIdCache = java.util.concurrent.ConcurrentHashMap<String, AppleTrack>()

    override fun fetchLyrics(query: TrackQuery): LyricResult? {
        val key = SongMatchScorer.foldDiacritics(query.title.trim()).lowercase() + "|" +
            SongMatchScorer.foldDiacritics(query.artist.trim()).lowercase() + "|" + (query.durationMs ?: 0L)
        LyricLookupBudget.beginSearchPhase()
        val track = appleIdCache[key] ?: searchAppleTrack(query)?.also { appleIdCache[key] = it } ?: return null
        val trackId = track.id
        LyricLookupBudget.beginLyricPhase()
        val url = "https://lyrics.paxsenix.org/apple-music/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("id", trackId).addQueryParameter("ttml", "true")
            .addQueryParameter("v", "2").build()
        val root = client.newCall(
            Request.Builder().url(url).header("User-Agent", "UniversalLyricsProvider/1.0").build()
        ).execute().use { response ->
            if (!response.isSuccessful) {
                transientHttpFailure("paxsenix", response.code)?.let { throw it }
                return null
            }
            JSONObject(response.readBodyCapped())
        }
        val ttml = root.optString("content").ifBlank { root.optString("ttml") }
        TtmlLyrics.toResult(ttml, query, "universal/paxsenix/apple_music", trackId)?.let {
            val result = it.copy(sourceDurationMs = track.durationMs)
            CandidateMatchScores.record(result, track.score)
            return result
        }
        val enhanced = BetterLyricsSource(client).ttmlToLrc(ttml)
        if (enhanced.isBlank()) return null
        return LyricResult(
            query.title, query.artist, enhanced, enhanced,
            source = "universal/paxsenix/apple_music", sourceTrackId = trackId,
            sourceDurationMs = track.durationMs,
        ).also { CandidateMatchScores.record(it, track.score) }
    }

    private fun searchAppleTrack(query: TrackQuery): AppleTrack? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "${query.title} ${query.artist}".trim())
            .addQueryParameter("entity", "song").addQueryParameter("limit", "20").build()
        val rows = client.newCall(
            Request.Builder().url(url).header("User-Agent", "UniversalLyricsProvider/1.0").build()
        ).execute().use { response ->
            if (!response.isSuccessful) throwHttpFailure("paxsenix search", response.code)
            JSONObject(response.readBodyCapped()).optJSONArray("results")
        } ?: return null
        var best: AppleTrack? = null
        var bestScore = 0.0
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val score = SongMatchScorer.calculate(
                query.title, query.artist, query.durationMs,
                row.optString("trackName"), row.optString("artistName"),
                row.optLong("trackTimeMillis").takeIf { it > 0L }
            )
            if (score > bestScore) {
                bestScore = score
                best = row.optLong("trackId").takeIf { it > 0L }?.toString()?.let { id ->
                    AppleTrack(id, row.optLong("trackTimeMillis").takeIf { it > 0L }, score)
                }
            }
        }
        return best.takeIf { bestScore >= 0.72 }
    }
}
