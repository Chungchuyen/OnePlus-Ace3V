package com.quicktoolbox.kt

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.IOException
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.SecretKey

/**
 * Mã hoá file backup bằng mật khẩu người dùng tự đặt (Nguyễn chốt
 * 2026-12-28): khoá suy từ mật khẩu bằng PBKDF2-HMAC-SHA256 (KDF chuẩn
 * của JCE/Android), dữ liệu mã hoá AES-256-GCM theo từng chunk 1 MiB.
 * Salt + nonce + số vòng PBKDF2 + độ dài gốc nằm trong header của chính
 * file backup, nên reset máy/up ROM sạch vẫn khôi phục được chỉ bằng
 * mật khẩu — không phụ thuộc Android Keystore của máy cũ (khoá Keystore
 * mất khi xoá dữ liệu app/reset máy, đúng lúc cần backup nhất).
 *
 * Định dạng v1:
 *   magic "OPA3VENC" | version(1) | kdfId(1=PBKDF2-HMAC-SHA256)
 *   | iterations(int32 BE) | saltLen(1) salt | nonceLen(1) baseNonce
 *   | chunkSize(int32 BE) | plainLen(int64 BE)
 *   rồi từng chunk: cipherLen(int32 BE) | AES-GCM(chunk) kèm tag 16 byte.
 * Nonce mỗi chunk = baseNonce XOR chỉ số chunk vào 4 byte cuối (không
 * bao giờ trùng nonce dưới cùng một khoá); AAD = toàn bộ header + chỉ
 * số chunk, nên sửa header/cắt/xáo chunk đều bị tag GCM phát hiện.
 * plainLen trong header (được AAD bảo vệ) chặn cắt ngắn file.
 *
 * Sai mật khẩu bị phát hiện ngay ở chunk đầu (tag GCM) trước khi bất kỳ
 * dữ liệu hiện tại nào bị chạm tới: giải mã luôn ghi ra file tạm, chỉ
 * đổi tên thành file đích khi toàn bộ file đã xác thực xong; lỗi thì
 * xoá file tạm, file đích cũ (nếu có) không bị ghi đè — hàm này từ chối
 * ghi đè file đích đã tồn tại.
 */
object BackupCrypto {

    /** Sai mật khẩu hoặc file mã hoá đã bị sửa/hỏng (tag GCM không khớp). */
    class WrongPasswordException(message: String) : IOException(message)

    private val MAGIC = "OPA3VENC".toByteArray(Charsets.US_ASCII)
    private const val VERSION = 1
    private const val KDF_PBKDF2_SHA256 = 1
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256

    /** OWASP khuyến nghị cho PBKDF2-HMAC-SHA256. */
    const val DEFAULT_ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 50_000
    private const val MAX_ITERATIONS = 5_000_000
    private const val DEFAULT_CHUNK_BYTES = 1024 * 1024
    private const val MIN_CHUNK_BYTES = 16 * 1024
    private const val MAX_CHUNK_BYTES = 4 * 1024 * 1024

    /** File có phải backup mã hoá định dạng này không (chỉ đọc magic). */
    fun isEncrypted(file: File): Boolean {
        if (!file.isFile || file.length() < MAGIC.size + 2) return false
        return try {
            FileInputStream(file).use { input ->
                val head = ByteArray(MAGIC.size)
                var off = 0
                while (off < head.size) {
                    val read = input.read(head, off, head.size - off)
                    if (read <= 0) return false
                    off += read
                }
                head.contentEquals(MAGIC)
            }
        } catch (_: Exception) {
            false
        }
    }

