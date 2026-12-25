package io.github.andrealtb.coloroslyrics.provider.universal.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class UnisonTranslationSource(private val client: OkHttpClient) {
    private val timedLine = Regex("^\\[(\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?)](.*)$")
    private val inlineTime = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")

    fun translate(lrc: String, targetLanguage: String): String? {
        if (targetLanguage.isBlank()) return null
        val rows = lrc.lines().mapNotNull { line ->
            val match = timedLine.matchEntire(line.trim()) ?: return@mapNotNull null
            val text = match.groupValues[2].replace(inlineTime, "").trim()
            if (text.isBlank()) null else match.groupValues[1] to text
        }
        if (rows.isEmpty()) return null
        val body = JSONObject().apply {
            put("lines", JSONArray(rows.map { it.second }))
            put("to", targetLanguage)
        }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val translated = client.newCall(
            Request.Builder().url("https://unison.boidu.dev/translate").post(body).build()
        ).execute().use { response ->
            if (!response.isSuccessful) {
                transientHttpFailure("unison-translate", response.code)?.let { throw it }
                return null
            }
            JSONObject(response.readBodyCapped()).optJSONArray("lines")
        } ?: return null
        return buildString {
            for (index in rows.indices) {
                val item = translated.optJSONObject(index) ?: continue
                // romanization is intentionally ignored by contract.
                val text = item.optString("translation").takeIf { it.isNotBlank() && it != "null" } ?: continue
                append('[').append(rows[index].first).append(']').append(text).append('\n')
            }
        }.takeIf { it.isNotBlank() }
    }
}
