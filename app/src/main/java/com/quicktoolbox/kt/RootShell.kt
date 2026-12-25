package com.quicktoolbox.kt

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Chạy lệnh qua `su -c`. Mỗi lệnh chạy xong là thoát, không giữ tiến trình root thường trú. */
object RootShell {
    const val NO_SU = -127   // không khởi chạy được `su`
    const val TIMEOUT = -2   // quá thời gian chờ

    class Result(val code: Int, val out: String, val err: String)

    // Mặc định chờ tối đa 60s: lệnh root treo (su chờ cấp quyền, script kẹt)
    // không treo luồng gọi vô hạn. Việc dài (backup/restore) phải truyền
    // timeoutMs lớn hơn rõ ràng; timeoutMs <= 0 vẫn chờ vô hạn như cũ.
    fun run(cmd: String, timeoutMs: Long = 60_000L): Result {
        val p = try {
            ProcessBuilder("su", "-c", cmd).start()
        } catch (e: IOException) {
            return Result(NO_SU, "", e.message ?: "")
        }
        try { p.outputStream.close() } catch (_: IOException) {}
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val to = Thread { try { p.inputStream.copyTo(out) } catch (_: IOException) {} }
        val te = Thread { try { p.errorStream.copyTo(err) } catch (_: IOException) {} }
        to.start(); te.start()
        val done = if (timeoutMs > 0) p.waitFor(timeoutMs, TimeUnit.MILLISECONDS) else { p.waitFor(); true }
        if (!done) {
            p.destroyForcibly()
            to.join(500); te.join(500)
            return Result(TIMEOUT, out.toString("UTF-8"), err.toString("UTF-8"))
        }
        to.join(2000); te.join(2000)
        return Result(p.exitValue(), out.toString("UTF-8"), err.toString("UTF-8"))
    }
}
