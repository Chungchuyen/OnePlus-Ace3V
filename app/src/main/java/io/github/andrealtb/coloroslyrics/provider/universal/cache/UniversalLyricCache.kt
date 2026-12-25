package io.github.andrealtb.coloroslyrics.provider.universal.cache

import android.content.ContentValues
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.util.AtomicFile
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import io.github.andrealtb.coloroslyrics.provider.universal.CachedTrackVersion
import io.github.andrealtb.coloroslyrics.provider.universal.NoLyricPolicy
import io.github.andrealtb.coloroslyrics.provider.universal.api.SongMatchScorer
import io.github.andrealtb.coloroslyrics.provider.universal.api.WordTimedLyricConverter

// Trần tổng hai DB = 2.000 bài / 20 MB payload: DB AI (dịch đã tắt, chỉ còn
// dữ liệu cũ) giữ phần nhỏ để không phá trần tổng danh nghĩa.
internal object UniversalLyricCache : LyricCacheDatabase(
    File("/data/system/colorlyric_universal_lyric_cache.db"),
    File("/data/system/colorlyric_universal_lyric_cache.json"),
    maxEntries = 1_800, maxPayloadBytes = 18L * 1024L * 1024L,
)

internal object AiLyricCache : LyricCacheDatabase(
    File("/data/system/colorlyric_ai_lyric_cache.db"),
    legacyTranslations = File("/data/system/colorlyric_ai_translation_cache"),
    maxEntries = 200, maxPayloadBytes = 2L * 1024L * 1024L,
)

