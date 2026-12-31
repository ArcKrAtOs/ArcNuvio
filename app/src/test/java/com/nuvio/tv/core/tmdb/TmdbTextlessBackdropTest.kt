package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbTextlessBackdropTest {
    private val withText = TmdbImage(filePath = "/text.jpg", iso6391 = "en")
    private val clean = TmdbImage(filePath = "/clean.jpg", iso6391 = null)
    private val other = TmdbImage(filePath = "/other.jpg", iso6391 = "xx")

    @Test
    fun `a backdrop without text wins over a default that has text`() {
        assertEquals("/clean.jpg", selectTextlessBackdrop(listOf(withText, clean, other), "/text.jpg"))
    }

    @Test
    fun `a textless default is kept`() {
        assertEquals("/other.jpg", selectTextlessBackdrop(listOf(clean, other), "/other.jpg"))
    }

    @Test
    fun `without a textless image the default stays`() {
        assertEquals("/text.jpg", selectTextlessBackdrop(listOf(withText), "/text.jpg"))
        assertNull(selectTextlessBackdrop(emptyList(), null))
    }
}
