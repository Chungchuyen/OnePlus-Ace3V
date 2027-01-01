package com.quicktoolbox.kt

import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private fun tempDir(): File = Files.createTempDirectory("backup-crypto-test").toFile()

    // Số vòng thấp nhất được phép + chunk nhỏ nhất để test nhanh mà vẫn
    // đi qua nhiều chunk.
    private fun encrypt(src: File, dest: File, password: String) =
        BackupCrypto.encrypt(src, dest, password.toCharArray(), iterations = 50_000, chunkBytes = 16 * 1024)

    @Test
    fun `roundtrip multi chunk and verify`() {
        val dir = tempDir()
        val plain = File(dir, "plain.tar.gz")
        val data = ByteArray(16 * 1024 * 2 + 123) { (it * 31 % 251).toByte() }
        plain.writeBytes(data)
        val enc = File(dir, "plain.tar.gz.enc")
        encrypt(plain, enc, "mat-khau-dung-123")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertEquals(data.size.toLong(), BackupCrypto.verify(enc, "mat-khau-dung-123".toCharArray()))
        val out = File(dir, "out.tar.gz")
        BackupCrypto.decrypt(enc, out, "mat-khau-dung-123".toCharArray())
        assertArrayEquals(data, out.readBytes())
    }

    @Test
    fun `empty file roundtrip`() {
        val dir = tempDir()
        val plain = File(dir, "empty.bin").apply { writeBytes(ByteArray(0)) }
        val enc = File(dir, "empty.bin.enc")
        encrypt(plain, enc, "mat-khau-123")
        val out = File(dir, "out.bin")
        BackupCrypto.decrypt(enc, out, "mat-khau-123".toCharArray())
        assertEquals(0L, out.length())
    }

    @Test
    fun `wrong password fails and leaves no output`() {
        val dir = tempDir()
        val plain = File(dir, "plain.bin").apply { writeBytes(ByteArray(1000) { 7 }) }
        val enc = File(dir, "plain.bin.enc")
        encrypt(plain, enc, "mat-khau-dung")
        val out = File(dir, "out.bin")
        try {
            BackupCrypto.decrypt(enc, out, "mat-khau-sai".toCharArray())
            fail("Sai mật khẩu phải ném WrongPasswordException")
        } catch (_: BackupCrypto.WrongPasswordException) {
            // đúng kỳ vọng
        }
        assertFalse(out.exists())
        assertTrue(dir.listFiles()!!.none { it.name.contains(".tmp-") })
    }

    @Test
    fun `tampered or truncated file is rejected`() {
        val dir = tempDir()
        val plain = File(dir, "plain.bin").apply { writeBytes(ByteArray(40_000) { (it % 97).toByte() }) }
        val enc = File(dir, "plain.bin.enc")
        encrypt(plain, enc, "mat-khau-123")
        val bytes = enc.readBytes()

        val tampered = File(dir, "tampered.enc")
        val copy = bytes.copyOf()
        copy[copy.size - 1] = (copy[copy.size - 1].toInt() xor 1).toByte()
        tampered.writeBytes(copy)
        try {
            BackupCrypto.verify(tampered, "mat-khau-123".toCharArray())
            fail("File bị sửa phải bị tag GCM phát hiện")
        } catch (_: IOException) {
            // đúng kỳ vọng
        }

        val truncated = File(dir, "truncated.enc")
        truncated.writeBytes(bytes.copyOf(bytes.size - 100))
        try {
            BackupCrypto.verify(truncated, "mat-khau-123".toCharArray())
            fail("File bị cắt ngắn phải bị phát hiện")
        } catch (_: IOException) {
            // đúng kỳ vọng
        }
    }

    @Test
    fun `malformed header and trailing bytes are rejected`() {
        val dir = tempDir()
        val plain = File(dir, "plain.bin").apply { writeBytes(ByteArray(1200) { it.toByte() }) }
        val enc = File(dir, "plain.bin.enc")
        encrypt(plain, enc, "mat-khau-123")
        val valid = enc.readBytes()

        val malformed = File(dir, "malformed.enc")
        malformed.writeBytes(valid.copyOf(12))
        try {
            BackupCrypto.verify(malformed, "mat-khau-123".toCharArray())
            fail("Header thiếu phải bị từ chối")
        } catch (_: IOException) {
            // expected
        }

        val trailing = File(dir, "trailing.enc")
        trailing.writeBytes(valid + byteArrayOf(1, 2, 3))
        try {
            BackupCrypto.verify(trailing, "mat-khau-123".toCharArray())
            fail("Dữ liệu thừa cuối file phải bị từ chối")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun `refuses to overwrite existing destination`() {
        val dir = tempDir()
        val plain = File(dir, "plain.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val enc = File(dir, "plain.bin.enc").apply { writeBytes(byteArrayOf(9)) }
        try {
            encrypt(plain, enc, "mat-khau-123")
            fail("Không được ghi đè file đích đã tồn tại")
        } catch (_: IOException) {
            // đúng kỳ vọng
        }
        assertArrayEquals(byteArrayOf(9), enc.readBytes())
    }
}
