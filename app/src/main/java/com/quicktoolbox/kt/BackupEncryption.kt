package com.quicktoolbox.kt

import android.content.Context
import android.os.StatFs
import java.io.File

/**
 * Luồng mã hoá/giải mã backup AppBackup + RootBackup bằng mật khẩu.
 *
 * File backup nằm ở /sdcard/Backup/... do script root tạo; app không có
 * quyền bộ nhớ nên không đọc/ghi trực tiếp được. Mọi bước chép qua lại
 * đều qua tb.sh bằng root với tên file/thư mục staging được kiểm tra
 * chặt trong script, còn mã hoá/giải mã (PBKDF2/AES-GCM, [BackupCrypto])
 * chạy trong tiến trình app trên bản staging ở filesDir riêng.
 *
 * Nguyên tắc không mất dữ liệu + không để bản trần trái ý người dùng:
 * - Mã hoá: chỉ xoá bản chưa mã hoá SAU KHI file .enc đã nằm ở thư mục
 *   backup và đã verify giải mã toàn bộ bằng đúng mật khẩu. Người dùng
 *   đã chọn đặt mật khẩu nên mã hoá lỗi ở bất kỳ bước nào cũng XOÁ bản
 *   trần vừa tạo và báo rõ đã xoá (không âm thầm để lại bản không mã
 *   hoá); không xoá được thì cảnh báo xoá tay ngay.
 * - Giải mã để khôi phục: xác thực mật khẩu trên staging trước; sai mật
 *   khẩu thì dừng, không chạm dữ liệu hiện tại, không tạo bản trần nào
 *   ở thư mục backup. Bản trần tạm chỉ tồn tại trong lúc khôi phục rồi
 *   bị xoá (kể cả khi khôi phục lỗi), bản .enc giữ nguyên.
 * - Backup cũ chưa mã hoá không đi qua luồng này, khôi phục như cũ.
 * - Backup tự động sau khởi động (RootBackup) chạy bằng script root khi
 *   chưa có mật khẩu nên vẫn chưa mã hoá; chỉ backup thủ công trong app
 *   mới mã hoá được. Giao diện phải nói rõ điều này.
 *
 * Mọi hàm ở đây chạy đồng bộ, gọi từ luồng nền (Dispatchers.IO).
 * Trả về null khi thành công, hoặc thông báo lỗi tiếng Việt.
 */
object BackupEncryption {

    private val RE_ROOT_PLAIN =
        Regex("^\\d{4}-\\d{2}-\\d{2}_\\d{6}\\.tar\\.gz$")
    private val RE_ROOT_ENC =
        Regex("^\\d{4}-\\d{2}-\\d{2}_\\d{6}\\.tar\\.gz\\.enc$")
    private val RE_PKG = Regex("^[A-Za-z0-9._]+$")
    private val RE_TS = Regex("^\\d{8}_\\d{6}$")

    private fun tb(args: String): RootShell.Result {
        ScriptInstaller.awaitReady()
        return RootShell.run(ScriptInstaller.sh("tb.sh", args), 30 * 60_000L)
    }

    private fun stagingDir(ctx: Context): File =
        File(ctx.applicationContext.filesDir, "backup-enc").apply { mkdirs() }

    private fun stagingFile(ctx: Context, tag: String): File =
        File(stagingDir(ctx), "$tag-${System.nanoTime()}.bin")

    private fun freeBytes(dir: File): Long = try {
        StatFs(dir.absolutePath).availableBytes
    } catch (_: Exception) {
        Long.MAX_VALUE
    }

    private fun errOf(r: RootShell.Result, fallback: String): String {
        val text = (r.out + "\n" + r.err).trim()
        val line = text.lineSequence().lastOrNull { it.isNotBlank() }?.trim()
        return line?.removePrefix("ERR: ")?.takeIf { it.isNotBlank() } ?: fallback
    }

    /** Xoá bản trần RootBackup sau mã hoá lỗi; trả hậu tố thông báo. */
    private fun deletePlainRootBackup(plainName: String): String {
        val r = tb("bk rm-plain $plainName")
        return if (r.code == 0) {
            " Bản chưa mã hoá đã bị xoá để không để lại bản trần trái ý đặt mật khẩu — hãy backup lại."
        } else {
            " CHƯA xoá được bản chưa mã hoá $plainName (${errOf(r, "lỗi root")}) — hãy xoá tay ngay."
        }
    }

    /** Xoá snapshot trần AppBackup sau mã hoá lỗi; trả hậu tố thông báo. */
    private fun deletePlainAppSnapshot(pkg: String, ts: String): String {
        val r = tb("ab enc-rm-plain $pkg $ts")
        return if (r.code == 0) {
            " Bản sao lưu chưa mã hoá đã bị xoá để không để lại bản trần trái ý đặt mật khẩu — hãy sao lưu lại."
        } else {
            " CHƯA xoá được bản sao lưu chưa mã hoá $pkg ($ts) (${errOf(r, "lỗi root")}) — hãy xoá tay ngay."
        }
    }

