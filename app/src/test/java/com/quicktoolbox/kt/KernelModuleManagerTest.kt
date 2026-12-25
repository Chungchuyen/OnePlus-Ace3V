package com.quicktoolbox.kt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelModuleManagerTest {

    private fun info(
        id: String = "coogle_companion",
        installed: Boolean = true,
        versionCode: Int? = BuildConfig.VERSION_CODE,
        pendingRemoval: Boolean = false,
        payloadRevision: Int? = BuildConfig.COMPANION_REVISION,
    ) = KernelModuleManager.ModuleInfo(
        id = id,
        title = id,
        installed = installed,
        version = "v${BuildConfig.VERSION_NAME}",
        versionCode = versionCode,
        pendingReboot = false,
        pendingRemoval = pendingRemoval,
        payloadRevision = payloadRevision,
    )

    @Test
    fun `current module does not need update`() {
        assertFalse(info().needsUpdate)
        assertFalse(info(id = "reminminguard_zygisk", payloadRevision = null).needsUpdate)
    }

    @Test
    fun `older or unknown versionCode needs update`() {
        assertTrue(info(versionCode = BuildConfig.VERSION_CODE - 1).needsUpdate)
        assertTrue(info(versionCode = null).needsUpdate)
    }

    @Test
    fun `coogle payload older than required needs update even with app versionCode`() {
        // Bản cài cũ mang versionCode theo app nhưng payload thật cũ
        // (build ngoài CI) không được coi là đã đúng bản.
        assertTrue(
            info(payloadRevision = BuildConfig.COMPANION_REVISION - 1).needsUpdate,
        )
        assertTrue(info(payloadRevision = null).needsUpdate)
    }

    @Test
    fun `not installed or pending removal never needs update`() {
        assertFalse(info(installed = false, versionCode = null).needsUpdate)
        assertFalse(
            info(versionCode = 1, pendingRemoval = true).needsUpdate,
        )
    }
}
