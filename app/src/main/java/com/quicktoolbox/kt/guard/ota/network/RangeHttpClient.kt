package com.quicktoolbox.kt.guard.ota.network

import kotlinx.coroutines.delay
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * HTTP Range client cho trích xuất OTA (kiểm toán v1.3.3 G-C3/G-T4):
 * - Chỉ https (link http bị chặn rõ ràng, gói OTA không bị sửa giữa đường).
 * - Header định danh CDN OPlus chỉ gửi tới host OPlus/OPPO/realme/ColorOS.
 * - fetchBytes chỉ trả khi đủ đúng độ dài yêu cầu và Content-Range khớp;
 *   truncated là lỗi, không trả byte ngắn lặng lẽ.
 * - Lỗi không thể khỏi (4xx, không hỗ trợ Range, quá lớn, sai Content-Range)
 *   báo ngay; lỗi tạm thời retry tối đa 3 lần, chờ 1s/2s/4s.
 */
class RangeHttpClient(
    connectTimeoutSec: Long = 30,
    readTimeoutSec: Long = 120
) {
    private val connectTimeoutMillis = (connectTimeoutSec * 1000).toInt()
    private val readTimeoutMillis = (readTimeoutSec * 1000).toInt()

    /** Lỗi xác định, retry cũng không khỏi — ném ngay. */
    private class NonRetryableException(message: String) : IOException(message)

    companion object {
        // Match complete DNS suffixes only. A hostname such as
        // "oppo.attacker.example" must never be treated as an OPlus host.
        private val TRUSTED_HOST_SUFFIXES = setOf(
            "oplus.com",
            "oppo.com",
            "realme.com",
            "coloros.com",
            "allawnofs.com",
            "gauss.com"
        )

        fun isTrustedOplusHost(host: String?): Boolean {
            val normalized = host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
            if (normalized.isBlank() || normalized.any { it.isWhitespace() }) return false
            return TRUSTED_HOST_SUFFIXES.any { suffix ->
                normalized == suffix || normalized.endsWith(".$suffix")
            }
        }

        fun requireHttps(urlStr: String): URL {
            val url = try {
                URL(urlStr)
            } catch (e: Exception) {
                throw IOException("URL OTA không hợp lệ: ${e.message}")
            }
            if (!url.protocol.equals("https", ignoreCase = true)) {
                throw IOException(
                    "Chỉ nhận link OTA https (link http không an toàn, gói có thể bị sửa giữa đường). " +
                        "Hãy dùng link https của gói OTA."
                )
            }
            return url
        }
    }

    private fun openConnection(urlStr: String, method: String = "GET"): HttpURLConnection {
        val url = requireHttps(urlStr)
        return (url.openConnection() as HttpURLConnection).apply {
            // Redirects are resolved by OtaResolver one hop at a time. Do not
            // let HttpURLConnection forward custom headers without validation.
            instanceFollowRedirects = false
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            requestMethod = method
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "okhttp/3.12.12")
            // Header CDN chỉ gửi cho host OPlus, không gửi mọi host người dùng dán.
            if (isTrustedOplusHost(url.host)) {
                setRequestProperty("userId", "oplus-ota|16002018")
            }
        }
    }

    private fun checkFinalProtocol(conn: HttpURLConnection) {
        if (!conn.url.protocol.equals("https", ignoreCase = true)) {
            throw NonRetryableException("Máy chủ chuyển hướng sang kết nối không phải https — đã chặn.")
        }
        if (conn.responseCode in 300..399) {
            throw NonRetryableException(
                "Máy chủ còn yêu cầu chuyển hướng. Hãy resolve lại link OTA trước khi tải."
            )
        }
    }

    /** Kiểm tra Content-Range của response 206 khớp đúng khoảng yêu cầu. */
    private fun checkContentRange(conn: HttpURLConnection, start: Long, end: Long) {
        val header = conn.getHeaderField("Content-Range")
            ?: throw NonRetryableException(
                "Máy chủ trả 206 nhưng thiếu Content-Range cho khoảng $start-$end — không tin được dữ liệu."
            )
        // Dạng: bytes <start>-<end>/<total|*>
        val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""").matchEntire(header.trim())
            ?: throw NonRetryableException("Content-Range không hợp lệ: '$header'")
        val actualStart = match.groupValues[1].toLong()
        val actualEnd = match.groupValues[2].toLong()
        if (actualStart != start || actualEnd != end) {
            throw NonRetryableException(
                "Content-Range lệch: yêu cầu $start-$end, máy chủ trả $actualStart-$actualEnd."
            )
        }
    }

    /** Fetch bytes [start]..[end] inclusive. Chỉ trả khi đủ độ dài + đúng Content-Range. */
    suspend fun fetchBytes(url: String, start: Long, end: Long): ByteArray {
        require(start >= 0L && end >= start) { "Invalid range: $start-$end" }
        val expectedLen = end - start + 1
        if (expectedLen > 64L * 1024 * 1024) {
            throw IOException("Khoảng yêu cầu quá lớn: $expectedLen bytes (trần 64 MB).")
        }
        // Kiểm tra https trước vòng retry để lỗi hiện ngay, không chờ backoff.
        requireHttps(url)

        var lastException: Exception? = null
        var delayMs = 1000L
        val maxRetries = 3

        for (attempt in 0..maxRetries) {
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(url)
                conn.setRequestProperty("Range", "bytes=$start-$end")
                conn.connect()
                checkFinalProtocol(conn)

                val code = conn.responseCode
                if (code == 429 || code >= 500) {
                    throw IOException("Server returned $code for $start-$end")
                }
                if (code in 400..499) {
                    throw NonRetryableException("HTTP $code Client Error: ${conn.responseMessage}")
                }

                if (code == 200) {
                    // Máy chủ bỏ qua Range. Chỉ chấp nhận khi đọc từ đầu file
                    // và vẫn phải đủ đúng độ dài, ngắn hơn là truncated.
                    if (start != 0L || expectedLen > 32L * 1024 * 1024) {
                        throw NonRetryableException(
                            "Server returned 200 OK for Range $start-$end. Byte-range requests are not supported by the server."
                        )
                    }
                    val targetBytes = ByteArray(expectedLen.toInt())
                    var readTotal = 0
                    conn.inputStream.use { stream ->
                        while (readTotal < targetBytes.size) {
                            val r = stream.read(targetBytes, readTotal, targetBytes.size - readTotal)
                            if (r == -1) break
                            readTotal += r
                        }
                    }
                    if (readTotal != targetBytes.size) {
                        throw IOException(
                            "Dữ liệu bị cắt ngắn (truncated): cần ${targetBytes.size} bytes, nhận $readTotal."
                        )
                    }
                    return targetBytes
                }

                if (code != 206) {
                    throw NonRetryableException(
                        "Expected HTTP 206 Partial Content, got $code. Msg: ${conn.responseMessage}"
                    )
                }
                checkContentRange(conn, start, end)

                val out = java.io.ByteArrayOutputStream(minOf(expectedLen, 65536L).toInt())
                val buf = ByteArray(16384)
                var total = 0L
                conn.inputStream.use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r == -1) break
                        if (total + r > expectedLen) {
                            throw NonRetryableException(
                                "Range response exceeded requested length ($expectedLen bytes)"
                            )
                        }
                        out.write(buf, 0, r)
                        total += r
                    }
                }
                if (total != expectedLen) {
                    throw IOException(
                        "Dữ liệu Range bị cắt ngắn (truncated): cần $expectedLen bytes, nhận $total."
                    )
                }
                return out.toByteArray()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: NonRetryableException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt < maxRetries) {
                    android.util.Log.w(
                        "RangeHttpClient",
                        "Fetch $start-$end failed (${e.message}), retry in ${delayMs}ms (attempt ${attempt + 1})"
                    )
                    delay(delayMs)
                    delayMs *= 2
                } else {
                    throw e
                }
            } finally {
                conn?.disconnect()
            }
        }
        throw lastException ?: IOException("Failed to fetch $start-$end after $maxRetries retries")
    }

    /** Open a streaming response for large ranges — caller must close the stream. */
    fun openStream(url: String, start: Long, end: Long): InputStream {
        require(start >= 0L && end >= start) { "Invalid range: $start-$end" }
        val conn = openConnection(url)
        conn.setRequestProperty("Range", "bytes=$start-$end")
        conn.connect()
        try {
            checkFinalProtocol(conn)
            val code = conn.responseCode
            if (code != 206) {
                throw IOException("Expected HTTP 206 for Range $start-$end, got $code.")
            }
            checkContentRange(conn, start, end)
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
        return object : java.io.FilterInputStream(conn.inputStream) {
            override fun close() {
                super.close()
                conn.disconnect()
            }
        }
    }

    fun getContentLength(url: String): Long {
        var conn: HttpURLConnection? = null
        try {
            conn = openConnection(url)
            conn.setRequestProperty("Range", "bytes=0-0")
            conn.connect()
            checkFinalProtocol(conn)
            val contentRange = conn.getHeaderField("Content-Range")
            if (contentRange != null && contentRange.contains("/")) {
                return contentRange.substringAfterLast("/").toLongOrNull() ?: -1L
            }
            return conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
        } finally {
            conn?.disconnect()
        }
    }
}