    // ---------- RootBackup (module root): <stamp>.tar.gz <-> .tar.gz.enc ----------

    /**
     * Mã hoá bản RootBackup trần [plainName] vừa tạo. Thành công: thư mục
     * backup chỉ còn <plainName>.enc. Thất bại: bản trần bị xoá (người
     * dùng đã chọn mật khẩu, không để lại bản không mã hoá).
     */
    fun encryptRootBackup(ctx: Context, plainName: String, password: CharArray): String? {
        if (!RE_ROOT_PLAIN.matches(plainName)) return "Tên bản backup không hợp lệ: $plainName"
        val encName = "$plainName.enc"
        val plainStage = stagingFile(ctx, "root-plain")
        val encStage = stagingFile(ctx, "root-enc")
        try {
            var r = tb("bk enc-stage-in $plainName ${plainStage.absolutePath}")
            if (r.code != 0 || !plainStage.isFile) {
                return "Không chép được bản backup vào vùng mã hoá: ${errOf(r, "lỗi root")}." +
                    deletePlainRootBackup(plainName)
            }
            if (freeBytes(stagingDir(ctx)) < plainStage.length()) {
                return "Không đủ dung lượng trống để mã hoá (cần thêm khoảng " +
                    "${plainStage.length() / (1024 * 1024)} MB)." +
                    deletePlainRootBackup(plainName)
            }
            BackupCrypto.encrypt(plainStage, encStage, password)
            // Verify toàn bộ bằng đúng mật khẩu trước khi đặt vào thư mục
            // backup và xoá bản trần.
            BackupCrypto.verify(encStage, password)
            r = tb("bk enc-stage-out ${encStage.absolutePath} $encName")
            if (r.code != 0) {
                return "Không đặt được file mã hoá vào thư mục backup: ${errOf(r, "lỗi root")}." +
                    deletePlainRootBackup(plainName)
            }
            r = tb("bk enc-rm-plain $plainName")
            if (r.code != 0) {
                return "Đã tạo bản mã hoá $encName nhưng chưa xoá được bản chưa mã hoá " +
                    "$plainName (${errOf(r, "lỗi root")}) — hãy xoá tay bản trần đó."
            }
            return null
        } catch (e: Exception) {
            return "Mã hoá thất bại: ${e.message}." + deletePlainRootBackup(plainName)
        } finally {
            plainStage.delete()
            encStage.delete()
        }
    }

    /**
     * Giải mã bản RootBackup [encName] thành bản trần cùng tên (không
     * .enc) trong thư mục backup để restore.sh dùng. Sai mật khẩu: không
     * tạo bản trần nào. Người gọi PHẢI gọi [removeDecryptedRootBackup]
     * sau khi khôi phục xong/lỗi.
     */
    fun decryptRootBackup(ctx: Context, encName: String, password: CharArray): String? {
        if (!RE_ROOT_ENC.matches(encName)) return "Tên bản backup mã hoá không hợp lệ: $encName"
        val plainName = encName.removeSuffix(".enc")
        val encStage = stagingFile(ctx, "root-enc")
        val plainStage = stagingFile(ctx, "root-plain")
        try {
            var r = tb("bk enc-stage-in $encName ${encStage.absolutePath}")
            if (r.code != 0 || !encStage.isFile) {
                return "Không đọc được bản backup mã hoá: ${errOf(r, "lỗi root")}"
            }
            if (freeBytes(stagingDir(ctx)) < encStage.length()) {
                return "Không đủ dung lượng trống để giải mã. Dữ liệu hiện tại không bị chạm tới."
            }
            try {
                BackupCrypto.decrypt(encStage, plainStage, password)
            } catch (e: BackupCrypto.WrongPasswordException) {
                return "Sai mật khẩu — chưa khôi phục gì, dữ liệu hiện tại giữ nguyên."
            }
            r = tb("bk enc-stage-out ${plainStage.absolutePath} $plainName")
            if (r.code != 0) {
                return "Không đặt được bản đã giải mã vào thư mục backup: ${errOf(r, "lỗi root")}"
            }
            return null
        } catch (e: Exception) {
            return "Giải mã thất bại: ${e.message}. Dữ liệu hiện tại không bị chạm tới."
        } finally {
            encStage.delete()
            plainStage.delete()
        }
    }

