package io.github.andrealtb.coloroslyrics.provider.universal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phần thuần sẵn có của Fluid Cloud (không sửa file Fluid để tách logic):
 * chính sách dùng cache và khớp phiên bản bài hát theo album/thời lượng.
 */
class UniversalCacheSourcePolicyTest {

    @Test
    fun `network cache is usable, player cache is not in network mode`() {
        assertTrue(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"network"}""",
                directMode = false,
            ),
        )
        assertFalse(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"player"}""",
                directMode = false,
            ),
        )
        assertTrue(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"player"}""",
                directMode = true,
            ),
        )
        assertFalse(UniversalCacheSourcePolicy.canUse("khong-phai-json", false))
    }

    @Test
    fun `external cache needs known source and lyrics`() {
        assertTrue(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"external","source":"external/lyricon"}""",
                directMode = false,
            ),
        )
        assertFalse(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"external","source":"external/lyricon","noLyric":true}""",
                directMode = false,
            ),
        )
        assertFalse(
            UniversalCacheSourcePolicy.canUse(
                """{"colorLyricCacheKind":"external","source":"external/la"}""",
                directMode = false,
            ),
        )
    }

    @Test
    fun `cached track version matches album and duration within one second`() {
        assertTrue(CachedTrackVersion.matches("Album", 200_000L, "album", 200_900L))
        assertFalse(CachedTrackVersion.matches("Album", 200_000L, "Album", 202_000L))
        assertFalse(CachedTrackVersion.matches("Album A", 200_000L, "Album B", 200_000L))
        assertFalse(CachedTrackVersion.matches("Album", null, "Album", 200_000L))
        assertFalse(CachedTrackVersion.matches("Album", 200_000L, "Album", 0L))
    }

    @Test
    fun `cached track key is length prefixed`() {
        assertEquals("5:album|200000", CachedTrackVersion.key(" Album ", 200_000L))
        assertEquals("0:|0", CachedTrackVersion.key(null, null))
    }
}
