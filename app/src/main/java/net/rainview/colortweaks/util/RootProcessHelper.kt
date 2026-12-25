package net.rainview.colortweaks.util

import com.quicktoolbox.kt.RootShell
import java.io.IOException

/**
 * Hai lệnh root ngắn của ColorTweaks, dùng chung [RootShell] của app chính
 * (timeout 15 giây, đọc stdout/stderr song song) thay vì bản su riêng chờ
 * vô hạn và đọc nối tiếp dễ kẹt pipe. Bản root shell của Coogle giữ riêng
 * vì có handshake phân loại lỗi cấp quyền riêng của module đó.
 */
object RootProcessHelper {

    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    fun isPackageRunning(packageName: String): Result<Boolean> {
        if (!PACKAGE_NAME.matches(packageName)) {
            return Result.failure(IOException("Tên gói không hợp lệ"))
        }
        return runSuCommand("pidof $packageName").mapCatching { result ->
            when {
                result.exitCode == 0 && result.stdout.isNotBlank() -> true
                result.exitCode == 1 && result.stderr.isBlank() -> false
                else -> {
                    val detail = result.stderr.ifBlank { "exit code ${result.exitCode}" }
                    throw IOException(detail)
                }
            }
        }
    }

    fun restartPackage(packageName: String): Result<Unit> {
        if (!PACKAGE_NAME.matches(packageName)) {
            return Result.failure(IOException("Tên gói không hợp lệ"))
        }
        return runSuCommand("am force-stop $packageName").mapCatching { result ->
            if (result.exitCode != 0) {
                val detail = result.stderr.ifBlank { "exit code ${result.exitCode}" }
                throw IOException(detail)
            }
        }
    }

    private data class CommandResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    )

    private fun runSuCommand(command: String): Result<CommandResult> =
        runCatching {
            val result = RootShell.run(command, 15_000L)
            CommandResult(
                exitCode = result.code,
                stdout = result.out.trim(),
                stderr = result.err.trim(),
            )
        }
}
