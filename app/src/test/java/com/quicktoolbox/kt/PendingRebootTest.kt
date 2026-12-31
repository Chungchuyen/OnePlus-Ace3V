package com.quicktoolbox.kt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingRebootTest {
    @Test
    fun bootEpochIsWallMinusElapsed() {
        assertEquals(1_000_000L, PendingReboot.bootEpochMillis(1_600_000L, 600_000L))
    }

    @Test
    fun sameBootStaysPending() {
        val boot = 1_700_000_000_000L
        assertFalse(PendingReboot.isExpired(boot, boot))
        // Dong ho chinh gio lech vai phut trong cung lan boot van pending.
        assertFalse(PendingReboot.isExpired(boot, boot + 4 * 60 * 1000L))
    }

    @Test
    fun afterRebootExpires() {
        val boot = 1_700_000_000_000L
        val nextBoot = boot + 2 * 60 * 60 * 1000L
        assertTrue(PendingReboot.isExpired(boot, nextBoot))
    }

    @Test
    fun legacyWallTimestampExpiresAfterReboot() {
        // Gia tri cu la thoi diem nhap (dong ho tuong), reboot sau do.
        val importedAt = 1_700_000_000_000L
        assertTrue(PendingReboot.isExpired(importedAt, importedAt + 30 * 60 * 1000L))
        // Chua reboot: moc boot truoc thoi diem nhap nen con pending.
        assertFalse(PendingReboot.isExpired(importedAt, importedAt - 60 * 60 * 1000L))
    }
}
