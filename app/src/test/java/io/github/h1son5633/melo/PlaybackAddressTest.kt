package io.github.h1son5633.melo

import io.github.h1son5633.melo.data.model.PlaybackAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackAddressTest {
    @Test
    fun `null expiry never expires`() {
        val address = PlaybackAddress(url = "https://example.com/a.mp3", cacheIdentity = "t:1")
        assertTrue(address.isValid(Long.MAX_VALUE))
    }

    @Test
    fun `future expiry valid and past expiry invalid`() {
        val now = 1_000L
        val address = PlaybackAddress(
            url = "https://example.com/a.mp3",
            cacheIdentity = "t:1",
            expiresAtEpochMs = now + 1_000L,
        )
        assertTrue(address.isValid(now))
        assertFalse(address.isValid(now + 1_001L))
    }

    @Test
    fun `playable urls keep primary order and drop blanks`() {
        val address = PlaybackAddress(
            url = "https://example.com/primary.mp3",
            alternatives = listOf("https://example.com/alt.mp3", "   "),
            cacheIdentity = "t:1",
        )
        assertEquals(
            listOf("https://example.com/primary.mp3", "https://example.com/alt.mp3"),
            address.playableUrls(),
        )
        assertEquals("https://example.com/alt.mp3", address.urlAt(1))
    }
}
