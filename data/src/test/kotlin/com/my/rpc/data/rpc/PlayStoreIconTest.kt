package com.my.rpc.data.rpc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayStoreIconTest {
    @Test
    fun `extracts og image and normalizes size`() {
        val html = """
            <html><head>
            <meta property="og:image" content="https://play-lh.googleusercontent.com/abcDEF123=s0-br30">
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://play-lh.googleusercontent.com/abcDEF123=w512-h512",
            PlayStoreIcon.parseIconUrl(html),
        )
    }

    @Test
    fun `icon without size suffix gets one appended`() {
        val html =
            """<meta property="og:image" content="https://play-lh.googleusercontent.com/abcDEF123">"""
        assertEquals(
            "https://play-lh.googleusercontent.com/abcDEF123=w512-h512",
            PlayStoreIcon.parseIconUrl(html),
        )
    }

    @Test
    fun `page without og image returns null`() {
        assertNull(PlayStoreIcon.parseIconUrl("<html><head><title>404</title></head></html>"))
    }

    @Test
    fun `og image on another host is rejected`() {
        val html =
            """<meta property="og:image" content="https://example.com/icon.png">"""
        assertNull(PlayStoreIcon.parseIconUrl(html))
    }

    @Test
    fun `details url carries package and locale`() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.spotify.music&hl=ja&gl=JP",
            PlayStoreIcon.detailsUrl("com.spotify.music", "ja", "JP"),
        )
    }
}
