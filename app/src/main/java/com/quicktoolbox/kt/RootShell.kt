package com.quicktoolbox.kt

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Chạy lệnh qua `su -c`. Mỗi lệnh chạy xong là thoát, không giữ tiến trình root thường trú. */
object RootShell {
    const val NO_SU = -127   // không khởi chạy được `su`
    const val TIMEOUT = -2   // quá thời gian chờ

    class Result(val code: Int, val out: String, val err: String)

    private class CappedOutputStream(private val limit: Int) : ByteArrayOutputStream() {
        @Volatile var truncated: Boolean = false
            private set

        @Synchronized
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            val remaining = (limit - count).coerceAtLeast(0)
            if (remaining > 0) super.write(bytes, offset, minOf(length, remaining))
            if (length > remaining) truncated = true
        }

        @Synchronized
        override fun write(value: Int) {
            if (count < limit) super.write(value) else truncated = true
        }

        @Synchronized
        fun text(): String = toString("UTF-8") +
            if (truncated) "\\n[output truncated]" else ""
    }

    // Mặc định chờ tối đa 60s và giới hạn output để lệnh lỗi không làm đầy RAM.
    // Việc dài (backup/restore) phải truyền timeoutMs lớn hơn rõ ràng.
    fun run(cmd: String, timeoutMs: Long = 60_000L): Result {
        val p = try {
            ProcessBuilder("su", "-c", cmd).start()
        } catch (e: IOException) {
            return Result(NO_SU, "", e.message ?: "")
        }
        try { p.outputStream.close() } catch (_: IOException) {}
        val out = CappedOutputStream(MAX_OUTPUT_BYTES)
        val err = CappedOutputStream(MAX_OUTPUT_BYTES)
        val to = Thread { try { p.inputStream.copyTo(out) } catch (_: IOException) {} }
        val te = Thread { try { p.errorStream.copyTo(err) } catch (_: IOException) {} }
        to.isDaemon = true
        te.isDaemon = true
        to.start()
        te.start()

        val done = if (timeoutMs > 0) {
            p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } else {
            p.waitFor()
            true
        }
        if (!done) {
            p.destroy()
            if (p.isAlive) p.destroyForcibly()
            try { p.inputStream.close() } catch (_: IOException) {}
            try { p.errorStream.close() } catch (_: IOException) {}
            to.join(500)
            te.join(500)
            return Result(TIMEOUT, out.text(), err.text())
        }

        to.join(2000)
        te.join(2000)
        return Result(p.exitValue(), out.text(), err.text())
    }

    private const val MAX_OUTPUT_BYTES = 1024 * 1024
}
