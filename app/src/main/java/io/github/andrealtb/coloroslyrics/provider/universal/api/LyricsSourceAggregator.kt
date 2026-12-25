package io.github.andrealtb.coloroslyrics.provider.universal.api

import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalDiagnostics

class LyricsSourceAggregator(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .addInterceptor { chain ->
            val budget = LyricLookupBudget.currentOrNull()
            if (budget != null && chain.request().tag(PreselectedTimeout::class.java) == null) {
                val remaining = budget.acquire(System.nanoTime())
                    ?: throw LyricBudgetExhaustedException()
                chain.call().timeout().timeout(remaining, TimeUnit.NANOSECONDS)
            }
            chain.proceed(chain.request())
        }
        .build(),
    val qqSource: LyricsSource = QQMusicSource(qqCalls(client)),
    val netEaseSource: LyricsSource = NetEaseSource(client),
    val appleMusicSource: LyricsSource = AppleMusicLyricSource(client),
    val kugouSource: LyricsSource = KugouSource(client)
) {
    private val lrclibSource: LyricsSource = LrclibSource(client)
    private val lyricsPlusSource: LyricsSource = LyricsPlusSource(client)

    private val communitySources by lazy {
        setOf(SourceId.UNISON, SourceId.LRC_RED, SourceId.KARALYR, SourceId.AMLL, SourceId.AMLL_BETA, SourceId.LUNABEAT)
            .associateWith { CommunityLyricsSource(client, it) }
    }

    private object PreselectedTimeout

    companion object {

        private fun qqCalls(client: OkHttpClient): Call.Factory {
            val authenticated = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
            return Call.Factory { request ->
                val signedIn = request.tag(QQMusicSource.AuthenticatedRequest::class.java) != null
                if (signedIn) check(request.url.isHttps && request.url.host == QQMusicSession.host)
                val factory = if (signedIn) authenticated else client
                val budget = LyricLookupBudget.currentOrNull()
                if (budget == null && !signedIn) {
                    factory.newCall(request)
                } else {
                    val remaining = if (budget == null) Long.MAX_VALUE else {
                        budget.acquire(System.nanoTime()) ?: throw LyricBudgetExhaustedException()
                    }
                    val tagged = request.newBuilder().tag(PreselectedTimeout::class.java, PreselectedTimeout).build()
                    factory.newCall(tagged).apply {
                        val configured = timeout().timeoutNanos().takeIf { it > 0L } ?: Long.MAX_VALUE
                        val authLimit = if (signedIn) TimeUnit.MILLISECONDS.toNanos(1_500L) else Long.MAX_VALUE
                        timeout().timeout(minOf(remaining, configured, authLimit), TimeUnit.NANOSECONDS)
                    }
                }
            }
        }

        private inline fun <T> bounded(
            sourceNanos: Long = LyricLookupBudget.SOURCE_NANOS,
            maxSourceCalls: Int = LyricLookupBudget.MAX_CALLS_PER_SOURCE,
            maxCallNanos: Long = Long.MAX_VALUE,
            automatic: Boolean = false,
            block: () -> T,
        ): T {
            if (LyricLookupBudget.currentOrNull() != null) return block()
            LyricLookupBudget.install(
                LyricLookupBudget(System.nanoTime(), sourceNanos, maxSourceCalls, maxCallNanos, automatic)
            )
            return try { block() } finally { LyricLookupBudget.clear() }
        }
        // Accessed by app IO jobs, so entering a screen never initializes the network stack.
        val shared: LyricsSourceAggregator by lazy { LyricsSourceAggregator() }
    }

    enum class SourceId(val label: String) {
        QQ("QQ Music"),
        NETEASE("NetEase"),
        KUGOU("Kugou"),
        APPLE_MUSIC("Apple Music"),
        LRCLIB("LRCLIB"),
        LYRICSPLUS("LyricsPlus"),
        UNISON("Unison"),
        LRC_RED("lrc.red"),
        KARALYR("Karalyr"),
        AMLL("AMLL TTML DB"),
        AMLL_BETA("AMLL TTML DB Beta"),
        LUNABEAT("LunaBeat / TTML Hub")
    }

    fun source(id: SourceId): LyricsSource = when (id) {
        SourceId.QQ -> qqSource
        SourceId.NETEASE -> netEaseSource
        SourceId.KUGOU -> kugouSource
        SourceId.APPLE_MUSIC -> appleMusicSource
        SourceId.LRCLIB -> lrclibSource
        SourceId.LYRICSPLUS -> lyricsPlusSource
        SourceId.UNISON, SourceId.LRC_RED, SourceId.KARALYR, SourceId.AMLL, SourceId.AMLL_BETA, SourceId.LUNABEAT ->
            communitySources.getValue(id)
    }

    fun sourceOf(label: String): LyricsSource? =
        SourceId.values().firstOrNull { it.label == label }?.let(::source)

    /** Manual search for one source; a failing source yields no rows instead of throwing. */
    fun searchCandidates(
        id: SourceId, query: String, titleHint: String? = null,
        qqTrace: (String) -> Unit = {},
        accept: (SearchCandidate) -> Boolean = { true },
    ): List<SearchCandidate> =
        bounded(
            sourceNanos = if (id in setOf(SourceId.QQ, SourceId.LYRICSPLUS, SourceId.LUNABEAT)) TimeUnit.SECONDS.toNanos(12) else LyricLookupBudget.SOURCE_NANOS,
            maxSourceCalls = if (id == SourceId.QQ) 10 else LyricLookupBudget.MAX_CALLS_PER_SOURCE,
            maxCallNanos = if (id == SourceId.QQ) TimeUnit.SECONDS.toNanos(4) else Long.MAX_VALUE,
        ) {
        val provider = source(id)
        if (provider is QQMusicSource) return@bounded provider.searchManualCandidates(query, titleHint, accept, qqTrace)
        runCatching {
            if (id in titleFirstSources && !titleHint.isNullOrBlank()) provider.searchCandidates(titleHint).filter(accept)
            else {
                val first = provider.searchCandidates(query).filter(accept)
                val artistHint = titleHint?.let { query.removePrefix(it).trim() }.orEmpty()
                val qqHasTarget = id != SourceId.QQ || titleHint.isNullOrBlank() || first.any {
                    SongMatchScorer.sameName(it.title, titleHint) &&
                        (artistHint.isBlank() || SongMatchScorer.sameName(it.artist, artistHint))
                }
                if ((first.isEmpty() || !qqHasTarget) && id in titleFallbackSources &&
                    !titleHint.isNullOrBlank() && titleHint != query) {
                    first + provider.searchCandidates(titleHint).filter(accept)
                } else first
            }
        }.getOrDefault(emptyList()).distinctBy { it.source to it.id }
    }

    private val titleFirstSources = setOf(SourceId.AMLL, SourceId.AMLL_BETA, SourceId.LYRICSPLUS)
    private val titleFallbackSources = setOf(SourceId.QQ, SourceId.KARALYR, SourceId.LUNABEAT, SourceId.UNISON)

    /** Manual binding for one user-picked row; the row's own label selects the source. */
    fun fetchByCandidate(candidate: SearchCandidate, preferTtml: Boolean = false): LyricResult? =
        (inspectCandidate(candidate, preferTtml) as? CandidateLyricsResult.Found)?.lyric

    fun inspectCandidate(candidate: SearchCandidate, preferTtml: Boolean = false): CandidateLyricsResult = bounded(
        sourceNanos = if (candidate.source == SourceId.QQ.label) TimeUnit.SECONDS.toNanos(8) else LyricLookupBudget.SOURCE_NANOS,
        maxCallNanos = if (candidate.source == SourceId.QQ.label) TimeUnit.SECONDS.toNanos(3) else Long.MAX_VALUE,
    ) {
        if (CandidateLyricsResult.hasNoLyricHint(candidate.formatHint)) return@bounded CandidateLyricsResult.NoLyrics
        LyricLookupBudget.beginLyricPhase()
        val result = try {
            sourceOf(candidate.source)?.fetchLyricByCandidate(candidate)
                ?.let { if (preferTtml) TtmlLyricWriter.withConvertedTtml(it) else it }
        } catch (cancelled: java.util.concurrent.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        CandidateLyricsResult.classify(candidate.formatHint, result)
    }

    /**
     * Walks the configured order until a source returns usable synced lyrics.
     * Instrumental entries are kept as a last resort. Optional TTML conversion runs
     * on the selected result after source selection.
     */
    fun fetchFirst(
        query: TrackQuery,
        priority: List<SourceId> = SourceId.entries.filterNot { it == SourceId.LRCLIB },
        preferTtml: Boolean = false,
        shouldContinue: () -> Boolean = { true },
        preferWordTimed: Boolean = false,
        onFirstLine: (LyricResult) -> Unit = {},
        onBetterWord: (LyricResult) -> Unit = {},
        referenceLineDurationMs: Long? = null,
    ): FetchReport = bounded(automatic = true) {
        val report = fetchInOrder(query, priority, shouldContinue, preferWordTimed, onFirstLine, onBetterWord, referenceLineDurationMs)
        val result = report.result ?: return@bounded report
        if (!preferTtml || SongMatchScorer.isInstrumentalOrCreditsOnly(result.lyric)) return@bounded report
        report.copy(result = TtmlLyricWriter.withConvertedTtml(result))
    }

    /**
     * One emitted candidate with everything the ranking needs. Sources already enforce
     * their match floor, so nothing here can resurrect a wrong song; the ranking only
     * orders candidates that passed a floor.
     */
    private class RankedCandidate(
        val result: LyricResult,
        val score: Double,
        val wordTimed: Boolean,
        /** Displayed duration gap in seconds, or null when either duration is unknown. */
        val gapSeconds: Long?,
        val order: Int,
    ) {
        /** Match quality in tiers, so an epsilon of score never beats a far better duration. */
        val matchTier: Int get() = when {
            score >= 0.85 -> 2
            score >= 0.65 -> 1
            else -> 0
        }

        /** 0 = within 1s, 1 = within 3s, 2 = duration unknown, 3 = known to be off by more. */
        val durationTier: Int get() = when {
            gapSeconds == null -> 2
            gapSeconds <= 1L -> 0
            gapSeconds <= 3L -> 1
            else -> 3
        }

        /** Good enough to stop probing this source; later sources may still beat it. */
        val stopsProbing: Boolean
            get() = wordTimed && score >= 0.75 && gapSeconds != null && gapSeconds <= 1L

        /** Good enough to stop searching entirely: right song, right duration, word-timed. */
        fun isExcellent(preferWordTimed: Boolean): Boolean = when {
            wordTimed -> score >= 0.85 && gapSeconds != null && gapSeconds <= 1L
            // Without a word-timing preference an excellent line match is enough; with
            // one, a line result never stops the search for a word-timed match.
            !preferWordTimed -> score >= 0.85 && gapSeconds != null && gapSeconds <= 3L
            else -> false
        }
    }

    /** Ranking: match tier, then duration closeness, then word-timed over line, then score. */
    private val candidateRanking = compareByDescending<RankedCandidate> { it.matchTier }
        .thenBy { it.durationTier }
        .thenByDescending { it.wordTimed }
        .thenByDescending { it.score }
        .thenBy { it.gapSeconds ?: Long.MAX_VALUE }
        .thenBy { it.order }

    private fun fetchInOrder(
        query: TrackQuery,
        priority: List<SourceId>,
        shouldContinue: () -> Boolean,
        preferWordTimed: Boolean,
        onFirstLine: (LyricResult) -> Unit,
        onBetterWord: (LyricResult) -> Unit,
        referenceLineDurationMs: Long?,
    ): FetchReport {
        val ordered = priority.distinct()
        if (ordered.isEmpty()) {
            return FetchReport(result = null, transientFailure = false, attemptCount = 0, reason = "priorityEmpty")
        }
        val priorityText = ordered.joinToString(",") { it.name }
        var transientFailure = false
        val reasons = mutableListOf<String>()
        var instrumentalFallback: LyricResult? = null
        var best: RankedCandidate? = null
        var published = false
        var order = 0
        var attempts = 0

        for ((index, id) in ordered.withIndex()) {
            if (!shouldContinue()) return FetchReport(null, false, attempts, "superseded")
            // One unavailable provider must not spend the whole lookup budget and
            // prevent the remaining enabled providers from being tried.
            LyricLookupBudget.currentOrNull()?.beginSource(System.nanoTime(), ordered.size - index)
            attempts++
            val started = System.currentTimeMillis()
            UniversalDiagnostics.sourceAttempt(id.name, query.generation, priorityText)
            var sawUsable = false
            val attempt = runCatching {
                source(id).fetchLyricsCandidates(query.copy(preferWordTimed = preferWordTimed)) candidate@ { result ->
                    if (!shouldContinue()) return@candidate false
                    if (StructuredLyrics.parseLrc(result.lyric).isEmpty()) return@candidate true
                    sawUsable = true
                    if (SongMatchScorer.isInstrumentalOrCreditsOnly(result.lyric)) {
                        if (instrumentalFallback == null) instrumentalFallback = result
                        return@candidate true
                    }
                    val ranked = RankedCandidate(
                        result = result,
                        score = CandidateMatchScores.scoreOf(result),
                        wordTimed = WordTimedLyricConverter.hasRealWordTiming(result.rawLyric ?: result.lyric),
                        gapSeconds = displayedDurationGap(query, result),
                        order = order++,
                    )
                    val previousBest = best
                    if (previousBest == null || candidateRanking.compare(ranked, previousBest) < 0) {
                        best = ranked
                        // Publish early only what is safe to show: a duration-mismatched
                        // word candidate is a last-resort fallback and stays hidden while
                        // a better match may still arrive. A word candidate off by 2-3s
                        // is also held, because a later exact line could not replace it
                        // on screen; the final report still returns it if nothing beats it.
                        // Không publish sớm bản chưa chấm khớp đủ tin cậy (score < 0,65,
                        // vd LyricsPlus chưa verify được duration): bản đúng duration
                        // từ nguồn sau phải thắng, bản này chỉ là fallback cuối.
                        val publishable = ranked.score >= 0.65 && ranked.durationTier <= 2 &&
                            !(ranked.wordTimed && ranked.gapSeconds != null && ranked.gapSeconds > 1L)
                        if (publishable) {
                            if (!published) {
                                onFirstLine(result)
                                published = true
                            } else if (ranked.wordTimed ||
                                (previousBest != null && ranked.durationTier < previousBest.durationTier)
                            ) {
                                // Line đúng duration thay được line publish sớm kém hơn,
                                // không chỉ word mới thay được.
                                onBetterWord(result)
                            }
                        }
                    }
                    // Keep probing/searching until an excellent match; a fallback
                    // (off-duration or line-only) never blocks a better match. A good
                    // word-timed match stops probing this source to save budget for
                    // the sources still to come.
                    !(best?.isExcellent(preferWordTimed) == true || best?.stopsProbing == true)
                }
            }
            val elapsed = System.currentTimeMillis() - started
            val failure = attempt.exceptionOrNull()
            if (failure is java.util.concurrent.CancellationException) throw failure
            if (failure != null) {
                val transient = failure.isTransientLyricFailure()
                if (transient) transientFailure = true
                UniversalDiagnostics.sourceFailed(id.name, query.generation, failure.javaClass.simpleName, elapsed)
                reasons += id.name + (if (transient) ":transient:" else ":exception:") + failure.javaClass.simpleName
                // Candidates emitted before the failure stay in the ranking.
                if (best?.isExcellent(preferWordTimed) == true) break
                continue
            }
            if (!shouldContinue()) return FetchReport(null, false, attempts, "superseded")
            if (!sawUsable) {
                UniversalDiagnostics.sourceEmpty(id.name, query.generation, elapsed, "blankOrUnmatched")
                reasons += id.name + ":empty"
                continue
            }
            reasons += id.name + ":hit"
            if (best?.isExcellent(preferWordTimed) == true) break
        }

        val winner = best
        if (winner != null) {
            // A caller that already shows a line version with a close duration keeps it
            // over a fallback whose duration is known to be off.
            val referenceGap = query.durationMs?.takeIf { it > 0L }?.let { track ->
                referenceLineDurationMs?.takeIf { it > 0L }?.let { line ->
                    kotlin.math.abs(track / 1_000L - line / 1_000L)
                }
            }
            if (winner.durationTier == 3 && referenceGap != null && referenceGap <= 3L) {
                return FetchReport(null, transientFailure, attempts, "referenceLineKept")
            }
            val kind = when {
                winner.isExcellent(preferWordTimed) -> "excellent"
                winner.durationTier == 3 -> "durationFallback"
                winner.wordTimed -> "bestWordTimed"
                else -> "bestLine"
            }
            return FetchReport(winner.result, transientFailure, attempts, kind + ":" + winner.result.source)
        }
        instrumentalFallback?.let {
            return FetchReport(
                result = it,
                // A transient failure elsewhere means a sung version may still exist,
                // so an instrumental fallback must not become a durable negative.
                transientFailure = transientFailure,
                attemptCount = attempts,
                reason = "instrumental:" + it.source
            )
        }
        return FetchReport(
            result = null,
            transientFailure = transientFailure,
            attemptCount = attempts,
            reason = if (reasons.isEmpty()) "noSources" else reasons.joinToString(";")
        )
    }
}
