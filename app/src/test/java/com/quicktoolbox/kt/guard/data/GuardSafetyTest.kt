package com.quicktoolbox.kt.guard.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardSafetyTest {

    @Test
    fun `manual flash denylist also blocks slotted variants`() {
        listOf("persist", "modemst1", "modemst2", "fsg", "fsc", "secdata",
            "frp", "misc", "metadata", "userdata", "super", "cache",
            "devinfo", "oplusreserve1", "oplusreserve2", "opporeserve", "reserve"
        ).forEach { name ->
            assertTrue("$name must be denied", GuardSafety.isDeniedManualPartition(name))
            assertTrue("${name}_a must be denied", GuardSafety.isDeniedManualPartition("${name}_a"))
            assertTrue("${name}_b must be denied", GuardSafety.isDeniedManualPartition("${name}_b"))
        }
        assertFalse(GuardSafety.isDeniedManualPartition("boot"))
        assertFalse(GuardSafety.isDeniedManualPartition("init_boot"))
    }

    @Test
    fun `firmware chain and anti rollback partitions are classified`() {
        assertTrue(GuardSafety.isFirmwareChainPartition("xbl_a"))
        assertTrue(GuardSafety.isFirmwareChainPartition("abl_b"))
        assertTrue(GuardSafety.isFirmwareChainPartition("modem"))
        assertFalse(GuardSafety.isFirmwareChainPartition("boot"))
        assertTrue(GuardSafety.isArbPartition("xbl_config_b"))
        assertFalse(GuardSafety.isArbPartition("vendor_boot"))
    }

    @Test
    fun `safe child file rejects traversal and nested paths`() {
        val dir = Files.createTempDirectory("guard-safe-child").toFile()
        try {
            assertEquals(File(dir, "boot.img").canonicalFile,
                GuardSafety.safeChildFile(dir, "boot.img"))
            assertNull(GuardSafety.safeChildFile(dir, "../boot.img"))
            assertNull(GuardSafety.safeChildFile(dir, "nested/boot.img"))
            assertNull(GuardSafety.safeChildFile(dir, "nested\\\\boot.img"))
            assertNull(GuardSafety.safeChildFile(dir, "."))
            assertNull(GuardSafety.safeChildFile(dir, ".."))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `partition image magic accepts known headers and rejects mismatches`() {
        val dir = Files.createTempDirectory("guard-image-magic").toFile()
        try {
            fun image(name: String, header: ByteArray): File =
                File(dir, name).apply {
                    writeBytes(header + ByteArray(4096 - header.size))
                }

            assertNull(GuardSafety.imageMagicError(
                "boot", image("boot.img", "ANDROID!".toByteArray(Charsets.US_ASCII))))
            assertNotNull(GuardSafety.imageMagicError(
                "boot", image("wrong-boot.img", "NOTBOOT!".toByteArray(Charsets.US_ASCII))))
            assertNull(GuardSafety.imageMagicError(
                "vendor_boot", image("vendor_boot.img", "VNDRBOOT".toByteArray(Charsets.US_ASCII))))
            assertNull(GuardSafety.imageMagicError(
                "vbmeta", image("vbmeta.img", "AVB0".toByteArray(Charsets.US_ASCII))))
            assertNull(GuardSafety.imageMagicError(
                "abl", image("abl.img", byteArrayOf(0x7f, 0x45, 0x4c, 0x46))))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `file name matching is case insensitive and supports slot suffixes`() {
        assertTrue(GuardSafety.fileNameMatchesPartition("INIT_BOOT_A.img", "init_boot"))
        assertTrue(GuardSafety.fileNameMatchesPartition("vendor_boot.img", "vendor_boot"))
        assertFalse(GuardSafety.fileNameMatchesPartition("abl.img", "boot"))
        assertFalse(GuardSafety.fileNameMatchesPartition("boot.img", "vendor_boot"))
    }
}