    /** File cấu hình đã chọn (đọc thành byte) có phải bản mã hoá không. */
    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size + 2 &&
            bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    /**
     * Mã hoá [src] thành [dest] (dest chưa được tồn tại). Ghi file tạm
     * cùng thư mục rồi đổi tên khi xong; lỗi thì xoá tạm, src giữ nguyên.
     */
    fun encrypt(
        src: File,
        dest: File,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    ) {
        require(password.isNotEmpty()) { "Mật khẩu trống" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Số vòng PBKDF2 không hợp lệ" }
        require(chunkBytes in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) { "Kích thước chunk không hợp lệ" }
        if (!src.isFile) throw IOException("Không thấy file cần mã hoá: ${src.name}")
        if (dest.exists()) throw IOException("File đích đã tồn tại: ${dest.name}")

        val tmp = tempSibling(dest)
        try {
            BufferedInputStream(FileInputStream(src)).use { input ->
                DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                    encryptStream(input, out, src.length(), password, iterations, chunkBytes)
                }
            }
            syncFile(tmp)
            if (!tmp.renameTo(dest)) throw IOException("Không đổi tên được file mã hoá tạm")
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    /** Mã hoá byte trong bộ nhớ (JSON cấu hình), cùng định dạng file backup. */
    fun encryptBytes(
        plain: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    ): ByteArray {
        require(password.isNotEmpty()) { "Mật khẩu trống" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Số vòng PBKDF2 không hợp lệ" }
        require(chunkBytes in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) { "Kích thước chunk không hợp lệ" }
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            encryptStream(
                ByteArrayInputStream(plain), data, plain.size.toLong(),
                password, iterations, chunkBytes,
            )
        }
        return out.toByteArray()
    }

    /** Giải mã byte trong bộ nhớ; sai mật khẩu ném [WrongPasswordException]. */
    fun decryptBytes(cipher: ByteArray, password: CharArray): ByteArray {
        require(password.isNotEmpty()) { "Mật khẩu trống" }
        val out = ByteArrayOutputStream()
        decryptTo(ByteArrayInputStream(cipher), password, out)
        return out.toByteArray()
    }

    private fun encryptStream(
        input: InputStream,
        out: DataOutputStream,
        plainLen: Long,
        password: CharArray,
        iterations: Int,
        chunkBytes: Int,
    ) {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val baseNonce = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
        val header = buildHeader(iterations, salt, baseNonce, chunkBytes, plainLen)
        val key = deriveKey(password, salt, iterations)
        try {
            out.write(header)
            val buffer = ByteArray(chunkBytes)
            var index = 0L
            var remaining = plainLen
            // Dữ liệu rỗng vẫn ghi 1 chunk rỗng để sai mật khẩu bị
            // phát hiện ngay khi giải mã.
            do {
                val want = minOf(chunkBytes.toLong(), remaining).toInt()
                var filled = 0
                while (filled < want) {
                    val read = input.read(buffer, filled, want - filled)
                    if (read <= 0) throw IOException("Dữ liệu nguồn bị cắt ngắn khi mã hoá")
                    filled += read
                }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.ENCRYPT_MODE, key,
                    GCMParameterSpec(TAG_BITS, chunkNonce(baseNonce, index)),
                )
                cipher.updateAAD(aad(header, index))
                val sealed = cipher.doFinal(buffer, 0, filled)
                out.writeInt(sealed.size)
                out.write(sealed)
                remaining -= filled
                index++
            } while (remaining > 0)
            out.flush()
        } finally {
            wipeKey(key)
        }
    }

    /**
     * Giải mã [src] thành [dest] (dest chưa được tồn tại). Sai mật khẩu
     * ném [WrongPasswordException] và không để lại file đích/tạm nào.
     */
    fun decrypt(src: File, dest: File, password: CharArray) {
        require(password.isNotEmpty()) { "Mật khẩu trống" }
        if (!src.isFile) throw IOException("Không thấy file mã hoá: ${src.name}")
        if (dest.exists()) throw IOException("File đích đã tồn tại: ${dest.name}")
        val tmp = tempSibling(dest)
        try {
            FileOutputStream(tmp).use { out ->
                decryptTo(src, password, BufferedOutputStream(out))
            }
            syncFile(tmp)
            if (!tmp.renameTo(dest)) throw IOException("Không đổi tên được file giải mã tạm")
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    /**
     * Xác thực toàn bộ file mã hoá bằng mật khẩu mà không ghi plaintext
     * ra đĩa; trả về độ dài gốc. Dùng trước khi xoá bản chưa mã hoá.
     */
    fun verify(src: File, password: CharArray): Long {
        require(password.isNotEmpty()) { "Mật khẩu trống" }
        if (!src.isFile) throw IOException("Không thấy file mã hoá: ${src.name}")
        return decryptTo(src, password, CountingSink())
    }

    private class CountingSink : OutputStream() {
        var count = 0L
        override fun write(b: Int) { count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { count += len }
    }

    private fun decryptTo(src: File, password: CharArray, sink: OutputStream): Long =
        BufferedInputStream(FileInputStream(src)).use { decryptTo(it, password, sink) }

    private fun decryptTo(source: InputStream, password: CharArray, sink: OutputStream): Long {
        DataInputStream(source).use { input ->
            val header = readHeader(input)
            val key = deriveKey(password, header.salt, header.iterations)
            try {
                var index = 0L
                var written = 0L
                while (written < header.plainLen || (header.plainLen == 0L && index == 0L)) {
                    val cipherLen = try {
                        input.readInt()
                    } catch (_: EOFException) {
                        throw IOException("File mã hoá bị cắt ngắn")
                    }
                    val expectedPlain = minOf(
                        header.chunkBytes.toLong(), header.plainLen - written,
                    ).toInt()
                    if (cipherLen != expectedPlain + TAG_BITS / 8) {
                        throw IOException("File mã hoá hỏng (kích thước chunk không khớp)")
                    }
                    val sealed = ByteArray(cipherLen)
                    input.readFully(sealed)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.DECRYPT_MODE, key,
                        GCMParameterSpec(TAG_BITS, chunkNonce(header.baseNonce, index)),
                    )
                    cipher.updateAAD(aad(header.raw, index))
                    val plain = try {
                        cipher.doFinal(sealed)
                    } catch (_: AEADBadTagException) {
                        throw WrongPasswordException(
                            if (index == 0L) {
                                "Sai mật khẩu (hoặc file backup đã hỏng)"
                            } else {
                                "File backup mã hoá đã hỏng/bị sửa"
                            },
                        )
                    }
                    sink.write(plain)
                    written += plain.size
                    index++
                }
                if (input.read() != -1) throw IOException("File mã hoá có dữ liệu thừa ở cuối")
                sink.flush()
                return written
            } finally {
                wipeKey(key)
            }
        }
    }

    private class Header(
        val raw: ByteArray,
        val iterations: Int,
        val salt: ByteArray,
        val baseNonce: ByteArray,
        val chunkBytes: Int,
        val plainLen: Long,
    )

    private fun buildHeader(
        iterations: Int,
        salt: ByteArray,
        baseNonce: ByteArray,
        chunkBytes: Int,
        plainLen: Long,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.write(MAGIC)
            data.writeByte(VERSION)
            data.writeByte(KDF_PBKDF2_SHA256)
            data.writeInt(iterations)
            data.writeByte(salt.size)
            data.write(salt)
            data.writeByte(baseNonce.size)
            data.write(baseNonce)
            data.writeInt(chunkBytes)
            data.writeLong(plainLen)
        }
        return out.toByteArray()
    }

    private fun readHeader(input: DataInputStream): Header {
        val raw = java.io.ByteArrayOutputStream()
        fun take(bytes: ByteArray): ByteArray {
            input.readFully(bytes)
            raw.write(bytes)
            return bytes
        }
        fun takeInt(): Int {
            val value = input.readInt()
            raw.write(
                byteArrayOf(
                    (value ushr 24).toByte(), (value ushr 16).toByte(),
                    (value ushr 8).toByte(), value.toByte(),
                ),
            )
            return value
        }
        fun takeLong(): Long {
            val value = input.readLong()
            for (shift in 56 downTo 0 step 8) raw.write((value ushr shift).toInt())
            return value
        }
        try {
            val magic = take(ByteArray(MAGIC.size))
            if (!magic.contentEquals(MAGIC)) {
                throw IOException("Không phải file backup mã hoá của OnePlus Ace3V")
            }
            val version = input.readUnsignedByte().also { raw.write(it) }
            val kdf = input.readUnsignedByte().also { raw.write(it) }
            if (version != VERSION || kdf != KDF_PBKDF2_SHA256) {
                throw IOException("Định dạng backup mã hoá không hỗ trợ (v$version/kdf$kdf)")
            }
            val iterations = takeInt()
            if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
                throw IOException("Header backup mã hoá không hợp lệ (số vòng KDF)")
            }
            val saltLen = input.readUnsignedByte().also { raw.write(it) }
            if (saltLen !in 16..64) throw IOException("Header backup mã hoá không hợp lệ (salt)")
            val salt = take(ByteArray(saltLen))
            val nonceLen = input.readUnsignedByte().also { raw.write(it) }
            if (nonceLen != NONCE_BYTES) throw IOException("Header backup mã hoá không hợp lệ (nonce)")
            val baseNonce = take(ByteArray(nonceLen))
            val chunkBytes = takeInt()
            if (chunkBytes !in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) {
                throw IOException("Header backup mã hoá không hợp lệ (chunk)")
            }
            val plainLen = takeLong()
            if (plainLen < 0) throw IOException("Header backup mã hoá không hợp lệ (độ dài)")
            return Header(raw.toByteArray(), iterations, salt, baseNonce, chunkBytes, plainLen)
        } catch (e: EOFException) {
            throw IOException("File mã hoá bị cắt ngắn (thiếu header)")
        }
    }

    /**
     * Key bytes owned by this class can be wiped deterministically. JCE may
     * still make provider-internal copies while a Cipher is initialized.
     */
    private class WipeableAesKey(private val material: ByteArray) : SecretKey {
        @Volatile private var destroyed = false

        override fun getAlgorithm(): String = "AES"
        override fun getFormat(): String = "RAW"
        override fun getEncoded(): ByteArray = material.copyOf()

        fun wipe() {
            material.fill(0)
            destroyed = true
        }

        fun isWiped(): Boolean = destroyed
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): WipeableAesKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
                ?: throw IOException("Không suy được khoá từ mật khẩu")
            return try {
                WipeableAesKey(encoded.copyOf())
            } finally {
                encoded.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private fun chunkNonce(baseNonce: ByteArray, index: Long): ByteArray {
        val nonce = baseNonce.copyOf()
        var value = index
        for (i in nonce.size - 1 downTo nonce.size - 4) {
            nonce[i] = (nonce[i].toInt() xor (value and 0xFF).toInt()).toByte()
            value = value ushr 8
        }
        return nonce
    }

    private fun aad(header: ByteArray, index: Long): ByteArray {
        val out = ByteArray(header.size + 8)
        header.copyInto(out)
        var value = index
        for (i in out.size - 1 downTo header.size) {
            out[i] = (value and 0xFF).toByte()
            value = value ushr 8
        }
        return out
    }

    private fun tempSibling(dest: File): File {
        val parent = dest.absoluteFile.parentFile
            ?: throw IOException("File đích không có thư mục cha")
        if (!parent.exists()) parent.mkdirs()
        return File(parent, ".${dest.name}.tmp-${System.nanoTime()}")
    }

    private fun syncFile(file: File) {
        try {
            FileOutputStream(file, true).use { it.channel.force(true) }
        } catch (_: Exception) {
            // fsync là lớp bảo vệ thêm; rename vẫn nguyên tử trên cùng fs.
        }
    }

    private fun wipeKey(key: WipeableAesKey) {
        key.wipe()
    }
}
