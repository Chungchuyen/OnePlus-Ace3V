package io.github.zopulus.coogle

import com.quicktoolbox.kt.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionInstallerTest {

    @Test
    fun `payloadRevisionOf parses module prop`() {
        assertEquals(13, CompanionInstaller.payloadRevisionOf("id=x\npayloadRevision=13\n"))
        assertEquals(5, CompanionInstaller.payloadRevisionOf("payloadRevision= 5 "))
        assertEquals(-1, CompanionInstaller.payloadRevisionOf("id=x\n"))
        assertEquals(-1, CompanionInstaller.payloadRevisionOf("payloadRevision=abc"))
        assertEquals(-1, CompanionInstaller.payloadRevisionOf(null))
    }

    @Test
    fun `current payload is stamped with app version`() {
        val prop = CompanionInstaller.renamedModuleProp(
            "id=coogle_companion\nname=Cu\nversion=v1.0.0\nversionCode=1\n" +
                "payloadRevision=${BuildConfig.COMPANION_REVISION}\n",
        )
        assertTrue(prop.contains("name=OnePlus Ace3V - Coogle Companion"))
        assertTrue(prop.contains("version=v${BuildConfig.VERSION_NAME}"))
        assertTrue(prop.contains("versionCode=${BuildConfig.VERSION_CODE}"))
        assertTrue(prop.contains("payloadRevision=${BuildConfig.COMPANION_REVISION}"))
    }

    @Test
    fun `old payload keeps its real version instead of app version`() {
        val prop = CompanionInstaller.renamedModuleProp(
            "id=coogle_companion\nname=Cu\nversion=v1.5.0\nversionCode=7\n" +
                "payloadRevision=${BuildConfig.COMPANION_REVISION - 1}\n",
        )
        assertTrue(prop.contains("name=OnePlus Ace3V - Coogle Companion"))
        assertTrue(prop.contains("version=v1.5.0"))
        assertTrue(prop.contains("versionCode=7"))
        assertFalse(prop.contains("versionCode=${BuildConfig.VERSION_CODE}"))
    }

    @Test
    fun `payload without revision is not stamped as current`() {
        val prop = CompanionInstaller.renamedModuleProp(
            "id=coogle_companion\nversion=v1.5.0\nversionCode=7\n",
        )
        assertTrue(prop.contains("versionCode=7"))
        assertFalse(prop.contains("versionCode=${BuildConfig.VERSION_CODE}"))
    }
}
