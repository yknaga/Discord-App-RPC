package com.my.rpc.data.rpc

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedImageLinkTest {
    private val now = 1_766_000_000_000L

    @Test
    fun `fresh link is reused without uploading`() = runBlocking {
        val saved = SavedImageLink("mp:attachments/1/2/Temp.png", now - 60_000)
        var uploads = 0
        val result = SavedImageLinks.resolve(saved, now) {
            uploads++
            "mp:attachments/1/3/Temp.png"
        }
        assertEquals(saved.url, result)
        assertEquals(0, uploads)
    }

    @Test
    fun `link older than max age is re-uploaded`() = runBlocking {
        val saved = SavedImageLink(
            "mp:attachments/1/2/Temp.png",
            now - SavedImageLinks.MAX_AGE_MS,
        )
        assertFalse(SavedImageLinks.isFresh(saved, now))
        val result = SavedImageLinks.resolve(saved, now) {
            "mp:attachments/1/3/Temp.png"
        }
        assertEquals("mp:attachments/1/3/Temp.png", result)
    }

    @Test
    fun `failed re-upload falls back to the stale link`() = runBlocking {
        val saved = SavedImageLink(
            "mp:attachments/1/2/Temp.png",
            now - SavedImageLinks.MAX_AGE_MS - 1,
        )
        val result = SavedImageLinks.resolve(saved, now) { null }
        assertEquals(saved.url, result)
    }

    @Test
    fun `no saved link and failed upload resolves to null`() = runBlocking {
        assertNull(SavedImageLinks.resolve(null, now) { null })
    }

    @Test
    fun `play icon link stays fresh for a month`() {
        val saved = SavedImageLink(
            "mp:external/hash/https/play-lh.googleusercontent.com/abc",
            now - SavedImageLinks.MAX_AGE_MS - 1,
        )
        assertFalse(SavedImageLinks.isFresh(saved, now))
        assertTrue(
            SavedImageLinks.isFresh(saved, now, SavedImageLinks.PLAY_MAX_AGE_MS)
        )
    }

    @Test
    fun `legacy entries without timestamp decode as stale`() {
        val decoded = SavedImageLinks.decode(
            """{"com.example.app":"mp:attachments/1/2/Temp.png"}"""
        )
        val link = decoded.getValue("com.example.app")
        assertEquals("mp:attachments/1/2/Temp.png", link.url)
        assertEquals(0L, link.savedAt)
        assertFalse(SavedImageLinks.isFresh(link, now))
    }

    @Test
    fun `new format round-trips`() {
        val links = mapOf(
            "com.example.app" to SavedImageLink("mp:attachments/1/2/Temp.png", now),
        )
        assertEquals(links, SavedImageLinks.decode(SavedImageLinks.encode(links)))
    }

    @Test
    fun `invalid data decodes to empty`() {
        assertTrue(SavedImageLinks.decode("not json").isEmpty())
        assertTrue(SavedImageLinks.decode("{}").isEmpty())
    }

    @Test
    fun `prune drops legacy and long-unused entries but keeps stale fallback`() {
        val links = mapOf(
            "legacy" to SavedImageLink("mp:attachments/1/1/Temp.png"),
            "old" to SavedImageLink(
                "mp:attachments/1/2/Temp.png",
                now - SavedImageLinks.RETENTION_MS - 1,
            ),
            "stale" to SavedImageLink(
                "mp:attachments/1/3/Temp.png",
                now - SavedImageLinks.MAX_AGE_MS - 1,
            ),
            "fresh" to SavedImageLink("mp:attachments/1/4/Temp.png", now),
        )
        assertEquals(setOf("stale", "fresh"), SavedImageLinks.prune(links, now).keys)
    }
}