internal open class LyricCacheDatabase(
    private val file: File,
    private val legacyFile: File? = null,
    private val legacyTranslations: File? = null,
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxPayloadBytes: Long = MAX_PAYLOAD_BYTES,
    private val now: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    data class Cleared(val songs: Int)
    data class Entry(
        val key: String, val title: String, val artist: String, val source: String,
        val translationLanguageTag: String? = null,
    )
    data class Page(val rows: List<Entry>, val total: Int)

    private var connection: SQLiteDatabase? = null
    private var clearGeneration = 0L

    @Synchronized
    fun markNoLyrics(title: String, artist: String, album: String?, durationMs: Long?, replacedKey: String): Pair<String, String> {
        val payload = JSONObject(NoLyricPolicy.payloadJson(title, artist, NoLyricPolicy.REASON_USER))
            .put("album", album.orEmpty()).put("durationMs", durationMs ?: 0L)
        val values = checkNotNull(values(title, artist, payload, now()))
        val key = "manual|${versionPrefix(title, artist)}${CachedTrackVersion.key(album, durationMs)}"
        values.put("cache_key", key)
        transaction(database()) { db ->
            if (replacedKey.isNotEmpty() && replacedKey != key) db.delete(TABLE, "cache_key = ?", arrayOf(replacedKey))
            db.replaceOrThrow(TABLE, null, values)
            prune(db)
        }
        return key to checkNotNull(values.getAsString("payload"))
    }

    @Synchronized
    fun writeGeneration(): Long = clearGeneration

    @Synchronized
    fun get(title: String, artist: String): String? = runCatching {
        read(trackKey(title, artist), positiveOnly = false)
            ?: legacyTrackKey(title, artist).takeIf { it != trackKey(title, artist) }
                ?.let { read(it, positiveOnly = false) }
    }.getOrNull()

    @Synchronized
    fun find(title: String, artist: String): Pair<String, String>? {
        val key = trackKey(title, artist)
        read(key, positiveOnly = true)?.let { return key to it }
        val legacy = legacyTrackKey(title, artist)
        if (legacy == key) return null
        return read(legacy, positiveOnly = true)?.let { legacy to it }
    }

    @Synchronized
    fun getByKey(key: String): String? = read(key, positiveOnly = true)

    @Synchronized
    fun put(title: String, artist: String, raw: String, versioned: Boolean = false, generation: Long? = null) {
        if (generation != null && generation != clearGeneration) return
        val payload = decode(raw) ?: return
        val timestamp = now()
        val values = values(title, artist, payload, timestamp) ?: return
        if (versioned) {
            val lane = if (generation == null) "manual" else "auto"
            val version = CachedTrackVersion.key(payload.optString("album"), payload.optLong("durationMs"))
            values.put("cache_key", "$lane|${versionPrefix(title, artist)}$version")
        }
        runCatching {
            val database = database()
            if (values.getAsLong("expires_at") == null || read(values.getAsString("cache_key"), true) == null) {
                database.replaceOrThrow(TABLE, null, values)
                prune(database)
            }
        }.onFailure { Log.w(TAG, "Couldn't cache lyrics", it) }
    }

    @Synchronized
    fun putTranslation(key: String, payload: JSONObject, generation: Long) {
        if (generation != clearGeneration) return
        val values = translationValues(key, payload)
        val database = database()
        database.replaceOrThrow(TABLE, null, values)
        prune(database)
    }

    private fun translationValues(key: String, payload: JSONObject): ContentValues {
        val title = payload.optString("songName").ifBlank { key.take(12) }
        val artist = payload.optString("artist")
        return checkNotNull(values(title, artist, payload, now(), translation = true)).apply {
            put("cache_key", key)
        }
    }

    /**
     * Finds a cached version of this track. Duration may differ by up to
     * [DURATION_TOLERANCE_MS]; a missing duration on either side still hits, but a
     * duration-matched entry always ranks above one whose duration is unknown, and
     * word-timed above line-only at a similar gap. Different albums are never chosen
     * between when the player did not report an album and no entry matches duration
     * closely, so a wrong version is not applied just to have lyrics.
     */
    @Synchronized
    fun findVersion(
        title: String, artist: String, album: String?, durationMs: Long?, lane: String,
        eligible: (String) -> Boolean = { true },
    ): Pair<String, String>? {
        val queryDuration = durationMs?.takeIf { it > 0L }
        val prefixes = listOf(
            "$lane|${versionPrefix(title, artist)}",
            "$lane|${legacyVersionPrefix(title, artist)}",
        ).distinct()
        class Candidate(
            val key: String,
            val raw: String,
            val payload: JSONObject,
            val gapMs: Long?,
            val wordTimed: Boolean,
            val savedAt: Long,
        )
        val matches = mutableListOf<Candidate>()
        val seenKeys = mutableSetOf<String>()
        for (prefix in prefixes) {
            database().rawQuery(
                "SELECT cache_key, payload, saved_at FROM $TABLE WHERE cache_key >= ? AND cache_key < ? " +
                    "AND expires_at IS NULL ORDER BY saved_at DESC, cache_key",
                arrayOf(prefix, prefix + '\uffff'),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val key = cursor.getString(0)
                    if (!seenKeys.add(key)) continue
                    val raw = cursor.getString(1)
                    val payload = decode(raw) ?: continue
                    if (!eligible(raw)) continue
                    if (!albumCompatible(album, payload.optString("album"))) continue
                    // Gap phải so duration của bản lời nguồn, không phải duration
                    // bài đang phát đã lưu kèm lúc tìm (bản lệch nguồn vẫn "khớp").
                    val savedDuration = payload.optLong("sourceDurationMs").takeIf { it > 0L }
                        ?: payload.optLong("durationMs").takeIf { it > 0L }
                    val gapMs = if (queryDuration != null && savedDuration != null) {
                        kotlin.math.abs(queryDuration - savedDuration)
                    } else {
                        null
                    }
                    if (gapMs != null && gapMs > DURATION_TOLERANCE_MS) continue
                    matches += Candidate(
                        key = key,
                        raw = raw,
                        payload = payload,
                        gapMs = gapMs,
                        wordTimed = WordTimedLyricConverter.hasRealWordTiming(payload.optString("rawLyric")),
                        savedAt = cursor.getLong(2),
                    )
                }
            }
        }
        if (matches.isEmpty()) return null
        val close = matches.filter { it.gapMs != null && it.gapMs <= 1_000L }
        val candidates = close.ifEmpty { matches }
        // When the player omits album metadata, do not choose between different releases.
        if (album.isNullOrBlank() &&
            candidates.map { normalize(it.payload.optString("album")) }
                .filter { it.isNotEmpty() }.distinct().size > 1
        ) {
            return null
        }
        val chosen = candidates.minWithOrNull(
            compareBy<Candidate> { it.gapMs?.div(1_000L) ?: Long.MAX_VALUE }
                .thenByDescending { it.wordTimed }
                .thenBy { it.gapMs ?: Long.MAX_VALUE }
                .thenByDescending { it.savedAt }
        ) ?: return null
        touch(chosen.key)
        return chosen.key to chosen.raw
    }

    private fun albumCompatible(album: String?, savedAlbum: String?): Boolean =
        album.isNullOrBlank() || savedAlbum.isNullOrBlank() ||
            normalize(album) == normalize(savedAlbum)

    @Synchronized
    fun updateByKey(key: String, raw: String): Boolean {
        if (raw.length > 262_144) return false
        val payload = decode(raw) ?: return false
        val original = getByKey(key)?.let(::JSONObject) ?: return false
        val title = original.optString("songName")
        val artist = original.optString("artist")
        val values = values(title, artist, payload, now()) ?: return false
        if (values.getAsLong("expires_at") != null) return false
        values.remove("cache_key")
        return database().update(TABLE, values, "cache_key = ?", arrayOf(key)) > 0
    }

    @Synchronized
    fun removeByKey(key: String, invalidatePendingWrites: Boolean = false): Boolean {
        val removed = database().delete(TABLE, "cache_key = ?", arrayOf(key)) > 0
        if (removed && invalidatePendingWrites) clearGeneration++
        return removed
    }

    @Synchronized
    fun clear(): Cleared = transaction(database()) { database ->
        val songs = countSongs(database)
        database.delete(TABLE, null, null)
        Cleared(songs)
    }.also {
        clearGeneration++
        // Thu hồi dung lượng file thật sau khi xoá toàn bộ cache.
        runCatching { database().execSQL("VACUUM") }
    }

    /**
     * Giới hạn cache khi ghi mới (không chạy nền định kỳ): tối đa
     * [MAX_ENTRIES] bài và [MAX_PAYLOAD_BYTES] nội dung; xoá bản cũ nhất
     * trước, giữ gắn lời thủ công (manual|) tới cuối.
     */
    private fun prune(database: SQLiteDatabase) {
        runCatching {
            var deletedTotal = database.delete(
                TABLE, "expires_at IS NOT NULL AND expires_at <= ?", arrayOf(now().toString()))
            var rounds = 0
            while (rounds++ < 40) {
                val count = DatabaseUtils.longForQuery(database, "SELECT COUNT(*) FROM $TABLE", null)
                // LENGTH(CAST(... AS BLOB)) đếm byte UTF-8 thật, không phải ký tự.
                val bytes = DatabaseUtils.longForQuery(
                    database, "SELECT COALESCE(SUM(LENGTH(CAST(payload AS BLOB))), 0) FROM $TABLE", null,
                )
                if (count <= maxEntries && bytes <= maxPayloadBytes) break
                // Xoá bản tự động cũ nhất trước; hết bản tự động mà vẫn vượt trần
                // thì manual cũng bị xoá cũ nhất (manual có trần, không phá trần
                // vĩnh viễn). Gắn lời thủ công vẫn còn trong file bindings riêng.
                var deleted = database.delete(
                    TABLE,
                    "cache_key IN (SELECT cache_key FROM $TABLE " +
                        "WHERE cache_key NOT LIKE 'manual|%' ORDER BY saved_at ASC, cache_key LIMIT 100)",
                    null,
                )
                if (deleted <= 0) {
                    deleted = database.delete(
                        TABLE,
                        "cache_key IN (SELECT cache_key FROM $TABLE " +
                            "ORDER BY saved_at ASC, cache_key LIMIT 100)",
                        null,
                    )
                }
                if (deleted <= 0) break
                deletedTotal += deleted
            }
            // Thu hồi file khi xoá nhiều; VACUUM không chạy trong transaction.
            if (deletedTotal >= 100 && !database.inTransaction()) {
                runCatching { database.execSQL("VACUUM") }
            }
        }.onFailure { Log.w(TAG, "Couldn't prune lyric cache", it) }
    }

    fun forEachStoredTranslation(consumer: (JSONObject) -> Unit) {
        check(legacyTranslations != null)
        synchronized(this) { database().rawQuery("SELECT payload FROM $TABLE", null) }.use { cursor ->
            while (cursor.moveToNext()) decode(cursor.getString(0))?.let(consumer)
        }
    }

    @Synchronized
    fun getCacheCount(): Int = runCatching { countSongs(database()) }.getOrDefault(0)

    @Synchronized
    fun page(offset: Int, query: String = ""): Page {
        val database = database()
        val term = query.trim().take(200)
        val needle = "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"
        val matching = if (term.isEmpty()) "expires_at IS NULL" else
            "expires_at IS NULL AND (title LIKE ? ESCAPE '!' OR artist LIKE ? ESCAPE '!')"
        val args = if (term.isEmpty()) emptyArray() else arrayOf(needle, needle)
        val rows = mutableListOf<Entry>()
        val translations = legacyTranslations != null
        val metadataColumn = if (translations) "json_extract(payload, '$.translationLanguageTag')" else "payload"
        database.rawQuery(
            "SELECT cache_key, title, artist, source, $metadataColumn FROM $TABLE WHERE $matching " +
                "ORDER BY title COLLATE NOCASE, cache_key LIMIT 100 OFFSET ?",
            args + offset.coerceAtLeast(0).toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val source = if (translations) cursor.getString(3) else runCatching {
                    io.github.andrealtb.coloroslyrics.provider.universal.UniversalLyricPayloadPolicy
                        .sourceWithTiming(JSONObject(cursor.getString(4)))
                }.getOrDefault(cursor.getString(3))
                val language = if (translations) cursor.getString(4) else null
                rows += Entry(cursor.getString(0), cursor.getString(1), cursor.getString(2), source, language)
            }
        }
        val total = DatabaseUtils.longForQuery(database, "SELECT COUNT(*) FROM $TABLE WHERE $matching", args)
        return Page(rows, total.toInt())
    }

    @Synchronized
    fun <T> withArtistPayloads(artist: String, block: (Sequence<String>) -> T): T {
        val keys = listOf(normalize(artist), legacyNormalize(artist)).distinct()
        return database().rawQuery(
            "SELECT payload FROM $TABLE WHERE artist_key IN (${keys.joinToString(",") { "?" }}) " +
                "AND expires_at IS NULL",
            keys.toTypedArray(),
        ).use { cursor -> block(generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }) }
    }

    @Synchronized
    override fun close() {
        connection?.close()
        connection = null
    }

    /** LRU: bài vừa nghe cập nhật saved_at để prune xoá bài lâu không nghe trước. */
    private fun touch(key: String) {
        runCatching {
            database().execSQL("UPDATE $TABLE SET saved_at = ? WHERE cache_key = ?",
                arrayOf(now().toString(), key))
        }
    }

    private fun read(key: String, positiveOnly: Boolean): String? {
        val eligibility = if (positiveOnly) "expires_at IS NULL" else "(expires_at IS NULL OR expires_at > ?)"
        val args = if (positiveOnly) arrayOf(key) else arrayOf(key, now().toString())
        return database().rawQuery("SELECT payload FROM $TABLE WHERE cache_key = ? AND $eligibility", args)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    private fun countSongs(database: SQLiteDatabase): Int =
        DatabaseUtils.longForQuery(database, "SELECT COUNT(*) FROM $TABLE WHERE expires_at IS NULL", null).toInt()

    private fun database(): SQLiteDatabase {
        connection?.let { return it }
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val legacyKeys = legacyTranslations?.list()?.mapNotNull { name ->
                name.removeSuffix(".bak").takeIf { it.matches(TRANSLATION_KEY) }
            }?.distinct().orEmpty()
            if (database.version == 0) transaction(database) {
                if (it.version == 0) {
                    it.execSQL("""
                        CREATE TABLE $TABLE (
                            cache_key TEXT PRIMARY KEY NOT NULL,
                            title TEXT NOT NULL, artist TEXT NOT NULL, artist_key TEXT NOT NULL,
                            source TEXT NOT NULL, payload TEXT NOT NULL,
                            saved_at INTEGER NOT NULL, expires_at INTEGER
                        )
                    """.trimIndent())
                    it.execSQL("CREATE INDEX lyrics_by_title ON $TABLE(title COLLATE NOCASE, cache_key) WHERE expires_at IS NULL")
                    it.execSQL("CREATE INDEX lyrics_by_artist ON $TABLE(artist_key) WHERE expires_at IS NULL")
                    if (legacyFile != null) migrateLegacy(it, legacyFile)
                    prune(it)
                    if (legacyTranslations != null) {
                        legacyKeys.forEach { key ->
                            val translation = AtomicFile(File(legacyTranslations, key)).readFully().decodeToString()
                            if (translation.isNotBlank()) {
                                val payload = JSONObject().put("translationLyric", translation)
                                it.replaceOrThrow(TABLE, null, translationValues(key, payload))
                            }
                        }
                        prune(it)
                    }
                    it.version = 1
                }
            }
            check(database.version == 1) { "Unsupported lyric cache schema ${database.version}" }
            if (legacyTranslations != null) {
                legacyKeys.forEach { AtomicFile(File(legacyTranslations, it)).delete() }
            }
            connection = database
            return database
        } catch (error: Exception) {
            database.close()
            throw error
        }
    }

    private fun migrateLegacy(database: SQLiteDatabase, legacyFile: File) {
        val root = try {
            JSONObject(AtomicFile(legacyFile).readFully().toString(Charsets.UTF_8))
        } catch (error: FileNotFoundException) {
            if (legacyFile.exists() || File(legacyFile.path + ".bak").exists()) throw error
            return
        } catch (error: JSONException) {
            Log.w(TAG, "Keeping unreadable legacy lyric cache on disk", error)
            return
        }
        val timestamp = now()
        for (legacyKey in root.keys()) {
            val payload = decode(root.optString(legacyKey)) ?: continue
            val unversioned = legacyKey.replaceFirst(LEGACY_VERSION, "")
            val title = payload.optString("songName").ifBlank { unversioned.substringBefore('|', "") }
            val artist = if (payload.has("artist")) payload.optString("artist") else unversioned.substringAfter('|', "")
            val saved = payload.optLong("colorLyricCachedAt").coerceAtMost(timestamp)
            val values = values(title, artist, payload, saved) ?: continue
            val expires = values.getAsLong("expires_at")
            if (expires != null && (saved <= 0L || expires <= timestamp)) continue
            val key = values.getAsString("cache_key")
            val shouldInsert = database.rawQuery(
                "SELECT saved_at, expires_at FROM $TABLE WHERE cache_key = ?", arrayOf(key),
            ).use { cursor ->
                if (!cursor.moveToFirst()) true else {
                    val existingPositive = cursor.isNull(1)
                    val positive = expires == null
                    when {
                        positive != existingPositive -> positive
                        saved != cursor.getLong(0) -> saved > cursor.getLong(0)
                        else -> legacyKey.startsWith("v9|")
                    }
                }
            }
            if (shouldInsert) database.replaceOrThrow(TABLE, null, values)
        }
    }

    private fun values(
        title: String, artist: String, rawPayload: JSONObject, saved: Long, translation: Boolean = false,
    ): ContentValues? {
        if (title.isBlank()) return null
        val payload = capPayload(rawPayload) ?: return null
        val miss = payload.optBoolean("noLyric")
        val lyricFields = if (translation) listOf("translationLyric") else listOf("lyric", "rawLyric", "ttml")
        if (!miss && lyricFields.none { !payload.isNull(it) && payload.optString(it).isNotBlank() }) {
            return null
        }
        if (payload.optString("songName").isBlank()) payload.put("songName", title)
        if (!payload.has("artist")) payload.put("artist", artist)
        payload.put("colorLyricCachedAt", saved)
        return ContentValues().apply {
            put("cache_key", trackKey(title, artist))
            put("title", title)
            put("artist", artist)
            put("artist_key", normalize(artist))
            put("source", payload.optString("source"))
            put("payload", payload.toString())
            put("saved_at", saved)
            if (miss && !NoLyricPolicy.isUserConfirmed(payload.toString())) put("expires_at", saved + MISS_TTL)
            else putNull("expires_at")
        }
    }

    /**
     * Trần payload khi cache: bỏ lane thừa (dịch/TTML/phiên âm, rồi rawLyric)
     * tới khi vừa 262.144 ký tự như giới hạn SystemUI; vẫn vượt thì không cache.
     */
    private fun capPayload(original: JSONObject): JSONObject? {
        if (original.toString().length <= MAX_PAYLOAD_CHARS) return original
        val payload = JSONObject(original.toString())
        for (lane in listOf("translationLyric", "transLyric", "ttml", "pronunciationLyric", "rawLyric")) {
            if (payload.toString().length <= MAX_PAYLOAD_CHARS) break
            payload.remove(lane)
        }
        return payload.takeIf { it.toString().length <= MAX_PAYLOAD_CHARS }
    }

    private fun decode(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (_: JSONException) {
        null
    }

    private fun <T> transaction(database: SQLiteDatabase, block: (SQLiteDatabase) -> T): T {
        database.beginTransaction()
        try {
            val result = block(database)
            database.setTransactionSuccessful()
            return result
        } finally {
            database.endTransaction()
        }
    }

    private fun trackKey(title: String, artist: String): String {
        val normalized = normalize(title)
        return "${normalized.length}:$normalized${normalize(artist)}"
    }

    private fun legacyTrackKey(title: String, artist: String): String {
        val normalized = legacyNormalize(title)
        return "${normalized.length}:$normalized${legacyNormalize(artist)}"
    }

    /** Cache keys fold Vietnamese diacritics, so dấu and no-dấu spellings share an entry. */
    private fun normalize(value: String): String =
        SongMatchScorer.foldDiacritics(value.trim()).lowercase()

    /** Pre-folding key form, still read so older entries keep hitting. */
    private fun legacyNormalize(value: String): String = value.trim().lowercase()

    private fun versionPrefix(title: String, artist: String): String = CachedTrackVersion.keyPart(trackKey(title, artist)) + "|"

    private fun legacyVersionPrefix(title: String, artist: String): String =
        CachedTrackVersion.keyPart(legacyTrackKey(title, artist)) + "|"

    private companion object {
        val TRANSLATION_KEY = Regex("[0-9a-f]{64}")
        const val TABLE = "lyrics"
        const val TAG = "ColorLyricCache"
        const val MISS_TTL = 10 * 60_000L
        const val DURATION_TOLERANCE_MS = 3_000L
        const val MAX_ENTRIES = 2_000
        const val MAX_PAYLOAD_BYTES = 20L * 1024L * 1024L
        const val MAX_PAYLOAD_CHARS = 262_144
        val LEGACY_VERSION = Regex("^v\\d+\\|")
    }
}
