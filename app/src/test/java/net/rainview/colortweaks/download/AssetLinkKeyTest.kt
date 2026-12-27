package net.rainview.colortweaks.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AssetLinkKeyTest {

    @Test
    fun `version token does not change the key`() {
        assertEquals(
            assetLinkKey("OnePlusAce3V-v1.4.6.apk"),
            assetLinkKey("OnePlusAce3V-v1.4.7.apk"),
        )
    }

    @Test
    fun `different files in one release keep different keys`() {
        assertNotEquals(
            assetLinkKey("OnePlusAce3V-v1.4.7.apk"),
            assetLinkKey("OnePlusAce3V-VideoEngine-v1.4.7.apk"),
        )
        assertNotEquals(
            assetLinkKey("app-arm64-v8a-release.apk"),
            assetLinkKey("app-universal-release.apk"),
        )
    }
}
