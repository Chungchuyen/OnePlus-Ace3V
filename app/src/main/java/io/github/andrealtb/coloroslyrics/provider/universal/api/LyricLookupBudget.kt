package io.github.andrealtb.coloroslyrics.provider.universal.api

import java.io.IOException
import okhttp3.Response
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit

/**
 * A failure that says nothing about whether the track has lyrics: network errors, HTTP
 * 408/429/5xx and an exhausted lookup budget. Sources must surface these instead of
 * swallowing them into an empty result, so the aggregator can mark the attempt transient
 * (retryable) rather than a confirmed miss. A plain miss (no match, 404, 401-uncached)
 * stays a null/empty return.
 */
internal open class TransientLyricException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** The shared lookup budget ran out; retrying the same source now cannot help. */
internal class LyricBudgetExhaustedException(
    message: String = "Lyric lookup budget exhausted",
) : TransientLyricException(message)

/** A definitive HTTP refusal (other 4xx): not a network failure, and not evidence about the track. */
internal class PermanentLyricException(message: String) : Exception(message)

/** The transient exception for an HTTP status, or null when the status is a plain miss/refusal. */
internal fun transientHttpFailure(source: String, code: Int): TransientLyricException? =
    if (code == 408 || code == 429 || code >= 500) {
        TransientLyricException("$source http=$code")
    } else {
        null
    }

/**
 * Đọc body mạng có trần byte: nguồn chạy trong system_server nên body khổng lồ
 * (server lỗi/bị chiếm) không được ăn RAM tiến trình hệ thống. Vượt trần ném
 * IOException (transient) thay vì đọc hết vào bộ nhớ.
 */
internal fun Response.readBodyCapped(maxBytes: Long = 2_000_000L): String {
    val body = body ?: return ""
    val source = body.source()
    if (source.request(maxBytes + 1L)) throw IOException("Lyric response too large")
    return source.readUtf8()
}

/** Throws the classified failure for a non-success HTTP status. */
internal fun throwHttpFailure(source: String, code: Int): Nothing =
    throw transientHttpFailure(source, code) ?: PermanentLyricException("$source http=$code")

internal fun Throwable.isTransientLyricFailure(): Boolean =
    this is TransientLyricException || this is IOException || this is org.json.JSONException

/**
 * Match scores for emitted candidates. [LyricResult] carries the query's own title/artist
 * for most sources, so the aggregator cannot recompute how well the source's candidate
 * matched; the source records the score it already calculated here, keyed weakly by the
 * exact result instance it emits. Unknown scores rank as a middling match.
 */
internal object CandidateMatchScores {
    const val UNKNOWN_SCORE = 0.70

    private val scores: MutableMap<LyricResult, Double> =
        Collections.synchronizedMap(WeakHashMap())

    fun record(result: LyricResult, score: Double) {
        scores[result] = score.coerceIn(0.0, 1.0)
    }

    fun scoreOf(result: LyricResult): Double = scores[result] ?: UNKNOWN_SCORE
}

/**
 * Bounded automatic search, with an independent allowance for every selected source.
 *
 * Search must not eat the whole budget: in automatic mode each source may spend at most
 * [SEARCH_CALLS_PER_SOURCE] calls searching, the rest of its allowance is reserved for
 * fetching lyrics, and calls/time are also reserved for the sources still to come so a
 * slow first source cannot starve the rest. Manual search/inspection keeps the plain
 * per-source and total caps only.
 */
internal class LyricLookupBudget(
    startNanos: Long,
    private val sourceNanos: Long = SOURCE_NANOS,
    private val maxSourceCalls: Int = MAX_CALLS_PER_SOURCE,
    private val maxCallNanos: Long = Long.MAX_VALUE,
    private val automatic: Boolean = true,
) {
    companion object {
        const val MAX_CALLS_PER_SOURCE = 8
        const val SEARCH_CALLS_PER_SOURCE = 4
        const val MAX_TOTAL_CALLS = 24
        val TOTAL_NANOS: Long = TimeUnit.SECONDS.toNanos(16)
        val SOURCE_NANOS: Long = TimeUnit.SECONDS.toNanos(4)

        /** Minimum time slice kept for every source that has not run yet. */
        private val RESERVE_PER_SOURCE_NANOS: Long = TimeUnit.MILLISECONDS.toNanos(600)
        private val SEARCH_CALL_NANOS: Long = TimeUnit.MILLISECONDS.toNanos(2_500)
        private val LYRIC_CALL_NANOS: Long = TimeUnit.SECONDS.toNanos(3)

        private val current = ThreadLocal<LyricLookupBudget>()

        fun currentOrNull(): LyricLookupBudget? = current.get()

        fun install(budget: LyricLookupBudget) {
            current.set(budget)
        }

        fun clear() {
            current.remove()
        }

        /** Sources call this once searching is done and lyric fetches begin. */
        fun beginLyricPhase() {
            current.get()?.lyricPhase = true
        }

        /** Sources with a second search stage (official, then free) switch back explicitly. */
        fun beginSearchPhase() {
            current.get()?.lyricPhase = false
        }
    }

    private val deadline = startNanos + TOTAL_NANOS
    private var sourceDeadline = minOf(deadline, startNanos + sourceNanos)
    private var sourceCalls = 0
    private var sourceSearchCalls = 0
    private var totalCalls = 0
    private var sourcesRemaining = 1
    private var lyricPhase = false

    fun beginSource(nowNanos: Long, sourcesRemaining: Int = 1) {
        this.sourcesRemaining = sourcesRemaining.coerceAtLeast(1)
        sourceCalls = 0
        sourceSearchCalls = 0
        lyricPhase = false
        val remainingTotal = deadline - nowNanos
        if (remainingTotal <= 0L) {
            sourceDeadline = nowNanos
            return
        }
        // Keep a minimum slice for every later source; early sources still get their
        // full window while the total budget is plentiful.
        val reserve = if (automatic) RESERVE_PER_SOURCE_NANOS * (this.sourcesRemaining - 1) else 0L
        var end = minOf(deadline, nowNanos + sourceNanos, deadline - reserve)
        if (end <= nowNanos) {
            // The reserve alone would leave this source nothing: share what is left evenly.
            end = minOf(deadline, nowNanos + remainingTotal / this.sourcesRemaining)
        }
        sourceDeadline = end
    }

    fun acquire(nowNanos: Long): Long? {
        val remaining = minOf(deadline, sourceDeadline) - nowNanos
        if (remaining <= 0L || sourceCalls >= maxSourceCalls || totalCalls >= MAX_TOTAL_CALLS) return null
        if (automatic) {
            val laterSources = sourcesRemaining - 1
            if (!lyricPhase) {
                // Reserve the rest of this source's calls for fetching lyrics, plus a
                // search and a lyric call for every source still to come.
                if (sourceSearchCalls >= SEARCH_CALLS_PER_SOURCE) return null
                if (totalCalls >= MAX_TOTAL_CALLS - 2 * laterSources - 1) return null
            } else if (laterSources > 0 && totalCalls >= MAX_TOTAL_CALLS - 2 * laterSources) {
                return null
            }
        }
        sourceCalls++
        totalCalls++
        if (!lyricPhase) sourceSearchCalls++
        val phaseCap = when {
            !automatic -> maxCallNanos
            lyricPhase -> minOf(maxCallNanos, LYRIC_CALL_NANOS)
            else -> minOf(maxCallNanos, SEARCH_CALL_NANOS)
        }
        return minOf(remaining, phaseCap)
    }
}