    /** Xoá bản trần tạm do [decryptRootBackup] tạo (script chỉ xoá khi bản .enc còn tồn tại). */
    fun removeDecryptedRootBackup(plainName: String): String? {
        if (!RE_ROOT_PLAIN.matches(plainName)) return "Tên bản backup không hợp lệ: $plainName"
        val r = tb("bk enc-rm-plain $plainName")
        return if (r.code == 0) null else errOf(r, "Không xoá được bản trần tạm")
    }

    // ---------- AppBackup (ứng dụng): <pkg>/<ts>/ <-> <pkg>/<ts>.enc + <ts>.meta ----------

    /**
     * Mã hoá snapshot AppBackup [pkg]/[ts] vừa tạo: script gói snapshot
     * thành tar.gz ở staging, app mã hoá + verify, script đặt .enc +
     * .meta (thông tin liệt kê: mode/phiên bản/dung lượng từng phần,
     * không chứa dữ liệu app) rồi mới xoá thư mục snapshot trần.
     */
    fun encryptAppSnapshot(ctx: Context, pkg: String, ts: String, password: CharArray): String? {
        if (!RE_PKG.matches(pkg) || !RE_TS.matches(ts)) return "Tên bản sao lưu không hợp lệ"
        val plainStage = stagingFile(ctx, "app-plain")
        val encStage = stagingFile(ctx, "app-enc")
        try {
            var r = tb("ab enc-pack $pkg $ts ${plainStage.absolutePath}")
            if (r.code != 0 || !plainStage.isFile) {
                return "Không gói được bản sao lưu để mã hoá: ${errOf(r, "lỗi root")}." +
                    deletePlainAppSnapshot(pkg, ts)
            }
            if (freeBytes(stagingDir(ctx)) < plainStage.length()) {
                return "Không đủ dung lượng trống để mã hoá." +
                    deletePlainAppSnapshot(pkg, ts)
            }
            BackupCrypto.encrypt(plainStage, encStage, password)
            BackupCrypto.verify(encStage, password)
            r = tb("ab enc-commit $pkg $ts ${encStage.absolutePath}")
            if (r.code != 0) {
                return "Không đặt được bản mã hoá vào thư mục sao lưu: ${errOf(r, "lỗi root")}." +
                    deletePlainAppSnapshot(pkg, ts)
            }
            return null
        } catch (e: Exception) {
            return "Mã hoá thất bại: ${e.message}." + deletePlainAppSnapshot(pkg, ts)
        } finally {
            plainStage.delete()
            encStage.delete()
        }
    }

    /**
     * Giải mã snapshot [pkg]/[ts].enc thành thư mục snapshot trần để
     * `ab restore` dùng. Sai mật khẩu: không tạo thư mục trần nào, dữ
     * liệu app hiện tại không bị chạm tới. Người gọi PHẢI gọi
     * [removeDecryptedAppSnapshot] sau khi khôi phục xong/lỗi.
     */
    fun decryptAppSnapshot(ctx: Context, pkg: String, ts: String, password: CharArray): String? {
        if (!RE_PKG.matches(pkg) || !RE_TS.matches(ts)) return "Tên bản sao lưu không hợp lệ"
        val encStage = stagingFile(ctx, "app-enc")
        val plainStage = stagingFile(ctx, "app-plain")
        try {
            var r = tb("ab enc-stage-in $pkg $ts ${encStage.absolutePath}")
            if (r.code != 0 || !encStage.isFile) {
                return "Không đọc được bản sao lưu mã hoá: ${errOf(r, "lỗi root")}"
            }
            if (freeBytes(stagingDir(ctx)) < encStage.length()) {
                return "Không đủ dung lượng trống để giải mã. Dữ liệu hiện tại không bị chạm tới."
            }
            try {
                BackupCrypto.decrypt(encStage, plainStage, password)
            } catch (e: BackupCrypto.WrongPasswordException) {
                return "Sai mật khẩu — chưa khôi phục gì, dữ liệu hiện tại giữ nguyên."
            }
            r = tb("ab enc-unpack $pkg $ts ${plainStage.absolutePath}")
            if (r.code != 0) {
                return "Không giải nén được bản đã giải mã: ${errOf(r, "lỗi root")}"
            }
            return null
        } catch (e: Exception) {
            return "Giải mã thất bại: ${e.message}. Dữ liệu hiện tại không bị chạm tới."
        } finally {
            encStage.delete()
            plainStage.delete()
        }
    }

    /** Xoá thư mục snapshot trần tạm (script chỉ xoá khi bản .enc còn tồn tại). */
    fun removeDecryptedAppSnapshot(pkg: String, ts: String): String? {
        if (!RE_PKG.matches(pkg) || !RE_TS.matches(ts)) return "Tên bản sao lưu không hợp lệ"
        val r = tb("ab enc-clean $pkg $ts")
        return if (r.code == 0) null else errOf(r, "Không xoá được bản trần tạm")
    }
}
