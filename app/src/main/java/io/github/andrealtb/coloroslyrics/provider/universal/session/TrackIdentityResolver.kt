/*
 * Copyright 2026 Andrea-TB
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.andrealtb.coloroslyrics.provider.universal.session

class TrackIdentityResolver {
    companion object {
        const val GATE_STANDARD = "standard"
        const val GATE_STALE_TITLE = "stale-title"
        const val GATE_PARTIAL_PENDING = "partial-pending"
        const val GATE_PARTIAL_SETTLED = "partial-settled"
        const val GATE_PLAYBACK_PENDING = "playback-pending"

        /** How long a payload that keeps the title but changes its anchors may wait for a consistent one. */
        const val IDENTITY_SETTLE_MS = 2_000L

        /** A previous title paired with the current anchors is stale only this soon after a change. */
        const val STALE_TITLE_WINDOW_MS = 8_000L
        private const val RECENT_TITLE_LIMIT = 4
        private const val POSITION_RESET_MAX_MS = 5_000L
        private const val POSITION_RESET_MIN_DROP_MS = 15_000L
    }

    private data class SessionLock(
        var generation: Long = 0L,
        var metadataRevision: Long = 0L,
        var title: String? = null,
        var artist: String? = null,
        var album: String? = null,
        var durationMs: Long? = null,
        var hostMediaId: String? = null,
        var playbackQueueItemId: Long? = null,
        var playbackExtrasMediaId: String? = null,
        var mediaUri: String? = null,
        var titlePolluted: Boolean = false,
        var demuxSource: String = "standard",
        var generationStartedAtElapsedMs: Long = 0L,
        val recentTitles: ArrayDeque<String> = ArrayDeque(),
        var pendingSignature: String? = null,
        var pendingSinceElapsedMs: Long = 0L,
        var staleSignature: String? = null,
        var positionMs: Long? = null,
        // Playback anchors that stayed identical while the metadata identity changed may still
        // belong to the previous track (new metadata paired with old playback state). They are
        // not adopted for this generation; a later, different anchor clears the rejection.
        var rejectedQueueItemId: Long? = null,
        var rejectedExtrasMediaId: String? = null,
        // Playback moved to a new track before its metadata arrived: the generation is minted
        // with no title yet, and the previous title is held off until the settle window ends.
        var pendingPlaybackSinceElapsedMs: Long = 0L,
        var pendingPreviousTitle: String? = null
    )

    private val locks = LinkedHashMap<String, SessionLock>()
    // A generation is also used as part of the system-server payload key. It must
    // be unique across sessions, including a session destroyed and later recreated
    // by the same player, so an old network response cannot address the new track.
    private var nextGeneration = 0L

    @Synchronized
    fun observe(observation: SessionObservation): ResolvedSession {
        val demuxed = BluetoothLyricDemux.demux(observation.raw)
        val lock = locks.getOrPut(observation.sessionInstanceId) { SessionLock() }
        val now = observation.observedAtElapsedMs
        lock.metadataRevision += 1L

        // Queue id 0 (and the -1 some players report, filtered by the caller) is "unknown",
        // never an identity anchor: unrelated tracks routinely share it.
        val incomingQueueId = demuxed.playbackQueueItemId?.takeIf { it > 0L }
        val sameMediaId = sameFilled(lock.hostMediaId, demuxed.hostMediaId)
        val samePlaybackMediaId = sameFilled(lock.playbackExtrasMediaId, demuxed.playbackExtrasMediaId)
        val sameQueueId = lock.playbackQueueItemId != null && incomingQueueId != null &&
            lock.playbackQueueItemId == incomingQueueId
        val queueChanged = lock.playbackQueueItemId != null && incomingQueueId != null &&
            lock.playbackQueueItemId != incomingQueueId
        val sameMediaUri = sameFilled(lock.mediaUri, demuxed.mediaUri)
        val hostMediaIdChanged = lock.hostMediaId != null && demuxed.hostMediaId != null && !sameMediaId
        val extrasMediaIdChanged = lock.playbackExtrasMediaId != null &&
            demuxed.playbackExtrasMediaId != null && !samePlaybackMediaId
        val mediaUriChanged = lock.mediaUri != null && demuxed.mediaUri != null && !sameMediaUri
        val hardIdentityChanged = hostMediaIdChanged || extrasMediaIdChanged || mediaUriChanged
        val sameAnchor = sameAnchor(lock, demuxed)
        val sameTitle = sameTitleText(lock.title, demuxed.title)
        val artistContradicts = !lock.artist.isNullOrBlank() && !demuxed.artist.isNullOrBlank() &&
            !sameText(lock.artist, demuxed.artist)
        val albumContradicts = !lock.album.isNullOrBlank() && !demuxed.album.isNullOrBlank() &&
            !sameText(lock.album, demuxed.album)
        val durationContradicts = lock.durationMs != null && demuxed.durationMs != null &&
            !BluetoothLyricDemux.sameDuration(lock.durationMs, demuxed.durationMs)
        // A recovered Bluetooth title can churn with lyric lines, so a polluted title only
        // mints on its own when it came from the display fields, or when artist/duration
        // corroborate that the track really changed. A clean title always mints: anchors
        // such as a reused media id or queue id must never keep the old generation (and its
        // lyric) alive under a different song name.
        val titleTrustworthy = demuxed.source != "polluted-unresolved" && !demuxed.title.isNullOrBlank()
        val substantiveTitleChange = lock.generation > 0L && !lock.title.isNullOrBlank() &&
            titleTrustworthy && !sameTitle &&
            (!demuxed.titlePolluted || demuxed.source == "display" || artistContradicts || durationContradicts)
        val metadataIdentityChanged = lock.generation > 0L &&
            (substantiveTitleChange || hostMediaIdChanged || mediaUriChanged)
        // The reverse tear: playback already moved on (new extras id, or a new queue item
        // restarting near zero) while the metadata still names the previous track. Mint a
        // pending generation instead of pairing the new playback with the old title/lyric.
        val previousPositionMs = lock.positionMs
        val incomingPositionMs = demuxed.positionMs
        val positionReset = observation.playing && incomingPositionMs != null && previousPositionMs != null &&
            incomingPositionMs < POSITION_RESET_MAX_MS &&
            previousPositionMs > incomingPositionMs + POSITION_RESET_MIN_DROP_MS
        val playbackMovedFirst = lock.generation > 0L && sameTitle && !hostMediaIdChanged && !mediaUriChanged &&
            (extrasMediaIdChanged || (queueChanged && positionReset))
        val sameResolved = sameTitle && sameText(lock.artist, demuxed.artist)
        val baseSameTrack = when {
            lock.generation == 0L -> false
            playbackMovedFirst -> false
            substantiveTitleChange -> false
            hardIdentityChanged -> false
            sameMediaId -> true
            samePlaybackMediaId -> true
            sameQueueId -> true
            sameMediaUri -> true
            sameAnchor && (demuxed.titlePolluted || lock.titlePolluted) -> true
            // Bluetooth lyric metadata often restores the clean title before
            // album metadata catches up. During that polluted -> clean
            // transition, duration is the stable anchor; do not create a new
            // generation merely because album is temporarily missing.
            lock.titlePolluted && !demuxed.titlePolluted && sameDurationAnchor(lock, demuxed) -> true
            sameTitle && !artistContradicts && !albumContradicts && !durationContradicts -> true
            sameResolved && sameAnchor -> true
            sameResolved && (lock.durationMs == null || demuxed.durationMs == null) -> true
            else -> false
        }

        // Players without a hard identity may publish metadata that mixes two tracks: a title
        // captured at the track change with the artist/album/duration read later. Such a payload
        // must neither mint a generation of its own nor overwrite the current identity. A queue
        // or extras anchor ties the playback to the current track but says nothing about the
        // metadata bundle, so a same-title artist/album/duration change is held even then;
        // only a matching metadata id/uri proves the bundle belongs to this recording.
        var gate = GATE_STANDARD
        val signature = signature(demuxed)
        val playbackPendingHold = lock.generation > 0L && lock.pendingPlaybackSinceElapsedMs > 0L &&
            lock.title.isNullOrBlank() && titleTrustworthy &&
            sameTitleText(demuxed.title, lock.pendingPreviousTitle) &&
            now - lock.pendingPlaybackSinceElapsedMs < IDENTITY_SETTLE_MS
        if (playbackPendingHold) {
            gate = GATE_PLAYBACK_PENDING
        } else if (lock.generation > 0L && titleTrustworthy && !sameTitle &&
            (signature == lock.staleSignature || isStaleTitle(lock, demuxed, now))
        ) {
            // The stored metadata is re-read on every playback-state update, so a payload judged
            // stale stays stale after the arrival window instead of later becoming a new track.
            lock.staleSignature = signature
            gate = GATE_STALE_TITLE
        } else if (lock.generation > 0L && !playbackMovedFirst && !substantiveTitleChange &&
            sameTitle && (artistContradicts || albumContradicts || durationContradicts) &&
            !sameMediaId && !sameMediaUri && !demuxed.titlePolluted && !lock.titlePolluted
        ) {
            if (lock.pendingSignature != signature) {
                lock.pendingSignature = signature
                lock.pendingSinceElapsedMs = now
            }
            // Accept an unresolved partial change once it has held, so a real same-title
            // track change still lands without waiting for the next metadata callback.
            gate = if (now - lock.pendingSinceElapsedMs < IDENTITY_SETTLE_MS) {
                GATE_PARTIAL_PENDING
            } else {
                GATE_PARTIAL_SETTLED
            }
        }
        if (gate != GATE_PARTIAL_PENDING) lock.pendingSignature = null
        val sameTrack = when (gate) {
            GATE_STALE_TITLE, GATE_PARTIAL_PENDING, GATE_PLAYBACK_PENDING -> true
            GATE_PARTIAL_SETTLED -> false
            else -> baseSameTrack
        }

        var descriptorPositionMs = demuxed.positionMs
        if (!sameTrack) {
            val previousTitle = lock.title?.trim()?.takeIf { it.isNotEmpty() }
            previousTitle?.let { rememberTitle(lock, it) }
            lock.generation = ++nextGeneration
            lock.generationStartedAtElapsedMs = now
            lock.staleSignature = null
            lock.pendingSignature = null
            if (playbackMovedFirst) {
                // No trustworthy identity for the new track yet: keep the title empty so no
                // lookup or lyric from the previous song can attach to this generation.
                lock.title = null
                lock.artist = null
                lock.album = null
                lock.durationMs = null
                lock.hostMediaId = null
                lock.mediaUri = null
                lock.playbackQueueItemId = incomingQueueId
                lock.playbackExtrasMediaId = demuxed.playbackExtrasMediaId
                lock.rejectedQueueItemId = null
                lock.rejectedExtrasMediaId = null
                lock.titlePolluted = false
                lock.demuxSource = "playback-pending"
                lock.pendingPlaybackSinceElapsedMs = now
                lock.pendingPreviousTitle = previousTitle
                gate = GATE_PLAYBACK_PENDING
            } else {
                lock.pendingPlaybackSinceElapsedMs = 0L
                lock.pendingPreviousTitle = null
                lock.title = if (demuxed.source == "polluted-unresolved") null else demuxed.title
                lock.artist = demuxed.artist
                lock.album = demuxed.album
                lock.durationMs = demuxed.durationMs
                lock.hostMediaId = demuxed.hostMediaId
                lock.mediaUri = demuxed.mediaUri
                // Playback anchors that did not move while the metadata identity did may be
                // the previous track's playback state paired with the new metadata. Reject
                // those exact values for this generation instead of pairing them; losing an
                // anchor only costs a same-track hint, pairing it can pin the wrong lyric.
                if (metadataIdentityChanged && sameQueueId) {
                    lock.rejectedQueueItemId = incomingQueueId
                    lock.playbackQueueItemId = null
                } else {
                    lock.rejectedQueueItemId = null
                    lock.playbackQueueItemId = incomingQueueId
                }
                if (metadataIdentityChanged && samePlaybackMediaId) {
                    lock.rejectedExtrasMediaId = demuxed.playbackExtrasMediaId
                    lock.playbackExtrasMediaId = null
                } else {
                    lock.rejectedExtrasMediaId = null
                    lock.playbackExtrasMediaId = demuxed.playbackExtrasMediaId
                }
                if (metadataIdentityChanged && !queueChanged && !extrasMediaIdChanged) {
                    // The position in this observation may be the previous track's as well.
                    descriptorPositionMs = null
                }
                lock.titlePolluted = demuxed.titlePolluted
                lock.demuxSource = demuxed.source
            }
        } else if (gate == GATE_STANDARD) {
            if (lock.pendingPlaybackSinceElapsedMs > 0L &&
                (titleTrustworthy || now - lock.pendingPlaybackSinceElapsedMs >= IDENTITY_SETTLE_MS)
            ) {
                // The new metadata arrived (or the old title held past the settle window and
                // is accepted as this track): the pending generation takes its identity now.
                lock.pendingPlaybackSinceElapsedMs = 0L
                lock.pendingPreviousTitle = null
            }
            if (titleTrustworthy && (lock.title.isNullOrBlank() || (sameTitle && !demuxed.titlePolluted))) {
                // A track that opened on an unresolved lyric line keeps a null title; a later
                // payload whose real title was recovered (display / relay-artist) fills it once.
                // A different polluted title never overwrites the resolved one.
                lock.title = demuxed.title
            }
            val strongMetadataAnchor = sameMediaId || sameMediaUri
            lock.artist = if (!demuxed.artist.isNullOrBlank() && (lock.artist.isNullOrBlank() || strongMetadataAnchor)) {
                demuxed.artist
            } else {
                firstFilled(lock.artist, demuxed.artist)
            }
            lock.album = if (!demuxed.album.isNullOrBlank() && (lock.album.isNullOrBlank() || strongMetadataAnchor)) {
                demuxed.album
            } else {
                firstFilled(lock.album, demuxed.album)
            }
            if (demuxed.durationMs != null && (lock.durationMs == null || strongMetadataAnchor)) {
                lock.durationMs = demuxed.durationMs
            }
            if (!demuxed.hostMediaId.isNullOrBlank()) lock.hostMediaId = demuxed.hostMediaId
            if (!demuxed.mediaUri.isNullOrBlank()) lock.mediaUri = demuxed.mediaUri
            adoptPlaybackAnchors(lock, incomingQueueId, demuxed.playbackExtrasMediaId)
            lock.titlePolluted = demuxed.titlePolluted
            if (demuxed.source != "polluted-unresolved") {
                lock.demuxSource = demuxed.source
            }
        } else {
            // Held identity (stale title / partial / playback pending): the metadata bundle is
            // not trusted, but the playback side describes the current track, so its anchors
            // and position still pair with the locked identity.
            adoptPlaybackAnchors(lock, incomingQueueId, demuxed.playbackExtrasMediaId)
        }
        lock.positionMs = demuxed.positionMs

        val descriptor = TrackDescriptor(
            userId = observation.userId,
            ownerPackage = observation.ownerPackage,
            sessionInstanceId = observation.sessionInstanceId,
            hostMediaId = lock.hostMediaId,
            title = lock.title,
            artist = lock.artist,
            album = lock.album,
            durationMs = lock.durationMs,
            metadataRevision = lock.metadataRevision,
            trackGeneration = lock.generation,
            titlePolluted = lock.titlePolluted,
            rawTitle = demuxed.rawTitle,
            playbackState = observation.playbackState,
            playing = observation.playing,
            playbackQueueItemId = lock.playbackQueueItemId,
            playbackExtrasMediaId = lock.playbackExtrasMediaId,
            mediaUri = lock.mediaUri,
            positionMs = descriptorPositionMs
        )
        return ResolvedSession(
            observation = observation,
            descriptor = descriptor,
            demuxSource = lock.demuxSource,
            identityComplete = !lock.title.isNullOrBlank() && !lock.artist.isNullOrBlank(),
            identityGate = gate,
            identitySettleAtElapsedMs = when (gate) {
                GATE_PARTIAL_PENDING -> lock.pendingSinceElapsedMs + IDENTITY_SETTLE_MS
                GATE_PLAYBACK_PENDING -> lock.pendingPlaybackSinceElapsedMs + IDENTITY_SETTLE_MS
                else -> null
            }
        )
    }

    @Synchronized
    fun drop(sessionInstanceId: String) {
        locks.remove(sessionInstanceId)
    }

    @Synchronized
    fun reset() {
        locks.clear()
    }

    private fun adoptPlaybackAnchors(lock: SessionLock, queueId: Long?, extrasMediaId: String?) {
        if (queueId != null && queueId != lock.rejectedQueueItemId) {
            lock.playbackQueueItemId = queueId
            lock.rejectedQueueItemId = null
        }
        if (!extrasMediaId.isNullOrBlank() && extrasMediaId != lock.rejectedExtrasMediaId) {
            lock.playbackExtrasMediaId = extrasMediaId
            lock.rejectedExtrasMediaId = null
        }
    }

    /** A title from a just-replaced track arriving with the current track's anchors (torn payload). */
    private fun isStaleTitle(lock: SessionLock, demuxed: BluetoothLyricDemux.Result, now: Long): Boolean {
        val incoming = demuxed.title?.takeIf { it.isNotBlank() } ?: return false
        if (lock.title.isNullOrBlank() || sameTitleText(lock.title, incoming)) return false
        if (now - lock.generationStartedAtElapsedMs > STALE_TITLE_WINDOW_MS) return false
        if (lock.recentTitles.none { sameTitleText(it, incoming) }) return false
        return sameFilled(lock.artist, demuxed.artist) &&
            lock.durationMs != null && demuxed.durationMs != null &&
            BluetoothLyricDemux.sameDuration(lock.durationMs, demuxed.durationMs) &&
            (lock.album.isNullOrBlank() || demuxed.album.isNullOrBlank() || sameText(lock.album, demuxed.album))
    }

    private fun signature(demuxed: BluetoothLyricDemux.Result): String = listOf(
        demuxed.title, demuxed.artist, demuxed.album, demuxed.durationMs?.toString()
    ).joinToString("|") { it?.trim()?.lowercase().orEmpty() }

    private fun rememberTitle(lock: SessionLock, title: String) {
        lock.recentTitles.removeAll { sameTitleText(it, title) }
        lock.recentTitles.addFirst(title)
        while (lock.recentTitles.size > RECENT_TITLE_LIMIT) lock.recentTitles.removeLast()
    }

    private fun sameAnchor(lock: SessionLock, demuxed: BluetoothLyricDemux.Result): Boolean {
        val durationSame = sameDurationAnchor(lock, demuxed)
        val albumSame = lock.album.isNullOrBlank() ||
            demuxed.album.isNullOrBlank() ||
            sameText(lock.album, demuxed.album)
        return durationSame && albumSame
    }

    private fun sameDurationAnchor(lock: SessionLock, demuxed: BluetoothLyricDemux.Result): Boolean =
        BluetoothLyricDemux.sameDuration(lock.durationMs, demuxed.durationMs) ||
            lock.durationMs == null || demuxed.durationMs == null

    private fun sameFilled(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        return sameText(left, right)
    }

    private fun firstFilled(previous: String?, incoming: String?): String? =
        previous?.trim()?.takeIf { it.isNotEmpty() } ?: incoming?.trim()?.takeIf { it.isNotEmpty() }

    private fun sameText(left: String?, right: String?): Boolean =
        left?.trim()?.equals(right?.trim(), ignoreCase = true) == true

    /**
     * Titles that differ only in case, spacing or punctuation are the same song name; anything
     * else is a substantive change. Symbol-only titles fall back to exact comparison.
     */
    private fun sameTitleText(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        val leftKey = left.lowercase().filter { it.isLetterOrDigit() }
        val rightKey = right.lowercase().filter { it.isLetterOrDigit() }
        return if (leftKey.isNotEmpty() && rightKey.isNotEmpty()) leftKey == rightKey else sameText(left, right)
    }
}
