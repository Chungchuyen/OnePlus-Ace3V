package com.quicktoolbox.kt.guard

import com.quicktoolbox.kt.guard.data.LogLevel
import com.quicktoolbox.kt.guard.data.LogLine
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.ota.query.BetaFeedClient
import com.quicktoolbox.kt.guard.ota.query.OtaQueryClient
import com.quicktoolbox.kt.guard.ota.query.OtaUpdate
import com.quicktoolbox.kt.guard.ota.query.OtaUtils
import com.quicktoolbox.kt.guard.data.VabState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootUtilsTest {

    @Test
    fun `partition name validation rejects shell injection`() {
        assertTrue(RootUtils.isValidPartitionName("init_boot"))
        assertTrue(RootUtils.isValidPartitionName("vendor_boot"))
        assertTrue(RootUtils.isValidPartitionName("abl"))
        assertTrue(RootUtils.isValidPartitionName("vbmeta_system"))

        assertFalse(RootUtils.isValidPartitionName(""))
        assertFalse(RootUtils.isValidPartitionName("init_boot; rm -rf /"))
        assertFalse(RootUtils.isValidPartitionName("../abl"))
        assertFalse(RootUtils.isValidPartitionName("abl$(reboot)"))
        assertFalse(RootUtils.isValidPartitionName("boot a"))
    }

    @Test
    fun `slot suffix validation and inactive slot calculation`() {
        assertTrue(RootUtils.isValidSlotSuffix("_a"))
        assertTrue(RootUtils.isValidSlotSuffix("_b"))
        assertTrue(RootUtils.isValidSlotSuffix(""))
        assertFalse(RootUtils.isValidSlotSuffix("_c"))
        assertFalse(RootUtils.isValidSlotSuffix(";reboot"))

        assertEquals("_b", RootUtils.computeInactiveSlot("_a"))
        assertEquals("_a", RootUtils.computeInactiveSlot("_b"))
        assertEquals("", RootUtils.computeInactiveSlot(""))
        assertEquals("", RootUtils.computeInactiveSlot("invalid"))
    }

    @Test
    fun `android sparse image magic header detection`() {
        val sparseHeader = byteArrayOf(0x3A, 0xFF.toByte(), 0x26, 0xED.toByte())
        val rawAndroidBootHeader = "ANDR".toByteArray()
        val elfHeader = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte())

        assertTrue(RootUtils.isAndroidSparseImage(sparseHeader))
        assertFalse(RootUtils.isAndroidSparseImage(rawAndroidBootHeader))
        assertFalse(RootUtils.isAndroidSparseImage(elfHeader))
        assertFalse(RootUtils.isAndroidSparseImage(byteArrayOf(0x3A, 0xFF.toByte())))
    }

    @Test
    fun `vab status parsing covers idle, ota pending, and merging`() {
        val merging = RootUtils.parseVabStatus("Update state: merging\n", "true", "")
        assertEquals(VabState.MERGING, merging.state)

        val pending = RootUtils.parseVabStatus("Update state: unverified\n", "true", "")
        assertEquals(VabState.OTA_PENDING_REBOOT, pending.state)

        val idle = RootUtils.parseVabStatus("Update state: none\n", "true", "")
        assertEquals(VabState.IDLE, idle.state)

        val fallbackVab = RootUtils.parseVabStatus("", "true", "")
        assertEquals(VabState.IDLE, fallbackVab.state)
    }

    @Test
    fun `root method detection identifies Magisk, KernelSU, and APatch cleanly`() {
        assertEquals("Magisk" to "v27.0", RootUtils.parseRootMethodParts("27.0:MAGISKSU"))
        assertEquals("KernelSU" to "v3.4.2", RootUtils.parseRootMethodParts("3.4.2:KernelSU"))
        assertEquals("APatch" to "v10888", RootUtils.parseRootMethodParts("10888:APatch"))
    }

    @Test
    fun `sdcard backup directory builds expected versioned path`() {
        val dir = RootUtils.buildSdcardBackupDir(
            osDisplayId = "CPH2573_17.0.0.100(EX01)",
            timestamp = "2026-12-03_00-25-10"
        )
        assertEquals(
            "/sdcard/OnePlus Guard/Backup/CPH2573_17.0.0.100(EX01) - 2026-12-03_00-25-10",
            dir
        )
    }

    @Test
    fun `sha256 middle ellipsis formats 8 start and 8 end chars`() {
        val full = "87b5d96bad7333b7080e060b2e89c6e00941c3e84795be4c3dc8a07ea9612d31"
        assertEquals("87b5d96b...a9612d31", RootUtils.formatShaMiddleEllipsis(full))
    }

    @Test
    fun `chipset resolver maps Qualcomm SM8650 to Snapdragon 8 Gen 3`() {
        assertEquals("Snapdragon 8 Gen 3", RootUtils.resolveChipsetName("SM8650", "pineapple"))
        assertEquals("Snapdragon 8 Elite", RootUtils.resolveChipsetName("SM8750", "sun"))
    }

    @Test
    fun `diagnoseFlashError detects EPERM Operation not permitted`() {
        val logs = listOf(
            LogLine("07:44:45", "dd: /dev/block/by-name/init_boot_a: write error: Operation not permitted", LogLevel.ERROR)
        )
        val vi = RootUtils.diagnoseFlashError(logs, isVi = true)
        val en = RootUtils.diagnoseFlashError(logs, isVi = false)
        assertTrue(vi.title.contains("EPERM"))
        assertTrue(vi.suggestion.contains("KernelSU"))
        assertTrue(en.title.contains("EPERM"))
    }

    @Test
    fun `diagnoseFlashError detects sparse image and sha256 mismatch`() {
        val sparseLogs = listOf(
            LogLine("07:44:45", "LỖI AN TOÀN: Phát hiện Android Sparse Image (0x3AFF26ED).", LogLevel.ERROR)
        )
        val shaLogs = listOf(
            LogLine("07:44:45", "LỖI XÁC MINH: SHA-256 không khớp!", LogLevel.ERROR)
        )
        assertTrue(RootUtils.diagnoseFlashError(sparseLogs, isVi = true).title.contains("Sparse"))
        assertTrue(RootUtils.diagnoseFlashError(shaLogs, isVi = true).title.contains("SHA-256"))
    }

    @Test
    fun `OtaUtils includes K and L generation letters for Android 17`() {
        assertTrue("K" in OtaUtils.GENERATION_LETTERS)
        assertTrue("L" in OtaUtils.GENERATION_LETTERS)
    }

    @Test
    fun `BetaFeedClient matches model and region and deduplicates updates`() {
        assertTrue(BetaFeedClient.matchesModelAndRegion("CPH2573", "IN", "CPH2573IN", "IN"))
        assertTrue(BetaFeedClient.matchesModelAndRegion("CPH2581", "ALL", "CPH2581EEA", "EU"))
        assertFalse(BetaFeedClient.matchesModelAndRegion("PJD110", "CN", "CPH2573IN", "IN"))
        assertFalse(BetaFeedClient.matchesModelAndRegion("CPH2581", "EU", "CPH2581", "GLO"))

        val betaUpdate = OtaUpdate(
            componentId = "community_beta",
            componentName = "my_manifest",
            componentVersion = "CPH2573_11.K.10_1010_202612011200",
            size = "7800000000",
            manualUrl = "https://example.com/op12_in_beta.zip",
            url = "https://example.com/op12_in_beta.zip",
            md5 = "abc123",
            versionName = "CPH2573_17.0.0.200(EX01)",
            realAndroidVersion = "17",
            realOsVersion = "ColorOS 17.0",
            securityPatch = "2026-12-01",
            panelUrl = null,
            fileName = "CPH2573_11.K.10_1010_202612011200.zip",
            downloadUrl = "https://example.com/op12_in_beta.zip",
            realOtaVersion = "CPH2573_11.K.10_1010_202612011200",
            status = "Open Beta",
            sourceTag = "Community Beta"
        )
        val deduped = OtaQueryClient.mergeAndDeduplicate(listOf(betaUpdate, betaUpdate.copy(sourceTag = "OPPO Beta / RC")))
        assertEquals(1, deduped.size)
        assertEquals("Community Beta", deduped.first().sourceTag)
    }

}

