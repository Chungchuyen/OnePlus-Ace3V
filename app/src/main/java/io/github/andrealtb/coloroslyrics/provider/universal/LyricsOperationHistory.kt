package io.github.andrealtb.coloroslyrics.provider.universal

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class LyricsOperationHistory(private val file: File) : AutoCloseable {
    private val databaseHolder = lazy {
        SQLiteDatabase.openOrCreateDatabase(file, null).apply {
            execSQL("""CREATE TABLE IF NOT EXISTS history (
                kind TEXT NOT NULL, id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL,
                status TEXT NOT NULL, updated INTEGER NOT NULL, payload TEXT NOT NULL,
                PRIMARY KEY (kind, id)
            )""")
            execSQL("CREATE TABLE IF NOT EXISTS migrations (id TEXT PRIMARY KEY NOT NULL)")
            execSQL("CREATE INDEX IF NOT EXISTS history_order ON history(kind, updated DESC, id)")
        }
    }

    private val database by databaseHolder

    fun record(
        kind: String, id: String, status: String, payload: JSONObject, insertOnly: Boolean = false,
        updated: Long = System.currentTimeMillis(),
    ): Boolean {
        val stored = capPayload(payload)
        val values = ContentValues().apply {
            put("kind", kind)
            put("id", id)
            put("title", payload.optString("songName").take(300))
            put("artist", payload.optString("artist").take(300))
            put("status", status)
            put("updated", updated)
            put("payload", stored)
        }
        val recorded = if (insertOnly) {
            database.insertWithOnConflict("history", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        } else {
            database.replaceOrThrow("history", null, values)
            true
        }
        if (recorded) prune()
        return recorded
    }

    /** Trần history: tối đa [MAX_ROWS] dòng và [MAX_PAYLOAD_BYTES] byte payload, xoá cũ nhất. */
    private fun prune() {
        runCatching {
            database.execSQL(
                "DELETE FROM history WHERE rowid IN (SELECT rowid FROM history " +
                    "ORDER BY updated DESC, id LIMIT -1 OFFSET ?)",
                arrayOf(MAX_ROWS.toString()),
            )
            var rounds = 0
            while (rounds++ < 20) {
                val bytes = android.database.DatabaseUtils.longForQuery(
                    database,
                    "SELECT COALESCE(SUM(LENGTH(CAST(payload AS BLOB))), 0) FROM history",
                    null,
                )
                if (bytes <= MAX_PAYLOAD_BYTES) break
                val deleted = database.delete(
                    "history",
                    "rowid IN (SELECT rowid FROM history ORDER BY updated ASC, id LIMIT 50)",
                    null,
                )
                if (deleted <= 0) break
            }
        }
    }

    private fun capPayload(payload: JSONObject): String {
        val text = payload.toString()
        if (text.length <= MAX_PAYLOAD_CHARS) return text
        val copy = JSONObject(text)
        for (lane in listOf("rawLyric", "ttml", "pronunciationLyric")) {
            if (copy.toString().length <= MAX_PAYLOAD_CHARS) break
            copy.remove(lane)
        }
        val capped = copy.toString()
        return if (capped.length <= MAX_PAYLOAD_CHARS) capped
        else JSONObject().put("songName", payload.optString("songName").take(300))
            .put("artist", payload.optString("artist").take(300)).toString()
    }

    /** Xoá toàn bộ history (đi cùng xoá cache lời); giữ dấu migration. */
    fun clear() {
        runCatching {
            database.delete("history", null, null)
            database.execSQL("VACUUM")
        }
    }

    fun translation(id: String): JSONObject? = database.query(
        "history", arrayOf("payload"), "kind = ? AND id = ?", arrayOf("translation", id),
        null, null, null,
    ).use { if (it.moveToFirst()) JSONObject(it.getString(0)) else null }

    fun page(kind: String, offset: Int): JSONArray {
        require(offset >= 0)
        val fields = arrayOf("id", "title", "artist", "status", "updated")
        val columns = if (kind == "fallback") {
            fields + arrayOf("json_extract(payload, '$.providerMode')", "json_extract(payload, '$.source')")
        } else {
            fields + "json_extract(payload, '$.aiDurationMs')"
        }
        return database.query(
            "history", columns, "kind = ?", arrayOf(kind),
            null, null, "updated DESC, id", "$PAGE_SIZE OFFSET $offset",
        ).use { cursor ->
            JSONArray().apply {
                while (cursor.moveToNext()) put(JSONObject()
                    .put("id", cursor.getString(0)).put("title", cursor.getString(1))
                    .put("artist", cursor.getString(2)).put("status", cursor.getString(3))
                    .put("updated", cursor.getLong(4)).apply {
                        if (kind == "fallback") {
                            put("providerMode", cursor.getString(5).orEmpty())
                            put("source", cursor.getString(6).orEmpty())
                        } else if (!cursor.isNull(5)) {
                            put("durationMs", cursor.getLong(5))
                        }
                    })
            }
        }
    }

    fun hasMigration(id: String): Boolean = database.rawQuery(
        "SELECT 1 FROM migrations WHERE id = ?", arrayOf(id),
    ).use { it.moveToFirst() }

    fun markMigration(id: String) {
        database.execSQL("INSERT OR IGNORE INTO migrations(id) VALUES (?)", arrayOf(id))
    }

    override fun close() {
        if (databaseHolder.isInitialized()) database.close()
    }

    companion object {
        const val PAGE_SIZE = 30
        const val MAX_ROWS = 400
        const val MAX_PAYLOAD_BYTES = 4L * 1024L * 1024L
        const val MAX_PAYLOAD_CHARS = 262_144
    }
}
